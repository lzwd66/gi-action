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

    @Inject(method = "handleMovePlayer", at = @At("TAIL"))
    private void giaction$allowSlowGlide(ServerboundMovePlayerPacket packet, CallbackInfo callback) {
        if (ActionMotion.of(player).giaction$gliding() && ActionMotion.canGlide(player, false)) {
            clientIsFloating = false;
        }
    }
}
