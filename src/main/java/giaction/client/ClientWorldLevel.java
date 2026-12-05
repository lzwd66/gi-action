package giaction.client;

import giaction.GIAction;
import giaction.world.WorldLevel;
import giaction.world.WorldLevelNetwork;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID, value = Dist.CLIENT)
public final class ClientWorldLevel {
    private static int value;
    private static int revision;
    private static boolean awaitingUpdate;

    private ClientWorldLevel() {}

    static int value() {
        return value;
    }

    static int revision() {
        return revision;
    }

    static boolean canEdit(Minecraft minecraft) {
        if (value == 0 || awaitingUpdate || minecraft.player == null || minecraft.getConnection() == null) {
            return false;
        }
        var server = minecraft.getSingleplayerServer();
        return minecraft.player.hasPermissions(2)
                || server != null && server.isSingleplayerOwner(minecraft.player.getGameProfile());
    }

    static boolean awaitingUpdate() {
        return awaitingUpdate;
    }

    static void requestChange(Minecraft minecraft, int level) {
        if (canEdit(minecraft) && level >= WorldLevel.MIN && level <= WorldLevel.MAX && level != value) {
            awaitingUpdate = true;
            WorldLevelNetwork.requestChange(level);
        }
    }

    public static void receive(int level) {
        if (level >= WorldLevel.MIN && level <= WorldLevel.MAX) {
            value = level;
            revision++;
            awaitingUpdate = false;
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        value = 0;
        revision++;
        awaitingUpdate = false;
    }
}
