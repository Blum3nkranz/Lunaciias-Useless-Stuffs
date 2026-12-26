package dev.sanctuaryorbs.mixin;

import com.mojang.blaze3d.Blaze3D;
import dev.sanctuaryorbs.core.WindowsUriOpener;
import java.net.URI;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Blaze3D.class)
public abstract class Blaze3DOpenUriMixin {
    @Inject(method = "openUri", at = @At("HEAD"), cancellable = true)
    private static void lus$windowsSafeOpenUri(URI uri, CallbackInfo ci) {
        if (WindowsUriOpener.tryOpen(uri)) {
            ci.cancel();
        }
    }
}
