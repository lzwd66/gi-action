package giaction.mixin;

import giaction.interaction.InteractionNetwork;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
abstract class InteractionHandMixin {
    @Inject(method = "getItemBySlot", at = @At("HEAD"), cancellable = true)
    private void giaction$interactionSlot(EquipmentSlot slot, CallbackInfoReturnable<ItemStack> callback) {
        if ((slot == EquipmentSlot.MAINHAND || slot == EquipmentSlot.OFFHAND)
                && InteractionNetwork.usesEmptyHand((Player) (Object) this)) {
            callback.setReturnValue(ItemStack.EMPTY);
        }
    }

    @Inject(method = "setItemSlot", at = @At("HEAD"), cancellable = true)
    private void giaction$protectInventory(EquipmentSlot slot, ItemStack stack, CallbackInfo callback) {
        var player = (Player) (Object) this;
        if ((slot == EquipmentSlot.MAINHAND || slot == EquipmentSlot.OFFHAND)
                && InteractionNetwork.usesEmptyHand(player)) {
            if (!stack.isEmpty()) {
                player.getInventory().placeItemBackInInventory(stack);
            }
            callback.cancel();
        }
    }
}
