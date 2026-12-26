package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.hud.InventoryHudRenderer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public abstract class HudTooltipMixin {
    // ScreenEvents.afterExtract is too late: Minecraft has already consumed deferred tooltips.
    @Inject(
            method = "extractRenderStateWithTooltipAndSubtitles",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/gui/GuiGraphicsExtractor;extractDeferredElements(IIF)V"))
    private void lus$tooltip(GuiGraphicsExtractor g, int x, int y, float delta, CallbackInfo ci) {
        InventoryHudRenderer.screenTooltip((Screen) (Object) this, g, x, y);
        dev.sanctuaryorbs.itemlist.ItemListOverlay.renderTooltip((Screen) (Object) this, g, x, y);
    }
}
