package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.hud.InventoryHudRenderer;
import dev.sanctuaryorbs.storage.ContainerFeatures;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ContainerPacketMixin {
    @Inject(method = "handleContainerSetSlot", at = @At("RETURN"))
    private void lus$slot(ClientboundContainerSetSlotPacket p, CallbackInfo ci) {
        if (p.getContainerId() == 0) InventoryHudRenderer.snapshotPlayerArmor();
        ContainerFeatures.updated(p.getContainerId(), false);
    }

    @Inject(method = "handleContainerContent", at = @At("RETURN"))
    private void lus$content(ClientboundContainerSetContentPacket p, CallbackInfo ci) {
        if (p.containerId() == 0) InventoryHudRenderer.snapshotPlayerArmor();
        ContainerFeatures.updated(p.containerId());
    }

    @Inject(method = "handleSetEquipment", at = @At("HEAD"))
    private void lus$beforeEquipment(ClientboundSetEquipmentPacket packet, CallbackInfo ci) {
        var mc = Minecraft.getInstance();
        if (!mc.isSameThread() || mc.player == null) return;
        if (packet.getEntity() == mc.player.getId()) {
            InventoryHudRenderer.snapshotPlayerArmor();
        }
    }
}
