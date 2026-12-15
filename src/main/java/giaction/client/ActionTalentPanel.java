package giaction.client;

import giaction.party.CharacterMaterials;
import giaction.character.Talent;
import giaction.party.PartyCharacter;
import giaction.party.PartyNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Locale;

final class ActionTalentPanel {
    private PartyCharacter owner;
    private static final int GOLD = 0xFFFFDB92;
    private static final int WHITE = 0xFFF6F3E9;
    private static final int BAD = 0xFFFF897E;
    private final ActionCharacterScreen screen;
    private final ActionParty party;
    private CharacterText description;
    private final Minecraft mc = Minecraft.getInstance();
    private Talent selected;
    private Talent hoveredTalent;
    private long hoverAt;
    private boolean attributes;
    private boolean overlay;
    private int header, leftWidth, textTop, bottom, overlayX, overlayY, overlayWidth, overlayHeight;
    private double offset;
    private int maxOffset;
    private long openedAt, requestedAt;
    private int funds = -1;
    private int pendingLevel, previousLevel;
    private long overlayAt, advancedAt;
    private static final int NEXT_COLOR = 0xFFA4EDAC;
    private List<CharacterMaterials.Cost> costs = List.of();
    private Button cancel, confirm, info, stats, levelUp;

    ActionTalentPanel(ActionCharacterScreen screen, ActionParty party) {
        this.screen = screen;
        this.party = party;
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("gui.giaction.talent." + key, args);
    }

    private int level(Talent talent) {
        return party.configuration().levels().talent(owner, talent);
    }

    private int effective(Talent talent) {
        return party.configuration().levels().effectiveTalent(owner, talent);
    }

    private int rankColor(Talent talent, int normal) {
        return effective(talent) > level(talent) ? (normal & 0xFF000000) | 0x48D9FF : normal;
    }

    private boolean locked(Talent talent) {
        return party.configuration().levels().progress(owner).ascension() < talent.unlockAscension();
    }

    boolean open() {
        return selected != null;
    }

    boolean confirming() {
        return overlay;
    }

    void reset() {
        if (description != null) description.clear();
        selected = null;
        hoveredTalent = null;
        overlay = false;
        pendingLevel = 0;
        offset = 0;
    }

    boolean close() {
        if (!open()) {
            return false;
        }
        if (overlay) {
            overlay = false;
            pendingLevel = 0;
        } else {
            reset();
        }
        screen.refreshTalentWidgets();
        return true;
    }

    void init(PartyCharacter character, int header) {
        if (owner != character) {
            reset();
            owner = character;
            description = new CharacterText(owner);
        }
        description.clear();
        this.header = header;
        leftWidth = Mth.clamp(screen.width * 35 / 100, 136, 256);
        textTop = header + 62;
        bottom = screen.height - 34;
        if (overlay) {
            initOverlay();
        }
        var talents = owner.kit().talents();
        int w = Mth.clamp(screen.width / 4, 104, 146);
        int y = header + 7;
        int pitch = Math.min(30, (screen.height - y - 6) / Math.max(8, talents.size()));
        int h = pitch - 3;
        for (var talent : talents) {
            screen.addTalentButton(new TalentButton(talent, screen.width - w - 10, y, w, h));
            y += pitch;
        }
        if (!open()) {
            return;
        }
        if (!selected.upgradable()) {
            textTop = header + (locked(selected) ? 54 : 39);
            bottom = screen.height - 8;
            return;
        }
        int half = (leftWidth - 20) / 2;
        info = screen.button(8, header + 37, half, 18, text("info"), () -> tab(false));
        stats = screen.button(12 + half, header + 37, half, 18, text("attributes"), () -> tab(true));
        boolean max = level(selected) >= Talent.MAX;
        levelUp = screen.button(8, screen.height - 27, leftWidth - 16, 20,
                max ? Component.literal("MAX") : text("upgrade"), this::showOverlay);
        levelUp.active = !max;
    }

