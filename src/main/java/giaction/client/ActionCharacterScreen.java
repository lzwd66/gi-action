package giaction.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

final class ActionCharacterScreen extends ActionFullScreen {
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
    void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        ActionParty.Member member = party.selected();
        int left = width / 2 - 95;
        int top = height / 2 - 56;
        graphics.fill(left, top, left + 190, top + 71, 0xED172029);
        int accent = member == null ? 0xFFF1D39A : member.character.color();
        graphics.fill(left, top, left + 190, top + 2, accent);
        graphics.drawCenteredString(font, title, width / 2, top + 12, 0xFFF0E8D8);
        if (member != null) {
            graphics.drawCenteredString(font, member.character.displayName(), width / 2, top + 34, accent);
        }
        super.renderContents(graphics, mouseX, mouseY, partialTick);
    }
}
