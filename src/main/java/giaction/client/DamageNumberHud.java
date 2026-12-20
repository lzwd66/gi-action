package giaction.client;

import giaction.GIAction;
import giaction.world.DamageAttribute;
import giaction.world.DamageNumbers.Hit;
import giaction.world.DamageNumbers.Kind;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID, value = Dist.CLIENT)
public final class DamageNumberHud {
    // Settled scales within 8 blocks, relative to a 360-unit GUI height.
    private static final float NORMAL_SIZE = 1.0F;
    private static final float CRIT_SIZE = 2.0F;
    private static final float RISE_BLOCKS = .8F;
    // Rise for the full second. Fade overlaps the final two ticks of the fixed-size phase.
    private static final int LIFETIME = 20, POP = 5, FADE = 2;
    private static final float GAP_SCALE = 0.5F;
    private static final float OUTLINE = 0.105F;
    // HYWenHei-85W digit side bearings, in units of the font's 600-unit digit advance.
    private static final int[] LEFT = {33, 77, 31, 24, 23, 34, 40, 52, 42, 41};
    private static final int[] RIGHT = {35, 220, 42, 25, 23, 35, 42, 52, 42, 42};
    private static final double BASE_DISTANCE = 8;
    private static final double MAX_DISTANCE = 32;
    private static final Map<Integer, GradientDigits.Palette> GRADIENTS = Map.of(
            DamageAttribute.LIGHT.numberColor(), new GradientDigits.Palette(0xFFFFFF, 0xB6B6B6, 0x000000));
    private static final List<Number> ACTIVE = new ArrayList<>();
    private static final Matrix4f VIEW = new Matrix4f();
    private static ClientLevel level;
    private static Vec3 camera;
    private static double clock;

    private record Number(Hit hit, Text text, double born, int lane) {
        float scale(float age) {
            boolean critical = hit.kind() == Kind.CRITICAL;
            float size = critical ? CRIT_SIZE : NORMAL_SIZE;
            if (age >= POP) return size;
            float start = critical ? 3F : hit.kind().label() ? 2F : 1.5F;
            return size * Mth.lerp(Mth.sin(age / POP * Mth.HALF_PI), start, 1F);
        }

    }

    private record Digits(Component[] glyphs, float[] offsets) implements Text {
        @Override
        public void draw(GuiGraphics g, Minecraft mc, int alpha, int rgb) {
            var pose = g.pose();
            int outline = (alpha << 24) | ((rgb & 0xFCFCFC) >>> 2);
            for (int i = 0; i < 8; i++) {
                float angle = i * Mth.PI / 4;
                pose.pushPose();
                pose.translate(OUTLINE * Mth.cos(angle), OUTLINE * Mth.sin(angle), 0);
                render(g, mc, outline);
                pose.popPose();
            }
            render(g, mc, (alpha << 24) | (rgb & 0xFFFFFF));
        }

        static Digits layout(Minecraft mc, String value) {
            Component[] glyphs = new Component[value.length()];
            float[] offsets = new float[value.length()];
            float width = 0;
            for (int i = 0; i < value.length(); i++) {
                glyphs[i] = Component.literal(value.substring(i, i + 1)).withStyle(style -> style.withFont(GradientDigits.FONT));
                float advance = mc.font.getSplitter().stringWidth(glyphs[i]);
                if (i > 0 && Character.isDigit(value.charAt(i)) && (value.charAt(i-1) == '+' || Character.isDigit(value.charAt(i-1)))) {
                    char previous = value.charAt(i - 1);
                    int gap = (previous == '+' ? 40 : RIGHT[previous - '0']) + LEFT[value.charAt(i) - '0'];
                    width -= advance * gap / 600F * (1 - GAP_SCALE);
                }
                offsets[i] = width;
                width += advance;
            }
            for (int i = 0; i < offsets.length; i++) offsets[i] -= width * .5F;
            return new Digits(glyphs, offsets);
        }

        void render(GuiGraphics g, Minecraft mc, int color) {
            for (int i = 0; i < glyphs.length; i++) {
                g.pose().pushPose();
                g.pose().translate(offsets[i], 0, 0);
                g.drawString(mc.font, glyphs[i], 0, 0, color, false);
                g.pose().popPose();
            }
        }
    }

    private interface Text {
        void draw(GuiGraphics g, Minecraft mc, int alpha, int rgb);
    }

    private static Text layout(Minecraft mc, Hit hit) {
        if (hit.kind() == Kind.NORMAL || hit.kind() == Kind.CRITICAL) {
            var palette = GRADIENTS.get(hit.rgb());
            if (palette != null) {
                var digits = new GradientDigits(mc.font, Long.toString(Math.round(hit.amount())), palette);
                return (g, client, alpha, rgb) -> digits.draw(g, client.font, alpha);
            }
        }
        String prefix = hit.kind() == Kind.HEALING ? "+" : "";
        return Digits.layout(mc, hit.kind().label()
                ? Component.translatable("giaction." + hit.kind().name().toLowerCase(java.util.Locale.ROOT)).getString()
                : prefix + Math.round(hit.amount()));
    }

