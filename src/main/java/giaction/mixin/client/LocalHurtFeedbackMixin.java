package giaction.mixin.client;

import giaction.world.PlayerStagger;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LocalPlayer.class)
abstract class LocalHurtFeedbackMixin {
    // The health packet can start a second flash independently of the damage packet.
    // Treat the visual delta as zero, leaving the actual health argument untouched.
    @ModifyVariable(method = "hurtTo", at = @At("STORE"), index = 2)
    private float giaction$visualDelta(float delta) {
        return delta > 0 && ((PlayerStagger.Access) this).giaction$hurtFeedback() == PlayerStagger.SILENT
                ? 0 : delta;
    }
}
