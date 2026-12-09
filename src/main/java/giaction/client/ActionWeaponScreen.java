package giaction.client;

import giaction.GIAction;
import giaction.party.CharacterMaterials;
import giaction.party.CharacterWeapons;
import giaction.party.PartyCharacter;
import giaction.party.PartyNetwork;
import giaction.party.PartyNetwork.WeaponAction;
import giaction.weapon.WeaponDefinition;
import giaction.weapon.WeaponProgress;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Locale;

final class ActionWeaponScreen extends ActionFullScreen {
    private static final ResourceLocation BACKDROP =
            ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID, "textures/gui/character_background.png");
    private static final int INK = 0xFF241C2C;
    private static final int WHITE = 0xFFF5EDF8;
    private static final int GOLD = 0xFFE6CC8E;
    private static final int RED = 0xFFC83434;
    private static final ItemStack GOLD_INGOT = Items.GOLD_INGOT.getDefaultInstance();
    private static final long REQUEST_TIMEOUT = 2500;

    private final ActionCharacterScreen parent;
    private final ActionParty party;
    private final PartyCharacter character;
    private final int slot;
    private ItemStack target;
    private int left;
    private int right;
    private int ore = -1;
    private int funds = -1;
    private boolean requestedBalance;
    private long pendingAt = -1;
    private int requestId;
    private WeaponProgress shown;
    private EditBox count;
    private Button confirm;
    private Button minus;
    private Button plus;
    private Button auto;
    private Upgrade animation;
    private WeaponProgress upgradeStart;
    private int upgradeCount;
    private int previousPreview;
    private long bounceStart;
    private long bounceEnd;

    ActionWeaponScreen(ActionCharacterScreen parent, ActionParty party, PartyCharacter character, int slot, ItemStack target) {
        super(text("upgrade"), parent);
        this.parent = parent;
        this.party = party;
        this.character = character;
        this.slot = slot;
        this.target = target.copy();
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    @Override
    protected void init() {
        int oldCount = levels();
        count = null;
        confirm = null;
        if (animation == null) {
            shown = WeaponProgress.of(target);
        }
        int panel = Mth.clamp(width * 47 / 100, 138, 264);
        left = width - panel - 10;
        right = left + panel;
        button(width - 58, 6, 50, 20, Component.translatable("gui.back"), this::onClose);
        int y = height - 67;
        if (shown.availableLevels() > 0) {
            minus = button(left, y, 17, 18, Component.literal("-"), () -> setLevels(levels() - 1));
            count = new EditBox(font, left + 20, y, 35, 18, text("levels"));
            count.setMaxLength(2);
            count.setFilter(input -> input.chars().allMatch(c -> c >= '0' && c <= '9'));
            count.setValue(Integer.toString(Math.min(oldCount, shown.availableLevels())));
            count.setResponder(input -> refresh());
            addRenderableWidget(count);
            plus = button(left + 58, y, 17, 18, Component.literal("+"), () -> setLevels(levels() + 1));
            auto = button(right - 48, y, 48, 18, Component.translatable("gui.giaction.character.autofill"), this::autoFill);
        }
        String label = shown.availableLevels() > 0 ? "upgrade" : shown.canAscend() ? "ascend" : "maxed";
        confirm = button(left, height - 25, panel, 19, text(label), this::submit);
        if (!requestedBalance) {
            requestedBalance = true;
            send(WeaponAction.BALANCE, 0, ItemStack.EMPTY);
        }
        refresh();
    }

    private Button button(int x, int y, int width, int height, Component message, Runnable press) {
        return addRenderableWidget(Button.builder(message, ignored -> press.run()).bounds(x, y, width, height).build());
    }

    @Override
    public void tick() {
        super.tick();
        if (minecraft.screen != this) {
            return;
        }
        long now = Util.getMillis();
        if (pendingAt >= 0 && now - pendingAt >= REQUEST_TIMEOUT) {
            pendingAt = -1;
            upgradeStart = null;
            if (ore < 0) {
                send(WeaponAction.BALANCE, 0, ItemStack.EMPTY);
            }
        }
        if (animation != null && CharacterUpgradeAnimation.fraction(now, animation.startedAt) >= 1) {
            animation = null;
            if (count != null) {
                count.setValue("0");
            }
            rebuildWidgets();
        }
        refresh();
    }

    void receiveBalance(int requestId, int ore, int funds, ItemStack result) {
        if (this.requestId != requestId || pendingAt < 0) {
            return;
        }
        this.ore = ore;
        this.funds = funds;
        pendingAt = -1;
        if (!result.isEmpty()) {
            parent.previewUpgraded(slot, target, result);
            target = result;
            if (upgradeStart != null) {
                animation = new Upgrade(upgradeStart, upgradeCount, Util.getMillis());
            } else {
                rebuildWidgets();
            }
        }
        upgradeStart = null;
        refresh();
    }

    private boolean targetAvailable() {
        ItemStack current = slot == CharacterWeapons.EQUIPPED_SLOT ? party.configuration().weapons().weapon(character)
                : minecraft.player.getInventory().getItem(slot);
        return CharacterWeapons.matches(current, target);
    }

    private int levels() {
        return count == null || count.getValue().isEmpty() ? 0 : Integer.parseInt(count.getValue());
    }

    private void setLevels(int levels) {
        count.setValue(Integer.toString(Mth.clamp(levels, 0, shown.availableLevels())));
    }

    private void autoFill() {
        int affordable = (int) Math.min(ore, funds * 10L);
        setLevels(affordable / shown.experiencePerLevel());
    }

    private int experienceCost() {
        return levels() * shown.experiencePerLevel();
    }

    private List<CharacterMaterials.Cost> costs() {
        return shown.canAscend() ? CharacterMaterials.weaponCosts(shown.definition().rarity(), shown.ascension()) : List.of();
    }

    private boolean affordable() {
        return count != null && levels() > 0 && levels() <= shown.availableLevels()
                && experienceCost() <= ore && shown.fundsFor(experienceCost()) <= funds;
    }

    private void refresh() {
        boolean waiting = pendingAt >= 0 || animation != null;
        if (confirm == null) {
            return;
        }
        boolean available = targetAvailable();
        boolean editable = available && !waiting;
        Component reason = null;
        boolean valid;
        if (count != null) {
            int experience = experienceCost();
            if (levels() > shown.availableLevels()) {
                reason = text("level_cap");
            } else if (ore >= 0 && experience > ore) {
                reason = text("not_enough_ore");
            } else if (funds >= 0 && shown.fundsFor(experience) > funds) {
                reason = Component.translatable("gui.giaction.character.not_enough_funds");
            }
            count.setTextColor(reason == null || waiting ? WHITE : 0xFFFF918C);
            count.setEditable(editable);
            minus.active = editable && levels() > 0;
            plus.active = editable && levels() < shown.availableLevels();
            auto.active = editable && ore >= 0 && funds >= 0;
            valid = affordable();
        } else {
            var materials = costs();
            valid = !materials.isEmpty() && materials.stream()
                    .allMatch(cost -> cost.owned(minecraft.player.getInventory()) >= cost.amount());
        }
        confirm.active = valid && editable;
        confirm.setTooltip(reason == null || waiting ? null : Tooltip.create(reason));
        int preview = editable && affordable() ? levels() : 0;
        long now = Util.getMillis();
        if (preview > previousPreview) {
            if (now >= bounceEnd) {
                bounceStart = bounceEnd = now;
            }
            bounceEnd += (preview - previousPreview) * 135L;
        } else if (preview == 0) {
            bounceEnd = 0;
        }
        previousPreview = preview;
    }

    private void submit() {
        if (!confirm.active || !targetAvailable()) {
            return;
        }
        if (shown.canAscend()) {
            send(WeaponAction.ASCEND, 0, target);
        } else {
            upgradeStart = shown;
            upgradeCount = levels();
            send(WeaponAction.UPGRADE, upgradeCount, target);
        }
    }

    private void send(WeaponAction action, int value, ItemStack stack) {
        if (pendingAt < 0) {
            pendingAt = Util.getMillis();
            requestId = PartyNetwork.weaponAction(character, action, slot, value, stack);
            refresh();
        }
    }

    @Override
    void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int color = character.color();
        graphics.setColor(tint(color >> 16), tint(color >> 8), tint(color), 1);
        graphics.blit(BACKDROP, 0, 0, width, height, 0, 0, 1280, 720, 1280, 720);
        graphics.setColor(1, 1, 1, 1);
        graphics.fill(0, 0, width, 32, 0xFF27222F);
        graphics.drawString(font, title, 9, 12, WHITE);
        drawUpgrade(graphics);
        super.renderContents(graphics, mouseX, mouseY, partialTick);
        if (animation == null && shown.canAscend()) {
            drawMaterials(graphics, mouseX, mouseY);
        }
    }

    private void drawUpgrade(GuiGraphics graphics) {
        long now = Util.getMillis();
        var original = shown;
        double progress = animation == null ? 0 : animation.levels * CharacterUpgradeAnimation.fraction(now, animation.startedAt);
        var displayed = animation == null ? shown : animation.start.advance((int) progress);
        var projected = animation != null ? animation.start.advance(animation.levels)
                : shown.canAscend() ? shown.ascend() : affordable() ? shown.advance(levels()) : displayed;
        int modelSize = Math.min(left * 4 / 5, height / 2);
        if (displayed.definition().type() == WeaponDefinition.Type.CATALYST) {
            WeaponPreview.drawBook(graphics, left / 2, (height + 26) / 2, modelSize * 0.87F);
        } else {
            WeaponPreview.drawItem(graphics, WeaponPreview.heldItem(displayed.definition()), left / 2,
                    (height + 26) / 2, modelSize);
        }
        Component name = target.getHoverName().copy().withStyle(ChatFormatting.BOLD);
        if (font.width(name) > right - left) {
            name = Component.literal(font.plainSubstrByWidth(name.getString(), right - left - font.width("…") - 6) + "…")
                    .withStyle(ChatFormatting.BOLD);
        }
        graphics.drawString(font, name, left, 39, INK);
        int balanceX = width - 67;
        String fundsLabel = funds < 0 ? "—" : Integer.toString(funds);
        drawRight(graphics, fundsLabel, balanceX, 12, GOLD);
        graphics.renderItem(GOLD_INGOT, balanceX - font.width(fundsLabel) - 19, 7);
        int bounce = now < bounceEnd ? (int) Math.round(Math.sin(Math.PI * ((now - bounceStart) % 135) / 135) * 4) : 0;
        String level = "Lv. " + displayed.level() + " / " + displayed.cap();
        graphics.drawString(font, level, left, 55 - bounce, INK, false);
        if (previousPreview > 0 && animation == null) {
            graphics.drawString(font, "+" + previousPreview, left + font.width(level) + 5, 55, GOLD);
        } else if (shown.canAscend() && animation == null) {
            drawRight(graphics, "→ " + projected.cap(), right, 55, GOLD);
        }
        drawExperience(graphics, displayed, projected, progress);
        drawStat(graphics, text("base_attack"), Integer.toString(displayed.attack()),
                Integer.toString(projected.attack()), 81);
        var secondary = original.definition().secondary();
        if (secondary != null) {
            drawStat(graphics, Component.translatable("tooltip.giaction.weapon.stat." + secondary.stat()),
                    secondary.displayAt(displayed.level()), secondary.displayAt(projected.level()), 98);
        }
        if (count != null) {
            graphics.drawString(font, text("levels"), left, height - 78, INK, false);
            drawRight(graphics, text("ore").getString() + " " + (ore < 0 ? "—" : ore), right, height - 78, INK);
            graphics.drawString(font, text("ore"), left, height - 41, INK, false);
            int cost = experienceCost();
            drawRight(graphics, Integer.toString(cost), left + (right - left) / 2 - 5, height - 41,
                    ore >= 0 && cost > ore && animation == null ? RED : INK);
            graphics.renderItem(GOLD_INGOT, left + (right - left) / 2 + 2, height - 45);
            drawRight(graphics, Integer.toString(shown.fundsFor(cost)), right, height - 41,
                    funds >= 0 && shown.fundsFor(cost) > funds && animation == null ? RED : INK);
        }
    }

    private void drawExperience(GuiGraphics graphics, WeaponProgress displayed, WeaponProgress projected, double progress) {
        int width = right - left;
        double actual = displayed.availableLevels() == 0 ? 1 : progress % 1;
        double planned = animation != null ? projected.level() > displayed.level() ? 1 : actual
                : levels() > 0 && displayed.availableLevels() > 0 ? 1 : actual;
        graphics.fill(left, 69, right, 72, 0xFF0E3D6F);
        graphics.fill(left, 69, left + (int) (planned * width), 72, 0xFF1C85AC);
        graphics.fill(left, 69, left + (int) (actual * width), 72, 0xFF2ACCE9);
    }

    private void drawStat(GuiGraphics graphics, Component label, String current, String preview, int y) {
        int currentRight = current.equals(preview) ? right : right - 17 - font.width(preview);
        int labelWidth = currentRight - left - font.width(current) - 4;
        graphics.drawString(font, font.plainSubstrByWidth(label.getString(), Math.max(0, labelWidth)), left, y, INK, false);
        drawRight(graphics, current, currentRight, y, INK);
        if (!current.equals(preview)) {
            drawRight(graphics, "→", right - font.width(preview) - 5, y, INK);
            drawRight(graphics, preview, right, y, GOLD);
        }
    }

    private void drawMaterials(GuiGraphics graphics, int mouseX, int mouseY) {
        int x = left;
        int y = height - 59;
        graphics.drawString(font, Component.translatable("gui.giaction.character.materials"), x, y - 12, INK);
        for (var cost : costs()) {
            ItemStack stack = new ItemStack(cost.item());
            int have = cost.owned(minecraft.player.getInventory());
            graphics.fill(x, y, x + 32, y + 30, 0xE542374D);
            graphics.renderItem(stack, x + 8, y + 1);
            graphics.drawCenteredString(font, have + "/" + cost.amount(), x + 16, y + 20, have < cost.amount() ? 0xFFFF9290 : WHITE);
            if (mouseX >= x && mouseX < x + 32 && mouseY >= y && mouseY < y + 30) {
                graphics.renderTooltip(font, stack, mouseX, mouseY);
            }
            x += 35;
        }
    }

    private void drawRight(GuiGraphics graphics, String value, int x, int y, int color) {
        graphics.drawString(font, value, x - font.width(value), y, color);
    }

    private static float tint(int channel) {
        return 0.46F + (channel & 255) / 255F * 0.54F;
    }

    static Component text(String key) {
        return Component.translatable("gui.giaction.weapon." + key);
    }

    static Component typeName(WeaponDefinition.Type type) {
        return text("type." + type.name().toLowerCase(Locale.ROOT));
    }

    private record Upgrade(WeaponProgress start, int levels, long startedAt) {}
}
