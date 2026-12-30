package dev.sanctuaryorbs;

import com.mojang.blaze3d.platform.InputConstants;
import dev.sanctuaryorbs.invbuttons.InvButtonData;
import dev.sanctuaryorbs.invbuttons.InvButtonEditorScreen;
import dev.sanctuaryorbs.invbuttons.InvButtonLayout;
import dev.sanctuaryorbs.invbuttons.InvButtonsConfig;
import dev.sanctuaryorbs.mixin.AbstractContainerScreenAccessor;
import java.util.List;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import dev.sanctuaryorbs.storage.StorageOverlay;
import dev.sanctuaryorbs.ui.ClickGuiConfig;
import dev.sanctuaryorbs.ui.LusScreen;
import dev.sanctuaryorbs.ui.UiLanguage;

/** Visual and interaction smoke test for native Inventory Buttons. */
final class InvButtonsSmoke {
    private static final String PROBE = "lus_native_invbutton_probe";
    private static boolean registered, interceptCommands;
    private static int commandsSent;

    static void enqueue(VisualSmoke s) {
        for (var style : ClickGuiConfig.Style.values()) {
            for (var language : List.of(UiLanguage.ZH_CN, UiLanguage.EN_US)) {
                s.steps.add(() -> {
                    OrbHudClient.config.clickGui.style = style;
                    OrbHudClient.config.language = language;
                    s.mc.gui.setScreen(new LusScreen("invbuttons", null, false, ""));
                });
                s.steps.add(() -> {
                    s.check(OptimizationSmoke.widget(s, "invbuttons.enabled") != null, "invbuttons settings control " + style + " " + language);
                    s.shot("invbuttons-settings-" + style + "-" + language);
                });
            }
        }
        s.steps.add(() -> {
            if (!registered) {
                registered = true;
                ClientSendMessageEvents.ALLOW_COMMAND.register(command -> {
                    if (!interceptCommands) return true;
                    if (PROBE.equals(command)) commandsSent++;
                    return false;
                });
            }
            var savedConfig = InvButtonsConfig.get();
            var prevGameMode = s.mc.gameMode.getPlayerMode();
            try {
                var cfg = new InvButtonsConfig();
                cfg.enabled = true;
                cfg.hideInCreative = false;
                InvButtonData interior = new InvButtonData(76, 25, "/" + PROBE, "minecraft:emerald");
                InvButtonData exterior = new InvButtonData(176, 2, "/" + PROBE, "minecraft:diamond");
                cfg.buttons.add(interior);
                cfg.buttons.add(exterior);
                InvButtonsConfig.set(cfg);
                interceptCommands = true;

                // 1. Player inventory (Survival) shows both buttons & handles click
                s.mc.gameMode.setLocalMode(net.minecraft.world.level.GameType.SURVIVAL);
                s.mc.player.containerMenu = s.mc.player.inventoryMenu;
                s.mc.gui.setScreen(new InventoryScreen(s.mc.player));
                var invScreen = (AbstractContainerScreen<?>) s.mc.gui.screen();
                s.check(invScreen instanceof InventoryScreen, "survival player inventory stays InventoryScreen");
                int withTwo = countItems(invScreen);
                cfg.enabled = false;
                int withZero = countItems(invScreen);
                cfg.enabled = true;
                s.check(withTwo == withZero + 2, "native Inventory Buttons render both items on player inventory");

                var access = (AbstractContainerScreenAccessor) invScreen;
                var pos = InvButtonLayout.resolvePosition(interior, access.lus$left(), access.lus$top(), access.lus$imageWidth(), access.lus$imageHeight(), true);
                commandsSent = 0;
                clickAt(invScreen, pos.x() + 9, pos.y() + 9);
                s.check(commandsSent == 1, "native Inventory Button sends command on left-click");

                // 2. hideInCreative suppresses rendering and clicks in Creative mode
                s.mc.gameMode.setLocalMode(net.minecraft.world.level.GameType.CREATIVE);
                cfg.hideInCreative = true;
                int hiddenCreative = countItems(invScreen);
                s.check(hiddenCreative == withZero, "hideInCreative suppresses buttons in Creative mode");
                cfg.hideInCreative = false;

                // 3. Regular container hides upper interior button (76,25) while showing exterior (176,2)
                var plainMenu = ChestMenu.sixRows(140, s.mc.player.getInventory());
                s.mc.player.containerMenu = plainMenu;
                s.mc.gui.setScreen(new ContainerScreen(plainMenu, s.mc.player.getInventory(), Component.literal("Plain Chest")));
                var plainScreen = (AbstractContainerScreen<?>) s.mc.gui.screen();
                int chestCount = countItems(plainScreen);
                cfg.enabled = false;
                int chestOff = countItems(plainScreen);
                cfg.enabled = true;
                s.check(chestCount == chestOff + 1, "chest screen hides upper interior button while keeping exterior button");

                // 4. LUS StorageOverlay hides native Inventory Buttons
                OrbHudClient.config.storage.enabled = true;
                var storageMenu = ChestMenu.sixRows(141, s.mc.player.getInventory());
                s.mc.player.containerMenu = storageMenu;
                s.mc.gui.setScreen(new ContainerScreen(storageMenu, s.mc.player.getInventory(), Component.literal("Ender Chest (1/9)")));
                var storageScreen = (AbstractContainerScreen<?>) s.mc.gui.screen();
                s.check(StorageOverlay.owns(storageScreen), "storage screen active for button suppression check");
                int storageCount = countItems(storageScreen);
                cfg.enabled = false;
                int storageOff = countItems(storageScreen);
                cfg.enabled = true;
                s.check(storageCount == storageOff, "StorageOverlay suppresses native Inventory Buttons");

                // 5. Editor screen opens and extracts cleanly
                var editor = new InvButtonEditorScreen(null);
                s.mc.gui.setScreen(editor);
                editor.extractRenderState(new GuiGraphicsExtractor(s.mc, new GuiRenderState(), 0, 0), 0, 0, 0);
                s.shot("invbuttons-editor");
            } finally {
                interceptCommands = false;
                s.mc.gameMode.setLocalMode(prevGameMode);
                InvButtonsConfig.set(savedConfig);
                s.mc.gui.setScreen(null);
                s.mc.player.containerMenu = s.mc.player.inventoryMenu;
            }
        });
    }

    private static int countItems(AbstractContainerScreen<?> screen) {
        var state = new GuiRenderState();
        screen.extractRenderStateWithTooltipAndSubtitles(new GuiGraphicsExtractor(net.minecraft.client.Minecraft.getInstance(), state, 0, 0), 0, 0, 0);
        int[] count = {0};
        state.forEachItem(item -> count[0]++);
        return count[0];
    }

    private static void clickAt(AbstractContainerScreen<?> screen, int x, int y) {
        var event = new MouseButtonEvent(x, y, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
        screen.mouseClicked(event, false);
        screen.mouseReleased(event);
    }
}
