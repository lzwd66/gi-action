package giaction.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import giaction.artifact.ArtifactData;
import giaction.artifact.ArtifactItem;
import giaction.artifact.ArtifactSlot;
import giaction.artifact.ArtifactStat;
import giaction.party.CharacterArtifacts;
import giaction.party.PartyCharacter;
import giaction.party.PartyNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;

final class ActionArtifactPanel {
    private static final ArtifactSlot[] SLOTS = ArtifactSlot.values();
    private static final int INK = 0xFF302622;
    private static final int WHITE = 0xFFF3EAF4;
    private static final int SUBTLE = 0xFFCBBFD3;
    private static final int GREEN = 0xFFABDD8A;
    private static final int GRAY = 0xFFA8A2AE;
    private static final long REQUEST_TIMEOUT = 2500;
    private static final long NOTICE_OPEN_MS = 260;
    private static final long NOTICE_HOLD_MS = 2000;
    private static final long NOTICE_TEXT_FADE_MS = 160;
    private static final long NOTICE_SPLIT_MS = 340;
    private final ActionCharacterScreen screen;
    private final ActionParty party;
    private final Minecraft minecraft = Minecraft.getInstance();
    private final EnumMap<ArtifactSlot, InventoryEntry> removedArtifacts = new EnumMap<>(ArtifactSlot.class);
    private ArtifactSlot slot;
    private InventoryEntry preview;
    private PartyCharacter character;
    private List<InventoryEntry> entries = List.of();
    private InventoryGrid grid;
    private Button action;
    private Tile equippedTile;
    private List<Button> slotButtons = List.of();
    private int detailScroll;
    private int detailScrollMax;
    private int requestId;
    private long pendingAt = -1;
    private long inventoryNoticeAt = -1;
    private int top;
    private int panelX;
    private int panelWidth;
    private int tabWidth;
    private int drawer;
    private double gridScroll;
    private OrbMotion motion;
    private boolean closeQueued;
    private float opacity = 1;
    private int offset;

    ActionArtifactPanel(ActionCharacterScreen screen, ActionParty party) {
        this.screen = screen;
        this.party = party;
    }

    boolean choosing() {
        return slot != null;
    }

    boolean animating(long now) {
        return motionProgress(now) < 1;
    }

    private float motionProgress(long now) {
        return motion == null ? 1 : ActionCharacterScreen.panelProgress(now, motion.startedAt());
    }

    void finishAnimation() {
        motion = null;
    }

    static int drawerWidth(int width) {
        return Mth.clamp(width * 32 / 100, 96, 218);
    }

    void init(PartyCharacter selected, int top, int panelX, int panelWidth, int tabWidth) {
        character = selected;
        this.top = top;
        this.panelX = panelX;
        this.panelWidth = panelWidth;
        this.tabWidth = tabWidth;
        drawer = drawerWidth(screen.width);
        if (choosing()) {
            initChooser();
            return;
        }
        for (ArtifactSlot type : SLOTS) {
            OrbLayout orb = overviewOrb(type, tabWidth);
            int diameter = Math.round(orb.diameter());
            screen.artifactWidget(Button.builder(slotName(type), ignored -> changeSlot(type))
                    .bounds(Math.round(orb.x()) - diameter / 2, Math.round(orb.y()) - diameter / 2, diameter, diameter)
                    .build());
        }
    }

    private void initChooser() {
        int cellStep = Mth.clamp((drawer - 16) / 4, 28, 47);
        int partWidth = (drawer - 12) / SLOTS.length;
        var tabs = new ArrayList<Button>();
        for (ArtifactSlot type : SLOTS) {
            int x = 6 + type.ordinal() * partWidth;
            var button = new SlotButton(type, x, top + 6, partWidth - 3);
            screen.artifactWidget(button);
            tabs.add(button);
        }
        slotButtons = List.copyOf(tabs);
        equippedTile = screen.artifactWidget(new Tile(firstEntry(), cellStep - 4, 7, top + 33));
        grid = screen.artifactWidget(new InventoryGrid(cellStep, top + 39 + cellStep));
        entries = List.of();
        refreshGrid();
        grid.setScrollAmount(gridScroll);
        action = screen.artifactWidget(Button.builder(text("switch"), ignored -> submit())
                .bounds(panelX, screen.height - 26, panelWidth, 20).build());
        refreshControls();
    }

