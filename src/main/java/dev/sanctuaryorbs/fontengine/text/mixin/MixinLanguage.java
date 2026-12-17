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

import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;

@Mixin(Language.class)
public abstract class MixinLanguage {

    @Shadow
    public abstract FormattedCharSequence getVisualOrder(FormattedText text);

    /**
     * @author BloCamLimb
     * @reason Modern Text Engine
     */
    @Overwrite
    public List<FormattedCharSequence> getVisualOrder(@Nonnull List<FormattedText> texts) {
        List<FormattedCharSequence> list = new ArrayList<>(texts.size());
        for (FormattedText text : texts) {
            list.add(this.getVisualOrder(text));
        }
        return list;
    }
}
