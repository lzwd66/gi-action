package giaction.weapon;

import com.google.gson.annotations.SerializedName;
import net.minecraft.util.Mth;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

public record WeaponDefinition(String name, @SerializedName("source_id") int sourceId, Type type,
                               int rarity, boolean hidden, int[][] attack, Secondary secondary) {
    private static final int[] LEVELS = {1, 20, 40, 50, 60, 70, 80, 90};

    public int maxLevel() {
        return LEVELS[attack.length];
    }

    public int levelCap(int ascension) {
        return LEVELS[Mth.clamp(ascension, 0, attack.length - 1) + 1];
    }

    public int maxAscension() {
        return attack.length - 1;
    }

    public int baseAttack(int level, int ascension) {
        int validLevel = Mth.clamp(level, 1, maxLevel());
        int band = 0;
        while (band < attack.length - 1) {
            int end = LEVELS[band + 1];
            if (validLevel < end || (validLevel == end && ascension <= band)) {
                break;
            }
            band++;
        }
        double progress = (validLevel - LEVELS[band]) / (double) (LEVELS[band + 1] - LEVELS[band]);
        return (int) Math.round(Mth.lerp(progress, attack[band][0], attack[band][1]));
    }

    public enum Type {
        @SerializedName("sword") SWORD,
        @SerializedName("claymore") CLAYMORE,
        @SerializedName("bow") BOW,
        @SerializedName("polearm") POLEARM,
        @SerializedName("catalyst") CATALYST
    }

    public record Secondary(String stat, double start, double end) {
        public double valueAt(int level) {
            return interpolate(level).doubleValue();
        }

        public String displayAt(int level) {
            boolean percent = !"elemental_mastery".equals(stat);
            String value = interpolate(level).setScale(percent ? 1 : 0, RoundingMode.HALF_UP).toPlainString();
            return percent ? value + "%" : value;
        }

        private BigDecimal interpolate(int level) {
            int milestone = Mth.clamp(level, 0, 90) / 5 * 5;
            return BigDecimal.valueOf(start).multiply(BigDecimal.valueOf(90 - milestone))
                    .add(BigDecimal.valueOf(end).multiply(BigDecimal.valueOf(milestone)))
                    .divide(BigDecimal.valueOf(90), MathContext.DECIMAL64);
        }
    }
}
