package giaction.artifact;

import giaction.item.StoryItem;
import net.minecraft.ChatFormatting;
import net.minecraft.locale.Language;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class ArtifactItem extends Item implements StoryItem {
    public static final double CREATIVE_EXTRA_CHANCE = 0.34;
    private final Artifacts.SetDefinition set;
    private final ArtifactSlot slot;

    ArtifactItem(Artifacts.SetDefinition set, ArtifactSlot slot) {
        super(new Properties().stacksTo(1));
        this.set = set;
        this.slot = slot;
    }

    public ArtifactSlot slot() {
        return slot;
    }

    public int setId() {
        return set.id();
    }

    public Component setName() {
        return Component.translatable("artifact.giaction." + set.name());
    }

    public List<Integer> setThresholds() {
        return List.copyOf(set.bonuses());
    }

    public Component setEffect(int count) {
        return Component.translatable("artifact.giaction." + set.name() + ".bonus." + count);
    }

    public int rarity(ItemStack stack) {
        CompoundTag tag = stack.getTagElement("Artifact");
        if (tag == null || !tag.contains("Rarity", Tag.TAG_ANY_NUMERIC)) {
            return set.maxRarity();
        }
        return Mth.clamp(tag.getInt("Rarity"), set.minRarity(), set.maxRarity());
    }

    ItemStack template(int rarity) {
        ItemStack stack = new ItemStack(this);
        stack.getOrCreateTagElement("Artifact").putInt("Rarity", rarity);
        return stack;
    }

    public ItemStack create(int rarity, double extraChance, RandomSource random) {
        if (rarity < set.minRarity() || rarity > set.maxRarity()
                || !(extraChance >= 0 && extraChance <= 1)) {
            throw new IllegalArgumentException("Invalid artifact rarity or extra substat probability");
        }
        ItemStack stack = template(rarity);
        ArtifactData.roll(slot, rarity, extraChance, random).write(stack);
        return stack;
    }

    @Nullable
    public ArtifactData data(ItemStack stack) {
        return ArtifactData.read(stack, this);
    }

    public ArtifactData initialize(ItemStack stack, double extraChance, RandomSource random) {
        ArtifactData data = data(stack);
        if (data == null) {
            data = ArtifactData.roll(slot, rarity(stack), extraChance, random);
            data.write(stack);
        }
        return data;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level world, Entity entity, int index, boolean selected) {
        CompoundTag tag = stack.getTagElement("Artifact");
        if (!world.isClientSide && entity instanceof Player
                && (tag == null || !tag.contains("Main", Tag.TAG_STRING))) {
            initialize(stack, CREATIVE_EXTRA_CHANCE, world.getRandom());
        }
    }

    public static boolean locked(ItemStack stack) {
        CompoundTag tag = stack.getTagElement("Artifact");
        return stack.getItem() instanceof ArtifactItem && tag != null && tag.getBoolean("Locked");
    }

    public static void toggleLock(ItemStack stack) {
        stack.getOrCreateTagElement("Artifact").putBoolean("Locked", !locked(stack));
    }

    @Override
    public ChatFormatting tooltipNameColor(ItemStack stack) {
        return StoryItem.rarityColor(rarity(stack));
    }

    @Override
    public Component getName(ItemStack stack) {
        return super.getName(stack).copy().withStyle(tooltipNameColor(stack));
    }

    @Override
    public String story(ItemStack stack) {
        return Language.getInstance().getOrDefault(getDescriptionId(stack) + ".description", "");
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level world, List<Component> lines, TooltipFlag flag) {
        int rarity = rarity(stack);
        ArtifactData data = data(stack);
        int level = data == null ? 0 : data.level();
        lines.add(Component.literal("⭐".repeat(rarity)).withStyle(ChatFormatting.GOLD));
        var levelText = Component.literal("+" + level).withStyle(ChatFormatting.GRAY);
        if (level == ArtifactData.maxLevel(rarity)) {
            levelText.append(Component.literal(" ")
                    .append(Component.translatable("tooltip.giaction.artifact.max")).withStyle(ChatFormatting.GOLD));
        }
        lines.add(levelText);
        if (data == null) {
            lines.add(Component.translatable("tooltip.giaction.artifact.unrolled").withStyle(ChatFormatting.GRAY));
        } else {
            lines.add(statLine(data.main(), data.mainValue()).withStyle(ChatFormatting.BOLD));
            for (int i = 0; i < data.substats().size(); i++) {
                ArtifactData.Substat sub = data.substats().get(i);
                if (i < data.unlocked()) {
                    lines.add(statLine(sub.stat(), sub.value()).withStyle(ChatFormatting.GRAY));
                } else if (data.rarity() == 5 && i == 3) {
                    lines.add(Component.translatable("tooltip.giaction.artifact.inactive",
                            statLine(sub.stat(), sub.value())).withStyle(ChatFormatting.DARK_GRAY));
                }
            }
        }
        lines.add(Component.empty());
        lines.add(setName().copy().withStyle(ChatFormatting.GREEN));
        for (int count : set.bonuses()) {
            lines.add(Component.translatable("tooltip.giaction.artifact.set_bonus", count,
                    setEffect(count)).withStyle(ChatFormatting.GRAY));
        }
        if (!story(stack).isEmpty()) {
            lines.add(Component.translatable("tooltip.giaction.artifact.shift").withStyle(ChatFormatting.GRAY));
        }
    }

    private static MutableComponent statLine(ArtifactStat stat, double value) {
        return Component.translatable("tooltip.giaction.artifact.stat", stat.label(), stat.display(value));
    }
}