    private void tab(boolean values) {
        if (description != null) description.clear();
        attributes = values;
        offset = 0;
    }

    private void select(Talent talent) {
        if (selected == talent) {
            return;
        }
        if (!open()) {
            openedAt = Util.getMillis();
        }
        selected = talent;
        tab(false);
        screen.refreshTalentWidgets();
    }

    private void showOverlay() {
        if (owner.kit().upgradeFrom(level(selected)) == null) {
            return;
        }
        overlay = true;
        previousLevel = 0;
        overlayAt = Util.getMillis();
        hoveredTalent = null;
        funds = -1;
        pendingLevel = 0;
        requestedAt = Util.getMillis();
        PartyNetwork.characterAction(null, 0);
        screen.refreshTalentWidgets();
    }

    private void initOverlay() {
        var price = owner.kit().upgradeFrom(previousLevel > 0 ? previousLevel : level(selected));
        if (price == null) {
            overlay = false;
            return;
        }
        costs = price.items();
        overlayWidth = Math.min(screen.width - 16, 374);
        overlayHeight = Math.min(screen.height - 10, 138 + changed().size() * 19);
        overlayX = (screen.width - overlayWidth) / 2;
        overlayY = (screen.height - overlayHeight) / 2;
        int center = screen.width / 2;
        int y = overlayY + overlayHeight - 26;
        cancel = screen.overlayButton(center - 103, y, Component.translatable("gui.cancel"), this::close);
        confirm = screen.overlayButton(center + 3, y, text("upgrade"), () -> {
            pendingLevel = level(selected);
            requestedAt = Util.getMillis();
            confirm.active = false;
            PartyNetwork.upgradeTalent(owner, selected.id(), pendingLevel);
        });
        confirm.active = false;
    }

    void receiveBalance(int balance) {
        if (!overlay) {
            return;
        }
        funds = balance;
        if (pendingLevel > 0 && level(selected) == pendingLevel + 1) {
            previousLevel = pendingLevel;
            advancedAt = Util.getMillis();
            confirm.active = false;
            if (level(selected) == Talent.MAX) levelUp.active = false;
        }
        pendingLevel = 0;
    }

    boolean inText(double x, double y) {
        return !overlay && x < leftWidth && y >= textTop && y < bottom;
    }

    void scroll(double delta) {
        offset = Mth.clamp(offset + delta, 0, maxOffset);
    }

    void render(GuiGraphics g, int mx, int my, long now) {
        if (!open()) {
            return;
        }
        float fade = Mth.clamp((now - openedAt) / 220F, 0F, 1F);
        fade = 1 - (1 - fade) * (1 - fade);
        g.fill(0, header, leftWidth, screen.height, ((int) (225 * fade) << 24) | 0x1D1D1D);
        if (fade > 0.02F) {
            int white = ((int) (255 * fade) << 24) | 0xF6F3E9;
            Component rank = selected.upgradable() ? text("level", effective(selected)) : Component.empty();
            fit(g, selected.title(), 9, header + 9, leftWidth - 24 - mc.font.width(rank), white, false);
            right(g, rank, leftWidth - 9, header + 9, rankColor(selected, white));
            String type = selected.upgradable() ? selected.id() + ".type"
                    : selected.unlockAscension() > 0 ? "ascension.type" : "passive.type";
            fit(g, text(type), 9, header + 22, leftWidth - 18, (white & 0xFF000000) | (GOLD & 0xFFFFFF), false);
            if (locked(selected)) {
                fit(g, text("requires", selected.unlockAscension()), 9, header + 37, leftWidth - 18,
                        (white & 0xFF000000) | (BAD & 0xFFFFFF), false);
            }
            g.enableScissor(5, textTop, leftWidth - 5, bottom);
            int start = textTop + 2 - (int) offset;
            int end = attributes ? drawRows(g, start, white, now) : drawInfo(g, start, white, mx, my);
            maxOffset = Math.max(0, end - start - (bottom - textTop) + 3);
            scroll(0);
            g.disableScissor();
            if (maxOffset > 0) {
                int h = bottom - textTop;
                int thumb = Math.max(7, h * h / (h + maxOffset));
                int y = textTop + (int) ((h - thumb) * offset / maxOffset);
                g.fill(leftWidth - 4, y, leftWidth - 2, y + thumb, 0xB9E6E6E6);
            }
        }
        if (!selected.upgradable()) return;
        info.active = attributes;
        stats.active = !attributes;
        info.setAlpha(fade);
        stats.setAlpha(fade);
        levelUp.setAlpha(fade);
    }

