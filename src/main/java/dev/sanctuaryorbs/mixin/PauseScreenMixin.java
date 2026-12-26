// SPDX-License-Identifier: GPL-3.0-only
// Adapted from MicrocontrollersDev/Better-Screens, commit 3c6f994.
// Cursor behavior originates in nea89o/Firmament; protection in MoulberrysTweaks.
// See THIRD_PARTY_NOTICES.md for attribution and adaptation details.
package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.ui.ScreenTweaks;
import dev.sanctuaryorbs.ui.UiText;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PauseScreen.class)
public abstract class PauseScreenMixin extends Screen {
    protected PauseScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void lus$serverListButton(CallbackInfo ci) {
        if (ScreenTweaks.config().serverListButton
                && minecraft.getCurrentServer() != null
                && !minecraft.hasSingleplayerServer())
            addRenderableWidget(
                    Button.builder(
                                    UiText.of("screens.server_list"),
                                    b -> minecraft.gui.setScreen(new JoinMultiplayerScreen(this)))
                            .bounds(width - 110, 8, 102, 20)
                            .build());
    }
}
