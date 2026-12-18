package giaction.mixin;

import giaction.world.PlayerStagger;
import giaction.element.ReactionDamage;
import org.spongepowered.asm.mixin.Shadow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.entity.monster.Zoglin;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.monster.hoglin.HoglinBase;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.enchantment.ProtectionEnchantment;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

// Gate only attack impulses. Ordinary collisions, shield recoil and player movement stay vanilla.
@Mixin(LivingEntity.class)
abstract class HurtImpulseMixin implements ReactionDamage.BurnTarget {
    @Shadow protected float lastHurt;

    // Periodic pulses must not restart lava's vanilla hit cooldown or reduce its next hit.
    @Override public void giaction$burn(ReactionDamage source, float amount) {
        LivingEntity target = (LivingEntity) (Object) this;
        int cooldown = target.invulnerableTime;
        float previous = lastHurt;
        try {
            target.hurt(source, amount);
        } finally {
            target.invulnerableTime = cooldown;
            lastHurt = previous;
        }
    }

    // Forge 1.20.1 hurt(): after actuallyHurt, the fresh-hit flag gates the damage
    // packet, impact, directional animation and sound. Leave combat bookkeeping intact.
    @ModifyVariable(method = "hurt", at = @At(value = "LOAD", ordinal = 0), index = 6)
    private boolean giaction$feedback(boolean fresh, DamageSource source, float amount) {
        return fresh && (!PlayerStagger.silent(source) || ((LivingEntity) (Object) this).isDeadOrDying());
    }

    @Redirect(method = "hurt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;knockback(DDD)V"))
    private void giaction$hurtImpulse(LivingEntity victim, double power, double x, double z,
                                      DamageSource source, float amount) {
        if (PlayerStagger.silent(source)) return;
        if (PlayerStagger.allows(victim)) victim.knockback(power, x, z);
    }
}

@Mixin(Mob.class)
abstract class MeleeImpulseMixin {
    @Redirect(method = "doHurtTarget", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;knockback(DDD)V"))
    private void giaction$mobImpulse(LivingEntity victim, double power, double x, double z) {
        if (PlayerStagger.allows(victim)) victim.knockback(power, x, z);
    }
}

@Mixin(Player.class)
abstract class PlayerImpulseMixin {
    @Redirect(method = "attack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;knockback(DDD)V", ordinal = 0))
    private void giaction$primaryImpulse(LivingEntity victim, double power, double x, double z) {
        if (PlayerStagger.allows(victim)) victim.knockback(power, x, z);
    }

    // Vanilla sweeps push before hurt. Defer the player-only impulse until that hit is resolved.
    @Redirect(method = "attack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;knockback(DDD)V", ordinal = 1))
    private void giaction$deferSweep(LivingEntity victim, double power, double x, double z) {
        if (!(victim instanceof ServerPlayer)) victim.knockback(power, x, z);
    }

    @Redirect(method = "attack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean giaction$sweep(LivingEntity victim, DamageSource source, float amount) {
        boolean hit = victim.hurt(source, amount);
        if (hit && victim instanceof ServerPlayer && PlayerStagger.allows(victim)) {
            float angle = ((Player) (Object) this).getYRot() * Mth.DEG_TO_RAD;
            victim.knockback(0.4F, Mth.sin(angle), -Mth.cos(angle));
        }
        return hit;
    }
}

@Mixin(AbstractArrow.class)
abstract class ArrowImpulseMixin {
    @Redirect(method = "onHitEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;push(DDD)V"))
    private void giaction$arrowImpulse(LivingEntity victim, double x, double y, double z) {
        if (PlayerStagger.allows(victim)) victim.push(x, y, z);
    }
}

@Mixin(IronGolem.class)
abstract class GolemImpulseMixin {
    @Redirect(method = "doHurtTarget", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"))
    private void giaction$launch(Entity victim, Vec3 velocity) {
        if (PlayerStagger.allows(victim)) victim.setDeltaMovement(velocity);
    }
}

@Mixin(Explosion.class)
abstract class ExplosionImpulseMixin {
    // This multiplier feeds both the server velocity and the explosion packet.
    @Redirect(method = "explode", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/enchantment/ProtectionEnchantment;getExplosionKnockbackAfterDampener(Lnet/minecraft/world/entity/LivingEntity;D)D"))
    private double giaction$blast(LivingEntity victim, double power) {
        if (PlayerStagger.blocked(victim)) return 0;
        Entity source = ((Explosion) (Object) this).getDirectSourceEntity();
        if (!(source instanceof Creeper || source instanceof PrimedTnt) && !PlayerStagger.allows(victim)) return 0;
        return ProtectionEnchantment.getExplosionKnockbackAfterDampener(victim, power);
    }
}

@Mixin({Hoglin.class, Zoglin.class})
abstract class HoglinImpulseMixin {
    @Redirect(method = "doHurtTarget", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/monster/hoglin/HoglinBase;hurtAndThrowTarget(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/LivingEntity;)Z"))
    private boolean giaction$throw(LivingEntity attacker, LivingEntity victim) {
        Vec3 before = victim.getDeltaMovement();
        boolean hit = HoglinBase.hurtAndThrowTarget(attacker, victim);
        if (hit && !attacker.isBaby() && !PlayerStagger.allows(victim)) victim.setDeltaMovement(before);
        return hit;
    }
}

@Mixin(Ravager.class)
abstract class RavagerImpulseMixin {
    @Redirect(method = "roar", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/monster/Ravager;strongKnockback(Lnet/minecraft/world/entity/Entity;)V"))
    private void giaction$roar(Ravager attacker, Entity victim) {
        if (PlayerStagger.allows(victim)) strongKnockback(victim);
    }

    @org.spongepowered.asm.mixin.Shadow protected abstract void strongKnockback(Entity victim);
}
