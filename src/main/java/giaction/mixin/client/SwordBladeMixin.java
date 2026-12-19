package giaction.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import giaction.attack.sword_common_1.client.SwordBlade;
import giaction.character.traveler_light.client.LightGreatsword;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandLayer.class)
abstract class SwordBladeMixin {
    @Shadow @Final private ItemInHandRenderer itemInHandRenderer;

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
            at = @At("HEAD"), cancellable = true)
    private void giaction$blade(PoseStack pose, MultiBufferSource buffers, int light, LivingEntity entity,
                                float stride, float strength, float frame, float age, float yaw, float pitch, CallbackInfo ci) {
        if (entity instanceof AbstractClientPlayer player
                && ((ItemInHandLayer<?, ?>) (Object) this).getParentModel() instanceof PlayerModel<?> model
                && (LightGreatsword.draw(player, model, pose, buffers, frame)
                    || SwordBlade.draw(player, model, itemInHandRenderer, pose, buffers, light, frame))) {
            ci.cancel();
        }
    }
}
