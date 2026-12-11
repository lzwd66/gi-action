package giaction.client;

import giaction.party.CharacterWeapons;
import giaction.party.PartyCharacter;
import giaction.weapon.WeaponProgress;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;

final class WeaponInventoryList extends ObjectSelectionList<WeaponInventoryList.Entry> {
    private final PartyCharacter character;
    private final BooleanSupplier inputAllowed;
    private final BiConsumer<Integer, ItemStack> preview;
    private Entry equipped;

    WeaponInventoryList(Minecraft minecraft, PartyCharacter character, int width, int height, int top,
                        BooleanSupplier inputAllowed, BiConsumer<Integer, ItemStack> preview) {
        this(minecraft, character, width, height, top, inputAllowed, preview, Mth.clamp(height * 14 / 100, 35, 58));
    }

    private WeaponInventoryList(Minecraft minecraft, PartyCharacter character, int width, int height, int top,
                                BooleanSupplier inputAllowed, BiConsumer<Integer, ItemStack> preview, int rowHeight) {
        super(minecraft, width, height, top + rowHeight + 21, height - 8, rowHeight);
        this.character = character;
        this.inputAllowed = inputAllowed;
        this.preview = preview;
        setRenderSelection(false);
        setRenderBackground(false);
        setRenderTopAndBottom(false);
        centerListVertically = false;
    }

    void sync(int selectedSlot, ItemStack worn) {
        if (equipped == null || !CharacterWeapons.matches(worn, equipped.stack)) {
            equipped = new Entry(CharacterWeapons.EQUIPPED_SLOT, worn);
        }
        var items = minecraft.player.getInventory().items;
        int index = 0;
        for (int slot = 0; slot < items.size(); slot++) {
            var stack = items.get(slot);
            if (!CharacterWeapons.accepts(character, stack)) {
                continue;
            }
            if (index >= getItemCount() || getEntry(index).slot != slot
                    || !CharacterWeapons.matches(stack, getEntry(index).stack)) {
                populate(selectedSlot);
                return;
            }
            index++;
        }
        if (index != getItemCount()) {
            populate(selectedSlot);
        } else {
            selectSlot(selectedSlot);
        }
    }

    private void populate(int selectedSlot) {
        var entries = new ArrayList<Entry>();
        var items = minecraft.player.getInventory().items;
        for (int slot = 0; slot < items.size(); slot++) {
            var stack = items.get(slot);
            if (CharacterWeapons.accepts(character, stack)) {
                entries.add(new Entry(slot, stack.copy()));
            }
        }
        setFocused(null);
        replaceEntries(entries);
        setScrollAmount(getScrollAmount());
        selectSlot(selectedSlot);
    }

    private void selectSlot(int slot) {
        if (slot == CharacterWeapons.EQUIPPED_SLOT) {
            super.setSelected(null);
        } else if (getSelected() == null || getSelected().slot != slot) {
            super.setSelected(children().stream().filter(entry -> entry.slot == slot).findFirst().orElse(null));
        }
    }

    @Override
    public void setSelected(Entry entry) {
        if (entry != null && !inputAllowed.getAsBoolean()) {
            return;
        }
        super.setSelected(entry);
        if (entry != null) {
            preview.accept(entry.slot, entry.stack);
        }
    }

    @Override public int getRowWidth() { return width - 22; }

    @Override protected int getScrollbarPosition() { return getRight() - 8; }

    private int equippedY() {
        return getTop() - itemHeight - 16;
    }

