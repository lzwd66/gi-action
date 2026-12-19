package giaction.client;

import giaction.character.traveler_light.TravelerCast;

import com.mojang.blaze3d.systems.RenderSystem;
import giaction.element.Element;
import giaction.element.ElementNetwork.Light;
import giaction.element.ElementNetwork.LightKind;
import giaction.movement.ActionMotion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import java.util.*;
import static java.lang.Math.*;

/** Time-stamped world effects. All shots share one translucent draw call. */
public final class TravelerEffects {
    private static final Map<Integer,Light> states=new HashMap<>();
    private static final Map<Integer,Long> recorded=new HashMap<>();
    private static final List<Light> shots=new ArrayList<>();
    private static final int WHITE=0xFFFEF7, INK=0x15112B;
    private static final double TAU=2*PI;
    private static ClientLevel world;
    private static Vec3 camera;
    private static Matrix4f view;
    private static float partial;
    private static double now;
    private static boolean visible;

    static void clear() { states.clear(); recorded.clear(); shots.clear(); world=null; visible=false; }

    public static void receive(Light e) {
        var level=Minecraft.getInstance().level;
        if (world!=level) { clear(); world=level; }
        if (level==null) return;
        if (e.kind()==LightKind.STATE) {
            var previous=states.put(e.owner(),e);
            // Insight updates repeat this state. Only a newly recorded ring starts the transition.
            if (e.ticks()==0) recorded.remove(e.owner());
            else if (previous==null || previous.start()+previous.ticks()!=e.start()+e.ticks())
                recorded.put(e.owner(),e.start());
        } else shots.add(e);
    }

    static boolean locked(Entity p) {
        var s=states.get(p.getId());
        return s!=null && p.level()==world && world.getGameTime()<s.start()+s.target();
    }

    static TravelerCast cast(Player player) {
        var s=states.get(player.getId());
        if (s==null || world!=player.level() || !player.isAlive() ||
                ClientPartyState.customSkin(player.getUUID())!=null) return TravelerCast.NONE;
        var cast=TravelerCast.fromFlags(s.value());
        long elapsed=world.getGameTime()-(s.start()+s.target()-cast.lock);
        return elapsed<cast.length ? cast : TravelerCast.NONE;
    }

    static int insight(Player p) {
        var s=states.get(p.getId());
        return s==null ? 0 : s.value()&255;
    }

    public static int infusion(Player p, boolean second, int fallback) {
        var s=states.get(p.getId());
        if (s==null) return fallback;
        var type=Element.values()[s.value()>>(second ? 12 : 8)&7];
        return type==Element.NEUTRAL ? fallback : type.color();
    }

    static void prepare(RenderLevelStageEvent event) {
        if (world==null || world!=Minecraft.getInstance().level) { clear(); return; }
        partial=event.getPartialTick();
        now=world.getGameTime()+(double)partial;
        camera=event.getCamera().getPosition();
        shots.removeIf(e -> now>=e.start()+e.ticks());
        states.values().removeIf(e -> world.getEntity(e.owner())==null && now>e.start()+20);
        recorded.keySet().removeIf(id -> !states.containsKey(id));
        visible=!shots.isEmpty() || states.values().stream().anyMatch(e -> now<e.start()+e.ticks());
        if (visible) view=new Matrix4f(RenderSystem.getModelViewMatrix()).mul(event.getPoseStack().last().pose());
    }

    static boolean visible() { return visible; }

