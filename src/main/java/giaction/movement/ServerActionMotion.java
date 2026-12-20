package giaction.movement;

import giaction.character.traveler_light.TravelerCombat;
import giaction.attack.sword_common_1.SwordTargeting;
import giaction.attack.sword_common_1.SwordStage;
import giaction.GIAction;
import giaction.interaction.InteractionNetwork;
import giaction.party.ServerParty;
import giaction.world.WorldLevel;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.WeakHashMap;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID)
public final class ServerActionMotion {
    private static final int CLIMB_HOLD_TICKS = 6;
    private static final int GLIDE_CLIMB_HOLD_TICKS = 2;
    private static final int DASH_TICKS = 8;
    private static final int DASH_COOLDOWN_TICKS = 12;
    private static final int DASH_WINDOW_TICKS = 40;
    private static final DustParticleOptions DASH_DUST =
            new DustParticleOptions(new Vector3f(0.78F, 0.89F, 1), 0.45F);
    private static final int INPUT_TIMEOUT_TICKS = 10;
    private static final Map<ServerPlayer, Session> SESSIONS = new WeakHashMap<>();

    private ServerActionMotion() {}

    public static void setActive(ServerPlayer player, boolean active) {
        var motion = ActionMotion.of(player);
        if (motion.giaction$active() == active) {
            return;
        }
        motion.giaction$setActive(active);
        if (!active) TravelerCombat.reset(player);
        if (active) {
            motion.giaction$setFacing(player.yBodyRot);
            if (player.isFallFlying()) {
                player.stopFallFlying();
            }
        } else {
            cancelAttack(player);
            motion.giaction$setWall(null);
            motion.giaction$setMantle(null);
            motion.giaction$setDashing(false);
            motion.giaction$setGliding(false);
            Session session = SESSIONS.get(player);
            if (session != null) {
                session.input = null;
                session.dashRequest = null;
                session.mantle = null;
                session.climbPosition = null;
                session.climbJumpUntil = 0;
                session.resetAirborneClimb();
                session.resetHold();
            }
        }
    }

    static void receive(ServerPlayer player, MotionNetwork.Input input) {
        if (player == null || giaction.party.PartyDeath.down(player) || TravelerCombat.locked(player) || giaction.element.Reactions.frozen(player) || !input.valid() || !ActionMotion.of(player).giaction$active()) {
            return;
        }
        var motion = ActionMotion.of(player);
        var session = SESSIONS.computeIfAbsent(player, ignored -> new Session());
        int now = player.server.getTickCount();
        session.input = input;
        session.lastInputTick = now;
        if (input.dash() && motion.giaction$stamina() > 0) {
            session.dashRequest = input;
        }
        Direction wall = motion.giaction$wall();
        if (input.climbRelease() != MotionNetwork.ClimbRelease.NONE && wall != null) {
            stopClimb(motion, session);
            session.releasedWall = wall;
            session.releasedStrafe = input.strafe();
            session.releasedForward = input.forward();
            session.instantRegrab = input.climbRelease() == MotionNetwork.ClimbRelease.DROP;
            if (input.climbRelease() == MotionNetwork.ClimbRelease.GLIDE) {
                tryGlide(player, motion, session);
            }
            return;
        }
        if (input.climbJump() && wall != null && !motion.giaction$mantling()
                && player.isAlive() && !player.isSpectator() && !player.isPassenger() && !player.getAbilities().flying
                && !player.isInWater() && !player.isInLava() && now >= session.climbJumpUntil
                && (onLadder(player, wall) || spendStamina(motion, session, ActionStamina.CLIMB_JUMP_COST, now))) {
            session.climbJumpUntil = now + ActionMotion.CLIMB_JUMP_TICKS;
            session.climbPosition = player.position();
            motion.giaction$signalClimbJump();
        }
        if (input.glideToggle()) {
            if (motion.giaction$gliding()) {
                motion.giaction$setGliding(false);
            } else {
                tryGlide(player, motion, session);
            }
        }
    }

