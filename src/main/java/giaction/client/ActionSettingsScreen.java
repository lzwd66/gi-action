package giaction.client;

import giaction.world.TargetRules.Group;
import com.mojang.blaze3d.platform.InputConstants;
import giaction.world.WorldLevel;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.locale.Language;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.client.settings.KeyModifier;
import org.lwjgl.glfw.GLFW;

import java.util.List;

final class ActionSettingsScreen extends ActionFullScreen {
    private static final int PANEL_TOP = 62;
    private static final int ROW_HEIGHT = 25;
    private static final int TEXT = 0xFFF0F0F0;
    private static final int MUTED = 0xFFB0B7BD;

    private enum Tab { KEYS, WORLD, CLIENT }

    private Tab tab = Tab.KEYS;
    private int panelWidth;
    private int panelLeft;
    private KeyMapping editing;
    private InputConstants.Key pendingModifier;
    private boolean keySaveFailed;
    private int seenWorldRevision = -1;
    private int draftLevel;
    private Button decrease;
    private Button increase;
    private Button resetLevel;
    private Button applyLevel;
    private Button unclimbable, untargetable, unattackable, immune;

    ActionSettingsScreen(Screen parent) {
        super(text("title"), parent);
    }

    @Override
    protected void init() {
        panelWidth = Math.min(width - 20, 440);
        panelLeft = (width - panelWidth) / 2;
        int tabWidth = Math.min((panelWidth - 8) / 3, 104);
        addTab(Tab.KEYS, "keys", panelLeft, tabWidth);
        addTab(Tab.WORLD, "world", panelLeft + tabWidth + 4, tabWidth);
        addTab(Tab.CLIENT, "client", panelLeft + 2 * (tabWidth + 4), tabWidth);
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
                .bounds(width / 2 - 70, height - 27, 140, 20).build());

