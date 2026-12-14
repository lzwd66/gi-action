package giaction.movement;

import giaction.attack.sword_common_1.SwordStage;
import giaction.GIAction;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

public final class MotionNetwork {
    private static final String VERSION = "7";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID, "motion"),
            () -> VERSION, VERSION::equals, VERSION::equals);

    private MotionNetwork() {}

    public static void register() {
        CHANNEL.messageBuilder(Input.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder((input, buffer) -> {
                    buffer.writeByte(input.strafe);
                    buffer.writeByte(input.forward);
                    buffer.writeFloat(input.yaw);
                    buffer.writeBoolean(input.hotbarHidden);
                    buffer.writeBoolean(input.dash);
                    buffer.writeBoolean(input.climbJump);
                    buffer.writeBoolean(input.glideToggle);
                    buffer.writeEnum(input.climbRelease);
                })
                .decoder(buffer -> new Input(buffer.readByte(), buffer.readByte(), buffer.readFloat(),
                        buffer.readBoolean(), buffer.readBoolean(), buffer.readBoolean(), buffer.readBoolean(),
                        buffer.readEnum(ClimbRelease.class)))
                .consumerMainThread((input, context) -> ServerActionMotion.receive(context.get().getSender(), input))
                .add();
        CHANNEL.messageBuilder(SwordStage.Input.class, 1, NetworkDirection.PLAY_TO_SERVER)
                .encoder((input, buffer) -> buffer.writeEnum(input))
                .decoder(buffer -> buffer.readEnum(SwordStage.Input.class))
                .consumerMainThread((input, context) -> ServerActionMotion.attack(context.get().getSender(), input))
                .add();
    }

    public static void attack(SwordStage.Input input) {
        CHANNEL.sendToServer(input);
    }

    public static void send(int strafe, int forward, float yaw, boolean hotbarHidden,
                            boolean dash, boolean climbJump, boolean glideToggle, ClimbRelease climbRelease) {
        CHANNEL.sendToServer(new Input(strafe, forward, yaw, hotbarHidden, dash, climbJump, glideToggle, climbRelease));
    }

    public enum ClimbRelease { NONE, DROP, GLIDE }

    record Input(int strafe, int forward, float yaw, boolean hotbarHidden,
                 boolean dash, boolean climbJump, boolean glideToggle, ClimbRelease climbRelease) {
        boolean valid() {
            return Math.abs(strafe) <= 1 && Math.abs(forward) <= 1 && Float.isFinite(yaw);
        }
    }
}