    static void render() {
        if (!visible) return;
        LightRealmEffects.batch(() -> {
            for (var e:states.values()) {
                if (now>=e.start()+e.ticks() || !(world.getEntity(e.owner()) instanceof Player p)) continue;
                var front=ActionMotion.forward(CommonPlayerMotion.facing(p,partial));
                var at=p.getPosition(partial).add(0,1.32+.035*sin(now*.12),0).subtract(front.scale(.54));
                if (camera.distanceToSqr(at)<4096) ring(canvas(at),front,e);
            }
            for (var e:shots) {
                if (camera.distanceToSqr(e.from())>80*80) continue;
                var g=canvas(e.from());
                double t=max(0,(now-e.start())/e.ticks());
                switch (e.kind()) {
                    case SEEK, RING, RAIN -> bolt(g,e,t);
                    case LANDING -> landing(g,e,t);
                    case SLASH -> slash(g,e,t);
                    case IMPACT -> impact(g,e,t);
                    default -> {}
                }
            }
        });
    }

    private static LightRealmEffects canvas(Vec3 at) {
        var pos=at.subtract(camera);
        return new LightRealmEffects(new Matrix4f(view).translate((float)pos.x,(float)pos.y,(float)pos.z),
                pos.reverse(),2,.5F,0);
    }

    private static Vec3 circle(Vec3 side,double a,double r) {
        return side.scale(r*cos(a)).add(0,r*sin(a),0);
    }

    private static void ring(LightRealmEffects g, Vec3 front, Light e) {
        Vec3 side=new Vec3(-front.z,0,front.x);
        double fade=min(1,(e.start()+e.ticks()-now)/7);
        double blend=min(1,max(0,(now-recorded.getOrDefault(e.owner(),e.start()))/8));
        blend=blend*blend*(3-2*blend);
        double phase=now*.021;
        int rim=e.element()==Element.NEUTRAL ? WHITE : mix(WHITE,e.element().color(),blend);
        for (int i=0;i<84;i++) {
            double a=TAU*i/84+phase, b=a+TAU/84;
            double flow=2*a-now*.27;
            double peak=pow(.5+.5*cos(flow),6);
            int hue=LightRealmEffects.prism(a*2-now*.36);
            Vec3 p=circle(side,a,.57), q=circle(side,b,.57);
            g.line(p,q,.057,rim,.34*fade);
            g.line(p,q,.025,rim,.96*fade);
            g.line(p,q,.012,WHITE,fade);
            if (i%12<7) g.line(circle(side,a,.49),circle(side,b,.49),.007,rim,.76*fade);
            if (peak>.01) {
                g.line(circle(side,a,.608),circle(side,b,.608),.011,hue,.94*peak*fade);
                g.glow(p,.115,.115,hue,.52*peak*fade);
            }
            if (i%12==0) {
                double pulse=.83+.22*peak;
                g.glow(p,.18,.18,rim,.73*pulse*fade);
                g.star(p,.135*pulse,INK,fade,16);
                g.star(p,.106*pulse,WHITE,fade,16);
            }
        }
    }

    private static int mix(int a,int b,double t) {
        int color=0;
        for(int shift=0;shift<=16;shift+=8)
            color|=(int)round((a>>shift&255)*(1-t)+(b>>shift&255)*t)<<shift;
        return color;
    }

    private static Vec3 flight(Vec3 delta,Vec3 outward,boolean rain,double t) {
        if (rain) return delta.scale(t).add(outward.scale(4*t*(1-t)));
        double arc=6*t*(1-t)*(1-t);
        return delta.scale(t*t*(1.65-.65*t)).add(outward.scale(arc*1.45)).add(0,arc*1.38,0);
    }

    // Refraction travels along the edge independently of elemental conversion.
    private static double conversion(Light e,double t) {
        double blend=e.element()==Element.NEUTRAL ? 0 : min(1,max(0,(t-.25)/.43));
        return blend*blend*(3-2*blend);
    }

