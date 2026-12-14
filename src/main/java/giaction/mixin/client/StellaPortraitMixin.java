package giaction.mixin.client;

import giaction.client.PartyPortrait;
import giaction.party.StellaItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiGraphics.class)
abstract class StellaPortraitMixin {
    @Inject(method = "renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;IIII)V",
            at = @At("HEAD"), cancellable = true)
    private void giaction$portrait(LivingEntity entity, Level level, ItemStack stack, int x, int y,
                                   int seed, int depth, CallbackInfo ci) {
        if (!(stack.getItem() instanceof StellaItem item) || item.owner() == null || !Screen.hasShiftDown()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        GuiGraphics g = (GuiGraphics) (Object) this;
        g.pose().pushPose();
        g.pose().translate(0, 0, 150 + depth);
        PartyPortrait.draw(g, mc, item.owner(), x, y, 16);
        g.pose().popPose();
        ci.cancel();
    }
}
