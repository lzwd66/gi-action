package giaction.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import giaction.GIAction;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.client.model.pipeline.VertexConsumerWrapper;
import org.joml.Matrix4f;

/** A centered run of slanted digits. All coordinates are local to the caller's pose. */
public final class GradientDigits {
    static final ResourceLocation FONT = ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID, "damage");

    /** RGB fill stops at 0%, 60% and 100%, plus independent top and bottom edge colors. */
    public record Palette(int top, int middle, int bottom, int edgeTop, int edgeBottom) {
        public Palette(int top, int middle, int bottom) {
            this(top, middle, bottom, bottom, top);
        }
    }

    private final Component run;
    private final float width;
    private final Palette palette;

    public GradientDigits(Font font, String digits, Palette palette) {
        this.palette = palette;
        run = Component.literal(digits).withStyle(style -> style.withFont(FONT));
        width = font.getSplitter().stringWidth(run);
    }

    /** Batches with the calling HUD. The caller controls flush order and opacity (0..255). */
    public void draw(GuiGraphics g, Font font, int alpha) {
        var local = new Matrix4f().translation(-width * .5F, 0, 0);
        MultiBufferSource buffers = type -> new Glyph(g.bufferSource().getBuffer(type),
                g.pose().last().pose(), alpha, palette);
        font.drawInBatch(run, 0, 0, -1, false, local, buffers, Font.DisplayMode.NORMAL,
                0, LightTexture.FULL_BRIGHT);
    }

    private static final class Glyph extends VertexConsumerWrapper {
        // HYWenHei 85W at size 14, 4x oversampling. BakedGlyph coordinates include
        // the font renderer's -3 vertical offset; all ten digits share these stops.
        private static final float TOP = -1.25F, HEIGHT = 9.5F, SHEAR = .268F;
        private static final float MID = .60F, STOP = TOP + MID * HEIGHT;
        private final Palette palette;
        private final Matrix4f pose;
        private final int alpha;
        private int corner;
        private float left, right, top, bottom, u0, v0, u1, v1;

        Glyph(VertexConsumer out, Matrix4f pose, int alpha, Palette palette) {
            super(out);
            this.pose = pose;
            this.palette = palette;
            this.alpha = alpha;
        }

        // BakedGlyph emits top-left, bottom-left, bottom-right, top-right.
        @Override public VertexConsumer vertex(double x, double y, double z) {
            if (corner == 0) { left = (float)x; top = (float)y; }
            if (corner == 2) { right = (float)x; bottom = (float)y; }
            return this;
        }

        @Override public VertexConsumer uv(float u, float v) {
            if (corner == 0) { u0 = u; v0 = v; }
            if (corner == 2) { u1 = u; v1 = v; }
            return this;
        }

        @Override public VertexConsumer color(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer uv2(int u, int v) { return this; }

        @Override public void endVertex() {
            if (++corner != 4) return;
            corner = 0;
            int edgeAlpha = Math.round(alpha * .17F);
            for (int i = 0; i < 8; i++) {
                float angle = i * Mth.PI / 4;
                band(top, bottom, v0, v1, palette.edgeTop, palette.edgeBottom, edgeAlpha,
                        .43F * Mth.cos(angle), .43F * Mth.sin(angle));
            }
            if (top < STOP && STOP < bottom) {
                float v = Mth.lerp((STOP - top) / (bottom - top), v0, v1);
                band(top, STOP, v0, v, fill(top), palette.middle, alpha, 0, 0);
                band(STOP, bottom, v, v1, palette.middle, fill(bottom), alpha, 0, 0);
            } else {
                band(top, bottom, v0, v1, fill(top), fill(bottom), alpha, 0, 0);
            }
        }

        private int fill(float y) {
            float t = Mth.clamp((y - TOP) / HEIGHT, 0F, 1F);
            return t < MID ? mix(palette.top, palette.middle, t / MID)
                    : mix(palette.middle, palette.bottom, (t - MID) / (1 - MID));
        }

        private static int mix(int a, int b, float t) {
            return channel(a, b, t, 16) | channel(a, b, t, 8) | channel(a, b, t, 0);
        }

        private static int channel(int a, int b, float t, int shift) {
            return Math.round(Mth.lerp(t, (a >>> shift) & 255, (b >>> shift) & 255)) << shift;
        }

        private void band(float y0, float y1, float va, float vb, int a, int b, int opacity, float dx, float dy) {
            float x0 = dx + (TOP + HEIGHT * .5F - y0) * SHEAR;
            float x1 = dx + (TOP + HEIGHT * .5F - y1) * SHEAR;
            point(left + x0, y0 + dy, u0, va, a, opacity);
            point(left + x1, y1 + dy, u0, vb, b, opacity);
            point(right + x1, y1 + dy, u1, vb, b, opacity);
            point(right + x0, y0 + dy, u1, va, a, opacity);
        }

        private void point(float x, float y, float u, float v, int rgb, int opacity) {
            parent.vertex(pose, x, y, 0)
                    .color((rgb >>> 16) & 255, (rgb >>> 8) & 255, rgb & 255, opacity).uv(u, v)
                    .uv2(LightTexture.FULL_BRIGHT).endVertex();
        }
    }
}
