// Terminator conditions adapted from NoammAddons, CC0-1.0, commit 26f11d3.
package dev.sanctuaryorbs.automation;

import com.mojang.blaze3d.platform.InputConstants;
import dev.sanctuaryorbs.itemlist.ItemIdentity;
import dev.sanctuaryorbs.mixin.AbstractContainerScreenAccessor;
import dev.sanctuaryorbs.mixin.MinecraftAccessor;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.*;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import org.lwjgl.sdl.SDLMouse;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.adventure.AdventureFeatures;
import dev.sanctuaryorbs.core.AdventureLocation;
import dev.sanctuaryorbs.fishing.AutoFishing;
import dev.sanctuaryorbs.storage.InventorySearch;
import dev.sanctuaryorbs.storage.StorageOverlay;

public final class AutoClicker {
    private static final int LEFT = 0;
    private static final int RIGHT = 1;

    private static final AutoClickSchedule[] schedules = {
        new AutoClickSchedule(), new AutoClickSchedule()
    };
    private static final AutoClickerConfig.ItemEntry[] lastItems =
            new AutoClickerConfig.ItemEntry[2];
    private static final boolean[] lastTerm = new boolean[2];
    private static boolean sending;
    private static boolean boss;
    private static ClientLevel bossLevel;

    // Known Dungeon secret skull profile UUIDs (Wither Essence, Redstone Key, etc.) — skip
    // Terminator click suppression on them.
    private static final Set<String> SECRET_SKULLS =
            Set.of(
                    "2865274b-3097-394e-8149-ec629c72d850",
                    "e0f3e929-869e-3dca-9504-54c666ee6f23",
                    "fed95410-aba1-39df-9b95-1d4f361eb66e");

    // Single-slot cache keyed by CustomData identity to avoid repeated copyTag() deep clones per
    // tick.
    private static CustomData cachedItemData;
    private static String cachedItemUuid = "";
    private static String cachedItemId = "";
    private static boolean cachedHasRend;

    private static void ensureItemMeta(ItemStack item) {
        CustomData cd = item.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        if (cd == cachedItemData) return;
        cachedItemData = cd;
        if (cd.isEmpty()) {
            cachedItemUuid = "";
            cachedItemId = "";
            cachedHasRend = false;
            return;
        }
        var tag = cd.copyTag();
        cachedItemUuid = tag.getStringOr("uuid", "");
        cachedItemId = tag.getStringOr("id", "");
        cachedHasRend = tag.getCompoundOrEmpty("enchantments").contains("ultimate_rend");
    }

    public static void reset() {
        reset(LEFT);
        reset(RIGHT);
        sending = false;
        bossLevel = null;
        boss = false;
        cachedItemData = null;
    }

    public static void reset(int button) {
        schedules[button].reset();
        lastItems[button] = null;
        lastTerm[button] = false;
    }

    public static AutoClickerConfig.ItemEntry heldItem(ItemStack item) {
        if (item.isEmpty()) return null;
        ensureItemMeta(item);
        String id = cachedItemUuid.isBlank() ? ItemIdentity.skyblockId(item) : "";
        return AutoClickerConfig.identity(
                cachedItemUuid, id, AdventureFeatures.clean(item.getHoverName().getString()));
    }

    public static void message(String text) {
        if (AdventureLocation.is("dungeon")
                && AdventureFeatures.clean(text).startsWith("[BOSS]")
                && !text.contains("The Watcher")) {
            boss = true;
        }
    }

    private static boolean held(int button) {
        int b =
                button == LEFT
                        ? InputConstants.MOUSE_BUTTON_LEFT
                        : InputConstants.MOUSE_BUTTON_RIGHT;
        return (SDLMouse.SDL_GetMouseState(null, null) & (1 << (b - 1))) != 0;
    }

    private static boolean allowed() {
        var mc = Minecraft.getInstance();
        return mc.player != null
                && mc.level != null
                && mc.player.isAlive()
                && !mc.player.isSpectator()
                && mc.isWindowActive()
                && mc.gui.overlay() == null
                && !AutoFishing.operating();
    }

    public static boolean suppresses(int button) {
        var mc = Minecraft.getInstance();
        if (sending || OrbHudClient.config == null || mc.gui.screen() != null) return false;
        if (!allowed()
                || AutoExperiments.recognized()
                || InventorySearch.focused()
                || dev.sanctuaryorbs.itemlist.ItemListOverlay.focused()) {
            reset();
            return false;
        }
        var c = button == LEFT ? OrbHudClient.config.leftClicker : OrbHudClient.config.rightClicker;
        return requested(
                c, button, button == LEFT && term(c), heldItem(mc.player.getMainHandItem()));
    }

