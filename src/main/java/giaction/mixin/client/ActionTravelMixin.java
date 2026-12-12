package giaction.mixin.client;

import giaction.client.ClientActionMotion;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
abstract class ActionTravelMixin {
    @Inject(method = "travel", at = @At("HEAD"), cancellable = true)
    private void giaction$travel(Vec3 input, CallbackInfo callback) {
        if (ClientActionMotion.travel((Player) (Object) this)) {
            callback.cancel();
        }
    }

    @ModifyVariable(method = "travel", at = @At("HEAD"), argsOnly = true)
    private Vec3 giaction$lockDashDirection(Vec3 input) {
        return ClientActionMotion.dashInput((Player) (Object) this, input);
    }
}
