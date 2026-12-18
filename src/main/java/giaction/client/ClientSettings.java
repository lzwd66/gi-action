package giaction.client;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

import java.util.List;

public final class ClientSettings {
    static final List<String> DEFAULT_KEEP_INTERACTION_ORDER = List.of(
            "minecraft:repeater", "minecraft:comparator", "minecraft:lever", "minecraft:note_block");
    static final HealthBarSettings HEALTH_BARS;
    static final ForgeConfigSpec.BooleanValue GLOBAL_DAMAGE, DAMAGE_DEBUG;
    private static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> KEEP_INTERACTION_ORDER;

    static {
        var builder = new ForgeConfigSpec.Builder();
        HEALTH_BARS = new HealthBarSettings(builder);
        GLOBAL_DAMAGE = builder.define("alwaysShowDamage", false);
        DAMAGE_DEBUG = builder.define("damageDebug", false);
        builder.push("interactions");
        KEEP_INTERACTION_ORDER = builder.defineListAllowEmpty("keepOrder", DEFAULT_KEEP_INTERACTION_ORDER,
                value -> value instanceof String id && ResourceLocation.tryParse(id) != null);
        builder.pop();
        SPEC = builder.build();
    }

    private ClientSettings() {}

    public static void register(FMLJavaModLoadingContext context) {
        context.registerConfig(ModConfig.Type.CLIENT, SPEC, "giaction-client.toml");
        context.registerExtensionPoint(ConfigScreenFactory.class,
                () -> new ConfigScreenFactory(ActionSettingsScreen::new));
    }

    static boolean keepInteractionOrder(ResourceLocation block) {
        return block != null && KEEP_INTERACTION_ORDER.get().contains(block.toString());
    }

    static List<String> interactionOrderExclusions() {
        return List.copyOf(KEEP_INTERACTION_ORDER.get());
    }

    static void interactionOrderExclusions(List<String> ids) {
        KEEP_INTERACTION_ORDER.set(ids);
        SPEC.save();
    }

    static void save() {
        SPEC.save();
    }
}
