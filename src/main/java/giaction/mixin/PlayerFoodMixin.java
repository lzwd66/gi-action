package giaction.mixin;

import giaction.movement.ActionMotion;
import giaction.world.ActionFoodData;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
abstract class PlayerFoodMixin {
    @Shadow protected FoodData foodData;

    @Inject(method = "tick", at = @At("HEAD"))
    private void giaction$bindFoodOnTick(CallbackInfo callback) {
        ((ActionFoodData) foodData).giaction$bindPlayer((Player) (Object) this);
    }

    @Inject(method = "getFoodData", at = @At("RETURN"))
    private void giaction$bindFoodOnAccess(CallbackInfoReturnable<FoodData> callback) {
        ((ActionFoodData) callback.getReturnValue()).giaction$bindPlayer((Player) (Object) this);
    }

    @Inject(method = "canEat", at = @At("HEAD"), cancellable = true)
    private void giaction$allowEatingWhenFull(boolean ignoreHunger, CallbackInfoReturnable<Boolean> callback) {
        var player = (Player) (Object) this;
        if (ActionMotion.of(player).giaction$active() && !player.isSpectator()) {
            callback.setReturnValue(true);
        }
    }

    @Inject(method = "eat", at = @At("HEAD"))
    private void giaction$healFromEatenItem(Level level, ItemStack stack, CallbackInfoReturnable<ItemStack> callback) {
        var player = (Player) (Object) this;
        if (!level.isClientSide && ActionMotion.of(player).giaction$active()) {
            var food = stack.getFoodProperties(player);
            if (food != null) {
                ActionFoodData.healFromFood(player, food.getNutrition(), food.getSaturationModifier());
            }
        }
    }

    @Redirect(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;heal(F)V"))
    private void giaction$skipPeacefulHealing(Player player, float amount) {
        if (!ActionMotion.of(player).giaction$active()) {
            player.heal(amount);
        }
    }
}
