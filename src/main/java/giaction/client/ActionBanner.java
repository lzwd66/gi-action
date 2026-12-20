package giaction.client;

import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

final class ActionBanner {
    private static final long NOTICE_OPEN_MS = 260;
    private static final long NOTICE_HOLD_MS = 2000;
    private static final long NOTICE_TEXT_FADE_MS = 160;
    private static final long NOTICE_SPLIT_MS = 340;

    static void draw(GuiGraphics graphics,Font font,int width,int screenHeight,Component message,
                     long started,long now) {
        long elapsed = now - started;
        long holdEnd = NOTICE_OPEN_MS + NOTICE_HOLD_MS;
        long splitAt = holdEnd + NOTICE_TEXT_FADE_MS;
        if (started < 0 || elapsed <= 0 || elapsed >= splitAt + NOTICE_SPLIT_MS) {
            return;
        }
        int center = width / 2;
        int half = font.width(message) / 2 + 10;
        int fade = Mth.clamp(center - half - 4, 0, 60);
        int y = screenHeight / 3;
        int height = font.lineHeight + 4;
        float open = Mth.sin(Mth.clamp(elapsed / (float) NOTICE_OPEN_MS, 0, 1) * Mth.PI / 2);
        float split = 1 - Mth.cos(Mth.clamp((elapsed - splitAt) / (float) NOTICE_SPLIT_MS, 0, 1) * Mth.PI / 2);
        int gap = Math.round((half + fade) * split);
        graphics.pose().pushPose();
        graphics.pose().translate(center, y, 500);
        try {
            graphics.pose().scale(open, 1, 1);
            drawNoticeBackground(graphics, half, fade, height, gap);
            float textAlpha = 1 - Mth.clamp((elapsed - holdEnd) / (float) NOTICE_TEXT_FADE_MS, 0, 1);
            if (elapsed >= NOTICE_OPEN_MS && textAlpha >= 0.02F) {
                graphics.drawCenteredString(font, message, 0, 2, ArtifactAppearance.fadeColor(0xFFFFFFFF, textAlpha));
            }
        } finally {
            graphics.pose().popPose();
        }
    }

    private static void drawNoticeBackground(GuiGraphics graphics, int half, int fade, int height, int gap) {
        int gray = 0xDC454545;
        if (gap == 0) {
            graphics.fill(-half, 0, half, height, gray);
        } else if (gap < half) {
            graphics.fill(-half, 0, -gap, height, gray);
            graphics.fill(gap, 0, half, height, gray);
        }
        int end = half + fade;
        int start = Math.max(half, gap);
        if (start < end) {
            int edge = ArtifactAppearance.fadeColor(gray, (end - start) / (float) fade);
            graphics.pose().pushPose();
            try {
                graphics.pose().translate(0, height, 0);
                graphics.pose().mulPose(Axis.ZP.rotationDegrees(-90));
                graphics.fillGradient(0, -end, height, -start, gray & 0xFFFFFF, edge);
                graphics.fillGradient(0, start, height, end, edge, gray & 0xFFFFFF);
            } finally {
                graphics.pose().popPose();
            }
        }
    }

}
