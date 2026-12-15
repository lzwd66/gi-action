package giaction.world;

import giaction.world.TargetRules.Group;
import giaction.GIAction;
import giaction.client.ClientWorldLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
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

import java.util.List;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID)
public final class WorldLevelNetwork {
    private static final String VERSION = "4";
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
                .encoder((message, buffer) -> {
                    buffer.writeByte(message.value);
                    buffer.writeCollection(message.unclimbable, FriendlyByteBuf::writeResourceLocation);
                    buffer.writeCollection(message.noLock, FriendlyByteBuf::writeUtf);
                    buffer.writeCollection(message.protectedMobs, FriendlyByteBuf::writeUtf);
                    buffer.writeCollection(message.immune, FriendlyByteBuf::writeUtf);
                })
                .decoder(buffer -> new State(buffer.readUnsignedByte(), buffer.readList(FriendlyByteBuf::readResourceLocation),
                        readRules(buffer), readRules(buffer), readRules(buffer)))
                .consumerMainThread((message, context) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> ClientWorldLevel.receive(message.value, message.unclimbable, message.noLock, message.protectedMobs, message.immune)))
                .add();
        CHANNEL.messageBuilder(ChangeBlocks.class, 2, NetworkDirection.PLAY_TO_SERVER)
                .encoder((message, buffer) -> buffer.writeCollection(message.ids, FriendlyByteBuf::writeResourceLocation))
                .decoder(buffer -> new ChangeBlocks(buffer.readCollection(FriendlyByteBuf.limitValue(
                        java.util.ArrayList::new, BuiltInRegistries.BLOCK.size()), FriendlyByteBuf::readResourceLocation)))
                .consumerMainThread((message, context) -> {
                    ServerPlayer player = context.get().getSender();
                    if (player != null) {
                        WorldLevel settings = WorldLevel.get(player.server);
                        if (mayEdit(player) && message.ids.stream().allMatch(BuiltInRegistries.BLOCK::containsKey)
                                && settings.setUnclimbable(message.ids)) {
                            broadcast(player.server);
                        } else {
                            send(player, settings);
                        }
                    }
                })
                .add();
        CHANNEL.messageBuilder(ChangeRules.class, 3, NetworkDirection.PLAY_TO_SERVER)
                .encoder((message, buffer) -> {
                    buffer.writeEnum(message.group);
                    buffer.writeCollection(message.lines, FriendlyByteBuf::writeUtf);
                })
                .decoder(buffer -> new ChangeRules(buffer.readEnum(Group.class), readRules(buffer)))
                .consumerMainThread((message, context) -> {
                    ServerPlayer player = context.get().getSender();
                    if (player == null) return;
                    var settings = WorldLevel.get(player.server);
                    if (mayEdit(player) && settings.setRules(message.group, message.lines)) broadcast(player.server);
                    else send(player, settings);
                }).add();
    }

    private static List<String> readRules(FriendlyByteBuf buffer) {
        return buffer.readCollection(FriendlyByteBuf.limitValue(java.util.ArrayList::new, TargetRules.MAX), b -> b.readUtf(512));
    }

    private record ChangeRules(Group group, List<String> lines) {}

    public static void requestRules(Group group, List<String> lines) {
        CHANNEL.sendToServer(new ChangeRules(group, lines));
    }

    public static void requestBlocks(List<ResourceLocation> ids) {
        CHANNEL.sendToServer(new ChangeBlocks(ids));
    }

    public static void requestChange(int value) {
        if (value >= WorldLevel.MIN && value <= WorldLevel.MAX) {
            CHANNEL.sendToServer(new Change(value));
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            send(player, WorldLevel.get(player.server));
        }
    }

    private static void change(ServerPlayer player, int value) {
        if (player == null) {
            return;
        }
        WorldLevel level = WorldLevel.get(player.server);
        if (mayEdit(player) && level.set(value)) {
            broadcast(player.server);
        } else {
            send(player, level);
        }
    }

    static boolean mayEdit(ServerPlayer player) {
        return player.hasPermissions(2) || player.server.isSingleplayerOwner(player.getGameProfile());
    }

    static void broadcast(MinecraftServer server) {
        WorldLevel settings = WorldLevel.get(server);
        State message = new State(settings.value(), settings.unclimbable(), settings.rules(Group.LOCK).lines(), settings.rules(Group.ATTACK).lines(), settings.rules(Group.FREEZE).lines());
        CHANNEL.send(PacketDistributor.ALL.noArg(), message);
    }

    private static void send(ServerPlayer player, WorldLevel settings) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new State(settings.value(), settings.unclimbable(), settings.rules(Group.LOCK).lines(), settings.rules(Group.ATTACK).lines(), settings.rules(Group.FREEZE).lines()));
    }

    private record Change(int value) {}
    private record State(int value, List<ResourceLocation> unclimbable, List<String> noLock, List<String> protectedMobs, List<String> immune) {}
    private record ChangeBlocks(List<ResourceLocation> ids) {}
}
