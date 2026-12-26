package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.storage.ContainerFeatures;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ContainerPacketMixin {
    @Inject(method = "handleContainerSetSlot", at = @At("RETURN"))
    private void lus$slot(ClientboundContainerSetSlotPacket p, CallbackInfo ci) {
        ContainerFeatures.updated(p.getContainerId(), false);
    }

    @Inject(method = "handleContainerContent", at = @At("RETURN"))
    private void lus$content(ClientboundContainerSetContentPacket p, CallbackInfo ci) {
        ContainerFeatures.updated(p.containerId());
    }
}
