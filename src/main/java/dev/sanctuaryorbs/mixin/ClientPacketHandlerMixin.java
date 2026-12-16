// SPDX-License-Identifier: GPL-3.0-only
// Adapted from MicrocontrollersDev/Better-Screens, commit 3c6f994.
// Cursor behavior originates in nea89o/Firmament; protection in MoulberrysTweaks.
// See THIRD_PARTY_NOTICES.md for attribution and adaptation details.
package dev.sanctuaryorbs.mixin;

import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.sanctuaryorbs.ScreenProtection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketHandlerMixin {
    @Inject(method="handleOpenScreen",at=@At(value="INVOKE",target="Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V",shift=At.Shift.AFTER))
    private void lus$capture(ClientboundOpenScreenPacket packet,CallbackInfo ci,@Share("lusOldScreen") LocalRef<Screen> old){
        var screen=Minecraft.getInstance().gui.screen();if(ScreenProtection.protects(screen))old.set(screen);
    }
    @Inject(method="handleOpenScreen",at=@At("RETURN"))
    private void lus$restore(ClientboundOpenScreenPacket packet,CallbackInfo ci,@Share("lusOldScreen") LocalRef<Screen> old){
        var mc=Minecraft.getInstance();var previous=old.get();
        if(previous!=null&&previous!=mc.gui.screen()&&ScreenProtection.protects(previous)&&mc.gui.screen() instanceof AbstractContainerScreen<?> container&&container.shouldCloseOnEsc()){
            container.onClose(); // Tell the server this newly offered menu was closed.
            if(mc.gui.screen()==null)mc.gui.setScreen(previous);
        }
    }
}
