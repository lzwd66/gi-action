package giaction.attack.sword_common_1;

import giaction.movement.ActionMotion;
import giaction.attack.sword_common_1.SwordStage;
import giaction.weapon.WeaponDefinition;
import giaction.world.MobStats;
import net.minecraft.util.Mth;
import giaction.world.TargetRules;
import giaction.world.WorldLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;

public final class SwordTargeting {
    private static double radius(WeaponDefinition.Type type) {
        return switch (type) {
            case SWORD -> 10;
            case CLAYMORE -> 9;
            case POLEARM -> 12;
            case CATALYST -> 15;
            case BOW -> 20;
        };
    }

    private static boolean allowed(ServerPlayer player, LivingEntity mob) {
        return mob != player && mob.isAlive() && mob.isAttackable() && !mob.isSpectator()
                && !WorldLevel.get(player.server).rules(TargetRules.Group.ATTACK).matches(player, mob);
    }

    private static boolean candidate(ServerPlayer player, LivingEntity mob, double range) {
        return !TargetRules.friendly(mob) && mob.getBoundingBox().distanceToSqr(player.position()) <= range * range
                && allowed(player, mob) && !player.isAlliedTo(mob)
                && !WorldLevel.get(player.server).rules(TargetRules.Group.LOCK).matches(player, mob);
    }

