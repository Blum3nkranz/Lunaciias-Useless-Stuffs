package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.storage.StorageOverlay;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 26.1.2 extracts the chest background separately from container contents. */
@Mixin(value = ContainerScreen.class, priority = 2100)
public abstract class StorageBackgroundMixin {
    @Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
    private void lus$background(
            GuiGraphicsExtractor graphics, int x, int y, float delta, CallbackInfo ci) {
        if (StorageOverlay.active()) ci.cancel();
    }
}
