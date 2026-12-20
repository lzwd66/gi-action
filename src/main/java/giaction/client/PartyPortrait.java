package giaction.client;

import giaction.GIAction;
import giaction.party.PartyCharacter;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.player.Player;
import net.minecraft.Util;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID, value = Dist.CLIENT)
public final class PartyPortrait {
    private static final long WEAPON_LIFT_MS = 360;
    private PartyPortrait() {}

    static Component name(PartyCharacter character) {
        var mc = Minecraft.getInstance();
        return character.displayName(mc.player != null ? mc.player.getGameProfile().getName() : mc.getUser().getName());
    }

    static void drawName(GuiGraphics g, Font font, Component name, int x, int y, int width, int color,
                         boolean centered, boolean shadow) {
        int measured = font.width(name);
        float scale = Math.min(1, width / (float) Math.max(1, measured));
        g.pose().pushPose();
        g.pose().translate(centered ? x - measured * scale / 2 : x, y + (1 - scale) * 4, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, name, 0, 0, color, shadow);
        g.pose().popPose();
    }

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

    public static void draw(GuiGraphics graphics, Minecraft minecraft, PartyCharacter character, int x, int y, int size) {
        draw(graphics,minecraft,character,x,y,size,false);
    }

    static void draw(GuiGraphics graphics,Minecraft minecraft,PartyCharacter character,int x,int y,int size,boolean gray) {
        ResourceLocation skin = skin(minecraft, character, playerInfo(minecraft));
        if (gray) {
            DownPortrait.draw(graphics,skin,x,y,size);
            return;
        }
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

    static void showWeapon(RemotePlayer player, boolean shown) {
        if (player instanceof Preview preview) {
            if (shown && preview.raisedAt < 0) {
                preview.raisedAt = Util.getMillis();
            } else if (!shown) {
                preview.raisedAt = -1;
            }
        }
    }

    static void setWeaponPose(RemotePlayer player, boolean animate) {
        if (player instanceof Preview preview) {
            preview.raisedAt = Util.getMillis() - (animate ? 0 : WEAPON_LIFT_MS);
        }
    }

    public static float weaponLift(Player player) {
        if (!(player instanceof Preview preview) || preview.raisedAt < 0) {
            return 0;
        }
        float progress = Mth.clamp((Util.getMillis() - preview.raisedAt) / (float) WEAPON_LIFT_MS, 0, 1);
        return progress * progress * (3 - 2 * progress);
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
        private long raisedAt = -1;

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
            if (character != PartyCharacter.TRAVELER_LIGHT) {
                return "default";
            }
            return info != null ? info.getModelName() : DefaultPlayerSkin.getSkinModelName(getUUID());
        }

        @Override
        public boolean isModelPartShown(PlayerModelPart part) {
            return part != PlayerModelPart.CAPE
                    && (character != PartyCharacter.TRAVELER_LIGHT || minecraft.player.isModelPartShown(part));
        }
    }
}
