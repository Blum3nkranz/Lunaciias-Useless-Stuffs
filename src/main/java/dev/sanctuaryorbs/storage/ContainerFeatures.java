package dev.sanctuaryorbs.storage;

import java.util.*;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.core.BuildEdition;
import dev.sanctuaryorbs.core.ItemTooltipBridge;
import dev.sanctuaryorbs.hud.NotificationHud;
import dev.sanctuaryorbs.ui.LusScreen;
// #if CHEAT
import dev.sanctuaryorbs.automation.AutoClicker;
import dev.sanctuaryorbs.automation.AutoExperiments;
import dev.sanctuaryorbs.fishing.AutoFishing;

// #endif

/** Small adapter on LUS's existing lifecycle; no second module framework or input event bus. */
public final class ContainerFeatures {
    private static final Map<String, KeyMapping> keys = new LinkedHashMap<>();
    private static Screen screen;
    private static ClientLevel level;
    private static boolean changed;

    public static boolean key(net.minecraft.client.input.KeyEvent event, int action) {
        // #if CHEAT
        if (action == InputConstants.PRESS) AutoFishing.manualInput(k -> k.matches(event));
        // #endif
        var mc = Minecraft.getInstance();
        if (!(mc.gui.screen() instanceof AbstractContainerScreen<?>)
                || InventorySearch.focused()
                || dev.sanctuaryorbs.itemlist.ItemListOverlay.focused()) return false;
        for (var e : keys.entrySet())
            if (e.getValue().matches(event)) {
                if (action == InputConstants.PRESS) shortcut(e.getKey());
                return action != InputConstants.RELEASE;
            }
        return false;
    }

    public static boolean mouse(net.minecraft.client.input.MouseButtonEvent event, int action) {
        // #if CHEAT
        if (action == InputConstants.PRESS) AutoFishing.manualInput(k -> k.matchesMouse(event));
        // #endif
        var mc = Minecraft.getInstance();
        if (!(mc.gui.screen() instanceof AbstractContainerScreen<?>)
                || InventorySearch.focused()
                || dev.sanctuaryorbs.itemlist.ItemListOverlay.focused()
                || action != InputConstants.PRESS) return false;
        for (var e : keys.entrySet())
            if (e.getValue().matchesMouse(event)) {
                shortcut(e.getKey());
                return true;
            }
        return false;
    }

    private static void shortcut(String id) {
        toggle(id);
    }

    public static void init(KeyMapping.Category category) {
        for (String id :
                List.of(
                        "storage",
                        "search",
                        "invbuttons",
                        "leftclicker",
                        "rightclicker",
                        "experiments"))
            if (BuildEdition.feature(id))
                keys.put(
                        id,
                        KeyMappingHelper.registerKeyMapping(
                                new KeyMapping(
                                        "key.sanctuary_orbs." + id,
                                        InputConstants.UNKNOWN.getValue(),
                                        category)));
    }

    public static boolean enabled(String id) {
        var c = OrbHudClient.config;
        return switch (id) {
            case "storage" -> c.storage.enabled;
            case "search" -> c.inventorySearch.enabled;
            case "invbuttons" -> dev.sanctuaryorbs.invbuttons.InvButtonsConfig.get().enabled;
            // #if CHEAT
            case "leftclicker" -> c.leftClicker.enabled;
            case "rightclicker" -> c.rightClicker.enabled;
            case "experiments" -> c.experiments.enabled;
            // #endif
            default -> false;
        };
    }

    public static boolean owns(String id) {
        return Set.of(
                        "storage",
                        "search",
                        "invbuttons",
                        "leftclicker",
                        "rightclicker",
                        "experiments")
                .contains(id);
    }

