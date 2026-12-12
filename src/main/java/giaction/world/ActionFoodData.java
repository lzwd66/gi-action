package giaction.world;

import net.minecraft.world.entity.player.Player;

public interface ActionFoodData {
    void giaction$bindPlayer(Player player);

    static void healFromFood(Player player, int nutrition, float saturationModifier) {
        if (!player.level().isClientSide) {
            double saturation = 2.0 * nutrition * saturationModifier;
            double recovery = HealthUnits.CHARACTER.vanilla(500.0 * nutrition)
                    + 0.02 * player.getMaxHealth() * saturation;
            if (recovery > 0) {
                player.heal((float) recovery);
            }
        }
    }
}
