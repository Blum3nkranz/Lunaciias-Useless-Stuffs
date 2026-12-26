// SPDX-License-Identifier: GPL-3.0-only
// Adapted from MicrocontrollersDev/Better-Screens, commit 3c6f994.
// Cursor behavior originates in nea89o/Firmament; protection in MoulberrysTweaks.
// See THIRD_PARTY_NOTICES.md for attribution and adaptation details.
package dev.sanctuaryorbs.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.sanctuaryorbs.ui.ScreenProtection;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LocalPlayer.class)
public abstract class ServerCloseScreenMixin {
    // Keep vanilla menu cleanup; suppress only the final UI dismissal for local screens.
    @WrapWithCondition(
            method = "clientSideCloseContainer",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/gui/Gui;setScreen(Lnet/minecraft/client/gui/screens/Screen;)V"))
    private boolean lus$keepLocalScreen(Gui gui, Screen next) {
        return !ScreenProtection.protects(gui.screen());
    }
}
