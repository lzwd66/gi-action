package giaction.client;

import giaction.party.PartyCharacter;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Rich text confined to talent and constellation descriptions. {term} is local to the character. */
final class CharacterText {
    private static final int LINK = 0xFFF6AE;
    // Leave explicit element spans intact, including spans containing a single English word.
    private static final Pattern TOKEN = Pattern.compile("⟡[a-z]+\\{[^{}]*}|\\{([a-z_]+)}");
    private final String prefix;
    private final List<Popup> popups = new ArrayList<>();
    private String hovered;

    CharacterText(PartyCharacter owner) {
        prefix = "gui.giaction.tooltip." + owner.name().toLowerCase(Locale.ROOT) + ".";
    }

    void clear() {
        popups.clear();
        hovered = null;
    }

    private Component format(String value) {
        var result = Component.empty();
        var match = TOKEN.matcher(value);
        int start = 0;
        while (match.find()) {
            String term = match.group(1);
            if (term == null) continue;
            if (match.start() > start) result.append(value.substring(start, match.start()));
            var link = Style.EMPTY.withUnderlined(true).withColor(LINK).withInsertion(term);
            result.append(Component.translatable(prefix + term).setStyle(link));
            start = match.end();
        }
        return result.append(value.substring(start));
    }

    int paragraph(GuiGraphics g, Font font, Component value, int x, int y, int width, int color,
                  int mx, int my) {
        hovered = null;
        for (var line : font.split(format(value.getString()), width)) {
            g.drawString(font, line, x, y, color);
            String term = hit(font, line, x, y, mx, my);
            if (term != null) hovered = term;
            y += font.lineHeight + 3;
        }
        return y + 6;
    }

    private static String hit(Font font, FormattedCharSequence line, int x, int y, int mx, int my) {
        if (my < y || my > y + font.lineHeight || mx < x || mx >= x + font.width(line)) return null;
        var style = font.getSplitter().componentStyleAtWidth(line, mx - x);
        if (style == null || !style.isUnderlined()) return null;
        return style.getInsertion();
    }

    // Anchor each tooltip until the pointer leaves it, so references inside a definition also work.
    void renderTips(GuiGraphics g, Font font, int mx, int my, int width, int height) {
        int parent = popups.size() - 1;
        while (parent >= 0 && !popups.get(parent).contains(mx, my)) parent--;
        String next = parent < 0 ? hovered : popups.get(parent).hit(font, mx, my);
        int depth = parent + 1;
        if (next != null && depth < 3) {
            if (popups.size() <= depth || !popups.get(depth).key.equals(next)) {
                popups.subList(depth, popups.size()).clear();
                popups.add(popup(font, next, mx, my, width, height));
            }
            depth++;
        }
        popups.subList(depth, popups.size()).clear();
        g.pose().pushPose();
        for (var tip : popups) {
            g.pose().translate(0, 0, 35);
            TooltipRenderUtil.renderTooltipBackground(g, tip.x, tip.y, tip.w, tip.h, 0);
            g.pose().pushPose();
            g.pose().translate(tip.x, tip.y, 2);
            g.pose().scale(tip.scale, tip.scale, 1);
            for (int i = 0; i < tip.lines.size(); i++) {
                g.drawString(font, tip.lines.get(i), 0, tip.top(i), i == 0 ? 0xFFFFF6AE : 0xFFF4F1EC);
            }
            g.pose().popPose();
        }
        g.pose().popPose();
    }

    private Popup popup(Font font, String key, int mx, int my, int width, int height) {
        int available = Math.max(mx, width - mx) - 19;
        int limit = Math.min(310, Math.max(185, available));
        var lines = new ArrayList<FormattedCharSequence>();
        lines.addAll(font.split(format(Component.translatable(prefix + key).getString()), limit));
        lines.addAll(font.split(format(Component.translatable(prefix + key + ".body").getString()), limit));
        int w = lines.stream().mapToInt(font::width).max().orElse(1);
        int h = lines.size() * 12 + 2;
        float scale = Math.min(1, Math.min((height - 16F) / h, available / (float) w));
        w = Mth.ceil(w * scale);
        h = Mth.ceil(h * scale);
        int x = mx + 12 + w <= width - 6 ? mx + 12 : mx - w - 12;
        return new Popup(key, lines, x, Mth.clamp(my - 12, 7, height - h - 7), w, h, scale);
    }

    private record Popup(String key, List<FormattedCharSequence> lines, int x, int y, int w, int h, float scale) {
        int top(int i) { return i * 12 + (i == 0 ? 0 : 3); }
        boolean contains(int mx, int my) {
            return mx >= x - 11 && mx <= x + w + 11 && my >= y - 5 && my <= y + h + 5;
        }
        String hit(Font font, int mx, int my) {
            for (int i = 1; i < lines.size(); i++) {
                var term = CharacterText.hit(font, lines.get(i), 0, top(i),
                        Mth.floor((mx - x) / scale), Mth.floor((my - y) / scale));
                if (term != null) return term;
            }
            return null;
        }
    }
}
