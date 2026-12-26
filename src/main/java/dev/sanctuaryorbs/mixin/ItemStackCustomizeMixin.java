package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.customize.ItemCustomize;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
public abstract class ItemStackCustomizeMixin {
    @Inject(method = "getHoverName", at = @At("HEAD"), cancellable = true)
    private void lus$customHoverName(CallbackInfoReturnable<Component> cir) {
        Component override = ItemCustomize.hoverNameOverride((ItemStack) (Object) this);
        if (override != null) cir.setReturnValue(override);
    }

    @Inject(method = "getStyledHoverName", at = @At("HEAD"), cancellable = true)
    private void lus$customStyledHoverName(CallbackInfoReturnable<Component> cir) {
        Component override = ItemCustomize.hoverNameOverride((ItemStack) (Object) this);
        if (override != null) cir.setReturnValue(override);
    }

    @Inject(method = "hasFoil", at = @At("HEAD"), cancellable = true)
    private void lus$customGlint(CallbackInfoReturnable<Boolean> cir) {
        Boolean override = ItemCustomize.glintOverride((ItemStack) (Object) this);
        if (override != null) cir.setReturnValue(override);
    }
}