    void renderDrawer(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, long now) {
        float slide = motion != null && motion.from() == null ? motionProgress(now) : 1;
        if (slide < 0.02F) {
            return;
        }
        beginLayer(graphics, Math.round(-drawer * (1 - slide)), slide);
        try {
            graphics.fill(0, top, drawer, screen.height, color(0xFF242424));
            graphics.fill(0, top + 1, drawer - 1, screen.height - 1, color(0xFFC6C6C6));
            graphics.fill(0, top + 1, drawer - 1, top + 2, color(0xFFF1F1F1));
            graphics.fill(drawer, top, drawer + 4, screen.height, color(0x36211D20));
            int divider = grid.getTop() - 3;
            graphics.fill(6, divider, drawer - 7, divider + 1, color(0xFF969696));
            if (equippedTile.entry.index == CharacterArtifacts.UNEQUIP && !equippedTile.entry.stack.isEmpty()) {
                graphics.drawString(minecraft.font, text("equipped"), equippedTile.getX() + equippedTile.getWidth() + 7,
                        equippedTile.getY() + (equippedTile.getHeight() - minecraft.font.lineHeight) / 2, color(0xFF35563D), false);
            }
            int x = animating(now) ? -1 : mouseX;
            for (Button button : slotButtons) {
                button.setAlpha(slide);
                button.render(graphics, x, mouseY, partialTick);
            }
            equippedTile.render(graphics, x, mouseY, partialTick);
            grid.render(graphics, x, mouseY, partialTick);
        } finally {
            endLayer(graphics);
        }
    }

