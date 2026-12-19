package giaction.element;

import giaction.GIAction;
import giaction.movement.ActionMotion;
import giaction.world.CharacterHit;
import giaction.world.HealthUnits;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID)
public final class Crystals {
    public interface Access {
        int giaction$shieldColor();
        void giaction$shieldColor(int color);
    }

    public record Shard(Vec3 pos, Element element, long born) {}
    private record Drop(Shard shard, double capacity) {}
    private record Shield(Element element, double remaining, long expires) {}
    private static final Map<ServerPlayer, Deque<Drop>> drops = new WeakHashMap<>();
    private static final Map<ServerPlayer, Shield> shields = new WeakHashMap<>();
    private static final Set<ServerPlayer> dirty = new LinkedHashSet<>();
    private static final int LIFETIME = 300;
    // BWIKI 游戏基本机制, 结晶盾等级系数, indexed by trigger level.
    private static final double[] BASE = {0,
            91.179, 98.707, 106.236, 113.764, 121.293, 128.821, 136.350, 143.878, 151.407, 158.936,
            169.991, 181.076, 192.190, 204.048, 215.938, 227.862, 247.685, 267.542, 287.431, 303.826,
            320.225, 336.627, 352.319, 368.010, 383.702, 394.432, 405.181, 415.949, 426.737, 437.544,
            450.600, 463.700, 476.845, 491.127, 502.554, 514.012, 531.409, 549.979, 568.584, 584.996,
            605.670, 626.386, 646.052, 665.755, 685.496, 700.839, 723.333, 745.865, 768.435, 786.791,
            809.538, 832.329, 855.162, 878.039, 899.484, 919.361, 946.039, 974.764, 1003.578, 1030.077,
            1056.635, 1085.246, 1113.924, 1149.258, 1178.064, 1200.223, 1227.660, 1257.243, 1284.917, 1314.752,
            1342.665, 1372.752, 1396.321, 1427.312, 1458.374, 1482.335, 1511.910, 1541.549, 1569.153, 1596.814,
            1622.419, 1648.073, 1666.376, 1684.678, 1702.980, 1726.104, 1754.671, 1785.866, 1817.137, 1851.060,
            1885.067, 1921.749, 1958.523, 2006.194, 2041.568, 2054.472, 2065.975, 2174.722, 2186.768, 2198.813};

    static double capacity(ReactionDamage.Origin source) {
        double em = Math.max(0, source.mastery());
        return BASE[Math.max(1, Math.min(100, source.level()))] * (1 + 40 * em / (9 * (1400 + em)));
    }

    static void spawn(LivingEntity target, Element element, ReactionDamage.Origin source) {
        var level = target.level();
        Vec3 forward = Vec3.directionFromRotation(0, target.getYRot());
        Vec3 pos = target.position().add(0, .42, 0);
        Vec3 front = pos.add(forward.scale(target.getBbWidth() / 2 + .5));
        if (level.noCollision(net.minecraft.world.phys.AABB.ofSize(front, .46, .6, .46))) pos = front;
        var drop = new Drop(new Shard(pos, element, level.getGameTime()), capacity(source));
        for (var player : level.players()) {
            if (!(player instanceof ServerPlayer p) || !p.isAlive() || p.isSpectator() || p.position().distanceToSqr(pos) > 32*32) continue;
            var queue = drops.computeIfAbsent(p, k -> new ArrayDeque<>());
            if (queue.size() >= 3) queue.removeFirst();
            queue.addLast(drop);
            dirty.add(p);
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer p)) return;
        long now = p.level().getGameTime();
        boolean active = ActionMotion.of(p).giaction$active() && p.isAlive() && !p.isSpectator();
        Shield shield = shields.get(p);
        if (shield != null && (!active || now >= shield.expires)) clearShield(p);
        var queue = drops.get(p);
        if (queue == null) return;
        var it = queue.iterator();
        while (it.hasNext()) {
            Drop drop = it.next();
            var shard = drop.shard;
            long age = now - shard.born;
            if (age >= LIFETIME || !p.isAlive()) {
                it.remove();
                dirty.add(p);
            } else if (active && age >= 6 && p.getBoundingBox().distanceToSqr(shard.pos) <= 1) {
                shields.put(p, new Shield(shard.element, drop.capacity, now + LIFETIME));
                ((Access)p).giaction$shieldColor(shard.element.color());
                it.remove();
                dirty.add(p);
            }
        }
        if (dirty.remove(p))
            ElementNetwork.send(p, new ElementNetwork.Shards(queue.stream().map(Drop::shard).toList()));
        if (queue.isEmpty()) drops.remove(p);
    }

    public static void clearShield(ServerPlayer p) {
        shields.remove(p);
        ((Access)p).giaction$shieldColor(0);
    }

    // Called after GI damage scaling, before stagger and vanilla absorption.
    public static boolean absorb(ServerPlayer p, LivingHurtEvent event) {
        Shield shield = shields.get(p);
        if (shield == null || shield.expires <= p.level().getGameTime()) return false;
        var source = event.getSource();
        Element type;
        if (source instanceof ReactionDamage reaction) type = reaction.attribute.element();
        else if (source instanceof CharacterHit hit) type = hit.attribute.element();
        else {
            if (!(source.getEntity() instanceof LivingEntity) && !source.is(DamageTypeTags.IS_PROJECTILE)
                    && !source.is(DamageTypeTags.IS_EXPLOSION)) return false;
            type = source.is(DamageTypeTags.IS_FIRE) ? Element.PYRO : Element.NEUTRAL;
        }
        double efficiency = type == shield.element ? 2.5 : 1;
        double damage = HealthUnits.CHARACTER.display(event.getAmount());
        double left = shield.remaining - damage / efficiency;
        if (left <= 0) clearShield(p);
        else shields.put(p, new Shield(shield.element, left, shield.expires));
        event.setAmount((float)HealthUnits.CHARACTER.vanilla(Math.max(0, -left * efficiency)));
        return true;
    }

    @SubscribeEvent
    public static void leave(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) reset(p);
    }

    @SubscribeEvent
    public static void change(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) reset(p);
    }

    private static void reset(ServerPlayer p) {
        drops.remove(p);
        dirty.remove(p);
        clearShield(p);
    }

    @SubscribeEvent
    public static void stop(ServerStoppedEvent event) {
        drops.clear();
        shields.clear();
        dirty.clear();
    }
}
