package giaction.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import giaction.GIAction;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Locale;
import java.util.OptionalDouble;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID, value = Dist.CLIENT)
public final class ActionInteractionHud {
    private static final int GOLD = 0xF2D69B;
    private static final int LABEL = 0xF7F4E9;
    private static final int PARTY_GUTTER = 104;

    private ActionInteractionHud() {}

    static void render(GuiGraphics graphics, Minecraft mc, ActionInteractionList list, int width, int height) {
        if (list.rows().isEmpty()) {
            return;
        }
        String binding = ActionKeys.INTERACT.isUnbound() ? ""
                : ActionKeys.INTERACT.getTranslatedKeyMessage().getString();
        if (binding.length() == 1) {
            binding = binding.toUpperCase(Locale.ROOT);
        }
        int rowHeight = Mth.clamp(height / 21, 12, 17);
        int pitch = rowHeight + 2;
        int keyWidth = Mth.clamp(mc.font.width(binding) + 6, 12, 35);
        int rowWidth = Mth.clamp(width / 5, 65, 128);
        int right = Math.min(width - PARTY_GUTTER, width * 81 / 100);
        int x = Math.max(keyWidth + 9, right - rowWidth);
        rowWidth = Math.max(40, Math.min(rowWidth, right - x));
        int bottomPad = Math.min(48, height / 5);
        int y = Mth.clamp(height * 47 / 100, 30,
                Math.max(30, height - bottomPad - ActionInteractionList.PAGE_SIZE * pitch));
        long now = Util.getMillis();
        graphics.enableScissor(x - keyWidth - 6, y - 4, x + rowWidth + 11,
                y + ActionInteractionList.PAGE_SIZE * pitch + 4);
        try {
            for (var entry : list.rows().entrySet()) {
                var row = entry.getValue();
                int opacity = (int) Math.round(row.alpha(now) * 255);
                if (opacity < 8) {
                    continue;
                }
                int rowY = y + (int) Math.round(row.y(now) * pitch);
                if (rowY + rowHeight <= y - 4 || rowY >= y + ActionInteractionList.PAGE_SIZE * pitch + 4) {
                    continue;
                }
                int rowX = x + (255 - opacity) * 7 / 255;
                drawRow(graphics, mc, row.target(), list.isSelected(entry.getKey()), binding,
                        rowX, rowY, rowWidth, rowHeight, keyWidth, opacity);
            }
        } finally {
            graphics.disableScissor();
        }
        if (list.size() > 1 && height > 140) {
            graphics.drawCenteredString(mc.font, "↕", x - keyWidth / 2 - 4,
                    y + Math.min(list.size(), ActionInteractionList.PAGE_SIZE) * pitch + 1, 0xFFDDD3BB);
        }
    }