    void renderTooltip(GuiGraphics graphics, int mx, int my) {
        if (open() && !overlay && !attributes) {
            description.renderTips(graphics, mc.font, mx, my, screen.width, screen.height);
        }
    }

    private int drawInfo(GuiGraphics g, int y, int color, int mx, int my) {
        String key = selected.id();
        y = description.paragraph(g, mc.font, selected.text(key + ".info"), 9, y, leftWidth - 20, color,
                mx, inText(mx, my) ? my : Integer.MIN_VALUE);
        if (selected.hasStory()) {
            y = paragraph(g, selected.text(key + ".story").copy().withStyle(ChatFormatting.ITALIC), y,
                    (color & 0xFF000000) | 0xE4C789);
        }
        return y;
    }

    private int paragraph(GuiGraphics g, Component value, int y, int color) {
        for (var line : mc.font.split(value, leftWidth - 20)) {
            g.drawString(mc.font, line, 9, y, color);
            y += mc.font.lineHeight + 3;
        }
        return y + 6;
    }

    private int drawRows(GuiGraphics g, int y, int color, long now) {
        for (var row : selected.rows()) {
            Component name = selected.text(row.key());
            Component value = row.value(effective(selected));
            boolean wrap = mc.font.width(name) + mc.font.width(value) > leftWidth - 25;
            int h = wrap ? 29 : 17;
            g.fill(7, y, leftWidth - 7, y + h - 1, 0x30171717);
            fit(g, name, 10, y + 4, leftWidth - 20, color, false);
            fit(g, value, leftWidth - 10, y + (wrap ? 16 : 4), leftWidth - 20, GOLD, true);
            y += h;
        }
        return y;
    }

    private List<Talent.Row> changed() {
        return selected.rows().stream().filter(row -> row.constant() == null).toList();
    }

