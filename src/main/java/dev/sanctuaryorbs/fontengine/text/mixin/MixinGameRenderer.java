/*
 * Modern UI.
 * Copyright (C) 2019-2023 BloCamLimb. All rights reserved.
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

import dev.sanctuaryorbs.fontengine.text.TextLayoutEngine;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Transition if we are rendering 3D world or 2D.
 */
@Mixin(GameRenderer.class)
public class MixinGameRenderer {

    @Inject(method = "render", at = @At("TAIL"))
    private void lus$finishFrame(DeltaTracker deltaTracker, boolean renderLevel, CallbackInfo ci) {
        dev.sanctuaryorbs.fontengine.text.GlyphManager.getInstance().onEndRenderTick();
    }

    /*@Inject(method = "preloadUiShader", at = @At("TAIL"))
    private void onPreloadUiShader(ResourceProvider vanillaProvider, CallbackInfo ci) {
        TextRenderType.preloadShaders();
    }*/

    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void renderLevelStart(DeltaTracker deltaTracker, CallbackInfo ci) {
        TextLayoutEngine.sCurrentInWorldRendering = true;
    }

    @Inject(method = "renderLevel", at = @At("TAIL"))
    private void renderLevelEnd(DeltaTracker deltaTracker, CallbackInfo ci) {
        TextLayoutEngine.sCurrentInWorldRendering = false;
    }
}
