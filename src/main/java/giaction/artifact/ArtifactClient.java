package giaction.artifact;

import com.mojang.blaze3d.platform.InputConstants;
import giaction.GIAction;
import giaction.artifact.table.ReturningTable;
import giaction.client.ReturningTableScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.Slot;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID, value = Dist.CLIENT)
public final class ArtifactClient {
    private ArtifactClient() {}

    @Mod.EventBusSubscriber(modid = GIAction.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        @SubscribeEvent
        public static void setup(FMLClientSetupEvent event) {
            event.enqueueWork(() -> {
                MenuScreens.register(ReturningTable.MENU.get(), ReturningTableScreen::new);
                ResourceLocation locked = ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID, "locked");
                ResourceLocation rarity = ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID, "artifact_rarity");
                Artifacts.registered().forEach(reference -> {
                    ArtifactItem item = reference.get();
                    ItemProperties.register(item, locked, (stack, level, entity, seed) -> ArtifactItem.locked(stack) ? 1 : 0);
                    ItemProperties.register(item, rarity, (stack, level, entity, seed) -> item.rarity(stack));
                });
            });
        }
    }

    @SubscribeEvent
    public static void onInventoryClick(ScreenEvent.MouseButtonPressed.Pre event) {
        if (event.getButton() != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        long window = mc.getWindow().getWindow();
        if (!InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_CONTROL)
                && !InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_CONTROL)) {
            return;
        }
        if (event.getScreen() instanceof InventoryScreen || event.getScreen() instanceof CreativeModeInventoryScreen) {
            var screen = (AbstractContainerScreen<?>) event.getScreen();
            Slot slot = screen.getSlotUnderMouse();
            var player = mc.player;
            if (player != null && slot != null && slot.container == player.getInventory()
                    && slot.getItem().getItem() instanceof ArtifactItem && screen.getMenu().getCarried().isEmpty()) {
                ArtifactLockNetwork.toggle(slot.getSlotIndex());
                event.setCanceled(true);
            }
        }
    }
}
