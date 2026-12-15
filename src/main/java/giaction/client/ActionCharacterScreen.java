package giaction.client;

import giaction.GIAction;
import giaction.artifact.ArtifactStat;
import giaction.party.CharacterMaterials;
import giaction.party.CharacterProgress;
import giaction.party.CharacterWeapons;
import giaction.party.PartyCharacter;
import giaction.party.PartyNetwork;
import giaction.party.VanillaExperience;
import giaction.weapon.WeaponDefinition;
import giaction.weapon.WeaponItem;
import giaction.weapon.WeaponProgress;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.EquipmentSlot;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

final class ActionCharacterScreen extends ActionFullScreen {
    private static final ResourceLocation BACKGROUND =
            ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID, "textures/gui/character_background.png");
    private static final String PREFIX = "gui.giaction.character.";
    private static final String[] TABS = {"attributes", "weapons", "artifacts", "constellation", "talents", "profile"};
    private static final int ATTRIBUTES_TAB = 0;
    private static final int WEAPON_TAB = 1;
    private static final int ARTIFACT_TAB = 2;
    private static final int CONSTELLATION_TAB = 3;
    private static final int TALENTS_TAB = 4;
    private static final int PROFILE_TAB = 5;
    private static final String[] ELEMENTS = {"pyro", "hydro", "anemo", "electro", "cryo", "dendro", "geo", "physical"};
    private static final int HEADER = 32;
    private static final float MODEL_PIVOT = 1.12F;
    private static final float PREVIEW_FOCUS_HEIGHT = 1.72F;
    private static final long PANEL_TRANSITION_MS = 400;
    private static final int BACKGROUND_WIDTH = 1280;
    private static final int BACKGROUND_HALF_HEIGHT = 576;
    private static final int INK = 0xFF241C2C;
    private static final int PAPER = 0xFFF5EDF8;
    private static final int BAD = 0xFFAA2525;
    private static final int XP_EARNED = 0xFF2ACCE9;
    private static final int XP_TRACK = 0xFF0E3D6F;
    private static final int XP_PREVIEW = 0xFF1C85AC;
    private static final int WEAPON_STORY = 0xFF625D58;
    private static final float STORY_SCALE = 0.8F;
    private static final int STAT_PREVIEW = 0xFFE6CC8E;
    private static final int LEVEL_PREVIEW = 0xFFFFDC62;
    private static final long LEVEL_BOUNCE_MS = 135;
    private static final long STAT_SLIDE_MS = 170;
    private static final int XP_MAX_DIGITS = 10;
    private static final ItemStack GOLD = new ItemStack(Items.GOLD_INGOT);
    private static final long BALANCE_TIMEOUT = 2500;
    private final ActionParty party;
    private final ActionArtifactPanel artifactPanel;
    private final ActionTalentPanel talents;
    private final ConstellationPanel stars;
    private final EnumMap<PartyCharacter, RemotePlayer> previews = new EnumMap<>(PartyCharacter.class);
    private PartyCharacter character;
    private List<PartyCharacter> owned = List.of();
    private View view = View.ATTRIBUTES;
    private int tab;
    private int panelX;
    private int panelWidth;
    private int tabWidth;
    private int statStep;
    private int detailsTop;
    private int detailsBottom;
    private int detailsX;
    private int detailsWidth;
    private int detailsRow;
    private CharacterProgress shownProgress;
    private EditBox amount;
    private Button confirm;
    private Button minus;
    private Button plus;
    private Button autofill;
    private int funds = -1;
    private int receivedExperience;
    private int lastLocalExperience;
    private long pendingSince = -1;
    private UpgradeRequest upgradeRequest;
    private CharacterUpgradeAnimation upgradeAnimation;
    private int previewLevels;
    private long bounceAt = -1;
    private long bounceUntil = -1;
    private float statSlideFrom;
    private int statPreviewWidth;
    private boolean statSlideOpen;
    private long statSlideAt;
    private double detailScroll;
    private int weaponScroll;
    private int weaponScrollMax;
    private boolean choosingWeapon;
    private int weaponDrawerWidth;
    private int previewWeaponSlot = CharacterWeapons.EQUIPPED_SLOT;
    private ItemStack previewWeapon = ItemStack.EMPTY;
    private WeaponInventoryList weaponList;
    private WeaponInventoryList exitingWeaponList;
    private long weaponDrawerChangedAt = -1;
    private float weaponDrawerFrom;
    private double weaponListScroll;
    private Button switchWeapon;
    private Button enhanceWeapon;
    private int weaponRequestId;
    private long pendingWeaponSince = -1;
    private boolean dragging;
    private float yaw;
    private float pitch;
    private float targetZoom = 1;
    private long zoomAt;
    private float zoomFrom = 1;
    private long tabChangedAt = -1;
    private int previousTab;
    private long modelMovedAt = -1;
    private ModelLayout modelFrom;
    private ModelCamera cameraFrom = ModelCamera.DEFAULT;

    ActionCharacterScreen(ActionParty party) {
        super(text("title"));
        this.party = party;
        artifactPanel = new ActionArtifactPanel(this, party);
        talents = new ActionTalentPanel(this, party);
        stars = new ConstellationPanel(this, party);
        character = party.configuration().selected();
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    @Override
    protected void init() {
        String oldAmount = amount == null ? "0" : normalizedAmount();
        amount = null;
        confirm = null;
        switchWeapon = enhanceWeapon = null;
        if (choosingWeapon && weaponList != null) {
            weaponListScroll = weaponList.getScrollAmount();
        }
        weaponList = null;
        dragging = false;
        owned = Arrays.stream(PartyCharacter.values()).filter(party.configuration().levels()::owns).toList();
        if (!owned.contains(character)) {
            resetWeaponSelection();
            artifactPanel.reset();
            talents.reset();
            character = owned.contains(party.configuration().selected()) ? party.configuration().selected()
                    : owned.isEmpty() ? null : owned.get(0);
        }
        shownProgress = progress();
        int widestTab = Arrays.stream(TABS).mapToInt(key -> font.width(text(key))).max().orElse(0);
        tabWidth = Mth.clamp(Math.max(width / 7, widestTab + 9), 57, Math.max(57, Math.min(width / 4, 104)));
        panelWidth = view == View.UPGRADE ? Mth.clamp(width * 42 / 100, 142, 248)
                : choosingWeapon ? Mth.clamp(width * 29 / 100, 108, 182)
                : isArtifactTab() ? Mth.clamp(width * 28 / 100, 105, 177)
                : isWeaponTab() ? weaponPanelWidth() : Mth.clamp(width * 31 / 100, 106, 185);
        panelX = width - panelWidth - 12;
        weaponDrawerWidth = Mth.clamp(width * 29 / 100, 94, 226);
        statStep = Mth.clamp((height - HEADER - 23) / 10, 12, 24);
        detailsX = Math.max(10, (width - 548) / 2);
        detailsWidth = width - 2 * detailsX;
        detailsTop = HEADER + 7;
        detailsBottom = height - 10;
        detailsRow = Mth.clamp(height / 15, 15, 23);
        button(width - 60, 7, 52, 20, Component.translatable("gui.back"), this::onClose);
        switch (view) {
            case ATTRIBUTES -> initAttributes();
            case UPGRADE -> initUpgrade(oldAmount);
            case DETAILS -> { }
        }
    }

    void refreshConstellation() {
        rebuildWidgets();
    }

    private void initAttributes() {
        if (tab == CONSTELLATION_TAB && character != null) {
            stars.init(character, HEADER, tabWidth);
            if (stars.hidesTabs()) return;
        }
        if (tab == TALENTS_TAB && character != null && !character.kit().talents().isEmpty()) {
            talents.init(character, HEADER);
            if (talents.open()) {
                return;
            }
        }
        if (choosingWeapon && character != null) {
            weaponList = addWidget(new WeaponInventoryList(minecraft, character, weaponDrawerWidth, height, HEADER,
                    () -> pendingWeaponSince < 0, this::selectWeaponPreview));
            weaponList.sync(previewWeaponSlot, equippedWeapon());
            weaponList.setScrollAmount(weaponListScroll);
        } else if (!artifactPanel.choosing()) {
            int step = Mth.clamp((height - HEADER - 14) / 6, 18, 26);
            for (int i = 0; i < TABS.length; i++) {
                int index = i;
                button(8, HEADER + 16 + i * step, tabWidth, step - 2, text(TABS[i]), () -> selectTab(index));
            }
            button(8, HEADER + 1, 17, 13, Component.literal("W"), () -> selectTab(tab - 1));
            button(28, HEADER + 1, 17, 13, Component.literal("S"), () -> selectTab(tab + 1));
        }
        if (owned.size() > 0) {
            int slot = Mth.clamp((width - 162) / owned.size(), 12, 26);
            int start = (width - owned.size() * slot) / 2;
            if (!artifactPanel.choosing()) {
                button(start - 22, 7, 18, 20, Component.literal("Q"), () -> cycle(-1));
            }
            for (int i = 0; i < owned.size(); i++) {
                PartyCharacter candidate = owned.get(i);
                addRenderableWidget(new Portrait(candidate, start + i * slot, 5, slot - 2));
            }
            if (!artifactPanel.choosing()) {
                button(start + owned.size() * slot + 2, 7, 18, 20, Component.literal("E"), () -> cycle(1));
            }
        }
        if (character != null && tab == ATTRIBUTES_TAB) {
            button(panelX, detailsButtonY(), panelWidth, 18, text("details"), () -> show(View.DETAILS));
            button(panelX, height - 26, panelWidth, 20, text("upgrade"), () -> show(View.UPGRADE));
        }
        if (character != null && isWeaponTab()) {
            int half = (panelWidth - 5) / 2;
            switchWeapon = button(panelX, height - 26, half, 20, ActionWeaponScreen.text("equip"), this::switchWeapon);
            enhanceWeapon = button(panelX + half + 5, height - 26, panelWidth - half - 5, 20,
                    ActionWeaponScreen.text("upgrade"), this::enhanceWeapon);
            updateWeaponControls();
        }
        if (character != null && isArtifactTab()) {
            artifactPanel.init(character, HEADER, panelX, panelWidth, tabWidth);
        }
    }

    <T extends GuiEventListener & NarratableEntry> T artifactWidget(T widget) {
        return addWidget(widget);
    }

    void refreshArtifactWidgets() {
        rebuildWidgets();
    }

    void receiveArtifactResult(int requestId, int returnedSlot) {
        artifactPanel.receive(requestId, returnedSlot);
    }

    private void initUpgrade(String oldAmount) {
        if (shownProgress == null) {
            return;
        }
        int y = height - 68;
        if (shownProgress.canGainExperience()) {
            int fieldWidth = Math.max(26, panelWidth - 108);
            minus = button(panelX, y, 17, 18, Component.literal("-"), () -> changeAmount(-1));
            amount = new EditBox(font, panelX + 20, y, fieldWidth, 18, text("experience"));
            amount.setMaxLength(XP_MAX_DIGITS);
            amount.setFilter(value -> value.chars().allMatch(c -> c >= '0' && c <= '9'));
            amount.setValue(oldAmount);
            amount.setResponder(value -> updateUpgradeButton());
            addRenderableWidget(amount);
            plus = button(panelX + 23 + fieldWidth, y, 17, 18, Component.literal("+"), () -> changeAmount(1));
            autofill = button(panelX + panelWidth - 46, y, 46, 18, text("autofill"), this::autoFill);
        }
        Component action = shownProgress.maxed() ? text("maxed") : text(shownProgress.canAscend() ? "ascend" : "upgrade");
        confirm = button(panelX, height - 26, panelWidth, 20, action, this::submit);
        updateUpgradeButton();
    }

    void refreshTalentWidgets() {
        dragging = false;
        rebuildWidgets();
    }

    Button addTalentButton(Button widget) {
        if (talents.confirming()) {
            addRenderableOnly(widget);
        } else {
            addRenderableWidget(widget);
        }
        return widget;
    }

    Button overlayButton(int x, int y, Component title, Runnable onPress) {
        return addWidget(Button.builder(title, ignored -> onPress.run()).bounds(x, y, 100, 19).build());
    }

    Button button(int x, int y, int w, int h, Component title, Runnable onPress) {
        return addTalentButton(Button.builder(title, ignored -> onPress.run()).bounds(x, y, w, h).build());
    }

    private CharacterProgress progress() {
        return character == null ? null : party.configuration().levels().progress(character);
    }

    private void selectTab(int index) {
        int next = Math.floorMod(index, TABS.length);
        long now = Util.getMillis();
        if (tab != next && !panelBusy(now)) {
            beginModelMove(now);
            cameraFrom = modelCamera(now);
            resetModelCamera();
            previousTab = tab;
            tabChangedAt = now;
            PartyPortrait.showWeapon(previews.get(character), false);
            resetWeaponSelection();
            artifactPanel.reset();
            talents.reset();
            if (next == CONSTELLATION_TAB) stars.reset();
            tab = next;
            weaponScroll = 0;
            rebuildWidgets();
        }
    }

    private void cycle(int direction) {
        if (!owned.isEmpty()) {
            selectCharacter(owned.get(Math.floorMod(owned.indexOf(character) + direction, owned.size())));
        }
    }

    private void selectCharacter(PartyCharacter next) {
        if (character != next) {
            PartyPortrait.showWeapon(previews.get(character), false);
            resetWeaponSelection();
            artifactPanel.reset();
            talents.reset();
            character = next;
            weaponScroll = 0;
            resetModelCamera();
            cameraFrom = ModelCamera.DEFAULT;
            rebuildWidgets();
        }
    }

    private void resetModelCamera() {
        yaw = pitch = 0;
        zoomFrom = targetZoom = 1;
    }

    private void show(View next) {
        modelFrom = null;
        view = next;
        detailScroll = 0;
        upgradeRequest = null;
        upgradeAnimation = null;
        previewLevels = 0;
        bounceAt = bounceUntil = -1;
        statSlideFrom = 0;
        statSlideOpen = false;
        statSlideAt = Util.getMillis();
        if (next == View.UPGRADE) {
            funds = -1;
            request(null, 0);
        }
        rebuildWidgets();
    }

    @Override
    public void onClose() {
        if (stars.busy() || stars.back() || talents.close() || artifactPanel.close()) {
            return;
        }
        if (choosingWeapon) {
            closeWeaponSelection();
        } else if (view == View.ATTRIBUTES) {
            super.onClose();
        } else {
            show(View.ATTRIBUTES);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (minecraft != null && minecraft.screen == this) {
            long now = Util.getMillis();
            if (exitingWeaponList != null && panelProgress(now, weaponDrawerChangedAt) >= 1) {
                exitingWeaponList = null;
            }
            if (upgradeAnimation != null && upgradeAnimation.finished(now)) {
                upgradeAnimation = null;
                if (amount != null) {
                    amount.setValue("0");
                }
            }
            var current = progress();
            if (upgradeAnimation == null && !Objects.equals(current, shownProgress)) {
                if (amount != null && (current == null || !current.canGainExperience())) {
                    amount.setValue("0");
                }
                rebuildWidgets();
            }
            if (pendingSince >= 0 && now - pendingSince >= BALANCE_TIMEOUT) {
                pendingSince = -1;
                upgradeRequest = null;
            }
            updateUpgradeButton();
            tickWeaponSelection(now);
            if (isArtifactTab()) {
                artifactPanel.tick();
            }
        }
    }

    @Override
    void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        long now = Util.getMillis();
        if (tab == CONSTELLATION_TAB) stars.finishExit(now);
        float t = tabChangedAt < 0 ? 1 : Mth.clamp((now - tabChangedAt) / (float) PANEL_TRANSITION_MS, 0, 1);
        float constellation = tab == CONSTELLATION_TAB ? Mth.sin(t * Mth.HALF_PI)
                : previousTab == CONSTELLATION_TAB ? Mth.sin((1 - t) * Mth.HALF_PI) : 0;
        drawBackdrop(graphics, constellation);
        if (view != View.DETAILS) {
            drawHeader(graphics);
        }
        if (character != null) {
            if (constellation > 0) stars.render(graphics, mouseX, mouseY, constellation, now);
            if (constellation < 1F) {
                drawModel(graphics, now, constellation);
            }
            if (view == View.UPGRADE) {
                renderUpgrade(graphics);
            } else if (tab == ATTRIBUTES_TAB) {
                renderSummary(graphics, false);
            } else if (isWeaponTab()) {
                renderWeapon(graphics);
            } else if (isArtifactTab()) {
                artifactPanel.render(graphics, mouseX, mouseY, partialTick, now, panelProgress(now, tabChangedAt));
                if (artifactPanel.choosing()) {
                    artifactPanel.renderDrawer(graphics, mouseX, mouseY, partialTick, now);
                }
            }
        }
        if (view == View.DETAILS) {
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 210);
            renderDetails(graphics, mouseX, mouseY);
            super.renderContents(graphics, mouseX, mouseY, partialTick);
            graphics.pose().popPose();
        } else {
            graphics.pose().pushPose();
            if (tab == TALENTS_TAB && character != null && !character.kit().talents().isEmpty()) {
                graphics.pose().translate(0, 0, 210);
                talents.render(graphics, mouseX, mouseY, now);
            }
            if (talents.confirming()) {
                super.renderContents(graphics, -1, -1, partialTick);
                graphics.pose().translate(0, 0, 24);
                talents.renderOverlay(graphics, mouseX, mouseY, now, partialTick);
            } else {
                super.renderContents(graphics, mouseX, mouseY, partialTick);
                talents.renderTooltip(graphics, mouseX, mouseY);
                if (tab == CONSTELLATION_TAB) stars.tips(graphics, mouseX, mouseY);
            }
            if (view == View.ATTRIBUTES && !choosingWeapon && !artifactPanel.choosing() && !talents.open() && !stars.hidesTabs()) {
                int step = Mth.clamp((height - HEADER - 14) / 6, 18, 26);
                int y = HEADER + 16 + Math.round(Mth.lerp(panelProgress(now, tabChangedAt), previousTab, tab) * step);
                graphics.fill(10, y + 3, 12, y + step - 5, tint());
            }
            graphics.pose().popPose();
            if (isArtifactTab()) {
                artifactPanel.renderTooltip(graphics, mouseX, mouseY, now);
            }
            if (view == View.UPGRADE && upgradeAnimation == null && shownProgress != null && shownProgress.canAscend()) {
                renderMaterials(graphics, mouseX, mouseY);
            }
            if (isWeaponTab()) {
                drawWeaponDrawer(graphics, mouseX, mouseY, partialTick, now);
            }
            if (isArtifactTab()) {
                artifactPanel.renderNotice(graphics, now);
            }
        }
    }

    private float weaponDrawerProgress(long now) {
        return Mth.lerp(panelProgress(now, weaponDrawerChangedAt), weaponDrawerFrom, choosingWeapon ? 1 : 0);
    }

    private void drawWeaponDrawer(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, long now) {
        var list = choosingWeapon ? weaponList : exitingWeaponList;
        float progress = weaponDrawerProgress(now);
        if (list == null || progress <= 0) {
            return;
        }
        int left = Math.round((weaponDrawerWidth + 6) * (progress - 1));
        int right = left + weaponDrawerWidth;
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 200);
        try {
            graphics.fill(left, HEADER, right, height, 0xFF242424);
            graphics.fill(left, HEADER + 1, right - 1, height - 1, 0xFFC6C6C6);
            graphics.fill(left, HEADER + 1, right - 1, HEADER + 2, 0xFFF3F3F3);
            graphics.fill(right - 2, HEADER + 2, right - 1, height - 1, 0xFF777777);
            graphics.fill(right, HEADER, right + 4, height, 0x40211E22);
            graphics.fill(right + 4, HEADER, right + 6, height, 0x20211E22);
            list.setLeftPos(left);
            list.render(graphics, progress == 1 ? mouseX : -1, progress == 1 ? mouseY : -1, partialTick);
        } finally {
            graphics.pose().popPose();
        }
    }

    private void drawBackdrop(GuiGraphics graphics, float constellation) {
        int color = tint();
        graphics.setColor(lightTint(color >> 16 & 255), lightTint(color >> 8 & 255), lightTint(color & 255), 1);
        float sourceY = (1F - constellation) * BACKGROUND_HALF_HEIGHT;
        graphics.blit(BACKGROUND, 0, 0, width, height, 0, sourceY,
                BACKGROUND_WIDTH, BACKGROUND_HALF_HEIGHT, BACKGROUND_WIDTH, BACKGROUND_HALF_HEIGHT * 2);
        graphics.setColor(1, 1, 1, 1);
    }

    private float lightTint(int channel) {
        return (0.46F + channel / 255F * 0.54F) * 1.08F;
    }

    private int tint() {
        return character == null ? 0xFFFFFFFF : character.color();
    }

    private void drawHeader(GuiGraphics graphics) {
        graphics.fill(0, 0, width, HEADER, 0xFF242424);
        graphics.drawString(font, view == View.UPGRADE ? text("upgrade") : title, 10, 13, PAPER);
        if (view == View.UPGRADE) {
            int x = width - 70;
            String balance = funds < 0 ? "—" : number(funds);
            graphics.drawString(font, balance, x - font.width(balance), 13, 0xFFFFDA89);
            int labelX = x - font.width(balance) - font.width(text("funds")) - 9;
            graphics.drawString(font, text("funds"), labelX, 13, PAPER);
            graphics.renderItem(GOLD, labelX - 20, 8);
        }
    }

    private int weaponPanelWidth() {
        return Mth.clamp(width * 34 / 100, 122, 210);
    }

    private int sharedModelLeft() {
        return Math.max(tabWidth + 12, Math.max(weaponDrawerWidth, ActionArtifactPanel.drawerWidth(width)) + 6);
    }

    private int sharedModelRight() {
        return width - weaponPanelWidth() - 16;
    }

    private float modelCenterX() {
        int left = sharedModelLeft();
        int available = sharedModelRight() - left;
        return left + available / 2F - Mth.clamp(available * 0.10F, 0, 26);
    }

    private ModelLayout modelLayout() {
        int left = view == View.UPGRADE ? 6 : choosingWeapon ? weaponDrawerWidth + 6
                : artifactPanel.choosing() ? ActionArtifactPanel.drawerWidth(width) + 6 : tabWidth + 12;
        int right = view == View.ATTRIBUTES && (tab == TALENTS_TAB || tab == PROFILE_TAB) ? width - 8 : panelX - 4;
        int contentHeight = height - HEADER;
        if (view != View.ATTRIBUTES) {
            int base = height - Math.max(13, contentHeight / 9);
            float scale = Math.max(12, Math.min((right - left) * 3 / 4, (contentHeight - 25) / 2));
            return new ModelLayout(left, right, (left + right) / 2F, base - scale * MODEL_PIVOT, scale);
        }
        float x = modelCenterX();
        float y = HEADER + contentHeight * 0.18F;
        float fullBody = Math.max(12, Math.min((height - y) / PREVIEW_FOCUS_HEIGHT,
                (sharedModelRight() - sharedModelLeft()) * 1.05F));
        float scale = switch (tab) {
            case ATTRIBUTES_TAB -> fullBody * 0.79F;
            case WEAPON_TAB -> fullBody * (choosingWeapon ? 1 : 0.92F);
            case ARTIFACT_TAB -> fullBody * (artifactPanel.choosing() ? 1.10F : 1);
            case PROFILE_TAB -> Math.max(fullBody * 1.25F, Math.min((y - HEADER - 7) / (1.9F - PREVIEW_FOCUS_HEIGHT),
                    Math.min(x - left, right - x) / 0.58F));
            default -> fullBody;
        };
        return new ModelLayout(left, right, x, y, scale);
    }

    private ModelLayout modelFrame(long now) {
        ModelLayout target = modelLayout();
        float slide = panelProgress(now, modelMovedAt);
        return modelFrom == null || slide >= 1 ? target : modelFrom.slideTo(target, slide);
    }

    void beginModelMove(long now) {
        modelFrom = modelFrame(now);
        modelMovedAt = now;
    }

    @Override
    public void resize(Minecraft minecraft, int width, int height) {
        modelFrom = null;
        tabChangedAt = -1;
        weaponDrawerChangedAt = -1;
        exitingWeaponList = null;
        artifactPanel.finishAnimation();
        super.resize(minecraft, width, height);
    }

    private boolean panelBusy(long now) {
        return stars.busy() || panelProgress(now, tabChangedAt) < 1 || panelProgress(now, weaponDrawerChangedAt) < 1
                || artifactPanel.animating(now);
    }

    static float panelProgress(long now, long startedAt) {
        float t = startedAt < 0 ? 1 : Mth.clamp((now - startedAt) / (float) PANEL_TRANSITION_MS, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private void drawModel(GuiGraphics graphics, long now, float constellation) {
        if (minecraft.level == null || minecraft.player == null) {
            return;
        }
        ModelLayout layout = modelFrame(now);
        ModelCamera framing = modelCamera(now);
        var model = previews.computeIfAbsent(character, key -> PartyPortrait.preview(minecraft, key));
        boolean showingWeapon = isWeaponTab();
        PartyPortrait.showWeapon(model, showingWeapon);
        var weapon = showingWeapon ? WeaponProgress.of(displayedWeapon()).definition() : null;
        model.setItemSlot(EquipmentSlot.MAINHAND, weapon == null ? ItemStack.EMPTY : WeaponPreview.heldItem(weapon));
        model.setYRot(180);
        model.yHeadRot = model.yHeadRotO = model.yBodyRot = model.yBodyRotO = 180;
        var camera = new Quaternionf().rotateX(framing.pitch * Mth.DEG_TO_RAD);
        var pose = new Quaternionf().rotateZ(Mth.PI).mul(camera).rotateY(framing.yaw * Mth.DEG_TO_RAD);
        float scale = layout.scale * framing.zoom;
        float torsoY = view == View.ATTRIBUTES ? layout.y + scale * (PREVIEW_FOCUS_HEIGHT - MODEL_PIVOT) : layout.y;
        torsoY += height * constellation;
        int nativeScale = Math.max(1, Math.round(scale));
        float scaleCorrection = scale / nativeScale;
        int left = Math.round(layout.left);
        graphics.enableScissor(left, HEADER, Math.max(left + 1, Math.round(layout.right)), height);
        try {
            // Zoom toward the face while continuing to orbit the torso on the attributes tab.
            var pivot = pose.transform(new Vector3f(0, MODEL_PIVOT, 0));
            graphics.pose().pushPose();
            try {
                graphics.pose().translate(layout.x - scale * pivot.x, torsoY - scale * pivot.y, scale * pivot.z);
                graphics.pose().scale(scaleCorrection, scaleCorrection, scaleCorrection);
                InventoryScreen.renderEntityInInventory(graphics, 0, 0, nativeScale, pose, camera, model);
            } finally {
                graphics.pose().popPose();
            }
            if (weapon != null && weapon.type() == WeaponDefinition.Type.CATALYST) {
                float lifted = PartyPortrait.weaponLift(model);
                int bookX = Math.round(layout.x - scale * 0.65F * Mth.cos(framing.yaw * Mth.DEG_TO_RAD));
                int bookY = Math.round(torsoY + scale * (MODEL_PIVOT - 0.95F - 0.59F * lifted));
                WeaponPreview.drawBook(graphics, bookX, bookY, scale * 0.58F);
            }
        } finally {
            graphics.disableScissor();
        }
    }

    private ModelCamera modelCamera(long now) {
        ModelCamera target = ModelCamera.DEFAULT;
        if (freeModelCamera()) {
            target = new ModelCamera(yaw, pitch, attributeZoom(now));
        } else if (view == View.ATTRIBUTES) {
            target = new ModelCamera(yaw, 0, 1);
        }
        float slide = panelProgress(now, tabChangedAt);
        return slide >= 1 ? target : cameraFrom.slideTo(target, slide);
    }

    private float attributeZoom(long now) {
        float t = Mth.clamp((now - zoomAt) / 200F, 0, 1);
        return Mth.lerp(t * t * (3 - 2 * t), zoomFrom, targetZoom);
    }

    private boolean isWeaponTab() {
        return view == View.ATTRIBUTES && tab == WEAPON_TAB;
    }

    private boolean isArtifactTab() {
        return view == View.ATTRIBUTES && tab == ARTIFACT_TAB;
    }

    private ItemStack equippedWeapon() {
        return party.configuration().weapons().weapon(character);
    }

    private ItemStack displayedWeapon() {
        return choosingWeapon && !previewWeapon.isEmpty() ? previewWeapon : equippedWeapon();
    }

    private void switchWeapon() {
        if (!choosingWeapon) {
            long now = Util.getMillis();
            beginModelMove(now);
            weaponDrawerFrom = 0;
            weaponDrawerChangedAt = now;
            choosingWeapon = true;
            weaponScroll = 0;
            rebuildWidgets();
        } else if (pendingWeaponSince < 0 && validWeaponPreview()) {
            pendingWeaponSince = Util.getMillis();
            weaponRequestId = PartyNetwork.weaponAction(character, PartyNetwork.WeaponAction.EQUIP,
                    previewWeaponSlot, 0, previewWeapon);
            updateWeaponControls();
        }
    }

    void receiveWeaponSwitch(int requestId, ItemStack result) {
        if (pendingWeaponSince < 0 || requestId != weaponRequestId) {
            return;
        }
        pendingWeaponSince = -1;
        if (!result.isEmpty()) {
            previewWeaponSlot = CharacterWeapons.EQUIPPED_SLOT;
            previewWeapon = ItemStack.EMPTY;
            weaponList.sync(previewWeaponSlot, equippedWeapon());
        }
        updateWeaponControls();
    }

    private void enhanceWeapon() {
        if (pendingWeaponSince >= 0 || !previewWeapon.isEmpty() && !validWeaponPreview()) {
            return;
        }
        if (weaponList != null) {
            weaponListScroll = weaponList.getScrollAmount();
        }
        ActionFullScreen.open(minecraft, new ActionWeaponScreen(this, party, character, previewWeaponSlot, displayedWeapon()));
    }

    void previewUpgraded(int slot, ItemStack oldWeapon, ItemStack upgraded) {
        if (choosingWeapon && previewWeaponSlot == slot && CharacterWeapons.matches(previewWeapon, oldWeapon)) {
            previewWeapon = upgraded;
        }
    }

    private void selectWeaponPreview(int slot, ItemStack stack) {
        ItemStack next = slot == CharacterWeapons.EQUIPPED_SLOT ? ItemStack.EMPTY : stack;
        if (previewWeaponSlot != slot || !next.isEmpty() && !CharacterWeapons.matches(previewWeapon, next)) {
            previewWeaponSlot = slot;
            previewWeapon = next;
            weaponScroll = 0;
            setPreviewPose(!next.isEmpty());
            updateWeaponControls();
        }
    }

    private void setPreviewPose(boolean animate) {
        if (character != null && minecraft.player != null && minecraft.level != null) {
            PartyPortrait.setWeaponPose(previews.computeIfAbsent(character, key -> PartyPortrait.preview(minecraft, key)), animate);
        }
    }

    private void closeWeaponSelection() {
        long now = Util.getMillis();
        float progress = weaponDrawerProgress(now);
        var oldList = weaponList;
        beginModelMove(now);
        resetWeaponSelection();
        exitingWeaponList = oldList;
        weaponDrawerFrom = progress;
        weaponDrawerChangedAt = now;
        setPreviewPose(false);
        rebuildWidgets();
    }

    private void resetWeaponSelection() {
        choosingWeapon = false;
        exitingWeaponList = null;
        weaponDrawerChangedAt = -1;
        previewWeaponSlot = CharacterWeapons.EQUIPPED_SLOT;
        previewWeapon = ItemStack.EMPTY;
        pendingWeaponSince = -1;
        weaponListScroll = 0;
        weaponScroll = 0;
    }

    private boolean validWeaponPreview() {
        return previewWeaponSlot != CharacterWeapons.EQUIPPED_SLOT && minecraft.player != null
                && CharacterWeapons.matches(minecraft.player.getInventory().getItem(previewWeaponSlot), previewWeapon);
    }

    private void tickWeaponSelection(long now) {
        if (weaponList == null || minecraft.player == null) {
            return;
        }
        if (pendingWeaponSince >= 0 && now - pendingWeaponSince >= BALANCE_TIMEOUT) {
            pendingWeaponSince = -1;
        }
        if (pendingWeaponSince < 0 && !previewWeapon.isEmpty() && !validWeaponPreview()) {
            previewWeaponSlot = CharacterWeapons.EQUIPPED_SLOT;
            previewWeapon = ItemStack.EMPTY;
            weaponScroll = 0;
            setPreviewPose(false);
        }
        weaponList.sync(previewWeaponSlot, equippedWeapon());
        updateWeaponControls();
    }

    private void updateWeaponControls() {
        if (switchWeapon != null) {
            boolean waiting = pendingWeaponSince >= 0;
            boolean valid = validWeaponPreview();
            switchWeapon.active = !waiting && (!choosingWeapon || valid);
            enhanceWeapon.active = !waiting && (previewWeapon.isEmpty() || valid);
        }
    }

    private void renderWeapon(GuiGraphics graphics) {
        ItemStack stack = displayedWeapon();
        var progress = WeaponProgress.of(stack);
        int contentWidth = panelWidth - 9;
        int top = HEADER + 8;
        int bottom = height - 31;
        var item = (WeaponItem) stack.getItem();
        int right = panelX + contentWidth;
        Component name = WeaponPreview.name(stack, progress.definition().rarity());
        for (var line : font.split(name, contentWidth).stream().limit(2).toList()) {
            graphics.drawString(font, line, panelX, top, INK, false);
            top += 12;
        }
        if (!choosingWeapon) {
            graphics.drawString(font, ActionWeaponScreen.typeName(progress.definition().type()), panelX, top, INK, false);
            top += 12;
        }
        graphics.drawString(font, text("level", progress.level(), progress.cap()), panelX, top, INK, false);
        alignRight(graphics, Component.literal("★".repeat(progress.definition().rarity())).withStyle(ChatFormatting.GOLD),
                right, top, INK);
        top += 12;
        if (progress.ascension() > 0) {
            graphics.drawString(font, Component.literal("✦".repeat(progress.ascension())).withStyle(ChatFormatting.DARK_PURPLE),
                    panelX, top, INK, false);
            top += 12;
        }
        graphics.fill(panelX, top, right, top + 1, 0x50362926);
        top += 6;
        drawWeaponStat(graphics, ActionWeaponScreen.text("base_attack"), Integer.toString(progress.attack()), right, top);
        top += 13;
        var secondary = progress.definition().secondary();
        if (secondary != null) {
            drawWeaponStat(graphics, Component.translatable("tooltip.giaction.weapon.stat." + secondary.stat()),
                    secondary.displayAt(progress.level()), right, top);
            top += 13;
        }
        top += 5;
        if (top >= bottom) {
            weaponScrollMax = weaponScroll = 0;
            return;
        }
        String skill = item.skill(stack);
        String story = item.story(stack);
        List<FormattedCharSequence> skillLines = skill.isBlank() ? List.of() : font.split(Component.literal(skill), contentWidth);
        List<FormattedCharSequence> storyLines = story.isBlank() ? List.of()
                : font.split(Component.literal(story), (int) (contentWidth / STORY_SCALE));
        int gap = skillLines.isEmpty() || storyLines.isEmpty() ? 0 : 12;
        int storyStep = 10;
        weaponScrollMax = Math.max(0, skillLines.size() * 12 + gap + storyLines.size() * storyStep - (bottom - top));
        weaponScroll = Mth.clamp(weaponScroll, 0, weaponScrollMax);
        int y = top - weaponScroll;
        graphics.enableScissor(panelX, top, panelX + panelWidth, bottom);
        try {
            for (var line : skillLines) {
                if (y + 10 > top && y < bottom) {
                    graphics.drawString(font, line, panelX, y, INK, false);
                }
                y += 12;
            }
            y += gap;
            for (var line : storyLines) {
                if (y + storyStep > top && y < bottom) {
                    graphics.pose().pushPose();
                    graphics.pose().translate(panelX, y, 0);
                    graphics.pose().scale(STORY_SCALE, STORY_SCALE, 1);
                    graphics.drawString(font, line, 0, 0, WEAPON_STORY, false);
                    graphics.pose().popPose();
                }
                y += storyStep;
            }
        } finally {
            graphics.disableScissor();
        }
        if (weaponScrollMax > 0) {
            int length = bottom - top;
            int thumb = Math.max(8, length * length / (length + weaponScrollMax));
            int slider = top + (length - thumb) * weaponScroll / weaponScrollMax;
            int x = panelX + panelWidth - 4;
            graphics.fill(x, top, x + 4, bottom, 0x70372F43);
            graphics.fill(x, slider, x + 4, slider + thumb, 0xFFE9D7F2);
        }
    }

    private void drawWeaponStat(GuiGraphics graphics, Component label, String amount, int right, int y) {
        Component value = Component.literal(amount).withStyle(ChatFormatting.BOLD);
        graphics.drawString(font, fit(label, right - panelX - font.width(value) - 6), panelX, y, INK, false);
        alignRight(graphics, value, right, y, INK);
    }

    private int detailsButtonY() {
        return HEADER + 41 + statStep * 4;
    }

    private void renderSummary(GuiGraphics graphics, boolean upgrading) {
        var p = progress();
        if (p == null) {
            return;
        }
        long now = Util.getMillis();
        var animation = upgrading ? upgradeAnimation : null;
        var frame = animation == null ? null : animation.frame(now);
        if (frame != null) {
            p = frame.current();
        }
        int top = HEADER + (upgrading && height < 213 ? 1 : 7);
        var name = PartyPortrait.name(character).copy().withStyle(ChatFormatting.BOLD);
        int nameWidth = panelWidth;
        if (p.maxed() || p.canAscend()) {
            var status = fit(Component.literal("MAX"), panelWidth - Math.min(font.width(name), panelWidth * 2 / 3) - 8);
            alignRight(graphics, status, panelX + panelWidth, top, INK);
            nameWidth -= font.width(status) + 5;
        }
        PartyPortrait.drawName(graphics, font, name, panelX, top, nameWidth, INK, false, false);
        Component level = text("level", p.level(), p.cap());
        int levelY = top + 14;
        int levelWidth = font.width(level);
        graphics.drawString(font, level, panelX, levelY - (upgrading ? bounceHeight(now) : 0), INK, false);
        if (upgrading && frame == null && previewLevels > 0) {
            String addedLevels = "+" + previewLevels;
            int x = panelX + levelWidth + 5;
            graphics.pose().pushPose();
            graphics.pose().translate(x, levelY + 1, 0);
            graphics.pose().scale(0.8F, 0.8F, 1);
            drawPreviewText(graphics, addedLevels, 0, 0, LEVEL_PREVIEW);
            graphics.pose().popPose();
            levelWidth += 5 + Mth.ceil(font.width(addedLevels) * 0.8F);
        }
        int capacity = p.barCapacity();
        double earned = frame != null ? frame.earned() : p.canGainExperience() ? p.experience() : capacity;
        double planned = frame != null ? frame.preview() : earned + (upgrading ? requestedPoints() : 0);
        Component xp = capacity == 0 ? Component.literal("0 / 0")
                : Component.literal(number((long) earned) + " / " + number(capacity));
        alignRight(graphics, fit(xp, panelWidth - levelWidth - 6), panelX + panelWidth, levelY, INK);
        drawExperienceBar(graphics, top + 26, earned, planned, capacity);
        CharacterProgress projected = upgrading ? projectedStats() : null;
        float slide = upgrading ? statSlide(now) : 0;
        var stats = party.configuration().stats(character);
        int weaponAttack = stats.weaponAttack();
        drawStat(graphics, 0, upgrading ? "base_hp" : "hp",
                upgrading ? displayHealth(p) : (int) Math.round(stats.total(ArtifactStat.HP)),
                projected == null ? null : displayHealth(projected), slide);
        drawStat(graphics, 1, "attack", upgrading ? p.attributes(character).armedAttack(weaponAttack) : (int) Math.round(stats.total(ArtifactStat.ATK)),
                projected == null ? null : projected.attributes(character).armedAttack(weaponAttack), slide);
        drawStat(graphics, 2, upgrading ? "base_defense" : "defense",
                upgrading ? p.attributes(character).defense() : (int) Math.round(stats.total(ArtifactStat.DEF)),
                projected == null ? null : projected.attributes(character).defense(), slide);
        if (!upgrading) {
            drawStat(graphics, 3, "mastery", (int) Math.round(stats.total(ArtifactStat.ELEMENTAL_MASTERY)), null, 0);
            if (view == View.ATTRIBUTES) {
                var lines = font.split(text("bio." + character.name().toLowerCase(Locale.ROOT)), panelWidth);
                int y = detailsButtonY() + 22;
                for (var line : lines) {
                    if (y + 9 > height - 27) {
                        break;
                    }
                    graphics.drawString(font, line, panelX, y, INK, false);
                    y += 10;
                }
            }
        }
    }

    private int bounceHeight(long now) {
        if (now < bounceAt || now >= bounceUntil) {
            return 0;
        }
        double time = (now - bounceAt) % LEVEL_BOUNCE_MS / (double) LEVEL_BOUNCE_MS;
        return (int) Math.round(Math.sin(time * Math.PI) * 4);
    }

    private void drawExperienceBar(GuiGraphics graphics, int y, double earned, double planned, int capacity) {
        int earnedWidth = experienceWidth(earned, capacity);
        int plannedWidth = experienceWidth(planned, capacity);
        graphics.fill(panelX, y, panelX + panelWidth, y + 3, XP_TRACK);
        if (plannedWidth > earnedWidth) {
            graphics.fill(panelX + earnedWidth, y, panelX + plannedWidth, y + 3, XP_PREVIEW);
        }
        if (earnedWidth > 0) {
            graphics.fill(panelX, y, panelX + earnedWidth, y + 3, XP_EARNED);
        }
    }

    private int experienceWidth(double points, int capacity) {
        return capacity == 0 ? 0 : Mth.floor(Mth.clamp(points / capacity, 0, 1) * panelWidth);
    }

    private int displayHealth(CharacterProgress progress) {
        return progress.attributes(character).hp();
    }

    private void drawStat(GuiGraphics graphics, int index, String key, int value, Integer preview, float slide) {
        int gap = view == View.UPGRADE ? Mth.clamp((height - 154) / 3, 10, statStep) : statStep;
        int y = HEADER + (view == View.UPGRADE && height < 213 ? 32 : 42) + gap * index;
        if (index % 2 == 0) {
            graphics.fill(panelX, y - 2, panelX + panelWidth, y + gap - 2, 0x18332140);
        }
        int right = panelX + panelWidth - 4;
        String oldValue = number(value);
        String newValue = preview == null ? "" : number(preview);
        int oldRight = right - Math.round(statPreviewWidth * slide);
        int labelWidth = oldRight - panelX - font.width(oldValue) - 9;
        graphics.drawString(font, fit(text(key), labelWidth), panelX + 3, y, INK, false);
        graphics.drawString(font, oldValue, oldRight - font.width(oldValue), y, INK, false);
        if (preview == null || slide == 0) {
            return;
        }
        int newLeft = right - font.width(newValue);
        if (newLeft - oldRight >= 12) {
            int arrowX = oldRight + (newLeft - oldRight - 7) / 2;
            graphics.fill(arrowX, y + 4, arrowX + 7, y + 5, INK);
            graphics.fill(arrowX + 4, y + 2, arrowX + 5, y + 3, INK);
            graphics.fill(arrowX + 5, y + 3, arrowX + 6, y + 4, INK);
            graphics.fill(arrowX + 5, y + 5, arrowX + 6, y + 6, INK);
            graphics.fill(arrowX + 4, y + 6, arrowX + 5, y + 7, INK);
            drawPreviewText(graphics, newValue, newLeft, y, STAT_PREVIEW);
        }
    }

    private void drawPreviewText(GuiGraphics graphics, String value, int x, int y, int color) {
        graphics.drawString(font, value, x + 1, y + 1, INK, false);
        graphics.drawString(font, value, x, y, color, false);
    }

    private void alignRight(GuiGraphics graphics, Component content, int right, int y, int color) {
        graphics.drawString(font, content, right - font.width(content), y, color, false);
    }

    private Component fit(Component label, int available) {
        return font.width(label) <= available ? label
                : Component.literal(font.plainSubstrByWidth(label.getString(), Math.max(0, available - font.width("…"))) + "…");
    }

    private void renderUpgrade(GuiGraphics graphics) {
        renderSummary(graphics, true);
        if (shownProgress.canGainExperience()) {
            int y = height - 80;
            graphics.drawString(font, text("experience"), panelX, y, INK, false);
            alignRight(graphics, Component.literal(number(availableExperience())), panelX + panelWidth, y, INK);
            graphics.drawString(font, "×1k", plus.getX() + plus.getWidth() + 3, height - 63, INK, false);
            graphics.renderItem(GOLD, panelX, height - 47);
            graphics.drawString(font, text("funds"), panelX + 19, height - 43, INK, false);
            int color = funds >= 0 && fundsCost() > funds ? BAD : INK;
            alignRight(graphics, Component.literal(number(fundsCost())), panelX + panelWidth, height - 43, color);
        }
    }

    private void renderMaterials(GuiGraphics graphics, int mouseX, int mouseY) {
        var costs = CharacterMaterials.costs(shownProgress);
        int square = Math.min(32, panelWidth / 4 - 2);
        int x = panelX;
        int y = height - 64;
        graphics.drawString(font, text("materials"), panelX, y - 11, INK, false);
        for (var cost : costs) {
            int have = shownProgress.stellaCost() > 0 ? party.configuration().levels().masterless()
                    : cost.owned(minecraft.player.getInventory());
            int color = have >= cost.amount() ? PAPER : 0xFFFF9290;
            graphics.fill(x, y, x + square, y + 31, 0xE542374D);
            graphics.renderItem(new ItemStack(cost.item()), x + (square - 16) / 2, y + 2);
            graphics.drawCenteredString(font, have + "/" + cost.amount(), x + square / 2, y + 21, color);
            if (mouseX >= x && mouseX < x + square && mouseY >= y && mouseY < y + 31) {
                graphics.renderTooltip(font, new ItemStack(cost.item()), mouseX, mouseY);
            }
            x += square + 2;
        }
    }

    private void renderDetails(GuiGraphics graphics, int mouseX, int mouseY) {
        var rows = detailRows();
        graphics.fill(0, 0, width, height, 0xDE0E0E0E);
        graphics.drawString(font, text("details"), detailsX, 13, PAPER);
        int x = detailsX;
        int right = x + detailsWidth - 10;
        int visible = detailsBottom - detailsTop;
        double max = Math.max(0, rows.size() * detailsRow - visible);
        detailScroll = Mth.clamp(detailScroll, 0, max);
        Component tooltip = null;
        graphics.enableScissor(x, detailsTop, right, detailsBottom);
        try {
            for (int i = (int) (detailScroll / detailsRow); i < rows.size(); i++) {
                int y = detailsTop + i * detailsRow - (int) detailScroll;
                if (y >= detailsBottom) {
                    break;
                }
                Detail entry = rows.get(i);
                int ty = y + (detailsRow - 8) / 2;
                if (entry.value == null) {
                    graphics.drawString(font, entry.name, x + 4, ty, 0xFFCFCFCF);
                    continue;
                }
                graphics.fill(x, y, right, y + detailsRow - 1, (i % 2 == 0 ? 0x3B6A6A6A : 0x266A6A6A));
                graphics.drawString(font, entry.name, x + 5, ty, PAPER);
                alignRight(graphics, entry.value, right - 73, ty, PAPER);
                if (entry.bonus != null) {
                    graphics.drawString(font, "+" + number(entry.bonus), right - 66, ty, 0xFFA9E6A0);
                }
                if (entry.info) {
                    int bx = right - 19;
                    boolean over = mouseX >= bx && mouseX < right - 3
                            && mouseY >= Math.max(y + 1, detailsTop) && mouseY < Math.min(y + detailsRow - 1, detailsBottom);
                    var help = Button.builder(Component.literal("?"), ignored -> {}).bounds(bx, y + 1, 16, detailsRow - 2).build();
                    help.render(graphics, mouseX, mouseY, 0);
                    if (over) {
                        tooltip = entry.name.equals(text("mastery")) ? Component.literal("---")
                                : entry.name.equals(text("recharge")) ? text("recharge_info") : text("cooldown_info");
                    }
                }
            }
        } finally {
            graphics.disableScissor();
        }
        graphics.fill(right + 3, detailsTop, right + 9, detailsBottom, 0xFF2A2A2A);
        int thumb = max <= 0 ? visible : Math.max(10, visible * visible / (rows.size() * detailsRow));
        int sliderTop = detailsTop + (max <= 0 ? 0 : (int) (detailScroll / max * (visible - thumb)));
        graphics.fill(right + 3, sliderTop, right + 9, sliderTop + thumb, 0xFFB0B0B0);
        if (tooltip != null) {
            setTooltipForNextRenderPass(Tooltip.create(tooltip).toCharSequence(minecraft));
        }
    }

    private List<Detail> detailRows() {
        CharacterProgress p = progress();
        if (p == null) {
            return List.of();
        }
        var stats = party.configuration().stats(character);
        var rows = new ArrayList<Detail>(30);
        rows.add(new Detail(text("base"), null, null, false));
        rows.add(new Detail(text("hp"), Component.literal(number(Math.round(stats.base(ArtifactStat.HP)))),
                Math.round(stats.bonus(ArtifactStat.HP)), false));
        rows.add(new Detail(text("attack"), Component.literal(number(Math.round(stats.base(ArtifactStat.ATK)))),
                Math.round(stats.bonus(ArtifactStat.ATK)), false));
        rows.add(new Detail(text("defense"), Component.literal(number(Math.round(stats.base(ArtifactStat.DEF)))),
                Math.round(stats.bonus(ArtifactStat.DEF)), false));
        rows.add(new Detail(text("mastery"), Component.literal(number(Math.round(stats.total(ArtifactStat.ELEMENTAL_MASTERY)))),
                null, true));
        rows.add(new Detail(text("advanced"), null, null, false));
        rows.add(new Detail(text("recharge"), percent(ArtifactStat.ENERGY_RECHARGE, stats.total(ArtifactStat.ENERGY_RECHARGE)),
                null, true));
        rows.add(new Detail(text("crit_rate"), percent(ArtifactStat.CRIT_RATE, stats.total(ArtifactStat.CRIT_RATE)),
                null, false));
        rows.add(new Detail(text("crit_damage"), percent(ArtifactStat.CRIT_DMG, stats.total(ArtifactStat.CRIT_DMG)),
                null, false));
        rows.add(new Detail(text("healing"), percent(ArtifactStat.HEALING, stats.total(ArtifactStat.HEALING)), null, false));
        rows.add(new Detail(text("cooldown"), Component.literal("0%"), null, true));
        rows.add(new Detail(text("shield"), Component.literal("0%"), null, false));
        for (String type : List.of("damage", "resistance")) {
            rows.add(new Detail(text(type), null, null, false));
            for (String element : ELEMENTS) {
                var stat = ArtifactStat.valueOf(element.toUpperCase(Locale.ROOT));
                Component value = type.equals("damage") ? percent(stat, stats.total(stat))
                        : Component.literal(giaction.element.Element.of(character).wave() && character.id().equals(element) ? "20%" : "0%");
                rows.add(new Detail(text(type + "_element", text("element." + element)), value, null, false));
            }
        }
        return rows;
    }

    private static Component percent(ArtifactStat stat, double value) {
        return Component.literal(value == Math.rint(value) ? Math.round(value) + "%" : stat.display(value));
    }

    private int availableExperience() {
        int local = VanillaExperience.available(minecraft.player);
        return local == lastLocalExperience && funds >= 0 ? receivedExperience : local;
    }

    void receiveBalance(int currentFunds, int experience) {
        talents.receiveBalance(currentFunds);
        funds = currentFunds;
        receivedExperience = experience;
        lastLocalExperience = VanillaExperience.available(minecraft.player);
        UpgradeRequest request = upgradeRequest;
        upgradeRequest = null;
        pendingSince = -1;
        if (request != null && view == View.UPGRADE && request.character() == character
                && request.expected().equals(progress())) {
            upgradeAnimation = new CharacterUpgradeAnimation(request.before(), request.points(), Util.getMillis());
            previewLevels = 0;
            bounceAt = bounceUntil = -1;
        }
        updateUpgradeButton();
    }

    private void request(PartyCharacter chosen, int units) {
        pendingSince = Util.getMillis();
        PartyNetwork.characterAction(chosen, units);
    }

    private void submit() {
        if (confirm != null && confirm.active && shownProgress != null) {
            normalizeAmount();
            int units = shownProgress.canAscend() ? -1 : (int) units();
            if (units > 0) {
                long points = requestedPoints();
                upgradeRequest = new UpgradeRequest(character, shownProgress, shownProgress.gain(points), points);
            }
            request(character, units);
            updateUpgradeButton();
        }
    }

    private void updateUpgradeButton() {
        if (confirm == null || minecraft.player == null || shownProgress == null) {
            return;
        }
        boolean waiting = pendingSince >= 0 || funds < 0 || upgradeAnimation != null;
        Component reason = null;
        boolean valid = false;
        if (shownProgress.canAscend()) {
            valid = shownProgress.stellaCost() > 0
                    ? party.configuration().levels().masterless() >= shownProgress.stellaCost()
                    : CharacterMaterials.costs(shownProgress).stream()
                    .allMatch(cost -> cost.owned(minecraft.player.getInventory()) >= cost.amount());
        } else if (amount != null) {
            boolean lacksXp = upgradeAnimation == null && requestedPoints() > availableExperience();
            if (lacksXp) {
                reason = text("not_enough_xp");
            } else if (upgradeAnimation == null && funds >= 0 && fundsCost() > funds) {
                reason = text("not_enough_funds");
            }
            amount.setTextColor(lacksXp ? 0xFFFF918C : 0xFFECE7F4);
            amount.setEditable(!waiting);
            minus.active = !waiting && units() > 0;
            plus.active = !waiting && units() < 9_999_999_999L;
            autofill.active = !waiting && availableExperience() >= CharacterProgress.UNIT;
            valid = units() > 0 && reason == null;
        }
        confirm.active = valid && !waiting;
        confirm.setTooltip(reason == null ? null : Tooltip.create(reason));
        updatePreview(Util.getMillis());
    }

    private CharacterProgress projectedStats() {
        CharacterProgress now = progress();
        if (now == null || view != View.UPGRADE) {
            return null;
        }
        if (upgradeAnimation != null) {
            return now.level() > upgradeAnimation.start().level() ? now : null;
        }
        if (now.canAscend()) {
            return now.ascend();
        }
        if (requestedPoints() == 0 || requestedPoints() > availableExperience()
                || funds < 0 || fundsCost() > funds) {
            return null;
        }
        CharacterProgress projected = now.gain(requestedPoints());
        return projected.level() > now.level() ? projected : null;
    }

    private void updatePreview(long now) {
        CharacterProgress projected = projectedStats();
        boolean open = projected != null;
        if (open != statSlideOpen) {
            statSlideFrom = statSlide(now);
            statSlideAt = now;
            statSlideOpen = open;
        }
        if (open) {
            statPreviewWidth = font.width(number(displayHealth(projected))) + 21;
        }
        int levels = open && upgradeAnimation == null ? projected.level() - progress().level() : 0;
        if (levels > previewLevels) {
            if (now >= bounceUntil) {
                bounceAt = bounceUntil = now;
            }
            bounceUntil += (levels - previewLevels) * LEVEL_BOUNCE_MS;
        } else if (levels == 0) {
            bounceAt = bounceUntil = -1;
        }
        previewLevels = levels;
    }

    private float statSlide(long now) {
        float t = Mth.clamp((now - statSlideAt) / (float) STAT_SLIDE_MS, 0, 1);
        return Mth.lerp(t * t * (3 - 2 * t), statSlideFrom, statSlideOpen ? 1 : 0);
    }

    private long requestedPoints() {
        return units() * CharacterProgress.UNIT;
    }

    private long units() {
        return amount == null || amount.getValue().isEmpty() ? 0 : Long.parseLong(amount.getValue());
    }

    private long fundsCost() {
        return units() * CharacterProgress.FUNDS_PER_UNIT;
    }

    private String normalizedAmount() {
        return Long.toString(units());
    }

    private void normalizeAmount() {
        if (amount != null) {
            amount.setValue(normalizedAmount());
        }
    }

    private void changeAmount(int delta) {
        amount.setValue(Long.toString(Math.max(0, units() + delta)));
    }

    private void autoFill() {
        amount.setValue(Integer.toString(Math.min(shownProgress.unitsToCap(),
                availableExperience() / CharacterProgress.UNIT)));
    }

    @Override
    boolean handleMouseClick(double x, double y, int button) {
        if (stars.busy() || (panelBusy(Util.getMillis()) && y >= HEADER)) {
            return true;
        }
        if (amount != null && !amount.isMouseOver(x, y)) {
            normalizeAmount();
            amount.setFocused(false);
        }
        if (view == View.DETAILS && x >= detailsX + detailsWidth - 8 && y >= detailsTop
                && y < detailsBottom && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            scrollTo(y);
            dragging = true;
            return true;
        }
        if (super.handleMouseClick(x, y, button)) {
            return true;
        }
        if (tab == CONSTELLATION_TAB && character != null && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return stars.click(x, y);
        }
        if (talents.open()) {
            dragging = !talents.confirming() && button == GLFW.GLFW_MOUSE_BUTTON_LEFT && talents.inText(x, y);
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && y >= HEADER && x < panelX
                && (choosingWeapon && x >= weaponDrawerWidth + 4
                || artifactPanel.choosing() && x >= ActionArtifactPanel.drawerWidth(width) + 4)) {
            onClose();
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && y >= HEADER && canDragModel(x, y)) {
            dragging = true;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (dragging) {
            if (talents.open()) {
                talents.scroll(-dy);
            } else if (view == View.DETAILS) {
                scrollTo(y);
            } else if (freeModelCamera()) {
                yaw = Mth.wrapDegrees(yaw + (float) dx * 1.6F);
                pitch = Mth.clamp(pitch - (float) dy * 1.3F, -70, 70);
            } else if (axisModelCamera()) {
                yaw = Mth.wrapDegrees(yaw + (float) dx * 1.6F);
            }
            return true;
        }
        return super.mouseDragged(x, y, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        boolean consumed = dragging;
        dragging = false;
        return super.mouseReleased(x, y, button) || consumed;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double delta) {
        if (panelBusy(Util.getMillis())) {
            return true;
        }
        if (stars.open()) {
            stars.scroll(delta);
            return true;
        }
        if (talents.open()) {
            if (talents.inText(x, y)) {
                talents.scroll(-delta * 18);
            }
            return true;
        }
        if (isArtifactTab() && artifactPanel.scroll(x, y, delta)) {
            return true;
        }
        if (isWeaponTab() && x >= panelX && y >= HEADER && y < height - 29) {
            weaponScroll = Mth.clamp(weaponScroll - (int) Math.round(delta * 18), 0, weaponScrollMax);
            return true;
        }
        if (view == View.DETAILS) {
            detailScroll = Mth.clamp(detailScroll - delta * detailsRow * 2,
                    0, Math.max(0, detailRows().size() * detailsRow - (detailsBottom - detailsTop)));
            return true;
        }
        if (freeModelCamera()) {
            long now = Util.getMillis();
            zoomFrom = attributeZoom(now);
            targetZoom = Mth.clamp(targetZoom + (float) delta * 0.12F, 0.65F, 1.85F);
            zoomAt = now;
            return true;
        }
        return super.mouseScrolled(x, y, delta);
    }

    private boolean canDragModel(double x, double y) {
        if (freeModelCamera()) {
            return x > tabWidth + 10 && (x < panelX || y < height - 26);
        }
        if (axisModelCamera()) {
            ModelLayout layout = modelLayout();
            return x >= layout.left && x < layout.right;
        }
        return false;
    }

    private boolean freeModelCamera() {
        return view == View.ATTRIBUTES && tab == ATTRIBUTES_TAB && character != null;
    }

    private boolean axisModelCamera() {
        return view == View.ATTRIBUTES && character != null && !choosingWeapon
                && (tab == WEAPON_TAB || tab == TALENTS_TAB || tab == PROFILE_TAB);
    }

    private void scrollTo(double y) {
        int viewport = detailsBottom - detailsTop;
        detailScroll = Mth.clamp((y - detailsTop) / viewport, 0, 1)
                * Math.max(0, detailRows().size() * detailsRow - viewport);
    }

    @Override
    boolean handleKeyPress(int key, int scanCode, int modifiers) {
        if (stars.busy()) return true;
        if (stars.open() && (key == GLFW.GLFW_KEY_W || key == GLFW.GLFW_KEY_S)) {
            stars.cycle(key == GLFW.GLFW_KEY_W ? -1 : 1);
            return true;
        }
        if (stars.open() || talents.open()) {
            return super.handleKeyPress(key, scanCode, modifiers);
        }
        if (view == View.ATTRIBUTES) {
            if (key != GLFW.GLFW_KEY_ESCAPE && panelBusy(Util.getMillis())) {
                return true;
            }
            if (artifactPanel.choosing() && (key == GLFW.GLFW_KEY_Q || key == GLFW.GLFW_KEY_E)) {
                artifactPanel.cycleSlot(key == GLFW.GLFW_KEY_Q ? -1 : 1);
                return true;
            }
            switch (key) {
                case GLFW.GLFW_KEY_Q -> cycle(-1);
                case GLFW.GLFW_KEY_E -> cycle(1);
                case GLFW.GLFW_KEY_W -> selectTab(tab - 1);
                case GLFW.GLFW_KEY_S -> selectTab(tab + 1);
                default -> { return super.handleKeyPress(key, scanCode, modifiers); }
            }
            return true;
        }
        if (view == View.DETAILS && (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN)) {
            return mouseScrolled(0, 0, key == GLFW.GLFW_KEY_UP ? 1 : -1);
        }
        boolean focused = amount != null && amount.isFocused();
        boolean handled = super.handleKeyPress(key, scanCode, modifiers);
        if (focused && !amount.isFocused()) {
            normalizeAmount();
        }
        return handled;
    }

    private static Component text(String key, Object... arguments) {
        return Component.translatable(PREFIX + key, arguments);
    }

    private record ModelLayout(float left, float right, float x, float y, float scale) {
        ModelLayout slideTo(ModelLayout target, float slide) {
            return new ModelLayout(Mth.lerp(slide, left, target.left), Mth.lerp(slide, right, target.right),
                    target.x, target.y, Mth.lerp(slide, scale, target.scale));
        }
    }

    private record ModelCamera(float yaw, float pitch, float zoom) {
        private static final ModelCamera DEFAULT = new ModelCamera(0, 0, 1);

        ModelCamera slideTo(ModelCamera target, float slide) {
            return new ModelCamera(Mth.rotLerp(slide, yaw, target.yaw), Mth.lerp(slide, pitch, target.pitch),
                    Mth.lerp(slide, zoom, target.zoom));
        }
    }

    private String number(long value) {
        return NumberFormat.getIntegerInstance(Locale.forLanguageTag(
                minecraft.options.languageCode.replace('_', '-'))).format(value);
    }

    private final class Portrait extends Button {
        private final PartyCharacter shown;

        Portrait(PartyCharacter shown, int x, int y, int size) {
            super(x, y, size, 24, Component.empty(), button -> selectCharacter(shown), DEFAULT_NARRATION);
            this.shown = shown;
            setTooltip(Tooltip.create(PartyPortrait.name(shown)));
        }

        @Override
        public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            super.renderWidget(graphics, mouseX, mouseY, partialTick);
            int size = Math.min(17, getWidth() - 4);
            PartyPortrait.drawSide(graphics, minecraft, shown, getX() + (getWidth() - size) / 2,
                    getY() + (getHeight() - size) / 2, size);
            if (shown == character) {
                graphics.fill(getX() + 2, getY() + getHeight() - 4, getX() + getWidth() - 2,
                        getY() + getHeight() - 2, shown.color());
            }
        }
    }

    private enum View { ATTRIBUTES, DETAILS, UPGRADE }
    private record Detail(Component name, Component value, Long bonus, boolean info) {}
    private record UpgradeRequest(PartyCharacter character, CharacterProgress before, CharacterProgress expected, long points) {}
}