    private static void tryGlide(ServerPlayer player, ActionMotion motion, Session session) {
        if (motion.giaction$attack() != SwordStage.PLUNGE && motion.giaction$stamina() > 0 && ActionMotion.canGlide(player, true)) {
            motion.giaction$setDashing(false);
            motion.giaction$setGliding(true);
            session.fastClimb = true;
            session.resetHold();
            player.resetFallDistance();
        }
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        var motion = ActionMotion.of(player);
        if (!motion.giaction$active()) {
            return;
        }
        var session = SESSIONS.computeIfAbsent(player, ignored -> new Session());
        int now = player.server.getTickCount();
        if (giaction.party.PartyDeath.down(player) || TravelerCombat.locked(player) || giaction.element.Reactions.frozen(player)) {
            session.input = null;
            session.dashRequest = null;
            motion.giaction$setDashing(false);
            motion.giaction$setGliding(false);
            stopClimb(motion, session);
            return;
        }
        tickMotion(player, motion, session, now);
        tickAttack(player, motion, session, now);
        int stamina = motion.giaction$stamina();
        if (stamina < ActionStamina.MAX && player.isAlive() && now >= session.recoverAt && !motion.giaction$gliding()
                && (motion.giaction$wall() == null || onLadder(player, motion.giaction$wall()))) {
            motion.giaction$setStamina(Math.min(ActionStamina.MAX, stamina + ActionStamina.RECOVERY_PER_TICK));
        }
    }

    private static boolean canAttack(ServerPlayer player, ActionMotion motion) {
        return ServerParty.hasSwordCommon1(player) && attackAllowed(player, motion);
    }

    private static boolean attackAllowed(ServerPlayer player, ActionMotion motion) {
        return motion.giaction$active()
                && !InteractionNetwork.hotbarVisible(player) && player.containerMenu == player.inventoryMenu
                && player.isAlive() && !player.isSpectator() && !player.isPassenger() && !player.isSleeping()
                && !player.isInWater() && !player.isInLava() && !player.getAbilities().flying && !player.isFallFlying()
                && motion.giaction$wall() == null && !motion.giaction$mantling();
    }

    static void attack(ServerPlayer player, SwordStage.Input request) {
        if (player == null) return;
        var motion = ActionMotion.of(player);
        if (giaction.party.PartyDeath.down(player) || TravelerCombat.locked(player) || giaction.element.Reactions.frozen(player) || !attackAllowed(player, motion) || motion.giaction$attack() == SwordStage.PLUNGE) return;
        var session = SESSIONS.computeIfAbsent(player, ignored -> new Session());
        int now = player.server.getTickCount();
        if (!ServerParty.hasSwordCommon1(player)) {
            int cost = ActionStamina.units(20);
            if (request == SwordStage.Input.HOLD && player.onGround() && now >= session.nextTestCharge
                    && motion.giaction$stamina() >= cost && spendStamina(motion, session, cost, now)) {
                session.nextTestCharge = now + 10;
                giaction.element.ElementCombat.charged(player);
            }
            return;
        }
        if (request == SwordStage.Input.AIR) {
            if (player.onGround() || !ActionMotion.clearsGround(player, 2)) return;
            interruptDash(player, motion, session);
            motion.giaction$setGliding(false);
            session.resetHold();
            startAttack(player, session, SwordStage.PLUNGE, now);
        } else if (player.onGround()) {
            var stage = motion.giaction$attack();
            boolean charged = request == SwordStage.Input.HOLD;
            boolean inRecovery = stage != SwordStage.NONE && now - session.attackStarted >= stage.lastHitTick();
            if (now + 2 < session.unlockAt && !(charged && inRecovery)) return;
            interruptDash(player, motion, session);
            session.buffered = request;
            session.expires = charged ? Math.max(session.unlockAt, now + 2) : now + 2;
        }
    }

    public static void startSkill(ServerPlayer player) {
        cancelAttack(player);
        var motion = ActionMotion.of(player);
        var session = SESSIONS.computeIfAbsent(player, ignored -> new Session());
        interruptDash(player,motion,session);
        stopClimb(motion,session);
        motion.giaction$setGliding(false);
        session.input=null;
        player.setDeltaMovement(player.getDeltaMovement().multiply(0,1,0));
        player.hurtMarked=true;
    }

