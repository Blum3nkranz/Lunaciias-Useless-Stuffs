package dev.luslegitsmoke.mixin;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import dev.sanctuaryorbs.EditionSmoke;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(ChatComponent.class)
public class LocalMessagesMixin {
    @Inject(method="addClientSystemMessage",at=@At("HEAD"))
    private void observe(Component text,CallbackInfo ci){if(text.getString().startsWith("[LUS] "))EditionSmoke.localMessages.add(text.getString());}
}
