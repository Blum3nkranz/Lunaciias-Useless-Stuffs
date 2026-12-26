package dev.sanctuaryorbs.dungeon;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Items;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.PlayerTeam;
import java.util.ArrayList;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.hud.NotificationHud;
import dev.sanctuaryorbs.ui.UiText;

/** All actions start at a physical press. Chat, position and tab updates only observe state. */
public final class ManualLeap {
    private static final LeapState STATE = new LeapState();
    private static KeyMapping key;
    private static ClientLevel world;
    private static AbstractContainerMenu clickedMenu;
    private static Pending pending;
    private static long lastPress;
    private static int ticks;

    private static final class Pending {
        final String target;
        final ClientLevel world;
        final LeapConfig config;
        final long deadline = System.nanoTime() + 3_000_000_000L;
        AbstractContainerMenu menu;

        Pending(String target, ClientLevel world, LeapConfig config) {
            this.target = target;
            this.world = world;
            this.config = config;
        }
    }

    public static void init() {
        key =
                KeyMappingHelper.registerKeyMapping(
                        new KeyMapping(
                                "key.sanctuary_orbs.leap",
                                InputConstants.UNKNOWN.getValue(),
                                KeyMapping.Category.register(OrbHudClient.id("leap"))));
    }

    public static Component binding() {
        return key == null ? Component.literal("—") : key.getTranslatedKeyMessage();
    }

    public static void reset() {
        STATE.reset();
        pending = null;
        clickedMenu = null;
        world = null;
        lastPress = 0;
        ticks = 0;
    }

    public static void cancel() {
        pending = null;
    }

    private static boolean enabled() {
        return OrbHudClient.config != null && OrbHudClient.config.leap.enabled;
    }

    private static AbstractContainerScreen<?> leapMenu(Screen screen) {
        return screen instanceof AbstractContainerScreen<?> container
                        && LeapState.clean(screen.getTitle().getString()).equals("Spirit Leap")
                ? container
                : null;
    }

    private static void observe() {
        var mc = Minecraft.getInstance();
        if (world != mc.level) {
            reset();
            world = mc.level;
        }
        if (mc.level == null || mc.player == null || !OrbHudClient.onSkyblock()) {
            STATE.reset();
            pending = null;
            return;
        }
        var scoreboard = mc.level.getScoreboard();
        var sidebar = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
        var lines = new ArrayList<String>();
        if (sidebar != null)
            for (var entry : scoreboard.listPlayerScores(sidebar)) {
                if (!entry.isHidden())
                    lines.add(
                            PlayerTeam.formatNameForTeam(
                                            scoreboard.getPlayersTeam(entry.owner()),
                                            entry.ownerName())
                                    .getString());
            }
        STATE.sidebar(lines);
        lines.clear();
        if (mc.getConnection() != null)
            for (var info : mc.getConnection().getOnlinePlayers()) {
                if (info.getTabListDisplayName() != null)
                    lines.add(info.getTabListDisplayName().getString());
            }
        STATE.tab(lines);
    }

    public static void chat(String text) {
        observe();
        STATE.chat(text);
    }

    public static void tick() {
        var mc = Minecraft.getInstance();
        if (++ticks % 5 == 0 || world != mc.level) observe();
        if (!enabled() || mc.player == null || mc.level == null || !STATE.inDungeon()) {
            pending = null;
            return;
        }
        var request = pending;
        if (request == null) return;
        if (request.world != mc.level
                || request.config != OrbHudClient.config.leap
                || request.config.menuOnly) {
            pending = null;
            return;
        }
        if (System.nanoTime() >= request.deadline) {
            pending = null;
            message("leap.error.timeout");
            return;
        }
        var menu = leapMenu(mc.gui.screen());
        if (menu != null && request.menu == menu.getMenu()) {
            var slot = targetSlot(menu, request.target);
            if (slot >= 0) {
                pending = null;
                click(menu, slot, request.target);
            } else if (slot == -2) {
                pending = null;
                message("leap.error.ambiguous");
            }
        }
    }

    /** Called before screen replacement, so closing an unfilled menu cancels its request. */
    public static void screenChanged(Screen next) {
        var menu = leapMenu(next);
        if (menu == null || menu.getMenu() != clickedMenu) clickedMenu = null;
        if (pending == null) return;
        if (menu != null && pending.menu == null) pending.menu = menu.getMenu();
        else if (menu == null || menu.getMenu() != pending.menu) pending = null;
    }

    public static boolean key(KeyEvent event, int action) {
        if (key == null || !key.matches(event) || !enabled()) return false;
        var mc = Minecraft.getInstance();
        // Consume repeats in this menu without issuing another click.
        if (leapMenu(mc.gui.screen()) != null) {
            if (action == InputConstants.PRESS) menuPress();
            return action != InputConstants.RELEASE;
        }
        if (action == InputConstants.PRESS
                && mc.gui.screen() == null
                && !OrbHudClient.config.leap.menuOnly
                && holdingLeap()) return quickPress();
        return false;
    }