    private static void bolt(LightRealmEffects g,Light e,double t) {
        boolean rain=e.kind()==LightKind.RAIN;
        var target=rain ? null : world.getEntity(e.target());
        Vec3 end=target==null ? e.to() : target.getPosition(partial).add(0,target.getBbHeight()*.5,0);
        Vec3 delta=end.subtract(e.from());
        Vec3 outward=rain ? new Vec3(0,5.4+1.5*cos(e.value()),0) : ActionMotion.forward(Float.intBitsToFloat(e.value()));
        double converted=conversion(e,t);
        int hue=mix(WHITE,e.element().color(),converted);
        Vec3 head=flight(delta,outward,rain,t), prev=head;
        double flash=max(0,1-t*2.7), size=rain ? .66 : 1;
        if (flash>0) {
            // The launch flash remains white even when the target already carries an aura.
            g.glow(Vec3.ZERO,.78*size,.78*size,WHITE,flash*(rain ? .45 : .88));
            g.glow(Vec3.ZERO,1.1*size,.065*size,WHITE,.72*flash);
            g.star(Vec3.ZERO,.45*size*flash,WHITE,flash,32);
        }
        int segments=rain ? 12 : 18;
        double phase=now*.76+e.owner()+e.start()%17;
        for (int i=1;i<=segments;i++) {
            double u=(double)i/segments, width=(1-u*.96)*size;
            double age=max(0,t-u*(rain ? .24 : .48));
            Vec3 next=flight(delta,outward,rain,age);
            double amount=conversion(e,age);
            int trail=mix(WHITE,e.element().color(),amount);
            g.line(prev,next,.16*width,trail,.32*width);
            g.line(prev,next,.071*width,trail,.94*width);
            g.line(prev,next,(.048-.025*amount)*width,WHITE,.98*width);
            // Two short moving highlights ride the white filament, then dissolve into the infused color.
            double pulse=pow(.5+.5*cos(10*u+phase),3)*(1-amount);
            if (pulse>.025) {
                int spectrum=LightRealmEffects.prism(7*u+phase*1.36);
                double r=.125*width;
                g.glow(next,r,r,spectrum,.69*pulse);
                g.line(prev,next,.025*width,WHITE,pulse);
            }
            if (age==0) break;
            prev=next;
        }
        g.glow(head,.48*size,.48*size,hue,.72);
        g.glow(head,.23*size,.23*size,hue,1);
        if (converted<1) {
            double glint=(1-converted)*size;
            g.glow(head,.53*glint,.038*glint,WHITE,.86);
            g.star(head,.34*size,LightRealmEffects.prism(phase),.59*(1-converted),16);
        }
        g.star(head,.289*size,INK,.72,32);
        g.star(head,.263*size,WHITE,1,32);
    }

    private static void landing(LightRealmEffects g,Light e,double t) {
        impact(g,e,t);
        double radius=sin(t*PI*.5);
        double fade=min(1,(1-t)*2.5);
        int hue=e.element().color();
        Vec3 prev=new Vec3(radius,.055,0);
        for (int i=1;i<=40;i++) {
            double angle=i*TAU/40;
            Vec3 next=new Vec3(radius*cos(angle),.055,radius*sin(angle));
            g.line(prev,next,.115*fade,hue,.45*fade);
            g.line(prev,next,.045*fade,hue,fade);
            g.line(prev,next,.013*fade,WHITE,.88*fade);
            prev=next;
        }
    }

    private static void impact(LightRealmEffects g,Light e,double t) {
        int color=e.element().color();
        g.glow(Vec3.ZERO,.95*t,.48,color,1-t);
        for (int i=0;i<7;i++) {
            double a=i*TAU/7+e.value();
            Vec3 v=new Vec3(cos(a),.45+.38*sin(a*3),sin(a));
            g.line(v.scale(t*t),v.scale(t),.043*(1-t),color,1-t);
            g.star(v.scale(t),.13*(1-t),WHITE,1-t,16);
        }
    }

    private static Vec3 blade(Vec3 front,double angle,double radius) {
        double side=radius*sin(angle);
        return front.scale(radius*cos(angle)).add(-front.z*side,side*.073,front.x*side);
    }

