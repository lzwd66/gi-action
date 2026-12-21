package giaction.character.traveler_light;

import giaction.element.*;
import giaction.element.ElementNetwork.Light;
import giaction.element.ElementNetwork.LightKind;
import giaction.world.CharacterHit.Snapshot;
import giaction.movement.ActionMotion;
import giaction.movement.ServerActionMotion;
import giaction.party.ServerParty;
import giaction.world.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import java.util.*;

import static giaction.element.Element.*;
import static giaction.party.PartyCharacter.TRAVELER_LIGHT;
import static giaction.character.traveler_light.TravelerLightTalent.*;

final class TravelerSkills {
    private static final double RAIN_DAMAGE_RADIUS=1.5;
    private static final Element[] PRIORITY = {PYRO,HYDRO,ELECTRO,CRYO,ANEMO,DENDRO,GEO,NEUTRAL};
    private final TravelerCombat state;
    private final ServerPlayer p;
    private final List<Shot> shots = new ArrayList<>();
    private static final ElementApplication FIRST = new ElementApplication("light_bullet",2);
    private static final ElementApplication RING = new ElementApplication("light_bullet",1);
    private static final ElementApplication RAIN = new ElementApplication("eternal",0,ElementApplication.Rule.INDEPENDENT);
    private static final ElementApplication WAVE = new ElementApplication("wave",0);
    private static final ElementApplication SLASH = new ElementApplication("slash",0);
    private boolean right;
    private long waveAt=-1, burstStart=-1;
    private int cost, emitted, queued=-1;
    private Vec3 center, waveCenter;
    private boolean rewarded;

    private record Shot(long impact, LivingEntity target, Vec3 end, Element element, boolean ring) {}
    TravelerSkills(TravelerCombat state) { this.state=state; p=state.player; }

    void cast(boolean burst) {
        ServerActionMotion.startSkill(p);
        state.cast=burst ? (state.stacks>0 ? TravelerCast.SLASH : TravelerCast.RAIN) : TravelerCast.SKILL;
        state.lockEnd=state.now()+state.cast.lock;
        queued=-1;
        if (burst) {
            center=p.position();
            cost=state.stacks;
            state.burst(cost);
            burstStart=state.now();
            emitted=0;
            ElementNetwork.broadcast(p,new ElementNetwork.Effect(center.add(0,2.65,0),NEUTRAL,3,40,p.getRandom().nextLong()));
        } else {
            waveCenter=p.position();
            waveAt=state.lockEnd;
            launchVolley();
        }
        state.sync();
    }

    void queue(int slot) {
        if (state.lockEnd-state.now()<=5) queued=slot;
    }

    boolean ready() {
        return waveAt<0 && burstStart<0;
    }

    void tick() {
        long now=state.now();
        if (waveAt>=0 && now>=waveAt) {
            waveAt=-1;
            wave();
        }
        if (burstStart>=0) {
            int elapsed=(int)(now-burstStart);
            int due=(30+cost)*Math.min(40,elapsed+1)/40;
            while (emitted<due) { rain(); emitted++; }
            if (elapsed>=40) {
                burstStart=-1;
                if (cost>0) slash();
            }
        }
        // Query once for this tick's landing sites. The section index stores a large mob by
        // its origin, which may be a whole section away from the part touching a small blast.
        AABB sites=null;
        for (var shot:shots) {
            if (shot.impact>now || shot.target!=null) continue;
            var point=new AABB(shot.end,shot.end);
            sites=sites==null ? point : sites.minmax(point);
        }
        List<LivingEntity> candidates=sites==null ? List.of() :
                p.level().getEntitiesOfClass(LivingEntity.class,sites.inflate(16+RAIN_DAMAGE_RADIUS),
                        mob -> mob!=p && mob.isAlive());
        // Each impact may launch a new coordinated shot. Only resolve the original batch.
        for (int i=0, count=shots.size(); i<count; i++) {
            var shot=shots.get(i);
            if (shot.impact>now) continue;
            if (shot.target==null) land(shot,candidates);
            else impact(shot);
        }
        shots.removeIf(shot -> shot.impact<=now);
        if (queued>=0 && now>=state.lockEnd) {
            int slot=queued;
            queued=-1;
            ServerParty.select(p,slot);
        }
    }

