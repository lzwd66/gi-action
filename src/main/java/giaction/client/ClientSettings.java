package giaction.client;

import net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

public final class ClientSettings {
    private ClientSettings() {}

    public static void register(FMLJavaModLoadingContext context) {
        context.registerConfig(ModConfig.Type.CLIENT, HealthBarSettings.SPEC, "giaction-client.toml");
        context.registerExtensionPoint(ConfigScreenFactory.class,
                () -> new ConfigScreenFactory(ActionSettingsScreen::new));
    }
}
