package giaction.client;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import giaction.GIAction;
import giaction.element.DendroCore;
import giaction.element.ElementNetwork.Bloom;
import giaction.element.ElementNetwork.BloomStage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import software.bernie.geckolib.cache.GeckoLibCache;

import java.util.*;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID, value = Dist.CLIENT)
public final class BloomEffects {
    @Mod.EventBusSubscriber(modid = GIAction.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        @SubscribeEvent
        public static void register(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(DendroCore.TYPE.get(), SeedRenderer::new);
        }
    }

    private static final ResourceLocation MODEL = ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID,"geo/dendro_core.geo.json");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID,"textures/entity/dendro_core.png");
    private static final int LIME = 0x62F408, GOLD = 0xDCC52C, WHITE = 0xE2FF85, JADE = 0x1ACF4D;

    private static final class SeedRenderer extends EntityRenderer<DendroCore> {
        SeedRenderer(EntityRendererProvider.Context context) { super(context); }
        @Override public ResourceLocation getTextureLocation(DendroCore seed) { return TEXTURE; }

        @Override public void render(DendroCore seed, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            var model = GeckoLibCache.getBakedModels().get(MODEL);
            if (model == null || seed.end() <= 0) return;
            float left = seed.end() - seed.level().getGameTime() - partial;
            float age = Math.max(0,DendroCore.LIFE-left);
            float warning = Mth.clamp(1-left/30,0,1);
            float pulse = Mth.sin(age*.24F + warning*warning*11);
            float scale = Mth.clamp(age/3,0,1) * (1 + (.035F + warning*.09F)*pulse);
            pose.pushPose();
            pose.translate(0,.06 + .036*pulse,0);
            pose.pushPose();
            pose.mulPose(Axis.YP.rotation(seed.getId() + age*.035F));
            pose.mulPose(Axis.ZP.rotation(.1F*Mth.sin(age*.14F)));
            pose.scale(scale,scale,scale);
            var material = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
            for (var bone : model.topLevelBones()) CrystalEffects.draw(pose,bone,material,0xFFFFFF);
            pose.popPose();
            pose.translate(0,.27,0);
            var fx = new Glow(buffers.getBuffer(RenderType.lightning()),pose.last().pose(),
                    Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(seed.position()));
            fx.flare(Vec3.ZERO,.46 + .1*warning,LIME,.18 + .15*warning);
            for (int i=0;i<4;i++) {
                double p = (age*.041+i*.25)%1;
                fx.flare(radial(i*2.4+age*.11,.25,.55*p-.18), .036, WHITE, Math.sin(p*Math.PI));
            }
            pose.popPose();
        }
    }

    private static ClientLevel world;
    private static final List<Effect> effects = new ArrayList<>();
    private static final MultiBufferSource.BufferSource BUFFER = MultiBufferSource.immediate(new BufferBuilder(65536));

    public static void receive(Bloom event) {
        bind(Minecraft.getInstance().level);
        if (world == null) return;
        if (event.stage() == BloomStage.IMPACT)
            for (var e : effects) if (e.event.id() == event.id()) e.aim = event.point();
        effects.add(new Effect(event));
    }

    private static void bind(ClientLevel level) {
        if (world != level) {
            world = level;
            effects.clear();
        }
    }

    @SubscribeEvent
    public static void logout(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) { bind(null); }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        bind(Minecraft.getInstance().level);
        if (world == null || effects.isEmpty()) return;
        float partial = event.getPartialTick();
        long now = world.getGameTime();
        var camera = event.getCamera().getPosition();
        var pose = event.getPoseStack();
        for (var iter = effects.iterator();iter.hasNext();) {
            var fx = iter.next();
            var msg = fx.event;
            float age = Math.max(0, now - msg.tick() + partial);
            if (age > Math.max(18,msg.duration()+6)) { iter.remove(); continue; }
            Vec3 offset = msg.point().subtract(camera);
            if (offset.lengthSqr() > 80*80) continue;
            pose.pushPose();
            pose.translate(offset.x,offset.y,offset.z);
            fx.draw(new Glow(BUFFER.getBuffer(RenderType.lightning()),pose.last().pose(),offset.reverse()),age,partial);
            pose.popPose();
        }
        BUFFER.endBatch();
    }

    private static Vec3 radial(double angle, double radius, double y) {
        return new Vec3(Math.cos(angle)*radius,y,Math.sin(angle)*radius);
    }

    private static final class Effect {
        final Bloom event;
        Vec3 aim;
        Effect(Bloom event) { this.event = event; aim = event.point(); }

        void draw(Glow g, float age, float partial) {
            if (event.stage() == BloomStage.IMPACT) {
                if (age < 6) g.flare(Vec3.ZERO,.28+.1*age,WHITE,1-age/6);
                return;
            }
            if (age < 13) {
                double t = age/13, ease = 1-(1-t)*(1-t), fade = (1-t)*(1-t);
                g.flare(Vec3.ZERO, .55+ease*1.25,LIME,fade);
                g.flare(Vec3.ZERO, .38+ease*.28,WHITE,fade);
                for (int i=0;i<24;i++) {
                    double a = i*2.39996 + event.id(), r = .48+.48*Math.sin(i*17.7);
                    Vec3 p = radial(a+.55*t,(.35+r)*ease,(.35+1.05*Math.cos(i*5.1))*ease-.43*t*t);
                    int color = i%3==0 ? GOLD : i%3==1 ? LIME : JADE;
                    Vec3 axis = radial(a+t*3,.11,.09*Math.sin(a+age*.4)).scale(1-t);
                    g.diamond(p,axis,color,1-t);
                    if (i%2==0) g.beam(p.scale(.65+.35*t),p,.025*fade,WHITE,fade);
                }
            }
            if (event.stage()==BloomStage.BURGEON && age<17) wave(g,age/17);
            if (event.stage()==BloomStage.HYPERBLOOM && age<event.duration()+5) bolt(g,age,partial);
        }

        void wave(Glow g, double t) {
            double r = .12+.88*Math.sin(t*Math.PI*.5);
            for (int i=0;i<80;i++) {
                double a = i*Math.PI/40,b = (i+1)*Math.PI/40;
                Vec3 p = rim(a,r,t), q = rim(b,r,t);
                g.beam(p,q,.11*(1-t),LIME,.42*(1-t));
                g.beam(p,q,.06*(1-t),LIME,.9*(1-t*t));
                g.beam(p.scale(.83),q.scale(.83),.055*(1-t),GOLD,.58*(1-t));
                if (i%3==0) g.beam(p,p.scale(.88).add(0,(1-t)*(.28+.23*Math.sin(7*a)),0),.055*(1-t),LIME,1-t);
            }
        }

        Vec3 rim(double a,double r,double t) {
            return radial(a,r*(1+.025*Math.cos(7*a+event.id())), -.21+.16*t+.07*Math.sin(9*a+t*4));
        }

        // Two cubic segments share a horizontal tangent at the crest. Changes in
        // target elevation only affect the second leg, even for targets far below.
        Vec3 path(double frame) {
            double t = Mth.clamp(frame / event.duration(), 0, 1);
            Vec3 direction = event.launch().normalize();
            Vec3 rise = new Vec3(0, 3.25 + direction.y * .5, 0);
            Vec3 crest = rise.add(direction.multiply(2.25, 0, 2.25));
            Vec3 tangent = new Vec3(-direction.z, 0, direction.x).normalize().scale(3.5);
            if (t < .4) {
                double u = t / .4;
                // Initial derivative follows the launch cone, including its vertical component.
                return crest.scale(u*u*(3-2*u))
                        .add(direction.scale(6*u*(1-u)*(1-u)))
                        .add(tangent.scale(.4*u*u*(u-1)));
            }
            double u = (t-.4)/.6;
            return crest.lerp(aim.subtract(event.point()), u*u*(2-u))
                    .add(tangent.scale(.6*u*(1-u)*(1-u)));
        }

        void bolt(Glow g, float age, float partial) {
            var target = world.getEntity(event.target());
            if (age < event.duration() && target != null && target.isAlive()
                    && target.distanceToSqr(event.point()) < 32*32)
                aim = target.getPosition(partial).add(0,target.getBbHeight()*.5,0);
            double end = Math.min(age,event.duration()), tail = Math.max(0,age-8);
            double fade = 1-Math.max(0,age-event.duration())/5;
            Vec3 head = path(end), last = head, spark = head;
            g.flare(head,.50,LIME,.95*fade);
            g.flare(head,.17,WHITE,fade);
            for(int i=1;i<=24;i++) {
                double u = i/24.0, width = (1-u*.94)*fade;
                Vec3 p = path(end-(end-tail)*u);
                double a = i*2.55+Math.floor(age*1.4)*1.8+event.id();
                Vec3 arc = p.add(radial(a,.112*width,.09*width*Math.sin(3*a)));
                if (i%3 == 0) g.flare(p,.23*width,LIME,.58*width);
                g.beam(last,p,.19*width,LIME,.56*width);
                g.beam(last,p,.085*width,LIME,.53*width);
                g.beam(spark,arc,.029*width,WHITE,fade);
                if (i%4==0) g.beam(arc,arc.add(radial(a,.21*width,.1*width)),.022*width,LIME,fade);
                last=p;
                spark=arc;
            }
        }
    }

    private static final class Glow {
        final VertexConsumer v;
        final Matrix4f m;
        final Vec3 eye, right, up;

        Glow(VertexConsumer v, Matrix4f m, Vec3 eye) {
            this.v=v; this.m=m; this.eye=eye;
            var axis = eye.cross(new Vec3(0,1,0));
            right = axis.lengthSqr()<1e-6 ? new Vec3(1,0,0) : axis.normalize();
            up = eye.cross(right).normalize();
        }

        void vertex(Vec3 p, int rgb, double alpha) {
            v.vertex(m,(float)p.x,(float)p.y,(float)p.z).color(rgb>>16&255,rgb>>8&255,rgb&255,
                    (int)(255*Mth.clamp(alpha,0,1))).endVertex();
        }

        void flare(Vec3 center,double size,int color,double alpha) {
            for (int i=0;i<12;i++) {
                double a=i*Math.PI/6,b=(i+1)*Math.PI/6;
                vertex(center,color,alpha);
                vertex(center.add(right.scale(size*Math.cos(a))).add(up.scale(size*Math.sin(a))),color,0);
                vertex(center.add(right.scale(size*Math.cos(b))).add(up.scale(size*Math.sin(b))),color,0);
                vertex(center,color,alpha);
            }
        }

        void beam(Vec3 a,Vec3 b,double width,int color,double alpha) {
            Vec3 n=b.subtract(a).cross(eye.subtract(a)).normalize().scale(width);
            vertex(a.add(n),color,alpha); vertex(b.add(n),color,alpha);
            vertex(b.subtract(n),color,alpha); vertex(a.subtract(n),color,alpha);
        }

        void diamond(Vec3 p,Vec3 axis,int color,double alpha) {
            Vec3 n=eye.subtract(p).cross(axis).normalize().scale(axis.length()*.38);
            vertex(p.add(axis),WHITE,alpha); vertex(p.add(n),color,alpha);
            vertex(p.subtract(axis),color,alpha*.4); vertex(p.subtract(n),color,alpha);
        }
    }
}
