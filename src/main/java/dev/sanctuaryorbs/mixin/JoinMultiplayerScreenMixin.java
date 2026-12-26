// SPDX-License-Identifier: GPL-3.0-only
// Adapted from MicrocontrollersDev/Better-Screens, commit 3c6f994.
// Cursor behavior originates in nea89o/Firmament; protection in MoulberrysTweaks.
// See THIRD_PARTY_NOTICES.md for attribution and adaptation details.
package dev.sanctuaryorbs.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import dev.sanctuaryorbs.ui.ScreenTweaks;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.multiplayer.*;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(JoinMultiplayerScreen.class)
public abstract class JoinMultiplayerScreenMixin extends Screen {
    @Shadow @Final private Screen lastScreen;

    protected JoinMultiplayerScreenMixin(Component title) {
        super(title);
    }

    @WrapOperation(
            method = "refreshServerList",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/gui/Gui;setScreen(Lnet/minecraft/client/gui/screens/Screen;)V"))
    private void lus$keepScroll(Gui gui, Screen next, Operation<Void> original) {
        double position = ((JoinMultiplayerScreenAccessor) this).lus$list().scrollAmount();
        original.call(gui, next);
        if (ScreenTweaks.config().keepServerScroll && next instanceof JoinMultiplayerScreen)
            ((JoinMultiplayerScreenAccessor) next).lus$list().setScrollAmount(position);
    }

    @Inject(method = "join", at = @At("HEAD"))
    private void lus$leavePreviousServer(ServerData server, CallbackInfo ci) {
        if (minecraft.level != null && !minecraft.hasSingleplayerServer())
            minecraft.disconnectFromWorld(Component.empty());
    }

    @Inject(method = "onClose", at = @At("HEAD"), cancellable = true)
    private void lus$validReturnScreen(CallbackInfo ci) {
        if (lastScreen instanceof PauseScreen && minecraft.level == null) {
            minecraft.gui.setScreen(new TitleScreen());
            ci.cancel();
        }
    }
}
