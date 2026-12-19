package giaction.attack.sword_common_1.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import giaction.GIAction;
import giaction.party.PartyCharacter;
import giaction.movement.ActionMotion;
import giaction.attack.sword_common_1.SwordStage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID, value = Dist.CLIENT)
public final class SwordWaves {
    private record Plume(org.joml.Vector3f tip, float time, int tint) {}
    private static final List<Plume> PLUMES = new ArrayList<>();

    static void plunge(Player player, Matrix4f pose, float elapsed) {
        int tint = bladeTint(player);
        PLUMES.add(new Plume(pose.transformPosition(new org.joml.Vector3f(.445F, .445F, 0)), elapsed, tint));
    }

    private static final List<Wave> ACTIVE = new ArrayList<>();
    private static ClientLevel level;
    private static long impact = -100;

    private SwordWaves() {}

    private static final Map<Player, PartyCharacter> INFUSIONS = new WeakHashMap<>();

    /** Client visual state, set by the infusion provider on each tracking client. Null clears it. */
    public static void setInfusion(Player player, PartyCharacter element) {
        bind();
        if (element == null) INFUSIONS.remove(player);
        else INFUSIONS.put(player, element);
    }

    private static int tint(Player player) {
        var element = INFUSIONS.get(player);
        return element == null ? 0xFFD86E : element == PartyCharacter.TRAVELER_LIGHT ? 0xFFFFFF : element.color();
    }

