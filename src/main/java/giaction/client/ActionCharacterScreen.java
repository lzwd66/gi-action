package giaction.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class ActionCharacterScreen extends Screen {
    private final ActionParty party;

    ActionCharacterScreen(ActionParty party) {
        super(Component.translatable("key.giaction.character"));
        this.party = party;
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), button -> onClose())
                .bounds(width / 2 - 45, height / 2 + 25, 90, 20)
                .build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        ActionParty.Member member = party.selected();
        int left = width / 2 - 95;
        int top = height / 2 - 56;
        graphics.fill(left, top, left + 190, top + 71, 0xED172029);
        graphics.fill(left, top, left + 190, top + 2, member.accent);
        graphics.drawCenteredString(font, title, width / 2, top + 12, 0xFFF0E8D8);
        graphics.drawCenteredString(font, ActionHud.memberName(member), width / 2, top + 34, member.accent);
        graphics.drawCenteredString(font, Component.translatable("gui.giaction.preview"),
                width / 2, top + 50, 0xFFBDC8CD);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
