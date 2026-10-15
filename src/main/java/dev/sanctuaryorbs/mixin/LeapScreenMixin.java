package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.ManualLeap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class LeapScreenMixin {
    @Inject(method = "setScreen", at = @At("HEAD"))
    private void lus$leapScreen(Screen screen, CallbackInfo ci) { ManualLeap.screenChanged(screen); if(screen!=null)dev.sanctuaryorbs.FishingHelper.pause(); }
}
