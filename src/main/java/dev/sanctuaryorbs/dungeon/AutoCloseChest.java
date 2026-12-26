package dev.sanctuaryorbs.dungeon;

import dev.sanctuaryorbs.itemlist.ItemIdentity;
import dev.sanctuaryorbs.itemlist.ItemListFeature;
import dev.sanctuaryorbs.itemlist.MarketPrices;
import java.util.Collection;
import java.util.Locale;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.core.AdventureLocation;
import dev.sanctuaryorbs.core.SkyblockContext;
import dev.sanctuaryorbs.esp.EspLocation;
import dev.sanctuaryorbs.storage.StorageValuation;
import dev.sanctuaryorbs.ui.UiText;

/**
 * Automatically closes ordinary Dungeon secret chests by sending a close packet and cancelling the
 * client screen open. Fixes locale-dependent title matching by recognizing both translation keys
 * and localized/English titles.
 */
public final class AutoCloseChest {
    static final String KEY_CHEST = "container.chest";
    static final String KEY_LARGE_CHEST = "container.chestDouble";
    private static final Pattern FLOOR_PATTERN =
            Pattern.compile("The Catacombs \\(([FM][1-7]|E)\\)");
    private static final long ALERT_WINDOW_MS = 1_500L;
    private static final Pattern RARE_CHAT_PATTERN =
            Pattern.compile(
                    "(?i)(?:^|\\b)(?:(?:very|crazy|insane|pray to rngesus)\\s+)?rare drop!|you"
                        + " found a .*treasure talisman");
    private static int lastClosedContainerId = -1;
    private static long lastClosedAtMs = 0L;
    private static boolean alertedCurrentChest = false;

    private AutoCloseChest() {}

    /**
     * Called on the client main thread before vanilla opens a container screen. Returns true when a
     * close packet was sent and the open packet should be cancelled.
     */
    public static boolean tryClose(ClientboundOpenScreenPacket packet) {
        if (packet == null) return false;
        var config = OrbHudClient.config == null ? null : OrbHudClient.config.closeChest;
        if (config == null || !config.enabled) return false;
        if (!isChestMenu(packet.getType())) return false;
        if (!isSecretChestTitle(packet.getTitle())) return false;

        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return false;
        var connection = mc.getConnection();
        if (connection == null) return false;

        String floor = detectDungeonFloor();
        boolean inDungeon = AdventureLocation.is(EspLocation.DUNGEON) || !floor.isEmpty();
        if (config.dungeonOnly && !inDungeon) return false;

        if (config.skipBoss && inDungeon) {
            EspLocation.syncLevel();
            if (isInBoss(
                    floor, mc.player.getX(), mc.player.getZ(), EspLocation.currentDungeonPhase())) {
                return false;
            }
        }

        connection.send(new ServerboundContainerClosePacket(packet.getContainerId()));
        lastClosedContainerId = packet.getContainerId();
        lastClosedAtMs = System.currentTimeMillis();
        alertedCurrentChest = false;
        return true;
    }

    public static void onContainerContent(ClientboundContainerSetContentPacket packet) {
        if (packet == null || alertedCurrentChest) return;
        var config = OrbHudClient.config == null ? null : OrbHudClient.config.closeChest;
        if (config == null || !config.enabled || !config.rareAlert) return;
        if (packet.containerId() != lastClosedContainerId
                || System.currentTimeMillis() - lastClosedAtMs > ALERT_WINDOW_MS) return;
        var items = packet.items();
        int chestSlots = Math.max(0, items.size() - 36);
        var prices = ItemListFeature.prices();
        for (int i = 0; i < chestSlots; i++) {
            ItemStack stack = items.get(i);
            if (stack == null || stack.isEmpty()) continue;
            String cleanName =
                    SkyblockContext.stripFormatting(stack.getHoverName().getString()).strip();
            String hit =
                    matchRareItem(
                            cleanName, ItemIdentity.neuId(stack), stack.getCount(), config, prices);
            if (hit != null) {
                triggerRareAlert(hit);
                return;
            }
        }
    }

    public static void onContainerSlot(ClientboundContainerSetSlotPacket packet) {
        if (packet == null || alertedCurrentChest) return;
        var config = OrbHudClient.config == null ? null : OrbHudClient.config.closeChest;
        if (config == null || !config.enabled || !config.rareAlert) return;
        if (packet.getContainerId() != lastClosedContainerId
                || System.currentTimeMillis() - lastClosedAtMs > ALERT_WINDOW_MS) return;
        ItemStack stack = packet.getItem();
        if (stack == null || stack.isEmpty()) return;
        String cleanName =
                SkyblockContext.stripFormatting(stack.getHoverName().getString()).strip();
        String hit =
                matchRareItem(
                        cleanName,
                        ItemIdentity.neuId(stack),
                        stack.getCount(),
                        config,
                        ItemListFeature.prices());
        if (hit != null) triggerRareAlert(hit);
    }

    public static void onMessage(String raw) {
        if (alertedCurrentChest || raw == null || raw.isBlank()) return;
        var config = OrbHudClient.config == null ? null : OrbHudClient.config.closeChest;
        if (config == null || !config.enabled || !config.rareAlert) return;
        if (System.currentTimeMillis() - lastClosedAtMs > ALERT_WINDOW_MS) return;
        String hit = matchRareChat(raw, config);
        if (hit != null) triggerRareAlert(hit);
    }

