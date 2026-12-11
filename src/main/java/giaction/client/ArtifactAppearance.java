package giaction.client;

import com.mojang.blaze3d.systems.RenderSystem;
import giaction.GIAction;
import giaction.artifact.ArtifactItem;
import giaction.artifact.ArtifactSlot;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.EnumMap;
import java.util.Locale;

final class ArtifactAppearance {
    private static final ResourceLocation GLOW = gui("orb_glow");
    private static final ResourceLocation EMPTY = gui("orb_empty");
    private static final int[] HALO = {0, 0xECEEF0, 0xB7FFCE, 0x9FD9FF, 0xDAB7FF, 0xFFE5A1};
    private static final int[] BACK = {0, 0xFF777777, 0xFF437756, 0xFF3D678E, 0xFF6F4B97, 0xFF8D601E};
    private static final EnumMap<ArtifactSlot, ResourceLocation> SLOTS = new EnumMap<>(ArtifactSlot.class);

    static {
        for (ArtifactSlot slot : ArtifactSlot.values()) {
            SLOTS.put(slot, gui(slot.name().toLowerCase(Locale.ROOT)));
        }
    }

    private ArtifactAppearance() {}

    private static ResourceLocation gui(String path) {
        return ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID, "textures/gui/artifacts/" + path + ".png");
    }

    static Orb orb(ItemStack stack, ArtifactSlot slot, float centerX, float centerY, float diameter,
                   float showLevel, float opacity, long now) {
        float phase = (now % 3200) * Mth.TWO_PI / 3200F + slot.ordinal() * 0.85F;
        float floatY = Mth.sin(phase) * Mth.clamp(diameter * 0.065F, 1.2F, 3.6F);
        return new Orb(stack, slot, centerX, centerY + floatY, Math.round(diameter), showLevel, opacity, Mth.cos(phase));
    }

    record Orb(ItemStack stack, ArtifactSlot slot, float centerX, float centerY, int diameter,
               float showLevel, float opacity, float pulse) {
        void drawGlow(GuiGraphics graphics) {
            if (opacity < 0.02F || !(stack.getItem() instanceof ArtifactItem item)) {
                return;
            }
            int size = Math.round(diameter * (1.53F + pulse * 0.12F));
            begin(graphics);
            try {
                blit(graphics, GLOW, -size / 2, -size / 2, size, 128,
                        HALO[item.rarity(stack)], opacity * (0.56F + pulse * 0.09F));
            } finally {
                graphics.pose().popPose();
            }
        }

        void drawContents(GuiGraphics graphics, Font font) {
            if (opacity < 0.02F) {
                return;
            }
            begin(graphics);
            try {
                if (stack.getItem() instanceof ArtifactItem) {
                    drawArtifact(graphics, font);
                } else {
                    int size = diameter * 3 / 2;
                    blit(graphics, EMPTY, -size / 2, -size / 2, size, 128, 0xFFFFFF, opacity);
                    drawSlot(graphics, slot, 0, 0, diameter * 2 / 3, 0xE9E9E9, opacity);
                }
            } finally {
                graphics.pose().popPose();
            }
        }

        private void begin(GuiGraphics graphics) {
            graphics.pose().pushPose();
            graphics.pose().translate(centerX, centerY, 180);
        }

        private void drawArtifact(GuiGraphics graphics, Font font) {
            drawSprite(graphics, stack, 0, 0, diameter - 6, opacity * 0.80F);
            float textOpacity = opacity * showLevel;
            if (textOpacity >= 0.02F) {
                String level = "+" + level(stack);
                int x = -font.width(level) / 2;
                int y = diameter / 2 + 3;
                graphics.drawString(font, level, x, y + 2, fadeColor(0xA526201E, textOpacity), false);
                int outline = fadeColor(0xFF3B3027, textOpacity);
                graphics.drawString(font, level, x - 1, y, outline, false);
                graphics.drawString(font, level, x + 1, y, outline, false);
                graphics.drawString(font, level, x, y - 1, outline, false);
                graphics.drawString(font, level, x, y + 1, outline, false);
                graphics.drawString(font, level, x, y, fadeColor(0xFFFFF5E6, textOpacity), false);
            }
        }
    }

    static int level(ItemStack stack) {
        if (stack.getItem() instanceof ArtifactItem item) {
            var data = item.data(stack);
            return data == null ? 0 : data.level();
        }
        return 0;
    }

    static void drawSlot(GuiGraphics graphics, ArtifactSlot slot, int x, int y, int size, int color, float opacity) {
        blit(graphics, SLOTS.get(slot), x - size / 2, y - size / 2, size, 64, color, opacity);
    }

    static void drawCell(GuiGraphics graphics, Font font, ItemStack stack, ArtifactSlot slot,
                         int x, int y, int width, int height, boolean selected, boolean hovered, float opacity) {
        int fill = stack.getItem() instanceof ArtifactItem item ? BACK[item.rarity(stack)] : 0xFF7B7B7B;
        graphics.fill(x, y, x + width, y + height, fadeColor(selected ? 0xFF232323 : 0xFF737373, opacity));
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1,
                fadeColor(selected ? 0xFFFFF0CB : hovered ? 0xFFFFFFFF : 0xFFC9C9C9, opacity));
        graphics.fill(x + 3, y + 3, x + width - 3, y + height - 3, fadeColor(fill, opacity));
        if (stack.isEmpty()) {
            drawSlot(graphics, slot, x + width / 2, y + height / 2, width - 10, 0xEDEDED, opacity);
        } else {
            graphics.fill(x + 3, y + height - 12, x + width - 3, y + height - 3, fadeColor(0xFFE3E3E3, opacity));
            drawSprite(graphics, stack, x + width / 2, y + (height - 10) / 2, Math.min(width - 7, height - 15), opacity);
            String level = "+" + level(stack);
            graphics.drawString(font, level, x + (width - font.width(level)) / 2, y + height - 11,
                    fadeColor(0xFF333333, opacity), false);
        }
    }

    static int fadeColor(int color, float opacity) {
        int alpha = Math.round((color >>> 24) * opacity);
        return (color & 0xFFFFFF) | alpha << 24;
    }

    private static void drawSprite(GuiGraphics graphics, ItemStack stack, int x, int y, int size, float alpha) {
        var id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (id != null) {
            var texture = ResourceLocation.fromNamespaceAndPath(id.getNamespace(),
                    "textures/item/artifacts/" + id.getPath().substring("artifact/".length()) + ".png");
            blit(graphics, texture, x - size / 2, y - size / 2, size, 256, 0xFFFFFF, alpha);
        }
    }

    private static void blit(GuiGraphics graphics, ResourceLocation texture, int x, int y, int size, int imageSize,
                             int color, float alpha) {
        graphics.setColor((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F, alpha);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            graphics.blit(texture, x, y, size, size, 0, 0, imageSize, imageSize, imageSize, imageSize);
        } finally {
            graphics.setColor(1, 1, 1, 1);
            RenderSystem.disableBlend();
        }
    }
}
