package giaction.mixin.client;

import giaction.client.ElementText;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.client.gui.Font$StringRenderOutput")
abstract class ElementGlowMixin {
    @Shadow @Final private boolean dropShadow;
    @Shadow @Final private float a;
    @Shadow @Final private Matrix4f pose;
    @Shadow @Final private Font.DisplayMode mode;
    @Shadow @Final private int packedLightCoords;
    @Shadow @Final private MultiBufferSource bufferSource;
    @Shadow private float x;
    @Shadow private float y;

    @Inject(method = "accept", at = @At("HEAD"))
    private void giaction$glow(int index, Style style, int codePoint, CallbackInfoReturnable<Boolean> callback) {
        if (dropShadow || !ElementText.glows(style)) return;
        var font = Minecraft.getInstance().font;
        // The unmarked mask cannot recursively emit another glow.
        var mask = FormattedCharSequence.codepoint(codePoint, Style.EMPTY.withFont(style.getFont())
                .withBold(style.isBold()).withItalic(style.isItalic()));
        var behind = new Matrix4f(pose).translate(0, 0, -1);
        float phase = (Util.getMillis() % 2400) / 2400F;
        for (int ring = 0; ring < 2; ring++) {
            float t = (phase + ring * 0.5F) % 1;
            float r = 0.35F + 2.45F * t;
            int alpha = Math.round(a * 255 * 0.26F * (1 - t * t));
            if (alpha < 4) continue;
            for (int i = 0; i < 8; i++) {
                float angle = i * Mth.PI / 4;
                font.drawInBatch(mask, x + r * Mth.cos(angle), y + r * Mth.sin(angle),
                        (alpha << 24) | 0xFFFFFF, false, behind, bufferSource, mode, 0, packedLightCoords);
            }
        }
    }
}
