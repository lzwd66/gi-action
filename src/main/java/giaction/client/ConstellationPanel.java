package giaction.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import giaction.GIAction;
import giaction.party.Constellation;
import giaction.party.PartyCharacter;
import giaction.party.PartyNetwork;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/** The line drawing, connected stars and controls have separate transforms. */
final class ConstellationPanel {
    private static final String PREFIX = "gui.giaction.constellation.";
    private static final int WHITE = 0xFFFFFF, GOLD = 0xFFDB90;
    private static final Map<String, ResourceLocation> TEXTURES = new HashMap<>();
    private static final float[][] TRAVELER = {{231,117},{302,245},{94,290},{144,498},{425,569},{566,294}};
    private static final float[][] ELEMENT = {{276,53},{98,195},{152,476},{385,603},{543,413},{510,148}};
    private static final int[][] LINKS = {{0,1},{1,2},{2,3},{3,4},{4,5}};
    private static final int[][] ELEMENT_LINKS = {{0,1},{1,2},{2,3},{3,4},{4,5},{5,0},{1,4}};
    private static final float[][] DUST = new float[180][3];
    static {
        var random = new Random(7261);
        for (float[] star : DUST) for (int i = 0; i < 3; i++) star[i] = random.nextFloat();
    }

    private final Minecraft mc = Minecraft.getInstance();
    private final ActionCharacterScreen screen;
    private final ActionParty party;
    private PartyCharacter owner;
    private CharacterText description;
    private int header, left, row, icon, menuWidth, top, scroll, maxScroll;
    private float cx, cy, size;
    private int selected = -1, previous = -1, lit, flashing = -1;
    private long changed = -1, flashAt = -1;
    private Button activate;

    ConstellationPanel(ActionCharacterScreen screen, ActionParty party) {
        this.screen = screen;
        this.party = party;
    }