    public static boolean mouse(MouseButtonEvent event, int action) {
        if (!enabled() || action != InputConstants.PRESS) return false;
        var mc = Minecraft.getInstance();
        if (leapMenu(mc.gui.screen()) != null) {
            if (key != null && key.matchesMouse(event)) {
                menuPress();
                return true;
            }
            // A normal manual menu click supersedes the earlier shortcut.
            pending = null;
        }
        if (mc.gui.screen() == null
                && !OrbHudClient.config.leap.menuOnly
                && holdingLeap()
                && (event.button() == InputConstants.MOUSE_BUTTON_LEFT
                        || key != null && key.matchesMouse(event))) return quickPress();
        return false;
    }

    private static boolean holdingLeap() {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return false;
        String id = dev.sanctuaryorbs.itemlist.ItemIdentity.skyblockId(mc.player.getMainHandItem());
        return id.equals("SPIRIT_LEAP") || id.equals("INFINITE_SPIRIT_LEAP");
    }

    private static LeapState.Selection selection() {
        var mc = Minecraft.getInstance();
        observe();
        if (!STATE.inDungeon() || mc.player == null)
            return new LeapState.Selection(null, "", "leap.error.dungeon");
        return STATE.select(
                OrbHudClient.config.leap,
                new LeapState.Position(mc.player.getX(), mc.player.getY(), mc.player.getZ()),
                mc.player.getGameProfile().name());
    }

    private static boolean quickPress() {
        var mc = Minecraft.getInstance();
        var selection = selection();
        if (!STATE.inDungeon()) return false;
        if (pending != null) return true;
        long now = System.nanoTime();
        if (now - lastPress < 250_000_000L) return true;
        lastPress = now;
        if (!selection.ready()) {
            message(selection.error());
            return true;
        }
        if (mc.gameMode == null
                || mc.player == null
                || !mc.player.containerMenu.getCarried().isEmpty()) return true;
        pending = new Pending(selection.name(), mc.level, OrbHudClient.config.leap);
        // Uses the held item; never swaps inventory slots or hides the server menu.
        mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
        return true;
    }

    private static void menuPress() {
        var mc = Minecraft.getInstance();
        pending = null;
        var menu = leapMenu(mc.gui.screen());
        if (menu == null || menu.getMenu() == clickedMenu) return;
        var selection = selection();
        if (!selection.ready()) {
            message(selection.error());
            return;
        }
        int slot = targetSlot(menu, selection.name());
        if (slot < 0) {
            message(slot == -2 ? "leap.error.ambiguous" : "leap.error.menu_target");
            return;
        }
        click(menu, slot, selection.name());
    }

    private static int targetSlot(AbstractContainerScreen<?> screen, String target) {
        var mc = Minecraft.getInstance();
        if (mc.player == null
                || screen.getMenu() != mc.player.containerMenu
                || !screen.getMenu().getCarried().isEmpty()) return -1;
        int match = -1;
        for (var slot : screen.getMenu().slots) {
            if (slot.container == mc.player.getInventory() || !slot.isActive()) continue;
            var stack = slot.getItem();
            if (!stack.is(Items.PLAYER_HEAD)
                    || !LeapState.menuNameMatches(stack.getHoverName().getString(), target))
                continue;
            var lore = stack.get(DataComponents.LORE);
            if (lore != null
                    && lore.lines().stream()
                            .map(line ->
                                    LeapState.clean(line.getString())
                                            .toLowerCase(java.util.Locale.ROOT))
                            .anyMatch(line ->
                                    line.contains("dead")
                                            || line.contains("disconnected")
                                            || line.contains("can't teleport")
                                            || line.contains("cannot teleport"))) continue;
            if (match >= 0) return -2;
            match = slot.index;
        }
        return match;
    }

    private static void click(AbstractContainerScreen<?> screen, int slot, String target) {
        var mc = Minecraft.getInstance();
        if (mc.gameMode == null
                || mc.player == null
                || mc.gui.screen() != screen
                || mc.player.containerMenu != screen.getMenu()
                || clickedMenu == screen.getMenu()) return;
        clickedMenu = screen.getMenu();
        mc.gameMode.handleContainerInput(
                screen.getMenu().containerId, slot, 0, ContainerInput.PICKUP, mc.player);
        NotificationHud.message(
                "leap", UiText.of("leap.notice.target", STATE.targetLabel(target)).getString());
    }

    private static void message(String key) {
        var player = Minecraft.getInstance().player;
        if (player != null) NotificationHud.message("leap", UiText.of(key).getString());
    }

    private ManualLeap() {}
}
