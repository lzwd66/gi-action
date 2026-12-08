package giaction.world;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;

import java.util.Optional;
import java.util.UUID;
import java.util.function.IntSupplier;

public interface MobStats {
    int BASE_LEVEL = 20;
    int MAX_COOP_PLAYERS = 5;

    static boolean appliesTo(LivingEntity entity) {
        return !(entity instanceof Player || entity instanceof ArmorStand);
    }

    static MobStats of(LivingEntity entity) {
        return (MobStats) entity;
    }

    static float maxHealth(double vanillaHealth, int level, int players) {
        double coop = 1 + 0.5 * (Math.min(Math.max(1, players), MAX_COOP_PLAYERS) - 1);
        double scaled = vanillaHealth * Math.pow(3, (level - (double) BASE_LEVEL) / 30) * coop;
        // Preserve the existing rounding rule of one GI mob health unit.
        double rounded = HealthUnits.MOB.vanilla(Math.max(1, Math.ceil(HealthUnits.MOB.display(scaled))));
        return (float) Math.min(rounded, Float.MAX_VALUE);
    }

    static double attackMultiplier(int level) {
        return Math.pow(2, (level - 20.0) / 30);
    }

    static double lootMultiplier(int level) {
        return Math.pow(2, (level - 20.0) / 40);
    }

    int giaction$level();

    int giaction$coopPlayers();

    Optional<UUID> giaction$targetPlayer();

    Optional<UUID> giaction$bossEvent();

    boolean giaction$isLandingDamage(DamageSource source);

    void giaction$initialize(IntSupplier randomLevel, boolean loadedFromDisk, int players);

    void giaction$update(int players, Optional<UUID> targetPlayer, Optional<UUID> bossEvent);
}
