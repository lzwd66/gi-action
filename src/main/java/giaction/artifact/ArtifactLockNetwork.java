package giaction.artifact;

import giaction.GIAction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

final class ArtifactLockNetwork {
    private static final String VERSION = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID, "artifact_lock"),
            () -> VERSION, VERSION::equals, VERSION::equals);

    private ArtifactLockNetwork() {}

    static void register() {
        CHANNEL.messageBuilder(Toggle.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder((message, buffer) -> buffer.writeVarInt(message.slot))
                .decoder(buffer -> new Toggle(buffer.readVarInt()))
                .consumerMainThread(ArtifactLockNetwork::handle)
                .add();
    }

    static void toggle(int slot) {
        CHANNEL.sendToServer(new Toggle(slot));
    }

    private static void handle(Toggle message, Supplier<NetworkEvent.Context> context) {
        var player = context.get().getSender();
        if (player == null || player.isSpectator() || player.containerMenu != player.inventoryMenu
                || message.slot < 0 || message.slot >= player.getInventory().getContainerSize()) {
            return;
        }
        ItemStack stack = player.getInventory().getItem(message.slot);
        if (stack.getItem() instanceof ArtifactItem) {
            ArtifactItem.toggleLock(stack);
            player.getInventory().setChanged();
            player.inventoryMenu.broadcastChanges();
        }
    }

    private record Toggle(int slot) {}
}
