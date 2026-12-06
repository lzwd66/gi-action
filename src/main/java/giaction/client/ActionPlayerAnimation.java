package giaction.client;

import giaction.movement.ActionMotion;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Map;
import java.util.WeakHashMap;

public final class ActionPlayerAnimation {
    private static final Map<Player, Playback> PLAYBACK = new WeakHashMap<>();
    private static final float WAIST_Y = 11;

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
        updateClimbAnimation(playback, wall, player, age, motion.giaction$mantling());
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
            if (kind == Kind.DASH) {
                playback.dashSide = Math.abs(playback.pose.rightLeg.pitch - playback.pose.leftLeg.pitch) > 0.1F
                        ? Math.copySign(1, playback.pose.leftLeg.pitch - playback.pose.rightLeg.pitch)
                        : player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
            }
        }
        float time = age - playback.startedAt;
        if (kind == Kind.MANTLE) {
            time = ClientActionMotion.mantleAnimationTime(player, time, age - player.tickCount);
        }
        Pose target = sample(kind, player, playback, stride, strength, time, age);
        float blendTicks = switch (kind) {
            case DASH, MANTLE, CLIMB_JUMP -> 1.5F;
            default -> 3F;
        };
        playback.pose = playback.from.blend(target, ease(time / blendTicks));
        Pose pose = playback.pose;
        var torso = pose.body.rotation();
        var waist = new Vector3f(pose.shift, WAIST_Y + pose.drop, 0);
        attach(model.body, torso, waist, pose.body);
        attach(model.head, torso, waist, pose.head);
        if ((!player.isUsingItem() && model.attackTime <= 0) || wall != null || motion.giaction$dashing()) {
            attach(model.rightArm, torso, waist, compose(torso, pose.rightArm));
            attach(model.leftArm, torso, waist, compose(torso, pose.leftArm));
            if (kind == Kind.MANTLE && wall != null) {
                var support = player.getMainArm() == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
                reachForLedge(support, player, wall, time, age - player.tickCount);
            }
        }
        attach(model.rightLeg, torso, waist, pose.rightLeg);
        attach(model.leftLeg, torso, waist, pose.leftLeg);
        model.hat.copyFrom(model.head);
        model.jacket.copyFrom(model.body);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightPants.copyFrom(model.rightLeg);
        model.leftPants.copyFrom(model.leftLeg);
    }

    private static void updateClimbAnimation(Playback playback, Direction wall, Player player, float age,
                                             boolean mantling) {
        if (wall == null || age < playback.lastAge) {
            playback.cornerAt = Float.NEGATIVE_INFINITY;
            playback.climbJumpAt = Float.NEGATIVE_INFINITY;
        }
        if (wall != null && playback.wall != null && wall != playback.wall) {
            playback.cornerAt = age;
            var previousLeft = playback.wall.getCounterClockWise();
            var step = player.position().subtract(player.xOld, player.yOld, player.zOld);
            double sideways = step.x * previousLeft.getStepX() + step.z * previousLeft.getStepZ();
            playback.cornerSide = Math.abs(sideways) > 0.16
                    ? (sideways > 0 ? 1 : -1) : (wall == previousLeft ? 1 : -1);
        }
        if (wall != null && !mantling && player.getY() - player.yOld > 0.16
                && age - playback.climbJumpAt >= ClientActionMotion.CLIMB_JUMP_TICKS) {
            playback.climbJumpAt = age;
        }
        if (wall != null && !mantling && player.tickCount != playback.climbTick) {
            var side = wall.getCounterClockWise();
            double lateral = (player.getX() - player.xOld) * side.getStepX()
                    + (player.getZ() - player.zOld) * side.getStepZ();
            double vertical = player.getY() - player.yOld;
            boolean continuous = wall == playback.wall && player.tickCount - playback.climbTick <= 2;
            double distance = continuous ? Math.min(0.12, Math.hypot(lateral, vertical)) : 0;
            playback.lastClimbPhase = playback.climbPhase;
            playback.climbPhase = (playback.climbPhase + (float) distance * 4.6F) % Mth.TWO_PI;
            playback.climbMotion = Mth.lerp(0.42F, playback.climbMotion, (float) (distance / 0.12));
            playback.climbSide = Mth.lerp(0.42F, playback.climbSide,
                    continuous ? Mth.clamp((float) lateral / 0.12F, -1, 1) : 0);
            playback.climbTick = player.tickCount;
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
                float partial = Mth.clamp(age - player.tickCount, 0, 1);
                float phase = playback.lastClimbPhase + partial
                        * ((playback.climbPhase - playback.lastClimbPhase + Mth.TWO_PI) % Mth.TWO_PI);
                float reach = Mth.sin(phase) * playback.climbMotion;
                float step = Mth.sin(phase - 0.85F) * playback.climbMotion;
                float lean = playback.climbSide * 0.13F + step * 0.13F;
                float breath = Mth.sin(age * 0.16F) * 0.025F;
                yield climbingPose(lean, reach, step, breath);
            }
            case CLIMB_TURN -> {
                float reach = Mth.sin(Mth.PI * Mth.clamp((age - playback.cornerAt) / 6, 0, 1));
                float lead = reach * playback.cornerSide;
                yield climbingPose(0.31F * lead, lead, 0.65F * lead, 0);
            }
            case CLIMB_JUMP -> {
                float progress = Mth.clamp((age - playback.climbJumpAt) / 7, 0, 1);
                float tuck = Mth.sin(progress * Mth.PI);
                yield new Pose(new Angles(0.08F + 0.24F * tuck, 0.14F * tuck, -0.10F * tuck),
                        new Angles(-0.22F, -0.10F * tuck, 0), new Angles(-1.80F - 0.68F * progress, 0, -0.24F),
                        new Angles(-1.90F - 0.58F * progress, 0, 0.24F),
                        new Angles(-0.38F - 0.70F * tuck, 0, -0.14F * tuck),
                        new Angles(-0.38F - 0.45F * tuck, 0, 0.13F * tuck), -0.40F * tuck, 0.3F * tuck);
            }
            case MANTLE -> mantlePose(time, player.getMainArm() == HumanoidArm.LEFT);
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
                yield new Pose(new Angles(0.02F, 0, 0.07F * swing), new Angles(-0.20F, 0, -0.04F * swing),
                        new Angles(-2.84F, 0.08F, -0.09F), new Angles(-2.84F, -0.08F, 0.09F),
                        new Angles(-swing * 0.48F, 0, -0.05F), new Angles(swing * 0.48F, 0, 0.05F), 0, 0);
            }
            case DASH -> {
                Pose dash = dashPose(time, player.onGround() ? 0 : (float) player.getDeltaMovement().y);
                yield playback.dashSide < 0 ? dash.mirror() : dash;
            }
        };
    }

    private static Pose climbingPose(float lean, float reach, float step, float breath) {
        return new Pose(new Angles(0.11F + breath, 0.20F * reach, -lean),
                new Angles(-0.24F, -0.13F * reach, 0.55F * lean),
                new Angles(-2.34F - 0.56F * reach, 0.10F, -0.20F - 0.09F * reach),
                new Angles(-2.34F + 0.56F * reach, -0.10F, 0.20F - 0.09F * reach),
                new Angles(-0.45F + 0.50F * step, 0.09F, -0.11F),
                new Angles(-0.45F - 0.50F * step, -0.09F, 0.11F),
                1.7F * lean, 0.25F + breath * 6);
    }

    private static Pose mantlePose(float time, boolean mirror) {
        float lift = ActionMotion.Mantle.LIFT_TICKS;
        float cross = lift + ActionMotion.Mantle.CROSS_TICKS;
        Pose pose;
        if (time < lift * 0.45F) {
            pose = between(Pose.CLIMB_GRIP, Pose.MANTLE_REACH, time, 0, lift * 0.45F);
        } else if (time < lift) {
            pose = between(Pose.MANTLE_REACH, Pose.MANTLE_BRACE, time, lift * 0.45F, lift);
        } else if (time < cross) {
            pose = between(Pose.MANTLE_BRACE, Pose.MANTLE_STEP, time, lift, cross);
        } else {
            pose = between(Pose.MANTLE_STEP, Pose.REST, time, cross, ActionMotion.Mantle.TICKS);
        }
        return mirror ? pose.mirror() : pose;
    }

    private static Pose dashPose(float time, float rise) {
        if (time < 2) {
            return between(Pose.DASH_PUSH, Pose.DASH_DRIVE, time, 0, 2);
        }
        Pose flight = Pose.DASH_STRIDE.blend(Pose.DASH_JUMP, ease(rise / 0.35F));
        if (time < 5) {
            return between(Pose.DASH_DRIVE, flight, time, 2, 5);
        }
        return between(flight, Pose.DASH_SETTLE, time, 5, 8);
    }

    private static Pose between(Pose first, Pose next, float time, float start, float end) {
        return first.blend(next, ease((time - start) / (end - start)));
    }

    private static void attach(ModelPart part, Quaternionf torso, Vector3f waist, Angles angles) {
        // The vanilla biped parts are siblings, so turning the torso also moves the shoulder and neck pivots.
        var pivot = torso.transform(new Vector3f(part.x, part.y - WAIST_Y, part.z)).add(waist);
        part.setPos(pivot.x, pivot.y, pivot.z);
        part.setRotation(angles.pitch, angles.yaw, angles.roll);
    }

    private static Angles compose(Quaternionf torso, Angles limb) {
        var angles = new Quaternionf(torso).mul(limb.rotation()).getEulerAnglesZYX(new Vector3f());
        return new Angles(angles.x, angles.y, angles.z);
    }

    private static void reachForLedge(ModelPart arm, Player player, Direction wall, float time, float partialTick) {
        var mantle = ActionMotion.of(player).giaction$mantle();
        if (mantle == null) {
            return;
        }
        var front = wall.getNormal();
        var across = mantle.landing().subtract(mantle.start());
        var position = player.getPosition(Mth.clamp(partialTick, 0, 1));
        // Keep the supporting hand near the lip until the leading leg has crossed.
        var contact = mantle.start().add(across.scale(0.57)).subtract(position);
        float depth = (float) -(contact.x * front.getX() + contact.z * front.getZ()) * 16;
        float floor = 24 + (float) (position.y - mantle.landing().y) * 16;
        float x = player.getMainArm() == HumanoidArm.RIGHT ? -4.5F : 4.5F;
        var reach = new Vector3f(x - arm.x, floor - arm.y, depth - arm.z);
        float weight = ease((time - 3) / 2) * (1 - ease((time - 11) / 3))
                * ease((15 - reach.length()) / 4);
        if (weight > 0 && reach.lengthSquared() > 0.01F) {
            var aim = new Quaternionf().rotationTo(new Vector3f(0, 1, 0), reach.normalize());
            var euler = new Angles(arm.xRot, arm.yRot, arm.zRot).rotation().slerp(aim, weight)
                    .getEulerAnglesZYX(new Vector3f());
            arm.setRotation(euler.x, euler.y, euler.z);
        }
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
        private int climbTick = -100;
        private float lastClimbPhase;
        private float climbPhase;
        private float climbMotion;
        private float climbSide;
        private float dashSide = 1;
    }

    private record Angles(float pitch, float yaw, float roll) {
        Angles blend(Angles other, float t) {
            return new Angles(Mth.lerp(t, pitch, other.pitch), Mth.lerp(t, yaw, other.yaw),
                    Mth.lerp(t, roll, other.roll));
        }

        Quaternionf rotation() {
            return new Quaternionf().rotationZYX(roll, yaw, pitch);
        }

        Angles mirror() {
            return new Angles(pitch, -yaw, -roll);
        }
    }

    private record Pose(Angles body, Angles head, Angles rightArm, Angles leftArm, Angles rightLeg, Angles leftLeg,
                        float shift, float drop) {
        private static final Pose REST = new Pose(0, 0, 0, 0, 0, 0, 0);
        private static final Pose CLIMB_GRIP = climbingPose(0, 0, 0, 0);
        private static final Pose MANTLE_REACH = new Pose(
                new Angles(0.28F, -0.28F, 0.23F), new Angles(-0.43F, 0.13F, -0.16F),
                new Angles(-2.59F, 0.12F, -0.12F), new Angles(-1.28F, -0.28F, 0.38F),
                new Angles(-0.47F, -0.15F, -0.12F), new Angles(-1.12F, -0.25F, 0.18F), -1.3F, 1.0F);
        private static final Pose MANTLE_BRACE = new Pose(
                new Angles(0.68F, -0.66F, 0.42F), new Angles(-0.49F, 0.27F, -0.29F),
                new Angles(-1.10F, 0.23F, -0.21F), new Angles(0.45F, -0.38F, 0.58F),
                new Angles(1.12F, -0.48F, -0.40F), new Angles(-1.34F, -0.43F, 0.37F), -1.95F, 5.3F);
        private static final Pose MANTLE_STEP = new Pose(
                new Angles(0.48F, -0.28F, 0.18F), new Angles(-0.32F, 0.18F, -0.12F),
                new Angles(0.28F, 0.12F, -0.26F), new Angles(-0.43F, -0.12F, 0.29F),
                new Angles(0.86F, -0.16F, -0.25F), new Angles(-0.88F, -0.19F, 0.23F), -0.65F, 2.3F);
        private static final Pose DASH_PUSH = new Pose(
                new Angles(0.58F, -0.24F, -0.12F), new Angles(-0.45F, 0.16F, 0.09F),
                new Angles(0.54F, 0.16F, -0.19F), new Angles(-0.72F, -0.17F, 0.21F),
                new Angles(-0.77F, 0.08F, -0.12F), new Angles(0.85F, -0.11F, 0.17F), 0.8F, 1.8F);
        private static final Pose DASH_DRIVE = new Pose(
                new Angles(0.63F, 0.16F, 0.08F), new Angles(-0.48F, -0.12F, -0.06F),
                new Angles(-0.43F, 0.16F, -0.20F), new Angles(0.49F, -0.13F, 0.25F),
                new Angles(-0.20F, 0.10F, -0.14F), new Angles(0.52F, -0.08F, 0.12F), 0.15F, 0.65F);
        private static final Pose DASH_STRIDE = new Pose(
                new Angles(0.47F, 0.25F, 0.11F), new Angles(-0.33F, -0.18F, -0.08F),
                new Angles(-1.09F, 0.14F, -0.16F), new Angles(0.42F, -0.18F, 0.22F),
                new Angles(0.68F, 0.12F, -0.10F), new Angles(-0.83F, -0.10F, 0.12F), -0.65F, -0.20F);
        private static final Pose DASH_JUMP = new Pose(
                new Angles(0.31F, 0.18F, 0.10F), new Angles(-0.20F, -0.14F, -0.07F),
                new Angles(-0.93F, 0.12F, -0.25F), new Angles(0.28F, -0.16F, 0.26F),
                new Angles(0.40F, 0.13F, -0.14F), new Angles(-1.14F, -0.10F, 0.12F), -0.48F, -0.35F);
        private static final Pose DASH_SETTLE = new Pose(
                new Angles(0.25F, 0.09F, 0.05F), new Angles(-0.19F, -0.06F, -0.03F),
                new Angles(-0.66F, 0.08F, -0.11F), new Angles(0.19F, -0.10F, 0.13F),
                new Angles(0.33F, 0.10F, -0.09F), new Angles(-0.48F, -0.08F, 0.10F), -0.3F, 0.85F);

        Pose(float body, float head, float rightArm, float leftArm, float rightLeg, float leftLeg, float spread) {
            this(new Angles(body, 0, 0), new Angles(head, 0, 0), new Angles(rightArm, 0, -spread),
                    new Angles(leftArm, 0, spread), new Angles(rightLeg, 0, 0), new Angles(leftLeg, 0, 0), 0, 0);
        }

        Pose blend(Pose other, float progress) {
            return new Pose(body.blend(other.body, progress), head.blend(other.head, progress),
                    rightArm.blend(other.rightArm, progress), leftArm.blend(other.leftArm, progress),
                    rightLeg.blend(other.rightLeg, progress), leftLeg.blend(other.leftLeg, progress),
                    Mth.lerp(progress, shift, other.shift), Mth.lerp(progress, drop, other.drop));
        }

        Pose mirror() {
            return new Pose(body.mirror(), head.mirror(), leftArm.mirror(), rightArm.mirror(),
                    leftLeg.mirror(), rightLeg.mirror(), -shift, drop);
        }
    }
}