    private static void interruptDash(ServerPlayer player, ActionMotion motion, Session session) {
        session.dashRequest = null;
        if (!motion.giaction$dashing()) return;
        motion.giaction$setDashing(false);
        // Keep the dash cooldown and charge history. Only remove a speed effect applied by this dash.
        var speed = player.getEffect(MobEffects.MOVEMENT_SPEED);
        if (speed != null && speed == session.dashSpeed && speed.getAmplifier() == 2
                && speed.getDuration() <= DASH_TICKS) {
            player.removeEffect(MobEffects.MOVEMENT_SPEED);
        }
        session.dashSpeed = null;
    }

    private static void startAttack(ServerPlayer player, Session session, SwordStage next, int now) {
        session.buffered = null;
        session.unlockAt = now + next.recover;
        session.attackUntil = now + next.duration;
        session.attackStarted = now;
        var motion = ActionMotion.of(player);
        motion.giaction$setTargetId(-1);
        if (next.wave > 0) {
            session.weapon = ServerParty.weaponType(player);
            SwordTargeting.aim(player, session.weapon, true);
        }
        if (next == SwordStage.CHARGED) TravelerCombat.chargeStart(player);
        motion.giaction$setAttack(next, ServerParty.swordTier(player));
        if (next == SwordStage.PLUNGE) {
            player.resetFallDistance();
            session.plungeY = player.getY();
            session.plungeBox = player.getBoundingBox();
            session.plungeHits.clear();
        } else if (next == SwordStage.IMPACT) {
            SwordTargeting.strike(player, next, session.plungeY - player.getY() >= 5);
        }
    }

    public static void cancelAttack(ServerPlayer player) {
        ActionMotion.of(player).giaction$setTargetId(-1);
        ActionMotion.of(player).giaction$setAttack(SwordStage.NONE, 0);
        var session = SESSIONS.get(player);
        if (session != null) session.clearAttack();
    }

    private static void tickAttack(ServerPlayer player, ActionMotion motion, Session session, int now) {
        var stage = motion.giaction$attack();
        if (stage == SwordStage.NONE && session.buffered == null) return;
        if (!canAttack(player, motion) || motion.giaction$dashing() || motion.giaction$gliding()) {
            cancelAttack(player);
            return;
        }
        if (stage == SwordStage.PLUNGE) {
            if (session.plungeBox != null && player.getY() < session.plungeBox.minY) {
                SwordTargeting.plunge(player, session.plungeBox, session.plungeHits);
            }
            session.plungeBox = player.getBoundingBox();
            if (player.onGround()) startAttack(player, session, SwordStage.IMPACT, now);
            return;
        }
        if (!player.onGround() && (stage != SwordStage.IMPACT
                || player.level().noCollision(player, player.getBoundingBox().move(0, -0.05, 0)))) {
            cancelAttack(player);
            return;
        }
        int elapsed = now - session.attackStarted;
        if (stage.wave > 0) {
            if (elapsed <= stage.wave) SwordTargeting.aim(player, session.weapon, false);
            boolean secondCut = stage == SwordStage.CHARGED && elapsed == stage.lastHitTick();
            if (elapsed == stage.wave || secondCut) {
                SwordTargeting.strike(player, stage, secondCut);
            }
        }
        if (now < session.unlockAt) return;
        var request = session.buffered;
        session.buffered = null;
        if (request != null && now <= session.expires) {
            // Resolve a buffered hold at execution time, after any stamina recovery.
            var template = ServerParty.combatParty(player).selected().kit().swordCommon1();
            SwordStage next = template.resolve(stage, request, points -> {
                int cost = ActionStamina.units(points);
                return motion.giaction$stamina() >= cost && spendStamina(motion, session, cost, now);
            });
            if (next == SwordStage.CHARGED) giaction.element.ElementCombat.charged(player);
            startAttack(player, session, next, now);
            return;
        }
        if (now >= session.attackUntil || session.input != null
                && (session.input.forward() != 0 || session.input.strafe() != 0)) {
            cancelAttack(player);
        }
    }

