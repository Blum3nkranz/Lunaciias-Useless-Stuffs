package dev.sanctuaryorbs.mixin;

// #if CHEAT
import dev.sanctuaryorbs.ManualLeap;
// #endif
import dev.sanctuaryorbs.EspShortcut;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class LeapMouseMixin {
    @Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
    private void lus$leapMouse(long window, MouseButtonInfo info, int action, CallbackInfo ci) {
        var mc = Minecraft.getInstance();
        if (window != mc.getWindow().handle()) return;
        var event = new MouseButtonEvent(mc.mouseHandler.xpos(), mc.mouseHandler.ypos(), info);
        if (dev.sanctuaryorbs.ContainerFeatures.mouse(event,action)||EspShortcut.mouse(event, action)
// #if CHEAT
 || ManualLeap.mouse(event, action)
// #endif
) ci.cancel();
    }
}
