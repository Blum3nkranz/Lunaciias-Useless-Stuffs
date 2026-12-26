package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.dungeon.ManualLeap;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class LeapScreenMixin {
    @Inject(method = "setScreen", at = @At("HEAD"))
    private void lus$leapScreen(Screen screen, CallbackInfo ci) {
        ManualLeap.screenChanged(screen);
    }
}
