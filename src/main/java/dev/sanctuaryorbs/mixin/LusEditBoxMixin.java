package dev.sanctuaryorbs.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import dev.sanctuaryorbs.ui.NvgUi;
import dev.sanctuaryorbs.ui.UiTheme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.resources.Identifier;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Replace only LUS text field backgrounds; vanilla cursor, selection, IME and padding remain
 * intact.
 */
@Mixin(EditBox.class)
public abstract class LusEditBoxMixin {
    @WrapOperation(
            method = "extractWidgetRenderState",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void lus$roundedField(
            GuiGraphicsExtractor g,
            RenderPipeline pipeline,
            Identifier sprite,
            int x,
            int y,
            int w,
            int h,
            Operation<Void> original) {
        if ((Object) this instanceof UiTheme.RoundedEditBox) {
            NvgUi.rounded(g, x, y, w, h, UiTheme.rounding, UiTheme.SIDE);
            NvgUi.border(
                    g,
                    x,
                    y,
                    w,
                    h,
                    ((EditBox) (Object) this).isFocused() ? UiTheme.ACCENT : UiTheme.BORDER);
        } else original.call(g, pipeline, sprite, x, y, w, h);
    }
}
