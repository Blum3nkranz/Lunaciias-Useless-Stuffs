package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.FontSizing;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(ChatScreen.class)
public abstract class ChatInputSizeMixin {
    @ModifyConstant(method="init",constant=@Constant(intValue=12))
    private int lus$inputHeight(int value){return FontSizing.height(value);}
    @ModifyConstant(method="extractRenderState",constant=@Constant(intValue=14))
    private int lus$inputBackground(int value){return FontSizing.height(value);}
}
