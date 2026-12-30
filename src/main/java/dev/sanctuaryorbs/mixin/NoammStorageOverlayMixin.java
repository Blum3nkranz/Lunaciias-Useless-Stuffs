package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.storage.StorageOverlay;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Optional presentation arbitration; never changes Noamm's feature or saved settings. */
@Pseudo
@Mixin(
        targets = "com.github.noamm9.features.impl.general.storageoverlay.StorageOverlay",
        remap = false)
public abstract class NoammStorageOverlayMixin {
    @Inject(
            method = "onScreenChange",
            at = @At("HEAD"),
            cancellable = true,
            require = 0,
            remap = false)
    private static void lus$ownIncoming(
            Screen previous, Screen incoming, CallbackInfoReturnable<Screen> cir) {
        if (StorageOverlay.owns(incoming)) cir.setReturnValue(null);
    }

    @Inject(method = "activeFor", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void lus$ownContainer(
            ContainerScreen screen, CallbackInfoReturnable<Object> cir) {
        if (StorageOverlay.owns(screen)) cir.setReturnValue(null);
    }

    @Inject(method = "isActive", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void lus$inactive(CallbackInfoReturnable<Boolean> cir) {
        if (StorageOverlay.active()) cir.setReturnValue(false);
    }
}