    private boolean allowed(LivingEntity mob, boolean lock) {
        if (mob==p || !mob.isAlive() || mob.isSpectator() || !mob.isAttackable()
                || mob.level()!=p.level() || p.isAlliedTo(mob)) return false;
        if ((lock && mob instanceof ArmorStand) || (MobStats.appliesTo(mob) && TargetRules.friendly(mob))) return false;
        var world=WorldLevel.get(p.server);
        return !world.rules(TargetRules.Group.ATTACK).matches(p,mob)
                && (!lock || !world.rules(TargetRules.Group.LOCK).matches(p,mob));
    }

    private List<LivingEntity> targets(Vec3 at, double radius, boolean lock) {
        var hits=p.level().getEntitiesOfClass(LivingEntity.class,new AABB(at,at).inflate(radius+.001),
                mob -> mob.getBoundingBox().distanceToSqr(at)<=radius*radius && allowed(mob,lock));
        if (lock) hits.sort(Comparator.comparingDouble(m -> m.getBoundingBox().distanceToSqr(at)));
        return hits;
    }

    private Element convert(LivingEntity target) {
        int mask=new ElementGauge(target.getPersistentData().getCompound(Reactions.KEY)).mask(state.now());
        for (var type : PRIORITY) if ((mask & (1<<type.ordinal()))!=0) {
            return switch (type) {
                case PYRO -> HYDRO;
                case HYDRO -> DENDRO;
                case ELECTRO -> CRYO;
                case CRYO -> PYRO;
                case DENDRO -> p.getRandom().nextBoolean() ? ELECTRO : HYDRO;
                default -> NEUTRAL;
            };
        }
        return NEUTRAL;
    }

    void coordinate() {
        var enemies=targets(p.position(),15,true);
        if (!enemies.isEmpty()) shoot(enemies.get(0),state.ring,true);
    }

    private void launchVolley() {
        var center=waveCenter;
        rewarded=false;
        state.gain(15);
        state.ringEnd=state.now()+(state.lit()>=4 ? 320 : 200);
        int[] votes=new int[PRIORITY.length];
        var enemies=targets(center,15,true);
        for (int i=0;i<Math.min(10,enemies.size());i++) {
            var target=enemies.get(i);
            var type=convert(target);
            votes[type.ordinal()]++;
            shoot(target,type,false);
        }
        state.ring=NEUTRAL;
        int best=0;
        for (Element candidate : PRIORITY) {
            if (votes[candidate.ordinal()]>best) {
                best=votes[candidate.ordinal()];
                state.ring=candidate;
            }
        }
    }

    private void wave() {
        var center=waveCenter;
        ElementNetwork.broadcast(p,new ElementNetwork.Effect(center.add(0,.38,0),NEUTRAL,6,14,p.getRandom().nextLong()));
        for (var mob : targets(center,6,false))
            if (hit(mob,SKILL,"wave",NEUTRAL,WAVE,1,impactPanel())) reward(mob);
    }

    private void reward(LivingEntity mob) {
        if (!rewarded) {
            rewarded=true;
            ElementCombat.particles(mob,NEUTRAL,5);
        }
    }

    private Snapshot impactPanel() {
        return Snapshot.capture(p, state.party(), TRAVELER_LIGHT);
    }

    private void shoot(LivingEntity mob, Element type, boolean ring) {
        right=!right;
        float facing=ActionMotion.of(p).giaction$facing();
        float angle=facing+(right ? 90 : -90);
        if (!ring) angle+=p.getRandom().nextFloat()*70-35;
        var from=ring ? ElementNetwork.ringPoint(p.position(),ActionMotion.forward(facing),state.now(),right)
                : p.position().add(0,1.65,0).add(ActionMotion.forward(angle).scale(.48));
        var end=mob.getBoundingBox().getCenter();
        int ticks=(ring ? 8 : 6)+(int)Math.ceil(from.distanceTo(end)*.31);
        shots.add(new Shot(state.now()+ticks,mob,end,type,ring));
        state.gain(type==NEUTRAL ? 1 : 2);
        ElementNetwork.broadcast(p,new Light(ring ? LightKind.RING : LightKind.SEEK,p.getId(),state.now(),
                ticks,from,end,type,mob.getId(),Float.floatToIntBits(angle)));
    }

