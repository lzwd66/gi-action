package giaction.mixin;

import giaction.movement.ActionMotion;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class GlideMovementListenerMixin {
    @Shadow public ServerPlayer player;
    @Shadow private boolean clientIsFloating;

    @Inject(method = "handleMovePlayer", at = @At("HEAD"), cancellable = true)
    private void giaction$holdPosition(ServerboundMovePlayerPacket packet, CallbackInfo ci) {
        if (player.server.isSameThread() && giaction.element.Reactions.frozen(player)) {
            float yaw = packet.getYRot(player.getYRot()), pitch = packet.getXRot(player.getXRot());
            if (!Float.isFinite(yaw) || !Float.isFinite(pitch)) return;
            player.setYRot(yaw);
            player.setXRot(net.minecraft.util.Mth.clamp(pitch, -90F, 90F));
            clientIsFloating = false;
            ci.cancel();
        }
    }

    @Inject(method = "handleMovePlayer", at = @At("TAIL"))
    private void giaction$allowSlowGlide(ServerboundMovePlayerPacket packet, CallbackInfo callback) {
        if (ActionMotion.of(player).giaction$gliding() && ActionMotion.canGlide(player, false)) {
            clientIsFloating = false;
        }
    }
}
