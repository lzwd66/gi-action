package giaction.item;

import net.minecraft.ChatFormatting;
import net.minecraft.world.item.ItemStack;

public interface StoryItem {
    String story(ItemStack stack);

    ChatFormatting tooltipNameColor(ItemStack stack);

    static ChatFormatting rarityColor(int rarity) {
        return switch (rarity) {
            case 5 -> ChatFormatting.GOLD;
            case 4 -> ChatFormatting.LIGHT_PURPLE;
            case 3 -> ChatFormatting.BLUE;
            case 2 -> ChatFormatting.GREEN;
            default -> ChatFormatting.WHITE;
        };
    }
}
