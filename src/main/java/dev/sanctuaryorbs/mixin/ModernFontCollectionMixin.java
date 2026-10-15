package dev.sanctuaryorbs.mixin;
import java.util.List;
import icyllis.modernui.graphics.text.FontFamily;
import dev.sanctuaryorbs.ModernFontBridge;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets="icyllis.modernui.graphics.text.FontCollection",remap=false)
public abstract class ModernFontCollectionMixin {
    @Inject(method="getFamilyForChar",at=@At("HEAD"),cancellable=true)
    private void lus$chooseScript(int cp,int variation,CallbackInfoReturnable<List<FontFamily>> cir){
        if((Object)this instanceof ModernFontBridge.SplitCollection split){var fonts=split.preferred(cp,variation);if(fonts!=null)cir.setReturnValue(fonts);}
    }
}