    // Wide, tapered sheet behind the advancing edge. Its inner seam dissolves first.
    private static void slash(LightRealmEffects g,Light e,double t) {
        Vec3 front=e.to();
        int hand=e.value();
        // The first sweep still follows the hand. Extra lifetime belongs to the expanding wake.
        double swing=t*e.ticks()/16;
        double sweep=1-pow(1-min(1,swing*1.85),2);
        double fade=1-t*t*(3-2*t), flash=exp(-swing*9);
        double reach=3.5+11.5*(1-pow(1-min(1,t*1.44),2));
        double angle=hand*(1.45-TAU*sweep);
        double arc=TAU*(.18+.82*sweep);
        g.glow(Vec3.ZERO,4,.23,WHITE,.85*flash);
        g.star(Vec3.ZERO,1.1*flash,WHITE,flash,32);
        for (int i=0;i<112;i++) {
            double u=i/112., a=angle+hand*arc*u, b=a+hand*arc/112;
            double radius=reach*(1-.24*u*(1-sweep));
            double width=(1-u*u*(1-.85*sweep))*fade;
            double depth=min(radius*.75,(1.6+4.2*sin(PI*u))*width);
            double pulse=pow(.5+.5*cos(3*a-hand*now*.52),4);
            int hue=LightRealmEffects.prism(2*a-hand*now*.34);
            Vec3 p=blade(front,a,radius), q=blade(front,b,radius);
            g.vertex(blade(front,a,radius-depth),WHITE,0);
            g.vertex(blade(front,b,radius-depth),WHITE,0);
            g.vertex(q,WHITE,.76*width);
            g.vertex(p,WHITE,.76*width);
            g.line(p,q,.78*width,WHITE,.27*width);
            g.line(p,q,.43*width,INK,.86*width);
            g.line(p,q,.345*width,WHITE,width);
            if (pulse>.01) {
                double rim=radius+.47*width;
                g.line(blade(front,a,rim),blade(front,b,rim),.077*width,hue,pulse*width);
                g.glow(p,.64*width,.32*width,hue,.5*pulse*width);
            }
            double inner=radius-.48*depth;
            g.line(blade(front,a,inner),blade(front,b,inner),.065*width,WHITE,.86*width);
            if (i%4==0 && u<sweep) {
                Vec3 shard=blade(front,a,radius*(.45+.5*abs(sin(i*7.3)))).add(0,sin(i*3.7)*t*2,0);
                g.line(shard.scale(.84),shard,.026*fade,hue,.72*fade);
                g.star(shard,.21*fade,WHITE,fade,16);
            }
        }
        // Keep a short afterimage near the wrist as the outer wave travels beyond the camera.
        double pass=min(1,swing*3.4);
        for (int i=0;i<48;i++) {
            double u=i/48., a=hand*(1.5-3.55*pass*(1-u)), b=a+hand*3.55*pass/48;
            double r=3.7+3.4*t-.9*u, strength=(1-u*u)*fade;
            Vec3 p=blade(front,a,r), q=blade(front,b,r);
            double streak=pow(.5+.5*cos(10*u+now*.52),3);
            g.line(p,q,.38*strength,WHITE,.32*strength);
            g.line(p,q,.205*strength,WHITE,.93*strength);
            g.line(p,q,.078*strength,WHITE,strength);
            double edge=r-.35*strength;
            g.line(blade(front,a,edge),blade(front,b,edge),.05*strength,
                    LightRealmEffects.prism(6*u+now*.38),strength*streak);
        }
        Vec3 tip=blade(front,angle,reach);
        double edge=max(0,1-sweep*1.9);
        if (edge>0) {
            Vec3 offset=blade(front,angle+.065*hand,reach*.18);
            g.vertex(offset,WHITE,0);
            g.vertex(tip,WHITE,edge);
            g.vertex(blade(front,angle+.16*hand,reach),LightRealmEffects.prism(angle),edge*.6);
            g.vertex(offset,WHITE,0);
            g.glow(tip,1.5,1.5,LightRealmEffects.prism(angle),edge);
            g.star(tip,1.15*edge,WHITE,edge,32);
        }
    }
}
