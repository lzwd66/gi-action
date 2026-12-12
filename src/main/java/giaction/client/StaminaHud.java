package giaction.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import giaction.movement.ActionMotion;
import giaction.movement.ActionStamina;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

final class StaminaHud {
    private static final int GOLD = 0xFFF5CB4B;
    private static final int TRACK = 0xFF69521D;
    private static final float HALF_ARC = 0.95F;
    private static final long FULL_HIDE_MS = 2000;
    private static final double SMOOTHING_RATE = 24;

    private LocalPlayer player;
    private long sampledAt;
    private long fullAt = -1;
    private double firstPass;
    private double secondPass;
    private double displayed;

    void render(Minecraft minecraft, GuiGraphics graphics, int width, int height, long now) {
        LocalPlayer local = minecraft.player;
        if (!local.isAlive()) {
            return;
        }
        int stamina = ActionMotion.of(local).giaction$stamina();
        double target = Mth.clamp(stamina / (double) ActionStamina.MAX, 0, 1);
        if (player != local) {
            player = local;
            sampledAt = now;
            firstPass = secondPass = displayed = target;
            fullAt = stamina >= ActionStamina.MAX ? now - FULL_HIDE_MS : -1;
        }
        smoothTo(target, now);
        if (stamina < ActionStamina.MAX) {
            fullAt = -1;
        } else if (fullAt < 0) {
            fullAt = now;
        } else if (now - fullAt >= FULL_HIDE_MS) {
            return;
        }

        float radius = Mth.clamp(height * 0.10F, 21, 37) / 3;
        float fillHalfWidth = 2 / 3F;
        float x = width * 0.58F - radius;
        float y = height * 0.50F;
        float inset = 1 / radius;
        float top = -HALF_ARC + inset;
        float bottom = HALF_ARC - inset;
        float filled = Mth.lerp((float) displayed, bottom, top);
        RenderType renderType = RenderType.gui();
        VertexConsumer vertices = graphics.bufferSource().getBuffer(renderType);
        Matrix4f matrix = graphics.pose().last().pose();
        arc(vertices, matrix, x, y, radius - fillHalfWidth - 1, radius + fillHalfWidth + 1, -HALF_ARC, HALF_ARC, TRACK);
        arc(vertices, matrix, x, y, radius - fillHalfWidth, radius + fillHalfWidth, filled, bottom, GOLD);
        for (int mark = ActionStamina.SEGMENT; mark < ActionStamina.MAX; mark += ActionStamina.SEGMENT) {
            float middle = Mth.lerp(mark / (float) ActionStamina.MAX, bottom, top);
            float halfWidth = 0.42F / radius;
            arc(vertices, matrix, x, y, radius - fillHalfWidth, radius + fillHalfWidth, middle - halfWidth, middle + halfWidth, TRACK);
        }
        graphics.bufferSource().endBatch(renderType);
    }

    private void smoothTo(double target, long now) {
        // Three cascaded passes keep the fill, its speed, and its acceleration continuous on retargeting.
        double step = Math.max(0, now - sampledAt) * SMOOTHING_RATE / 1000;
        double decay = Math.exp(-step);
        double first = firstPass - target;
        double second = secondPass - target;
        displayed = target + decay * (displayed - target + step * second + step * step * first / 2);
        secondPass = target + decay * (second + step * first);
        firstPass = target + decay * first;
        sampledAt = now;
    }

    private static void arc(VertexConsumer vertices, Matrix4f matrix, float x, float y, float inner, float outer,
                            float start, float end, int color) {
        int segments = (int) Math.ceil((end - start) * 14);
        for (int segment = 0; segment < segments; segment++) {
            float a = Mth.lerp(segment / (float) segments, start, end);
            float b = Mth.lerp((segment + 1) / (float) segments, start, end);
            float ax = Mth.cos(a);
            float ay = Mth.sin(a);
            float bx = Mth.cos(b);
            float by = Mth.sin(b);
            vertices.vertex(matrix, x + inner * ax, y + inner * ay, 0).color(color).endVertex();
            vertices.vertex(matrix, x + inner * bx, y + inner * by, 0).color(color).endVertex();
            vertices.vertex(matrix, x + outer * bx, y + outer * by, 0).color(color).endVertex();
            vertices.vertex(matrix, x + outer * ax, y + outer * ay, 0).color(color).endVertex();
        }
    }
}
