package dev.sanctuaryorbs.fontengine.text.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.sanctuaryorbs.fontengine.text.GlyphScaleContext;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.FormattedCharSink;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Font.class)
public abstract class MixinPreparedTextSizes {
    @WrapOperation(method="prepareText(Lnet/minecraft/util/FormattedCharSequence;FFIZZI)Lnet/minecraft/client/gui/Font$PreparedText;",at=@At(value="INVOKE",target="Lnet/minecraft/util/FormattedCharSequence;accept(Lnet/minecraft/util/FormattedCharSink;)Z"))
    private boolean lus$sequence(FormattedCharSequence text,FormattedCharSink sink,Operation<Boolean> original){return GlyphScaleContext.visit(visitor->original.call(text,visitor),sink);}
    @WrapOperation(method="prepareText(Ljava/lang/String;FFIZI)Lnet/minecraft/client/gui/Font$PreparedText;",at=@At(value="INVOKE",target="Lnet/minecraft/util/StringDecomposer;iterateFormatted(Ljava/lang/String;Lnet/minecraft/network/chat/Style;Lnet/minecraft/util/FormattedCharSink;)Z"))
    private boolean lus$string(String text,Style style,FormattedCharSink sink,Operation<Boolean> original){return GlyphScaleContext.visit(visitor->original.call(text,style,visitor),sink);}
}
