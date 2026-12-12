package giaction.client;

import giaction.party.PartyCharacter;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import net.minecraft.client.renderer.LightTexture;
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
    private static final String GLOW = "glow:";
    private static final Pattern TOKEN = Pattern.compile(
            "\\{([a-z_]+)}|(?:范围)?(光界力|[火水风雷冰草岩])(?:元素)?(?:范围伤害|伤害|斩击|附魔|护盾|抗性)?"
            + "|\\b(?:AoE )?(Light-Realm|Pyro|Hydro|Anemo|Electro|Cryo|Dendro|Geo)"
            + "(?: (?:Elemental )?(?:AoE DMG|DMG|Slash|Infusion|Shield|RES))?\\b");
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

    private static PartyCharacter element(String name) {
        return switch (name) {
            case "火", "Pyro" -> PartyCharacter.PYRO;
            case "水", "Hydro" -> PartyCharacter.HYDRO;
            case "风", "Anemo" -> PartyCharacter.ANEMO;
            case "雷", "Electro" -> PartyCharacter.ELECTRO;
            case "冰", "Cryo" -> PartyCharacter.CRYO;
            case "草", "Dendro" -> PartyCharacter.DENDRO;
            case "岩", "Geo" -> PartyCharacter.GEO;
            default -> PartyCharacter.TRAVELER_LIGHT;
        };
    }

    private Component format(String value, String link) {
        var result = Component.empty();
        Style base = link.isEmpty() ? Style.EMPTY : Style.EMPTY.withUnderlined(true).withColor(LINK).withInsertion(link);
        var match = TOKEN.matcher(value);
        int start = 0;
        while (match.find()) {
            if (match.start() > start) {
                result.append(Component.literal(value.substring(start, match.start())).setStyle(base));
            }
            String term = match.group(1);
            if (term != null && link.isEmpty()) {
                result.append(format(Component.translatable(prefix + term).getString(), term));
            } else if (term == null) {
                var type = element(match.group(2) != null ? match.group(2) : match.group(3));
                Style style = base;
                if (type == PartyCharacter.TRAVELER_LIGHT) {
                    if (link.isEmpty()) style = style.withColor(0xFFFBE1);
                    style = style.withInsertion(GLOW + link);
                } else if (link.isEmpty()) {
                    style = style.withColor(type.color() & 0xFFFFFF);
                }
                result.append(Component.literal(match.group()).setStyle(style));
            }
            start = match.end();
        }
        return result.append(Component.literal(value.substring(start)).setStyle(base));
    }

    int paragraph(GuiGraphics g, Font font, Component value, int x, int y, int width, int color,
                  int mx, int my, long now) {
        hovered = null;
        for (var line : font.split(format(value.getString(), ""), width)) {
            drawLine(g, font, line, x, y, color, now);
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
        String key = style.getInsertion();
        return key != null && key.startsWith(GLOW) ? key.substring(GLOW.length()) : key;
    }

    private static void drawLine(GuiGraphics g, Font font, FormattedCharSequence line,
                                 int x, int y, int color, long now) {
        // Use the actual wrapped glyph positions, including fragments on either side of a line break.
        g.pose().pushPose();
        g.pose().translate(0, 0, -1);
        float[] offset = {0};
        line.accept((index, style, code) -> {
            var glyph = FormattedCharSequence.codepoint(code, style);
            if (style.getInsertion() != null && style.getInsertion().startsWith(GLOW)) {
                float phase = (now % 2400) / 2400F;
                for (int ring = 0; ring < 2; ring++) {
                    float t = (phase + ring * 0.5F) % 1;
                    float r = 0.35F + 2.45F * t;
                    int alpha = Math.round((color >>> 24) * 0.26F * (1 - t * t));
                    if (alpha < 4) continue;
                    var mask = FormattedCharSequence.codepoint(code, Style.EMPTY);
                    for (int i = 0; i < 8; i++) {
                        float angle = i * Mth.PI / 4;
                        font.drawInBatch(mask, x + offset[0] + r * Mth.cos(angle), y + r * Mth.sin(angle),
                                (alpha << 24) | 0xFFFFFF, false, g.pose().last().pose(), g.bufferSource(),
                                Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
                    }
                }
            }
            offset[0] += font.getSplitter().stringWidth(glyph);
            return true;
        });
        g.pose().popPose();
        g.drawString(font, line, x, y, color);
    }

    // Anchor each tooltip until the pointer leaves it, so references inside a definition also work.
    void renderTips(GuiGraphics g, Font font, int mx, int my, int width, int height, long now) {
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
                drawLine(g, font, tip.lines.get(i), 0, tip.top(i), i == 0 ? 0xFFFFF6AE : 0xFFF4F1EC, now);
            }
            g.pose().popPose();
        }
        g.pose().popPose();
    }

    private Popup popup(Font font, String key, int mx, int my, int width, int height) {
        int available = Math.max(mx, width - mx) - 19;
        int limit = Math.min(310, Math.max(185, available));
        var lines = new ArrayList<FormattedCharSequence>();
        lines.addAll(font.split(format(Component.translatable(prefix + key).getString(), ""), limit));
        lines.addAll(font.split(format(Component.translatable(prefix + key + ".body").getString(), ""), limit));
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
