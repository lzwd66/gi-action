package giaction.mixin;

import giaction.movement.ActionMotion;
import giaction.party.PartyDeath;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
abstract class PartyDeathMixin {
    @Inject(method="die",at=@At("HEAD"),cancellable=true)
    private void giaction$delayDeath(DamageSource source,CallbackInfo ci) {
        if (PartyDeath.begin((ServerPlayer)(Object)this,source)) ci.cancel();
    }
}

@Mixin(LivingEntity.class)
abstract class PartyTotemMixin {
    @Inject(method="checkTotemDeathProtection",at=@At("HEAD"),cancellable=true)
    private void giaction$noTotem(DamageSource source,CallbackInfoReturnable<Boolean> ci) {
        if ((Object)this instanceof Player p && ActionMotion.of(p).giaction$active()) ci.setReturnValue(false);
    }

    @Inject(method="setHealth",at=@At("HEAD"),cancellable=true)
    private void giaction$holdHealth(float hp,CallbackInfo ci) {
        if ((Object)this instanceof ServerPlayer p && PartyDeath.down(p)) ci.cancel();
    }
}
