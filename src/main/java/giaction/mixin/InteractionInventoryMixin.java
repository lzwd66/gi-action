package giaction.mixin;

import giaction.interaction.InteractionNetwork;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Inventory.class)
abstract class InteractionInventoryMixin {
    @Shadow @Final public Player player;

    @Inject(method = "getSelected", at = @At("HEAD"), cancellable = true)
    private void giaction$virtualSelectedSlot(CallbackInfoReturnable<ItemStack> callback) {
        if (InteractionNetwork.usesEmptyHand(player)) {
            callback.setReturnValue(ItemStack.EMPTY);
        }
    }
}
