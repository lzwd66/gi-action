package giaction.party;

import net.minecraft.network.chat.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;

public enum LightTalent {
    NORMAL(0, List.of(
            damage("hit1", 87.9), damage("hit2", 85.9), damage("hit3", 104.7),
            damage("hit4", 115.3), damage("hit5", 139.9),
            pair("charged", 110.5, 120, "double"), fixed("stamina", "20"),
            damage("plunge", 126.4), pair("impact", 253, 316, "low_high"))),
    SKILL(14, List.of(
            pair("elemental", 333, 333, "mastery"), fixed("elemental_gain", "2"),
            damage("light", 444), fixed("light_gain", "1"), damage("wave", 777),
            fixed("initial", "15"), fixed("reaction", "4"), fixed("duration", "10s"), fixed("limit", "60"))),
    BURST(20, List.of(
            pair("eternal", 12.8, 25.5, "mastery"), fixed("bullet_count", "gui.giaction.talent.count_value"),
            pair("slash", 20, 24, "per_stack"), fixed("insight_gain", "35"),
            fixed("energy", "100"))),
    GIFT(1), CREATION(4), DESCENT(0), JOURNEY(0);

    public static final int MAX = 10;
    private static final List<Upgrade> UPGRADES = List.of(
            new Upgrade(1, 1, 3, 6, 0, false, 12500),
            new Upgrade(2, 2, 2, 3, 0, false, 17500),
            new Upgrade(3, 2, 4, 4, 0, false, 25000),
            new Upgrade(4, 2, 6, 6, 0, false, 30000),
            new Upgrade(4, 2, 9, 9, 0, false, 37500),
            new Upgrade(5, 3, 4, 4, 1, false, 120000),
            new Upgrade(5, 3, 6, 6, 1, false, 260000),
            new Upgrade(6, 3, 12, 9, 2, false, 450000),
            new Upgrade(6, 3, 16, 12, 2, true, 700000));

    private final int unlockAscension;
    private final int cooldown;
    private final List<Row> rows;

    LightTalent(int unlockAscension) {
        this.unlockAscension = unlockAscension;
        cooldown = 0;
        rows = List.of();
    }

    public boolean upgradable() {
        return !rows.isEmpty();
    }

    public int unlockAscension() {
        return unlockAscension;
    }

    LightTalent(int seconds, List<Row> rows) {
        unlockAscension = 0;
        this.cooldown = seconds;
        var stats = new java.util.ArrayList<>(rows);
        if (seconds > 0) {
            stats.add(fixed("cd", seconds + "s"));
        }
        this.rows = List.copyOf(stats);
    }

    public String iconName() {
        return switch (this) {
            case NORMAL -> "talent-1";
            case SKILL -> "talent-2";
            case BURST -> "talent-3";
            case GIFT -> "ascension-1";
            case CREATION -> "ascension-2";
            case DESCENT -> "extra-1";
            case JOURNEY -> "life";
        };
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public long cooldownMillis() {
        return cooldown * 1000L;
    }

    public List<Row> rows() {
        return rows;
    }

    public static Upgrade upgradeFrom(int level) {
        return level < 1 || level >= MAX ? null : UPGRADES.get(level - 1);
    }

    public record Upgrade(int ascension, int tier, int x, int d, int o, boolean netherite, int funds) {}

    private static Row damage(String key, double base) {
        return pair(key, base, 0, null);
    }

    private static Row pair(String key, double first, double second, String format) {
        return new Row(key, first, second, format, null);
    }

    private static Row fixed(String key, String value) {
        return new Row(key, 0, 0, null, value);
    }

    public double multiplier(String key, int level, boolean useSecond) {
        for (Row row : rows) {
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
                    : Component.translatable("gui.giaction.talent." + format, firstValue, percent(second, level));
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
