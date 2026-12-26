package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.OrbHudClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Observes raw actionbar packets directly on the client thread so modern servers sending {@link
 * ClientboundSetActionBarTextPacket} (which bypasses Fabric's ALLOW_GAME event) and servers where
 * another mod cancels ALLOW_GAME still feed Better Hotbar stats.
 */
@Mixin(ClientPacketListener.class)
public abstract class ActionBarPacketMixin {
    @Inject(method = "setActionBarText", at = @At("HEAD"))
    private void lus$observeActionBarText(
            ClientboundSetActionBarTextPacket packet, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread()) return;
        OrbHudClient.observeActionBar(packet.text());
    }

    @Inject(method = "handleSystemChat", at = @At("HEAD"))
    private void lus$observeSystemOverlay(ClientboundSystemChatPacket packet, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread()) return;
        if (packet.overlay()) {
            OrbHudClient.observeActionBar(packet.content());
        }
    }
}
