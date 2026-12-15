package giaction.element;

import giaction.GIAction;
import giaction.client.ElementEffects;
import giaction.party.PartyCharacter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;

public final class ElementNetwork {
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID, "elements"), () -> "2", "2"::equals, "2"::equals);
    private record Escape() {}
    public record Cast(PartyCharacter caster, boolean burst) {}
    public record State(CompoundTag data) {}
    public record Effect(Vec3 origin, Element element, int radius, int duration, long seed) {}
    public record Aura(int entity, CompoundTag layers) {}

    public static void escape() { CHANNEL.sendToServer(new Escape()); }

    public static void register() {
        CHANNEL.messageBuilder(Escape.class, 4, NetworkDirection.PLAY_TO_SERVER)
                .encoder((m,b) -> {}).decoder(b -> new Escape())
                .consumerMainThread((m,c) -> Reactions.jump(c.get().getSender())).add();
        CHANNEL.messageBuilder(Cast.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder((m,b) -> { b.writeEnum(m.caster); b.writeBoolean(m.burst); })
                .decoder(b -> new Cast(b.readEnum(PartyCharacter.class), b.readBoolean()))
                .consumerMainThread((m,c) -> ElementCombat.cast(c.get().getSender(), m.caster, m.burst)).add();
        CHANNEL.messageBuilder(State.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m,b) -> b.writeNbt(m.data)).decoder(b -> new State(b.readNbt()))
                .consumerMainThread((m,c) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ElementEffects.state(m.data))).add();
        CHANNEL.messageBuilder(Effect.class, 2, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m,b) -> { b.writeDouble(m.origin.x); b.writeDouble(m.origin.y); b.writeDouble(m.origin.z);
                    b.writeEnum(m.element); b.writeInt(m.radius); b.writeInt(m.duration); b.writeLong(m.seed); })
                .decoder(b -> new Effect(new Vec3(b.readDouble(), b.readDouble(), b.readDouble()),
                        b.readEnum(Element.class), b.readInt(), b.readInt(), b.readLong()))
                .consumerMainThread((m,c) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ElementEffects.spawn(m))).add();
        CHANNEL.messageBuilder(Aura.class, 3, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m,b) -> { b.writeInt(m.entity); b.writeNbt(m.layers); })
                .decoder(b -> new Aura(b.readInt(), b.readNbt()))
                .consumerMainThread((m,c) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ElementEffects.aura(m))).add();
    }

    public static void cast(PartyCharacter c, boolean burst) { CHANNEL.sendToServer(new Cast(c, burst)); }
    static void send(ServerPlayer p, Object packet) { CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), packet); }
    static void broadcast(LivingEntity e, Object packet) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> e), packet);
    }
}
