package giaction.mixin.client;

import giaction.element.Reactions;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class BurningRendererMixin {
    @Inject(method = "displayFireAnimation", at = @At("RETURN"), cancellable = true)
    private void giaction$burning(CallbackInfoReturnable<Boolean> ci) {
        if (!ci.getReturnValue() && (Object)this instanceof LivingEntity mob && Reactions.burning(mob))
            ci.setReturnValue(true);
    }
}
