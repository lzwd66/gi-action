package giaction.mixin;

import giaction.element.Reactions;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
abstract class FreezeMovementMixin {
    @Inject(method = "move", at = @At("HEAD"), cancellable = true)
    private void giaction$freeze(MoverType type, Vec3 displacement, CallbackInfo ci) {
        if ((Object)this instanceof LivingEntity mob && Reactions.frozen(mob)) {
            mob.setDeltaMovement(Vec3.ZERO);
            ci.cancel();
        }
    }
}

@Mixin(Mob.class)
abstract class FreezeAiMixin {
    @Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true)
    private void giaction$freezeAi(CallbackInfo ci) {
        if (Reactions.frozen((Mob)(Object)this)) ci.cancel();
    }
}
