package dev.lussmoke.mixin;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import dev.sanctuaryorbs.DiscoverySmoke;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(ChatComponent.class)
public class DiscoveryLocalMixin {
    @Inject(method="addClientSystemMessage",at=@At("HEAD"))
    private void observe(Component text,CallbackInfo ci){if(DiscoverySmoke.armed&&text.getString().startsWith("[LUS] "))DiscoverySmoke.local.add(text.getString());}
}
