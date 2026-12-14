package giaction.character.traveler_light;

import giaction.GIAction;
import giaction.character.Talent;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Locale;

public enum TravelerLightTalent implements Talent {
    NORMAL("talent-1", 0, List.of(
            damage("hit1", 87.9), damage("hit2", 85.9), damage("hit3", 104.7),
            damage("hit4", 115.3), damage("hit5", 139.9),
            pair("charged", 110.5, 120, "gui.giaction.talent.double"), fixed("stamina", Integer.toString(TravelerLight.CHARGED_STAMINA)),
            damage("plunge", 126.4), pair("impact", 253, 316, "gui.giaction.talent.low_high"))),
    SKILL("talent-2", 14, List.of(
            pair("elemental", 333, 333, "gui.giaction.talent.mastery"), fixed("elemental_gain", "2"),
            damage("light", 444), fixed("light_gain", "1"), damage("wave", 777),
            fixed("initial", "15"), fixed("reaction", "4"), fixed("duration", "10s"), fixed("limit", "60"))),
    BURST("talent-3", 20, List.of(
            pair("eternal", 12.8, 25.5, "gui.giaction.talent.mastery"), fixed("bullet_count", key("count_value")),
            pair("slash", 20, 24, key("per_stack")), fixed("insight_gain", "35"),
            fixed("energy", "100"))),
    GIFT("ascension-1", 1), CREATION("ascension-2", 4), DESCENT("extra-1", 0), JOURNEY("life", 0);

    private static String key(String suffix) {
        return "gui.giaction.talent.traveler_light." + suffix;
    }

    @Override public String translationKey(String suffix) { return key(suffix); }

    private final ResourceLocation icon;
    private final int unlockAscension;
    private final int cooldown;
    private final List<Row> rows;

    TravelerLightTalent(String name, int unlockAscension) {
        icon = icon(name);
        this.unlockAscension = unlockAscension;
        cooldown = 0;
        rows = List.of();
    }

    @Override public boolean hasStory() { return this == SKILL || this == BURST; }

    @Override public ResourceLocation icon() { return icon; }

    private static ResourceLocation icon(String name) {
        return ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID, "textures/gui/talents/" + name + ".png");
    }

    public int unlockAscension() {
        return unlockAscension;
    }

    TravelerLightTalent(String name, int seconds, List<Row> rows) {
        icon = icon(name);
        unlockAscension = 0;
        this.cooldown = seconds;
        var stats = new java.util.ArrayList<>(rows);
        if (seconds > 0) {
            stats.add(fixed("cd", seconds + "s"));
        }
        this.rows = List.copyOf(stats);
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

    private static Row damage(String key, double base) {
        return pair(key, base, 0, null);
    }

    private static Row pair(String key, double first, double second, String format) {
        return new Row(key, first, second, format, null);
    }

    private static Row fixed(String key, String value) {
        return new Row(key, 0, 0, null, value);
    }
}
