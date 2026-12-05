package giaction.world;

import giaction.GIAction;
import giaction.client.ClientWorldLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID)
public final class WorldLevelNetwork {
    private static final String VERSION = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID, "world_level"), () -> VERSION,
            VERSION::equals, VERSION::equals);

    private WorldLevelNetwork() {}

    public static void register() {
        CHANNEL.messageBuilder(Change.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder((message, buffer) -> buffer.writeByte(message.value))
                .decoder(buffer -> new Change(buffer.readUnsignedByte()))
                .consumerMainThread((message, context) -> change(context.get().getSender(), message.value))
                .add();
        CHANNEL.messageBuilder(State.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((message, buffer) -> buffer.writeByte(message.value))
                .decoder(buffer -> new State(buffer.readUnsignedByte()))
                .consumerMainThread((message, context) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> ClientWorldLevel.receive(message.value)))
                .add();
    }

    public static void requestChange(int value) {
        if (value >= WorldLevel.MIN && value <= WorldLevel.MAX) {
            CHANNEL.sendToServer(new Change(value));
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            send(player, WorldLevel.get(player.server).value());
        }
    }

    private static void change(ServerPlayer player, int value) {
        if (player == null) {
            return;
        }
        WorldLevel level = WorldLevel.get(player.server);
        boolean mayEdit = player.hasPermissions(2) || player.server.isSingleplayerOwner(player.getGameProfile());
        if (mayEdit && level.set(value)) {
            for (ServerPlayer observer : player.server.getPlayerList().getPlayers()) {
                send(observer, level.value());
            }
        } else {
            send(player, level.value());
        }
    }

    private static void send(ServerPlayer player, int value) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new State(value));
    }

    private record Change(int value) {}
    private record State(int value) {}
}
