package giaction.mixin;

import giaction.movement.ActionMotion;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class ActionLadderMixin {
    @Inject(method = "onClimbable", at = @At("HEAD"), cancellable = true)
    private void giaction$useActionLadder(CallbackInfoReturnable<Boolean> callback) {
        if (!((Object) this instanceof Player player) || !ActionMotion.of(player).giaction$active()) {
            return;
        }
        var pos = player.blockPosition();
        var state = player.level().getBlockState(pos);
        if (state.getBlock() instanceof LadderBlock
                || state.getBlock() instanceof TrapDoorBlock && state.getValue(TrapDoorBlock.OPEN)
                && player.level().getBlockState(pos.below()).getBlock() instanceof LadderBlock) {
            callback.setReturnValue(false);
        }
    }
}
