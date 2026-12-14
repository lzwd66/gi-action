package giaction.mixin.client;

import giaction.client.ElementText;
import net.minecraft.client.StringSplitter;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSink;
import net.minecraft.util.StringDecomposer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(StringDecomposer.class)
abstract class ElementTextMixin {
    @ModifyVariable(method = "iterateFormatted(Ljava/lang/String;ILnet/minecraft/network/chat/Style;Lnet/minecraft/network/chat/Style;Lnet/minecraft/util/FormattedCharSink;)Z",
            at = @At("HEAD"), argsOnly = true)
    private static FormattedCharSink giaction$elements(FormattedCharSink sink, String input, int start,
                                                      Style style, Style reset, FormattedCharSink original) {
        return ElementText.wrap(input, sink);
    }
}

@Mixin(StringSplitter.class)
abstract class ElementWrapMixin {
    @ModifyVariable(method = "splitLines(Lnet/minecraft/network/chat/FormattedText;ILnet/minecraft/network/chat/Style;Ljava/util/function/BiConsumer;)V",
            at = @At("HEAD"), argsOnly = true)
    private FormattedText giaction$expand(FormattedText text) {
        return ElementText.expand(text);
    }
}
