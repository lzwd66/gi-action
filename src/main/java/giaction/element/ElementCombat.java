package giaction.element;

import giaction.character.traveler_light.TravelerCombat;
import giaction.GIAction;
import giaction.artifact.ArtifactStat;
import giaction.movement.ActionMotion;
import giaction.party.*;
import giaction.world.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.*;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID)
public final class ElementCombat {
    public static long skillCooldownTicks(PartyCharacter caster) {
        // The elemental demos keep their one-tick attachment test cooldown.
        return caster == PartyCharacter.TRAVELER_LIGHT ? caster.kit().skill().cooldownMillis() / 50 : 1;
    }

    private static final String AURA = Reactions.KEY;
    private static final int NEARBY = 32;
    private static final List<Delivery> DELIVERIES = new ArrayList<>();
    private static final Map<ServerPlayer, Map<Source, Buff>> BUFFS = new WeakHashMap<>();
    private record Source(UUID player, PartyCharacter character) {}
    private record Buff(long until, double amount) {}
    private record Delivery(ServerPlayer recipient, Element element, int count, long arrival) {}

    private static CompoundTag data(ServerPlayer p) {
        var root = p.getPersistentData();
        var saved = root.getCompound(Player.PERSISTED_NBT_TAG);
        if (!root.contains(Player.PERSISTED_NBT_TAG)) root.put(Player.PERSISTED_NBT_TAG, saved);
        if (!saved.contains("GIActionEnergy")) saved.put("GIActionEnergy", new CompoundTag());
        return saved.getCompound("GIActionEnergy");
    }

    // Temporary effects travel with the existing owner-only state. Never persist them in energy NBT.
    private static final Map<ServerPlayer, CompoundTag> PANELS = new WeakHashMap<>();

    public static void sync(ServerPlayer p) {
        sendState(p, CombatPanel.snapshot(p));
    }

    private static void sendState(ServerPlayer p, CompoundTag panel) {
        PANELS.put(p, panel);
        var state = data(p).copy();
        state.put("Panel", panel);
        ElementNetwork.send(p, new ElementNetwork.State(state));
    }

    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public static void updatePanels(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        for (var player : event.getServer().getPlayerList().getPlayers()) {
            if (!ActionMotion.of(player).giaction$active()) continue;
            var next = CombatPanel.snapshot(player);
            if (!next.equals(PANELS.get(player))) sendState(player, next);
        }
    }

    // Keep absolute end ticks while down. Move both deadlines forward once on revival.
    public static void suspend(ServerPlayer p, PartyCharacter c) {
        var tag=data(p);
        tag.putDouble(c.id(),0);
        if (!tag.contains(c.id()+".down")) tag.putLong(c.id()+".down",p.level().getGameTime());
        sync(p);
    }

    public static void resume(ServerPlayer p, PartyCharacter c) {
        var tag=data(p);
        String marker=c.id()+".down";
        if (!tag.contains(marker)) return;
        long start=tag.getLong(marker);
        for (String suffix : List.of(".e",".q")) {
            String key=c.id()+suffix;
            long remaining=tag.getLong(key)-start;
            if (remaining>0) tag.putLong(key,p.level().getGameTime()+remaining);
            else tag.remove(key);
        }
        tag.remove(marker);
    }

    /** Flat rewards bypass recharge. Particle and charged rewards scale at their call sites. */
    public static void grant(ServerPlayer p, PartyCharacter c, double points) {
        if (add(data(p), c, points) && ActionMotion.of(p).giaction$active()) sync(p);
    }

    private static boolean add(CompoundTag tag, PartyCharacter c, double points) {
        if (tag.contains(c.id()+".down")) return false;
        double old = tag.getDouble(c.id());
        if (old >= Element.capacity(c) || !(points > 0)) return false;
        // Off-element, off-field particles can accumulate repeating thirds.
        tag.putDouble(c.id(), old + points >= Element.capacity(c) - 1e-9 ? Element.capacity(c) : old + points);
        return true;
    }

    private static double recharge(PartyConfiguration party, PartyCharacter c) {
        return party.stats(c).total(ArtifactStat.ENERGY_RECHARGE) / 100;
    }

    public static void charged(ServerPlayer p) {
        var party = ServerParty.combatParty(p);
        var c = party.selected();
        if (c != null) grant(p, c, recharge(party, c));
    }

    private static void absorb(ServerPlayer p, Element element, int count) {
        boolean changed = false;
        var tag = data(p);
        var party = ServerParty.combatParty(p);
        for (var c : party.members()) {
            double points = c == party.selected() ? 6 : 2;
            if (element != Element.NEUTRAL && c != PartyCharacter.TRAVELER_LIGHT && Element.of(c) != element) points /= 3;
            changed |= add(tag, c, count * points * recharge(party, c));
        }
        if (changed && ActionMotion.of(p).giaction$active()) sync(p);
    }

    public static void particles(LivingEntity source, Element element, int count) {
        if (!(source.level() instanceof ServerLevel level)) return;
        Vec3 origin = source.getBoundingBox().getCenter();
        if (count <= 0) return;
        long seed = source.getRandom().nextLong();
        for (var p : level.getServer().getPlayerList().getPlayers()) {
            if (p.isSpectator() || !p.isAlive()) continue;
            Vec3 start = p.level() == level ? origin : p.getBoundingBox().getCenter();
            int ticks = source == p ? 24 : 24 + (int)Math.min(36, start.distanceTo(p.position()));
            for (int i = 0; i < count; i++)
                ElementNetwork.send(p, new ElementNetwork.Effect(start, element, 0, ticks, seed + 0x9E3779B97F4A7C15L * i));
            DELIVERIES.add(new Delivery(p, element, count, level.getGameTime() + ticks));
        }
    }

