package giaction.element;

import giaction.GIAction;
import giaction.element.ReactionDamage.Origin;
import giaction.party.ServerParty;
import giaction.world.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.entity.EntityStruckByLightningEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.LinkedHashSet;
import java.util.Set;
import static giaction.element.Element.*;
import static giaction.element.ElementGauge.Reaction.*;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID)
public final class Reactions {
    public static final String KEY = "GIActionAura";
    private static final Set<LivingEntity> PENDING_SYNC = new LinkedHashSet<>();

    public static double fireProtectionResistance(LivingEntity target) {
        return .10 * fireProtection(target);
    }

    private static int fireProtection(LivingEntity target) {
        return EnchantmentHelper.getEnchantmentLevel(Enchantments.FIRE_PROTECTION, target);
    }

    private static CompoundTag data(LivingEntity target) {
        return target.getPersistentData().getCompound(KEY);
    }

    public static boolean frozen(LivingEntity target) {
        return target.getPersistentData().contains(KEY)
                && new ElementGauge(data(target)).frozen(target.level().getGameTime()) > 0;
    }

    static boolean wet(LivingEntity target) {
        return new ElementGauge(data(target)).remaining(HYDRO, target.level().getGameTime()) > 0;
    }

    private static boolean immune(LivingEntity target) {
        return MobStats.of(target).giaction$bossEvent().isPresent()
                || WorldLevel.get(target.level().getServer()).rules(TargetRules.Group.FREEZE).matches(null, target);
    }

    private static void sync(LivingEntity target, CompoundTag layers) {
        if (target.getPersistentData().getBoolean("GIConvertedFire") && !layers.contains("NativeFire")) {
            target.getPersistentData().remove("GIConvertedFire");
            target.clearFire();
        }
        target.getPersistentData().put(KEY, layers);
        // Subsequent reactions read the updated gauge immediately. Only defer the client snapshot.
        PENDING_SYNC.add(target);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void flushAuras(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || PENDING_SYNC.isEmpty()) return;
        for (var target : PENDING_SYNC) {
            if (!target.isRemoved()) {
                ElementNetwork.broadcast(target, new ElementNetwork.Aura(target.getId(), data(target).copy()));
            }
        }
        PENDING_SYNC.clear();
    }

    @SubscribeEvent
    public static void stop(ServerStoppedEvent event) {
        PENDING_SYNC.clear();
    }

    public static double amplification(ElementGauge.Result result, double em) {
        return result.factor() == 1 ? 1 : result.factor() * (1 + 2.78 * em / (em + 1400));
    }

    public static ElementGauge.Result apply(LivingEntity target, Element element, double units, Origin source) {
        return apply(target, element, units, source, false);
    }

    static ElementGauge.Result apply(LivingEntity target, Element element, double units, Origin source, boolean simultaneous) {
        if (target.level().isClientSide || !target.isAlive() || !(units > 0) || element == NEUTRAL)
            return new ElementGauge.Result(NONE, 1);
        long now = target.level().getGameTime();
        var layers = data(target);
        var gauge = new ElementGauge(layers, element == PYRO || element == DENDRO || layers.contains("Burn")
                ? fireProtection(target) : 0);
        advance(target, layers, gauge, now);
        if (element == GEO) {
            if (gauge.frozen(now) > 0) shatter(target, source);
            var shard = gauge.crystallize(units, now);
            if (shard != NEUTRAL) {
                sync(target, layers);
                DamageNumbers.label(target, CRYSTALLIZE);
                Crystals.spawn(target, shard, source);
                reacted(target, source, shard, element);
            }
            return new ElementGauge.Result(NONE, 1);
        }
        if (element == ANEMO) {
            var spread = gauge.swirl(units, now);
            if (!spread.isEmpty()) {
                sync(target, layers);
                DamageNumbers.label(target, SWIRL);
                for (var part : spread) reacted(target, source, part.element(), element);
                ReactionDamage.spread(target, SWIRL, source, spread);
            }
            return new ElementGauge.Result(NONE, 1);
        }
        var result = gauge.apply(element, units, now, (element == CRYO || element == HYDRO) && immune(target), simultaneous);
        if (layers.contains("NextFlame") && gauge.burning(now) && (element == PYRO || element == DENDRO)) {
            layers.put("BurnSource", source.save());
        }
        if (gauge.charged(now) && (element == HYDRO || element == ELECTRO))
            layers.put("ShockSource", source.save());
        sync(target, layers);
        for (int i = 0; i < result.cores(); i++) DendroCore.spawn(target, source);
        if (result.reaction() != NONE) DamageNumbers.label(target, result.reaction());
        for (var effect : result.effects()) {
            DamageNumbers.label(target, effect);
            if (effect == OVERLOADED || effect == SUPERCONDUCT || effect == ELECTRO_CHARGED)
                ReactionDamage.trigger(target, effect, source);
        }
        recordReactions(target, source, element, result);
        if (gauge.frozen(now) > 0) stop(target);
        return result;
    }