    private static boolean requested(
            AutoClickerConfig c, int button, boolean term, AutoClickerConfig.ItemEntry item) {
        if (!c.requested(held(button), term, item)) {
            reset(button);
            return false;
        }
        if (lastTerm[button] != term
                || (c.whitelistEnabled
                        && (lastItems[button] == null || !lastItems[button].sameItem(item)))) {
            schedules[button].reset();
        }
        lastTerm[button] = term;
        lastItems[button] = item;
        return true;
    }

    private static boolean term(AutoClickerConfig c) {
        var mc = Minecraft.getInstance();
        if (!c.term || mc.gui.screen() != null || !held(RIGHT) || mc.player.isUsingItem()) {
            return false;
        }
        var item = mc.player.getMainHandItem();
        if (item.isEmpty()) return false;
        ensureItemMeta(item);
        if (!cachedItemId.equals("TERMINATOR")) return false;
        if (c.disableRend && cachedHasRend) return false;
        if (!boss && mc.hitResult instanceof BlockHitResult hit) {
            var state = mc.level.getBlockState(hit.getBlockPos());
            if (state.is(Blocks.CHEST)
                    || state.is(Blocks.TRAPPED_CHEST)
                    || state.is(Blocks.LEVER)) {
                return false;
            }
            if (mc.level.getBlockEntity(hit.getBlockPos()) instanceof SkullBlockEntity skull
                    && skull.getOwnerProfile() != null) {
                var id = skull.getOwnerProfile().partialProfile().id();
                if (id != null && SECRET_SKULLS.contains(id.toString())) return false;
            }
        }
        return true;
    }

    public static void tick() {
        var mc = Minecraft.getInstance();
        if (!OrbHudClient.config.leftClicker.enabled && !OrbHudClient.config.rightClicker.enabled) {
            reset();
            return;
        }
        if (mc.level != bossLevel) {
            reset();
            bossLevel = mc.level;
        }
        if (!allowed()) {
            reset();
            return;
        }
        if (AutoExperiments.recognized()
                || InventorySearch.focused()
                || dev.sanctuaryorbs.itemlist.ItemListOverlay.focused()) {
            reset();
            return;
        }
        var item = heldItem(mc.player.getMainHandItem());
        for (int button = LEFT; button <= RIGHT; button++) {
            var c =
                    button == LEFT
                            ? OrbHudClient.config.leftClicker
                            : OrbHudClient.config.rightClicker;
            boolean term = button == LEFT && term(c);
            if (!requested(c, button, term, item)) continue;
            double x = 0;
            double y = 0;
            if (mc.gui.screen() != null) {
                if (!c.gui || !(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
                    reset(button);
                    continue;
                }
                x = mc.mouseHandler.xpos() * screen.width / mc.getWindow().getScreenWidth();
                y = mc.mouseHandler.ypos() * screen.height / mc.getWindow().getScreenHeight();
                var slot = ((AbstractContainerScreenAccessor) screen).lus$hovered(x, y);
                if (StorageOverlay.equipmentAt(x, y)
                        || InventorySearch.hit(x, y)
                        || dev.sanctuaryorbs.itemlist.ItemListOverlay.hit(screen, x, y)
                        || slot == null
                        || !slot.isActive()
                        || !slot.mayPickup(mc.player)) {
                    reset(button);
                    continue;
                }
            }
            int min = Math.clamp(c.minCps, 1, 20);
            int max = Math.clamp(c.maxCps, min, 20);
            int cps =
                    term
                            ? Math.clamp(c.termCps, 5, 10)
                            : ThreadLocalRandom.current().nextInt(min, max + 1);
            if (!schedules[button].advance(mc.player.tickCount, cps)) continue;
            sending = true;
            try {
                if (mc.gui.screen() == null) {
                    if (button == LEFT) {
                        mc.missTime = 0;
                        ((MinecraftAccessor) mc).lus$attack();
                    } else {
                        ((MinecraftAccessor) mc).lus$use();
                    }
                } else if (c.gui && mc.gui.screen() instanceof AbstractContainerScreen<?> screen) {
                    var event =
                            new MouseButtonEvent(
                                    x,
                                    y,
                                    new MouseButtonInfo(
                                            button == LEFT
                                                    ? InputConstants.MOUSE_BUTTON_LEFT
                                                    : InputConstants.MOUSE_BUTTON_RIGHT,
                                            0));
                    screen.mouseClicked(event, false);
                    screen.mouseReleased(event);
                }
            } finally {
                sending = false;
            }
        }
    }
}
