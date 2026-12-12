package giaction.mixin;

import giaction.movement.ActionMotion;
import giaction.world.ActionFoodData;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(CakeBlock.class)
abstract class CakeFoodMixin {
    @Redirect(method = "eat", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/food/FoodData;eat(IF)V"))
    private static void giaction$consumeCake(FoodData food, int nutrition, float saturation,
                                            LevelAccessor level, BlockPos pos, BlockState state, Player player) {
        if (ActionMotion.of(player).giaction$active()) {
            ActionFoodData.healFromFood(player, nutrition, saturation);
        } else {
            food.eat(nutrition, saturation);
        }
    }
}
