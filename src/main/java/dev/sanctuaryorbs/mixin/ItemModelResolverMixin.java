package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.customize.ItemCustomize;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = ItemModelResolver.class, priority = 900)
public abstract class ItemModelResolverMixin {
    @ModifyVariable(method = "appendItemLayers", at = @At("HEAD"), argsOnly = true)
    private ItemStack lus$customVisualStack(ItemStack stack) {
        return ItemCustomize.visualStack(stack);
    }
}
