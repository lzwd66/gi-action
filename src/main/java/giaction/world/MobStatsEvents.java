package giaction.world;

import giaction.GIAction;
import giaction.artifact.ArtifactStat;
import giaction.element.Reactions;
import net.minecraft.tags.DamageTypeTags;
import giaction.movement.ActionMotion;
import giaction.party.PartyCharacter;
import giaction.party.ServerParty;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Skeleton;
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
    private static final double MOB_ENVIRONMENTAL_DAMAGE_MULTIPLIER = 0.2;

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
        if (event.getSource() instanceof CharacterHit || event.getSource() instanceof giaction.element.ReactionDamage) return; // Already resolved by the talent.
        double amount = event.getAmount();
        var trace = DamageDebug.begin(victim, event.getSource());
        if (trace != null) trace.vanilla(victim, amount);
        boolean fire = event.getSource().is(DamageTypeTags.IS_FIRE);
        double resistance = fire ? Reactions.fireProtectionResistance(victim) : 0;
        if (owner instanceof LivingEntity living) {
            int attackerLevel = combatLevel(living);
            if (!(living instanceof Player)) {
                double attack = MobStats.attackMultiplier(attackerLevel);
                amount *= attack;
                if (trace != null && attack != 1) trace.factor("mob", attack);
            }
            if (living instanceof Skeleton) {
                amount /= 3.0;
                if (trace != null) trace.factor("skeleton", 1.0 / 3);
            }
            double defense = 1;
            if (victim instanceof ServerPlayer player) {
                var party = ServerParty.combatParty(player);
                var character = ActionMotion.of(player).giaction$active() ? party.selected() : PartyCharacter.TRAVELER_LIGHT;
                if (character != null && party.levels().owns(character)) {
                    defense = DamageFormula.playerDefense(giaction.party.CombatPanel.defense(player,party,character).total(ArtifactStat.DEF), attackerLevel);
                }
            } else if (MobStats.appliesTo(victim)) {
                defense = DamageFormula.monsterDefense(MobStats.of(victim).giaction$level(), attackerLevel, 0, 0);
                resistance += .1;
            }
            amount *= defense;
            if (trace != null && defense != 1) trace.factor("defense", defense);
        } else if (!(victim instanceof Player) && !event.getSource().is(DamageTypes.LAVA)) {
            amount *= MOB_ENVIRONMENTAL_DAMAGE_MULTIPLIER;
            if (trace != null) trace.factor("environment", MOB_ENVIRONMENTAL_DAMAGE_MULTIPLIER);
        }
        double physical = 1;
        if (victim.getPersistentData().getLong("GISuperconduct") > victim.level().getGameTime()
                && (event.getSource().is(DamageTypes.PLAYER_ATTACK) || event.getSource().is(DamageTypes.MOB_ATTACK)
                || event.getSource().is(DamageTypes.ARROW) || event.getSource().is(DamageTypes.TRIDENT))) {
            double baseRes = victim instanceof Player ? 0 : .1;
            physical = DamageFormula.resistance(baseRes - .4) / DamageFormula.resistance(baseRes);
            amount *= physical;
        }
        if (victim instanceof ServerPlayer p && ActionMotion.of(p).giaction$active()) {
            var active = ServerParty.combatParty(p).selected();
            var source = event.getSource();
            if (active == PartyCharacter.PYRO && fire
                    || active == PartyCharacter.CRYO && source.is(DamageTypes.FREEZE)
                    || active == PartyCharacter.ELECTRO && source.is(DamageTypes.LIGHTNING_BOLT)
                    || active == PartyCharacter.HYDRO && source.is(DamageTypes.DROWN)) resistance += .2;
        }
        double resist = DamageFormula.resistance(resistance);
        amount *= resist;
        if (trace != null && resist * physical != 1) trace.factor("resistance", resist * physical);
        event.setAmount((float) Math.min(amount, Float.MAX_VALUE));
    }

    private static int combatLevel(LivingEntity entity) {
        if (entity instanceof ServerPlayer player) {
            var party = ServerParty.combatParty(player);
            var character = ActionMotion.of(player).giaction$active() ? party.selected() : PartyCharacter.TRAVELER_LIGHT;
            return character == null ? 1 : party.levels().level(character);
        }
        return MobStats.of(entity).giaction$level();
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
