package giaction.world;

import giaction.GIAction;
import giaction.client.DamageNumberHud;
import giaction.party.PartyCharacter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.player.CriticalHitEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Map;
import java.util.WeakHashMap;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID)
public final class DamageNumbers {
    public static final int OVERLOAD_COLOR = 0xFF7B91, AMPLIFY_COLOR = 0xFFCA75;
    public static final int HEAL_COLOR = 0x39FF80;
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID, "damage"), () -> "5", "5"::equals, "5"::equals);
    private record Melee(int tick, int target) {}
    private static final Map<ServerPlayer, Melee> CRITS = new WeakHashMap<>();

    public enum Kind { NORMAL, CRITICAL, HEALING, MELT, VAPORIZE, FROZEN, OVERLOADED, SUPERCONDUCT, ELECTRO_CHARGED, WET, SWIRL, CRYSTALLIZE, QUICKEN, AGGRAVATE, SPREAD, BURNING, BLOOM, BURGEON, HYPERBLOOM;
        public boolean label() { return this != NORMAL && this != CRITICAL && this != HEALING; }
    }
    public record Hit(int entity, Vec3 point, double amount, int rgb, Kind kind) {}

    private DamageNumbers() {}

    private record DebugOption(boolean enabled) {}

    public static void debug(boolean enabled) {
        CHANNEL.sendToServer(new DebugOption(enabled));
    }

    public static void register() {
        CHANNEL.messageBuilder(DebugOption.class, 1, NetworkDirection.PLAY_TO_SERVER)
                .encoder((msg, buf) -> buf.writeBoolean(msg.enabled()))
                .decoder(buf -> new DebugOption(buf.readBoolean()))
                .consumerMainThread((msg, ctx) -> DamageDebug.subscribe(ctx.get().getSender(), msg.enabled()))
                .add();
        CHANNEL.messageBuilder(Hit.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((hit, buf) -> {
                    buf.writeVarInt(hit.entity);
                    buf.writeDouble(hit.point.x);
                    buf.writeDouble(hit.point.y);
                    buf.writeDouble(hit.point.z);
                    buf.writeDouble(hit.amount);
                    buf.writeInt(hit.rgb);
                    buf.writeEnum(hit.kind);
                })
                .decoder(buf -> new Hit(buf.readVarInt(), new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                        buf.readDouble(), buf.readInt(), buf.readEnum(Kind.class)))
                .consumerMainThread((hit, ctx) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> DamageNumberHud.receive(hit)))
                .add();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void critical(CriticalHitEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        CRITS.remove(player);
        if (event.getResult() == Event.Result.ALLOW || event.isVanillaCritical() && event.getResult() != Event.Result.DENY) {
            CRITS.put(player, new Melee(player.tickCount, event.getTarget().getId()));
        }
    }

    private static boolean vanillaCritical(DamageSource source, int target) {
        if (!(source.getEntity() instanceof ServerPlayer player)) return false;
        if (source.getDirectEntity() instanceof AbstractArrow arrow) return arrow.isCritArrow();
        if (!source.is(DamageTypes.PLAYER_ATTACK)) return false;
        Melee melee = CRITS.remove(player);
        return melee != null && melee.target == target && melee.tick == player.tickCount;
    }

    private static int color(DamageSource source) {
        if (source instanceof giaction.element.ReactionDamage hit)
            return switch (hit.reaction) {
                case OVERLOADED, BURGEON, HYPERBLOOM -> reactionColor(hit.reaction);
                default -> hit.element.color();
            };
        if (source.is(DamageTypeTags.IS_FIRE)) return PartyCharacter.PYRO.color();
        if (source.is(DamageTypes.LIGHTNING_BOLT)) return PartyCharacter.ELECTRO.color();
        if (source.is(DamageTypes.FREEZE)) return PartyCharacter.CRYO.color();
        if (source.is(DamageTypes.DROWN)) return PartyCharacter.HYDRO.color();
        return 0xFFFFFF;
    }

    // Use the resolved event amounts before setHealth clamps lethal damage or excess healing.
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void heal(LivingHealEvent event) {
        var entity = event.getEntity();
        if (entity.level().isClientSide || !entity.isAlive() || !(event.getAmount() > 0)) return;
        var units = entity instanceof Player ? HealthUnits.CHARACTER : HealthUnits.MOB;
        Hit hit = new Hit(entity.getId(), entity.getBoundingBox().getCenter(),
                units.display(event.getAmount()), HEAL_COLOR, Kind.HEALING);
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> entity), hit);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void damage(LivingDamageEvent event) {
        var victim = event.getEntity();
        if (victim.level().isClientSide || !(event.getAmount() > 0)) return;
        var source = event.getSource();
        var units = victim instanceof Player ? HealthUnits.CHARACTER : HealthUnits.MOB;
        double amount = units.display(event.getAmount());
        Hit hit = source instanceof CharacterHit action
                ? new Hit(victim.getId(), action.point, amount, action.color, action.critical ? Kind.CRITICAL : Kind.NORMAL)
                : new Hit(victim.getId(), victim.getBoundingBox().getCenter(), amount, color(source),
                        vanillaCritical(source, victim.getId()) ? Kind.CRITICAL : Kind.NORMAL);
        DamageDebug.record(victim, source, amount, hit.rgb());
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> victim), hit);
    }

    public static void label(net.minecraft.world.entity.LivingEntity target, giaction.element.ElementGauge.Reaction effect) {
        int color = reactionColor(effect);
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> target),
                new Hit(target.getId(), target.getBoundingBox().getCenter(), 0, color, Kind.valueOf(effect.name())));
    }

    public static void core(ServerPlayer player, Vec3 point, giaction.element.ElementGauge.Reaction reaction, int id) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Hit(-id, point, 0, reactionColor(reaction),
                Kind.valueOf(reaction.name())));
    }

    static int reactionColor(giaction.element.ElementGauge.Reaction effect) {
        return switch (effect) {
            case OVERLOADED -> OVERLOAD_COLOR;
            case SUPERCONDUCT -> 0xB09CFF;
            case ELECTRO_CHARGED -> 0xE5A3FF;
            case WET -> 0x47CFFF;
            case FROZEN -> 0x9DF5FF;
            case QUICKEN -> 0xA5E663;
            case AGGRAVATE -> 0xDD99FF;
            case SPREAD, BLOOM -> PartyCharacter.DENDRO.color();
            case BURGEON -> PartyCharacter.PYRO.color();
            case HYPERBLOOM -> PartyCharacter.ELECTRO.color();
            case BURNING -> 0xFF941E;
            case CRYSTALLIZE -> PartyCharacter.GEO.color();
            case SWIRL -> 0x62F4CE;
            case SHATTER -> 0xFFFFFF;
            default -> AMPLIFY_COLOR;
        };
    }
}
