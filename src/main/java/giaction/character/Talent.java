package giaction.character;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

public interface Talent {
    int MAX = 10;
    String id();
    String translationKey(String key);
    ResourceLocation icon();
    int unlockAscension();
    long cooldownMillis();
    List<Row> rows();

    default Component text(String key) { return Component.translatable(translationKey(key)); }
    default Component title() { return text(id()); }
    default boolean upgradable() { return !rows().isEmpty(); }
    default boolean hasStory() { return false; }

    default double multiplier(String key, int level, boolean useSecond) {
        for (Row row : rows()) {
            if (row.key.equals(key) && row.constant == null) {
                return (useSecond ? row.second : row.first) * Row.permille(level) / 100_000.0;
            }
        }
        throw new IllegalArgumentException("Unknown talent multiplier: " + key);
    }

    public record Row(String key, double first, double second, String format, String constant) {
        public Component value(int level) {
            if (constant != null) {
                return constant.startsWith("gui.") ? Component.translatable(constant) : Component.literal(constant);
            }
            var firstValue = percent(first, level);
            return format == null ? Component.literal(firstValue)
                    : Component.translatable(format, firstValue, percent(second, level));
        }

        private static int permille(int level) {
            // Effective levels above ten can come from bonuses, never from a material upgrade.
            return level <= MAX ? 500 + 50 * level : 1000 + 72 * (level - MAX);
        }

        private static String percent(double base, int level) {
            int permille = permille(level);
            return BigDecimal.valueOf(base).multiply(BigDecimal.valueOf(permille, 3))
                    .setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + "%";
        }
    }
}
