package dev.sanctuaryorbs.hud;

public final class ScoreboardConfig {
    public static final int MAX_TEXT_LENGTH = 512;
    public boolean enabled = false,
            hideDate = false,
            hideServerId = false,
            replaceIp = false,
            replaceTitle = false;
    public String serverIp = "www.hypixel.net", customTitle = "SKYBLOCK";

    public void normalize() {
        serverIp = clean(serverIp, "www.hypixel.net");
        customTitle = clean(customTitle, "SKYBLOCK");
    }

    private static String clean(String value, String fallback) {
        String result = value == null ? fallback : value.replaceAll("[\\r\\n\\p{Cntrl}]", "");
        return result.length() > MAX_TEXT_LENGTH ? result.substring(0, MAX_TEXT_LENGTH) : result;
    }
}
