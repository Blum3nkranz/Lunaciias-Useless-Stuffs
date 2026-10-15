package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.FontSizing;
import net.minecraft.client.gui.Font;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(Font.class)
public abstract class FontLineHeightMixin {
    @ModifyConstant(method="wordWrapHeight",constant=@Constant(intValue=9))
    private int lus$wrappedHeight(int value){return FontSizing.height(value);}
}
