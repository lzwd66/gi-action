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
            ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID, "elements"), () -> "8", "8"::equals, "8"::equals);
    public enum LightKind { STATE, SEEK, RAIN, SLASH, IMPACT, RING, LANDING }

    /** Match the revolving star closest to the requested shoulder on the launch tick. */
    public static Vec3 ringPoint(Vec3 feet, Vec3 front, long tick, boolean right) {
        double step = Math.PI*2/7;
        double phase = tick*.021;
        double angle = phase + step*Math.round(((right ? 0 : Math.PI)-phase)/step);
        return feet.subtract(front.scale(.54)).add(0,1.32+.035*Math.sin(tick*.12)+.57*Math.sin(angle),0)
                .add(new Vec3(-front.z,0,front.x).scale(.57*Math.cos(angle)));
    }
    public record Light(LightKind kind, int owner, long start, int ticks, Vec3 from, Vec3 to,
                        Element element, int target, int value) {
        private void encode(net.minecraft.network.FriendlyByteBuf b) {
            b.writeEnum(kind).writeInt(owner).writeLong(start).writeInt(ticks);
            for (Vec3 v : new Vec3[]{from,to}) b.writeDouble(v.x).writeDouble(v.y).writeDouble(v.z);
            b.writeEnum(element).writeInt(target).writeInt(value);
        }
        private static Light decode(net.minecraft.network.FriendlyByteBuf b) {
            return new Light(b.readEnum(LightKind.class), b.readInt(), b.readLong(), b.readInt(),
                    new Vec3(b.readDouble(), b.readDouble(), b.readDouble()),
                    new Vec3(b.readDouble(), b.readDouble(), b.readDouble()),
                    b.readEnum(Element.class), b.readInt(), b.readInt());
        }
    }
    public enum BloomStage { BLOOM, BURGEON, HYPERBLOOM, IMPACT }
    public record Bloom(int id, BloomStage stage, Vec3 point, long tick, Vec3 launch, int target, int duration) {}
    public record Shards(java.util.List<Crystals.Shard> values) {}
    private record Escape() {}
    public record Cast(PartyCharacter caster, boolean burst) {}
    public record State(CompoundTag data) {}
    public record Effect(Vec3 origin, Element element, int radius, int duration, long seed) {}
    public record Aura(int entity, CompoundTag layers) {}

    public static void escape() { CHANNEL.sendToServer(new Escape()); }

    public static void register() {
        CHANNEL.messageBuilder(Light.class, 7, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Light::encode).decoder(Light::decode)
                .consumerMainThread((m,c) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> giaction.client.TravelerEffects.receive(m))).add();
        CHANNEL.messageBuilder(Bloom.class, 6, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m,b) -> {
                    b.writeVarInt(m.id); b.writeEnum(m.stage); b.writeDouble(m.point.x); b.writeDouble(m.point.y); b.writeDouble(m.point.z); b.writeLong(m.tick);
                    if (m.stage == BloomStage.HYPERBLOOM) {
                        b.writeDouble(m.launch.x); b.writeDouble(m.launch.y); b.writeDouble(m.launch.z); b.writeInt(m.target); b.writeVarInt(m.duration);
                    }
                })
                .decoder(b -> {
                    int id = b.readVarInt();
                    BloomStage stage = b.readEnum(BloomStage.class);
                    Vec3 point = new Vec3(b.readDouble(), b.readDouble(), b.readDouble());
                    long tick = b.readLong();
                    return stage == BloomStage.HYPERBLOOM
                            ? new Bloom(id, stage, point, tick, new Vec3(b.readDouble(), b.readDouble(), b.readDouble()), b.readInt(), b.readVarInt())
                            : new Bloom(id, stage, point, tick, Vec3.ZERO, -1, 0);
                })
                .consumerMainThread((m,c) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> giaction.client.BloomEffects.receive(m))).add();
        CHANNEL.messageBuilder(Shards.class, 5, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m,b) -> b.writeCollection(m.values, (buf,s) -> {
                    buf.writeDouble(s.pos().x); buf.writeDouble(s.pos().y); buf.writeDouble(s.pos().z);
                    buf.writeEnum(s.element()); buf.writeLong(s.born());
                }))
                .decoder(b -> new Shards(b.readList(buf -> new Crystals.Shard(
                        new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()), buf.readEnum(Element.class), buf.readLong()))))
                .consumerMainThread((m,c) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> giaction.client.CrystalEffects.update(m.values))).add();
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
    public static void send(ServerPlayer p, Object packet) { CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), packet); }
    public static void broadcast(LivingEntity e, Object packet) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> e), packet);
    }
}
