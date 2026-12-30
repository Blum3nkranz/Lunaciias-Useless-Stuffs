package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.ui.GuiItemOpacity;
import dev.sanctuaryorbs.ui.UiOpacity;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiItemRenderState.class)
public abstract class GuiItemRenderStateMixin implements GuiItemOpacity {
    @Unique private int lus$tint;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void lus$captureOpacity(CallbackInfo ci) {
        lus$tint = UiOpacity.itemTint();
    }

    @Override
    public int lus$itemTint() {
        return lus$tint;
    }
}
