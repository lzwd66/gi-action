package giaction.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

abstract class ActionFullScreen extends Screen {
    private static final long FADE_MS = 170;
    private final Screen returnScreen;
    private long openedAt = -1;
    private long closingAt = -1;
    private double closingOpacity;

    ActionFullScreen(Component title) {
        this(title, null);
    }

    ActionFullScreen(Component title, Screen returnScreen) {
        super(title);
        this.returnScreen = returnScreen;
    }

    @Override
    public void added() {
        if (openedAt < 0) {
            openedAt = Util.getMillis();
        }
    }

    static void open(Minecraft minecraft, ActionFullScreen target) {
        ActionFullScreen source = minecraft.screen instanceof ActionFullScreen screen ? screen : null;
        minecraft.setScreen(new FadeScreen(source, target));
    }

    @Override
    public final void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderContents(graphics, mouseX, mouseY, partialTick);
        long now = Util.getMillis();
        double opacity = closingAt < 0 ? 1 - progress(now, openedAt)
                : Mth.lerp(progress(now, closingAt), closingOpacity, 1);
        shade(graphics, width, height, opacity);
    }

    void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        if (closingAt < 0) {
            closingAt = Util.getMillis();
            closingOpacity = 1 - progress(closingAt, openedAt);
            onFadeOut();
        }
    }

    void onFadeOut() {}

    @Override
    public void tick() {
        if (closingAt >= 0 && Util.getMillis() - closingAt >= FADE_MS && minecraft != null) {
            if (returnScreen instanceof ActionFullScreen target) {
                target.openedAt = Util.getMillis();
            }
            minecraft.setScreen(returnScreen == null ? new FadeScreen(null, null) : returnScreen);
        }
    }

    @Override
    public final boolean mouseClicked(double mouseX, double mouseY, int button) {
        return closingAt >= 0 || handleMouseClick(mouseX, mouseY, button);
    }

    boolean handleMouseClick(double mouseX, double mouseY, int button) {
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public final boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return closingAt >= 0 || handleKeyPress(keyCode, scanCode, modifiers);
    }

    boolean handleKeyPress(int keyCode, int scanCode, int modifiers) {
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static double progress(long now, long start) {
        double t = Mth.clamp((now - start) / (double) FADE_MS, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static void shade(GuiGraphics graphics, int width, int height, double opacity) {
        if (opacity > 0) {
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 600);
            graphics.fill(0, 0, width, height, (int) Math.round(255 * opacity) << 24);
            graphics.pose().popPose();
        }
    }

    private static final class FadeScreen extends Screen {
        private final long startedAt = Util.getMillis();
        private final ActionFullScreen source;
        private final ActionFullScreen target;

        private FadeScreen(ActionFullScreen source, ActionFullScreen target) {
            super(target == null ? Component.empty() : target.getTitle());
            this.source = source;
            this.target = target;
        }

        @Override
        public void tick() {
            long now = Util.getMillis();
            if (now - startedAt >= FADE_MS && minecraft != null) {
                if (target != null) {
                    target.openedAt = now;
                }
                minecraft.setScreen(target);
            }
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            if (source != null) {
                source.renderContents(graphics, mouseX, mouseY, partialTick);
            }
            double progress = progress(Util.getMillis(), startedAt);
            shade(graphics, width, height, target == null ? 1 - progress : progress);
        }

        @Override
        public boolean shouldCloseOnEsc() {
            return false;
        }

        @Override
        public boolean isPauseScreen() {
            return target != null && target.isPauseScreen();
        }
    }
}
