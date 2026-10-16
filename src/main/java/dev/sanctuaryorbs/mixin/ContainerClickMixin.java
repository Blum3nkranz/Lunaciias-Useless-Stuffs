package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.*;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiPlayerGameMode.class)
public abstract class ContainerClickMixin {
    @Inject(method="handleContainerInput",at=@At("HEAD"),cancellable=true)
    private void lus$manual(int container,int slot,int button,ContainerInput type,Player player,CallbackInfo ci){
        if(StorageOverlay.active()&&slot>=0&&!StorageOverlay.slotInteractive(slot)){ci.cancel();return;}
        ContainerFeatures.manualClick();
// #if CHEAT
        AutoExperiments.manualSlot(slot,button,type);
// #endif
    }
}
