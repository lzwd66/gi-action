package giaction.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;

final class ResourceListScreen extends ActionFullScreen {
    private final List<String> draft;
    private final List<String> defaults;
    private final Predicate<ResourceLocation> validId;
    private final BooleanSupplier editable;
    private final Consumer<List<String>> save;
    private Entries entries;
    private Button apply;
    private List<String> validated;
    private int panelWidth;
    private int panelLeft;
    private int focusNextTick = -1;

    ResourceListScreen(Screen parent, Component title, List<String> values, List<String> defaults,
                       Predicate<ResourceLocation> validId, BooleanSupplier editable, Consumer<List<ResourceLocation>> save) {
        super(title, parent);
        this.draft = new ArrayList<>(values);
        this.defaults = defaults;
        this.validId = validId;
        this.editable = editable;
        this.save = lines -> save.accept(lines.stream().map(ResourceLocation::tryParse).toList());
    }

    ResourceListScreen(Screen parent, Component title, boolean protect) {
        super(title, parent);
        this.draft = new ArrayList<>(ClientWorldLevel.rules(protect));
        defaults = protect ? giaction.world.TargetRules.PROTECTED : giaction.world.TargetRules.NO_LOCK;
        validId = null;
        editable = () -> ClientWorldLevel.canEdit(minecraft);
        save = lines -> ClientWorldLevel.requestRules(minecraft, protect, lines);
    }

    @Override
    protected void init() {
        panelWidth = Math.min(width - 20, 440);
        panelLeft = (width - panelWidth) / 2;
        entries = addRenderableWidget(new Entries());
        addRenderableWidget(Button.builder(text("add"), button -> insert(draft.size()))
                .bounds(panelLeft, 30, 75, 20).build()).active = editable.getAsBoolean();
        addRenderableWidget(Button.builder(Component.translatable("gui.giaction.settings.reset"), button -> {
            draft.clear();
            draft.addAll(defaults);
            refreshRows();
        }).bounds(panelLeft + panelWidth - 70, 30, 70, 20).build()).active = editable.getAsBoolean();
        apply = addRenderableWidget(Button.builder(Component.translatable("gui.giaction.settings.apply"), button -> {
            if (validated != null && editable.getAsBoolean()) {
                save.accept(validated);
                onClose();
            }
        }).bounds(width / 2 - 90, height - 28, 85, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> onClose())
                .bounds(width / 2 + 5, height - 28, 85, 20).build());
        validateDraft();
    }

    private void insert(int index) {
        draft.add(index, "");
        refreshRows();
        focusNextTick = index;
    }

    @Override
    public void tick() {
        super.tick();
        apply.active = validated != null && editable.getAsBoolean();
        if (focusNextTick >= 0 && focusNextTick < draft.size()) {
            entries.focusRow(focusNextTick);
        }
        focusNextTick = -1;
    }

    private void refreshRows() {
        double scroll = entries.getScrollAmount();
        entries.populate();
        entries.setScrollAmount(scroll);
        validateDraft();
    }

    private void validateDraft() {
        validated = parsed();
        apply.active = validated != null && editable.getAsBoolean();
    }

    private List<String> parsed() {
        if (validId == null) {
            var lines = draft.stream().map(String::strip).toList();
            return giaction.world.TargetRules.parse(lines) == null ? null : lines;
        }
        List<String> values = new ArrayList<>();
        var seen = new HashSet<ResourceLocation>();
        for (String line : draft) {
            var id = ResourceLocation.tryParse(line.strip());
            if (line.isBlank() || id == null || !validId.test(id) || !seen.add(id)) {
                return null;
            }
            values.add(id.toString());
        }
        return values;
    }

