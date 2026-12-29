package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.mining.GlaciteVeinFeature;
import dev.sanctuaryorbs.mining.HollowsScanner;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class HollowsPacketMixin {
    @Inject(method = "handleBlockUpdate", at = @At("RETURN"))
    private void lus$blockChanged(ClientboundBlockUpdatePacket packet, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread()) return;
        var p = packet.getPos();
        HollowsScanner.changed(p.getX() >> 4, p.getZ() >> 4);
        GlaciteVeinFeature.onBlockChanged(p);
    }

    @Inject(method = "handleChunkBlocksUpdate", at = @At("RETURN"))
    private void lus$sectionChanged(ClientboundSectionBlocksUpdatePacket packet, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread()) return;
        packet.runUpdates((p, state) -> {
            HollowsScanner.changed(p.getX() >> 4, p.getZ() >> 4);
            GlaciteVeinFeature.onBlockChanged(p);
        });
    }
}
