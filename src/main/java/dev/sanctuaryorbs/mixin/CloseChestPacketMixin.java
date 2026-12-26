package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.dungeon.AutoCloseChest;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class CloseChestPacketMixin {
    @Inject(method = "handleOpenScreen", at = @At("HEAD"), cancellable = true)
    private void lus$autoCloseChest(ClientboundOpenScreenPacket packet, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread()) return;
        if (AutoCloseChest.tryClose(packet)) ci.cancel();
    }

    @Inject(method = "handleContainerContent", at = @At("HEAD"))
    private void lus$alertChestContent(
            ClientboundContainerSetContentPacket packet, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread()) return;
        AutoCloseChest.onContainerContent(packet);
    }

    @Inject(method = "handleContainerSetSlot", at = @At("HEAD"))
    private void lus$alertChestSlot(ClientboundContainerSetSlotPacket packet, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread()) return;
        AutoCloseChest.onContainerSlot(packet);
    }
}
