package giaction.client;

import giaction.GIAction;
import giaction.party.PartyCharacter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID, value = Dist.CLIENT)
public final class PartyPortrait {
    private PartyPortrait() {}

    private static PlayerInfo playerInfo(Minecraft minecraft) {
        return minecraft.getConnection() == null || minecraft.player == null ? null
                : minecraft.getConnection().getPlayerInfo(minecraft.player.getUUID());
    }

    private static ResourceLocation skin(Minecraft minecraft, PartyCharacter character, PlayerInfo info) {
        ResourceLocation skin = character.customSkin();
        if (skin != null) {
            return skin;
        }
        return info != null ? info.getSkinLocation() : DefaultPlayerSkin.getDefaultSkin(minecraft.player.getUUID());
    }

    static void draw(GuiGraphics graphics, Minecraft minecraft, PartyCharacter character, int x, int y, int size) {
        ResourceLocation skin = skin(minecraft, character, playerInfo(minecraft));
        graphics.blit(skin, x, y, size, size, 8, 8, 8, 8, 64, 64);
        graphics.blit(skin, x, y, size, size, 40, 8, 8, 8, 64, 64);
    }

    static void drawSide(GuiGraphics graphics, Minecraft minecraft, PartyCharacter character, int x, int y, int size) {
        ResourceLocation skin = skin(minecraft, character, playerInfo(minecraft));
        graphics.blit(skin, x, y, size, size, 0, 8, 8, 8, 64, 64);
        graphics.blit(skin, x, y, size, size, 32, 8, 8, 8, 64, 64);
    }

    static RemotePlayer preview(Minecraft minecraft, PartyCharacter character) {
        return new Preview(minecraft, character);
    }

    @SubscribeEvent
    public static void hidePreviewName(RenderNameTagEvent event) {
        if (event.getEntity() instanceof Preview) {
            event.setResult(Event.Result.DENY);
        }
    }

    private static final class Preview extends RemotePlayer {
        private final Minecraft minecraft;
        private final PartyCharacter character;

        private Preview(Minecraft minecraft, PartyCharacter character) {
            super(minecraft.level, minecraft.player.getGameProfile());
            this.minecraft = minecraft;
            this.character = character;
        }

        @Override
        public ResourceLocation getSkinTextureLocation() {
            return skin(minecraft, character, playerInfo(minecraft));
        }

        @Override
        public String getModelName() {
            PlayerInfo info = playerInfo(minecraft);
            if (character != PartyCharacter.TRAVELER) {
                return "default";
            }
            return info != null ? info.getModelName() : DefaultPlayerSkin.getSkinModelName(getUUID());
        }

        @Override
        public boolean isModelPartShown(PlayerModelPart part) {
            return part != PlayerModelPart.CAPE
                    && (character != PartyCharacter.TRAVELER || minecraft.player.isModelPartShown(part));
        }
    }
}
