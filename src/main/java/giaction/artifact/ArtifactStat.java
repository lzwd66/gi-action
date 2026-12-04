package giaction.artifact;

import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;

import java.util.Locale;

public enum ArtifactStat {
    HP(false, 254, 6, values(129,258,430,645,717), values(324,551,1893,3571,4780)),
    ATK(false, 17, 6, values(8,17,28,42,47), values(21,36,123,232,311)),
    DEF(false, 20, 6, null, null),
    HP_PERCENT(true, 5, 4, Curves.STANDARD_START, Curves.STANDARD_END),
    ATK_PERCENT(true, 5, 4, Curves.STANDARD_START, Curves.STANDARD_END),
    DEF_PERCENT(true, 6.2, 4, Curves.DEF_START, Curves.DEF_END),
    CRIT_RATE(true, 3.3, 3, values(2.1,2.8,3.5,4.2,4.7), values(5.3,6,15.4,23.2,31.1)),
    CRIT_DMG(true, 6.6, 3, values(4.2,5.6,7,8.4,9.3), values(10.5,11.9,30.8,46.4,62.2)),
    ENERGY_RECHARGE(true, 6.8, 4, values(3.5,4.7,5.8,7,7.8), values(8.8,9.9,25.6,38.7,51.8)),
    ELEMENTAL_MASTERY(false, 20, 4, values(13,17,21,25,28), values(32,36,92,139,187)),
    HEALING(true, 0, 0, values(2.4,3.2,4,4.8,5.4), values(6.1,6.9,17.8,26.8,35.9)),
    PHYSICAL(true, 0, 0, Curves.DEF_START, Curves.DEF_END),
    PYRO(true, 0, 0, Curves.STANDARD_START, Curves.STANDARD_END),
    ELECTRO(true, 0, 0, Curves.STANDARD_START, Curves.STANDARD_END),
    HYDRO(true, 0, 0, Curves.STANDARD_START, Curves.STANDARD_END),
    DENDRO(true, 0, 0, Curves.STANDARD_START, Curves.STANDARD_END),
    ANEMO(true, 0, 0, Curves.STANDARD_START, Curves.STANDARD_END),
    GEO(true, 0, 0, Curves.STANDARD_START, Curves.STANDARD_END),
    CRYO(true, 0, 0, Curves.STANDARD_START, Curves.STANDARD_END);

    private static final double[] BIASES = {0.84, 0.94, 1.06, 1.16};
    final int subWeight;
    private final double average;
    private final boolean percent;
    private final double[] start;
    private final double[] end;

    ArtifactStat(boolean percent, double average, int subWeight, double[] start, double[] end) {
        this.percent = percent;
        this.average = average;
        this.subWeight = subWeight;
        this.start = start;
        this.end = end;
    }

    public Component label() {
        return Component.translatable("artifact.giaction.stat." + name().toLowerCase(Locale.ROOT));
    }

    public String display(double value) {
        return percent ? String.format(Locale.ROOT, "%.1f%%", value) : Long.toString(Math.round(value));
    }

    double mainValue(int rarity, int level) {
        return start[rarity - 1] + (end[rarity - 1] - start[rarity - 1])
                * level / ArtifactData.maxLevel(rarity);
    }

    double subRoll(int rarity, RandomSource random) {
        return average * BIASES[random.nextInt(BIASES.length)] * rarity / 5;
    }

    private static double[] values(double... values) {
        return values;
    }

    private static final class Curves {
        private static final double[] STANDARD_START = values(3.1,4.2,5.2,6.3,7);
        private static final double[] STANDARD_END = values(7.9,9,23.1,34.8,46.6);
        private static final double[] DEF_START = values(3.9,5.2,6.6,7.9,8.7);
        private static final double[] DEF_END = values(9.9,11.2,28.8,43.5,58.3);
    }
}
