package giaction.client;

import com.mojang.blaze3d.platform.InputConstants;
import giaction.GIAction;
import giaction.movement.ActionMotion;
import giaction.movement.ClimbWall;
import giaction.movement.MotionNetwork;
import giaction.movement.TravelerAttack;
import giaction.movement.MotionNetwork.ClimbRelease;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID, value = Dist.CLIENT)
public final class ClientActionMotion {
    private static final double CLIMB_SPEED = 0.12;
    private static final int CLIMB_JUMP_TICKS = ActionMotion.CLIMB_JUMP_TICKS;
    private static final int CLIMB_JUMP_RISE_TICKS = 7;
    private static final double CLIMB_JUMP_HEIGHT = CLIMB_SPEED * CLIMB_JUMP_TICKS * 2;

    private static LocalPlayer player;
    private static int attackToken, movementUnlock;
    private static int strafe;
    private static int forward;
    private static boolean lastJump;
    private static boolean lastBackJump;
    private static boolean jumpPressedBetweenTicks;
    private static boolean dropPressedBetweenTicks;
    private static int jumpTicks;
    private static int climbJumpSequence;
    private static boolean glideToggle;
    private static ActionMotion.Mantle mantle;
    private static int mantleTick;
    private static float facing;
    private static int sentAt;
    private static int sentStrafe;
    private static int sentForward;
    private static float sentYaw;
    private static boolean sentHidden;

    private ClientActionMotion() {}