    private static void drawRow(GuiGraphics graphics, Minecraft mc, ActionInteractionList.Target target,
                                boolean selected, String binding, int x, int y, int width, int height,
                                int keyWidth, int opacity) {
        int edge = color(selected ? GOLD : 0x58707B, opacity, selected ? 255 : 165);
        graphics.fill(x, y, x + width, y + height, edge);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1,
                color(selected ? 0x273947 : 0x18242E, opacity, 223));
        int iconSize = Math.min(13, height - 2);
        drawIcon(graphics, target, x + 3, y + (height - iconSize) / 2, iconSize, opacity);
        int labelX = x + iconSize + 6;
        int labelY = y + (height - 8) / 2;
        String label = target.name().getString();
        int labelWidth = width - iconSize - 9;
        if (mc.font.width(label) > labelWidth) {
            label = mc.font.plainSubstrByWidth(label, labelWidth - mc.font.width("…")) + "…";
        }
        graphics.drawString(mc.font, label, labelX, labelY,
                color(selected ? GOLD : LABEL, opacity, 255), true);
        if (selected && !binding.isEmpty()) {
            int keyX = x - keyWidth - 5;
            int keyY = y + (height - 11) / 2;
            graphics.fill(keyX, keyY, keyX + keyWidth, keyY + 11, color(LABEL, opacity, 245));
            graphics.drawCenteredString(mc.font, mc.font.plainSubstrByWidth(binding, keyWidth - 4),
                    keyX + keyWidth / 2, keyY + 2, color(0x25313D, opacity, 255));
        }
    }

    private static void drawIcon(GuiGraphics graphics, ActionInteractionList.Target target,
                                 int x, int y, int size, int opacity) {
        graphics.flush();
        RenderSystem.setShaderColor(1, 1, 1, opacity / 255F);
        try {
            if (target.entity() instanceof LivingEntity living && living.isAlive()) {
                float eye = living.getEyeHeight();
                int scale = Mth.clamp(Math.round(size * 1.35F / Math.max(0.48F, living.getBbWidth())), 8, 32);
                graphics.enableScissor(x, y, x + size, y + size);
                try {
                    InventoryScreen.renderEntityInInventoryFollowsAngle(graphics, x + size / 2,
                            y + size / 2 + Math.round((eye + living.getBbHeight()) * 0.5F * scale),
                            scale, 0, 0, living);
                } finally {
                    graphics.disableScissor();
                }
            } else if (!target.icon().isEmpty()) {
                graphics.pose().pushPose();
                try {
                    graphics.pose().translate(x, y, 0);
                    graphics.pose().scale(size / 16F, size / 16F, 1);
                    graphics.renderItem(target.icon(), 0, 0);
                } finally {
                    graphics.pose().popPose();
                }
            }
            graphics.flush();
        } finally {
            RenderSystem.setShaderColor(1, 1, 1, 1);
        }
    }

    private static int color(int rgb, int opacity, int max) {
        return (opacity * max / 255) << 24 | rgb;
    }

    @SubscribeEvent
    public static void highlight(RenderLevelStageEvent event) {
        var mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || !ActionMode.showsInteractions(mc)
                || mc.options.hideGui || mc.level == null) {
            return;
        }
        var target = ActionMode.interactions().selected();
        if (target == null) {
            return;
        }
        AABB bounds = null;
        if (target.entity() != null) {
            var entity = target.entity();
            if (entity.isAlive()) {
                bounds = entity.getBoundingBox().move(entity.getPosition(event.getPartialTick()).subtract(entity.position()));
            }
        } else {
            for (var pos : target.parts()) {
                var shape = mc.level.getBlockState(pos).getShape(mc.level, pos);
                if (!shape.isEmpty()) {
                    var part = shape.bounds().move(pos);
                    bounds = bounds == null ? part : bounds.minmax(part);
                }
            }
        }
        if (bounds == null) {
            return;
        }
        Vec3 camera = event.getCamera().getPosition();
        var buffers = mc.renderBuffers().bufferSource();
        LevelRenderer.renderLineBox(event.getPoseStack(), buffers.getBuffer(HighlightType.LINES),
                bounds.move(camera.reverse()).inflate(0.004), 1F, 0.85F, 0.53F, 0.87F);
        buffers.endBatch(HighlightType.LINES);
    }

    private abstract static class HighlightType extends RenderType {
        private HighlightType() {
            super("giaction_interaction", DefaultVertexFormat.POSITION_COLOR_NORMAL, VertexFormat.Mode.LINES,
                    256, false, false, () -> {}, () -> {});
        }

        private static final RenderType LINES = create("giaction_interaction", DefaultVertexFormat.POSITION_COLOR_NORMAL,
                VertexFormat.Mode.LINES, 256, false, false, CompositeState.builder()
                        .setShaderState(RENDERTYPE_LINES_SHADER)
                        .setLineState(new LineStateShard(OptionalDouble.of(2)))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setDepthTestState(NO_DEPTH_TEST)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false));
    }
}