    // Acquire once per swing. Keep that target through the windup to avoid flipping between two mobs.
    public static void aim(ServerPlayer player, WeaponDefinition.Type type, boolean acquire) {
        var motion = ActionMotion.of(player);
        double range = radius(type);
        LivingEntity target = null;
        if (!acquire && player.level().getEntity(motion.giaction$targetId()) instanceof LivingEntity current
                && candidate(player, current, range)) {
            target = current;
        } else if (acquire || motion.giaction$targetId() >= 0) {
            target = player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(range),
                    mob -> candidate(player, mob, range)).stream()
                    .min(Comparator.comparingDouble(mob -> mob.getBoundingBox().distanceToSqr(player.position())))
                    .orElse(null);
        }
        motion.giaction$setTargetId(target == null ? -1 : target.getId());
        if (target != null) {
            Vec3 delta = target.position().subtract(player.position());
            if (delta.horizontalDistanceSqr() > 0.0001) motion.giaction$setFacing(ActionMotion.facing(delta));
        }
    }

    // Heights are relative to the player's attack origin, one metre above the feet.
    private record Sweep(double inner, double radius, double degrees, double below, double above) {
        Vec3 contact(Vec3 origin, Vec3 forward, AABB box) {
            if (box.maxY < origin.y - below || box.minY > origin.y + above) return null;
            double minX = box.minX - origin.x, maxX = box.maxX - origin.x;
            double minZ = box.minZ - origin.z, maxZ = box.maxZ - origin.z;
            double x = Mth.clamp(0.0, minX, maxX), z = Mth.clamp(0.0, minZ, maxZ);
            double d2 = x * x + z * z;
            if (d2 > radius * radius) return null;
            double y = Mth.clamp(origin.y, box.minY, box.maxY);
            double half = Math.toRadians(degrees / 2);
            double cos = Math.cos(half), sin = Math.sin(half);
            if (d2 <= inner * inner || x * forward.x + z * forward.z >= Math.sqrt(d2) * cos) {
                return new Vec3(origin.x + x, y, origin.z + z);
            }
            // Clip both radial edges against the box, returning a point inside the actual overlap.
            for (int sign : new int[]{-1, 1}) {
                double dx = forward.x * cos - sign * forward.z * sin;
                double dz = forward.z * cos + sign * forward.x * sin;
                double near = 0, far = radius;
                if (Math.abs(dx) < 1e-10) {
                    if (minX > 0 || maxX < 0) continue;
                } else {
                    near = Math.max(near, Math.min(minX / dx, maxX / dx));
                    far = Math.min(far, Math.max(minX / dx, maxX / dx));
                }
                if (Math.abs(dz) < 1e-10) {
                    if (minZ > 0 || maxZ < 0) continue;
                } else {
                    near = Math.max(near, Math.min(minZ / dz, maxZ / dz));
                    far = Math.min(far, Math.max(minZ / dz, maxZ / dz));
                }
                if (near <= far) return new Vec3(origin.x + dx * near, y, origin.z + dz * near);
            }
            return null;
        }
    }

    private static final Sweep CHARGED_DOWN = new Sweep(1.8, 5.5, 220, 6, 6);
    private static final Sweep CHARGED_UP = new Sweep(2, 5.5, 240, 6, 6.5);
    private static final Sweep FINISHER = new Sweep(2.2, SwordStage.NORMAL_REACH, 260, 5.5, 5.5);

    public static void strike(ServerPlayer player, SwordStage stage, boolean alternate) {
        Sweep sweep = switch (stage) {
            case CHARGED -> alternate ? CHARGED_UP : CHARGED_DOWN;
            case HIT_5 -> FINISHER;
            case HIT_4 -> new Sweep(0, SwordStage.NORMAL_REACH, 136, 5, 5);
            case HIT_3 -> new Sweep(0, SwordStage.NORMAL_REACH, 64, 5, 5);
            case IMPACT -> new Sweep(4.8, 4.8, 360, 4.8, 4.8);
            default -> new Sweep(0, SwordStage.NORMAL_REACH, 110, 5, 5);
        };
        Vec3 origin = player.position().add(0, 1, 0);
        Vec3 forward = ActionMotion.forward(ActionMotion.of(player).giaction$facing());
        AABB search = new AABB(origin.x - sweep.radius, origin.y - sweep.below, origin.z - sweep.radius,
                origin.x + sweep.radius, origin.y + sweep.above, origin.z + sweep.radius).inflate(1e-6);
        var attack = SwordCommon1.attack(player, stage, alternate);
        for (var mob : player.level().getEntitiesOfClass(LivingEntity.class, search)) {
            Vec3 point = sweep.contact(origin, forward, mob.getBoundingBox());
            if (point == null || stage != SwordStage.CHARGED && stage != SwordStage.HIT_5
                    && point.distanceToSqr(origin) > sweep.radius * sweep.radius) continue;
            if (!allowed(player, mob)) continue;
            // Give successive cuts distinct anchors within the vertical overlap.
            if (stage != SwordStage.IMPACT) {
                var box = mob.getBoundingBox();
                double vertical = sweep.above;
                if (stage != SwordStage.CHARGED && stage != SwordStage.HIT_5) {
                    double horizontal = point.subtract(origin).horizontalDistanceSqr();
                    vertical = Math.sqrt(Math.max(0, sweep.radius * sweep.radius - horizontal));
                }
                double low = Math.max(box.minY, origin.y - Math.min(vertical, sweep.below));
                double high = Math.min(box.maxY, origin.y + vertical);
                double fraction = switch (stage) {
                    case CHARGED -> alternate ? .82 : .34;
                    case HIT_2, HIT_4 -> .42;
                    case HIT_3 -> .85;
                    default -> .68;
                };
                point = new Vec3(point.x, Mth.lerp(fraction, low, high), point.z);
            }
            if (stage == SwordStage.IMPACT) giaction.element.Reactions.shatter(player, mob);
            if (!(mob instanceof net.minecraft.world.entity.decoration.ArmorStand)) attack.hit(mob, point);
        }
    }

    public static void plunge(ServerPlayer player, AABB previous, java.util.Set<Integer> struck) {
        AABB path = player.getBoundingBox().minmax(previous);
        for (var mob : player.level().getEntitiesOfClass(LivingEntity.class, path)) {
            if (!struck.contains(mob.getId()) && allowed(player, mob)) {
                struck.add(mob.getId());
                giaction.element.Reactions.shatter(player, mob);
                if (mob instanceof net.minecraft.world.entity.decoration.ArmorStand) continue;
                SwordCommon1.attack(player, SwordStage.PLUNGE, false)
                        .hit(mob, path.intersect(mob.getBoundingBox()).getCenter());
            }
        }
    }
}
