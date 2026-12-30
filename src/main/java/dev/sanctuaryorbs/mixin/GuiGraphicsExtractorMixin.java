package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.ui.UiOpacity;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Tint only the terminal native submissions, avoiding alpha multiplication twice. */
@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiGraphicsExtractorMixin {
    @ModifyVariable(method = "innerFill", at = @At("HEAD"), argsOnly = true, index = 7)
    private int lus$fill(int color) {
        return UiOpacity.color(color);
    }

    @ModifyVariable(method = "innerFill", at = @At("HEAD"), argsOnly = true, index = 8)
    private Integer lus$gradient(Integer color) {
        return color == null ? null : UiOpacity.color(color);
    }

    @ModifyVariable(
            method =
                    "innerBlit(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Lcom/mojang/renderpearl/api/textures/GpuSampler;IIIIFFFFI)V",
            at = @At("HEAD"),
            argsOnly = true,
            index = 12)
    private int lus$sprite(int color) {
        return UiOpacity.color(color);
    }
}