    @SubscribeEvent
    public static void onKey(InputEvent.Key event) {
        var minecraft = Minecraft.getInstance();
        if (event.getAction() == GLFW.GLFW_PRESS) {
            if (minecraft.options.keyJump.matches(event.getKey(), event.getScanCode())) {
                queueJump(minecraft);
            }
            queueDrop(minecraft, InputConstants.getKey(event.getKey(), event.getScanCode()));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDropMouseButton(InputEvent.MouseButton.Pre event) {
        if (event.getAction() == GLFW.GLFW_PRESS
                && queueDrop(Minecraft.getInstance(), InputConstants.Type.MOUSE.getOrCreate(event.getButton()))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onMouseButton(InputEvent.MouseButton.Post event) {
        var minecraft = Minecraft.getInstance();
        if (event.getAction() == GLFW.GLFW_PRESS && minecraft.options.keyJump.matchesMouse(event.getButton())) {
            queueJump(minecraft);
        }
    }

    private static void queueJump(Minecraft minecraft) {
        if (ActionMode.isActive() && minecraft.player != null && minecraft.screen == null && minecraft.getOverlay() == null) {
            ensurePlayer(minecraft.player);
            jumpPressedBetweenTicks = true;
        }
    }

    private static boolean queueDrop(Minecraft minecraft, InputConstants.Key key) {
        var local = minecraft.player;
        if (local == null || minecraft.screen != null || minecraft.getOverlay() != null
                || !ActionKeys.RELEASE_WALL.isActiveAndMatches(key) || ActionMotion.of(local).giaction$wall() == null) {
            return false;
        }
        ensurePlayer(local);
        dropPressedBetweenTicks = true;
        return true;
    }

    @SubscribeEvent
    public static void onInput(MovementInputUpdateEvent event) {
        var minecraft = Minecraft.getInstance();
        if (!ActionMode.isActive() || !(event.getEntity() instanceof LocalPlayer local) || local != minecraft.player) {
            return;
        }
        ensurePlayer(local);
        var input = event.getInput();
        var combat = ActionMotion.of(local);
        var attack = combat.giaction$attack();
        if (attackToken != combat.giaction$attackData()) {
            attackToken = combat.giaction$attackData();
            movementUnlock = local.tickCount + attack.recover;
            if (attack != TravelerAttack.NONE && attack != TravelerAttack.PLUNGE
                    && attack != TravelerAttack.IMPACT) {
                local.setSprinting(false);
            }
        }
        if (attackToken != 0 && !combat.giaction$dashing()
                && (local.tickCount < movementUnlock || attack == TravelerAttack.PLUNGE)) {
            input.up = input.down = input.left = input.right = false;
            input.forwardImpulse = input.leftImpulse = 0;
            if (attack == TravelerAttack.CHARGED) {
                input.jumping = false;
                jumpPressedBetweenTicks = false;
            }
        }
        boolean gameplay = minecraft.screen == null && minecraft.getOverlay() == null;
        strafe = gameplay ? Integer.signum((input.left ? 1 : 0) - (input.right ? 1 : 0)) : 0;
        forward = gameplay ? Integer.signum((input.up ? 1 : 0) - (input.down ? 1 : 0)) : 0;
        var motion = ActionMotion.of(local);
        boolean pressedJump = gameplay && (jumpPressedBetweenTicks || input.jumping && !lastJump);
        boolean backJump = gameplay && input.down && (input.jumping || jumpPressedBetweenTicks);
        if (local.getAbilities().mayfly && pressedJump) {
            input.jumping = true;
        }
        jumpPressedBetweenTicks = false;
        ClimbRelease release = ClimbRelease.NONE;
        boolean climbJump = false;
        glideToggle = false;
        Direction wall = motion.giaction$wall();
        if (wall != null) {
            facing = motion.giaction$facing();
            if (!motion.giaction$mantling() && motion.giaction$climbJumpSequence() != climbJumpSequence) {
                jumpTicks = CLIMB_JUMP_TICKS;
            }
            if (gameplay && dropPressedBetweenTicks) {
                release = ClimbRelease.DROP;
            } else if (backJump && !lastBackJump) {
                release = ClimbRelease.GLIDE;
            } else {
                climbJump = pressedJump && !backJump && !motion.giaction$mantling() && jumpTicks == 0
                        && (motion.giaction$stamina() > 0 || ClimbWall.onLadder(local, wall, ClientWorldLevel.unclimbable()::contains));
            }
        } else {
            jumpTicks = 0;
            glideToggle = pressedJump && (motion.giaction$gliding()
                    || ActionMotion.canGlide(local, true) && motion.giaction$stamina() > 0);
            if (!motion.giaction$dashing() && (strafe != 0 || forward != 0)) {
                facing = ActionMotion.facing(ActionMotion.worldDirection(strafe, forward, local.getYRot()));
            }
        }
        lastBackJump = backJump;
        dropPressedBetweenTicks = false;
        climbJumpSequence = motion.giaction$climbJumpSequence();
        lastJump = input.jumping;
        if (motion.giaction$wall() != null) {
            if (!local.getAbilities().mayfly) {
                input.jumping = false;
            }
            input.shiftKeyDown = false;
            input.leftImpulse = 0;
            input.forwardImpulse = 0;
        } else if (motion.giaction$dashing() && local.isSwimming()) {
            // Keep vanilla's swim sprint active while travel applies the locked direction.
            input.forwardImpulse = 1;
        } else if (!local.getAbilities().mayfly && !local.onGround() && (glideToggle || motion.giaction$gliding())) {
            input.jumping = false;
        }
        float yaw = local.getYRot();
        boolean hidden = ActionMode.canDash();
        boolean directionChanged = (strafe != 0 || forward != 0) && Math.abs(yaw - sentYaw) >= 0.25F;
        if (local.tickCount - sentAt >= 5 || strafe != sentStrafe || forward != sentForward
                || hidden != sentHidden || directionChanged || climbJump || release != ClimbRelease.NONE) {
            MotionNetwork.send(strafe, forward, yaw, hidden, false, climbJump, false, release);
            sentAt = local.tickCount;
            sentStrafe = strafe;
            sentForward = forward;
            sentYaw = yaw;
            sentHidden = hidden;
        }
    }

    static void requestDash(Minecraft minecraft) {
        LocalPlayer local = minecraft.player;
        if (local == null || !ActionMode.canDash() || ActionMotion.of(local).giaction$stamina() <= 0) {
            return;
        }
        ensurePlayer(local);
        var options = minecraft.options;
        int currentStrafe = (options.keyLeft.isDown() ? 1 : 0) - (options.keyRight.isDown() ? 1 : 0);
        int currentForward = (options.keyUp.isDown() ? 1 : 0) - (options.keyDown.isDown() ? 1 : 0);
        MotionNetwork.send(currentStrafe, currentForward, local.getYRot(), true, true, false, false, ClimbRelease.NONE);
    }

    public static boolean travel(Player entity) {
        if (entity != player || !ActionMode.isActive() || entity.getAbilities().flying || entity.isFallFlying()) {
            return false;
        }
        if (glideToggle) {
            glideToggle = false;
            // Vanilla decides whether a creative double-tap starts flight before calling travel.
            MotionNetwork.send(strafe, forward, entity.getYRot(), ActionMode.canDash(), false, false, true, ClimbRelease.NONE);
        }
        var combat = ActionMotion.of(entity);
        var stage = combat.giaction$attack();
        int elapsed = entity.tickCount - movementUnlock + stage.recover;
        if (stage.wave > 0 && elapsed <= stage.wave && combat.giaction$targetId() >= 0
                && !combat.giaction$dashing() && entity.onGround()
                && entity.level().getEntity(combat.giaction$targetId()) instanceof net.minecraft.world.entity.LivingEntity target
                && target.isAlive()) {
            facing = combat.giaction$facing();
            double distance = target.position().subtract(entity.position()).horizontalDistance();
            double stopDistance = stage == TravelerAttack.CHARGED ? 5.0 : 1.6 + target.getBbWidth() / 2;
            double speed = elapsed == stage.wave ? 0 : Mth.clamp(distance - stopDistance, 0, 0.28);
            Vec3 step = ActionMotion.forward(facing).scale(speed);
            entity.setDeltaMovement(step.x, entity.getDeltaMovement().y, step.z);
        }
        if (combat.giaction$attack() == TravelerAttack.PLUNGE
                && !entity.onGround() && !entity.isInWater() && !entity.isInLava()) {
            // Suspend travel during the draw without erasing the distance already fallen.
            if (entity.tickCount < movementUnlock) {
                entity.setDeltaMovement(Vec3.ZERO);
                return true;
            }
            Vec3 velocity = entity.getDeltaMovement();
            entity.setDeltaMovement(velocity.x * 0.55, Math.max(-1.65, Math.min(-0.35, velocity.y - 0.19)), velocity.z * 0.55);
        }
        return climb(entity) || glide(entity);
    }

    private static boolean climb(Player entity) {
        var motion = ActionMotion.of(entity);
        Direction wall = motion.giaction$wall();
        if (motion.giaction$mantling()) {
            if (mantle == null) {
                mantle = motion.giaction$mantle();
                mantleTick = 0;
            }
            jumpTicks = 0;
            mantleTick = Math.min(mantleTick + 1, ActionMotion.Mantle.TICKS);
            moveClimbing(entity, mantle.positionAt(mantleTick).subtract(entity.position()));
            return true;
        }
        mantle = null;
        if (wall == null) {
            return false;
        }
        double vertical = forward * CLIMB_SPEED;
        if (jumpTicks > 0) {
            vertical = climbJumpStep(CLIMB_JUMP_TICKS - jumpTicks);
            jumpTicks--;
        }
        Direction left = wall.getCounterClockWise();
        double lateral = strafe * CLIMB_SPEED;
        if (strafe != 0 && vertical != 0) {
            lateral *= 0.7071;
        }
        Vec3 step = new Vec3(left.getStepX() * lateral + wall.getStepX() * 0.04, vertical,
                left.getStepZ() * lateral + wall.getStepZ() * 0.04);
        if (ClimbWall.holdForCorner(entity, wall, strafe, step, ClientWorldLevel.unclimbable()::contains)) {
            step = Vec3.ZERO;
        }
        moveClimbing(entity, step);
        return true;
    }

    private static boolean glide(Player entity) {
        if (!ActionMotion.of(entity).giaction$gliding() || !ActionMotion.canGlide(entity, false)) {
            return false;
        }
        Vec3 step = ActionMotion.worldDirection(strafe, forward, entity.getYRot()).normalize()
                .scale(ActionMotion.GLIDE_HORIZONTAL_STEP).add(0, -ActionMotion.GLIDE_DESCENT_STEP, 0);
        entity.setDeltaMovement(step);
        entity.move(MoverType.SELF, step);
        entity.resetFallDistance();
        entity.calculateEntityAnimation(false);
        return true;
    }

    private static void moveClimbing(Player entity, Vec3 step) {
        entity.move(MoverType.SELF, step);
        entity.setDeltaMovement(Vec3.ZERO);
        entity.resetFallDistance();
        entity.calculateEntityAnimation(false);
    }

    static double climbJumpStep(int tick) {
        double before = 1 - Math.min(1, tick / (double) CLIMB_JUMP_RISE_TICKS);
        double after = 1 - Math.min(1, (tick + 1) / (double) CLIMB_JUMP_RISE_TICKS);
        return CLIMB_JUMP_HEIGHT * (before * before - after * after);
    }

    public static boolean isClimbJumping(Player entity) {
        return entity == player && jumpTicks > 0;
    }

    public static Vec3 dashInput(Player entity, Vec3 input) {
        if (entity != player || !ActionMode.isActive() || !ActionMotion.of(entity).giaction$dashing()) {
            return input;
        }
        float yaw = ActionMotion.of(entity).giaction$facing();
        Vec3 direction = ActionMotion.forward(yaw);
        Vec3 velocity = entity.getDeltaMovement();
        double along = Math.max(0, velocity.dot(direction));
        if (entity.isInWater()) {
            // Vanilla water travel uses its own acceleration. Give it forward momentum before the usual drag.
            along = Math.max(0.18, along);
        }
        entity.setDeltaMovement(direction.x * along, velocity.y, direction.z * along);
        return ActionMotion.forward(yaw - entity.getYRot()).add(0, input.y, 0);
    }

    public static boolean animates(Player entity) {
        var minecraft = Minecraft.getInstance();
        if (!entity.isAlive() || entity.isSpectator() || entity.isPassenger() || entity.isSleeping()
                || entity.isFallFlying() || (entity.getAbilities().flying && !CommonPlayerMotion.finishingGlide(entity))) {
            return false;
        }
        if (entity == minecraft.player) {
            return ActionMode.isActive() && !minecraft.options.getCameraType().isFirstPerson();
        }
        return minecraft.level != null && minecraft.level.getEntity(entity.getId()) == entity
                && ActionMotion.of(entity).giaction$active();
    }

    public static float facing(Player entity) {
        var motion = ActionMotion.of(entity);
        if (motion.giaction$targetId() >= 0 && motion.giaction$attack().wave > 0) return motion.giaction$facing();
        if (entity == player && motion.giaction$wall() == null && !motion.giaction$dashing()) {
            return facing;
        }
        return motion.giaction$facing();
    }

    static void reset() {
        player = null;
        mantle = null;
    }

    private static void ensurePlayer(LocalPlayer local) {
        if (player != local) {
            player = local;
            facing = local.yBodyRot;
            lastJump = false;
            lastBackJump = false;
            jumpPressedBetweenTicks = false;
            dropPressedBetweenTicks = false;
            jumpTicks = 0;
            glideToggle = false;
            climbJumpSequence = ActionMotion.of(local).giaction$climbJumpSequence();
            mantle = null;
            sentAt = local.tickCount - 5;
        }
    }
}
