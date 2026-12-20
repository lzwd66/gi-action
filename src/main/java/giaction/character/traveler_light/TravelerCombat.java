package giaction.character.traveler_light;

import giaction.GIAction;
import giaction.artifact.ArtifactStat;
import giaction.element.*;
import giaction.element.ElementNetwork.Light;
import giaction.element.ElementNetwork.LightKind;
import giaction.element.ReactionDamage.Origin;
import giaction.movement.ActionMotion;
import giaction.party.*;
import giaction.world.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;
import java.util.*;

import static giaction.element.Element.*;
import static giaction.party.PartyCharacter.TRAVELER_LIGHT;

/** Server-owned, temporary combat state. One instance per participating Traveler. */
@Mod.EventBusSubscriber(modid = GIAction.MOD_ID)
public final class TravelerCombat {
    public static final String INSIGHT = "traveler_light.insight";
    private static final Map<ServerPlayer, TravelerCombat> ACTIVE = new HashMap<>();
    private static final Map<LivingEntity, long[]> SHRED = new WeakHashMap<>();
    private static final UUID SPEED = UUID.fromString("bc24b7e9-5824-4f7e-b6ba-1cd909be6542");
    private static final int RANGE = 32;
    final ServerPlayer player;
    final TravelerSkills skills;
    final long[] recent = new long[Element.values().length];
    int stacks;
    long expires, ringEnd, lockEnd;
    TravelerCast cast = TravelerCast.NONE;
    Element ring = NEUTRAL;
    Origin ringShot;
    boolean dirty;
    private long infusionEnd, elevatedEnd, burstEnd;
    private Element base = NEUTRAL, trigger = NEUTRAL;
    private int elevated;
    private boolean spent;
    private Element first = NEUTRAL, second = NEUTRAL;

    private TravelerCombat(ServerPlayer p) {
        player = p;
        skills = new TravelerSkills(this);
    }

    long now() { return player.level().getGameTime(); }
    PartyConfiguration party() { return ServerParty.combatParty(player); }
    int lit() { return party().levels().constellation(TRAVELER_LIGHT).lit(); }
    int asc() { return party().levels().progress(TRAVELER_LIGHT).ascension(); }

    private static boolean eligible(ServerPlayer p) {
        return p.isAlive() && !giaction.party.PartyDeath.down(p) && !p.isSpectator() && ActionMotion.of(p).giaction$active()
                && ServerParty.combatParty(p).members().contains(TRAVELER_LIGHT);
    }

    private boolean near(Entity p) {
        return player.level() == p.level() && player.distanceToSqr(p) <= RANGE*RANGE;
    }

    public static boolean locked(ServerPlayer p) {
        var s = ACTIVE.get(p);
        return s != null && s.lockEnd > s.now();
    }

    public static boolean bufferSwitch(ServerPlayer p, int slot) {
        if (!locked(p)) return false;
        ACTIVE.get(p).skills.queue(slot);
        return true;
    }

    public static boolean canCast(ServerPlayer p) {
        var s = ACTIVE.get(p);
        if (s==null) return true;
        if (locked(p)) return false;
        // Finish a strike and any queued switch due on the very same tick before validating a new cast.
        if (!s.skills.ready()) s.skills.tick();
        return s.skills.ready();
    }

    public static void coordinate(ServerPlayer p) {
        var s = ACTIVE.get(p);
        if (s != null && s.ringEnd > s.now()) s.skills.coordinate();
    }

    public static void cast(ServerPlayer p, boolean burst) {
        ACTIVE.computeIfAbsent(p, TravelerCombat::new).skills.cast(burst);
    }

    void gain(int n) {
        int cap = lit() >= 4 ? 120 : 60;
        int next = Math.min(cap, stacks+n+(cap==120 ? 1 : 0));
        dirty |= next != stacks;
        stacks = next;
        expires = now()+400;
    }

