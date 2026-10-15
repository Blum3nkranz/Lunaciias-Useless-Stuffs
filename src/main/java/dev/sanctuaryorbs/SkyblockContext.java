package dev.sanctuaryorbs;

import java.util.Locale;
import java.util.regex.Pattern;

/** Recognise game state from server-supplied UI, not the address used to reach the server. */
public final class SkyblockContext {
    private static final Pattern FORMATTING=Pattern.compile("(?i)§[0-9a-fk-orx]");
    public static boolean hasSkyblockSidebar(boolean multiplayer,String title){
        if(!multiplayer||title==null)return false;
        return FORMATTING.matcher(title).replaceAll("").toUpperCase(Locale.ROOT).contains("SKYBLOCK");
    }
    public static boolean canShow(boolean enabled,boolean preview,boolean playerPresent,boolean spectator,
                                  boolean multiplayer,String title,boolean resourcesFresh){
        return enabled&&playerPresent&&!spectator&&(preview||(hasSkyblockSidebar(multiplayer,title)&&resourcesFresh));
    }
}
