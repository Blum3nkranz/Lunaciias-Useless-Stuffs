package dev.sanctuaryorbs.mixin;

// #if CHEAT
import dev.sanctuaryorbs.dungeon.ManualLeap;
// #endif
import dev.sanctuaryorbs.esp.EspShortcut;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void lus$leapKey(long window, int action, KeyEvent event, CallbackInfo ci) {
        if (window == Minecraft.getInstance().getWindow().handle()
                && (dev.sanctuaryorbs.storage.ContainerFeatures.key(event, action)
                        || EspShortcut.key(event, action)
                        // #if CHEAT
                        || ManualLeap.key(event, action)
                        || dev.sanctuaryorbs.hotkeys.CommandHotkeys.key(event, action)
                // #endif
                )) ci.cancel();
    }
}