    static void cast(ServerPlayer p, PartyCharacter c, boolean burst) {
        if (p == null || giaction.party.PartyDeath.down(p) || !TravelerCombat.canCast(p) || Reactions.frozen(p) || !p.isAlive() || p.isSpectator() || !ActionMotion.of(p).giaction$active()
                || p.containerMenu != p.inventoryMenu) return;
        var party = ServerParty.combatParty(p);
        if (c != party.selected()) return;
        var tag = data(p);
        String key = c.id() + (burst ? ".q" : ".e");
        long now = p.level().getGameTime();
        if (tag.getLong(key) > now || burst && tag.getDouble(c.id()) < Element.capacity(c)) return;
        var kit = c.kit();
        var talent = kit.talents().isEmpty() ? null : burst ? kit.burst() : kit.skill();
        long cooldown = burst ? (talent == null ? 160 : talent.cooldownMillis() / 50) : skillCooldownTicks(c);
        tag.putLong(key, now + cooldown);
        if (burst) tag.putDouble(c.id(), 0);
        sync(p);
        Element el = Element.of(c);
        if (c == PartyCharacter.TRAVELER_LIGHT) {
            TravelerCombat.cast(p,burst);
            return;
        }
        if (!el.wave()) return;
        int radius = burst ? 12 : 6;
        int duration = radius * 20 / 12;
        double scale = talent.multiplier(burst ? "large" : "wave", party.levels().effectiveTalent(c, talent), false);
        var center = p.position();
        resolveWave(p, party, el, scale, radius, burst);
        ElementNetwork.broadcast(p, new ElementNetwork.Effect(center.add(0, .25, 0), el, radius, duration, 0));
    }

    public static double bonus(ServerPlayer p) {
        var buffs = BUFFS.get(p);
        if (buffs == null) return 0;
        buffs.values().removeIf(b -> b.until <= p.level().getGameTime());
        return buffs.values().stream().mapToDouble(Buff::amount).sum();
    }

    private static void empower(ServerPlayer p, PartyConfiguration party) {
        var c = party.selected();
        int asc = party.levels().progress(c).ascension();
        if (asc < 1) return;
        var source = new Source(p.getUUID(), c);
        var buff = new Buff(p.level().getGameTime() + 400, asc >= 4 ? .4 : .2);
        for (var other : p.serverLevel().players()) {
            if (p.distanceToSqr(other) <= NEARBY * NEARBY)
                BUFFS.computeIfAbsent(other, ignored -> new HashMap<>()).put(source, buff);
        }
    }

    public static ElementGauge.Result apply(LivingEntity target, Element element, double units) {
        return Reactions.apply(target, element, units, ReactionDamage.Origin.environment(target));
    }

    @SubscribeEvent
    public static void tracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer p && event.getTarget() instanceof LivingEntity target) {
            var layers = target.getPersistentData().getCompound(AURA);
            if (!layers.isEmpty() && new ElementGauge(layers).mask(p.level().getGameTime()) != 0)
                ElementNetwork.send(p, new ElementNetwork.Aura(target.getId(), layers.copy()));
        }
    }

    // Preserve the outward hit order while resolving every target at cast time.
    private static void resolveWave(ServerPlayer caster, PartyConfiguration party, Element element,
                                    double scale, int radius, boolean burst) {
        var center = caster.position();
        var area = new AABB(center, center).inflate(radius, 3, radius);
        if (element == Element.PYRO || element == Element.ELECTRO)
            DendroCore.area(caster.serverLevel(), center, radius, 3, element, ReactionDamage.Origin.player(caster, party));
        var rules = WorldLevel.get(caster.server).rules(TargetRules.Group.ATTACK);
        var hits = caster.level().getEntitiesOfClass(LivingEntity.class, area, mob ->
                mob != caster && mob.isAlive() && mob.isAttackable() && !mob.isSpectator()
                && !caster.isAlliedTo(mob) && !(MobStats.appliesTo(mob) && TargetRules.friendly(mob))
                && horizontalDistanceSquared(mob, center) <= radius * radius && !rules.matches(caster, mob));
        hits.sort(Comparator.comparingDouble(m -> horizontalDistanceSquared(m, center)));
        var application = new ElementApplication(burst ? "burst" : "skill", burst ? 2 : 1);
        boolean damaged = false;
        for (var mob : hits) {
            if (!mob.isAlive() || !CharacterHit.wave(caster, party, mob, element, scale, application, burst)) continue;
            if (!burst && !damaged) particles(mob, element, 2);
            damaged = true;
        }
        if (damaged) empower(caster, party);
    }

    private static double horizontalDistanceSquared(LivingEntity mob, Vec3 center) {
        var b = mob.getBoundingBox();
        double x = Math.max(0, Math.max(b.minX - center.x, center.x - b.maxX));
        double z = Math.max(0, Math.max(b.minZ - center.z, center.z - b.maxZ));
        return x*x + z*z;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        DELIVERIES.removeIf(d -> {
            if (d.recipient.isRemoved() || !d.recipient.isAlive()) return true;
            if (d.recipient.level().getGameTime() < d.arrival) return false;
            absorb(d.recipient, d.element, d.count);
            return true;
        });
    }

    @SubscribeEvent
    public static void stop(ServerStoppedEvent event) {
        DELIVERIES.clear();
        BUFFS.clear();
        PANELS.clear();
    }
}