    void renderOverlay(GuiGraphics g, int mx, int my, long now, float partialTick) {
        float phase = previousLevel == 0 ? 1 : Mth.clamp((now - advancedAt) / 1500F, 0F, 1F);
        if (previousLevel > 0 && phase >= 1) {
            previousLevel = 0;
            if (level(selected) == Talent.MAX) {
                attributes = true;
                offset = 0;
                close();
                return;
            }
            costs = owner.kit().upgradeFrom(level(selected)).items();
        }
        int current = previousLevel > 0 ? previousLevel : level(selected);
        var price = owner.kit().upgradeFrom(current);
        if (price == null) {
            confirm.active = false;
            return;
        }
        if ((pendingLevel > 0 || funds < 0) && now - requestedAt > 3000) {
            pendingLevel = 0;
            requestedAt = now;
            PartyNetwork.characterAction(null, 0);
        }
        int x = overlayX, y = overlayY, w = overlayWidth, center = screen.width / 2, end = y + overlayHeight;
        float fade = Mth.clamp((now - overlayAt) / 250F, 0F, 1F);
        g.fill(0, 0, screen.width, screen.height, (Math.round(222 * fade) << 24) | 0x111521);
        g.drawCenteredString(mc.font, selected.title(), center, y + 9, GOLD);
        int bonus = effective(selected) - level(selected);
        int from = previousLevel > 0 && phase >= 0.7F ? current + 1 : current;
        g.drawCenteredString(mc.font, from == Talent.MAX ? Component.literal("MAX")
                : text("advance", from + bonus, from + bonus + 1), center, y + 23, rankColor(selected, WHITE));
        var changes = changed();
        int step = Math.min(19, (overlayHeight - 124) / changes.size());
        int rowY = y + 39;
        for (var row : changes) {
            int col = (w - 28) / 3;
            fit(g, selected.text(row.key()), x + 11, rowY, col, WHITE, false);
            int left = x + 3 + 2 * col, right = left + 23, space = col - 10;
            if (previousLevel == 0) {
                fit(g, row.value(current + bonus), left, rowY, space, WHITE, true);
                g.drawString(mc.font, "\u2192", left + 9, rowY, GOLD);
                fit(g, row.value(current + bonus + 1), right, rowY, space, NEXT_COLOR, false);
            } else {
                float out = Math.max(0, 1 - phase / 0.28F);
                float move = Mth.clamp((phase - 0.14F) / 0.56F, 0F, 1F);
                move = (float) (0.5 - 0.5 * Math.cos(Math.PI * move));
                float in = Math.max(0, (phase - 0.7F) / 0.3F);
                if (out > 0.02F) fit(g, row.value(current + bonus), left, rowY, space, alpha(WHITE, out), true);
                Component next = row.value(current + bonus + 1);
                int target = left - Math.min(space, mc.font.width(next));
                fit(g, next, Math.round(Mth.lerp(move, right, target)), rowY, space,
                        0xFF000000 | (Math.round(Mth.lerp(move, 164, 246)) << 16)
                                | (Math.round(Mth.lerp(move, 237, 243)) << 8) | Math.round(Mth.lerp(move, 172, 233)), false);
                if (in > 0.02F && current + 1 < Talent.MAX) {
                    g.drawString(mc.font, "\u2192", left + 9, rowY, alpha(GOLD, in));
                    fit(g, row.value(current + bonus + 2), right, rowY, space, alpha(NEXT_COLOR, in), false);
                }
            }
            rowY += step;
        }
        if (previousLevel > 0) {
            for (int i = 0; i < 12; i++) {
                double angle = now * Math.PI / 380 - i * Math.PI / 6;
                int px = center + (int) Math.round(Math.cos(angle) * 9);
                int py = end - 57 + (int) Math.round(Math.sin(angle) * 9);
                g.fill(px - 1, py - 1, px + 2, py + 2, alpha(WHITE, 1 - i / 13F));
            }
            cancel.render(g, mx, my, partialTick);
            confirm.render(g, mx, my, partialTick);
            return;
        }
        boolean unlocked = party.configuration().levels().progress(owner).ascension() >= price.ascension();
        boolean enough = funds >= price.funds();
        ItemStack hovered = ItemStack.EMPTY;
        int slot = Math.min(56, (w - 16) / costs.size());
        int first = center - costs.size() * slot / 2;
        for (int i = 0; i < costs.size(); i++) {
            var cost = costs.get(i);
            int owned = cost.owned(mc.player.getInventory());
            enough &= owned >= cost.amount();
            int mid = first + slot * i + slot / 2;
            var stack = new ItemStack(cost.item());
            g.renderItem(stack, mid - 8, end - 79);
            g.drawCenteredString(mc.font, owned + "/" + cost.amount(), mid, end - 62,
                    owned >= cost.amount() ? WHITE : BAD);
            if (Math.abs(mx - mid) <= 9 && my >= end - 79 && my < end - 62) {
                hovered = stack;
            }
        }
        String amount = String.format(Locale.ROOT, "%,d / %,d", funds, price.funds());
        if (funds < 0) {
            amount = "… / " + price.funds();
        }
        int fundsX = unlocked ? center - (mc.font.width(amount) + 19) / 2 : x + 10;
        g.renderItem(new ItemStack(Items.GOLD_INGOT), fundsX, end - 49);
        g.drawString(mc.font, amount, fundsX + 19, end - 45, funds >= price.funds() ? WHITE : BAD);
        if (!unlocked) {
            right(g, text("requires", price.ascension()), x + w - 10, end - 45, BAD);
        }
        confirm.active = pendingLevel == 0 && unlocked && enough;
        cancel.render(g, mx, my, partialTick);
        confirm.render(g, mx, my, partialTick);
        if (!hovered.isEmpty()) {
            g.renderTooltip(mc.font, hovered, mx, my);
        }
    }

