package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.storage.ContainerFeatures;
import dev.sanctuaryorbs.storage.InventorySearch;
import dev.sanctuaryorbs.storage.StorageOverlay;
// #if CHEAT
import dev.sanctuaryorbs.automation.AutoExperiments;
// #endif
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

/**
 * Higher priority than Noamm's container overlay: only cancels while LUS owns this storage screen.
 */
@Mixin(value = AbstractContainerScreen.class, priority = 2100)
public abstract class AbstractContainerScreenMixin extends Screen {
    protected AbstractContainerScreenMixin(Component title) {
        super(title);
    }

    @Shadow protected Slot hoveredSlot;
    @Shadow protected boolean isQuickCrafting;

    @Unique
    private AbstractContainerScreen<?> lus$self() {
        return (AbstractContainerScreen<?>) (Object) this;
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void lus$storage(GuiGraphicsExtractor g, int x, int y, float delta, CallbackInfo ci) {
        if (StorageOverlay.active()) {
            hoveredSlot = StorageOverlay.hovered(lus$self(), x, y);
            StorageOverlay.render(lus$self(), g, x, y, delta);
            ci.cancel();
        }
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void lus$search(GuiGraphicsExtractor g, int x, int y, float delta, CallbackInfo ci) {
        InventorySearch.render(g, x, y, delta);
        if (!StorageOverlay.active())
            dev.sanctuaryorbs.itemlist.ItemListOverlay.render(lus$self(), g, x, y, delta);
        // #if CHEAT
        AutoExperiments.render(lus$self(), g, x, y);
        // #endif
    }

    @Inject(method = "extractContents", at = @At("TAIL"))
    private void lus$invButtons(
            GuiGraphicsExtractor g, int x, int y, float delta, CallbackInfo ci) {
        if (!StorageOverlay.active())
            dev.sanctuaryorbs.invbuttons.InvButtonsOverlay.render(lus$self(), g, x, y);
    }

    @Inject(method = "extractSlot", at = @At("TAIL"))
    private void lus$match(GuiGraphicsExtractor g, Slot slot, int x, int y, CallbackInfo ci) {
        InventorySearch.highlight(g, slot.getItem(), slot.x, slot.y);
    }

    @Inject(method = "getHoveredSlot", at = @At("HEAD"), cancellable = true)
    private void lus$hover(double x, double y, CallbackInfoReturnable<Slot> cir) {
        if (StorageOverlay.active()) cir.setReturnValue(StorageOverlay.hovered(lus$self(), x, y));
        else if (InventorySearch.hit(x, y)
                || dev.sanctuaryorbs.itemlist.ItemListOverlay.hit(lus$self(), x, y)
                || dev.sanctuaryorbs.invbuttons.InvButtonsOverlay.hit(lus$self(), x, y))
            cir.setReturnValue(null);
    }

    @Inject(
            method = "isHovering(Lnet/minecraft/world/inventory/Slot;DD)Z",
            at = @At("HEAD"),
            cancellable = true)
    private void lus$over(Slot slot, double x, double y, CallbackInfoReturnable<Boolean> cir) {
        if (StorageOverlay.active())
            cir.setReturnValue(StorageOverlay.hovered(lus$self(), x, y) == slot);
    }

    @Inject(method = "hasClickedOutside", at = @At("HEAD"), cancellable = true)
    private void lus$outside(
            double x, double y, int left, int top, CallbackInfoReturnable<Boolean> cir) {
        if (StorageOverlay.active()) cir.setReturnValue(StorageOverlay.outside(lus$self(), x, y));
        else if (dev.sanctuaryorbs.itemlist.ItemListOverlay.hit(lus$self(), x, y)
                || dev.sanctuaryorbs.invbuttons.InvButtonsOverlay.hit(lus$self(), x, y))
            cir.setReturnValue(false);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void lus$click(MouseButtonEvent e, boolean twice, CallbackInfoReturnable<Boolean> cir) {
        if (InventorySearch.click(e, twice)
                || StorageOverlay.click(lus$self(), e)
                || dev.sanctuaryorbs.itemlist.ItemListOverlay.click(lus$self(), e, twice)
                || dev.sanctuaryorbs.invbuttons.InvButtonsOverlay.click(lus$self(), e)) {
            lus$self().setDragging(false);
            isQuickCrafting = false;
            cir.setReturnValue(true);
            return;
        }
        // #if CHEAT
        if (!StorageOverlay.active() && AutoExperiments.click(lus$self(), e)) {
            cir.setReturnValue(true);
            return;
        }
        // #endif
        ContainerFeatures.manualClick();
    }

    @Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
    private void lus$drag(
            MouseButtonEvent e, double dx, double dy, CallbackInfoReturnable<Boolean> cir) {
        if (StorageOverlay.equipmentAt(e.x(), e.y())
                || InventorySearch.focused()
                || dev.sanctuaryorbs.itemlist.ItemListOverlay.drag(lus$self(), e))
            cir.setReturnValue(true);
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
    private void lus$release(MouseButtonEvent e, CallbackInfoReturnable<Boolean> cir) {
        if (StorageOverlay.equipmentAt(e.x(), e.y())
                || InventorySearch.hit(e.x(), e.y())
                || dev.sanctuaryorbs.itemlist.ItemListOverlay.release(lus$self(), e)) {
            lus$self().setDragging(false);
            isQuickCrafting = false;
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void lus$key(KeyEvent e, CallbackInfoReturnable<Boolean> cir) {
        // #if CHEAT
        if (e.key() == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE)
            AutoExperiments.escapePressed();
        // #endif
        if (InventorySearch.key(e)
                || dev.sanctuaryorbs.itemlist.ItemListOverlay.key(lus$self(), e)) {
            cir.setReturnValue(true);
            return;
        }
        if (StorageOverlay.active()) {
            double
                    x =
                            minecraft.mouseHandler.xpos()
                                    * width
                                    / minecraft.getWindow().getScreenWidth(),
                    y =
                            minecraft.mouseHandler.ypos()
                                    * height
                                    / minecraft.getWindow().getScreenHeight();
            if (StorageOverlay.equipmentAt(x, y)
                    && e.key() != com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {
                cir.setReturnValue(true);
                return;
            }
            hoveredSlot = StorageOverlay.hovered(lus$self(), x, y);
        }
    }

    @Override
    public boolean charTyped(CharacterEvent e) {
        return InventorySearch.character(e)
                || dev.sanctuaryorbs.itemlist.ItemListOverlay.character(lus$self(), e)
                || super.charTyped(e);
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void lus$scroll(
            double x,
            double y,
            double horizontal,
            double vertical,
            CallbackInfoReturnable<Boolean> cir) {
        if (StorageOverlay.scroll(x, y, vertical)
                || dev.sanctuaryorbs.itemlist.ItemListOverlay.scroll(lus$self(), x, y, vertical))
            cir.setReturnValue(true);
    }
}