    void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, long now, float tabProgress) {
        float slide = motionProgress(now);
        renderOrbs(graphics, now, slide, tabProgress);
        if (choosing()) {
            float fade = motion != null && motion.from() != null ? Mth.clamp((slide - 0.15F) / 0.85F, 0, 1) : slide;
            int distance = motion != null && motion.from() != null ? Math.min(22, panelWidth / 4) : panelWidth + 12;
            if (fade >= 0.02F) {
                beginLayer(graphics, Math.round(distance * (1 - fade)), fade);
                try {
                    renderDetail(graphics);
                    action.setAlpha(fade);
                    action.render(graphics, animating(now) ? -1 : mouseX, mouseY, partialTick);
                } finally {
                    endLayer(graphics);
                }
            }
        } else {
            float fade = tabProgress * slide;
            if (fade >= 0.02F) {
                beginLayer(graphics, 0, fade);
                try {
                    renderOverview(graphics);
                } finally {
                    endLayer(graphics);
                }
            }
        }
    }

    private void beginLayer(GuiGraphics graphics, int offset, float opacity) {
        this.offset = offset;
        this.opacity = opacity;
        graphics.pose().pushPose();
        graphics.pose().translate(offset, 0, 200);
    }

    private void endLayer(GuiGraphics graphics) {
        graphics.pose().popPose();
        offset = 0;
        opacity = 1;
    }

    private int color(int color) {
        return ArtifactAppearance.fadeColor(color, opacity);
    }

    private OrbLayout overviewOrb(ArtifactSlot type, int tabWidth) {
        int first = tabWidth + 13;
        int spacing = Math.max(12, (panelX - 5 - first) / SLOTS.length);
        int distance = type.ordinal() - 2;
        return new OrbLayout(first + (type.ordinal() + 0.5F) * spacing,
                top + (screen.height - top) * 64 / 100 + distance * distance * Math.min(9, screen.height / 36),
                Math.min(52, spacing - 3));
    }

    private void renderOrbs(GuiGraphics graphics, long now, float slide, float tabProgress) {
        int left = tabWidth + 10;
        if (choosing()) {
            float drawerSlide = motion != null && motion.from() == null ? slide : 1;
            left = Math.round(Mth.lerp(drawerSlide, left, drawer + 4));
        }
        int right = panelX - 3;
        if (right <= left) {
            return;
        }

        List<ArtifactAppearance.Orb> orbs = orbFrames(now, slide, tabProgress);
        graphics.enableScissor(left, top, right, screen.height);
        try {
            // Draw every glow before any item icons or level labels, without writing glow pixels to depth.
            RenderSystem.depthMask(false);
            try {
                for (var orb : orbs) {
                    orb.drawGlow(graphics);
                }
            } finally {
                RenderSystem.depthMask(true);
            }
            for (var orb : orbs) {
                orb.drawContents(graphics, minecraft.font);
            }
        } finally {
            graphics.disableScissor();
        }
    }

    private List<ArtifactAppearance.Orb> orbFrames(long now, float slide, float tabProgress) {
        var center = new OrbLayout((drawer + panelX) / 2F, top + (screen.height - top) * 59 / 100,
                Mth.clamp((panelX - drawer) * 56 / 100, 27, 75));
        if (slide >= 1 && choosing()) {
            return List.of(center.frame(displayed(), slot, 0, 1, now));
        }
        if (slide < 1 && motion.from() != null && choosing()) {
            int direction = Integer.signum(slot.ordinal() - motion.from().ordinal());
            float distance = Mth.clamp((panelX - drawer) * 0.65F, 35, 100);
            return List.of(center.shift(-direction * distance * slide).frame(motion.outgoing(), motion.from(), 0, 1 - slide, now),
                    center.shift(direction * distance * (1 - slide)).frame(displayed(), slot, 0, slide, now));
        }

        ArtifactSlot focus = slide >= 1 ? null : choosing() ? slot : motion.from();
        float focusAmount = choosing() ? slide : 1 - slide;
        int middle = SLOTS.length / 2;
        var orbs = new ArrayList<ArtifactAppearance.Orb>(SLOTS.length);
        for (ArtifactSlot type : SLOTS) {
            if (type == focus) {
                continue;
            }
            OrbLayout orb = overviewOrb(type, tabWidth);
            boolean moveLeft = type.ordinal() < middle
                    || type.ordinal() == middle && focus != null && focus.ordinal() > middle;
            int direction = moveLeft ? -1 : 1;
            orbs.add(orb.shift(direction * (screen.width * 0.28F + orb.diameter()) * focusAmount)
                    .frame(party.configuration().artifacts().artifact(character, type),
                            type, 1, (1 - focusAmount) * tabProgress, now));
        }
        if (focus != null) {
            ItemStack stack = choosing() ? displayed() : motion.outgoing();
            orbs.add(overviewOrb(focus, tabWidth).slideTo(center, focusAmount).frame(stack, focus, 1 - focusAmount, 1, now));
        }
        return orbs;
    }

    private void renderOverview(GuiGraphics graphics) {
        var stats = party.configuration().stats(character);
        var labels = List.of(Component.translatable("gui.giaction.character.hp"), ArtifactStat.ATK.label(),
                ArtifactStat.DEF.label(), ArtifactStat.ELEMENTAL_MASTERY.label());
        double[] amounts = {stats.artifactBonus(ArtifactStat.HP), stats.artifactBonus(ArtifactStat.ATK),
                stats.artifactBonus(ArtifactStat.DEF), stats.artifactBonus(ArtifactStat.ELEMENTAL_MASTERY)};
        int y = top + 9;
        for (int i = 0; i < amounts.length; i++) {
            if (i % 2 == 0) {
                graphics.fill(panelX, y - 3, panelX + panelWidth, y + 12, color(0x215B462F));
            }
            y = stat(graphics, labels.get(i), "+" + Math.round(amounts[i]), y, INK) + 7;
        }
        y += 8;
        int bottom = screen.height - 7;
        int contentY = y;
        graphics.enableScissor(panelX, y, panelX + panelWidth, bottom);
        try {
            y -= detailScroll;
            for (var set : party.configuration().artifacts().sets(character)) {
                var item = set.item();
                var active = item.setThresholds().stream().filter(count -> count <= set.pieces()).toList();
                if (active.isEmpty()) {
                    continue;
                }
                y = paragraph(graphics, item.setName().copy().withStyle(ChatFormatting.BOLD), y, 0xFF305B39) + 3;
                for (int count : active) {
                    y = paragraph(graphics, setLine(item, count), y, 0xFF305B39) + 3;
                }
                y += 4;
            }
        } finally {
            graphics.disableScissor();
        }
        updateScroll(y + detailScroll - bottom, contentY, bottom, graphics);
    }

    private void renderDetail(GuiGraphics graphics) {
        ItemStack stack = displayed();
        if (!(stack.getItem() instanceof ArtifactItem item)) {
            detailScroll = detailScrollMax = 0;
            return;
        }
        int y0 = top + 7;
        int bottom = screen.height - 31;
        graphics.fill(panelX, y0, panelX + panelWidth, bottom, color(0xFF141019));
        graphics.fill(panelX + 1, y0 + 1, panelX + panelWidth - 1, bottom - 1, color(0xFF756485));
        graphics.fill(panelX + 2, y0 + 2, panelX + panelWidth - 2, bottom - 2, color(0xFF2A2333));
        int contentY = y0 + 7;
        int y = contentY - detailScroll;
        graphics.enableScissor(panelX + 3 + offset, contentY, panelX + panelWidth - 3 + offset, bottom - 4);
        try {
            y = paragraph(graphics, stack.getHoverName().copy().withStyle(ChatFormatting.BOLD), y, WHITE) + 2;
            var data = item.data(stack);
            String level = "+" + ArtifactAppearance.level(stack);
            if (data != null && data.level() == ArtifactData.maxLevel(data.rarity())) {
                level += " " + Component.translatable("tooltip.giaction.artifact.max").getString();
            }
            y = stat(graphics, slotName(slot), level, y, SUBTLE) + 5;
            if (data != null) {
                y = stat(graphics, data.main().label().copy().withStyle(ChatFormatting.BOLD),
                        data.main().display(data.mainValue()), y, WHITE, 0xFF17131E) + 6;
                for (int index = 0; index < data.substats().size(); index++) {
                    var stat = data.substats().get(index);
                    if (index < data.unlocked()) {
                        y = stat(graphics, stat.stat().label(), stat.stat().display(stat.value()), y, WHITE) + 2;
                    } else if (data.rarity() == 5 && index == 3) {
                        var line = Component.translatable("tooltip.giaction.artifact.stat",
                                stat.stat().label(), stat.stat().display(stat.value()));
                        y = paragraph(graphics, Component.translatable("tooltip.giaction.artifact.inactive", line), y, GRAY);
                    }
                }
            } else {
                y = paragraph(graphics, Component.translatable("tooltip.giaction.artifact.unrolled"), y, GRAY);
            }
            y += 5;
            graphics.fill(panelX + 7, y, panelX + panelWidth - 8, y + 1, color(0xFF665372));
            y += 7;
            int before = party.configuration().artifacts().sets(character).stream()
                    .filter(set -> set.item().setId() == item.setId()).mapToInt(CharacterArtifacts.SetCount::pieces)
                    .findFirst().orElse(0);
            ItemStack worn = equipped();
            int after = before;
            if (preview != null && (!(worn.getItem() instanceof ArtifactItem previous) || previous.setId() != item.setId())) {
                after++;
            }
            y = paragraph(graphics, Component.translatable("gui.giaction.artifact.set_count", item.setName(), before)
                    .withStyle(ChatFormatting.BOLD), y, WHITE) + 4;
            for (int threshold : item.setThresholds()) {
                y = paragraph(graphics, setLine(item, threshold), y, after >= threshold ? GREEN : GRAY) + 4;
            }
        } finally {
            graphics.disableScissor();
        }
        updateScroll(y + detailScroll - bottom + 5, contentY, bottom - 4, graphics);
    }

    private void updateScroll(int extra, int top, int bottom, GuiGraphics graphics) {
        detailScrollMax = Math.max(0, extra);
        detailScroll = Mth.clamp(detailScroll, 0, detailScrollMax);
        if (detailScrollMax > 0) {
            int visible = bottom - top;
            int size = Math.max(8, visible * visible / (visible + detailScrollMax));
            int y = top + (visible - size) * detailScroll / detailScrollMax;
            int x = panelX + panelWidth - 6;
            graphics.fill(x, top, x + 2, bottom, color(0x6066556F));
            graphics.fill(x, y, x + 2, y + size, color(0xFFD3C1E0));
        }
    }

    private int stat(GuiGraphics graphics, Component label, String value, int y, int ink) {
        return stat(graphics, label, value, y, ink, 0);
    }

    private int stat(GuiGraphics graphics, Component label, String value, int y, int ink, int background) {
        Font font = minecraft.font;
        int x = panelX + 7;
        int right = panelX + panelWidth - 9;
        Component amount = Component.literal(value).withStyle(ChatFormatting.BOLD);
        int edge = right - font.width(amount);
        var lines = font.split(label, Math.max(8, edge - x - 4));
        int height = Math.max(1, lines.size()) * 11;
        if (background != 0) {
            graphics.fill(panelX + 4, y - 3, panelX + panelWidth - 5, y + height, color(background));
        }
        for (int i = 0; i < lines.size(); i++) {
            graphics.drawString(font, lines.get(i), x, y + i * 11, color(ink), false);
        }
        graphics.drawString(font, amount, edge, y, color(ink), false);
        return y + height;
    }

    private int paragraph(GuiGraphics graphics, Component text, int y, int ink) {
        for (var line : minecraft.font.split(text, panelWidth - 18)) {
            graphics.drawString(minecraft.font, line, panelX + 7, y, color(ink), false);
            y += 11;
        }
        return y;
    }

    boolean scroll(double x, double y, double delta) {
        if (x >= panelX && x < panelX + panelWidth && y >= top && y < screen.height - (choosing() ? 27 : 0)) {
            detailScroll = Mth.clamp(detailScroll - (int) Math.round(delta * 22), 0, detailScrollMax);
            return true;
        }
        return false;
    }

    void renderTooltip(GuiGraphics graphics, int x, int y, long now) {
        if (!choosing() || animating(now)) {
            return;
        }
        ItemStack hovered = equippedTile.isMouseOver(x, y) ? equippedTile.entry.stack : grid.hoveredStack(x, y);
        if (!hovered.isEmpty()) {
            graphics.renderTooltip(minecraft.font, hovered, x, y);
        }
    }

    void renderNotice(GuiGraphics graphics, long now) {
        long elapsed = now - inventoryNoticeAt;
        long holdEnd = NOTICE_OPEN_MS + NOTICE_HOLD_MS;
        long splitAt = holdEnd + NOTICE_TEXT_FADE_MS;
        if (inventoryNoticeAt < 0 || elapsed <= 0 || elapsed >= splitAt + NOTICE_SPLIT_MS) {
            return;
        }
        Component message = text("inventory_full");
        Font font = minecraft.font;
        int center = screen.width / 2;
        int half = font.width(message) / 2 + 10;
        int fade = Mth.clamp(center - half - 4, 0, 60);
        int y = screen.height / 3;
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

    private void drawNoticeBackground(GuiGraphics graphics, int half, int fade, int height, int gap) {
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

    void tick() {
        if (!choosing() || minecraft.player == null) {
            return;
        }
        long now = Util.getMillis();
        if (closeQueued && !animating(now)) {
            close();
            return;
        }
        if (pendingAt >= 0 && now - pendingAt >= REQUEST_TIMEOUT) {
            pendingAt = -1;
        }
        if (preview != null && pendingAt < 0 && !validPreview()) {
            preview = null;
            detailScroll = 0;
        }
        refreshItems();
        gridScroll = grid.getScrollAmount();
    }

    private void changeSlot(ArtifactSlot next) {
        long now = Util.getMillis();
        if (pendingAt < 0 && next != slot && !animating(now)) {
            ArtifactSlot from = slot;
            ItemStack outgoing = from == null ? ItemStack.EMPTY : displayed().copy();
            if (from == null) {
                screen.beginModelMove(now);
            }
            resetSelection();
            slot = next;
            motion = new OrbMotion(from, outgoing, now);
            screen.refreshArtifactWidgets();
        }
    }

    void cycleSlot(int direction) {
        changeSlot(SLOTS[Math.floorMod(slot.ordinal() + direction, SLOTS.length)]);
    }

    void reset() {
        removedArtifacts.clear();
        resetSelection();
    }

    private void resetSelection() {
        finishAnimation();
        closeQueued = false;
        inventoryNoticeAt = -1;
        slot = null;
        preview = null;
        pendingAt = -1;
        detailScroll = detailScrollMax = 0;
        gridScroll = 0;
    }

    boolean close() {
        if (!choosing()) {
            return false;
        }
        long now = Util.getMillis();
        if (animating(now)) {
            closeQueued = true;
            return true;
        }
        ArtifactSlot from = slot;
        ItemStack outgoing = displayed().copy();
        screen.beginModelMove(now);
        reset();
        motion = new OrbMotion(from, outgoing, now);
        screen.refreshArtifactWidgets();
        return true;
    }

    private void select(InventoryEntry entry) {
        if (pendingAt < 0) {
            preview = entry.index == CharacterArtifacts.UNEQUIP ? null : entry;
            detailScroll = 0;
            refreshControls();
        }
    }

    private void submit() {
        ItemStack worn = equipped();
        if (!canSubmit(worn)) {
            return;
        }
        if (preview == null && minecraft.player.getInventory().getFreeSlot() < 0) {
            inventoryNoticeAt = Util.getMillis();
            return;
        }
        inventoryNoticeAt = -1;
        pendingAt = Util.getMillis();
        requestId = PartyNetwork.artifactAction(character, slot,
                preview == null ? CharacterArtifacts.UNEQUIP : preview.index, preview == null ? ItemStack.EMPTY : preview.stack, worn);
        refreshControls();
    }

    void receive(int id, int returnedSlot) {
        if (!choosing() || pendingAt < 0 || requestId != id) {
            return;
        }
        pendingAt = -1;
        if (returnedSlot == PartyNetwork.ARTIFACT_INVENTORY_FULL) {
            inventoryNoticeAt = Util.getMillis();
        } else if (returnedSlot != PartyNetwork.ARTIFACT_REJECTED) {
            preview = null;
            detailScroll = 0;
            if (returnedSlot >= 0) {
                ItemStack removed = minecraft.player.getInventory().getItem(returnedSlot);
                if (CharacterArtifacts.accepts(slot, removed)) {
                    removedArtifacts.put(slot, new InventoryEntry(returnedSlot, removed.copy()));
                }
            } else {
                removedArtifacts.remove(slot);
            }
        }
        refreshItems();
    }

    private boolean validPreview() {
        return preview != null && minecraft.player != null
                && ItemStack.matches(minecraft.player.getInventory().getItem(preview.index), preview.stack);
    }

    private boolean canSubmit(ItemStack worn) {
        return pendingAt < 0 && minecraft.player != null && (preview == null
                ? !worn.isEmpty() : validPreview());
    }

    private void refreshControls() {
        ItemStack worn = equipped();
        action.setMessage(text(preview == null && !worn.isEmpty() ? "remove" : "switch"));
        action.active = canSubmit(worn);
        boolean enabled = pendingAt < 0;
        slotButtons.forEach(button -> button.active = enabled);
        equippedTile.active = enabled && !equippedTile.entry.stack.isEmpty();
        grid.children().forEach(row -> row.tiles.forEach(tile -> tile.active = enabled));
    }

    private ItemStack equipped() {
        return party.configuration().artifacts().artifact(character, slot);
    }

    private ItemStack displayed() {
        return preview == null ? equipped() : preview.stack;
    }

    private InventoryEntry firstEntry() {
        ItemStack worn = equipped();
        if (worn.isEmpty()) {
            InventoryEntry removed = removedArtifacts.get(slot);
            if (removed != null && ItemStack.matches(minecraft.player.getInventory().getItem(removed.index), removed.stack)) {
                return removed;
            }
            removedArtifacts.remove(slot);
        }
        return new InventoryEntry(CharacterArtifacts.UNEQUIP, worn);
    }

    private void refreshItems() {
        equippedTile.updateCurrent(firstEntry());
        refreshGrid();
        refreshControls();
    }

    private void refreshGrid() {
        var current = new ArrayList<InventoryEntry>();
        var items = minecraft.player.getInventory().items;
        for (int index = 0; index < items.size(); index++) {
            ItemStack stack = items.get(index);
            if (index != equippedTile.entry.index && CharacterArtifacts.accepts(slot, stack)) {
                current.add(new InventoryEntry(index, stack));
            }
        }
        boolean changed = current.size() != entries.size();
        for (int i = 0; i < current.size() && !changed; i++) {
            changed = current.get(i).index != entries.get(i).index
                    || !ItemStack.matches(current.get(i).stack, entries.get(i).stack);
        }
        if (changed) {
            entries = current.stream().map(entry -> new InventoryEntry(entry.index, entry.stack.copy())).toList();
            grid.populate();
        }
    }

    private static Component slotName(ArtifactSlot slot) {
        return text("slot." + slot.name().toLowerCase(Locale.ROOT));
    }

    private static Component text(String key) {
        return Component.translatable("gui.giaction.artifact." + key);
    }

    private static Component setLine(ArtifactItem item, int count) {
        return Component.translatable("tooltip.giaction.artifact.set_bonus", count, item.setEffect(count));
    }

    private final class SlotButton extends Button {
        private final ArtifactSlot type;

        private SlotButton(ArtifactSlot type, int x, int y, int width) {
            super(x, y, width, 21, Component.empty(), button -> changeSlot(type), DEFAULT_NARRATION);
            this.type = type;
            setTooltip(Tooltip.create(slotName(type)));
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            super.renderWidget(graphics, mouseX, mouseY, partialTick);
            if (type == slot) {
                int right = getX() + getWidth();
                int bottom = getY() + getHeight();
                graphics.fill(getX() + 2, getY() + 2, right - 2, bottom - 2, color(0xFFDEDED9));
                graphics.fill(getX() + 2, bottom - 3, right - 2, bottom - 2, color(0xFFDDB66D));
            }
            ArtifactAppearance.drawSlot(graphics, type, getX() + getWidth() / 2, getY() + 10,
                    Math.min(getWidth() - 4, 16), type == slot ? 0x4B4741 : 0xFFFFFF, opacity);
        }
    }

    private final class Tile extends Button {
        private InventoryEntry entry;

        private Tile(InventoryEntry entry, int size, int x, int y) {
            super(x, y, size, size + 2, entry.stack.isEmpty() ? slotName(slot) : entry.stack.getHoverName(),
                    button -> select(((Tile) button).entry), DEFAULT_NARRATION);
            this.entry = entry;
        }

        private void updateCurrent(InventoryEntry current) {
            if (entry.index != current.index || !ItemStack.matches(entry.stack, current.stack)) {
                entry = current;
                setMessage(entry.stack.isEmpty() ? slotName(slot) : entry.stack.getHoverName());
            }
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            boolean selected = preview == null ? entry.index == CharacterArtifacts.UNEQUIP && !entry.stack.isEmpty()
                    : entry.index == preview.index;
            ArtifactAppearance.drawCell(graphics, minecraft.font, entry.stack, slot, getX(), getY(),
                    getWidth(), getHeight(), selected, isHoveredOrFocused(), opacity);
        }
    }

    private final class InventoryGrid extends ContainerObjectSelectionList<GridRow> {
        private final int cell;
        private final int columns;

        private InventoryGrid(int cell, int top) {
            super(ActionArtifactPanel.this.minecraft, drawer, screen.height, top, screen.height - 6, cell + 4);
            this.cell = cell;
            columns = Math.max(1, (drawer - 15) / cell);
            setRenderBackground(false);
            setRenderTopAndBottom(false);
            setRenderSelection(false);
        }

        private void populate() {
            clearEntries();
            for (int i = 0; i < entries.size(); i += columns) {
                addEntry(new GridRow(entries.subList(i, Math.min(entries.size(), i + columns)), cell));
            }
            setScrollAmount(getScrollAmount());
        }

        @Override public int getRowWidth() { return width - 18; }
        @Override protected int getScrollbarPosition() { return width - 8; }

        @Override
        protected void enableScissor(GuiGraphics graphics) {
            graphics.enableScissor(getLeft() + offset, getTop(), getRight() + offset, getBottom());
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            if (opacity >= 1) {
                super.render(graphics, mouseX, mouseY, partialTick);
                return;
            }
            enableScissor(graphics);
            try {
                renderList(graphics, mouseX, mouseY, partialTick);
            } finally {
                graphics.disableScissor();
            }
            int maxScroll = getMaxScroll();
            if (maxScroll > 0) {
                int visible = getBottom() - getTop();
                int size = Mth.clamp(visible * visible / getMaxPosition(), 32, visible - 8);
                int thumbY = getTop() + (int) getScrollAmount() * (visible - size) / maxScroll;
                int x = getScrollbarPosition();
                graphics.fill(x, getTop(), x + 6, getBottom(), color(0xFF000000));
                graphics.fill(x, thumbY, x + 6, thumbY + size, color(0xFF808080));
                graphics.fill(x, thumbY, x + 5, thumbY + size - 1, color(0xFFC0C0C0));
            }
        }

        private ItemStack hoveredStack(int x, int y) {
            var row = getHovered();
            if (row != null && isMouseOver(x, y)) {
                for (Tile tile : row.tiles) {
                    if (tile.isMouseOver(x, y)) {
                        return tile.entry.stack;
                    }
                }
            }
            return ItemStack.EMPTY;
        }
    }

    private final class GridRow extends ContainerObjectSelectionList.Entry<GridRow> {
        private final List<Tile> tiles;
        private final int step;

        private GridRow(List<InventoryEntry> row, int step) {
            this.step = step;
            tiles = row.stream().map(entry -> new Tile(entry, step - 4, 0, 0)).toList();
        }

        @Override public List<? extends GuiEventListener> children() { return tiles; }
        @Override public List<? extends NarratableEntry> narratables() { return tiles; }

        @Override
        public void render(GuiGraphics graphics, int index, int y, int x, int width, int height, int mouseX, int mouseY,
                           boolean hovered, float partialTick) {
            for (int column = 0; column < tiles.size(); column++) {
                Tile tile = tiles.get(column);
                tile.setPosition(x + column * step - 2, y);
                tile.render(graphics, mouseX, mouseY, partialTick);
            }
        }
    }

    private record InventoryEntry(int index, ItemStack stack) {}

    private record OrbMotion(ArtifactSlot from, ItemStack outgoing, long startedAt) {}

    private record OrbLayout(float x, float y, float diameter) {
        OrbLayout slideTo(OrbLayout target, float slide) {
            return new OrbLayout(Mth.lerp(slide, x, target.x), Mth.lerp(slide, y, target.y),
                    Mth.lerp(slide, diameter, target.diameter));
        }

        OrbLayout shift(float dx) {
            return new OrbLayout(x + dx, y, diameter);
        }

        ArtifactAppearance.Orb frame(ItemStack stack, ArtifactSlot slot, float levelOpacity, float opacity, long now) {
            return ArtifactAppearance.orb(stack, slot, x, y, diameter, levelOpacity, opacity, now);
        }
    }
}
