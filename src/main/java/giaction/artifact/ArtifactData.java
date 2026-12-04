package giaction.artifact;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

public record ArtifactData(int rarity, int level, ArtifactStat main, int unlocked, List<Substat> substats) {
    private static final int[] CAPS = {4, 4, 12, 16, 20};
    private static final int[] BASE_XP = {1800, 3600, 7200, 28800, 100000};
    private static final int[] COSTS = {0, 256, 512, 768, 2560, 3200, 4800, 6400, 8000, 10000, 12800,
            16000, 24000, 32000, 64000, 96000, 128000, 256000, 384000, 512000, 640000};

    public ArtifactData {
        substats = List.copyOf(substats);
    }

    public static int maxLevel(int rarity) {
        return CAPS[rarity - 1];
    }

    public static int cost(int nextLevel) {
        return COSTS[nextLevel];
    }

    public double mainValue() {
        return mainValueAt(level);
    }

    public double mainValueAt(int target) {
        return main.mainValue(rarity, target);
    }

    public int levelTarget(boolean stage) {
        int next = stage ? (rarity < 3 ? maxLevel(rarity) : (level / 4 + 1) * 4) : level + 1;
        return Math.min(maxLevel(rarity), next);
    }

    public int spent() {
        int total = 0;
        for (int current = 1; current <= level; current++) {
            total += cost(current);
        }
        return total;
    }

    public int refund() {
        return spent() * 7 / 10;
    }

    public int salvageExperience() {
        return BASE_XP[rarity - 1] + refund();
    }

    static ArtifactData roll(ArtifactSlot slot, int rarity, double extraChance, RandomSource random) {
        ArtifactStat main = slot.rollMain(random);
        if (rarity < 3) {
            return new ArtifactData(rarity, 0, main, 0, List.of());
        }
        Set<ArtifactStat> used = EnumSet.of(main);
        List<Substat> rolled = new ArrayList<>(4);
        while (rolled.size() < 4) {
            ArtifactStat stat = drawSubstat(used, random);
            used.add(stat);
            rolled.add(new Substat(stat, stat.subRoll(rarity, random), 0));
        }
        int unlocked = rarity - 2 + (random.nextDouble() < extraChance ? 1 : 0);
        return new ArtifactData(rarity, 0, main, unlocked, rolled);
    }

    public ArtifactData advance(RandomSource random) {
        int next = level + 1;
        if (next > maxLevel(rarity)) {
            return this;
        }
        if (rarity < 3 || next % 4 != 0) {
            return new ArtifactData(rarity, next, main, unlocked, substats);
        }
        if (unlocked < substats.size()) {
            return new ArtifactData(rarity, next, main, unlocked + 1, substats);
        }
        int chosen = random.nextInt(substats.size());
        List<Substat> upgraded = new ArrayList<>(substats);
        Substat old = upgraded.get(chosen);
        upgraded.set(chosen, new Substat(old.stat, old.value + old.stat.subRoll(rarity, random), old.upgrades + 1));
        return new ArtifactData(rarity, next, main, unlocked, upgraded);
    }

    static ArtifactData read(ItemStack stack, ArtifactItem item) {
        CompoundTag tag = stack.getTagElement("Artifact");
        if (tag == null || !tag.contains("Main", Tag.TAG_STRING)) {
            return null;
        }
        int rarity = item.rarity(stack);
        int level = Mth.clamp(tag.getInt("Level"), 0, maxLevel(rarity));
        List<Substat> substats = new ArrayList<>();
        try {
            ArtifactStat main = ArtifactStat.valueOf(tag.getString("Main"));
            if (!item.slot().allows(main)) {
                return null;
            }
            Set<ArtifactStat> used = EnumSet.of(main);
            for (Tag entry : tag.getList("Substats", Tag.TAG_COMPOUND)) {
                CompoundTag sub = (CompoundTag) entry;
                ArtifactStat stat = ArtifactStat.valueOf(sub.getString("Stat"));
                double value = sub.getDouble("Value");
                if (!used.add(stat) || stat.subWeight == 0 || !(value > 0) || !Double.isFinite(value)) {
                    return null;
                }
                substats.add(new Substat(stat, value, Math.max(0, sub.getInt("Upgrades"))));
            }
            if (substats.size() != (rarity < 3 ? 0 : 4)) {
                return null;
            }
            int unlocked = rarity < 3 ? 0 : Mth.clamp(tag.getInt("Unlocked"), rarity - 2, 4);
            return new ArtifactData(rarity, level, main, unlocked, substats);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    public void write(ItemStack stack) {
        CompoundTag tag = stack.getOrCreateTagElement("Artifact");
        tag.putInt("Rarity", rarity);
        tag.putInt("Level", level);
        tag.putString("Main", main.name());
        tag.putInt("Unlocked", unlocked);
        ListTag entries = new ListTag();
        for (Substat sub : substats) {
            CompoundTag entry = new CompoundTag();
            entry.putString("Stat", sub.stat.name());
            entry.putDouble("Value", sub.value);
            entry.putInt("Upgrades", sub.upgrades);
            entries.add(entry);
        }
        tag.put("Substats", entries);
    }

    private static ArtifactStat drawSubstat(Set<ArtifactStat> used, RandomSource random) {
        int total = 0;
        for (ArtifactStat stat : ArtifactStat.values()) {
            if (!used.contains(stat)) {
                total += stat.subWeight;
            }
        }
        int draw = random.nextInt(total);
        for (ArtifactStat stat : ArtifactStat.values()) {
            if (!used.contains(stat) && (draw -= stat.subWeight) < 0) {
                return stat;
            }
        }
        throw new IllegalStateException("Empty artifact substat pool");
    }

    public record Substat(ArtifactStat stat, double value, int upgrades) {}
}
