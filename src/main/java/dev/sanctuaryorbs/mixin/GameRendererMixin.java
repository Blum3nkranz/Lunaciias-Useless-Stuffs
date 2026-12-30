package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.ui.MotionBlur;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(
            method = "render",
            at =
                    @At(
                            value = "INVOKE",
                            target = "Lnet/minecraft/client/gui/render/GuiRenderer;render()V"))
    private void lus$blur(CallbackInfo ci) {
        MotionBlur.render(((GameRenderer) (Object) this).gameRenderState().shouldRenderLevel);
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void lus$close(CallbackInfo ci) {
        MotionBlur.reset();
    }
}
