package giaction.world;

import giaction.GIAction;
import giaction.party.ServerParty;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Optional;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID)
public final class MobStatsEvents {
    private static final int[] SPAWN_LEVELS = {5, 15, 25, 35, 50, 65, 75, 88, 100};

    private MobStatsEvents() {}

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel level && event.getEntity() instanceof LivingEntity entity
                && MobStats.appliesTo(entity)) {
            MobStats.of(entity).giaction$initialize(
                    () -> SPAWN_LEVELS[WorldLevel.get(level.getServer()).value() - 1] - 5 + entity.getRandom().nextInt(11),
                    event.loadedFromDisk(), coopPlayers(level, entity));
        }
    }

    @SubscribeEvent
    public static void onTick(LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (!(entity.level() instanceof ServerLevel level) || !MobStats.appliesTo(entity)) {
            return;
        }
        Optional<UUID> target = entity instanceof Mob mob && mob.getTarget() instanceof Player player
                ? Optional.of(player.getUUID()) : Optional.empty();
        MobStats.of(entity).giaction$update(coopPlayers(level, entity), target, bossEvent(entity));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void scaleDamage(LivingHurtEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || !(victim instanceof Player || MobStats.appliesTo(victim))
                || event.getAmount() <= 0 || event.getSource().is(DamageTypes.GENERIC_KILL)
                || MobStats.of(victim).giaction$isLandingDamage(event.getSource())) {
            return;
        }
        var owner = event.getSource().getEntity();
        int victimUnit = victim instanceof Player ? MobStats.PLAYER_HEALTH_UNIT : MobStats.MOB_HEALTH_UNIT;
        double amount = event.getAmount();
        // Owned damage uses the victim's display unit, so it cancels when converted back to engine health.
        if (owner instanceof ServerPlayer player) {
            amount *= MobStats.attackMultiplier(ServerParty.currentCharacterLevel(player));
        } else if (owner instanceof LivingEntity living) {
            amount *= MobStats.attackMultiplier(MobStats.of(living).giaction$level());
        } else {
            amount *= MobStats.PLAYER_HEALTH_UNIT / (double) victimUnit;
        }
        event.setAmount((float) Math.min(amount, Float.MAX_VALUE));
    }

    private static int coopPlayers(ServerLevel level, LivingEntity entity) {
        return entity instanceof Enemy
                ? Math.max(1, Math.min(MobStats.MAX_COOP_PLAYERS, level.getServer().getPlayerCount()))
                : 1;
    }

    private static Optional<UUID> bossEvent(LivingEntity entity) {
        if (entity instanceof WitherBoss wither) {
            return Optional.of(wither.bossEvent.getId());
        }
        if (entity instanceof EnderDragon dragon && dragon.getDragonFight() != null) {
            return Optional.of(dragon.getDragonFight().dragonEvent.getId());
        }
        return Optional.empty();
    }
}