    void burst(int cost) {
        spent = cost > 0;
        if (spent) stacks = 0;
        else gain(35);
        if (lit() >= 6) burstEnd = now()+500;
    }

    public static void reacted(Entity victim, Origin origin, Element aura, Element input) {
        if (origin == null || origin.owner() == null || victim.getServer() == null) return;
        var p = victim.getServer().getPlayerList().getPlayer(origin.owner());
        if (p == null || !ActionMotion.of(p).giaction$active()) return;
        for (var s : ACTIVE.values()) if (s.near(p)) s.gain(4);
        var s = ACTIVE.get(p);
        if (s == null || !TRAVELER_LIGHT.id().equals(origin.character()) || s.lit()<1 || input==NEUTRAL) return;
        s.base = aura;
        s.trigger = input;
        s.infusionEnd = s.now()+120;
        // A nested reaction retains the same Origin. Do not confer the ring bonus
        // on unrelated projectiles from this character during the same tick.
        if (origin == s.ringShot && s.lit() >= 6) {
            s.elevated = (1 << aura.ordinal()) | (1 << input.ordinal());
            s.elevatedEnd = s.now()+80;
        }
    }

    public static void chargeStart(ServerPlayer p) {
        var s = ACTIVE.get(p);
        if (s == null) return;
        s.first = s.infusionEnd > s.now() ? s.base : NEUTRAL;
        s.second = s.infusionEnd > s.now() ? s.trigger : NEUTRAL;
        s.sync();
    }

    public static Element infusion(ServerPlayer p, boolean second) {
        var s = ACTIVE.get(p);
        return s == null ? NEUTRAL : second ? s.second : s.first;
    }

    void shred(LivingEntity target, Element type) {
        if (lit() < 2) return;
        var times = SHRED.computeIfAbsent(target, k -> new long[Element.values().length]);
        times[type.ordinal()] = now() + (type == NEUTRAL ? 200 : 80);
    }

    public static double reduction(LivingEntity target, Element type) {
        if (type == NEUTRAL) return 0;
        var times = SHRED.get(target);
        if (times == null) return 0;
        long now = target.level().getGameTime();
        return (times[NEUTRAL.ordinal()] > now ? .1 : 0) + (times[type.ordinal()] > now ? .25 : 0);
    }

    public static double attack(ServerPlayer p, PartyCharacter c, CharacterStats stats) {
        int count = 0;
        if (ServerParty.combatParty(p).selected()==c)
            for (var s : ACTIVE.values()) if (s.near(p) && s.lit()>=4) count = Math.max(count, s.stacks);
        return stats.total(ArtifactStat.ATK)+stats.base(ArtifactStat.ATK)*.002*count;
    }

    public static double mastery(ServerPlayer p, PartyCharacter c, CharacterStats stats) {
        var s = ACTIVE.get(p);
        return stats.total(ArtifactStat.ELEMENTAL_MASTERY) +
                (c==TRAVELER_LIGHT && s!=null && s.ringEnd>s.now() && s.asc()>=4
                        ? Math.min(300,.15*attack(p,c,stats)) : 0);
    }

