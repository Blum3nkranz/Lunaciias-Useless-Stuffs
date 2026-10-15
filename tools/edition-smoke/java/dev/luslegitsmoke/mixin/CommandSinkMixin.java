package dev.luslegitsmoke.mixin;
import net.minecraft.client.multiplayer.ClientPacketListener;
import dev.sanctuaryorbs.EditionSmoke;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Test-only sink: no command from this fixture is allowed onto the network. */
@Mixin(ClientPacketListener.class)
public class CommandSinkMixin {
    @Inject(method="sendCommand",at=@At("HEAD"),cancellable=true)
    private void intercept(String command,CallbackInfo ci){EditionSmoke.commands.add(command);ci.cancel();}
}
