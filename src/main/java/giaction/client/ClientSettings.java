package giaction.client;

import net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

public final class ClientSettings {
    private ClientSettings() {}

    public static void register(FMLJavaModLoadingContext context) {
        context.registerExtensionPoint(ConfigScreenFactory.class,
                () -> new ConfigScreenFactory(ActionSettingsScreen::new));
    }
}