    private static int alpha(int color, float amount) {
        return (Math.round(amount * 255) << 24) | (color & 0xFFFFFF);
    }

    private void right(GuiGraphics g, Component value, int x, int y, int color) {
        g.drawString(mc.font, value, x - mc.font.width(value), y, color);
    }

    private void fit(GuiGraphics g, Component value, int x, int y, int space, int color, boolean right) {
        int width = mc.font.width(value);
        float scale = Math.min(1, space / (float) Math.max(1, width));
        g.pose().pushPose();
        g.pose().translate(x - (right ? width * scale : 0), y + (1 - scale) * 4, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(mc.font, value, 0, 0, color);
        g.pose().popPose();
    }

    private final class TalentButton extends Button {
        private final Talent talent;

        TalentButton(Talent talent, int x, int y, int w, int h) {
            super(x, y, w, h, talent.title(), b -> ActionTalentPanel.this.select(talent), DEFAULT_NARRATION);
            this.talent = talent;
        }

        @Override
        public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            long now = Util.getMillis();
            if (isHovered() && hoveredTalent != talent) {
                hoveredTalent = talent;
                hoverAt = now;
            } else if (!isHovered() && hoveredTalent == talent) {
                hoveredTalent = null;
            }
            int x = getX(), y = getY();
            int base = selected == talent ? 0xD7444143 : isHoveredOrFocused() ? 0xB6333641 : 0x93202634;
            graphics.fill(x, y, x + getWidth(), y + getHeight(), base);
            if (hoveredTalent == talent && now - hoverAt < 360) {
                float t = (now - hoverAt) / 360F;
                float amount = t < 0.22F ? t / 0.22F : (1 - t) / 0.78F;
                int alpha = Math.round(102 * amount * (2 - amount));
                graphics.fill(x, y, x + getWidth(), y + getHeight(), (alpha << 24) | 0xFFE4AC);
            }
            renderString(graphics, mc.font, WHITE);
        }

        @Override
        public void renderString(GuiGraphics graphics, Font font, int color) {
            int size = getHeight() - 6;
            int x = getX() + size + 8, y = getY() + getHeight() / 2;
            graphics.setColor(1, 1, 1, 1);
            if (talent instanceof giaction.character.WaveTalent) {
                graphics.drawCenteredString(font, switch (talent.id()) {
                    case "normal" -> "A"; case "skill" -> "E"; case "burst" -> "Q";
                    case "asc1" -> "Ⅰ"; case "asc2" -> "Ⅱ"; default -> "P";
                }, getX() + 4 + size / 2, y - 4, WHITE);
            } else graphics.blit(talent.icon(), getX() + 4, getY() + 3, size, size, 0, 0, 64, 64, 64, 64);
            Component rank = talent.upgradable() ? text("level", effective(talent))
                    : locked(talent) ? text("locked") : Component.empty();
            int baseline = y - font.lineHeight / 2;
            fit(graphics, getMessage(), x, baseline, getWidth() - size - 18 - font.width(rank), locked(talent) ? 0xFFAAAAAA : WHITE, false);
            right(graphics, rank, getX() + getWidth() - 6, baseline, locked(talent) ? 0xFFAAAAAA : rankColor(talent, GOLD));
        }
    }
}
