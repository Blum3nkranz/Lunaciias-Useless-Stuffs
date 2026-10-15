package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.FontSizing;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Rendering, scrolling and clickable text share ChatComponent's line metrics. */
@Mixin(ChatComponent.class)
public abstract class ChatFontSizeMixin {
    @ModifyConstant(method="getLineHeight",constant=@Constant(doubleValue=9))
    private double lus$lineHeight(double value){return FontSizing.height(9);}
    @ModifyConstant(method="extractRenderState(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V",constant=@Constant(intValue=9))
    private int lus$renderHeight(int value){return FontSizing.height(value);}
    @ModifyConstant(method="extractRenderState(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V",constant=@Constant(doubleValue=8))
    private double lus$textOffset(double value){return FontSizing.height(8);}
    @ModifyConstant(method="extractRenderState(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V",constant=@Constant(intValue=8))
    private int lus$queueOffset(int value){return FontSizing.height(value);}
}
