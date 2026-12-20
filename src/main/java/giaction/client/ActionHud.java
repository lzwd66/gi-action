package giaction.client;

import com.mojang.blaze3d.platform.Window;
import giaction.GIAction;
import giaction.element.Element;
import giaction.party.PartyCharacter;
import giaction.world.HealthUnits;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static giaction.client.ActionKeys.Action;

final class ActionHud {
    private static final int PANEL = 0xE51A232B;
    private static final int BORDER = 0xFF657D86;
    private static final int TEXT = 0xFFF4EDD9;
    private static final int MUTED = 0xFFAFBFC5;
    private static final int HIGHLIGHT = 0xFFB5E2D6;
    private static final int HEALTHY_FILL = 0xFF96D722;
    private static final int TILE = 32;
    private static final int ATLAS_WIDTH = TILE * 2;
    private static final int ATLAS_HEIGHT = TILE * 4;
    private static final int COOLDOWN_SHADE = 0xFF555555;
    private static final int EMPTY_BURST_SHADE = 0xFF777777;
    private static final ResourceLocation NEUTRAL_SKILLS =
            ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID, "textures/gui/skills_neutral.png");

    private static final List<Action> NAVIGATION = List.of(Action.CHARACTER, Action.INVENTORY, Action.QUESTS,
            Action.WISH, Action.JOURNAL, Action.EVENTS, Action.WONDERLANDS);
    private static final List<Action> SKILL_BAR = List.of(Action.BURST, Action.SKILL);

    private LocalPlayer healthPlayer;
    private HealthBar playerBar = new HealthBar();
    private final StaminaHud stamina = new StaminaHud();

    void resetHealth(LocalPlayer player, long now) {
        healthPlayer = null;
        updateHealth(player, now);
    }

    void updateHealth(LocalPlayer player, long now) {
        float maxHealth = player.getMaxHealth();
        if (healthPlayer != player) {
            playerBar = new HealthBar();
            healthPlayer = player;
        }
        playerBar.update(player.isAlive() && !giaction.party.PartyDeath.down(player) && maxHealth > 0 ? player.getHealth() / maxHealth : 0, maxHealth, now);
    }

    void render(Minecraft mc, GuiGraphics graphics, ActionParty party, boolean hotbar, boolean cursor,
                int width, int height) {
        long now = Util.getMillis();
        long gameTime = ActionParty.clock();
        Point mouse = cursor ? cursor(mc) : new Point(-1, -1);
        Target hovered = null;
        for (Target target : layout(width, height, party.members().size())) {
            boolean highlighted = target.contains(mouse);
            switch (target.action) {
                case PARTY_1, PARTY_2, PARTY_3, PARTY_4 -> drawMember(graphics, mc, target, party, gameTime, highlighted);
                case SKILL, BURST -> drawSkill(graphics, mc.font, target, party, gameTime, highlighted);
                default -> drawButton(graphics, mc, target, highlighted, hotbar);
            }
            if (highlighted) {
                hovered = target;
            }
        }

        drawVitals(mc, graphics, party, width, height, hotbar, now);
        stamina.render(mc, graphics, width, height, now);
        if (party.downNoticeAt>=0) ActionBanner.draw(graphics,mc.font,width,height,
                Component.translatable("gui.giaction.party.down"),party.downNoticeAt,gameTime);
        if (hovered != null) {
            graphics.renderTooltip(mc.font, tooltip(mc, hovered), mouse.x, mouse.y);
        }
    }

    static void drawPartyHold(Minecraft mc, GuiGraphics graphics, int width, float progress) {
        int barWidth = Math.min(160, width - 16);
        int x = (width - barWidth) / 2;
        int top = 35;
        Component hint = Component.translatable("gui.giaction.party.hold", keyLabel(ActionKeys.PARTY_SETUP));
        graphics.drawCenteredString(mc.font, hint, width / 2, top, TEXT);
        graphics.fill(x - 1, top + 11, x + barWidth + 1, top + 17, PANEL);
        graphics.fill(x, top + 12, x + barWidth, top + 16, BORDER);
        graphics.fill(x, top + 12, x + Math.round(barWidth * progress), top + 16, HIGHLIGHT);
    }

    static Action actionAtCursor(Minecraft mc, ActionParty party) {
        Window window = mc.getWindow();
        Point mouse = cursor(mc);
        for (Target target : layout(window.getGuiScaledWidth(), window.getGuiScaledHeight(), party.members().size())) {
            if (target.contains(mouse)) {
                return target.action;
            }
        }
        return null;
    }

    private static List<Target> layout(int width, int height, int members) {
        List<Target> targets = new ArrayList<>();
        targets.add(new Target(Action.MENU, 8, 8, 25, 19));
        for (int i = 0; i < NAVIGATION.size(); i++) {
            targets.add(new Target(NAVIGATION.get(i), width - 29 - i * 23, 8, 20, 20));
        }
        int rowGap = 25;
        int middle = Math.max(75, height * 39 / 100);
        int firstRow = middle - ((members - 1) * rowGap + 22) / 2;
        for (int i = 0; i < members; i++) {
            targets.add(new Target(ActionKeys.PARTY[i], width - 100, firstRow + i * rowGap, 92, 22));
        }
        int burstSize = Mth.clamp(Math.min(width / 9, height / 6), 27, 46);
        int skillSize = Math.round(burstSize * 0.76F);
        int skillBottom = height - 13;
        int right = width - 8;
        for (Action action : SKILL_BAR) {
            int size = action == Action.BURST ? burstSize : skillSize;
            targets.add(new Target(action, right - size, skillBottom - size, size, size));
            right -= size + 7;
        }
        targets.add(new Target(Action.HOTBAR, width - 20 - burstSize / 2, skillBottom - burstSize - 21, 24, 16));
        targets.add(new Target(Action.CHAT, 8, height - 19, 37, 14));
        return targets;
    }

    private static Point cursor(Minecraft mc) {
        Window window = mc.getWindow();
        return new Point((int) (mc.mouseHandler.xpos() * window.getGuiScaledWidth() / window.getScreenWidth()),
                (int) (mc.mouseHandler.ypos() * window.getGuiScaledHeight() / window.getScreenHeight()));
    }

    private static void drawButton(GuiGraphics graphics, Minecraft mc, Target target, boolean hover, boolean hotbar) {
        int edge = hover || target.action == Action.HOTBAR && hotbar ? HIGHLIGHT : BORDER;
        plate(graphics, target, edge);
        String symbol = switch (target.action) {
            case MENU -> "=";
            case CHARACTER -> "♦";
            case INVENTORY -> "▣";
            case QUESTS -> "!";
            case WISH -> "+";
            case JOURNAL -> "≡";
            case EVENTS -> "*";
            case WONDERLANDS -> "◇";
            case HOTBAR -> keyLabel(target.action.key);
            case CHAT -> "…";
            default -> "";
        };
        int labelX = target.action == Action.CHAT ? target.x + 9 : target.centerX();
        graphics.drawCenteredString(mc.font, symbol, labelX, target.y + (target.height - 8) / 2, TEXT);
        if (target.action == Action.CHAT) {
            graphics.drawCenteredString(mc.font, keyLabel(mc.options.keyChat), target.x + 25, target.y + 3, MUTED);
        }
    }

    private static void drawMember(GuiGraphics graphics, Minecraft mc, Target target, ActionParty party,
                                   long now, boolean hover) {
        Font font = mc.font;
        int index = target.action.ordinal() - Action.PARTY_1.ordinal();
        ActionParty.Member member = party.members().get(index);
        boolean selected = party.selectedIndex() == index;
        boolean down=member.down() || selected && giaction.party.PartyDeath.down(mc.player);
        int accent = down ? 0xFF999999 : member.character.color();
        plate(graphics, target, selected || hover ? accent : BORDER);
        int portraitX = target.x + (selected ? 3 : 7);
        PartyPortrait.draw(graphics, mc, member.character, portraitX, target.y + 5, 12, down);
        PartyPortrait.drawName(graphics, font, PartyPortrait.name(member.character), target.x + 24, target.y + 3,
                target.width - 41, down || selected ? accent : TEXT, false, true);
        float ratio=selected ? mc.player.getHealth()/mc.player.getMaxHealth() : member.healthRatio;
        member.healthBar.update(down ? 0 : ratio,1,now);
        drawHealth(graphics,member.healthBar,target.x+24,target.y+14,target.width-41,3,now);
        graphics.drawCenteredString(font, keyLabel(target.action.key), target.right() - 10, target.y + 7,
                selected ? 0xFF778991 : TEXT);

        if (!selected && !down) {
            boolean burstReady = member.burstReady(now);
            if (burstReady) {
                if (!member.character.kit().talents().isEmpty()) {
                    tintedSprite(graphics, member.character.kit().burst().icon(), 0, 0,
                            target.x - 19, target.y + 2, 17, accent, 1);
                } else {
                    tintedSprite(graphics, NEUTRAL_SKILLS, index, 1, target.x - 19, target.y + 2, 17, accent, 1);
                }
            }
            ActionParty.Cooldown cooldown = party.switchCooldown(now);
            if (cooldown.isRunning()) {
                drawCooldownRing(graphics, portraitX + 6, target.y + 11, 7, cooldown.progress());
                graphics.drawString(font, seconds(cooldown), target.x - (burstReady ? 40 : 21), target.y + 7, MUTED);
            }
        }
    }

    private static void drawSkill(GuiGraphics graphics, Font font, Target target, ActionParty party,
                                  long now, boolean hover) {
        ActionParty.Member member = party.selected();
        if (member == null) {
            return;
        }
        int index = party.selectedIndex();
        boolean burst = target.action == Action.BURST;
        ActionParty.Cooldown cooldown = burst ? member.burstCooldown(now) : member.skillCooldown(now);
        boolean coolingDown = cooldown.isRunning();
        int column = burst ? 1 : 0;
        int size = target.width;
        int element = member.character.color();
        ResourceLocation texture = NEUTRAL_SKILLS;
        int tint = element;
        if (!member.character.kit().talents().isEmpty()) {
            texture = (burst ? member.character.kit().burst() : member.character.kit().skill()).icon();
        }

        if (!coolingDown && (hover || burst && member.isCharged())) {
            float pulse = 0.61F + 0.16F * (float) Math.sin(now / 170.0);
            float alpha = hover ? 0.83F : pulse;
            tintedSprite(graphics, texture, index, column, target.x - 3, target.y - 3, size + 6, tint, alpha);
        }

        if (burst) {
            int filled = Math.round(size * member.charge());
            if (filled < size) {
                int shade = coolingDown ? COOLDOWN_SHADE : EMPTY_BURST_SHADE;
                int baseTint = FastColor.ARGB32.multiply(element, shade);
                tintedSprite(graphics, texture, index, column, target.x, target.y, size, baseTint, 1);
            }
            if (filled > 0) {
                graphics.enableScissor(target.x, target.bottom() - filled, target.right(), target.bottom());
                tintedSprite(graphics, texture, index, column, target.x, target.y, size, tint, 1);
                graphics.disableScissor();
            }
        } else {
            int skillTint = coolingDown ? FastColor.ARGB32.multiply(tint, COOLDOWN_SHADE) : tint;
            tintedSprite(graphics, texture, index, column, target.x, target.y, size, skillTint, 1);
        }

        float gain = (now - member.gainAt) / 520F;
        if (burst && gain >= 0 && gain < 1) {
            int cx = target.x + size / 2, cy = target.y + size / 2;
            for (int side = -1; side <= 1; side += 2) {
                for (int i = 0; i < 12; i++) {
                    float a = gain * 1.3F - i * .025F;
                    if (a < 0 || a > 1) continue;
                    arc(graphics, cx, cy, size * .40F, Mth.PI + side * a * Mth.PI,
                            side * .088F, 1.8F, ((12 - i) * 13 << 24) | 0xFFFFD9);
                }
            }
            graphics.flush();
        }
        if (coolingDown) {
            drawCooldown(graphics, font, target, cooldown);
        }

        int labelColor = burst ? element : TEXT;
        if (coolingDown) {
            labelColor = FastColor.ARGB32.multiply(labelColor, COOLDOWN_SHADE);
        }
        graphics.drawCenteredString(font, keyLabel(target.action.key), target.centerX(), target.bottom() + 2, labelColor);
    }

    private static void drawCooldown(GuiGraphics graphics, Font font, Target target, ActionParty.Cooldown cooldown) {
        int centerX = target.centerX();
        int centerY = target.y + target.height / 2;
        drawCooldownRing(graphics, centerX, centerY, target.width / 2 - 3, cooldown.progress());
        String label = seconds(cooldown);
        int halfLabel = (font.width(label) + 3) / 2;
        graphics.fill(centerX - halfLabel, centerY - 5, centerX + halfLabel + 1, centerY + 5, 0xEE1A232B);
        graphics.drawCenteredString(font, label, centerX, centerY - 4, TEXT);
    }

    private static void drawCooldownRing(GuiGraphics graphics, int centerX, int centerY, int radius,
                                         float progress) {
        arc(graphics, centerX, centerY, radius, 0, progress * Mth.TWO_PI, 1.2F, 0xEAF5F0D9);
        graphics.flush();
    }

    private static void arc(GuiGraphics g, float x, float y, float radius, float start, float length,
                            float thickness, int color) {
        int steps = Math.max(1, Mth.ceil(Math.abs(length) * radius / 2));
        var matrix = g.pose().last().pose();
        var v = g.bufferSource().getBuffer(net.minecraft.client.renderer.RenderType.gui());
        for (int i = 0; i < steps; i++) {
            float a = start + Math.min(length, 0) + Math.abs(length) * i / steps;
            float b = a + Math.abs(length) / steps;
            float inner = radius - thickness / 2, outer = radius + thickness / 2;
            v.vertex(matrix, x + Mth.sin(a)*outer, y - Mth.cos(a)*outer, 0).color(color).endVertex();
            v.vertex(matrix, x + Mth.sin(a)*inner, y - Mth.cos(a)*inner, 0).color(color).endVertex();
            v.vertex(matrix, x + Mth.sin(b)*inner, y - Mth.cos(b)*inner, 0).color(color).endVertex();
            v.vertex(matrix, x + Mth.sin(b)*outer, y - Mth.cos(b)*outer, 0).color(color).endVertex();
        }
    }

    private static void drawHealth(GuiGraphics graphics,HealthBar bar,int x,int y,int width,int height,long now) {
        boolean low=bar.ratio()<.20F;
        bar.draw(graphics::fill,x,y,width,height,low ? HealthBar.DARK_RED : 0xFF4C6167,
                low ? HealthBar.RED : HEALTHY_FILL,now);
    }

    private void drawVitals(Minecraft mc, GuiGraphics graphics, ActionParty party, int width, int height,
                            boolean hotbar, long now) {
        int barWidth = Mth.clamp(width / 3, 100, 200);
        int center = width / 2;
        int y = height - (hotbar ? 44 : 16);
        int x = center - barWidth / 2;
        double health = giaction.party.PartyDeath.down(mc.player) ? 0 : HealthUnits.CHARACTER.display(mc.player.getHealth());
        double maxHealth = HealthUnits.CHARACTER.display(mc.player.getMaxHealth());
        drawHealth(graphics,playerBar,x,y,barWidth,6,now);
        var configuration = party.configuration();
        int level = configuration.selected() == null ? 0 : configuration.levels().level(configuration.selected());
        graphics.drawCenteredString(mc.font, Component.translatable("gui.giaction.vitals", level,
                Math.round(health), Math.round(maxHealth)), center, y - 11, TEXT);
        drawEffects(mc, graphics, x, y - 30, barWidth);
    }

    private static void drawEffects(Minecraft mc, GuiGraphics graphics, int left, int y, int width) {
        List<MobEffectInstance> effects = mc.player.getActiveEffects().stream()
                .filter(MobEffectInstance::showIcon).sorted().toList();
        int x = left;
        int mask = ElementEffects.mask(mc.player);
        for (var element : Element.values()) {
            if ((mask & (1 << element.ordinal())) == 0) continue;
            tintedSprite(graphics, ElementEffects.icon(element), 0, 0, x, y, 16, element.color(), 1);
            x += 18;
        }
        int stacks = TravelerEffects.insight(mc.player);
        if (stacks > 0) {
            if (x + 23 > left + width) { x = left; y -= 18; }
            for (int i=-6;i<=6;i++) {
                int half = (int)(5*Math.pow(1-Math.sqrt(Math.abs(i)/6.0),2));
                graphics.fill(x+7-half,y+7+i,x+8+half,y+8+i,0xFFFFFFFF);
            }
            graphics.pose().pushPose();
            graphics.pose().translate(x+8,y+9,0);
            graphics.pose().scale(.78F,.78F,1);
            graphics.drawString(mc.font,Integer.toString(stacks),0,0,0xFFFFFF,true);
            graphics.pose().popPose();
            x += 28;
        }
        for (MobEffectInstance effect : effects) {
            if (x + 16 > left + width) {
                x = left;
                y -= 18;
            }
            if (effect.getEffect().isBeneficial()) {
                graphics.fill(x, y, x + 16, y + 16, 0xE53A6054);
            } else {
                graphics.fill(x, y, x + 16, y + 16, 0xE5683C42);
            }
            TextureAtlasSprite icon = mc.getMobEffectTextures().get(effect.getEffect());
            graphics.blit(x + 2, y + 2, 0, 12, 12, icon);
            x += 18;
        }
    }

    private static void tintedSprite(GuiGraphics graphics, ResourceLocation texture, int row, int column,
                                     int x, int y, int size, int tint, float alpha) {
        graphics.setColor((tint >> 16 & 255) / 255F, (tint >> 8 & 255) / 255F, (tint & 255) / 255F, alpha);
        if (texture == NEUTRAL_SKILLS) {
            graphics.blit(texture, x, y, size, size, column * TILE, row * TILE, TILE, TILE, ATLAS_WIDTH, ATLAS_HEIGHT);
        } else {
            graphics.blit(texture, x, y, size, size, 0, 0, 64, 64, 64, 64);
        }
        graphics.setColor(1, 1, 1, 1);
    }

    private static void plate(GuiGraphics graphics, Target target, int edge) {
        graphics.fill(target.x, target.y, target.right(), target.bottom(), PANEL);
        graphics.fill(target.x, target.bottom() - 1, target.right(), target.bottom(), edge);
    }

    private static Component tooltip(Minecraft mc, Target target) {
        if (target.action == Action.MENU) {
            return Component.translatable("key.giaction.menu").append(" · Esc");
        }
        if (target.action == Action.CHAT) {
            return Component.translatable("key.giaction.chat").append(" · ")
                    .append(mc.options.keyChat.getTranslatedKeyMessage());
        }
        var label = Component.translatable("key.giaction." + target.action.id);
        if (target.action.key != null && !target.action.key.isUnbound()) {
            label.append(" · " + keyLabel(target.action.key));
        }
        return label;
    }

    private static String keyLabel(KeyMapping key) {
        String label = key.isUnbound() ? "" : key.getTranslatedKeyMessage().getString();
        if (label.length() == 1) {
            return label.toUpperCase(Locale.ROOT);
        }
        return label;
    }

    private static String seconds(ActionParty.Cooldown cooldown) {
        return String.format(Locale.ROOT, "%.1f", Math.ceil(cooldown.remaining() / 100.0) / 10.0);
    }

    private record Point(int x, int y) {}

    private record Target(Action action, int x, int y, int width, int height) {
        int right() {
            return x + width;
        }

        int bottom() {
            return y + height;
        }

        int centerX() {
            return x + width / 2;
        }

        boolean contains(Point cursor) {
            return cursor.x >= x && cursor.x < right() && cursor.y >= y && cursor.y < bottom();
        }
    }
}
