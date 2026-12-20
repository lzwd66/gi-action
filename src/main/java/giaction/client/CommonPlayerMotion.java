package giaction.client;

import giaction.character.traveler_light.TravelerCast;

import giaction.attack.sword_common_1.client.SwordWaves;
import giaction.GIAction;
import giaction.movement.ActionMotion;
import giaction.attack.sword_common_1.SwordStage;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import software.bernie.geckolib.core.animatable.GeoAnimatable;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.Map;
import java.util.WeakHashMap;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID, value = Dist.CLIENT)
public final class CommonPlayerMotion implements GeoAnimatable {
    private static final int CORNER_TICKS = 7;
    private static final int LAND_TICKS = 5;
    private static final int GLIDE_CLOSE_TICKS = 6;
    private static final String ANIMATION_PREFIX = "animation.player.common.";
    private static final Map<Player, CommonPlayerMotion> PLAYERS = new WeakHashMap<>();
    private static long nextInstance;

    private final long instance = ++nextInstance;
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this, false);
    private Vec3 position;
    private Direction wall;
    private int jumpSequence;
    private int climbJumpUntil;
    private int cornerAt;
    private int cornerUntil;
    private float cornerFrom;
    private Clip cornerClip;
    private float previousFacing;
    private float facing;
    private boolean nextPlantRight = true;
    private boolean dashRight;
    private boolean wasDashing;
    private boolean wasGliding;
    private boolean gliderUnfolding;
    private int glideCloseUntil;
    private int attackToken;
    private int releaseKneesUntil;
    private SwordStage attack = SwordStage.NONE;
    private int attackAt;
    private TravelerCast cast=TravelerCast.NONE;
    private int castAt;
    private boolean leftHanded;
    private boolean airborne;
    private int landUntil;
    private int tick;
    private Clip clip = Clip.IDLE;
    private Clip renderedClip;
    private boolean restart;

    private CommonPlayerMotion(Player player) {
        position = player.position();
        jumpSequence = ActionMotion.of(player).giaction$climbJumpSequence();
        previousFacing = facing = ClientActionMotion.facing(player);
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        var minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            PLAYERS.clear();
            return;
        }
        if (minecraft.isPaused()) {
            return;
        }
        PLAYERS.keySet().removeIf(player -> player.isRemoved() || !ClientActionMotion.animates(player));
        for (var player : minecraft.level.players()) {
            if (ClientActionMotion.animates(player)) {
                PLAYERS.computeIfAbsent(player, CommonPlayerMotion::new).update(player, player == minecraft.player);
            }
        }
    }

    private void update(Player player, boolean local) {
        Vec3 step = player.position().subtract(position);
        position = player.position();
        tick = player.tickCount;
        var motion = ActionMotion.of(player);
        Direction nextWall = motion.giaction$wall();
        boolean mantling = motion.giaction$mantling();
        Clip previous = clip;

        if (nextWall == null || mantling) {
            cornerUntil = tick;
            climbJumpUntil = tick;
        } else {
            if (wall != null && wall != nextWall) {
                cornerFrom = facing;
                cornerAt = tick;
                cornerUntil = tick + CORNER_TICKS;
                float turn = Mth.wrapDegrees(nextWall.toYRot() - wall.toYRot());
                cornerClip = turn > 0 ? Clip.CORNER_RIGHT : Clip.CORNER_LEFT;
                restart |= previous == cornerClip;
            }
            if (!local && motion.giaction$climbJumpSequence() != jumpSequence) {
                climbJumpUntil = tick + ActionMotion.CLIMB_JUMP_TICKS;
                restart |= previous == Clip.CLIMB_JUMP;
            }
        }
        jumpSequence = motion.giaction$climbJumpSequence();
        wall = nextWall;
        updateFacing(player);

        boolean inWater = player.isInWater();
        boolean flying = player.getAbilities().flying;
        boolean gliding = motion.giaction$gliding() && !player.onGround() && !inWater && !flying;
        if (gliding) {
            if (!wasGliding && previous != Clip.GLIDE_CLOSE) {
                gliderUnfolding = false;
            }
            glideCloseUntil = tick;
        } else if (wasGliding) {
            glideCloseUntil = tick + GLIDE_CLOSE_TICKS;
        }
        wasGliding = gliding;
        boolean dashing = motion.giaction$dashing();
        if (dashing && !wasDashing && !inWater) {
            dashRight = nextPlantRight;
            nextPlantRight = !dashRight;
        }
        wasDashing = dashing;
        boolean inAir = !player.onGround() && wall == null && !inWater && !flying;
        if (airborne && player.onGround() && wall == null && !inWater && !flying) {
            landUntil = Math.max(tick, glideCloseUntil) + LAND_TICKS;
        } else if (inAir || inWater || flying || wall != null) {
            landUntil = tick;
        }
        // One synchronized stage drives both the pose and the temporary hand layer.
        var stage = motion.giaction$attack();
        if (dashing || wall != null || mantling || gliding || inWater || player.isInLava() || flying) {
            stage = SwordStage.NONE;
        }
        if (stage == SwordStage.IMPACT || attack == SwordStage.PLUNGE && player.onGround()) {
            landUntil = tick;
        }
        if (stage == SwordStage.PLUNGE && player.onGround()) {
            stage = SwordStage.NONE;
        }
        boolean left = player.getMainArm() == HumanoidArm.LEFT;
        if (stage != attack || (stage != SwordStage.NONE
                && (left != leftHanded || attackToken != motion.giaction$attackData()))) {
            attackToken = motion.giaction$attackData();
            restart |= stage == attack;
            if (stage == SwordStage.NONE) {
                releaseKneesUntil = tick + 2;
            } else {
                glideCloseUntil = tick;
            }
            attackAt = tick;
            attack = stage;
        }
        leftHanded = left;
        int elapsed = tick - attackAt;
        SwordWaves.tick(player, attack, elapsed, facing, left, local);
        airborne = inAir && stage != SwordStage.IMPACT;
        boolean climbJump = local ? ClientActionMotion.isClimbJumping(player) : tick < climbJumpUntil;
        if (giaction.party.PartyDeath.down(player)) {
            attack=SwordStage.NONE;
            cast=TravelerCast.NONE;
            clip=Clip.KNEEL;
            restart |= previous!=clip;
            return;
        }
        if (previous==Clip.KNEEL) releaseKneesUntil=tick+2;
        var nextCast=TravelerEffects.cast(player);
        // Recovery blends out once, never resumes after a movement or combat interrupt.
        if (!TravelerEffects.locked(player) && (cast==TravelerCast.NONE || attack!=SwordStage.NONE ||
                step.horizontalDistanceSqr()>.001 || airborne || dashing || wall!=null || mantling || gliding))
            nextCast=TravelerCast.NONE;
        if (cast!=nextCast) {
            if (nextCast==TravelerCast.NONE) releaseKneesUntil=tick+2;
            cast=nextCast;
            castAt=tick;
        }
        clip = select(player, step, mantling, climbJump, dashing);
        if (clip != previous && (clip == Clip.WALK || clip == Clip.RUN)) {
            // Both gaits start at right-foot contact, before either timeline marker has run.
            nextPlantRight = true;
        }
        restart |= clip != previous;
    }

    private Clip select(Player player, Vec3 step, boolean mantling, boolean climbJump, boolean dashing) {
        if (cast!=TravelerCast.NONE) return switch (cast) {
            case SKILL -> Clip.LIGHT_SKILL;
            case RAIN -> Clip.LIGHT_RAIN;
            case SLASH -> Clip.LIGHT_SLASH;
            default -> throw new IllegalStateException();
        };
        Clip action = switch (attack) {
            case HIT_1 -> Clip.HIT_1;
            case HIT_2 -> Clip.HIT_2;
            case HIT_3 -> Clip.HIT_3;
            case HIT_4 -> Clip.HIT_4;
            case HIT_5 -> Clip.HIT_5;
            case CHARGED -> Clip.CHARGED;
            case PLUNGE -> tick - attackAt < attack.recover ? Clip.PLUNGE_START : Clip.PLUNGE_LOOP;
            case IMPACT -> Clip.IMPACT;
            case NONE -> null;
        };
        if (action != null) {
            return action;
        }
        if (wasGliding) {
            return Clip.GLIDE;
        }
        if (tick < glideCloseUntil) {
            return Clip.GLIDE_CLOSE;
        }
        if (mantling) {
            return Clip.MANTLE;
        }
        if (wall != null) {
            if (tick < cornerUntil) {
                return cornerClip;
            }
            if (climbJump) {
                return Clip.CLIMB_JUMP;
            }
            Direction right = wall.getClockWise();
            double across = step.x * right.getStepX() + step.z * right.getStepZ();
            if (Math.abs(step.y) > 0.018 && Math.abs(step.y) >= Math.abs(across)) {
                return step.y > 0 ? Clip.CLIMB_UP : Clip.CLIMB_DOWN;
            }
            if (Math.abs(across) > 0.018) {
                return across > 0 ? Clip.CLIMB_RIGHT : Clip.CLIMB_LEFT;
            }
            return Clip.CLIMB_HOLD;
        }
        if (player.isInWater() && (dashing || player.isSwimming() || !player.onGround())) {
            if (dashing) {
                return Clip.SWIM_DASH;
            }
            return player.isSwimming() || step.horizontalDistanceSqr() > 0.0025 ? Clip.SWIM : Clip.TREAD_WATER;
        }
        if (!player.onGround()) {
            return step.y > 0.025 ? Clip.JUMP : Clip.FALL;
        }
        if (dashing) {
            return dashRight ? Clip.DASH_RIGHT : Clip.DASH_LEFT;
        }
        if (tick < landUntil) {
            return Clip.LAND;
        }
        if (step.horizontalDistanceSqr() < 0.0009) {
            return Clip.IDLE;
        }
        return player.isSprinting() ? Clip.RUN : Clip.WALK;
    }

    public static float facing(Player player, float partialTick) {
        var motion = PLAYERS.get(player);
        return motion == null ? ClientActionMotion.facing(player)
                : Mth.rotLerp(partialTick, motion.previousFacing, motion.facing);
    }

    private void updateFacing(Player player) {
        previousFacing = facing;
        float target = wall == null ? ClientActionMotion.facing(player) : wall.toYRot();
        if (ActionMotion.of(player).giaction$targetId() >= 0 && wall == null) {
            facing = Mth.rotLerp(0.8F, facing, target);
        } else if (tick < cornerUntil) {
            float progress = (tick - cornerAt + 1) / (float) CORNER_TICKS;
            facing = Mth.rotLerp(progress * progress * (3 - 2 * progress), cornerFrom, target);
        } else {
            facing = approachFacing(facing, target);
        }
    }

    static float approachFacing(float current, float target) {
        float turn = Mth.wrapDegrees(target - current);
        return Math.abs(turn) < 0.75F ? target : Mth.wrapDegrees(current + Mth.clamp(turn * 0.45F, -38, 38));
    }

    public static CommonPlayerMotion get(Player player) {
        return PLAYERS.get(player);
    }

    static boolean finishingGlide(Player player) {
        var motion = get(player);
        return motion != null && motion.displaysGlider();
    }

    float kneeWeight(float partialTick) {
        if (clip==Clip.KNEEL || displaysGlider() || attack != SwordStage.NONE || cast!=TravelerCast.NONE) {
            return 1;
        }
        return Mth.clamp((releaseKneesUntil - tick - partialTick) / 2, 0, 1);
    }

    public TravelerCast cast() { return cast; }
    public float castTime(float frame) { return tick-castAt+frame; }

    public boolean leftHanded() {
        return leftHanded;
    }

    public float attackTime(float partialTick) {
        return tick - attackAt + partialTick;
    }

    public SwordStage attack() {
        return attack;
    }

    boolean displaysGlider() {
        return clip == Clip.GLIDE || clip == Clip.GLIDE_CLOSE;
    }

    boolean gliderUnfolding() {
        return gliderUnfolding;
    }

    long instance() {
        return instance;
    }

    boolean usesVanillaPose(Player player) {
        return clip.allowsVanillaPose && (player.isCrouching() || player.isUsingItem() || player.swinging);
    }

    boolean keepsHeadForward() {
        return wall == null && clip != Clip.MANTLE;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<CommonPlayerMotion>(this, "common_movement", 2, state -> {
            if (restart && renderedClip == clip) {
                state.resetCurrentAnimation();
            }
            renderedClip = clip;
            restart = false;
            state.getController().transitionLength(clip.transition);
            return state.setAndContinue(clip.animation);
        }).setCustomInstructionKeyframeHandler(event -> {
            switch (event.getKeyframeData().getInstructions()) {
                case "next_plant_left" -> nextPlantRight = false;
                case "next_plant_right" -> nextPlantRight = true;
                case "glider_unfolding" -> gliderUnfolding = true;
            }
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    public double getTick(Object player) {
        return tick;
    }

    // Light clips reserve the first stage tick for blending. Their authored time zero is
    // stage tick one. The plunge loop shares the entry end pose and needs no second blend.
    private enum Clip {
        KNEEL("kneel", 2, false, false),
        IDLE("idle", 3, true, true),
        WALK("walk", 2, true, true),
        RUN("run", 2, true, true),
        JUMP("jump", 1, false, true),
        FALL("fall", 2, false, true),
        LAND("land", 1, false, true),
        DASH_LEFT("dash_left", 1, false, false),
        DASH_RIGHT("dash_right", 1, false, false),
        SWIM("swim", 2, true, false),
        TREAD_WATER("tread_water", 3, true, false),
        SWIM_DASH("swim_dash", 1, false, false),
        CLIMB_HOLD("climb_hold", 2, true, false),
        CLIMB_UP("climb_up", 2, true, false),
        CLIMB_DOWN("climb_down", 2, true, false),
        CLIMB_LEFT("climb_left", 2, true, false),
        CLIMB_RIGHT("climb_right", 2, true, false),
        CORNER_LEFT("corner_left", 1, false, false),
        CORNER_RIGHT("corner_right", 1, false, false),
        CLIMB_JUMP("climb_jump", 1, false, false),
        MANTLE("mantle", 1, false, false),
        GLIDE(RawAnimation.begin().thenPlay(ANIMATION_PREFIX + "glide_open")
                .thenLoop(ANIMATION_PREFIX + "glide"), 1, false),
        GLIDE_CLOSE("glide_close", 1, false, false),
        LIGHT_SKILL("traveler_light.skill", 1, false, false),
        LIGHT_RAIN("traveler_light.rain", 1, false, false),
        LIGHT_SLASH("traveler_light.slash", 1, false, false),
        HIT_1("sword_common_1.hit_1", 1, false, false),
        HIT_2("sword_common_1.hit_2", 1, false, false),
        HIT_3("sword_common_1.hit_3", 1, false, false),
        HIT_4("sword_common_1.hit_4", 1, false, false),
        HIT_5("sword_common_1.hit_5", 1, false, false),
        CHARGED("sword_common_1.charged", 1, false, false),
        PLUNGE_START("sword_common_1.plunge_start", 1, false, false),
        PLUNGE_LOOP("sword_common_1.plunge_loop", 0, true, false),
        IMPACT("sword_common_1.plunge_land", 1, false, false);

        private final RawAnimation animation;
        private final int transition;
        private final boolean allowsVanillaPose;

        Clip(String name, int transition, boolean loop, boolean allowsVanillaPose) {
            this(loop ? RawAnimation.begin().thenLoop(ANIMATION_PREFIX + name)
                    : RawAnimation.begin().thenPlayAndHold(ANIMATION_PREFIX + name), transition, allowsVanillaPose);
        }

        Clip(RawAnimation animation, int transition, boolean allowsVanillaPose) {
            this.animation = animation;
            this.transition = transition;
            this.allowsVanillaPose = allowsVanillaPose;
        }
    }
}
