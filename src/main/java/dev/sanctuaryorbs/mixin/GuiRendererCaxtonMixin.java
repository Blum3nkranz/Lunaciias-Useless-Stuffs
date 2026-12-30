package dev.sanctuaryorbs.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.sanctuaryorbs.core.CaxtonChromaCompat;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = GuiRenderer.class, priority = 2000)
public abstract class GuiRendererCaxtonMixin {
    @WrapOperation(
            method = "addElementToMesh",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/renderer/state/gui/GuiElementRenderState;pipeline()Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;"))
    private RenderPipeline lus$caxtonChromaPipeline(
            GuiElementRenderState state, Operation<RenderPipeline> original) {
        return CaxtonChromaCompat.resolve(state, original.call(state));
    }
}
