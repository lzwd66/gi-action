package giaction.client;

import giaction.GIAction;
import giaction.party.PartyCharacter;
import giaction.party.PartyConfiguration;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

final class ActionPartyScreen extends ActionFullScreen {
    private static final List<ResourceLocation> BACKGROUNDS = List.of(texture("party_blank"));
    private static final ResourceLocation ADD_MEMBER = texture("party_add");
    private static final int CARD_GAP = 6;

    private final ActionParty party;
    private final ResourceLocation background = BACKGROUNDS.get(RandomSource.create().nextInt(BACKGROUNDS.size()));
    private final Map<PartyCharacter, RemotePlayer> previews = new EnumMap<>(PartyCharacter.class);
    private boolean hasOpened;

    ActionPartyScreen(ActionParty party) {
        super(Component.translatable("gui.giaction.party.title"));
        this.party = party;
    }

    @Override
    public void added() {
        super.added();
        if (!hasOpened) {
            hasOpened = true;
            ActionSounds.PARTY_SETUP_OPEN.play();
        }
    }

    @Override
    void onFadeOut() {
        ActionSounds.PARTY_SETUP_CLOSE.play();
    }

    @Override
    protected void init() {
        int cardWidth = Math.min(108, Math.max(1, (width - 32) / PartyConfiguration.CAPACITY));
        int cardHeight = Math.min(146, Math.max(1, height - 76));
        int span = cardWidth * PartyConfiguration.CAPACITY + CARD_GAP * (PartyConfiguration.CAPACITY - 1);
        int left = (width - span) / 2;
        for (int i = 0; i < PartyConfiguration.CAPACITY; i++) {
            addRenderableWidget(new SlotButton(i, left + i * (cardWidth + CARD_GAP), (height - cardHeight) / 2,
                    cardWidth, cardHeight));
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), button -> onClose())
                .bounds(width / 2 - 45, height - 27, 90, 20).build());
    }

    @Override
    void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.blit(background, 0, 0, width, height, 0, 0, 16, 16, 16, 16);
        graphics.drawCenteredString(font, title, width / 2, 14, 0xFFF4EDD9);
        super.renderContents(graphics, mouseX, mouseY, partialTick);
    }

    private final class SlotButton extends Button {
        private final int slot;

        private SlotButton(int slot, int x, int y, int width, int height) {
            super(x, y, width, height, Component.translatable("gui.giaction.party.slot", slot + 1),
                    button -> openPicker(slot), DEFAULT_NARRATION);
            this.slot = slot;
        }

        @Override
        public Component getMessage() {
            List<PartyCharacter> members = party.configuration().members();
            return slot < members.size() ? super.getMessage().copy().append(" · ").append(PartyPortrait.name(members.get(slot)))
                    : super.getMessage().copy().append(" · ").append(Component.translatable("gui.giaction.party.choose"));
        }

        @Override
        public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            int x = getX();
            int y = getY();
            int w = getWidth();
            int h = getHeight();
            int center = x + w / 2;
            PartyConfiguration configuration = party.configuration();
            PartyCharacter character = slot < configuration.members().size() ? configuration.members().get(slot) : null;
            int accent = character == null ? 0xFFD9CBA7 : character.color();
            graphics.fill(x, y, x + w, y + h, 0xFF30343D);
            graphics.renderOutline(x, y, w, h,
                    isHoveredOrFocused() || character == configuration.selected() ? accent : 0xFF646B78);
            graphics.drawCenteredString(font, Integer.toString(slot + 1), center, y + 6, 0xFFE5DCC5);
            if (character == null) {
                graphics.blit(ADD_MEMBER, center - 8, y + h / 2 - 8, 0, 0, 16, 16, 16, 16);
                return;
            }
            if (minecraft.level != null && minecraft.player != null) {
                RemotePlayer preview = previews.computeIfAbsent(character, key -> PartyPortrait.preview(minecraft, key));
                int scale = Math.max(1, Math.min(w - 2, (h - 31) / 2));
                float lookX = isHovered() ? center - mouseX : -12;
                float lookY = isHovered() ? y + (h - 16) / 2F - mouseY : 0;
                InventoryScreen.renderEntityInInventoryFollowsMouse(graphics, center, y + h - 16, scale,
                        lookX, lookY, preview);
            }
            PartyPortrait.drawName(graphics, font, PartyPortrait.name(character), center, y + h - 12,
                    w - 6, accent, true, true);
        }
    }

    private void openPicker(int slot) {
        if (party.canEdit()) {
            minecraft.setScreen(new Picker(this, slot));
        }
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID, "textures/gui/" + name + ".png");
    }

    private static final class Picker extends Screen {
        private static final int PANEL_HEIGHT = 120;
        private static final int BUTTON_GAP = 3;

        private final ActionPartyScreen parent;
        private final int slot;
        private PartyConfiguration shownParty;
        private int left;
        private int top;
        private int panelWidth;

        Picker(ActionPartyScreen parent, int slot) {
            super(Component.translatable("gui.giaction.party.choose"));
            this.parent = parent;
            this.slot = slot;
        }

        @Override
        protected void init() {
            shownParty = parent.party.configuration();
            panelWidth = Math.min(232, Math.max(30, width - 12));
            left = (width - panelWidth) / 2;
            top = (height - PANEL_HEIGHT) / 2;
            int buttonWidth = (panelWidth - 16 - BUTTON_GAP) / 2;
            int index = 0;
            for (PartyCharacter choice : PartyCharacter.values()) {
                if (!shownParty.levels().owns(choice)) {
                    continue;
                }
                int x = left + 8 + index % 2 * (buttonWidth + BUTTON_GAP);
                int y = top + 21 + index / 2 * 21;
                index++;
                Button button = addRenderableWidget(new ChoiceButton(choice, x, y, buttonWidth));
                int currentSlot = shownParty.members().indexOf(choice);
                if (currentSlot == slot) {
                    button.active = shownParty.members().size() > 1;
                    button.setTooltip(Tooltip.create(Component.translatable(button.active
                            ? "gui.giaction.party.remove" : "gui.giaction.party.last")));
                } else if (currentSlot >= 0) {
                    button.active = false;
                    button.setTooltip(Tooltip.create(Component.translatable("gui.giaction.party.in_party")));
                }
            }
        }

        @Override
        public void tick() {
            if (!shownParty.equals(parent.party.configuration())) {
                rebuildWidgets();
            }
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            parent.renderContents(graphics, -1, -1, partialTick);
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 150);
            graphics.fill(0, 0, width, height, 0x80000000);
            graphics.fill(left, top, left + panelWidth, top + PANEL_HEIGHT, 0xFF080808);
            graphics.fill(left + 1, top + 1, left + panelWidth - 1, top + PANEL_HEIGHT - 1, 0xFFC6C6C6);
            graphics.fill(left + 2, top + 2, left + panelWidth - 2, top + 3, 0xFFFFFFFF);
            graphics.fill(left + 2, top + 2, left + 3, top + PANEL_HEIGHT - 2, 0xFFFFFFFF);
            graphics.fill(left + 2, top + PANEL_HEIGHT - 3, left + panelWidth - 2, top + PANEL_HEIGHT - 2, 0xFF555555);
            graphics.fill(left + panelWidth - 3, top + 3, left + panelWidth - 2, top + PANEL_HEIGHT - 2, 0xFF555555);
            graphics.drawString(font, title, left + 8, top + 8, 0xFF404040, false);
            super.render(graphics, mouseX, mouseY, partialTick);
            graphics.pose().popPose();
        }

        @Override
        public void onClose() {
            minecraft.setScreen(parent);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }

        private final class ChoiceButton extends Button {
            private final PartyCharacter choice;

            private ChoiceButton(PartyCharacter choice, int x, int y, int width) {
                super(x, y, width, 19, PartyPortrait.name(choice), button -> {
                    parent.party.edit(slot, choice);
                    onClose();
                }, DEFAULT_NARRATION);
                this.choice = choice;
            }

            @Override
            public void renderString(GuiGraphics graphics, Font font, int color) {
                int x = getX();
                int y = getY();
                if (minecraft.player != null) {
                    PartyPortrait.draw(graphics, minecraft, choice, x + 4, y + 4, 11);
                }
                renderScrollingString(graphics, font, getMessage(), x + 19, y, x + getWidth() - 4,
                        y + getHeight(), color);
            }
        }
    }
}
