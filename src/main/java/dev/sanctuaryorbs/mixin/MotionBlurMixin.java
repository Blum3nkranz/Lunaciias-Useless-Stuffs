package dev.sanctuaryorbs.mixin;
import dev.sanctuaryorbs.MotionBlur;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(GameRenderer.class)
public abstract class MotionBlurMixin {
    @Inject(method="render",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/render/GuiRenderer;render(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V"))
    private void lus$blur(DeltaTracker delta,boolean renderLevel,CallbackInfo ci){MotionBlur.render(renderLevel);}
    @Inject(method="close",at=@At("HEAD"))
    private void lus$close(CallbackInfo ci){MotionBlur.reset();}
}
