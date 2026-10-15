/*
 * Modern UI.
 * Copyright (C) 2019-2022 BloCamLimb. All rights reserved.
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

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.SequencedMap;

/**
 * Handle deferred rendering and transparency sorting (painter's algorithm).
 */
@Mixin(MultiBufferSource.BufferSource.class)
public interface AccessBufferSource {

    @Accessor("fixedBuffers")
    SequencedMap<RenderType, ByteBufferBuilder> getFixedBuffers();
}
