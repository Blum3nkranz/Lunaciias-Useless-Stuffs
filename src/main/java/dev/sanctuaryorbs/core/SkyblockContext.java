package dev.sanctuaryorbs.core;

import java.util.Locale;

/** Recognise game state from server-supplied UI, not the address used to reach the server. */
public final class SkyblockContext {
    public static String stripFormatting(String text) {
        if (text == null) return "";
        int first = text.indexOf('§');
        if (first < 0) return text;
        int len = text.length();
        var sb = new StringBuilder(len);
        sb.append(text, 0, first);
        for (int i = first; i < len; i++) {
            char c = text.charAt(i);
            if (c == '§' && i + 1 < len && isFormatCode(text.charAt(i + 1))) {
                i++;
                continue;
            }
            sb.append(c);
        }
        return sb.toString();
    }

    private static boolean isFormatCode(char c) {
        return (c >= '0' && c <= '9')
                || (c >= 'a' && c <= 'f')
                || (c >= 'A' && c <= 'F')
                || (c >= 'k' && c <= 'o')
                || (c >= 'K' && c <= 'O')
                || c == 'r'
                || c == 'R'
                || c == 'x'
                || c == 'X';
    }

    public static boolean hasSkyblockSidebar(boolean multiplayer, String title) {
        if (!multiplayer || title == null) return false;
        return stripFormatting(title).toUpperCase(Locale.ROOT).contains("SKYBLOCK");
    }

    public static boolean isOnSkyblock(
            boolean multiplayer, String title, boolean locationSkyblock) {
        return multiplayer && (locationSkyblock || hasSkyblockSidebar(true, title));
    }

    public static boolean canShowHud(
            boolean enabled,
            boolean preview,
            boolean playerPresent,
            boolean spectator,
            boolean onSkyblock) {
        return enabled && playerPresent && !spectator && (preview || onSkyblock);
    }

    public static boolean canShow(
            boolean enabled,
            boolean preview,
            boolean playerPresent,
            boolean spectator,
            boolean multiplayer,
            String title,
            boolean resourcesFresh) {
        return enabled
                && playerPresent
                && !spectator
                && (preview || (hasSkyblockSidebar(multiplayer, title) && resourcesFresh));
    }
}
