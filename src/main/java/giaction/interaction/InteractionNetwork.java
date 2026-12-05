package giaction.interaction;

import giaction.GIAction;
import giaction.movement.ActionMotion;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;

public final class InteractionNetwork {
    private static final String VERSION = "1";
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
                .encoder((message, buf) -> buf.writeBlockPos(message.pos()))
                .decoder(buf -> new UseBlock(buf.readBlockPos()))
                .consumerMainThread((message, ctx) -> useBlock(ctx.get().getSender(), message.pos())).add();
        CHANNEL.messageBuilder(UseEntity.class, 2, NetworkDirection.PLAY_TO_SERVER)
                .encoder((message, buf) -> buf.writeVarInt(message.id()))
                .decoder(buf -> new UseEntity(buf.readVarInt()))
                .consumerMainThread((message, ctx) -> useEntity(ctx.get().getSender(), message.id())).add();
    }

    public static void hotbar(boolean visible) {
        CHANNEL.sendToServer(new Hotbar(visible));
    }

    public static void use(BlockPos pos) {
        CHANNEL.sendToServer(new UseBlock(pos));
    }

    public static void use(int entityId) {
        CHANNEL.sendToServer(new UseEntity(entityId));
    }

    public static void clear(ServerPlayer player) {
        SESSIONS.remove(player);
    }

    public static boolean usesEmptyHand(Player player) {
        return EMPTY_HAND.get() == player;
    }

    private static void useBlock(ServerPlayer player, BlockPos pos) {
        if (!canUse(player) || !InteractionTargets.contains(player, pos)) {
            return;
        }
        var level = player.serverLevel();
        if (!InteractionTargets.block(level, pos) || !level.mayInteract(player, pos)) {
            return;
        }
        Vec3 center = Vec3.atCenterOf(pos);
        Vec3 eye = player.getEyePosition();
        Vec3 towardPlayer = eye.subtract(center);
        Direction face = Direction.getNearest(towardPlayer.x, towardPlayer.y, towardPlayer.z);
        var hit = level.getBlockState(pos).getShape(level, pos).clip(eye, center, pos);
        if (hit == null) {
            hit = new BlockHitResult(center, face, pos, false);
        }
        BlockHitResult target = hit;
        perform(player, () -> player.gameMode.useItemOn(player, level, ItemStack.EMPTY,
                InteractionHand.MAIN_HAND, target));
    }

    private static void useEntity(ServerPlayer player, int id) {
        if (!canUse(player)) {
            return;
        }
        var target = player.serverLevel().getEntity(id);
        if (target != null && InteractionTargets.entity(player, target)) {
            perform(player, () -> player.interactOn(target, InteractionHand.MAIN_HAND));
        }
    }

    private static boolean canUse(ServerPlayer player) {
        return player != null && player.isAlive() && !player.isSpectator() && !player.isSleeping()
                && player.containerMenu == player.inventoryMenu && ActionMotion.of(player).giaction$active()
                && !session(player).hotbarVisible && player.server.getTickCount() >= session(player).nextUse;
    }

    private static void perform(ServerPlayer player, Supplier<InteractionResult> action) {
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
    }

    private static Session session(ServerPlayer player) {
        return SESSIONS.computeIfAbsent(player, ignored -> new Session());
    }

    private static final class Session {
        private boolean hotbarVisible;
        private int nextUse;
    }

    private record Hotbar(boolean visible) {}
    private record UseBlock(BlockPos pos) {}
    private record UseEntity(int id) {}
}
