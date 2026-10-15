package dev.sanctuaryorbs.fontengine.text.mixin;

import dev.sanctuaryorbs.fontengine.text.GlyphScaleContext;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.FormattedCharSink;
import net.minecraft.util.StringDecomposer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Font.class)
public abstract class MixinPreparedTextSizes {
    @Redirect(method="prepareText(Lnet/minecraft/util/FormattedCharSequence;FFIZZI)Lnet/minecraft/client/gui/Font$PreparedText;",at=@At(value="INVOKE",target="Lnet/minecraft/util/FormattedCharSequence;accept(Lnet/minecraft/util/FormattedCharSink;)Z"))
    private boolean lus$sequence(FormattedCharSequence text,FormattedCharSink sink){return GlyphScaleContext.visit(text,sink);}
    @Redirect(method="prepareText(Ljava/lang/String;FFIZI)Lnet/minecraft/client/gui/Font$PreparedText;",at=@At(value="INVOKE",target="Lnet/minecraft/util/StringDecomposer;iterateFormatted(Ljava/lang/String;Lnet/minecraft/network/chat/Style;Lnet/minecraft/util/FormattedCharSink;)Z"))
    private boolean lus$string(String text,Style style,FormattedCharSink sink){return GlyphScaleContext.visit(visitor->StringDecomposer.iterateFormatted(text,style,visitor),sink);}
}
