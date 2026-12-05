package giaction.client.mixin;

import giaction.client.ClientPartyState;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractClientPlayer.class)
abstract class PartySkinMixin {
    @Inject(method = "getSkinTextureLocation", at = @At("HEAD"), cancellable = true)
    private void giaction$usePartySkin(CallbackInfoReturnable<ResourceLocation> result) {
        AbstractClientPlayer player = (AbstractClientPlayer) (Object) this;
        ResourceLocation skin = ClientPartyState.customSkin(player.getUUID());
        if (skin != null) {
            result.setReturnValue(skin);
        }
    }

    @Inject(method = "getModelName", at = @At("HEAD"), cancellable = true)
    private void giaction$useWideArms(CallbackInfoReturnable<String> result) {
        AbstractClientPlayer player = (AbstractClientPlayer) (Object) this;
        if (ClientPartyState.customSkin(player.getUUID()) != null) {
            result.setReturnValue("default");
        }
    }
}
