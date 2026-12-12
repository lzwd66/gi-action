package giaction.mixin;

import giaction.movement.ActionMotion;
import giaction.world.ActionFoodData;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FoodData.class)
abstract class ActionFoodDataMixin implements ActionFoodData {
    @Unique private Player giaction$player;

    @Override
    public void giaction$bindPlayer(Player player) {
        giaction$player = player;
    }

    @Unique
    private boolean giaction$active() {
        return giaction$player != null && ActionMotion.of(giaction$player).giaction$active();
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void giaction$pauseHunger(Player player, CallbackInfo callback) {
        giaction$bindPlayer(player);
        if (giaction$active()) {
            callback.cancel();
        }
    }

    @Inject(method = "eat(IF)V", at = @At("HEAD"), cancellable = true)
    private void giaction$ignoreSaturationEffect(int nutrition, float saturation, CallbackInfo callback) {
        if (giaction$active()) {
            callback.cancel();
        }
    }

    @Inject(method = {"getFoodLevel", "getLastFoodLevel"}, at = @At("HEAD"), cancellable = true)
    private void giaction$fixedFoodLevel(CallbackInfoReturnable<Integer> callback) {
        if (giaction$active()) {
            callback.setReturnValue(20);
        }
    }

    @Inject(method = {"getSaturationLevel", "getExhaustionLevel"}, at = @At("HEAD"), cancellable = true)
    private void giaction$fixedSaturationAndExhaustion(CallbackInfoReturnable<Float> callback) {
        if (giaction$active()) {
            callback.setReturnValue(0F);
        }
    }

    @Inject(method = "needsFood", at = @At("HEAD"), cancellable = true)
    private void giaction$full(CallbackInfoReturnable<Boolean> callback) {
        if (giaction$active()) {
            callback.setReturnValue(false);
        }
    }

    @Inject(method = "setFoodLevel", at = @At("HEAD"), cancellable = true)
    private void giaction$preserveFoodLevel(int food, CallbackInfo callback) {
        if (giaction$active()) {
            callback.cancel();
        }
    }

    @Inject(method = {"setSaturation", "setExhaustion", "addExhaustion"}, at = @At("HEAD"), cancellable = true)
    private void giaction$preserveSaturationAndExhaustion(float value, CallbackInfo callback) {
        if (giaction$active()) {
            callback.cancel();
        }
    }
}