    private static void tickMotion(ServerPlayer player, ActionMotion motion, Session session, int now) {
        if (player.onGround() || player.isInWater() || player.isInLava()) {
            session.resetAirborneClimb();
        }
        if (motion.giaction$gliding() && !ActionMotion.canGlide(player, false)) {
            motion.giaction$setGliding(false);
        }
        if (!player.isAlive() || player.isSpectator() || player.isPassenger() || player.getAbilities().flying
                || player.isFallFlying() || player.isSleeping()) {
            stopClimb(motion, session);
            motion.giaction$setDashing(false);
            session.dashRequest = null;
            return;
        }

        if (motion.giaction$dashing() && now >= session.dashUntil) {
            motion.giaction$setDashing(false);
        }
        MotionNetwork.Input input = now - session.lastInputTick <= INPUT_TIMEOUT_TICKS ? session.input : null;
        Vec3 movement = input == null ? Vec3.ZERO
                : ActionMotion.worldDirection(input.strafe(), input.forward(), Mth.wrapDegrees(input.yaw()));
        if (now >= session.unlockAt && motion.giaction$wall() == null && !motion.giaction$dashing() && movement.lengthSqr() > 1.0e-6) {
            motion.giaction$setFacing(ActionMotion.facing(movement));
        }
        if (motion.giaction$gliding()) {
            session.dashRequest = null;
            updateClimb(player, motion, session, movement, input, now);
            if (!motion.giaction$gliding()) {
                return;
            }
            int remaining = Math.max(0, motion.giaction$stamina() - ActionStamina.GLIDE_PER_TICK);
            applyStaminaCost(motion, session, remaining, now);
            if (remaining == 0) {
                motion.giaction$setGliding(false);
            }
            player.resetFallDistance();
            return;
        }
        if (session.dashRequest != null) {
            MotionNetwork.Input request = session.dashRequest;
            session.dashRequest = null;
            if (input != null && input.hotbarHidden() && request.hotbarHidden() && motion.giaction$wall() == null
                    && (player.onGround() || player.isInWater())) {
                tryDash(player, motion, session, request, now);
            }
        }
        if (motion.giaction$dashing() || player.isInWater() || player.isInLava()) {
            if (motion.giaction$dashing() && (session.dashUntil - now) % 2 == 0) {
                dashTrail(player, motion.giaction$facing());
            }
            stopClimb(motion, session);
            return;
        }
        updateClimb(player, motion, session, movement, input, now);
    }

    private static void tryDash(ServerPlayer player, ActionMotion motion, Session session,
                                MotionNetwork.Input request, int now) {
        while (!session.dashStarts.isEmpty() && now - session.dashStarts.getFirst() >= DASH_WINDOW_TICKS) {
            session.dashStarts.removeFirst();
        }
        if (session.dashStarts.size() >= 2 || now < session.nextDash
                || !spendStamina(motion, session, ActionStamina.DASH_COST, now)) {
            return;
        }
        session.dashStarts.addLast(now);
        session.nextDash = now + DASH_COOLDOWN_TICKS;
        session.dashUntil = now + DASH_TICKS;
        Vec3 direction = ActionMotion.worldDirection(request.strafe(), request.forward(), Mth.wrapDegrees(request.yaw()));
        if (direction.lengthSqr() > 1.0e-6) {
            motion.giaction$setFacing(ActionMotion.facing(direction));
        }
        motion.giaction$setDashing(true);
        session.resetHold();
        session.dashSpeed = new MobEffectInstance(MobEffects.MOVEMENT_SPEED, DASH_TICKS, 2, false, false, true);
        player.addEffect(session.dashSpeed);
    }

    private static boolean spendStamina(ActionMotion motion, Session session, int cost, int now) {
        int stamina = motion.giaction$stamina();
        if (stamina <= 0) {
            return false;
        }
        applyStaminaCost(motion, session, stamina - cost, now);
        return true;
    }

