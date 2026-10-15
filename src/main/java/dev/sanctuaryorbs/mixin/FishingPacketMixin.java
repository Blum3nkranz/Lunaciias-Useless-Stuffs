package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.FishingHelper;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class FishingPacketMixin {
    @Inject(method="handleMovePlayer",at=@At("RETURN"))
    private void lus$serverPosition(ClientboundPlayerPositionPacket packet,CallbackInfo ci){FishingHelper.serverPosition();}
    @Inject(method="handleMoveEntity",at=@At("RETURN"))
    private void lus$hookMove(ClientboundMoveEntityPacket packet,CallbackInfo ci){FishingHelper.moved(packet);}
    @Inject(method="setTitleText",at=@At("RETURN"))
    private void lus$fishTitle(ClientboundSetTitleTextPacket packet,CallbackInfo ci){FishingHelper.title(packet.text());}
    @Inject(method="setSubtitleText",at=@At("RETURN"))
    private void lus$fishSubtitle(ClientboundSetSubtitleTextPacket packet,CallbackInfo ci){FishingHelper.title(packet.text());}
}
