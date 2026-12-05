package giaction.client;

import giaction.movement.ActionMotion;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

import java.util.Map;
import java.util.WeakHashMap;

public final class ActionPlayerAnimation {
    private static final Map<Player, Playback> PLAYBACK = new WeakHashMap<>();

    private ActionPlayerAnimation() {}

    public static float facing(Player player, float partialTick) {
        var playback = PLAYBACK.computeIfAbsent(player, ignored -> new Playback());
        float wanted = ClientActionMotion.facing(player);
        if (playback.rotationTick != player.tickCount) {
            boolean restart = player.tickCount - playback.rotationTick > 5;
            playback.yawFrom = restart ? wanted : playback.yaw;
            playback.yaw = Mth.rotLerp(restart ? 1 : 0.65F, playback.yawFrom, wanted);
            playback.rotationTick = player.tickCount;
        }
        return Mth.rotLerp(partialTick, playback.yawFrom, playback.yaw);
    }

    public static void pose(PlayerModel<?> model, Player player, float stride, float strength, float age) {
        var motion = ActionMotion.of(player);
        var playback = PLAYBACK.computeIfAbsent(player, ignored -> new Playback());
        Direction wall = motion.giaction$wall();
        updateClimbAnimation(playback, wall, player, age);
        Kind kind;
        if (motion.giaction$mantling()) {
            kind = Kind.MANTLE;
        } else if (motion.giaction$dashing()) {
            kind = player.isSwimming() ? Kind.SWIM_DASH : Kind.DASH;
        } else if (wall != null) {
            if (age - playback.cornerAt < 6) {
                kind = Kind.CLIMB_TURN;
            } else if (age - playback.climbJumpAt < ClientActionMotion.CLIMB_JUMP_TICKS) {
                kind = Kind.CLIMB_JUMP;
            } else {
                kind = Kind.CLIMB;
            }
        } else if (player.isSwimming()) {
            kind = Kind.SWIM;
        } else if (!player.onGround() && !player.isInWater()) {
            kind = Kind.JUMP;
        } else if (strength > 0.035F) {
            kind = player.isSprinting() ? Kind.RUN : Kind.WALK;
        } else {
            kind = Kind.IDLE;
        }

        if (playback.kind != kind || age < playback.startedAt) {
            playback.kind = kind;
            playback.startedAt = age;
            playback.from = playback.pose;
        }
        float time = age - playback.startedAt;
        Pose target = sample(kind, player, playback, stride, strength, time, age);
        playback.pose = playback.from.blend(target, ease(time / (kind == Kind.CLIMB_JUMP ? 1.5F : 3F)));
        Pose pose = playback.pose;
        model.head.yRot = 0;
        model.head.xRot = pose.head;
        model.body.xRot = pose.body;
        model.body.yRot = 0;
        model.body.zRot = 0;
        if ((!player.isUsingItem() && model.attackTime <= 0) || wall != null || motion.giaction$dashing()) {
            limb(model.rightArm, pose.rightArm, -pose.spread);
            limb(model.leftArm, pose.leftArm, pose.spread);
        }
        limb(model.rightLeg, pose.rightLeg, 0);
        limb(model.leftLeg, pose.leftLeg, 0);
        model.hat.copyFrom(model.head);
        model.jacket.copyFrom(model.body);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightPants.copyFrom(model.rightLeg);
        model.leftPants.copyFrom(model.leftLeg);
    }

    private static void updateClimbAnimation(Playback playback, Direction wall, Player player, float age) {
        if (wall == null || age < playback.lastAge) {
            playback.cornerAt = Float.NEGATIVE_INFINITY;
            playback.climbJumpAt = Float.NEGATIVE_INFINITY;
        }
        if (wall != null && playback.wall != null && wall != playback.wall) {
            playback.cornerAt = age;
            playback.cornerSide = wall == playback.wall.getClockWise() ? -1 : 1;
        }
        if (wall != null && player.getY() - player.yOld > 0.16
                && age - playback.climbJumpAt >= ClientActionMotion.CLIMB_JUMP_TICKS) {
            playback.climbJumpAt = age;
        }
        playback.wall = wall;
        playback.lastAge = age;
    }

