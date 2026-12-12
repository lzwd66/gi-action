package giaction.movement;

import giaction.GIAction;
import giaction.weapon.WeaponDefinition;
import giaction.world.MobStats;
import giaction.world.TargetRules;
import giaction.world.WorldLevel;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;

final class CombatTargeting {
    private static final ResourceKey<DamageType> STRIKE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID, "strike"));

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
        return MobStats.appliesTo(mob) && mob.isAlive() && mob.isAttackable() && !mob.isSpectator()
                && !WorldLevel.get(player.server).rules(true).matches(player, mob);
    }

    private static boolean candidate(ServerPlayer player, LivingEntity mob, double range) {
        return !TargetRules.friendly(mob) && mob.getBoundingBox().distanceToSqr(player.position()) <= range * range
                && allowed(player, mob) && !player.isAlliedTo(mob)
                && !WorldLevel.get(player.server).rules(false).matches(player, mob);
    }

    // Acquire once per swing. Keep that target through the windup to avoid flipping between two mobs.
    static void aim(ServerPlayer player, WeaponDefinition.Type type, boolean acquire) {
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

    static void strike(ServerPlayer player, TravelerAttack stage) {
        boolean impact = stage == TravelerAttack.IMPACT;
        double reach = impact ? 4.8 : stage == TravelerAttack.CHARGED ? 5.5 : 5;
        double halfAngle = switch (stage) {
            case HIT_3 -> 32;
            case HIT_4 -> 68;
            case HIT_5 -> 85;
            case CHARGED -> 75;
            default -> 55;
        };
        Vec3 origin = player.position().add(0, 1, 0);
        Vec3 forward = ActionMotion.forward(ActionMotion.of(player).giaction$facing());
        var source = new DamageSource(player.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(STRIKE), player);
        for (var mob : player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(reach))) {
            if (mob.getBoundingBox().distanceToSqr(origin) > reach * reach || !allowed(player, mob)) continue;
            Vec3 delta = mob.position().subtract(origin);
            if (!impact && forward.dot(delta) + mob.getBbWidth() * 0.5
                    < delta.horizontalDistance() * Math.cos(Math.toRadians(halfAngle))) continue;
            mob.hurt(source, 1F);
        }
    }
}
