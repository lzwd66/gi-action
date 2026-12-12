package giaction.client;

import giaction.GIAction;
import giaction.world.WorldLevel;
import giaction.world.WorldLevelNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID, value = Dist.CLIENT)
public final class ClientWorldLevel {
    private static int value;
    private static int revision;
    private static List<ResourceLocation> unclimbable = WorldLevel.DEFAULT_UNCLIMBABLE;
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

    static List<ResourceLocation> unclimbable() {
        return unclimbable;
    }

    static void requestBlocks(Minecraft minecraft, List<ResourceLocation> ids) {
        if (canEdit(minecraft)) {
            awaitingUpdate = true;
            WorldLevelNetwork.requestBlocks(ids);
        }
    }

    private static List<String> noLock = List.of(), protectedMobs = List.of();

    static List<String> rules(boolean protect) {
        return protect ? protectedMobs : noLock;
    }

    static void requestRules(Minecraft minecraft, boolean protect, List<String> lines) {
        if (!canEdit(minecraft)) return;
        awaitingUpdate = true;
        WorldLevelNetwork.requestRules(protect, lines);
    }

    public static void receive(int level, List<ResourceLocation> ids, List<String> lock, List<String> protect) {
        noLock = List.copyOf(lock);
        protectedMobs = List.copyOf(protect);
        if (level >= WorldLevel.MIN && level <= WorldLevel.MAX) {
            value = level;
            unclimbable = List.copyOf(ids);
            revision++;
            awaitingUpdate = false;
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        value = 0;
        noLock = protectedMobs = List.of();
        unclimbable = WorldLevel.DEFAULT_UNCLIMBABLE;
        revision++;
        awaitingUpdate = false;
    }
}
