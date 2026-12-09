package giaction.weapon;

import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

public record WeaponProgress(WeaponDefinition definition, int level, int ascension) {
    private static final int[] EXPERIENCE = {20, 100, 500, 2000, 10_000, 20_000, 50_000};

    public static WeaponProgress of(ItemStack stack) {
        var item = (WeaponItem) stack.getItem();
        int level = item.level(stack);
        int ascension = item.ascension(stack);
        while (ascension < item.definition().maxAscension() && level > item.definition().levelCap(ascension)) {
            ascension++;
        }
        return new WeaponProgress(item.definition(), level, ascension);
    }

    public int cap() {
        return definition.levelCap(ascension);
    }

    public int availableLevels() {
        return Math.max(0, cap() - level);
    }

    public boolean canAscend() {
        return level == cap() && ascension < definition.maxAscension();
    }

    public int experiencePerLevel() {
        return EXPERIENCE[ascension] * definition.rarity() / 5;
    }

    public int fundsFor(int experience) {
        return (experience + 9) / 10;
    }

    public WeaponProgress advance(int levels) {
        return new WeaponProgress(definition, level + Mth.clamp(levels, 0, availableLevels()), ascension);
    }

    public WeaponProgress ascend() {
        return canAscend() ? new WeaponProgress(definition, level, ascension + 1) : this;
    }

    public int attack() {
        return definition.baseAttack(level, ascension);
    }

    public void write(ItemStack stack) {
        stack.getOrCreateTag().putInt(WeaponItem.LEVEL_TAG, level);
        stack.getOrCreateTag().putInt(WeaponItem.ASCENSION_TAG, ascension);
    }
}
