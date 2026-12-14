package giaction.movement;

import giaction.attack.sword_common_1.SwordStage;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public interface ActionMotion {
    int CLIMB_JUMP_TICKS = 10;
    double GLIDE_HORIZONTAL_STEP = 5.6 / 20;
    double GLIDE_DESCENT_STEP = 1.0 / 20;

    static ActionMotion of(Player player) {
        return (ActionMotion) player;
    }

    static Vec3 worldDirection(float strafe, float forward, float yaw) {
        float angle = yaw * Mth.DEG_TO_RAD;
        float sin = Mth.sin(angle);
        float cos = Mth.cos(angle);
        return new Vec3(strafe * cos - forward * sin, 0, forward * cos + strafe * sin);
    }

    static Vec3 forward(float yaw) {
        return worldDirection(0, 1, yaw);
    }

    static float facing(Vec3 direction) {
        return (float) (Math.atan2(-direction.x, direction.z) * Mth.RAD_TO_DEG);
    }

    static boolean canGlide(Player player, boolean opening) {
        var motion = of(player);
        return motion.giaction$active() && motion.giaction$wall() == null && !motion.giaction$mantling()
                && player.isAlive() && !player.isSpectator() && !player.isPassenger() && !player.isSleeping()
                && !player.onGround() && !player.isInWater() && !player.isInLava() && !player.onClimbable()
                && !player.getAbilities().flying && !player.isFallFlying() && clearsGround(player, opening ? 1.5 + 1.0e-5 : 1);
    }

    static boolean clearsGround(Player player, double clearance) {
        var feet = player.getBoundingBox().deflate(1.0e-5, 0, 1.0e-5);
        var below = new AABB(feet.minX, feet.minY - clearance, feet.minZ, feet.maxX, feet.minY, feet.maxZ);
        for (var shape : player.level().getBlockCollisions(player, below)) {
            for (var part : shape.toAabbs()) {
                if (part.maxY <= feet.minY + 1.0e-5 && part.intersects(below)) {
                    return false;
                }
            }
        }
        return true;
    }

    boolean giaction$active();

    void giaction$setActive(boolean active);

    int giaction$stamina();

    void giaction$setStamina(int stamina);

    float giaction$facing();

    void giaction$setFacing(float yaw);

    Direction giaction$wall();

    void giaction$setWall(Direction wall);

    boolean giaction$mantling();

    Mantle giaction$mantle();

    void giaction$setMantle(Mantle mantle);

    void giaction$syncClimb();

    int giaction$climbJumpSequence();

    void giaction$signalClimbJump();

    SwordStage giaction$attack();

    int giaction$attackData();

    int giaction$targetId();

    void giaction$setTargetId(int id);

    void giaction$setAttack(SwordStage attack, int rarity);

    boolean giaction$dashing();

    void giaction$setDashing(boolean dashing);

    boolean giaction$gliding();

    void giaction$setGliding(boolean gliding);

    record Mantle(Vec3 start, Vec3 landing) {
        public static final int LIFT_TICKS = 9;
        public static final int CROSS_TICKS = 5;
        public static final int TICKS = LIFT_TICKS + CROSS_TICKS + 2;

        public Vec3 positionAt(int tick) {
            double lip = Math.max(start.y, landing.y);
            if (tick <= LIFT_TICKS) {
                return new Vec3(start.x, Mth.lerp(ease(tick, LIFT_TICKS), start.y, lip), start.z);
            }
            if (tick <= LIFT_TICKS + CROSS_TICKS) {
                double progress = ease(tick - LIFT_TICKS, CROSS_TICKS);
                return new Vec3(Mth.lerp(progress, start.x, landing.x), lip,
                        Mth.lerp(progress, start.z, landing.z));
            }
            double progress = ease(tick - LIFT_TICKS - CROSS_TICKS, TICKS - LIFT_TICKS - CROSS_TICKS);
            return new Vec3(landing.x, Mth.lerp(progress, lip, landing.y), landing.z);
        }

        private static double ease(int tick, int duration) {
            double progress = Mth.clamp(tick / (double) duration, 0, 1);
            return progress * progress * (3 - 2 * progress);
        }
    }
}