    private DamageNumberHud() {}

    static float distanceScale(double distance) {
        if (distance <= BASE_DISTANCE) return 1;
        if (distance > MAX_DISTANCE) return 0;
        return (float) (1 - .5 * (distance - BASE_DISTANCE) / (MAX_DISTANCE - BASE_DISTANCE));
    }

    private static boolean visible() {
        return ActionMode.isActive() || ClientSettings.GLOBAL_DAMAGE.get();
    }

    private static void bind(ClientLevel current) {
        if (level != current) {
            ACTIVE.clear();
            level = current;
            camera = null;
        }
    }

    @SubscribeEvent
    public static void login(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingIn event) {
        if (ClientSettings.DAMAGE_DEBUG.get()) giaction.world.DamageNumbers.debug(true);
    }

    public static void receive(Hit hit) {
        var mc = Minecraft.getInstance();
        bind(mc.level);
        if (level == null || mc.player == null || !visible()
                || mc.player.position().distanceToSqr(hit.point()) > MAX_DISTANCE * MAX_DISTANCE) return;
        Text text = layout(mc, hit);
        double born = (double) level.getGameTime() + mc.getFrameTime();
        int taken = 0;
        for (var previous : ACTIVE) {
            if (previous.hit.entity() == hit.entity() && previous.hit.kind().label() == hit.kind().label()
                    && born - previous.born < LIFETIME - FADE) taken |= 1 << previous.lane;
        }
        int lane = Integer.numberOfTrailingZeros(~taken) % 4;
        ACTIVE.add(new Number(hit, text, born, lane));
    }

    @SubscribeEvent
    public static void project(RenderLevelStageEvent event) {
        // In Forge 1.20.1 AFTER_LEVEL supplies the projection stack instead of the entity view.
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        bind(Minecraft.getInstance().level);
        if (level == null || ACTIVE.isEmpty()) return;
        if (!visible()) {
            ACTIVE.clear();
            return;
        }
        clock = (double) level.getGameTime() + event.getPartialTick();
        ACTIVE.removeIf(n -> clock - n.born >= LIFETIME);
        camera = event.getCamera().getPosition();
        VIEW.set(event.getProjectionMatrix()).mul(event.getPoseStack().last().pose());
    }

    @SubscribeEvent
    public static void render(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        bind(mc.level);
        if (camera == null || ACTIVE.isEmpty() || mc.player == null || mc.options.hideGui || !visible()) return;
        GuiGraphics g = event.getGuiGraphics();
        // Batch glyphs and outlines, retaining the explicit flush after each number.
        g.drawManaged(() -> renderNumbers(g, mc, event.getPartialTick()));
    }

    private static void renderNumbers(GuiGraphics g, Minecraft mc, float partialTick) {
        int w = g.guiWidth(), h = g.guiHeight();
        var playerPos = mc.player.getPosition(partialTick);
        // Flush each label in arrival order, so later outlines can cover earlier glyphs.
        for (int layer = 0; layer < 2; layer++) for (var number : ACTIVE) {
            boolean reaction = number.hit.kind().label();
            if (reaction != (layer == 1)) continue;
            Hit hit = number.hit;
            float distanceFactor = distanceScale(hit.point().distanceTo(playerPos));
            if (distanceFactor == 0) continue;
            float age = (float) Math.max(0, clock - number.born);
            float rise = RISE_BLOCKS * Math.min(1F, age / LIFETIME);
            float x, y;
            if (hit.entity() == mc.player.getId() && mc.options.getCameraType().isFirstPerson()) {
                x = w * .5F;
                // Self hits have no world-space depth in first person. Use a fixed HUD scale.
                y = h * (.66F - rise * .2F);
            } else {
                Vec3 delta = hit.point().subtract(camera);
                Vector4f clip = VIEW.transform(new Vector4f((float) delta.x, (float) delta.y + rise, (float) delta.z, 1));
                if (clip.w <= 0 || Math.abs(clip.z) > clip.w) continue;
                x = (1 + clip.x / clip.w) * w * .5F;
                y = (1 - clip.y / clip.w) * h * .5F;
            }
            float scale = number.scale(age) * h / 360F * distanceFactor;
            int alpha = Math.round(255 * Mth.clamp((LIFETIME - age) / FADE, 0, 1));
            if (alpha < 4) continue;
            if (reaction) y += (23 + number.lane * 17) * h / 360F * distanceFactor;
            else if (number.lane != 0) x += (number.lane % 2 == 0 ? -1 : 1) *
                    (30 + number.lane * 8) * h / 360F * distanceFactor;
            draw(g, mc, number.text, x, y, scale, alpha, hit.rgb());
        }
    }

    private static void draw(GuiGraphics g, Minecraft mc, Text text, float x, float y, float scale, int alpha, int rgb) {
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, 400);
        pose.scale(scale, scale, 1);
        pose.translate(0, -4, 0);
        text.draw(g, mc, alpha, rgb);
        g.flush();
        pose.popPose();
    }
}