    private static void applyStaminaCost(ActionMotion motion, Session session, int remaining, int now) {
        if (remaining < motion.giaction$stamina()) {
            motion.giaction$setStamina(remaining);
            session.recoverAt = now + ActionStamina.RECOVERY_DELAY_TICKS;
        }
    }

    private static boolean onLadder(ServerPlayer player, Direction wall) {
        return ClimbWall.onLadder(player, wall, WorldLevel.get(player.server)::isUnclimbable);
    }

    private static void updateClimb(ServerPlayer player, ActionMotion motion, Session session, Vec3 movement,
                                    MotionNetwork.Input input, int now) {
        if (session.mantle != null) {
            player.resetFallDistance();
            int elapsed = now - session.mantleStarted;
            boolean landed = elapsed >= ActionMotion.Mantle.TICKS
                    && player.position().distanceToSqr(session.mantle.landing()) < 0.08 * 0.08;
            if (landed || elapsed >= ActionMotion.Mantle.TICKS + INPUT_TIMEOUT_TICKS) {
                stopClimb(motion, session);
            }
            return;
        }
        WorldLevel settings = WorldLevel.get(player.server);
        Direction wall = motion.giaction$wall();
        if (wall != null) {
            if (climbExhausted(player, motion, session, wall, now)) {
                stopClimb(motion, session);
                return;
            }
            if (input != null && input.forward() < 0 && player.onGround()) {
                stopClimb(motion, session);
                return;
            }
            player.resetFallDistance();
            var corner = input == null ? null : ClimbWall.corner(player, wall, input.strafe(), settings::isUnclimbable);
            if (corner != null) {
                if (corner.position() != null) {
                    Vec3 p = corner.position();
                    player.connection.teleport(p.x, p.y, p.z, player.getYRot(), player.getXRot());
                    session.climbPosition = p;
                }
                motion.giaction$setWall(corner.face());
                motion.giaction$setFacing(corner.face().toYRot());
                motion.giaction$syncClimb();
                return;
            }
            var contact = ClimbWall.contact(player, wall, settings::isUnclimbable);
            if (!tryMantle(player, motion, session, wall, contact, settings, now) && contact == null) {
                stopClimb(motion, session);
            }
            return;
        }
        // A movement key held during release cannot grab the same wall until the input changes.
        if (input == null || input.strafe() != session.releasedStrafe || input.forward() != session.releasedForward) {
            session.releasedWall = null;
        }
        Direction candidate = ClimbWall.entry(player, movement, settings::isUnclimbable);
        boolean ladder = ClimbWall.onLadder(player, candidate, settings::isUnclimbable);
        if (candidate == null || candidate == session.releasedWall || !ladder && motion.giaction$stamina() <= 0) {
            session.resetHold();
            return;
        }
        if (candidate != session.candidate) {
            session.candidate = candidate;
            session.holdStarted = now;
        }
        int holdTicks = ladder || session.instantRegrab ? 0 : session.fastClimb ? GLIDE_CLIMB_HOLD_TICKS : CLIMB_HOLD_TICKS;
        if (now - session.holdStarted >= holdTicks) {
            motion.giaction$setGliding(false);
            motion.giaction$setWall(candidate);
            motion.giaction$setFacing(candidate.toYRot());
            session.climbPosition = player.position();
            player.resetFallDistance();
            session.resetAirborneClimb();
            session.resetHold();
            var contact = ClimbWall.contact(player, candidate, settings::isUnclimbable);
            if (!tryMantle(player, motion, session, candidate, contact, settings, now)) {
                motion.giaction$syncClimb();
            }
        }
    }

    private static boolean climbExhausted(ServerPlayer player, ActionMotion motion, Session session, Direction wall, int now) {
        Vec3 previous = session.climbPosition;
        Vec3 position = player.position();
        session.climbPosition = position;
        if (now < session.climbJumpUntil || onLadder(player, wall)) {
            return false;
        }
        if (previous != null && motion.giaction$stamina() > 0) {
            Direction side = wall.getCounterClockWise();
            Vec3 travel = position.subtract(previous);
            double lateral = travel.x * side.getStepX() + travel.z * side.getStepZ();
            double distance = Math.hypot(lateral, travel.y);
            long cost = Math.round(distance * ActionStamina.CLIMB_PER_BLOCK);
            applyStaminaCost(motion, session, (int) Math.max(0, motion.giaction$stamina() - cost), now);
        }
        return motion.giaction$stamina() <= 0;
    }

