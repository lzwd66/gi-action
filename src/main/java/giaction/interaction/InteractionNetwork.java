package giaction.interaction;

import giaction.GIAction;
import giaction.client.ActionMode;
import giaction.movement.ActionMotion;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;

public final class InteractionNetwork {
    private static final String VERSION = "2";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID, "interaction"),
            () -> VERSION, VERSION::equals, VERSION::equals);
    private static final Map<ServerPlayer, Session> SESSIONS = new WeakHashMap<>();
    private static final ThreadLocal<Player> EMPTY_HAND = new ThreadLocal<>();

    private InteractionNetwork() {}

    public static void register() {
        CHANNEL.messageBuilder(Hotbar.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder((message, buf) -> buf.writeBoolean(message.visible()))
                .decoder(buf -> new Hotbar(buf.readBoolean()))
                .consumerMainThread((message, ctx) -> {
                    ServerPlayer sender = ctx.get().getSender();
                    if (sender != null && ActionMotion.of(sender).giaction$active()) {
                        session(sender).hotbarVisible = message.visible();
                    }
                }).add();
        CHANNEL.messageBuilder(UseBlock.class, 1, NetworkDirection.PLAY_TO_SERVER)
                .encoder((message, buf) -> {
                    buf.writeVarInt(message.requestId());
                    buf.writeBlockPos(message.pos());
                })
                .decoder(buf -> new UseBlock(buf.readVarInt(), buf.readBlockPos()))
                .consumerMainThread((message, ctx) -> {
                    ServerPlayer player = ctx.get().getSender();
                    if (player != null && !giaction.party.PartyDeath.down(player)) {
                        sendResult(player, message.requestId(), useBlock(player, message.pos()));
                    }
                }).add();
        CHANNEL.messageBuilder(UseEntity.class, 2, NetworkDirection.PLAY_TO_SERVER)
                .encoder((message, buf) -> {
                    buf.writeVarInt(message.requestId());
                    buf.writeVarInt(message.entityId());
                })
                .decoder(buf -> new UseEntity(buf.readVarInt(), buf.readVarInt()))
                .consumerMainThread((message, ctx) -> {
                    ServerPlayer player = ctx.get().getSender();
                    if (player != null && !giaction.party.PartyDeath.down(player)) {
                        sendResult(player, message.requestId(), useEntity(player, message.entityId()));
                    }
                }).add();
        CHANNEL.messageBuilder(UseResult.class, 3, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((message, buf) -> {
                    buf.writeVarInt(message.requestId());
                    buf.writeBoolean(message.completed());
                })
                .decoder(buf -> new UseResult(buf.readVarInt(), buf.readBoolean()))
                .consumerMainThread((message, ctx) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> ActionMode.receiveInteractionResult(message.requestId(), message.completed()))).add();
    }

    public static void hotbar(boolean visible) {
        CHANNEL.sendToServer(new Hotbar(visible));
    }

    public static void use(int requestId, BlockPos pos) {
        CHANNEL.sendToServer(new UseBlock(requestId, pos));
    }

    public static void use(int requestId, int entityId) {
        CHANNEL.sendToServer(new UseEntity(requestId, entityId));
    }

    private static void sendResult(ServerPlayer player, int requestId, boolean completed) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new UseResult(requestId, completed));
    }

    public static void clear(ServerPlayer player) {
        SESSIONS.remove(player);
    }

    public static boolean usesEmptyHand(Player player) {
        return EMPTY_HAND.get() == player;
    }

    private static boolean useBlock(ServerPlayer player, BlockPos pos) {
        if (!canUse(player) || !InteractionTargets.contains(player, pos)) {
            return false;
        }
        var level = player.serverLevel();
        if (!InteractionTargets.block(level, pos) || !level.mayInteract(player, pos)) {
            return false;
        }
        var state = level.getBlockState(pos);
        BlockHitResult target = blockHit(player, pos, state);
        return perform(player, () -> player.gameMode.useItemOn(player, level, ItemStack.EMPTY,
                InteractionHand.MAIN_HAND, target));
    }

    private static BlockHitResult blockHit(ServerPlayer player, BlockPos pos, BlockState state) {
        Vec3 center = Vec3.atCenterOf(pos);
        Vec3 eye = player.getEyePosition();
        Vec3 towardPlayer = eye.subtract(center);
        if (state.getBlock() instanceof BellBlock) {
            Direction facing = state.getValue(BellBlock.FACING);
            Direction side = switch (state.getValue(BellBlock.ATTACHMENT)) {
                case FLOOR -> facing;
                case SINGLE_WALL, DOUBLE_WALL -> facing.getClockWise();
                case CEILING -> Direction.getNearest(towardPlayer.x, 0, towardPlayer.z);
            };
            if (towardPlayer.dot(Vec3.atLowerCornerOf(side.getNormal())) < 0) {
                side = side.getOpposite();
            }
            return new BlockHitResult(center, side, pos, false);
        }
        Direction face = Direction.getNearest(towardPlayer.x, towardPlayer.y, towardPlayer.z);
        var hit = state.getShape(player.level(), pos).clip(eye, center, pos);
        return hit == null ? new BlockHitResult(center, face, pos, false) : hit;
    }

    private static boolean useEntity(ServerPlayer player, int id) {
        if (!canUse(player)) {
            return false;
        }
        var target = player.serverLevel().getEntity(id);
        return target != null && InteractionTargets.entity(player, target)
                && perform(player, () -> player.interactOn(target, InteractionHand.MAIN_HAND));
    }

    public static boolean hotbarVisible(ServerPlayer player) {
        return session(player).hotbarVisible;
    }

    private static boolean canUse(ServerPlayer player) {
        return player != null && player.isAlive() && !player.isSpectator() && !player.isSleeping()
                && player.containerMenu == player.inventoryMenu && ActionMotion.of(player).giaction$active()
                && !session(player).hotbarVisible && player.server.getTickCount() >= session(player).nextUse;
    }

    private static boolean perform(ServerPlayer player, Supplier<InteractionResult> action) {
        session(player).nextUse = player.server.getTickCount() + 2;
        player.resetLastActionTime();
        Player previous = EMPTY_HAND.get();
        InteractionResult result;
        try {
            // Expose the virtual slot only for the synchronous vanilla/Forge interaction.
            EMPTY_HAND.set(player);
            result = action.get();
        } finally {
            if (previous == null) {
                EMPTY_HAND.remove();
            } else {
                EMPTY_HAND.set(previous);
            }
        }
        if (result.shouldSwing()) {
            player.swing(InteractionHand.MAIN_HAND, true);
        }
        return result.consumesAction();
    }

    private static Session session(ServerPlayer player) {
        return SESSIONS.computeIfAbsent(player, ignored -> new Session());
    }

    private static final class Session {
        private boolean hotbarVisible;
        private int nextUse;
    }

    private record Hotbar(boolean visible) {}
    private record UseBlock(int requestId, BlockPos pos) {}
    private record UseEntity(int requestId, int entityId) {}
    private record UseResult(int requestId, boolean completed) {}
}