    public static void toggle(String id) {
        var c = OrbHudClient.config;
        switch (id) {
            case "storage" -> c.storage.enabled = !c.storage.enabled;
            case "search" -> {
                c.inventorySearch.enabled = !c.inventorySearch.enabled;
                InventorySearch.reset();
            }
            case "invbuttons" -> {
                var ib = dev.sanctuaryorbs.invbuttons.InvButtonsConfig.get();
                ib.enabled = !ib.enabled;
                dev.sanctuaryorbs.invbuttons.InvButtonsConfig.save();
                NotificationHud.show("invbuttons.title", ib.enabled);
                return;
            }
            // #if CHEAT
            case "leftclicker" -> {
                c.leftClicker.enabled = !c.leftClicker.enabled;
                AutoClicker.reset(0);
            }
            case "rightclicker" -> {
                c.rightClicker.enabled = !c.rightClicker.enabled;
                AutoClicker.reset(1);
            }
            case "experiments" -> {
                c.experiments.enabled = !c.experiments.enabled;
                AutoExperiments.fullReset();
            }
            // #endif
            default -> {
                return;
            }
        }
        c.save();
        NotificationHud.show(id + ".title", enabled(id));
    }

    public static void message(String text) {
        StorageOverlay.message(text);
        // #if CHEAT
        AutoClicker.message(text);
        // #endif
    }

    public static void updated(int container) {
        updated(container, true);
    }

    public static void updated(int container, boolean complete) {
        InventorySearch.itemsChanged();
        var mc = Minecraft.getInstance();
        if (mc.gui.screen() instanceof AbstractContainerScreen<?> s
                && s.getMenu().containerId == container) {
            if (complete) StorageOverlay.received(s.getMenu());
            // Snapshot the applied server update now: a page switch/close can precede the next
            // tick.
            StorageOverlay.updated();
            // #if CHEAT
            AutoExperiments.updated();
            // #endif
        }
    }

    public static void tick() {
        var mc = Minecraft.getInstance();
        if (level != mc.level) {
            level = mc.level;
            StorageOverlay.worldChanged();
            // #if CHEAT
            AutoFishing.reset();
            AutoClicker.reset();
            AutoExperiments.fullReset();
            // #endif
        }
        if (screen != mc.gui.screen()) {
            StorageOverlay.screenClosed();
            ItemTooltipBridge.resetContext();
            screen = mc.gui.screen();
            changed = true;
            InventorySearch.reset();
            dev.sanctuaryorbs.itemlist.ItemListOverlay.onScreenChanged(mc.gui.screen());
            dev.sanctuaryorbs.invbuttons.InvButtonsOverlay.onScreenChanged();
            // #if CHEAT
            AutoClicker.reset();
            AutoExperiments.screenChanged();
            if (!AutoFishing.allowsScreen(mc.gui.screen())) AutoFishing.pause();
            // #endif
        }
        for (var e : keys.entrySet())
            while (e.getValue().consumeClick()) {
                if (!(mc.gui.screen() instanceof LusScreen)
                        && !InventorySearch.focused()
                        && !dev.sanctuaryorbs.itemlist.ItemListOverlay.focused())
                    toggle(e.getKey());
            }
        StorageOverlay.tick();
        if (changed) {
            changed = false;
            StorageOverlay.updated();
        }
        // #if CHEAT
        AutoFishing.tick();
        AutoExperiments.tick();
        AutoClicker.tick();
        // #endif
    }

    public static void manualClick() {
        // #if CHEAT
        AutoExperiments.manual();
        // #endif
    }

    public static void reset() {
        StorageOverlay.reset();
        InventorySearch.reset();
        dev.sanctuaryorbs.itemlist.ItemListOverlay.resetTransientState();
        dev.sanctuaryorbs.invbuttons.InvButtonsOverlay.onScreenChanged();
        ItemTooltipBridge.resetContext();
        screen = null;
        level = null;
        changed = false;
        // #if CHEAT
        AutoFishing.reset();
        AutoClicker.reset();
        AutoExperiments.fullReset();
        // #endif
    }
}
