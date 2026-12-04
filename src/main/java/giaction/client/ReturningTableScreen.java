package giaction.client;

import com.mojang.math.Axis;
import giaction.GIAction;
import giaction.artifact.ArtifactData;
import giaction.artifact.ArtifactItem;
import giaction.artifact.table.ReturningTableMenu;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import org.lwjgl.glfw.GLFW;

import java.util.Arrays;
import java.util.BitSet;
import java.util.Objects;

public final class ReturningTableScreen extends AbstractContainerScreen<ReturningTableMenu> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID, "textures/gui/returning_table.png");
    private static final int INK = 0xFF383838;
    private static final int MUTED = 0xFF626262;
    private static final int POSITIVE = 0xFF2D6C3F;
    private static final int WARNING = 0xFF892B21;
    private static final int ROW_LEFT = 9;
    private static final int ROW_RIGHT = 239;
    private static final long TEXT_FADE_MS = 800;
    private static final long LIGHT_SWEEP_MS = 1200;
    private static final String KEY = "gui.giaction.returning_table.";

    private final long[] rowAnimationStarts = {-1, -1, -1, -1};
    private final BitSet movedMaterialSlots = new BitSet();
    private boolean movingMaterials;
    private int enhancementRevision;
    private long enhancementStart = -1;
    private ArtifactData previousData;

    public ReturningTableScreen(ReturningTableMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 248;
        imageHeight = 246;
        titleLabelX = 9;
        titleLabelY = 8;
        inventoryLabelX = 43;
        inventoryLabelY = 150;
        enhancementRevision = menu.enhancementRevision();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (isHovering(193, 130, 47, 17, mouseX, mouseY) && menu.needsSalvageConfirmation()) {
            graphics.renderTooltip(font, Component.translatable(KEY + "salvage_warning"), mouseX, mouseY);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        label(graphics, "target", 10, 24);
        label(graphics, "experience", 82, 24);
        label(graphics, "funds", 166, 24);
        drawBalance(graphics, menu.experience(), 147, 0xFF6D4A23);
        drawBalance(graphics, menu.funds(), 232, POSITIVE);
        label(graphics, "rolls", 12, 63);
        label(graphics, "stat", 46, 63);
        right(graphics, Component.translatable(KEY + "current").getString(), 179, 63, INK);
        right(graphics, Component.translatable(KEY + "after").getString(), 233, 63, INK);

        ArtifactData data = menu.targetData();
        long now = Util.getMillis();
        updateEnhancementAnimation(data, now);
        boolean confirm = menu.needsSalvageConfirmation();
        int end = data == null ? 0 : ReturningTableMenu.affordableLevel(data, menu.nextStage(),
                Math.min(menu.experience(), menu.funds()));
        if (data != null) {
            showArtifact(graphics, data, end, now);
            int cost = 0;
            for (int level = data.level() + 1; level <= end; level++) {
                cost += ArtifactData.cost(level);
            }
            if (confirm) {
                label(graphics, "pending_salvage", 9, 134, WARNING);
            } else if (data.level() == ArtifactData.maxLevel(data.rarity())) {
                label(graphics, "max_level", 9, 134, POSITIVE);
            } else if (end == data.level()) {
                label(graphics, "insufficient", 9, 134, WARNING);
            } else {
                graphics.drawString(font, Component.translatable(KEY + "cost", cost), 9, 134, INK, false);
            }
        } else if (confirm) {
            label(graphics, "pending_salvage", 9, 134, WARNING);
        }
        if (menu.nextStage()) {
            graphics.drawString(font, "✓", 105, 134, 0xFFFFFFFF, false);
        }
        label(graphics, "stage", 119, 134);
        boolean enabled = confirm || data != null && end > data.level();
        boolean hover = isHovering(193, 130, 47, 17, mouseX, mouseY);
        if (enabled && hover) {
            graphics.fill(195, 132, 238, 145, confirm ? 0xFF88594B : 0xFF8D8D8D);
        }
        graphics.drawCenteredString(font, Component.translatable(KEY + (confirm ? "confirm" : "enhance")),
                216, 134, enabled ? 0xFFFFFFFF : 0xFFBBBBBB);
    }

    private void updateEnhancementAnimation(ArtifactData data, long now) {
        int revision = menu.enhancementRevision();
        if (revision != enhancementRevision && data != null) {
            enhancementStart = now;
            int changed = menu.changedSubstatRows();
            for (int index = 0; index < rowAnimationStarts.length; index++) {
                if ((changed & (1 << index)) != 0) {
                    rowAnimationStarts[index] = now;
                }
            }
        } else if (!Objects.equals(data, previousData)) {
            enhancementStart = -1;
            Arrays.fill(rowAnimationStarts, -1);
        }
        enhancementRevision = revision;
        previousData = data;
    }

    private void showArtifact(GuiGraphics graphics, ArtifactData data, int end, long now) {
        String level = "+" + data.level() + (end > data.level() ? " → +" + end : "");
        long flashElapsed = now - enhancementStart;
        if (enhancementStart >= 0 && flashElapsed < 500) {
            int alpha = (int) ((500 - flashElapsed) * 100 / 500);
            int flash = (alpha << 24) | 0xffcc59;
            graphics.fill(33, 36, 66, 52, flash);
            graphics.fill(ROW_LEFT, 74, ROW_RIGHT, 84, flash);
        }
        graphics.drawCenteredString(font, level, 50, 40, INK);
        graphics.drawString(font, "✦", 17, 75, 0xFF7F5B28, false);
        graphics.drawString(font, data.main().label(), 46, 75, INK, false);
        right(graphics, data.main().display(data.mainValue()), 179, 75, INK);
        if (end > data.level()) {
            right(graphics, data.main().display(data.mainValueAt(end)), 233, 75, POSITIVE);
        }
        for (int index = 0; index < data.substats().size(); index++) {
            drawSubstat(graphics, data, end, index, now);
        }
    }

    private void drawSubstat(GuiGraphics graphics, ArtifactData data, int end, int index, long now) {
        ArtifactData.Substat substat = data.substats().get(index);
        boolean active = index < data.unlocked();
        int y = 85 + index * 10;
        long start = rowAnimationStarts[index];
        long elapsed = start < 0 ? LIGHT_SWEEP_MS : now - start;
        if (elapsed < LIGHT_SWEEP_MS) {
            drawLightSweep(graphics, y, elapsed);
        }
        int alpha = (int) Math.round(255 * sineOut(elapsed, TEXT_FADE_MS));
        if (alpha < 4) {
            // Vanilla Font treats an alpha below four as unspecified and draws opaque text.
            return;
        }
        if (active || data.rarity() == 5 && index == 3) {
            int color = withAlpha(active ? INK : MUTED, alpha);
            graphics.drawString(font, Integer.toString(substat.upgrades()), 21, y, color, false);
            graphics.drawString(font, substat.stat().label(), 46, y, color, false);
            right(graphics, substat.stat().display(substat.value()), 179, y, color);
        }
        boolean opens = !active && index < data.unlocked() + (end / 4 - data.level() / 4);
        right(graphics, opens ? Component.translatable(KEY + "unlock").getString() : "—",
                233, y, withAlpha(opens ? POSITIVE : MUTED, alpha));
    }

    private static void drawLightSweep(GuiGraphics graphics, int y, long elapsed) {
        int radius = 26;
        int center = (int) Math.round(Mth.lerp(sineOut(elapsed, LIGHT_SWEEP_MS),
                ROW_LEFT - radius, ROW_RIGHT + radius));
        int first = Mth.clamp(center - radius, ROW_LEFT, ROW_RIGHT);
        int peak = Mth.clamp(center, ROW_LEFT, ROW_RIGHT);
        int end = Mth.clamp(center + radius, ROW_LEFT, ROW_RIGHT);
        graphics.pose().pushPose();
        graphics.pose().translate(0, y + 9, 0);
        graphics.pose().mulPose(Axis.ZN.rotationDegrees(90));
        if (first < peak) {
            graphics.fillGradient(0, first, 10, peak, lightColor(first, center, radius), lightColor(peak, center, radius));
        }
        if (peak < end) {
            graphics.fillGradient(0, peak, 10, end, lightColor(peak, center, radius), lightColor(end, center, radius));
        }
        graphics.pose().popPose();
    }

    private static int lightColor(int x, int center, int radius) {
        int alpha = (int) (Mth.clamp(1 - Math.abs(x - center) / (double) radius, 0, 1) * 150);
        return withAlpha(0xFFFFE6A4, alpha);
    }

    private static double sineOut(long elapsed, long duration) {
        return Math.sin(Mth.clamp(elapsed / (double) duration, 0, 1) * Math.PI / 2);
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0xffffff) | (alpha << 24);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && minecraft != null && minecraft.gameMode != null) {
            movingMaterials = false;
            if (isHovering(103, 130, 86, 17, mouseX, mouseY)) {
                click(ReturningTableMenu.TOGGLE_STAGE);
                return true;
            }
            if (isHovering(193, 130, 47, 17, mouseX, mouseY)) {
                if (menu.needsSalvageConfirmation()) {
                    click(ReturningTableMenu.CONFIRM_SALVAGE);
                } else {
                    ArtifactData data = menu.targetData();
                    if (data != null && ReturningTableMenu.affordableLevel(data, menu.nextStage(),
                            Math.min(menu.experience(), menu.funds())) > data.level()) {
                        click(ReturningTableMenu.ENHANCE);
                    }
                }
                return true;
            }
            if (hasShiftDown() && menu.getCarried().isEmpty() && !minecraft.options.touchscreen().get()) {
                Slot slot = materialSlotAt(mouseX, mouseY);
                if (slot != null) {
                    movingMaterials = true;
                    movedMaterialSlots.clear();
                    movedMaterialSlots.set(slot.index);
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (movingMaterials && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if (!hasShiftDown() || !menu.getCarried().isEmpty()) {
                movingMaterials = false;
            } else {
                int steps = Mth.clamp((int) Math.ceil(Math.max(Math.abs(dx), Math.abs(dy)) / 8), 1, 64);
                for (int step = 1; step <= steps; step++) {
                    double remaining = 1 - step / (double) steps;
                    Slot slot = materialSlotAt(x - dx * remaining, y - dy * remaining);
                    if (slot != null && !movedMaterialSlots.get(slot.index)) {
                        movedMaterialSlots.set(slot.index);
                        slotClicked(slot, slot.index, button, ClickType.QUICK_MOVE);
                    }
                }
            }
            return true;
        }
        return super.mouseDragged(x, y, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            movingMaterials = false;
        }
        return super.mouseReleased(x, y, button);
    }

    private Slot materialSlotAt(double x, double y) {
        for (Slot slot : menu.slots) {
            if (slot.isActive() && isHovering(slot.x, slot.y, 16, 16, x, y)
                    && menu.isMaterialQuickMoveSlot(slot)) {
                return slot;
            }
        }
        return null;
    }

    private void click(int button) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
    }

    private void label(GuiGraphics graphics, String key, int x, int y) {
        label(graphics, key, x, y, INK);
    }

    private void label(GuiGraphics graphics, String key, int x, int y, int color) {
        graphics.drawString(font, Component.translatable(KEY + key), x, y, color, false);
    }

    private void right(GuiGraphics graphics, String text, int x, int y, int color) {
        graphics.drawString(font, text, x - font.width(text), y, color, false);
    }

    private void drawBalance(GuiGraphics graphics, int balance, int right, int color) {
        String text = Integer.toString(balance);
        float scale = Math.min(1, 40F / font.width(text));
        graphics.pose().pushPose();
        graphics.pose().translate(right, 44 - font.lineHeight * scale / 2, 0);
        graphics.pose().scale(scale, scale, 1);
        right(graphics, text, 0, 0, color);
        graphics.pose().popPose();
    }
}