    // Different named effects add. Repeated copies of one party effect use the strongest.
    public record Buffs(double bonus, double critical, double elevation) {}
    public static Buffs buffs(ServerPlayer p, DamageAttribute attribute) {
        Element type = attribute.element();
        boolean light = attribute == DamageAttribute.LIGHT;
        double gift=0, infusion=0, ascent=0, crit=0, elevation=0;
        for (var s : ACTIVE.values()) {
            if (!s.near(p)) continue;
            long now=s.now();
            if (!light && s.asc()>=1) gift=Math.max(gift,s.stacks*(type==NEUTRAL ? .009 : .004));
            if (!light && s.infusionEnd>now && (type==s.base || type==s.trigger)) infusion=.2;
            if (!light && s.elevatedEnd>now && (s.elevated & (1<<type.ordinal()))!=0) elevation=.15;
            if (s.burstEnd>now && s.spent==light) crit=Math.max(crit,light || type!=NEUTRAL ? 1 : 1.5);
            if (light) {
                int count=0;
                for (long until : s.recent) if (until>now) count++;
                if (count>=3) {
                    double atk=attack(s.player,TRAVELER_LIGHT,s.party().stats(TRAVELER_LIGHT));
                    ascent=Math.max(ascent, Math.min(40,atk/50)*(count>=5 ? .015 : count==4 ? .009 : .005));
                }
            }
        }
        return new Buffs(gift+infusion+ascent,crit,elevation);
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void damaged(LivingDamageEvent event) {
        if (event.getAmount()<=0 || event.getEntity().level().isClientSide || ACTIVE.isEmpty()) return;
        var source=event.getSource();
        var victim=event.getEntity();
        Element type=DamageAttribute.of(source).element();
        for (var s : ACTIVE.values()) {
            if ((source.getEntity() instanceof ServerPlayer p && s.near(p)) ||
                    (victim instanceof ServerPlayer && s.near(victim))) s.expires=s.now()+400;
            if (type!=NEUTRAL && s.near(victim) && !TargetRules.friendly(victim))
                s.recent[type.ordinal()]=s.now()+200;
        }
    }

    private Light snapshot() {
        // Signed remaining lock preserves the original animation clock through recovery and insight updates.
        var active = lockEnd>0 && now()-lockEnd<cast.length-cast.lock ? cast : TravelerCast.NONE;
        int remaining = active==TravelerCast.NONE ? 0 : (int)(lockEnd-now());
        return new Light(LightKind.STATE,player.getId(),now(),(int)Math.max(0,ringEnd-now()),
                Vec3.ZERO,Vec3.ZERO,ring,remaining,stacks | first.ordinal()<<8 | second.ordinal()<<12 | active.flags());
    }

    void sync() {
        ElementNetwork.broadcast(player,snapshot());
        dirty=false;
    }

    @SubscribeEvent
    public static void track(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer observer && event.getTarget() instanceof ServerPlayer p) {
            var s=ACTIVE.get(p);
            if (s!=null) ElementNetwork.send(observer,s.snapshot());
        }
    }

    private static void speed(ServerPlayer p, boolean on) {
        var attr=p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attr==null || (attr.getModifier(SPEED)!=null)==on) return;
        if (on) attr.addTransientModifier(new AttributeModifier(SPEED,"traveler_light.journey",.2,
                AttributeModifier.Operation.MULTIPLY_TOTAL));
        else attr.removeModifier(SPEED);
    }

    public static void reset(ServerPlayer p) {
        CoordinatedAttacks.reset(p);
        var s=ACTIVE.remove(p);
        speed(p,false);
        if (s==null || p.isRemoved()) return;
        s.stacks=0;
        s.lockEnd=s.ringEnd=0;
        s.first=s.second=NEUTRAL;
        s.sync();
    }

    @SubscribeEvent
    public static void leave(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) ACTIVE.remove(p);
    }

    @SubscribeEvent
    public static void change(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) reset(p);
    }

    @SubscribeEvent
    public static void stop(ServerStoppedEvent e) { ACTIVE.clear(); SHRED.clear(); }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase!=TickEvent.Phase.END) return;
        var players=e.getServer().getPlayerList().getPlayers();
        ACTIVE.keySet().removeIf(ServerPlayer::isRemoved);
        for (var p : players) {
            if (eligible(p)) ACTIVE.computeIfAbsent(p, TravelerCombat::new);
            else if (ACTIVE.containsKey(p)) reset(p);
        }
        for (var p : players)
            speed(p,ActionMotion.of(p).giaction$active() && ACTIVE.values().stream().anyMatch(s -> s.near(p)));
        for (var s : List.copyOf(ACTIVE.values())) {
            if (s.stacks>0 && s.expires<=s.now()) { s.stacks=0; s.dirty=true; }
            s.skills.tick();
            if (s.dirty) s.sync();
        }
    }
}
