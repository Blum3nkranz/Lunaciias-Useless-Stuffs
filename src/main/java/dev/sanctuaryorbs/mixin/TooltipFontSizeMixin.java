package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.FontSizing;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTextTooltip;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(ClientTextTooltip.class)
public abstract class TooltipFontSizeMixin {
    @ModifyConstant(method="getHeight",constant=@Constant(intValue=10))
    private int lus$height(int value){return FontSizing.height(value);}
}
