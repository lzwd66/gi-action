package giaction.artifact;

import com.google.gson.annotations.SerializedName;
import net.minecraft.util.RandomSource;

import static giaction.artifact.ArtifactStat.*;

public enum ArtifactSlot {
    @SerializedName("flower") FLOWER(weight(HP, 1)),
    @SerializedName("plume") PLUME(weight(ATK, 1)),
    @SerializedName("sands") SANDS(weight(HP_PERCENT, 1334), weight(ATK_PERCENT, 1333), weight(DEF_PERCENT, 1333),
            weight(ENERGY_RECHARGE, 500), weight(ELEMENTAL_MASTERY, 500)),
    @SerializedName("goblet") GOBLET(weight(HP_PERCENT, 77), weight(ATK_PERCENT, 77), weight(DEF_PERCENT, 76),
            weight(ELEMENTAL_MASTERY, 10), weight(PHYSICAL, 20), weight(PYRO, 20), weight(ELECTRO, 20),
            weight(HYDRO, 20), weight(DENDRO, 20), weight(ANEMO, 20), weight(GEO, 20), weight(CRYO, 20)),
    @SerializedName("circlet") CIRCLET(weight(HP_PERCENT, 11), weight(ATK_PERCENT, 11), weight(DEF_PERCENT, 11),
            weight(CRIT_RATE, 5), weight(CRIT_DMG, 5), weight(HEALING, 5), weight(ELEMENTAL_MASTERY, 2));

    private final WeightedStat[] choices;

    ArtifactSlot(WeightedStat... choices) {
        this.choices = choices;
    }

    ArtifactStat rollMain(RandomSource random) {
        int total = 0;
        for (WeightedStat choice : choices) {
            total += choice.weight;
        }
        int draw = random.nextInt(total);
        for (WeightedStat choice : choices) {
            draw -= choice.weight;
            if (draw < 0) {
                return choice.stat;
            }
        }
        throw new IllegalStateException("Empty artifact main stat pool");
    }

    boolean allows(ArtifactStat stat) {
        for (WeightedStat choice : choices) {
            if (choice.stat == stat) {
                return true;
            }
        }
        return false;
    }

    private static WeightedStat weight(ArtifactStat stat, int weight) {
        return new WeightedStat(stat, weight);
    }

    private record WeightedStat(ArtifactStat stat, int weight) {}
}
