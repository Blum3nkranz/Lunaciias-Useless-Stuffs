package dev.sanctuaryorbs.mixin;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = LocalPlayer.class, priority = 900)
public abstract class LocalPlayerSignMixin {
    @Inject(method = "openTextEdit", at = @At("HEAD"), cancellable = true)
    private void lus$openTextEdit(SignBlockEntity sign, SignTextSlot slot, CallbackInfo ci) {
        if (dev.sanctuaryorbs.input.BetterInput.tryOpen(sign, slot)) {
            ci.cancel();
        }
    }
}