    @Override
    void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        graphics.drawCenteredString(font, title, width / 2, 12, 0xFFF0F0F0);
        graphics.fill(panelLeft, 54, panelLeft + panelWidth, height - 49, 0xEC181B1E);
        graphics.renderOutline(panelLeft, 54, panelWidth, height - 103, 0xFF4B5359);
        if (validated == null && editable.getAsBoolean()) {
            graphics.drawCenteredString(font, text(validId == null ? "rule_invalid" : "invalid"), width / 2, height - 43, 0xFFFF7676);
        }
        if (validId == null && validated != null) {
            graphics.drawCenteredString(font, "minecraft:horse{Tame:1b}    *{GINeutral:1b,GIHostile:0b}",
                    width / 2, height - 43, 0xFFCCCCCC);
        }
        super.renderContents(graphics, mouseX, mouseY, partialTick);
    }

    private static Component text(String id) {
        return Component.translatable("gui.giaction.settings.list." + id);
    }

    private final class Entries extends ContainerObjectSelectionList<Row> {
        Entries() {
            super(ResourceListScreen.this.minecraft, panelWidth, ResourceListScreen.this.height, 56,
                    ResourceListScreen.this.height - 51, 25);
            setLeftPos(panelLeft);
            setRenderBackground(false);
            setRenderTopAndBottom(false);
            setRenderSelection(false);
            populate();
        }

        void populate() {
            setFocused(null);
            clearEntries();
            for (int i = 0; i < draft.size(); i++) {
                addEntry(new Row(i));
            }
        }

        void focusRow(int index) {
            Row row = getEntry(index);
            centerScrollOn(row);
            ResourceListScreen.this.setFocused(this);
            setFocused(row);
            row.setFocused(row.field);
        }

        @Override public int getRowWidth() { return panelWidth - 22; }
        @Override protected int getScrollbarPosition() { return panelLeft + panelWidth - 9; }
    }

    private final class Row extends ContainerObjectSelectionList.Entry<Row> {
        private final EditBox field;
        private final List<Button> buttons;
        private final List<AbstractWidget> widgets;

        Row(int index) {
            field = new EditBox(font, 0, 0, Math.max(30, panelWidth - 119), 20, title);
            field.setMaxLength(validId == null ? 512 : 255);
            field.setValue(draft.get(index));
            field.setEditable(editable.getAsBoolean());
            field.setResponder(value -> {
                draft.set(index, value);
                validateDraft();
            });
            var add = icon("+", "add", () -> insert(index + 1));
            var remove = icon("−", "remove", () -> {
                draft.remove(index);
                refreshRows();
            });
            var up = icon("↑", "up", () -> move(index, index - 1));
            var down = icon("↓", "down", () -> move(index, index + 1));
            up.active &= index > 0;
            down.active &= index + 1 < draft.size();
            buttons = List.of(add, remove, up, down);
            widgets = List.of(field, add, remove, up, down);
        }

        private Button icon(String icon, String label, Runnable action) {
            Button button = Button.builder(Component.literal(icon), pressed -> action.run())
                    .size(19, 20).tooltip(Tooltip.create(text(label))).build();
            button.active = editable.getAsBoolean();
            return button;
        }

        private void move(int from, int to) {
            Collections.swap(draft, from, to);
            refreshRows();
            focusNextTick = to;
        }

        @Override
        public void render(GuiGraphics graphics, int index, int y, int x, int rowWidth, int rowHeight,
                           int mouseX, int mouseY, boolean hovered, float partialTick) {
            graphics.fill(x - 2, y - 1, x + rowWidth + 2, y + rowHeight + 1,
                    hovered ? 0xFF343B40 : index % 2 == 0 ? 0xFF252A2E : 0xFF1E2326);
            field.setX(x + 2);
            field.setY(y);
            for (int i = 0; i < buttons.size(); i++) {
                buttons.get(i).setPosition(x + rowWidth - 86 + i * 22, y);
            }
            for (var widget : widgets) {
                widget.render(graphics, mouseX, mouseY, partialTick);
            }
        }

        @Override public List<? extends GuiEventListener> children() { return widgets; }
        @Override public List<? extends NarratableEntry> narratables() { return widgets; }
    }
}