    /** A vanishing trigger budget is evaluated on a private gauge. Only instantaneous
     * products escape it. Never restore an old snapshot over nested reaction changes. */
    public static ElementGauge.Result eternal(LivingEntity target, Element element, Origin source) {
        long now = target.level().getGameTime();
        var layers = data(target);
        var probe = new ElementGauge(layers.copy());
        var none = new ElementGauge.Result(NONE, 1);
        double epsilon = 1e-6;
        if (element == GEO) {
            var shard = probe.crystallize(epsilon, now);
            if (shard != NEUTRAL) {
                layers.putLong("NextCrystal", now + 20);
                DamageNumbers.label(target, CRYSTALLIZE);
                Crystals.spawn(target, shard, source);
                reacted(target, source, shard, element);
            }
            return none;
        }
        if (element == ANEMO) {
            var parts = probe.swirl(epsilon, now);
            if (!parts.isEmpty()) {
                DamageNumbers.label(target, SWIRL);
                for (var part : parts) reacted(target, source, part.element(), element);
                ReactionDamage.spread(target, SWIRL, source, parts);
            }
            return none;
        }
        var result = probe.apply(element, epsilon, now);
        result.effects().remove(WET);
        for (int i=0; i<result.cores(); i++) DendroCore.spawn(target, source);
        if (result.reaction() != NONE) DamageNumbers.label(target, result.reaction());
        for (var effect : result.effects()) {
            DamageNumbers.label(target, effect);
            if (effect == OVERLOADED || effect == SUPERCONDUCT || effect == ELECTRO_CHARGED)
                ReactionDamage.trigger(target, effect, source);
        }
        recordReactions(target, source, element, result);
        return result;
    }

    private static void reacted(LivingEntity target, Origin source, Element aura, Element trigger) {
        giaction.character.traveler_light.TravelerCombat.reacted(target, source, aura, trigger);
    }

    private static void recordReactions(LivingEntity target, Origin source, Element trigger, ElementGauge.Result result) {
        var events = result.effects().clone();
        if (result.reaction() != NONE) events.add(result.reaction());
        for (var event : events) {
            Element base = switch (event) {
                case VAPORIZE -> trigger == PYRO ? HYDRO : PYRO;
                case MELT -> trigger == PYRO ? CRYO : PYRO;
                case FROZEN -> trigger == HYDRO ? CRYO : HYDRO;
                case OVERLOADED -> trigger == ELECTRO ? PYRO : ELECTRO;
                case SUPERCONDUCT -> trigger == ELECTRO ? CRYO : ELECTRO;
                case ELECTRO_CHARGED -> trigger == ELECTRO ? HYDRO : ELECTRO;
                case QUICKEN, AGGRAVATE, SPREAD -> trigger == ELECTRO ? DENDRO : ELECTRO;
                case BLOOM -> trigger == HYDRO ? DENDRO : HYDRO;
                case BURNING -> trigger == PYRO ? DENDRO : PYRO;
                default -> NEUTRAL;
            };
            if (base != NEUTRAL) reacted(target, source, base, trigger);
        }
    }

    private static void advance(LivingEntity target, CompoundTag layers, ElementGauge gauge, long now) {
        if (layers.contains("NextBurn")) {
            long end = layers.getLong("BurnUntil");
            // Weak Pyro reapplication has its own clock, independent of damage pulses.
            long flame = layers.getLong("NextFlame");
            if (flame > 0 && flame <= now && now < end) {
                layers.putLong("NextFlame", now + 40);
                gauge.apply(PYRO, 1, now);
                if (target.level() instanceof net.minecraft.server.level.ServerLevel level)
                    DendroCore.area(level, target.getBoundingBox().getCenter(), 1, 1, PYRO,
                            Origin.load(layers.getCompound("BurnSource")));
                sync(target, layers);
            }
            long next = layers.getLong("NextBurn");
            if (next <= now && next <= end) {
                int interval = ElementGauge.BURN_INTERVAL;
                long due = next + interval * ((Math.min(now, end) - next) / interval);
                layers.putLong("NextBurn", due + interval);
                ReactionDamage.trigger(target, BURNING, layers.contains("BurnSource")
                        ? Origin.load(layers.getCompound("BurnSource")) : Origin.naturalFire(target));
            }
            if (now >= end) {
                gauge.extinguish(now);
                sync(target, layers);
            }
        }
        if (!layers.contains("NextShock") || now < layers.getLong("NextShock")) return;
        if (!gauge.charged(now)) {
            layers.remove("NextShock");
            return;
        }
        var origin = Origin.load(layers.getCompound("ShockSource"));
        gauge.discharge(now);
        sync(target, layers);
        ReactionDamage.trigger(target, ELECTRO_CHARGED, origin);
    }

