package giaction.world;

import giaction.GIAction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID)
public final class PlayerStagger {
    public interface Access {
        PlayerStagger giaction$stagger();
    }

    private static final double INF = 99999;
    private static final double RESISTANCE = 0.05;
    private double value;
    private boolean interrupted;

    private static PlayerStagger of(ServerPlayer player) {
        return ((Access) player).giaction$stagger();
    }

    public static boolean allows(Entity target) {
        return !(target instanceof ServerPlayer player) || of(player).interrupted;
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.START && event.player instanceof ServerPlayer player) {
            PlayerStagger meter = of(player);
            meter.value = Math.max(0, meter.value - 0.04);
            meter.interrupted = false;
        }
    }

    // Reset even for a blocked hit. Only damage accepted past vanilla invulnerability adds stagger.
    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void begin(LivingAttackEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) of(player).interrupted = false;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void damage(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getAmount() <= 0) return;
        DamageSource source = event.getSource();
        PlayerStagger meter = of(player);
        double base = strength(source);
        int bonus = source.getDirectEntity() instanceof AbstractArrow arrow ? arrow.getKnockback()
                : source.getDirectEntity() instanceof LivingEntity attacker && !source.is(DamageTypeTags.IS_EXPLOSION)
                ? EnchantmentHelper.getKnockbackBonus(attacker) : 0;
        if (source instanceof giaction.element.ReactionDamage hit) {
            if (hit.reaction != giaction.element.ElementGauge.Reaction.OVERLOADED) return;
            base = 1;
            bonus = 2;
        }
        meter.value += Math.max(0, base * (1 + bonus) - RESISTANCE);
        meter.interrupted = meter.value >= 1 - 1e-9;
        if (meter.interrupted) meter.value = 0;
    }

    static double strength(DamageSource source) {
        Entity direct = source.getDirectEntity();
        if (source.is(DamageTypeTags.IS_EXPLOSION)) {
            return direct instanceof Creeper || direct instanceof PrimedTnt ? INF : 0.3;
        }
        if (source.is(DamageTypeTags.IS_FIRE)) return 0;
        if (source.is(DamageTypes.DRAGON_BREATH)
                || direct instanceof AreaEffectCloud && source.getEntity() instanceof EnderDragon) return 0.6;
        if (direct instanceof EnderDragon) return INF;
        if (direct instanceof IronGolem) return 1.1;
        if (direct instanceof LivingEntity attacker && attacker.getMainHandItem().getItem() instanceof AxeItem) return 0.6;
        // Passive damage such as starvation and falling is not an attack.
        return direct != null || source.is(DamageTypeTags.IS_PROJECTILE) ? 0.3 : 0;
    }
}
