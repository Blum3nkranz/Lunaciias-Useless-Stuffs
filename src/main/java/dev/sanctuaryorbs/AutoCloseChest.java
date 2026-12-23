package dev.sanctuaryorbs;

import java.util.Collection;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.PlayerTeam;

/**
 * Automatically closes ordinary Dungeon secret chests by sending a close packet
 * and cancelling the client screen open. Fixes locale-dependent title matching
 * by recognizing both translation keys and localized/English titles.
 */
public final class AutoCloseChest {
    static final String KEY_CHEST = "container.chest";
    static final String KEY_LARGE_CHEST = "container.chestDouble";
    private static final Pattern FLOOR_PATTERN = Pattern.compile("The Catacombs \\(([FM][1-7]|E)\\)");

    private AutoCloseChest() {}

    /**
     * Called on the client main thread before vanilla opens a container screen.
     * Returns true when a close packet was sent and the open packet should be cancelled.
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

        String floor = detectDungeonFloor(mc);
        boolean inDungeon = AdventureLocation.is(EspLocation.DUNGEON) || !floor.isEmpty();
        if (config.dungeonOnly && !inDungeon) return false;

        if (config.skipBoss && inDungeon) {
            EspLocation.syncLevel(mc);
            if (isInBoss(floor, mc.player.getX(), mc.player.getZ(), EspLocation.currentDungeonPhase())) {
                return false;
            }
        }

        connection.send(new ServerboundContainerClosePacket(packet.getContainerId()));
        return true;
    }

    static boolean isChestMenu(MenuType<?> type) {
        return type == MenuType.GENERIC_9x3 || type == MenuType.GENERIC_9x6;
    }

    static boolean isSecretChestTitle(Component title) {
        return isSecretChestTitle(title, safeTranslate(KEY_CHEST), safeTranslate(KEY_LARGE_CHEST));
    }

    static boolean isSecretChestTitle(Component title, String translatedChest, String translatedLargeChest) {
        if (title == null) return false;
        if (title.getContents() instanceof TranslatableContents tc) {
            String key = tc.getKey();
            if (KEY_CHEST.equals(key) || KEY_LARGE_CHEST.equals(key)) return true;
        }
        String clean = SkyblockContext.stripFormatting(title.getString()).strip();
        return isSecretChestTitleText(clean, translatedChest, translatedLargeChest);
    }

    static boolean isSecretChestTitleText(String cleanTitle, String translatedChest, String translatedLargeChest) {
        if (cleanTitle == null || cleanTitle.isEmpty()) return false;
        if ("Chest".equals(cleanTitle) || "Large Chest".equals(cleanTitle)) return true;
        if ("箱子".equals(cleanTitle) || "大型箱子".equals(cleanTitle)) return true;
        if (translatedChest != null && !translatedChest.isEmpty() && !KEY_CHEST.equals(translatedChest)
            && translatedChest.equals(cleanTitle)) return true;
        if (translatedLargeChest != null && !translatedLargeChest.isEmpty() && !KEY_LARGE_CHEST.equals(translatedLargeChest)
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
        if (dungeonPhase != null && !dungeonPhase.isEmpty() && !"dungeon:clear".equals(dungeonPhase)) {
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

    private static String detectDungeonFloor(Minecraft mc) {
        var level = mc.level;
        if (level == null) return "";
        var scoreboard = level.getScoreboard();
        var sidebar = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (sidebar == null) return "";
        for (var entry : scoreboard.listPlayerScores(sidebar)) {
            if (entry.isHidden()) continue;
            String line = PlayerTeam.formatNameForTeam(scoreboard.getPlayersTeam(entry.owner()), entry.ownerName()).getString();
            var match = FLOOR_PATTERN.matcher(SkyblockContext.stripFormatting(line).strip());
            if (match.find()) return match.group(1);
        }
        return "";
    }

    private static String safeTranslate(String key) {
        try {
            return I18n.get(key);
        } catch (Throwable ignored) {
            return key;
        }
    }
}