    private Constellation state() { return party.configuration().levels().constellation(owner); }
    private boolean traveler() { return owner == PartyCharacter.TRAVELER_LIGHT; }
    private float[][] points() { return traveler() ? TRAVELER : ELEMENT; }
    private int tint() { return owner.color() & WHITE; }
    private static Component text(String name, Object... args) { return Component.translatable(PREFIX + name, args); }
    private String key(int i) { return (traveler() ? owner.id() + "." : "") + "c" + (i + 1); }
    private static ResourceLocation texture(String name) {
        return TEXTURES.computeIfAbsent(name, n -> ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID,
                "textures/gui/constellation/" + n + ".png"));
    }

    void reset() {
        owner = null;
        activate = null;
        selected = previous = flashing = -1;
        changed = flashAt = -1;
        scroll = maxScroll = 0;
    }

    void init(PartyCharacter character, int header, int tabs) {
        if (character != owner) {
            reset();
            owner = character;
            description = new CharacterText(character);
            lit = state().lit();
        }
        this.header = header;
        int h = screen.height - header;
        left = Mth.clamp(screen.width / 3, 106, 235);
        row = Math.round(.75F * Math.min(51, (h - 6) / 6));
        icon = Math.min(29, row - 2);
        menuWidth = Mth.clamp(screen.width * 3 / 16, 78, 145);
        top = header + (h - row * 6) / 2;
        cx = (screen.width - menuWidth + tabs + 14) / 2F;
        cy = header + h * .5F;
        size = Math.min(h * 1.01F, screen.width - menuWidth - tabs - 2);
        activate = null;
        if (open() && selected >= lit) {
            activate = screen.button(9, screen.height - 25, left - 18, 18,
                    selected > lit ? text("requires", text(key(selected - 1))) : text("activate"), () -> {
                if (!busy() && state().canLight(selected + 1)) {
                    PartyNetwork.activate(owner, selected + 1);
                    activate.active = false;
                }
            });
            activate.active = !busy() && state().canLight(selected + 1);
        }
    }

    boolean open() { return selected >= 0; }
    boolean hidesTabs() { return open() || previous >= 0; }

    void finishExit(long now) {
        if (!open() && previous >= 0 && now - changed >= 400) {
            previous = -1;
            screen.refreshConstellation();
        }
    }

    boolean busy() {
        long now = Util.getMillis();
        return (changed >= 0 && now - changed < 400) || (flashAt >= 0 && now - flashAt < 2000)
                || (open() && state().lit() > lit);
    }

    void cycle(int direction) {
        select(Math.floorMod(selected + direction, 6));
    }

    boolean back() {
        if (!open()) return false;
        if (!busy()) select(-1);
        return true;
    }

    private void select(int index) {
        if (index == selected || busy()) return;
        previous = selected;
        selected = index;
        changed = Util.getMillis();
        scroll = maxScroll = 0;
        description.clear();
        screen.refreshConstellation();
    }

    private float x(int i) { return cx + (points()[i][0] - 325) * size / 650; }
    private float y(int i) { return cy + (points()[i][1] - 325) * size / 650; }
    private int menuX(int i) {
        return screen.width - menuWidth - 4 + Math.round(icon * .74F * Mth.sin(i * Mth.PI / 5));
    }

    private int menuHit(double mx, double my) {
        if (my < top || my >= top + row * 6) return -1;
        int i = (int) ((my - top) / row);
        return mx >= menuX(i) - 3 && mx < screen.width - 2 ? i : -1;
    }

    boolean click(double mx, double my) {
        if (my < header) return false;
        int item = menuHit(mx, my);
        if (item >= 0) {
            select(item);
            return true;
        }
        if (open()) {
            if (mx > left && mx < screen.width - menuWidth) back();
            return true;
        }
        for (int i = 0; i < 6; i++) {
            if (Math.hypot(mx - x(i), my - y(i)) < Math.max(7, size * .048)) {
                select(i);
                return true;
            }
        }
        return false;
    }

    void scroll(double delta) {
        scroll = Mth.clamp(scroll - (int) (delta * 18), 0, maxScroll);
    }

    private static int alpha(int color, float fade) {
        return Mth.clamp(Math.round(fade * 255), 0, 255) << 24 | (color & WHITE);
    }

    private static void sprite(GuiGraphics g, ResourceLocation id, float x, float y, float w, float h,
                               int rgb, float opacity) {
        if (opacity < .005F || w <= 0 || h <= 0) return;
        g.pose().pushPose();
        g.pose().translate(x - w / 2, y - h / 2, 0);
        g.pose().scale(w / 128, h / 128, 1);
        g.setColor((rgb >> 16 & 255) / 255F, (rgb >> 8 & 255) / 255F, (rgb & 255) / 255F, Math.min(1, opacity));
        g.blit(id, 0, 0, 0, 0, 128, 128, 128, 128);
        g.setColor(1, 1, 1, 1);
        g.pose().popPose();
    }

    private static void sprite(GuiGraphics g, String name, float x, float y, float diameter, int rgb, float opacity) {
        sprite(g, texture(name), x, y, diameter, diameter, rgb, opacity);
    }

    private void background(GuiGraphics g, float fade, long now) {
        g.fillGradient(0, header, screen.width, screen.height, alpha(0x050615, fade * .88F),
                alpha(0x100D1B, fade * .68F));
        for (float[] star : DUST) {
            int x = (int) (star[0] * screen.width), y = header + (int) ((screen.height - header) * star[1]);
            float intensity = .22F + .15F * Mth.sin(now * .0015F + star[2] * 60);
            if (star[2] > .91F) sprite(g, "star", x, y, size * .021F, WHITE, intensity * fade);
            else g.fill(x, y, x + 1, y + 1, alpha(tint(), intensity * fade));
        }
    }

    void render(GuiGraphics g, int mx, int my, float fade, long now) {
        if (owner == null || fade < .005F) return;
        var state = state();
        if (state.lit() != lit) {
            lit = state.lit();
            flashing = lit - 1;
            flashAt = now;
        }
        if (activate != null) {
            activate.visible = open() && selected >= lit;
            activate.active = activate.visible && !busy() && state.canLight(selected + 1);
        }
        float t = changed < 0 ? 1 : Mth.clamp((now - changed) / 400F, 0, 1);
        float move = .5F - .5F * Mth.cos(t * Mth.PI);
        float focus = Mth.lerp(move, previous < 0 ? 0 : 1F, open() ? 1F : 0);
        float fx = Mth.lerp(move, previous < 0 ? cx : x(previous), open() ? x(selected) : cx);
        float fy = Mth.lerp(move, previous < 0 ? cy : y(previous), open() ? y(selected) : cy);
        g.enableScissor(0, header, screen.width, screen.height);
        background(g, fade, now);
        g.pose().pushPose();
        g.pose().translate(0, (fade - 1) * screen.height, 0);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        int pivot = open() ? selected : previous;
        float art = pivot < 0 ? 0 : previous >= 0 && open() ? 1 : 1 - Mth.cos((open() ? t : 1 - t) * Mth.HALF_PI);
        float ax = pivot < 0 ? cx : cx + 2 * art * (cx - x(pivot));
        float ay = pivot < 0 ? cy : cy + 2 * art * (cy - y(pivot));
        sprite(g, owner.id(), ax, ay, size * (1 + 2 * art), tint(), (traveler() ? .66F : .28F) * (1 - art) * fade);
        g.pose().pushPose();
        g.pose().translate(Mth.lerp(focus, cx, (left + screen.width - menuWidth) * .5F), cy, 0);
        g.pose().scale(1 + focus, 1 + focus, 1);
        g.pose().translate(-Mth.lerp(.8F, cx, fx), -Mth.lerp(.8F, cy, fy), 0);
        for (int[] link : traveler() ? LINKS : ELEMENT_LINKS) edge(g, link[0], link[1], fade, now);
        for (int i = 0; i < 6; i++) {
            float zoom = Mth.lerp(move, previous == i ? 1F : 0, selected == i ? 1F : 0);
            float flash = i == flashing ? Math.max(0, 1 - (now - flashAt) / 2000F) : 0;
            float pulse = .9F + .1F * Mth.sin(now * .003F + i);
            float growth = Mth.sin(Math.min(1, (1 - flash) * 5) * Mth.HALF_PI);
            float d = size * (i < lit ? .046F + .041F * growth : .046F) * (1 + zoom);
            if (i < lit) {
                sprite(g, "glow", x(i), y(i), d * 3.5F, tint(), pulse * fade * growth);
                sprite(g, texture("flare"), x(i), y(i), d * 5 * growth, d * .92F, WHITE, pulse * fade);
                sprite(g, "glow", x(i), y(i), d * 1.55F, WHITE, fade);
                if (flash > 0) radiate(g, x(i), y(i), size * .087F * (1 + zoom), 1 - flash, fade);
            } else {
                sprite(g, "glow", x(i), y(i), d * 4, tint(), pulse * fade * .32F);
                sprite(g, texture("flare"), x(i), y(i), d * 4, d * .75F, tint(), pulse * fade * .38F);
            }
            sprite(g, "star", x(i), y(i), d * pulse, i < lit ? WHITE : tint(), fade * (i < lit ? 1 : .82F));
        }
        g.pose().popPose();
        int hover = busy() ? -1 : menuHit(mx, my);
        for (int i = 0; i < 6; i++) {
            int x = menuX(i), y = top + i * row;
            if (hover == i || selected == i) {
                g.fill(x - 3, y, screen.width, y + row - 1, alpha(WHITE, fade * (selected == i ? .2F : .11F)));
            }
            RenderSystem.enableBlend();
            badge(g, i, x + icon / 2, y + row / 2, icon, i >= lit, fade);
            int label = x + icon + 3;
            if (fade > .02F) PartyPortrait.drawName(g, mc.font, text(key(i)), label, y + (row - 9) / 2,
                    screen.width - label - 4, alpha(i < lit ? WHITE : 0xDDDDDD, fade), false, true);
        }
        g.pose().popPose();
        g.disableScissor();
        if (pivot >= 0 && focus > .02F) details(g, pivot, mx, my, focus, state);
        RenderSystem.disableBlend();
    }

    private void radiate(GuiGraphics g, float x, float y, float d, float t, float fade) {
        float spread = 1 - (1 - t) * (1 - t);
        sprite(g, "glow", x, y, d * (.45F + 5 * spread), WHITE, fade * (1 - t));
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        for (int i = 0; i < 24; i++) {
            g.pose().mulPose(Axis.ZP.rotation(Mth.PI / 12));
            boolean anchored = i % 6 == 5;
            float travel = Math.min(1, t * (1 + i % 5 * .17F));
            float reach = d * (1 - (1 - travel) * (1 - travel));
            float tip = anchored ? reach * (1.55F + 2 * (1 - t)) : reach * (2 + i % 7 * .31F);
            float tail = anchored ? 0 : tip * travel;
            float opacity = anchored ? 1 - t * t : (1 - travel) * (1 - travel);
            sprite(g, texture("ray"), (tip + tail) / 2, 0, tip - tail,
                    d * (anchored ? .16F : .065F), i % 2 == 0 ? tint() : WHITE, fade * opacity);
        }
        g.pose().popPose();
    }

    private void edge(GuiGraphics g, int a, int b, float fade, long now) {
        float dx = x(b) - x(a), dy = y(b) - y(a);
        float len = (float) Math.hypot(dx, dy);
        float intensity = fade * (.24F + (a < lit ? .33F : 0) + (b < lit ? .33F : 0));
        float pulse = .82F + .18F * Mth.sin(now * .003F + a);
        g.pose().pushPose();
        g.pose().translate(x(a), y(a), 0);
        g.pose().mulPose(Axis.ZP.rotation((float) Math.atan2(dy, dx)));
        sprite(g, texture("beam"), len / 2, 0, len, size * .065F, tint(), intensity * pulse);
        sprite(g, texture("beam"), len / 2, 0, len, Math.max(5, size * .018F), WHITE, intensity);
        g.pose().popPose();
    }

    private void badge(GuiGraphics g, int index, int x, int y, int d, boolean lock, float fade) {
        if (index < lit) sprite(g, "glow", x, y, d * 1.8F, tint(), fade * .88F);
        boolean talent = !lock && traveler() && (index == 2 || index == 4);
        if (!talent) sprite(g, "frame", x, y, d, WHITE, fade);
        var image = lock ? texture("lock") : !traveler() ? texture(owner.id())
                : index == 2 ? owner.kit().burst().icon() : index == 4 ? owner.kit().skill().icon()
                : texture("c" + (index + 1));
        float diameter = talent ? d : d * (lock ? .47F : .72F);
        sprite(g, image, x, y, diameter, diameter, WHITE, fade);
    }

    private void details(GuiGraphics g, int i, int mx, int my, float fade, Constellation state) {
        int y = header + 4, d = Math.min(42, (screen.height - header) / 5);
        g.fill(0, header, left, screen.height, alpha(0x191919, .88F * fade));
        RenderSystem.enableBlend();
        badge(g, i, left / 2, y + d / 2, d, false, fade);
        y += d + 4;
        PartyPortrait.drawName(g, mc.font, text(key(i)), 8, y, left - 16, alpha(GOLD, fade), false, false);
        g.drawString(mc.font, text("level", i + 1), 8, y + 12, alpha(WHITE, fade), false);
        y += 28;
        int bottom = screen.height - (i < lit ? 24 : 44);
        if (bottom <= y) return;
        if (traveler()) {
            g.enableScissor(0, y, left, bottom);
            int end = description.paragraph(g, mc.font, text(key(i) + ".info"), 8, y - scroll, left - 16,
                    alpha(i < lit ? WHITE : 0xAAAAAA, fade), mx, my >= y && my < bottom ? my : -1);
            g.disableScissor();
            maxScroll = Math.max(0, end + scroll - bottom);
            if (maxScroll > 0) {
                int thumb = Math.max(4, (bottom - y) * (bottom - y) / (bottom - y + maxScroll));
                int start = y + (bottom - y - thumb) * scroll / maxScroll;
                g.fill(left - 4, start, left - 2, start + thumb, alpha(WHITE, .6F * fade));
            }
        }
        if (i < lit) g.drawCenteredString(mc.font, text("activated"), left / 2, screen.height - 16, alpha(GOLD, fade));
        else g.drawCenteredString(mc.font, text("available", state.obtained() - lit), left / 2,
                screen.height - 39, alpha(WHITE, fade));
    }

    void tips(GuiGraphics g, int mx, int my) {
        if (open() && !busy()) description.renderTips(g, mc.font, mx, my, screen.width, screen.height);
    }
}
