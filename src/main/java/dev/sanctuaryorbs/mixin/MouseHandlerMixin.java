// SPDX-License-Identifier: GPL-3.0-only
// Adapted from MicrocontrollersDev/Better-Screens, commit 3c6f994.
// Cursor behavior originates in nea89o/Firmament; protection in MoulberrysTweaks.
// See THIRD_PARTY_NOTICES.md for attribution and adaptation details.
package dev.sanctuaryorbs.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
// #if CHEAT
import dev.sanctuaryorbs.dungeon.ManualLeap;
// #endif
import dev.sanctuaryorbs.esp.EspShortcut;
import dev.sanctuaryorbs.ui.ScreenTweaks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
    @Shadow private double xpos;
    @Shadow private double ypos;
    @Unique private double lus$oldX, lus$oldY;

    @Inject(
            method = "grabMouse",
            at =
                    @At(
                            value = "FIELD",
                            target = "Lnet/minecraft/client/MouseHandler;mouseGrabbed:Z",
                            opcode = Opcodes.PUTFIELD))
    private void lus$remember(CallbackInfo ci) {
        lus$oldX = xpos;
        lus$oldY = ypos;
    }

    @WrapOperation(
            method = "grabMouse",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/mojang/blaze3d/platform/InputConstants;grabMouse(Lcom/mojang/blaze3d/platform/Window;DD)V"))
    private void lus$grab(Window window, double x, double y, Operation<Void> original) {
        if (ScreenTweaks.cursorEnabled())
            ScreenTweaks.CURSOR.save(lus$oldX, lus$oldY, x, y, System.nanoTime());
        else ScreenTweaks.CURSOR.clear();
        original.call(window, x, y);
    }

    @WrapOperation(
            method = "releaseMouse",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/mojang/blaze3d/platform/InputConstants;releaseMouse(Lcom/mojang/blaze3d/platform/Window;DD)V"))
    private void lus$release(Window window, double x, double y, Operation<Void> original) {
        var restored =
                ScreenTweaks.cursorEnabled()
                        ? ScreenTweaks.CURSOR.take(
                                x, y, System.nanoTime(), ScreenTweaks.config().cursorResetMillis)
                        : null;
        if (restored != null) {
            x = restored.x();
            y = restored.y();
            xpos = x;
            ypos = y;
        } else ScreenTweaks.CURSOR.clear();
        original.call(window, x, y);
    }

    @Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
    private void lus$leapMouse(long window, MouseButtonInfo info, int action, CallbackInfo ci) {
        var mc = Minecraft.getInstance();
        if (window != mc.getWindow().handle()) return;
        var event = new MouseButtonEvent(mc.mouseHandler.xpos(), mc.mouseHandler.ypos(), info);
        if (dev.sanctuaryorbs.storage.ContainerFeatures.mouse(event, action)
                || EspShortcut.mouse(event, action)
                // #if CHEAT
                || ManualLeap.mouse(event, action)
                || dev.sanctuaryorbs.hotkeys.CommandHotkeys.mouse(event, action)
        // #endif
        ) ci.cancel();
    }
}
