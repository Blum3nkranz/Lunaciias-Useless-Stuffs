package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.input.BetterInput;
import dev.sanctuaryorbs.storage.ContainerFeatures;
import dev.sanctuaryorbs.storage.StorageOverlay;
// #if CHEAT
import dev.sanctuaryorbs.automation.AutoExperiments;
// #endif
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
    @Inject(method = "handleContainerInput", at = @At("RETURN"))
    private void lus$cachePredictedContents(
            int container,
            int slot,
            int button,
            ContainerInput type,
            Player player,
            CallbackInfo ci) {
        // Successful vanilla predictions need not be echoed by the server. Store removals and
        // insertions immediately; subsequent authoritative slot/content packets overwrite them.
        if (player.containerMenu.containerId == container) StorageOverlay.updated();
    }

    @Inject(method = "handleContainerInput", at = @At("HEAD"), cancellable = true)
    private void lus$manual(
            int container,
            int slot,
            int button,
            ContainerInput type,
            Player player,
            CallbackInfo ci) {
        if (StorageOverlay.active() && slot >= 0 && !StorageOverlay.slotInteractive(slot)) {
            ci.cancel();
            return;
        }
        BetterInput.onContainerSlotClick(
                net.minecraft.client.Minecraft.getInstance().gui.screen(), slot);
        ContainerFeatures.manualClick();
        // #if CHEAT
        AutoExperiments.manualSlot(slot, button, type);
        // #endif
    }
}
