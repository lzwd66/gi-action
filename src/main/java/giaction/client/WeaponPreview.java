package giaction.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.math.Axis;
import giaction.weapon.WeaponDefinition;
import giaction.weapon.Weapons;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.BookModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class WeaponPreview {
    private static final ResourceLocation BOOK_TEXTURE =
            ResourceLocation.withDefaultNamespace("textures/entity/enchanting_table_book.png");
    private static final BookModel BOOK = new BookModel(BookModel.createBodyLayer().bakeRoot());
    private static final Item[] SWORDS = {Items.WOODEN_SWORD, Items.STONE_SWORD, Items.IRON_SWORD,
            Items.DIAMOND_SWORD, Items.NETHERITE_SWORD};

    private WeaponPreview() {}

    static Component name(ItemStack weapon, int rarity) {
        int color = switch (rarity) {
            case 5 -> 0x694407;
            case 4 -> 0x472861;
            case 3 -> 0x173C6C;
            case 2 -> 0x205333;
            default -> 0x202020;
        };
        return weapon.getHoverName().copy().withStyle(style -> style.withColor(color).withBold(true));
    }

    public static ItemStack sword(int rarity) {
        return SWORDS[Math.max(0, Math.min(4, rarity - 1))].getDefaultInstance();
    }

    static ItemStack heldItem(WeaponDefinition weapon) {
        Item model = switch (weapon.type()) {
            case SWORD, CLAYMORE -> SWORDS[weapon.rarity() - 1];
            case BOW -> Items.BOW;
            case CATALYST -> Items.AIR;
            case POLEARM -> Weapons.PREVIEW_SPEAR.get();
        };
        return model.getDefaultInstance();
    }

    static void drawBook(GuiGraphics graphics, int x, int y, float size) {
        float time = (Util.getMillis() % 240_000) / 1000F;
        BOOK.setupAnim(time, 0.12F, 0.88F, 1);
        graphics.pose().pushPose();
        graphics.pose().translate(x, y + Math.sin(time * 2) * 2, 160);
        graphics.pose().scale(-size, size, size);
        graphics.pose().mulPose(Axis.XP.rotationDegrees(30));
        graphics.pose().mulPose(Axis.YP.rotationDegrees(-78));
        graphics.pose().mulPose(Axis.XP.rotationDegrees(180));
        Lighting.setupForEntityInInventory();
        BOOK.renderToBuffer(graphics.pose(), graphics.bufferSource().getBuffer(BOOK.renderType(BOOK_TEXTURE)),
                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
        graphics.flush();
        Lighting.setupFor3DItems();
        graphics.pose().popPose();
    }

    static void drawItem(GuiGraphics graphics, ItemStack stack, int x, int y, int size) {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(size / 16F, size / 16F, 1);
        graphics.renderItem(stack, -8, -8);
        graphics.pose().popPose();
    }
}
