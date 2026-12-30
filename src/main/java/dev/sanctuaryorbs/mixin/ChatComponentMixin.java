package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.chat.ChatHistory;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** After native filtering and mod transformations, without intercepting actionbar or reflow. */
@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {
    @Inject(method = "addMessageToQueue", at = @At("TAIL"))
    private void lus$history(GuiMessage message, CallbackInfo ci) {
        ChatHistory.capture(message);
    }
}
