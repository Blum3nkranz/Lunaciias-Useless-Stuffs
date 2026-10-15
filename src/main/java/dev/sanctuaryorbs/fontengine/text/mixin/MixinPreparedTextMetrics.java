package dev.sanctuaryorbs.fontengine.text.mixin;

import dev.sanctuaryorbs.FontSizing;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Native compatibility text keeps its whitespace hit areas and decorations aligned. */
@Mixin(targets="net.minecraft.client.gui.Font$PreparedTextBuilder")
public abstract class MixinPreparedTextMetrics {
    @ModifyConstant(method="markBackground",constant=@Constant(floatValue=9))
    private float lus$background(float value){return FontSizing.height(9);}
    @ModifyConstant(method="accept(ILnet/minecraft/network/chat/Style;Lnet/minecraft/client/gui/font/glyphs/BakedGlyph;)Z",constant=@Constant(floatValue=9,ordinal=0))
    private float lus$spaceHitArea(float value){return FontSizing.height(9);}
    @ModifyConstant(method="accept(ILnet/minecraft/network/chat/Style;Lnet/minecraft/client/gui/font/glyphs/BakedGlyph;)Z",constant={@Constant(floatValue=9,ordinal=1),@Constant(floatValue=9,ordinal=2)})
    private float lus$underline(float value){return FontSizing.baseline()+2;}
    @ModifyConstant(method="accept(ILnet/minecraft/network/chat/Style;Lnet/minecraft/client/gui/font/glyphs/BakedGlyph;)Z",constant=@Constant(floatValue=4.5f))
    private float lus$strikethrough(float value){return FontSizing.baseline()-2.5f;}
}