    private void impact(Shot shot) {
        var mob=shot.target;
        if (!allowed(mob,false)) return;
        var type=shot.element;
        var panel=impactPanel();
        var source=panel.origin();
        var at=mob.getBoundingBox().getCenter();
        if (shot.ring) state.ringShot=source;
        try {
            // A nearby core is a separate target, never gated by the mob’s ICD.
            DendroCore.area(p.serverLevel(),at,.6,.6,type,source);
            boolean damaged=hit(mob,SKILL,type==NEUTRAL ? "light" : "elemental",type,
                    shot.ring ? RING : FIRST,1,panel);
            if (!shot.ring && damaged) reward(mob);
            state.shred(mob,type);
            visual(LightKind.IMPACT,at,at,type,6,-1);
        } finally { state.ringShot=null; }
    }

    private void rain() {
        var rng=p.getRandom();
        double a=rng.nextDouble()*Math.PI*2, r=12*Math.sqrt(rng.nextDouble());
        Vec3 at=center.add(Math.cos(a)*r,0,Math.sin(a)*r);
        // Block-only trace. No targeting, entity collision or damage during flight.
        var ground=p.level().clip(new ClipContext(at.add(0,6,0),
                new Vec3(at.x,p.level().getMinBuildHeight()-1,at.z),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
        Element type=PRIORITY[rng.nextInt(7)];
        int ticks=14+rng.nextInt(7);
        // A shot over the void still plays its flight but has no impact.
        if (ground.getType()==HitResult.Type.MISS) {
            at=at.add(0,-8,0);
        } else {
            at=ground.getLocation();
            shots.add(new Shot(state.now()+ticks,null,at,type,false));
        }
        visual(LightKind.RAIN,center.add(0,1.7,0),at,type,ticks,-1);
    }

    private void land(Shot shot,List<LivingEntity> candidates) {
        var panel=impactPanel();
        var source=panel.origin();
        DendroCore.area(p.serverLevel(),shot.end,RAIN_DAMAGE_RADIUS,RAIN_DAMAGE_RADIUS,shot.element,source);
        for (var mob : candidates) {
            if (mob.getBoundingBox().distanceToSqr(shot.end)>RAIN_DAMAGE_RADIUS*RAIN_DAMAGE_RADIUS ||
                    !allowed(mob,false)) continue;
            hit(mob,BURST,"eternal",shot.element,RAIN,1,panel);
            state.shred(mob,shot.element);
        }
        visual(LightKind.LANDING,shot.end,shot.end,shot.element,8,-1);
    }

    private void slash() {
        var at=center.add(0,1,0);
        var front=ActionMotion.forward(ActionMotion.of(p).giaction$facing());
        int hand=p.getMainArm()==net.minecraft.world.entity.HumanoidArm.LEFT ? -1 : 1;
        ElementNetwork.broadcast(p,new Light(LightKind.SLASH,p.getId(),state.now(),28,at,front,NEUTRAL,-1,hand));
        // Read the live panel once for the whole slash, before spending its reserved insight.
        var panel=impactPanel();
        for (var mob : targets(center,15,false)) hit(mob,BURST,"slash",NEUTRAL,SLASH,cost,panel);
        state.consumeInsight(cost);
    }

    private boolean hit(LivingEntity target, TravelerLightTalent talent, String key,
                        Element element, ElementApplication application, int count, Snapshot panel) {
        var party=state.party();
        int rank=party.levels().effectiveTalent(TRAVELER_LIGHT,talent);
        return CharacterHit.strike(p,party,TRAVELER_LIGHT,target,target.getBoundingBox().getCenter(),
                element==NEUTRAL ? DamageAttribute.LIGHT : DamageAttribute.from(element),talent.multiplier(key,rank,false)*count,talent.multiplier(key,rank,true)*count,
                application,panel,
                application==RING ? CharacterHit.Kind.COORDINATED :
                        talent==BURST ? CharacterHit.Kind.BURST : CharacterHit.Kind.SKILL);
    }

    private void visual(LightKind kind, Vec3 from, Vec3 to, Element type, int duration, int id) {
        ElementNetwork.broadcast(p,new Light(kind,p.getId(),state.now(),duration,from,to,type,id,p.getRandom().nextInt()));
    }
}