    private static boolean tryMantle(ServerPlayer player, ActionMotion motion, Session session,
                                     Direction wall, BlockHitResult contact,
                                     WorldLevel settings, int now) {
        var mantle = ClimbWall.mantle(player, wall, contact, settings::isUnclimbable);
        if (mantle == null) {
            return false;
        }
        session.mantle = mantle;
        session.mantleStarted = now;
        motion.giaction$setMantle(mantle);
        motion.giaction$syncClimb();
        return true;
    }

    private static void stopClimb(ActionMotion motion, Session session) {
        session.resetHold();
        session.climbPosition = null;
        session.climbJumpUntil = 0;
        if (motion.giaction$wall() != null || session.mantle != null) {
            session.mantle = null;
            motion.giaction$setWall(null);
            motion.giaction$setMantle(null);
            motion.giaction$syncClimb();
        }
    }

    private static void dashTrail(ServerPlayer player, float yaw) {
        Vec3 direction = ActionMotion.forward(yaw);
        Vec3 right = new Vec3(direction.z, 0, -direction.x);
        Vec3 center = player.position().add(0, player.getBbHeight() * 0.55, 0);
        for (int side = -1; side <= 1; side += 2) {
            Vec3 start = center.add(right.scale(0.33 * side)).add(0, side * 0.12, 0);
            for (int point = 0; point < 3; point++) {
                Vec3 p = start.subtract(direction.scale(0.42 + point * 0.14));
                player.serverLevel().sendParticles(DASH_DUST, p.x, p.y, p.z, 1, 0, 0, 0, 0);
            }
        }
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        if (event.getOriginal() instanceof ServerPlayer old && event.getEntity() instanceof ServerPlayer player) {
            var previous = ActionMotion.of(old);
            setActive(player, previous.giaction$active());
            ActionMotion.of(player).giaction$setStamina(previous.giaction$stamina());
            Session session = SESSIONS.remove(old);
            if (session != null) {
                session.input = null;
                session.dashRequest = null;
                session.mantle = null;
                session.climbPosition = null;
                session.climbJumpUntil = 0;
                session.resetAirborneClimb();
                session.resetHold();
                session.clearAttack();
                SESSIONS.put(player, session);
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SESSIONS.remove(player);
        }
    }

    private static final class Session {
        private final Deque<Integer> dashStarts = new ArrayDeque<>(2);
        private MotionNetwork.Input input;
        private MotionNetwork.Input dashRequest;
        private int lastInputTick;
        private int nextDash;
        private int attackUntil, attackStarted;
        private double plungeY;
        private net.minecraft.world.phys.AABB plungeBox;
        private final java.util.Set<Integer> plungeHits = new java.util.HashSet<>();
        private giaction.weapon.WeaponDefinition.Type weapon;
        private int unlockAt, expires;
        private int nextTestCharge;
        private SwordStage.Input buffered;
        private int recoverAt;
        private int climbJumpUntil;
        private Vec3 climbPosition;
        private int dashUntil;
        private MobEffectInstance dashSpeed;
        private int holdStarted;
        private Direction candidate;
        private Direction releasedWall;
        private int releasedStrafe;
        private int releasedForward;
        private boolean instantRegrab;
        private boolean fastClimb;
        private ActionMotion.Mantle mantle;
        private int mantleStarted;

        private void clearAttack() {
            plungeBox = null;
            plungeHits.clear();
            attackUntil = 0;
            unlockAt = expires = 0;
            buffered = null;
        }

        private void resetHold() {
            candidate = null;
        }

        private void resetAirborneClimb() {
            releasedWall = null;
            instantRegrab = false;
            fastClimb = false;
        }
    }
}
