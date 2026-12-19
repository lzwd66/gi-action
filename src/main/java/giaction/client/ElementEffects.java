package giaction.client;

import com.mojang.blaze3d.vertex.*;
import giaction.GIAction;
import giaction.element.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraft.client.gui.GuiGraphics;
import com.mojang.blaze3d.systems.RenderSystem;
import org.joml.Vector4f;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.*;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID, value = Dist.CLIENT)
public final class ElementEffects {
    private record Visual(ElementNetwork.Effect effect, Vec3 scatter, long start) {}
    private static final List<Visual> active = new ArrayList<>();
    private static final Map<LivingEntity, ElementGauge> auras = new WeakHashMap<>();
    private static final MultiBufferSource.BufferSource buffer = MultiBufferSource.immediate(new BufferBuilder(4096));
    private static final Map<Element, ResourceLocation> icons = new EnumMap<>(Element.class);
    private static net.minecraft.client.multiplayer.ClientLevel world;

    public static void state(CompoundTag tag) { ActionMode.energy(tag); }

    public static void aura(ElementNetwork.Aura message) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.getEntity(message.entity()) instanceof LivingEntity mob) {
            mob.getPersistentData().put("GIActionAura", message.layers());
            auras.put(mob, new ElementGauge(message.layers()));
        }
    }

    public static boolean frozen(LivingEntity mob) {
        return mob != null && giaction.element.Reactions.frozen(mob);
    }

    static int mask(LivingEntity mob) {
        var gauge = auras.get(mob);
        if (gauge == null) return 0;
        int bits = gauge.mask(mob.level().getGameTime());
        if (bits == 0) auras.remove(mob);
        return bits;
    }

    static ResourceLocation icon(Element e) {
        return icons.computeIfAbsent(e, k -> ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID,
                "textures/gui/constellation/" + k.name().toLowerCase(Locale.ROOT) + ".png"));
    }

    static void icons(int mask, Matrix4f m, MultiBufferSource buffers, int y) {
        int x = -Integer.bitCount(mask) * 6;
        for (var e : Element.values()) {
            if ((mask & 1 << e.ordinal()) == 0) continue;
            var v = buffers.getBuffer(RenderType.textSeeThrough(icon(e)));
            int color = e.color();
            v.vertex(m,x,y+11,0).color(color).uv(0,1).uv2(15728880).endVertex();
            v.vertex(m,x+11,y+11,0).color(color).uv(1,1).uv2(15728880).endVertex();
            v.vertex(m,x+11,y,0).color(color).uv(1,0).uv2(15728880).endVertex();
            v.vertex(m,x,y,0).color(color).uv(0,0).uv2(15728880).endVertex();
            x += 12;
        }
    }

    public static void spawn(ElementNetwork.Effect effect) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        if (world != level) active.clear();
        world = level;
        var random = new Random(effect.seed());
        double a = random.nextDouble() * Math.PI * 2;
        Vec3 scatter = new Vec3(Math.cos(a), random.nextDouble() * .8 + .15, Math.sin(a))
                .normalize().scale(.9 + .6 * random.nextDouble());
        active.add(new Visual(effect, scatter, level.getGameTime()));
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        active.clear();
        auras.clear();
        TravelerEffects.clear();
        world = null;
    }

    // Preserve the entity view, but composite after clouds and water so distant
    // translucent surfaces cannot paint over a nearby star. Keep terrain depth testing.
    private record LightPass(Matrix4f matrix, Vec3 eye, ElementNetwork.Effect effect, float progress) {}
    private static final List<LightPass> lights = new ArrayList<>();

    @SubscribeEvent
    public static void renderLights(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || lights.isEmpty() && !TravelerEffects.visible()) return;
        var view = RenderSystem.getModelViewStack();
        view.pushPose();
        try {
            view.setIdentity();
            RenderSystem.applyModelViewMatrix();
            TravelerEffects.render();
            for (var pass : lights)
                LightRealmEffects.draw(pass.matrix, pass.eye, pass.effect.radius(), pass.progress, pass.effect.seed());
        } finally {
            view.popPose();
            RenderSystem.applyModelViewMatrix();
            lights.clear();
        }
    }

    private record Orb(float x, float y, float radius, int color) {}
    private static final List<Orb> projected = new ArrayList<>();

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        projected.clear();
        lights.clear();
        TravelerEffects.prepare(event);
        if (active.isEmpty()) return;
        var mc = Minecraft.getInstance();
        if (mc.level != world || mc.player == null) { active.clear(); world = null; return; }
        double time = mc.level.getGameTime() + (double)event.getPartialTick();
        active.removeIf(v -> time - v.start >= v.effect.duration());
        var pose = event.getPoseStack();
        var view = new Matrix4f(event.getProjectionMatrix()).mul(pose.last().pose());
        Vec3 camera = event.getCamera().getPosition();
        Vec3 target = mc.player.getPosition(event.getPartialTick()).add(0, mc.player.getBbHeight() * .55, 0);
        for (var v : active) {
            var e = v.effect;
            float t = (float)Math.max(0, time - v.start);
            if (e.radius() == 0) {
                // Cubic position produces speed proportional to elapsed time squared.
                double u = Math.max(0, (t - 8) / (e.duration() - 8));
                Vec3 pos = e.origin().add(v.scatter.scale(Math.sin(Math.min(t / 8, 1) * Math.PI / 2)))
                        .lerp(target, u*u*u).subtract(camera);
                var clip = view.transform(new Vector4f((float)pos.x, (float)pos.y, (float)pos.z, 1));
                if (clip.w > 0 && Math.abs(clip.z) <= clip.w) {
                    float radius = Mth.clamp(.27F / clip.w, .012F, .075F) * Math.min(1, (e.duration()-t)/2);
                    if (e.element() == Element.NEUTRAL) radius *= 2;
                    projected.add(new Orb((1 + clip.x/clip.w)/2, (1 - clip.y/clip.w)/2, radius, e.element().color()));
                }
                continue;
            }
            var pos = e.origin().subtract(camera);
            pose.pushPose();
            pose.translate(pos.x, pos.y, pos.z);
            if (e.element() == Element.NEUTRAL) {
                if (pos.lengthSqr() < 64*64)
                    lights.add(new LightPass(new Matrix4f(RenderSystem.getModelViewMatrix()).mul(pose.last().pose()), pos.reverse(), e, t / e.duration()));
                pose.popPose();
                continue;
            }
            pose.mulPose(com.mojang.math.Axis.XP.rotation(-Mth.HALF_PI));
            var m = pose.last().pose();
            var vertices = buffer.getBuffer(RenderType.textBackground());
            float progress = t / e.duration();
            float radius = progress * e.radius();
            float opacity = Math.min(1, (1-progress)*5);
            ring(vertices, m, Math.max(0, radius-.5F), radius, rgba(e.element(), (int)(65*opacity)));
            ring(vertices, m, Math.max(0, radius-.12F), radius, rgba(e.element(), (int)(235*opacity)));
            ring(vertices, m, radius*.82F, radius*.82F+.045F, rgba(e.element(), (int)(130*opacity)));
            pose.popPose();
        }
        buffer.endBatch();
    }

    private static final ResourceLocation GLOW = ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID,
            "textures/gui/constellation/glow.png");
    private static final ResourceLocation SPHERE = ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID,
            "textures/gui/element_orb.png");

    @SubscribeEvent
    public static void drawOrbs(RenderGuiEvent.Pre event) {
        if (projected.isEmpty() || world != Minecraft.getInstance().level) return;
        GuiGraphics g = event.getGuiGraphics();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        for (var orb : projected) {
            var pose = g.pose();
            pose.pushPose();
            pose.translate(orb.x*g.guiWidth(), orb.y*g.guiHeight(), 0);
            float scale = orb.radius * g.guiHeight() / 128;
            pose.scale(scale, scale, 1);
            float red = (orb.color >> 16 & 255)/255F, green = (orb.color >> 8 & 255)/255F, blue = (orb.color & 255)/255F;
            g.setColor(red, green, blue, 1);
            g.blit(GLOW, -128, -128, 0, 0, 256, 256, 256, 256);
            // Keep the colored halo outside the translucent shell and the white core inside.
            g.setColor(.38F + .62F*red, .38F + .62F*green, .38F + .62F*blue, 1);
            g.blit(SPHERE, -64, -64, 0, 0, 128, 128, 128, 128);
            g.setColor(red, green, blue, 1);
            pose.scale(.58F,.58F,1);
            g.blit(GLOW, -128, -128, 0, 0, 256, 256, 256, 256);
            g.setColor(1,1,1,1);
            pose.scale(.55F,.55F,1);
            g.blit(GLOW, -128, -128, 0, 0, 256, 256, 256, 256);
            pose.popPose();
        }
        RenderSystem.disableBlend();
    }

    private static int rgba(Element e, int alpha) { return (alpha << 24) | (e.color() & 0xFFFFFF); }

    private static void ring(VertexConsumer v, Matrix4f m, float inner, float outer, int color) {
        int n = outer < .4F ? 24 : 96;
        for (int i = 0; i < n; i++) {
            float a = i * Mth.TWO_PI / n, b = (i + 1) * Mth.TWO_PI / n;
            vertex(v, m, a, inner, color);
            vertex(v, m, a, outer, color);
            vertex(v, m, b, outer, color);
            vertex(v, m, b, inner, color);
        }
    }

    private static void vertex(VertexConsumer v, Matrix4f m, float angle, float radius, int color) {
        v.vertex(m, Mth.cos(angle)*radius, Mth.sin(angle)*radius, 0).color(color).uv2(15728880).endVertex();
    }
}
