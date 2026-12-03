package giaction.weapon;

import net.minecraft.ChatFormatting;
import net.minecraft.locale.Language;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class WeaponItem extends Item {
    public static final String LEVEL_TAG = "Level";
    public static final String ASCENSION_TAG = "Ascension";
    public static final int MAX_ASCENSION = 6;

    private final WeaponDefinition definition;

    WeaponItem(WeaponDefinition definition) {
        super(new Properties().stacksTo(1));
        this.definition = definition;
    }

    public WeaponDefinition definition() {
        return definition;
    }

    public int level(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag == null ? 1 : Mth.clamp(tag.getInt(LEVEL_TAG), 1, definition.maxLevel());
    }

    public int ascension(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag == null ? 0 : Mth.clamp(tag.getInt(ASCENSION_TAG), 0, MAX_ASCENSION);
    }

    @Override
    public void verifyTagAfterLoad(CompoundTag tag) {
        int level = tag.contains(LEVEL_TAG, Tag.TAG_ANY_NUMERIC) ? tag.getInt(LEVEL_TAG) : 1;
        tag.putInt(LEVEL_TAG, Mth.clamp(level, 1, definition.maxLevel()));
        tag.putInt(ASCENSION_TAG, Mth.clamp(tag.getInt(ASCENSION_TAG), 0, MAX_ASCENSION));
    }

    @Override
    public @Nullable ICapabilityProvider initCapabilities(ItemStack stack, @Nullable CompoundTag capabilityData) {
        // Forge constructs stacks here, including plain /give stacks without an explicit tag.
        verifyTagAfterLoad(stack.getOrCreateTag());
        return null;
    }

    public ChatFormatting nameColor() {
        return switch (definition.rarity()) {
            case 5 -> ChatFormatting.GOLD;
            case 4 -> ChatFormatting.LIGHT_PURPLE;
            case 3 -> ChatFormatting.BLUE;
            case 2 -> ChatFormatting.GREEN;
            default -> ChatFormatting.WHITE;
        };
    }

    @Override
    public Component getName(ItemStack stack) {
        return super.getName(stack).copy().withStyle(nameColor());
    }

    public String story(ItemStack stack) {
        return localizedText(stack, "description");
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level world, List<Component> lines, TooltipFlag flag) {
        int level = level(stack);
        int ascension = ascension(stack);
        var progress = Component.translatable("tooltip.giaction.weapon.level", level, definition.levelCap(ascension))
                .withStyle(ChatFormatting.GRAY);
        if (ascension > 0) {
            progress.append(Component.literal("  " + "⭐".repeat(ascension)).withStyle(ChatFormatting.GOLD));
        }
        lines.add(progress);
        lines.add(Component.translatable("tooltip.giaction.weapon.attack",
                definition.baseAttack(level, ascension)).withStyle(ChatFormatting.GRAY));

        WeaponDefinition.Secondary secondary = definition.secondary();
        if (secondary != null) {
            lines.add(Component.translatable("tooltip.giaction.weapon.secondary",
                    Component.translatable("tooltip.giaction.weapon.stat." + secondary.stat()),
                    secondary.displayAt(level)).withStyle(ChatFormatting.GRAY));
        }

        String skill = localizedText(stack, "skill");
        if (!skill.isEmpty()) {
            lines.add(Component.translatable("tooltip.giaction.weapon.skill").withStyle(ChatFormatting.AQUA));
            lines.add(Component.literal(skill).withStyle(ChatFormatting.GRAY));
        }
        if (!story(stack).isEmpty()) {
            lines.add(Component.translatable("tooltip.giaction.weapon.shift").withStyle(ChatFormatting.GRAY));
        }
    }

    private String localizedText(ItemStack stack, String section) {
        return Language.getInstance().getOrDefault(getDescriptionId(stack) + "." + section, "");
    }
}
