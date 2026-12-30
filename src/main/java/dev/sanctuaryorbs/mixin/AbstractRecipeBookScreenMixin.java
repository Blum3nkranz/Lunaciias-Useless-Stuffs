package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.storage.InventorySearch;
import dev.sanctuaryorbs.storage.StorageOverlay;
import dev.sanctuaryorbs.itemlist.ItemListOverlay;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.input.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

/**
 * Recipe-book screens bypass AbstractContainerScreen.extractRenderState and consume input first.
 */
@Mixin(AbstractRecipeBookScreen.class)
public abstract class AbstractRecipeBookScreenMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void lus$search(GuiGraphicsExtractor g, int x, int y, float delta, CallbackInfo ci) {
        InventorySearch.render(g, x, y, delta);
        if (!StorageOverlay.active())
            ItemListOverlay.render((Screen) (Object) this, g, x, y, delta);
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void lus$key(KeyEvent e, CallbackInfoReturnable<Boolean> cir) {
        if (InventorySearch.key(e) || ItemListOverlay.key((Screen) (Object) this, e))
            cir.setReturnValue(true);
    }

    @Inject(method = "charTyped", at = @At("HEAD"), cancellable = true)
    private void lus$char(CharacterEvent e, CallbackInfoReturnable<Boolean> cir) {
        if (InventorySearch.character(e) || ItemListOverlay.character((Screen) (Object) this, e))
            cir.setReturnValue(true);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void lus$click(MouseButtonEvent e, boolean twice, CallbackInfoReturnable<Boolean> cir) {
        if (InventorySearch.click(e, twice)
                || ItemListOverlay.click((Screen) (Object) this, e, twice))
            cir.setReturnValue(true);
    }

    @Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
    private void lus$drag(
            MouseButtonEvent e, double dx, double dy, CallbackInfoReturnable<Boolean> cir) {
        if (ItemListOverlay.drag((Screen) (Object) this, e)) cir.setReturnValue(true);
    }
}
