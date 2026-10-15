package dev.lussmoke.mixin;
import net.minecraft.client.multiplayer.ClientPacketListener;
import dev.sanctuaryorbs.DiscoverySmoke;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Test-only sink: no command from this fixture is allowed onto the network. */
@Mixin(ClientPacketListener.class)
public class DiscoveryCommandMixin {
    @Inject(method="sendCommand",at=@At("HEAD"),cancellable=true)
    private void intercept(String command,CallbackInfo ci){if(DiscoverySmoke.armed)DiscoverySmoke.commands.add(command);ci.cancel();}
}
