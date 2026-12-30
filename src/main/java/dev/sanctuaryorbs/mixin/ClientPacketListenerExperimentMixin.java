package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.automation.AutoExperiments;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Preserve server facts before memory overlays cancel covered-card packets. */
@Mixin(value = ClientPacketListener.class, priority = 2000)
public abstract class ClientPacketListenerExperimentMixin {
    @Inject(method = "handleContainerSetSlot", at = @At("HEAD"))
    private void lus$slot(ClientboundContainerSetSlotPacket packet, CallbackInfo ci) {
        if (Minecraft.getInstance().isSameThread())
            AutoExperiments.receivedSlot(
                    packet.getContainerId(), packet.getSlot(), packet.getItem());
    }

    @Inject(method = "handleContainerContent", at = @At("HEAD"))
    private void lus$content(ClientboundContainerSetContentPacket packet, CallbackInfo ci) {
        if (Minecraft.getInstance().isSameThread())
            AutoExperiments.receivedContent(packet.containerId(), packet.items());
    }
}
