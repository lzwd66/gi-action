package giaction.mixin.client;

import giaction.client.CommonPlayerRig;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(PlayerRenderer.class)
abstract class ActionSwimRendererMixin {
    @Redirect(
            method = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFF)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/AbstractClientPlayer;getSwimAmount(F)F"))
    private float giaction$commonSwimTilt(AbstractClientPlayer player, float partialTick) {
        // The common rig already pitches and translates the whole swimming pose.
        return CommonPlayerRig.animates(player) ? 0 : player.getSwimAmount(partialTick);
    }
}
