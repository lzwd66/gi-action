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
import net.minecraftforge.event.entity.living.LivingHurtEvent;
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
    static final String KEY = "GIActionAura";
    private static final Set<LivingEntity> PENDING_SYNC = new LinkedHashSet<>();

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
        if (target.level().isClientSide || !target.isAlive() || !(units > 0) || element == GEO || element == NEUTRAL)
            return new ElementGauge.Result(NONE, 1);
        long now = target.level().getGameTime();
        var layers = data(target);
        var gauge = new ElementGauge(layers);
        advance(target, layers, gauge, now);
        if (element == ANEMO) {
            var spread = gauge.swirl(units, now);
            if (!spread.isEmpty()) {
                sync(target, layers);
                DamageNumbers.label(target, SWIRL);
                ReactionDamage.spread(target, SWIRL, source, spread);
            }
            return new ElementGauge.Result(NONE, 1);
        }
        var result = gauge.apply(element, units, now, (element == CRYO || element == HYDRO) && immune(target), simultaneous);
        if (gauge.charged(now) && (element == HYDRO || element == ELECTRO))
            layers.put("ShockSource", source.save());
        sync(target, layers);
        if (result.reaction() != NONE) DamageNumbers.label(target, result.reaction());
        for (var effect : result.effects()) {
            DamageNumbers.label(target, effect);
            if (effect == OVERLOADED || effect == SUPERCONDUCT || effect == ELECTRO_CHARGED)
                ReactionDamage.trigger(target, effect, source);
        }
        if (gauge.frozen(now) > 0) stop(target);
        return result;
    }

    private static void advance(LivingEntity target, CompoundTag layers, ElementGauge gauge, long now) {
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
        var layers = data(target);
        var gauge = new ElementGauge(layers);
        long now = target.level().getGameTime();
        double amount = gauge.frozen(now);
        gauge.ice(now, 0);
        sync(target, layers);
        if (amount < .5) return;
        ReactionDamage.trigger(target, SHATTER, Origin.player(caster, ServerParty.combatParty(caster)));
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
        if (target.getPersistentData().contains(KEY)) {
            var layers = data(target);
            var gauge = new ElementGauge(layers);
            advance(target, layers, gauge, now);
            if (gauge.frozen(now) > 0) {
                if (immune(target)) {
                    gauge.ice(now, 0);
                    sync(target, layers);
                } else target.setDeltaMovement(0, 0, 0);
            }
        }
        if (now % 10 == 0 && target.level().isRainingAt(target.blockPosition()))
            ElementCombat.apply(target, HYDRO, 2);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void lava(LivingHurtEvent event) {
        var target = event.getEntity();
        if (target.level().isClientSide || event.getAmount() <= 0 || !event.getSource().is(DamageTypes.LAVA)) return;
        var result = ElementCombat.apply(target, PYRO, 2);
        event.setAmount((float)(event.getAmount() * amplification(result, 50)));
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
