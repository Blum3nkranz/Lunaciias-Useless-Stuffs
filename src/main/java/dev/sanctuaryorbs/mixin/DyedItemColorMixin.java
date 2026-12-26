package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.customize.ItemCustomize;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DyedItemColor.class)
public abstract class DyedItemColorMixin {
    @Inject(method = "getOrDefault", at = @At("HEAD"), cancellable = true)
    private static void lus$customDyeColor(
            ItemStack stack, int defaultColor, CallbackInfoReturnable<Integer> cir) {
        Integer override = ItemCustomize.dyeColorOverride(stack);
        if (override != null) cir.setReturnValue(override);
    }
}
