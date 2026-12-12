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
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID, "damage"), () -> "1", "1"::equals, "1"::equals);
    private record Melee(int tick, int target) {}
    private static final Map<ServerPlayer, Melee> CRITS = new WeakHashMap<>();

    public record Hit(int entity, Vec3 point, double amount, int rgb, boolean critical) {}

    private DamageNumbers() {}

    public static void register() {
        CHANNEL.messageBuilder(Hit.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((hit, buf) -> {
                    buf.writeVarInt(hit.entity);
                    buf.writeDouble(hit.point.x);
                    buf.writeDouble(hit.point.y);
                    buf.writeDouble(hit.point.z);
                    buf.writeDouble(hit.amount);
                    buf.writeInt(hit.rgb);
                    buf.writeBoolean(hit.critical);
                })
                .decoder(buf -> new Hit(buf.readVarInt(), new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                        buf.readDouble(), buf.readInt(), buf.readBoolean()))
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
        if (source.is(DamageTypeTags.IS_FIRE)) return PartyCharacter.PYRO.color();
        if (source.is(DamageTypes.LIGHTNING_BOLT)) return PartyCharacter.ELECTRO.color();
        if (source.is(DamageTypes.FREEZE)) return PartyCharacter.CRYO.color();
        if (source.is(DamageTypes.DROWN)) return PartyCharacter.HYDRO.color();
        return 0xFFFFFF;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void damage(LivingDamageEvent event) {
        var victim = event.getEntity();
        if (victim.level().isClientSide || !(event.getAmount() > 0)) return;
        var source = event.getSource();
        var units = victim instanceof Player ? HealthUnits.CHARACTER : HealthUnits.MOB;
        double amount = units.display(event.getAmount());
        Hit hit = source instanceof CharacterHit action
                ? new Hit(victim.getId(), action.point, amount, action.color, action.critical)
                : new Hit(victim.getId(), victim.getBoundingBox().getCenter(), amount, color(source),
                        vanillaCritical(source, victim.getId()));
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> victim), hit);
    }
}
