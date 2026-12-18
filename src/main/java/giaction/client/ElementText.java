package giaction.client;

import giaction.party.PartyCharacter;
import giaction.world.DamageNumbers;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.FormattedCharSink;

import java.util.ArrayList;
import java.util.Optional;
import java.util.regex.Pattern;

/** Inline client markup, e.g. ⟡pyro{Pyro DMG}. Unknown or unclosed tags stay literal. */
public final class ElementText {
    private static final char PREFIX = '⟡';
    private static final Pattern TAG = Pattern.compile("⟡(pyro|hydro|anemo|electro|cryo|dendro|geo|light|overloaded|melt|vaporize|heal)\\{([^{}]*)}");
    // Identity distinguishes marked glyphs from unrelated text with the same RGB.
    private static final TextColor LIGHT = TextColor.fromRgb(0xFFFBE1);
    private static final TextColor LIGHT_LINK = TextColor.fromRgb(0xFFF6AE);

    private ElementText() {}

    public static boolean glows(Style style) {
        return style.getColor() == LIGHT || style.getColor() == LIGHT_LINK;
    }

    private static Style styled(Style base, String element) {
        boolean link = base.isUnderlined() && base.getInsertion() != null;
        if (element.equals("light")) return base.withColor(link ? LIGHT_LINK : LIGHT);
        if (link) return base;
        int rgb = switch (element) {
            case "overloaded" -> DamageNumbers.OVERLOAD_COLOR;
            case "melt", "vaporize" -> DamageNumbers.AMPLIFY_COLOR;
            case "heal" -> DamageNumbers.HEAL_COLOR;
            default -> PartyCharacter.valueOf(element.toUpperCase(java.util.Locale.ROOT)).color();
        };
        return base.withColor(rgb & 0xFFFFFF);
    }

    // Forward original indices so vanilla cursor and width calculations use source offsets.
    public static FormattedCharSink wrap(String input, FormattedCharSink sink) {
        if (input.indexOf(PREFIX) < 0) return sink;
        var tags = TAG.matcher(input);
        if (!tags.find()) return sink;
        return new FormattedCharSink() {
            private boolean active = true;
            private Style previous, decorated;

            @Override
            public boolean accept(int index, Style style, int codePoint) {
                while (active && index >= tags.end()) {
                    active = tags.find();
                    previous = null;
                }
                if (!active || index < tags.start()) return sink.accept(index, style, codePoint);
                if (index < tags.start(2) || index >= tags.end(2)) return true;
                if (style != previous) {
                    previous = style;
                    decorated = styled(style, tags.group(1));
                }
                return sink.accept(index, decorated, codePoint);
            }
        };
    }

    // Split tags into styled runs before vanilla line wrapping can cut a tag in half.
    public static FormattedText expand(FormattedText text) {
        if (text.visit(s -> s.indexOf(PREFIX) >= 0 ? Optional.of(true) : Optional.empty()).isEmpty()) return text;
        var parts = new ArrayList<FormattedText>();
        text.visit((style, s) -> {
            var tags = TAG.matcher(s);
            int offset = 0;
            while (tags.find()) {
                if (offset < tags.start()) parts.add(FormattedText.of(s.substring(offset, tags.start()), style));
                parts.add(FormattedText.of(tags.group(2), styled(style, tags.group(1))));
                offset = tags.end();
            }
            if (offset < s.length()) parts.add(FormattedText.of(s.substring(offset), style));
            return Optional.empty();
        }, Style.EMPTY);
        return FormattedText.composite(parts);
    }
}