    public static String matchRareItem(
            String cleanItemName,
            String neuId,
            int count,
            CloseChestConfig cfg,
            MarketPrices prices) {
        if (cfg == null) return null;
        if (cleanItemName != null && !cleanItemName.isBlank() && cfg.rareKeywords != null) {
            String lower = cleanItemName.toLowerCase(Locale.ROOT);
            for (String kw : cfg.rareKeywords) {
                if (kw != null && !kw.isBlank() && lower.contains(kw.toLowerCase(Locale.ROOT))) {
                    return cleanItemName;
                }
            }
        }
        if (cfg.rareValueThreshold > 0
                && StorageValuation.exceedsThreshold(
                        neuId, count, cfg.rareValueThreshold, prices)) {
            double val = StorageValuation.itemValue(neuId, count, prices);
            return (cleanItemName == null || cleanItemName.isBlank() ? neuId : cleanItemName)
                    + " (~"
                    + MarketPrices.formatShort(val)
                    + ")";
        }
        return null;
    }

    public static String matchRareChat(String rawMessage, CloseChestConfig cfg) {
        if (cfg == null || rawMessage == null || rawMessage.isBlank()) return null;
        String clean = SkyblockContext.stripFormatting(rawMessage).strip();
        if (clean.isEmpty()) return null;
        if (RARE_CHAT_PATTERN.matcher(clean).find()) return clean;
        if (cfg.rareKeywords != null) {
            String lower = clean.toLowerCase(Locale.ROOT);
            if (lower.contains("found") || lower.contains("drop") || lower.contains("chest")) {
                for (String kw : cfg.rareKeywords) {
                    if (kw != null
                            && !kw.isBlank()
                            && lower.contains(kw.toLowerCase(Locale.ROOT))) {
                        return clean;
                    }
                }
            }
        }
        return null;
    }

    private static void triggerRareAlert(String detail) {
        alertedCurrentChest = true;
        var mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return;
        mc.gui.hud.setTimes(5, 45, 10);
        mc.gui.hud.setTitle(
                UiText.of("closechest.rare_title")
                        .copy()
                        .withStyle(
                                net.minecraft.ChatFormatting.GOLD,
                                net.minecraft.ChatFormatting.BOLD));
        mc.gui.hud.setSubtitle(Component.literal(detail).withColor(0xffffff55));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 1.0F));
    }

    static boolean isChestMenu(MenuType<?> type) {
        return type == MenuType.GENERIC_9x3 || type == MenuType.GENERIC_9x6;
    }

    static boolean isSecretChestTitle(Component title) {
        return isSecretChestTitle(title, safeTranslate(KEY_CHEST), safeTranslate(KEY_LARGE_CHEST));
    }

    static boolean isSecretChestTitle(
            Component title, String translatedChest, String translatedLargeChest) {
        if (title == null) return false;
        if (title.getContents() instanceof TranslatableContents tc) {
            String key = tc.getKey();
            if (KEY_CHEST.equals(key) || KEY_LARGE_CHEST.equals(key)) return true;
        }
        String clean = SkyblockContext.stripFormatting(title.getString()).strip();
        return isSecretChestTitleText(clean, translatedChest, translatedLargeChest);
    }

    static boolean isSecretChestTitleText(
            String cleanTitle, String translatedChest, String translatedLargeChest) {
        if (cleanTitle == null || cleanTitle.isEmpty()) return false;
        if ("Chest".equals(cleanTitle) || "Large Chest".equals(cleanTitle)) return true;
        if ("箱子".equals(cleanTitle) || "大型箱子".equals(cleanTitle)) return true;
        if (translatedChest != null
                && !translatedChest.isEmpty()
                && !KEY_CHEST.equals(translatedChest)
                && translatedChest.equals(cleanTitle)) return true;
        if (translatedLargeChest != null
                && !translatedLargeChest.isEmpty()
                && !KEY_LARGE_CHEST.equals(translatedLargeChest)
                && translatedLargeChest.equals(cleanTitle)) return true;
        return false;
    }

    static String detectFloor(Collection<String> sidebarLines) {
        if (sidebarLines == null) return "";
        for (String line : sidebarLines) {
            if (line == null || line.isEmpty()) continue;
            var match = FLOOR_PATTERN.matcher(SkyblockContext.stripFormatting(line).strip());
            if (match.find()) return match.group(1);
        }
        return "";
    }

    static boolean isInBoss(String floor, double x, double z, String dungeonPhase) {
        if (dungeonPhase != null
                && !dungeonPhase.isEmpty()
                && !"dungeon:clear".equals(dungeonPhase)) {
            return true;
        }
        if (floor == null || floor.isEmpty()) return false;
        return switch (floor) {
            case "F1", "M1" -> x > -71 && z > -39;
            case "F2", "M2", "F3", "M3", "F4", "M4" -> x > -39 && z > -39;
            case "F5", "M5", "F6", "M6" -> x > -39 && z > -7;
            case "F7", "M7" -> x > -7 && z > -7;
            default -> false;
        };
    }

    private static String detectDungeonFloor() {
        return detectFloor(OrbHudClient.sidebarLines());
    }

    private static String safeTranslate(String key) {
        try {
            return I18n.get(key);
        } catch (Throwable ignored) {
            return key;
        }
    }
}