    private boolean overEquipped(double x, double y) {
        return equipped != null && x >= getRowLeft() && x < getRowLeft() + getRowWidth()
                && y >= equippedY() && y < getTop() - 4;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && overEquipped(x, y)) {
            if (inputAllowed.getAsBoolean()) {
                super.setSelected(null);
                preview.accept(equipped.slot, equipped.stack);
                return true;
            }
            return false;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public boolean isMouseOver(double x, double y) {
        return overEquipped(x, y) || super.isMouseOver(x, y);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (equipped != null) {
            equipped.render(graphics, -1, equippedY(), getRowLeft(), getRowWidth(), itemHeight + 12,
                    mouseX, mouseY, overEquipped(mouseX, mouseY), partialTick);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    protected void renderDecorations(GuiGraphics graphics, int mouseX, int mouseY) {
        var row = overEquipped(mouseX, mouseY) ? equipped : getHovered();
        if (row != null && minecraft.font.split(row.name, nameWidth()).size() > 2) {
            graphics.renderTooltip(minecraft.font, row.name, mouseX, mouseY);
        }
    }

    private int iconSize() {
        return Math.min(itemHeight - 12, getRowWidth() * 2 / 5);
    }

    private int nameWidth() {
        return getRowWidth() - iconSize() - 14;
    }

    final class Entry extends ObjectSelectionList.Entry<Entry> {
        private final int slot;
        private final ItemStack stack;
        private final Component name;
        private final Component level;
        private final Component compactLevel;

        Entry(int slot, ItemStack stack) {
            this.slot = slot;
            this.stack = stack;
            var progress = WeaponProgress.of(stack);
            name = WeaponPreview.name(stack, progress.definition().rarity());
            level = Component.translatable("tooltip.giaction.weapon.level", progress.level(), progress.cap());
            compactLevel = Component.literal(progress.level() + "/" + progress.cap());
        }

        @Override
        public Component getNarration() {
            return name.copy().append(" ").append(level);
        }

        @Override
        public boolean mouseClicked(double x, double y, int button) {
            return button == GLFW.GLFW_MOUSE_BUTTON_LEFT && inputAllowed.getAsBoolean();
        }

        @Override
        public void render(GuiGraphics graphics, int index, int y, int x, int rowWidth, int rowHeight,
                           int mouseX, int mouseY, boolean hovered, float partialTick) {
            boolean worn = slot == CharacterWeapons.EQUIPPED_SLOT;
            boolean selected = worn ? getSelected() == null : getSelected() == this;
            int right = x + rowWidth;
            int bottom = y + rowHeight;
            graphics.fill(x, y, right, bottom, selected ? 0xFF262626 : 0xFF858585);
            graphics.fill(x + 1, y + 1, right - 1, bottom - 1, selected ? 0xFFF7F7F7 : 0xFFD4D4D4);
            graphics.fill(x + 2, y + 2, right - 2, bottom - 2,
                    selected ? 0xFFEAEAEA : hovered ? 0xFFC8C8C8 : 0xFFB5B5B5);
            int slotSize = iconSize();
            int iconX = x + 5;
            int iconY = y + (rowHeight - slotSize) / 2;
            graphics.fill(iconX, iconY, iconX + slotSize, iconY + slotSize, 0xFFDEDEDE);
            graphics.fill(iconX, iconY, iconX + slotSize - 1, iconY + slotSize - 1, 0xFF454545);
            graphics.fill(iconX + 1, iconY + 1, iconX + slotSize - 1, iconY + slotSize - 1, 0xFF757575);
            WeaponPreview.drawItem(graphics, stack, iconX + slotSize / 2, iconY + slotSize / 2, slotSize - 4);
            var font = minecraft.font;
            int textX = iconX + slotSize + 5;
            var lines = font.split(name, nameWidth());
            int lineCount = Math.min(2, lines.size());
            int textY = y + (rowHeight - (lineCount + (worn ? 2 : 1)) * 10) / 2;
            for (int line = 0; line < lineCount; line++) {
                graphics.drawString(font, lines.get(line), textX, textY + line * 10, 0xFF272321, false);
            }
            graphics.drawString(font, font.width(level) <= nameWidth() ? level : compactLevel,
                    textX, textY + lineCount * 10 + 1, 0xFF424242, false);
            if (worn) {
                graphics.drawString(font, ActionWeaponScreen.text("equipped"), textX, textY + (lineCount + 1) * 10 + 1,
                        0xFF35563D, false);
            }
        }
    }
}