    public static void shatter(ServerPlayer caster, LivingEntity target) {
        if (!frozen(target)) return;
        shatter(target, Origin.player(caster, ServerParty.combatParty(caster)));
    }

    private static void shatter(LivingEntity target, Origin source) {
        var layers = data(target);
        var gauge = new ElementGauge(layers);
        long now = target.level().getGameTime();
        double amount = gauge.frozen(now);
        gauge.ice(now, 0);
        sync(target, layers);
        if (amount < .5) return;
        reacted(target, source, CRYO, NEUTRAL);
        ReactionDamage.trigger(target, SHATTER, source);
    }

    static void jump(ServerPlayer player) {
        if (player == null || !frozen(player)) return;
        var layers = data(player);
        new ElementGauge(layers).jump(player.level().getGameTime());
        sync(player, layers);
    }

    private static void stop(LivingEntity target) {
        target.setDeltaMovement(0, 0, 0);
        if (target instanceof ServerPlayer player) {
            giaction.movement.ServerActionMotion.cancelAttack(player);
            player.hurtMarked = true;
        }
    }

    @SubscribeEvent
    public static void tick(LivingEvent.LivingTickEvent event) {
        var target = event.getEntity();
        if (target.level().isClientSide || !target.isAlive() || target.isSpectator()) return;
        long now = target.level().getGameTime();
        int fire = target.getRemainingFireTicks();
        if (target instanceof Player player && player.isCreative() && fire > 0) {
            player.clearFire();
            fire = 0;
        }
        if (fire > 0 && !target.fireImmune()) {
            var layers = data(target);
            long until = now + fire;
            if (until != layers.getLong("NativeFire")) {
                var gauge = new ElementGauge(layers, fireProtection(target));
                var reaction = gauge.reactIgnition(now);
                if (reaction != NONE) {
                    target.clearFire();
                    fire = 0;
                    if (layers.contains("NativeFire")) gauge.extinguish(now);
                    DamageNumbers.label(target, reaction);
                } else {
                    if (gauge.ignite(now, until)) layers.remove("BurnSource");
                    target.getPersistentData().putBoolean("GIConvertedFire", true);
                }
                sync(target, layers);
            }
        }
        if (target.getPersistentData().contains(KEY)) {
            var layers = data(target);
            var gauge = new ElementGauge(layers, layers.contains("Burn") ? fireProtection(target) : 0);
            if (fire <= 0 && layers.getLong("NativeFire") > now) {
                layers.remove("NativeFire");
                if (layers.contains("NextFlame") && (gauge.remaining(DENDRO, now) > 0 || gauge.quicken(now) > 0))
                    gauge.ignite(now, 0);
                else gauge.extinguish(now);
                sync(target, layers);
            }
            advance(target, layers, gauge, now);
            if (gauge.frozen(now) > 0) {
                if (immune(target)) {
                    gauge.ice(now, 0);
                    sync(target, layers);
                } else target.setDeltaMovement(0, 0, 0);
            }
        }
        if (now % 10 == 0 && target.isInWaterRainOrBubble())
            ElementCombat.apply(target, HYDRO, 2);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void fire(LivingAttackEvent event) {
        var source = event.getSource();
        if (source.is(DamageTypes.IN_FIRE) || source.is(DamageTypes.ON_FIRE)) event.setCanceled(true);
    }

    public static boolean burning(LivingEntity target) {
        return target.getPersistentData().contains(KEY) && new ElementGauge(data(target)).burning(target.level().getGameTime());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void strike(EntityStruckByLightningEvent event) {
        if (event.getEntity() instanceof LivingEntity target && !target.level().isClientSide) {
            var bolt = event.getLightning();
            if (bolt.getCause() != null && WorldLevel.get(target.level().getServer())
                    .rules(TargetRules.Group.ATTACK).matches(bolt.getCause(), target)) return;
            if (target.getPersistentData().hasUUID("GILastBolt")
                    && target.getPersistentData().getUUID("GILastBolt").equals(bolt.getUUID())) return;
            target.getPersistentData().putUUID("GILastBolt", bolt.getUUID());
            if (bolt.getCause() == null) ElementCombat.apply(target, ELECTRO, 4);
            else apply(target, ELECTRO, 4, new Origin(bolt.getCause().getUUID(), "lightning", Origin.environment(target).level(), 50));
        }
    }

    @SubscribeEvent
    public static void attack(AttackEntityEvent event) {
        if (frozen(event.getEntity())) event.setCanceled(true);
    }
}