        if (tab == Tab.KEYS) {
            addRenderableWidget(new KeyList());
        } else if (tab == Tab.WORLD) {
            int y = PANEL_TOP + 22;
            int center = width / 2;
            decrease = worldButton(Component.literal("−"), center - 59, y, 22, () -> adjustLevel(-1));
            increase = worldButton(Component.literal("+"), center + 37, y, 22, () -> adjustLevel(1));
            decrease.setTooltip(Tooltip.create(text("world.decrease")));
            increase.setTooltip(Tooltip.create(text("world.increase")));
            resetLevel = worldButton(text("reset"), center + 67, y, 52, () -> {
                draftLevel = WorldLevel.MIN;
                updateWorldWidgets();
            });
            applyLevel = worldButton(text("apply"), center - 50, y + 23, 100,
                    () -> ClientWorldLevel.requestChange(minecraft, draftLevel));
            int controlWidth = Math.min(270, panelWidth - 20);
            unclimbable = worldButton(text("world.unclimbable"), center - controlWidth / 2, y + 61,
                    controlWidth / 2 - 2, this::openUnclimbable);
            int half = controlWidth / 2 - 2;
            untargetable = worldButton(text("world.untargetable"), center - half - 2, y + 84, half,
                    () -> ActionFullScreen.open(minecraft, new ResourceListScreen(this, text("world.untargetable"), Group.LOCK)));
            unattackable = worldButton(text("world.unattackable"), center + 2, y + 84, half,
                    () -> ActionFullScreen.open(minecraft, new ResourceListScreen(this, text("world.unattackable"), Group.ATTACK)));
            immune = worldButton(text("world.unfreezable"), center + 2, y + 61, half,
                    () -> ActionFullScreen.open(minecraft, new ResourceListScreen(this, text("world.unfreezable"), Group.FREEZE)));
            updateWorldWidgets();
        } else {
            initClient();
        }
    }

    private void addTab(Tab target, String label, int x, int w) {
        addRenderableWidget(Button.builder(text(label), button -> switchTab(target))
                .bounds(x, 32, w, 20).build()).active = tab != target;
    }

    private void initClient() {
        int controlWidth = Math.min(300, panelWidth - 20);
        int x = (width - controlWidth) / 2;
        int step = Math.min(28, (height - PANEL_TOP - 70) / 4);
        int first = PANEL_TOP + (height - PANEL_TOP - 39 - 20 - 4 * step) / 2;
        var healthBars = ClientSettings.HEALTH_BARS;
        addRenderableWidget(CycleButton.<HealthBarSettings.Visibility>builder(value -> text("bars." + value.id()))
                .withValues(HealthBarSettings.Visibility.values()).withInitialValue(healthBars.visibility())
                .create(x, first, controlWidth, 20, text("bars.visibility"),
                        (button, value) -> healthBars.visibility(value)));
        worldButton(text("bars.exclude"), x, first + step, controlWidth, () ->
                ActionFullScreen.open(minecraft, new ResourceListScreen(this, text("bars.exclude"),
                        healthBars.exclusions(), List.of(HealthBarSettings.DEFAULT_EXCLUDED),
                        BuiltInRegistries.ENTITY_TYPE::containsKey, () -> true,
                        ids -> healthBars.exclusions(ids.stream().map(Object::toString).toList()))));
        addRenderableWidget(CycleButton.<Boolean>builder(global -> text(global ? "bars.always" : "bars.action_mode"))
                .withValues(false, true).withInitialValue(ClientSettings.GLOBAL_DAMAGE.get())
                .create(x, first + 3 * step, controlWidth, 20, text("damage.visibility"), (button, global) -> {
                    ClientSettings.GLOBAL_DAMAGE.set(global);
                    ClientSettings.save();
                }));
        addRenderableWidget(CycleButton.onOffBuilder(ClientSettings.DAMAGE_DEBUG.get())
                .create(x, first + 4 * step, controlWidth, 20, text("damage.debug"), (button, enabled) -> {
                    ClientSettings.DAMAGE_DEBUG.set(enabled);
                    ClientSettings.save();
                    if (minecraft.getConnection() != null) giaction.world.DamageNumbers.debug(enabled);
                }));
        worldButton(text("interactions.keep_order"), x, first + 2 * step, controlWidth, () ->
                ActionFullScreen.open(minecraft, new ResourceListScreen(this, text("interactions.keep_order"),
                        ClientSettings.interactionOrderExclusions(), ClientSettings.DEFAULT_KEEP_INTERACTION_ORDER,
                        BuiltInRegistries.BLOCK::containsKey, () -> true,
                        ids -> ClientSettings.interactionOrderExclusions(ids.stream().map(Object::toString).toList()))));
    }

    private void openUnclimbable() {
        ActionFullScreen.open(minecraft, new ResourceListScreen(this, text("world.unclimbable"),
                ClientWorldLevel.unclimbable().stream().map(Object::toString).toList(),
                WorldLevel.DEFAULT_UNCLIMBABLE.stream().map(Object::toString).toList(),
                BuiltInRegistries.BLOCK::containsKey, () -> ClientWorldLevel.canEdit(minecraft),
                ids -> ClientWorldLevel.requestBlocks(minecraft, ids)));
    }

    private Button worldButton(Component label, int x, int y, int w, Runnable action) {
        return addRenderableWidget(Button.builder(label, button -> action.run()).bounds(x, y, w, 20).build());
    }

    private void switchTab(Tab tab) {
        this.tab = tab;
        editing = null;
        pendingModifier = null;
        rebuildWidgets();
    }

    @Override
    public void tick() {
        super.tick();
        if (tab == Tab.WORLD) {
            updateWorldWidgets();
        }
    }

    private void adjustLevel(int delta) {
        int value = draftLevel + delta;
        if (ClientWorldLevel.canEdit(minecraft) && value >= WorldLevel.MIN && value <= WorldLevel.MAX) {
            draftLevel = value;
            updateWorldWidgets();
        }
    }

    private void updateWorldWidgets() {
        if (seenWorldRevision != ClientWorldLevel.revision()) {
            seenWorldRevision = ClientWorldLevel.revision();
            draftLevel = ClientWorldLevel.value();
        }
        boolean editable = ClientWorldLevel.canEdit(minecraft);
        decrease.active = editable && draftLevel > WorldLevel.MIN;
        increase.active = editable && draftLevel < WorldLevel.MAX;
        resetLevel.active = editable && draftLevel != WorldLevel.MIN;
        applyLevel.active = editable && draftLevel != ClientWorldLevel.value();
        immune.active = unattackable.active = untargetable.active = unclimbable.active = ClientWorldLevel.value() != 0 && !ClientWorldLevel.awaitingUpdate();
    }

    @Override
    void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        graphics.fill(panelLeft, PANEL_TOP, panelLeft + panelWidth, height - 39, 0xE2181B1E);
        graphics.renderOutline(panelLeft, PANEL_TOP, panelWidth, height - 39 - PANEL_TOP, 0xFF4B5359);
        graphics.drawCenteredString(font, title, width / 2, 13, TEXT);
        if (tab == Tab.WORLD) {
            renderWorld(graphics);
        } else if (tab == Tab.KEYS && (editing != null || keySaveFailed)) {
            Component status = text(keySaveFailed ? "keys.save_failed" : "keys.capture_help");
            graphics.drawCenteredString(font, status, width / 2, height - 37, keySaveFailed ? 0xFFFF7676 : MUTED);
        }
        super.renderContents(graphics, mouseX, mouseY, partialTick);
    }

    private void renderWorld(GuiGraphics graphics) {
        int center = width / 2;
        graphics.drawCenteredString(font, text("world.level"), center, PANEL_TOP + 8, TEXT);
        graphics.fill(center - 33, PANEL_TOP + 22, center + 33, PANEL_TOP + 42, 0xFF0B0D0E);
        graphics.drawCenteredString(font, draftLevel == 0 ? "–" : Integer.toString(draftLevel),
                center, PANEL_TOP + 28, TEXT);
        Component hint;
        if (ClientWorldLevel.awaitingUpdate()) {
            hint = text("world.waiting");
        } else if (ClientWorldLevel.value() == 0) {
            hint = text(minecraft.player == null ? "world.join" : "world.loading");
        } else if (!ClientWorldLevel.canEdit(minecraft)) {
            hint = text("world.read_only");
        } else {
            hint = text("world.range", WorldLevel.MIN, WorldLevel.MAX);
        }
        graphics.drawCenteredString(font, hint, center, PANEL_TOP + 69, MUTED);
    }

    @Override
    boolean handleKeyPress(int keyCode, int scanCode, int modifiers) {
        if (editing == null) {
            return super.handleKeyPress(keyCode, scanCode, modifiers);
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            finishBinding(KeyModifier.NONE, InputConstants.UNKNOWN);
        } else {
            InputConstants.Key key = InputConstants.getKey(keyCode, scanCode);
            if (KeyModifier.isKeyCodeModifier(key)) {
                pendingModifier = key;
            } else {
                finishBinding(activeModifier(), key);
            }
        }
        return true;
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (editing != null && InputConstants.getKey(keyCode, scanCode).equals(pendingModifier)) {
            finishBinding(KeyModifier.NONE, pendingModifier);
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    boolean handleMouseClick(double mouseX, double mouseY, int button) {
        if (editing != null) {
            finishBinding(activeModifier(), InputConstants.Type.MOUSE.getOrCreate(button));
            return true;
        }
        return super.handleMouseClick(mouseX, mouseY, button);
    }

    private void beginBinding(KeyMapping mapping) {
        editing = mapping;
        pendingModifier = null;
        keySaveFailed = false;
    }

    private static KeyModifier activeModifier() {
        for (KeyModifier modifier : KeyModifier.getValues(false)) {
            if (modifier.isActive(KeyConflictContext.UNIVERSAL)) {
                return modifier;
            }
        }
        return KeyModifier.NONE;
    }

    private void finishBinding(KeyModifier modifier, InputConstants.Key key) {
        keySaveFailed = !ActionKeySettings.set(editing, modifier, key);
        editing = null;
        pendingModifier = null;
    }

    private static Component text(String id, Object... arguments) {
        return Component.translatable("gui.giaction.settings." + id, arguments);
    }

    private final class KeyList extends ContainerObjectSelectionList<KeyRow> {
        KeyList() {
            super(ActionSettingsScreen.this.minecraft, panelWidth, ActionSettingsScreen.this.height,
                    PANEL_TOP + 2, ActionSettingsScreen.this.height - 42, ROW_HEIGHT);
            setLeftPos(panelLeft);
            setRenderBackground(false);
            setRenderTopAndBottom(false);
            setRenderSelection(false);
            for (KeyMapping mapping : ActionKeys.configurable()) {
                addEntry(new KeyRow(mapping));
            }
        }

        @Override
        public int getRowWidth() {
            return panelWidth - 22;
        }

        @Override
        protected int getScrollbarPosition() {
            return panelLeft + panelWidth - 9;
        }
    }

    private final class KeyRow extends ContainerObjectSelectionList.Entry<KeyRow> {
        private final KeyMapping mapping;
        private final Component name;
        private final Button binding;
        private final Button reset;
        private final List<Button> controls;
        private final Tooltip conflict;

        KeyRow(KeyMapping mapping) {
            this.mapping = mapping;
            name = Component.translatable(mapping.getName());
            conflict = Tooltip.create(text("keys.conflict"));
            binding = Button.builder(mapping.getTranslatedKeyMessage(), button -> beginBinding(mapping))
                    .size(Math.min(118, panelWidth / 3), 20).build();
            reset = Button.builder(text("reset"), button ->
                            keySaveFailed = !ActionKeySettings.set(mapping, mapping.getDefaultKeyModifier(),
                                    mapping.getDefaultKey()))
                    .size(48, 20).build();
            controls = List.of(binding, reset);
        }

        @Override
        public void render(GuiGraphics graphics, int index, int y, int x, int rowWidth, int rowHeight,
                           int mouseX, int mouseY, boolean hovered, float partialTick) {
            graphics.fill(x - 1, y - 1, x + rowWidth + 2, y + rowHeight + 1,
                    hovered ? 0xFF343B40 : index % 2 == 0 ? 0xFF252A2E : 0xFF1E2326);
            reset.setX(x + rowWidth - reset.getWidth());
            reset.setY(y);
            reset.active = !mapping.isDefault();
            binding.setX(reset.getX() - binding.getWidth() - 5);
            binding.setY(y);
            boolean hasConflict = !mapping.isUnbound() && (mapping.same(ActionKeys.TOGGLE)
                    || ActionKeys.configurable().stream().anyMatch(other -> other != mapping && mapping.same(other)));
            binding.setTooltip(hasConflict ? conflict : null);
            binding.setMessage(editing == mapping ? text("keys.capture").copy().withStyle(ChatFormatting.YELLOW)
                    : hasConflict ? mapping.getTranslatedKeyMessage().copy().withStyle(ChatFormatting.RED)
                    : mapping.getTranslatedKeyMessage());
            int labelWidth = Math.max(0, binding.getX() - x - 10);
            graphics.drawString(font, Language.getInstance().getVisualOrder(font.substrByWidth(name, labelWidth)),
                    x + 4, y + 6, TEXT);
            for (Button button : controls) {
                button.render(graphics, mouseX, mouseY, partialTick);
            }
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return controls;
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return controls;
        }
    }
}