    private static Pose sample(Kind kind, Player player, Playback playback, float stride, float strength,
                               float time, float age) {
        float swing;
        return switch (kind) {
            case IDLE -> Pose.REST;
            case WALK -> {
                swing = Mth.sin(stride * 0.74F) * Math.min(1, strength * 2.2F);
                yield new Pose(0.05F, -0.04F, swing * 0.55F, -swing * 0.55F,
                        -swing * 0.64F, swing * 0.64F, 0.02F);
            }
            case RUN -> {
                swing = Mth.sin(stride * 0.88F) * Math.min(1, strength * 2.8F);
                yield new Pose(0.24F, -0.19F, -0.35F + swing * 0.95F, -0.35F - swing * 0.95F,
                        -swing * 0.95F, swing * 0.95F, 0.09F);
            }
            case CLIMB -> {
                double motion = Math.abs(player.getY() - player.yOld)
                        + Math.abs(player.getX() - player.xOld) + Math.abs(player.getZ() - player.zOld);
                swing = Mth.sin(age * 0.54F) * (float) Math.min(1, motion * 9);
                yield new Pose(0.08F, -0.22F, -2.48F + swing * 0.55F, -2.48F - swing * 0.55F,
                        -0.38F - swing * 0.47F, -0.38F + swing * 0.47F, 0.24F);
            }
            case CLIMB_TURN -> {
                float reach = Mth.sin(Mth.PI * Mth.clamp((age - playback.cornerAt) / 6, 0, 1));
                float lead = reach * playback.cornerSide;
                yield new Pose(0.12F, -0.22F, -2.50F + 0.55F * lead, -2.50F - 0.55F * lead,
                        -0.38F - 0.40F * lead, -0.38F + 0.40F * lead, 0.24F + 0.2F * reach);
            }
            case CLIMB_JUMP -> {
                float progress = Mth.clamp((age - playback.climbJumpAt) / 7, 0, 1);
                float tuck = Mth.sin(progress * Mth.PI);
                yield new Pose(0.08F + 0.19F * tuck, -0.22F, -1.80F - 0.68F * progress,
                        -1.80F - 0.68F * progress, -0.38F - 0.65F * tuck, -0.38F - 0.50F * tuck, 0.24F);
            }
            case MANTLE -> {
                if (time < ActionMotion.Mantle.LIFT_TICKS) {
                    yield Pose.CLIMB_GRIP.blend(Pose.MANTLE_PULL, ease(time / ActionMotion.Mantle.LIFT_TICKS));
                }
                float across = time - ActionMotion.Mantle.LIFT_TICKS;
                if (across < ActionMotion.Mantle.CROSS_TICKS) {
                    yield Pose.MANTLE_PULL.blend(Pose.MANTLE_STEP, ease(across / ActionMotion.Mantle.CROSS_TICKS));
                }
                yield Pose.MANTLE_STEP.blend(Pose.REST, ease((time - ActionMotion.Mantle.TICKS + 2) / 2));
            }
            case JUMP -> {
                float rise = Mth.clamp((float) player.getDeltaMovement().y * 3, -1, 1);
                yield new Pose(0.13F, -0.08F, -0.43F - rise * 0.55F, -0.24F - rise * 0.48F,
                        -0.64F - rise * 0.20F, 0.27F, 0.12F);
            }
            case SWIM -> {
                swing = Mth.sin(age * 0.43F);
                yield new Pose(0.04F, -0.32F, -1.60F + swing * 1.2F, -1.60F - swing * 1.2F,
                        -swing * 0.3F, swing * 0.3F, 0.22F);
            }
            case SWIM_DASH -> {
                swing = Mth.sin(age * 0.8F);
                yield new Pose(0.02F, -0.20F, -2.84F, -2.84F, -swing * 0.48F, swing * 0.48F, 0.08F);
            }
            case DASH -> {
                swing = Mth.sin(time * 0.78F);
                yield new Pose(0.56F, -0.35F, 0.85F + swing * 0.12F, 0.85F - swing * 0.12F,
                        -0.65F + swing * 0.32F, 0.58F - swing * 0.32F, 0.14F);
            }
        };
    }

    private static void limb(ModelPart part, float pitch, float roll) {
        part.xRot = pitch;
        part.yRot = 0;
        part.zRot = roll;
    }

    private static float ease(float time) {
        float progress = Mth.clamp(time, 0, 1);
        return progress * progress * (3 - 2 * progress);
    }

    private enum Kind { IDLE, WALK, RUN, CLIMB, CLIMB_TURN, CLIMB_JUMP, MANTLE, JUMP, SWIM, SWIM_DASH, DASH }

    private static final class Playback {
        private Kind kind = Kind.IDLE;
        private Pose pose = Pose.REST;
        private Pose from = Pose.REST;
        private float startedAt;
        private int rotationTick = -100;
        private float yaw;
        private float yawFrom;
        private Direction wall;
        private float lastAge;
        private float cornerAt = Float.NEGATIVE_INFINITY;
        private float climbJumpAt = Float.NEGATIVE_INFINITY;
        private int cornerSide;
    }

    private record Pose(float body, float head, float rightArm, float leftArm, float rightLeg, float leftLeg,
                        float spread) {
        private static final Pose REST = new Pose(0, 0, 0, 0, 0, 0, 0);
        private static final Pose CLIMB_GRIP = new Pose(0.08F, -0.22F, -2.48F, -2.48F, -0.38F, -0.38F, 0.24F);
        private static final Pose MANTLE_PULL = new Pose(0.44F, -0.34F, -1.85F, -1.85F, -1.12F, -0.52F, 0.28F);
        private static final Pose MANTLE_STEP = new Pose(0.55F, -0.24F, -0.76F, -1.10F, -0.96F, 0.17F, 0.18F);

        Pose blend(Pose other, float progress) {
            return new Pose(Mth.lerp(progress, body, other.body), Mth.lerp(progress, head, other.head),
                    Mth.lerp(progress, rightArm, other.rightArm), Mth.lerp(progress, leftArm, other.leftArm),
                    Mth.lerp(progress, rightLeg, other.rightLeg), Mth.lerp(progress, leftLeg, other.leftLeg),
                    Mth.lerp(progress, spread, other.spread));
        }
    }
}
