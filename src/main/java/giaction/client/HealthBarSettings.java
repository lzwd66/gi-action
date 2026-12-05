package giaction.client;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

final class HealthBarSettings {
    static final String DEFAULT_EXCLUDED = "minecraft:villager";
    static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.EnumValue<Visibility> VISIBILITY;
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> EXCLUDED;

    static {
        var builder = new ForgeConfigSpec.Builder();
        builder.push("healthBars");
        VISIBILITY = builder.defineEnum("visibility", Visibility.ACTION_MODE);
        EXCLUDED = builder.defineListAllowEmpty("excluded", List.of(DEFAULT_EXCLUDED),
                value -> value instanceof String id && ResourceLocation.tryParse(id) != null);
        builder.pop();
        SPEC = builder.build();
    }

    private HealthBarSettings() {}

    static Visibility visibility() {
        return VISIBILITY.get();
    }

    static void visibility(Visibility value) {
        VISIBILITY.set(value);
        SPEC.save();
    }

    static boolean visible() {
        return visibility() == Visibility.ALWAYS
                || visibility() == Visibility.ACTION_MODE && ActionMode.isActive();
    }

    static boolean excluded(Entity entity) {
        var key = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        return key != null && EXCLUDED.get().contains(key.toString());
    }

    static String exclusions() {
        return String.join(", ", EXCLUDED.get());
    }

    static List<String> parseExclusions(String text) {
        return Arrays.stream(text.split(",")).map(String::trim).filter(id -> !id.isEmpty())
                .map(ResourceLocation::tryParse).map(id -> id == null ? "" : id.toString()).distinct().toList();
    }

    static void exclusions(List<String> ids) {
        EXCLUDED.set(ids);
        SPEC.save();
    }

    enum Visibility {
        ACTION_MODE, NEVER, ALWAYS;

        String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
