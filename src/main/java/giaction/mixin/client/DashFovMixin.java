package giaction.mixin.client;

import giaction.movement.ActionMotion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class DashFovMixin {
    @Shadow @Final private Minecraft minecraft;
    @Shadow private float fov;
    @Shadow private float oldFov;
    @Unique private boolean giaction$wasDashing;

    @Inject(method = "tickFov", at = @At("HEAD"), cancellable = true)
    private void giaction$holdDashFov(CallbackInfo callback) {
        var player = minecraft.player;
        boolean localCamera = player != null && minecraft.getCameraEntity() == player;
        boolean dashing = localCamera && ActionMotion.of(player).giaction$dashing();
        boolean hold = localCamera && (dashing || giaction$wasDashing);
        giaction$wasDashing = dashing;
        if (hold) {
            // Hold the last dynamic modifier, including the tick that receives the final attribute update.
            oldFov = fov;
            callback.cancel();
        }
    }
}