    static int bladeTint(Player player) {
        bind();
        int rgb = tint(player);
        int peak = Math.max(rgb >> 16 & 255, Math.max(rgb >> 8 & 255, rgb & 255));
        int color = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            int channel = rgb >> shift & 255;
            color |= Math.max(0, channel - (peak - channel) / 3) << shift;
        }
        return color;
    }

    public static void tick(Player player, SwordStage attack, int elapsed, float facing, boolean left, boolean local) {
        var motion = ActionMotion.of(player);
        float aim = motion.giaction$targetId() >= 0 ? motion.giaction$facing() : facing;
        if (attack == SwordStage.IMPACT && elapsed == 0) {
            impact(player, facing, local);
        } else if (attack.wave > 0) {
            // The authored sweeps reach the middle of the cut two ticks after onset.
            if (elapsed == attack.wave - 2) {
                cut(player, aim, left, attack, false);
            } else if (attack == SwordStage.CHARGED && elapsed == attack.lastHitTick() - 2) {
                cut(player, aim, left, attack, true);
            }
        }
    }

    private static void impact(Player player, float facing, boolean local) {
        if (player.isInvisible() || player.level() != Minecraft.getInstance().level) return;
        bind();
        long now = level.getGameTime();
        if (local) impact = now;
        Vec3 forward = ActionMotion.forward(facing);
        ACTIVE.add(new Wave(player.position().add(0, 0.07, 0), forward, new Vec3(forward.z, 0, -forward.x),
                now, tint(player), null));
    }

    private static void cut(Player player, float facing, boolean left, SwordStage attack, boolean second) {
        if (player.isInvisible() || player.level() != Minecraft.getInstance().level) return;
        bind();
        Vec3 front = ActionMotion.forward(facing);
        Vec3 right = new Vec3(-front.z, 0, front.x);
        ACTIVE.add(new Wave(player.position(), front, left ? right.scale(-1) : right,
                level.getGameTime(), attack == SwordStage.CHARGED
                        ? giaction.client.TravelerEffects.infusion(player,second,bladeTint(player))
                        : bladeTint(player), SwordArc.forAttack(attack, second)));
    }

    private static void bind() {
        var current = Minecraft.getInstance().level;
        if (current != level) {
            ACTIVE.clear();
            PLUMES.clear();
            INFUSIONS.clear();
            impact = -100;
            level = current;
        }
    }

    @SubscribeEvent
    public static void shake(ViewportEvent.ComputeCameraAngles event) {
        bind();
        if (level == null || event.getCamera().getEntity() != Minecraft.getInstance().player) return;
        double t = level.getGameTime() - impact + event.getPartialTick();
        if (t >= 0 && t < 4) {
            float strength = (float) Math.pow(1 - t / 4, 2);
            event.setPitch(event.getPitch() + strength * (float) Math.cos(t * 4.7) * 1.25F);
            event.setRoll(event.getRoll() + strength * (float) Math.sin(t * 3.6) * 0.48F);
        }
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        bind();
        if (level == null) return;
        double time = (double) level.getGameTime() + event.getPartialTick();
        ACTIVE.removeIf(w -> time - w.birth >= (w.arc == null ? 14 : w.arc.duration()));
        if (ACTIVE.isEmpty() && PLUMES.isEmpty()) return;
        var source = Minecraft.getInstance().renderBuffers().bufferSource();
        // Alpha blending keeps the yellow visible against bright sky. This pass is double-sided.
        var type = RenderType.debugQuads();
        var buffer = source.getBuffer(type);
        for (Wave wave : ACTIVE) {
            wave.draw(buffer, event.getPoseStack().last().pose(), event.getCamera().getPosition(), time);
        }
        if (!PLUMES.isEmpty()) {
            Matrix4f view = event.getPoseStack().last().pose();
            Matrix4f inverse = new Matrix4f(view).invert();
            for (var plume : PLUMES) {
                var tip = inverse.transformPosition(plume.tip);
                SwordArc.plunge(buffer, view, new Vec3(tip.x, tip.y, tip.z), plume.time, plume.tint);
            }
            PLUMES.clear();
        }
        source.endBatch(type);
    }

    private record Wave(Vec3 origin, Vec3 front, Vec3 axis, long birth, int tint, SwordArc arc) {
        void draw(VertexConsumer out, Matrix4f matrix, Vec3 camera, double time) {
            Vec3 center = origin.subtract(camera);
            if (arc != null) {
                arc.draw(out, matrix, center, front, axis, time - birth, tint);
                return;
            }
            double age = Mth.clamp((time - birth) / 14, 0, 1);
            impactRing(out, matrix, center, age, age * (2 - age), Math.min(1, (1 - age) * 1.65));
        }

        private void impactRing(VertexConsumer out, Matrix4f matrix, Vec3 center,
                                double age, double progress, double opacity) {
            double rise = Math.sin(Math.PI * Math.sqrt(age));
            Vec3 previous = null, inner = null;
            for (int i = 0; i <= 96; i++) {
                double a = i * Math.PI / 48;
                Vec3 radial = front.scale(Math.cos(a)).add(axis.scale(Math.sin(a)));
                double noise = Math.sin(a * 7 + birth) * 0.12 + Math.sin(a * 17) * 0.08 + Math.cos(a * 29) * 0.06;
                Vec3 edge = center.add(radial.scale(0.25 + (3.8 + noise * 2) * progress));
                Vec3 back = edge.subtract(radial.scale(0.36 + Math.abs(noise)))
                        .add(0, (0.18 + Math.abs(noise) * 2.8) * rise, 0);
                if (i > 0 && noise > -0.17) {
                    band(out, matrix, previous, edge, back, inner, (int) (210 * opacity), 0.12, 255, 0);
                }
                if (i % 6 == 0 && i < 96) {
                    Vec3 base = center.add(radial.scale(0.45 + progress * 1.25));
                    Vec3 side = radial.cross(new Vec3(0, 1, 0)).scale(0.17 * rise);
                    Vec3 tip = base.add(radial.scale(0.55 * progress)).add(0, (1.7 + 5 * noise) * rise, 0);
                    band(out, matrix, base.subtract(side), base.add(side), tip.add(side.scale(0.1)), tip,
                            (int) (240 * opacity), 0.04, 255, 0);
                }
                previous = edge;
                inner = back;
            }
        }

        private void band(VertexConsumer out, Matrix4f m, Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                                 int alpha, double fade, int startGray, int endGray) {
            if (alpha == 0) return;
            int end = (int) (alpha * fade);
            vertex(out, m, a, alpha, startGray);
            vertex(out, m, b, alpha, startGray);
            vertex(out, m, c, end, endGray);
            vertex(out, m, d, end, endGray);
        }

        private void vertex(VertexConsumer out, Matrix4f m, Vec3 p, int alpha, int gray) {
            out.vertex(m, (float) p.x, (float) p.y, (float) p.z)
                    .color(channel(16, gray), channel(8, gray), channel(0, gray), alpha).endVertex();
        }

        private int channel(int shift, int gray) {
            return gray + (255 - gray) * ((tint >> shift) & 255) / 255;
        }
    }
}
