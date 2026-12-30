package dev.sanctuaryorbs.mixin;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.frontend.FrontendRenderPass;
import com.mojang.renderpearl.frontend.FrontendRenderPipeline;
import dev.sanctuaryorbs.core.CaxtonChromaCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Binds Caxton's UnitRangeU buffer when non-GuiRenderer passes (e.g. Essential UFontRenderer)
 * render Caxton MSDF glyphs.
 */
@Mixin(FrontendRenderPass.class)
public abstract class FrontendRenderPassMixin {
    @Shadow private FrontendRenderPipeline boundPipeline;

    @Shadow
    public abstract void setUniform(String name, GpuBuffer buffer);

    @Inject(
            method =
                    "setUniform(Ljava/lang/String;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Lcom/mojang/renderpearl/api/textures/GpuSampler;)V",
            at = @At("TAIL"))
    private void lus$bindCaxtonUnitRange(
            String name, GpuTextureView textureView, GpuSampler sampler, CallbackInfo ci) {
        if (textureView == null || !"Sampler0".equals(name)) return;
        if (boundPipeline != null && !boundPipeline.uniformIndices().containsKey("UnitRangeU"))
            return;
        GpuBuffer unitRange = CaxtonChromaCompat.unitRangeFor(textureView);
        if (unitRange != null) {
            this.setUniform("UnitRangeU", unitRange);
        }
    }
}
