package giaction.mixin.client;

import giaction.client.ActionPlayerAnimation;
import giaction.client.ClientActionMotion;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerModel.class)
abstract class ActionPlayerModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void giaction$animate(LivingEntity entity, float stride, float strength, float age,
                                 float headYaw, float headPitch, CallbackInfo callback) {
        if (entity instanceof Player player && ClientActionMotion.animates(player)) {
            ActionPlayerAnimation.pose((PlayerModel<?>) (Object) this, player, stride, strength, age);
        }
    }
}
