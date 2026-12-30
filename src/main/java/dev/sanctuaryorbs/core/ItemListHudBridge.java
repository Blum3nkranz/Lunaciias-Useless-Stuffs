package dev.sanctuaryorbs.core;

import dev.sanctuaryorbs.itemlist.ItemListFeature;
import dev.sanctuaryorbs.itemlist.ItemListOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.hud.InventoryHudRenderer;
import dev.sanctuaryorbs.storage.InventorySearch;
import dev.sanctuaryorbs.storage.StorageOverlay;

/** Shares rendered HUD/Storage hover items with the native Item List keybinds (R/U/F/AH-BZ). */
public final class ItemListHudBridge {
    public static void init() {
        ItemListFeature.setHoverProvider(ItemListHudBridge::hovered);
    }

    public static ItemStack hovered(Screen screen, double x, double y) {
        var mc = Minecraft.getInstance();
        if (mc.player == null
                || screen == null
                || InventorySearch.focused()
                || ItemListOverlay.focused()) {
            return ItemStack.EMPTY;
        }
        if (StorageOverlay.owns(screen) && screen instanceof AbstractContainerScreen<?> container) {
            if (StorageOverlay.equipmentAt(x, y)) return hudItem(screen, x, y);
            var slot = StorageOverlay.hovered(container, x, y);
            return slot != null ? slot.getItem() : StorageOverlay.previewItem(container, x, y);
        }
        if (!OrbHudClient.active()) return ItemStack.EMPTY;
        if (screen instanceof AbstractContainerScreen<?> container) {
            var a = (dev.sanctuaryorbs.mixin.AbstractContainerScreenAccessor) container;
            if (x >= a.lus$left()
                    && x < a.lus$left() + a.lus$imageWidth()
                    && y >= a.lus$top()
                    && y < a.lus$top() + a.lus$imageHeight()) {
                return ItemStack.EMPTY;
            }
        } else if (!(screen instanceof ChatScreen)) {
            return ItemStack.EMPTY;
        }
        return hudItem(screen, x, y);
    }

    private static ItemStack hudItem(Screen screen, double x, double y) {
        var item = InventoryHudRenderer.hovered(screen.width, screen.height, x, y);
        return item == null ? ItemStack.EMPTY : item.item();
    }

    private ItemListHudBridge() {}
}
