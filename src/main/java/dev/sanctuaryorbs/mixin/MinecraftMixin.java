package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.automation.AutoClicker;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void lus$attack(CallbackInfoReturnable<Boolean> cir) {
        if (AutoClicker.suppresses(0)) {
            cir.setReturnValue(false);
            return;
        }
        dev.sanctuaryorbs.slayer.BlazeDaggerHelper.onAttack();
    }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void lus$use(CallbackInfo ci) {
        if (AutoClicker.suppresses(1)) {
            ci.cancel();
            return;
        }
        if (dev.sanctuaryorbs.slayer.BlazeDaggerHelper.onStartUseItem()) {
            ci.cancel();
            return;
        }
        dev.sanctuaryorbs.mining.PickaxeAbilityFeature.onRightClickUse();
    }
}
