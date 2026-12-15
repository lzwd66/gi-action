package giaction.character;

import giaction.GIAction;
import net.minecraft.resources.ResourceLocation;
import java.util.List;

public record WaveTalent(String element, String id, int unlockAscension, long cooldownMillis,
                         List<Row> rows) implements Talent {
    public static List<Talent> create(String element) {
        return List.of(
                new WaveTalent(element, "normal", 0, 0, List.of(
                        damage("hit", 200), damage("charged", 300), fixed("stamina", "20"),
                        damage("plunge", 150), new Row("impact", 200, 300, "gui.giaction.talent.low_high", null))),
                new WaveTalent(element, "skill", 0, 2000, List.of(damage("wave", 350), fixed("cd", "2s"))),
                new WaveTalent(element, "burst", 0, 4000, List.of(damage("large", 700), fixed("energy", "10"), fixed("cd", "4s"))),
                new WaveTalent(element, "asc1", 1, 0, List.of()),
                new WaveTalent(element, "asc2", 4, 0, List.of()),
                new WaveTalent(element, "passive", 0, 0, List.of()));
    }

    private static Row damage(String id, double value) { return new Row(id, value, 0, null, null); }
    private static Row fixed(String id, String value) { return new Row(id, 0, 0, null, value); }
    public String translationKey(String key) { return "gui.giaction.talent." + element + "." + key; }
    public boolean hasStory() { return cooldownMillis > 0; }
    public ResourceLocation icon() {
        return ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID, "textures/gui/constellation/" + element + ".png");
    }
}
