package giaction.client;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.Locale;

final class HealthBarSettings {
    static final String DEFAULT_EXCLUDED = "minecraft:villager";
    private final ForgeConfigSpec.EnumValue<Visibility> visibility;
    private final ForgeConfigSpec.ConfigValue<List<? extends String>> excluded;

    HealthBarSettings(ForgeConfigSpec.Builder builder) {
        builder.push("healthBars");
        visibility = builder.defineEnum("visibility", Visibility.ACTION_MODE);
        excluded = builder.defineListAllowEmpty("excluded", List.of(DEFAULT_EXCLUDED),
                value -> value instanceof String id && ResourceLocation.tryParse(id) != null);
        builder.pop();
    }

    Visibility visibility() {
        return visibility.get();
    }

    void visibility(Visibility value) {
        visibility.set(value);
        ClientSettings.save();
    }

    boolean visible() {
        return visibility() == Visibility.ALWAYS
                || visibility() == Visibility.ACTION_MODE && ActionMode.isActive();
    }

    boolean excluded(Entity entity) {
        var key = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        return key != null && excluded.get().contains(key.toString());
    }

    List<String> exclusions() {
        return List.copyOf(excluded.get());
    }

    void exclusions(List<String> ids) {
        excluded.set(ids);
        ClientSettings.save();
    }

    enum Visibility {
        ACTION_MODE, NEVER, ALWAYS;

        String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
