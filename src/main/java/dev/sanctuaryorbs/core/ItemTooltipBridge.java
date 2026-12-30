package dev.sanctuaryorbs.core;

import java.lang.reflect.*;
import java.util.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import dev.sanctuaryorbs.mixin.AbstractContainerScreenAccessor;

/** Full vanilla/Fabric item tooltips plus Noamm's separate overlay tooltip hook. No fake slots. */
public final class ItemTooltipBridge {
    private record Noamm(
            Constructor<?> event, Method post, Method lore, Method slot, Method reset) {}

    private static Noamm noamm;
    private static boolean lookedUp, failed;
    private static ItemStack previous = ItemStack.EMPTY;
    private static InventoryScreen inventoryContext;
    private static Screen contextOwner;

    public static void resetContext() {
        inventoryContext = null;
        contextOwner = null;
        previous = ItemStack.EMPTY;
    }

    @SuppressWarnings("unchecked")
    public static void queue(GuiGraphicsExtractor g, ItemStack item, int x, int y) {
        if (item.isEmpty()) return;
        var mc = Minecraft.getInstance();
        List<Component> lines =
                new ArrayList<>(
                        mc.gui.screen() instanceof AbstractContainerScreen<?> c
                                ? ((AbstractContainerScreenAccessor) c).lus$itemTooltip(item)
                                : Screen.getTooltipFromItem(mc, item));
        if (!lookedUp) {
            lookedUp = true;
            if (FabricLoader.getInstance().isModLoaded("noammaddons"))
                try {
                    var event =
                            Class.forName(
                                    "com.github.noamm9.event.impl.ContainerEvent$Render$Tooltip");
                    var bus = Class.forName("com.github.noamm9.event.EventBus");
                    var tooltip =
                            Class.forName("com.github.noamm9.features.impl.general.ItemTooltip");
                    noamm =
                            new Noamm(
                                    event.getConstructor(
                                            Screen.class,
                                            GuiGraphicsExtractor.class,
                                            ItemStack.class,
                                            int.class,
                                            int.class,
                                            List.class),
                                    bus.getMethod(
                                            "post", Class.forName("com.github.noamm9.event.Event")),
                                    event.getMethod("getLore"),
                                    tooltip.getMethod("setSlot", int.class),
                                    tooltip.getMethod("resetScroll"));
                } catch (ReflectiveOperationException e) {
                    diagnostic(e);
                }
        }
        if (noamm != null && mc.player != null)
            try {
                Screen context = mc.gui.screen();
                // Noamm requires a container view even for an item-only tooltip. Use the real
                // player's inventory menu as a read-only context while Chat is open. Never open
                // or initialize it, swap Minecraft.screen/containerMenu, or create a fake slot.
                if (!(context instanceof AbstractContainerScreen<?>)) {
                    if (inventoryContext == null
                            || contextOwner != context
                            || inventoryContext.getMenu() != mc.player.inventoryMenu) {
                        inventoryContext = new InventoryScreen(mc.player);
                        contextOwner = context;
                    }
                    context = inventoryContext;
                } else {
                    inventoryContext = null;
                    contextOwner = null;
                }
                noamm.slot.invoke(null, -1); // Cached pages/HUD have no real server-container slot.
                if (previous != item) {
                    noamm.reset.invoke(null);
                    previous = item;
                }
                var event = noamm.event.newInstance(context, g, item, x, y, lines);
                if (Boolean.TRUE.equals(noamm.post.invoke(null, event))) return;
                lines = (List<Component>) noamm.lore.invoke(event);
            } catch (ReflectiveOperationException e) {
                noamm = null;
                diagnostic(e);
            }
        g.setTooltipForNextFrame(
                mc.font,
                lines,
                item.getTooltipImage(),
                x,
                y,
                item.get(DataComponents.TOOLTIP_STYLE));
    }

    private static void diagnostic(Exception e) {
        if (!failed) {
            failed = true;
            org.slf4j.LoggerFactory.getLogger("lus-tooltip")
                    .warn(
                            "Optional Noamm tooltip bridge unavailable; retaining vanilla/Fabric"
                                + " tooltip",
                            e);
        }
    }
}
