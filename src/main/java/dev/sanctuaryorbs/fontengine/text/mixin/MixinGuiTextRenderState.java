/*
 * Modern UI.
 * Copyright (C) 2025 BloCamLimb. All rights reserved.
 *
 * Modern UI is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 3 of the License, or (at your option) any later version.
 *
 * Modern UI is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with Modern UI. If not, see <https://www.gnu.org/licenses/>.
 */

// Adapted for LUS on 2026-10-13: standalone text-only lifecycle, relocated namespace,
// Chinese/Latin font selection and Minecraft 26.1.2 integration. See THIRD_PARTY_NOTICES.md.
package dev.sanctuaryorbs.fontengine.text.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import icyllis.modernui.graphics.MathUtil;
import dev.sanctuaryorbs.fontengine.text.ModernTextRenderer;
import dev.sanctuaryorbs.fontengine.text.TextLayout;
import dev.sanctuaryorbs.fontengine.text.TextLayoutEngine;
import dev.sanctuaryorbs.fontengine.text.TextRenderType;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GuiTextRenderState.class)
public class MixinGuiTextRenderState {

    @Shadow
    @Final
    public Matrix3x2fc pose;

    @WrapOperation(method = "ensurePrepared",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Font;prepareText" +
                    "(Lnet/minecraft/util/FormattedCharSequence;FFIZZI)Lnet/minecraft/client/gui/Font$PreparedText;"))
    private Font.PreparedText onPrepareText(Font font, FormattedCharSequence text,
                                            float x, float y, int color, boolean dropShadow,
                                            boolean includeEmpty, int backgroundColor,
                                            Operation<Font.PreparedText> original) {
        TextLayout layout = TextLayoutEngine.getInstance().lookupFormattedLayout(text);
        Matrix3x2fc ctm = pose;
        int mode;
        boolean isPureTranslation;
        if (!MathUtil.isApproxZero(ctm.m01()) ||
                !MathUtil.isApproxZero(ctm.m10()) ||
                !MathUtil.isApproxEqual(ctm.m00(), 1.0f) ||
                !MathUtil.isApproxEqual(ctm.m11(), 1.0f)) {
            isPureTranslation = false;
            if (ModernTextRenderer.sComputeDeviceFontSize &&
                    MathUtil.isApproxZero(ctm.m01()) &&
                    MathUtil.isApproxZero(ctm.m10()) &&
                    MathUtil.isApproxEqual(ctm.m00(), ctm.m11())) {
                mode = TextRenderType.MODE_UNIFORM_SCALE;
            } else if (ModernTextRenderer.sAllowSDFTextIn2D) {
                mode = TextRenderType.MODE_SDF_FILL;
            } else {
                mode = TextRenderType.MODE_NORMAL;
            }
        } else {
            mode = TextRenderType.MODE_NORMAL;
            isPureTranslation = true;
        }
        // compute exact font size and position
        float uniformScale = 1;
        float xAdj = 0, yAdj = 0;
        if (ModernTextRenderer.sComputeDeviceFontSize &&
                (isPureTranslation || mode == TextRenderType.MODE_UNIFORM_SCALE)) {
            // uniform scale case
            // extract the translation vector for snapping to pixel grid
            xAdj = ctm.m20() / ctm.m00();
            yAdj = ctm.m21() / ctm.m11();
            // total scale
            uniformScale = ctm.m00();
            if (MathUtil.isApproxEqual(uniformScale, 1)) {
                mode = TextRenderType.MODE_NORMAL;
            } else {
                float upperLimit = Math.max(1.0f,
                        (float) TextLayoutEngine.sMinPixelDensityForSDF / layout.getCreatedResLevel());
                if (uniformScale <= upperLimit) {
                    // uniform scale smaller and not too large
                    mode = TextRenderType.MODE_UNIFORM_SCALE;
                } else {
                    mode = ModernTextRenderer.sAllowSDFTextIn2D ? TextRenderType.MODE_SDF_FILL : TextRenderType.MODE_NORMAL;
                }
            }
        }
        return layout.prepareTextWithDensity(x, y, color, dropShadow, mode, uniformScale, backgroundColor, xAdj, yAdj);
    }
}
