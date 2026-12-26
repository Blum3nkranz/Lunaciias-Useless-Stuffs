package dev.sanctuaryorbs.storage;

import java.util.regex.Pattern;
import dev.sanctuaryorbs.core.SkyblockContext;

/** NoammAddons CC0 page addressing; player slots are never part of a saved storage page. */
public record StoragePage(int index, int rows) {
    private static final Pattern ENDER =
            Pattern.compile("^Ender Chest (?:✦ )?\\((\\d+)/(\\d+)\\)(?:.*)$");
    private static final Pattern BACKPACK =
            Pattern.compile("^.*Backpack (?:✦ )?\\(Slot #(\\d+)\\)(?:.*)$");

    public static StoragePage parse(String title, int rows) {
        if (rows < 2 || rows > 6) return null;
        String name = SkyblockContext.stripFormatting(title).strip();
        var ender = ENDER.matcher(name);
        if (ender.matches()) {
            int n = Integer.parseInt(ender.group(1));
            return n >= 1 && n <= 9 ? new StoragePage(n - 1, rows - 1) : null;
        }
        var pack = BACKPACK.matcher(name);
        if (pack.matches()) {
            int n = Integer.parseInt(pack.group(1));
            return n >= 1 && n <= 18 ? new StoragePage(n + 8, rows - 1) : null;
        }
        return null;
    }

    public String command() {
        return command(index);
    }

    public static String command(int index) {
        if (index < 0 || index >= 27) throw new IllegalArgumentException();
        return index < 9 ? "enderchest " + (index + 1) : "backpack " + (index - 8);
    }

    public static String label(int index) {
        return index < 9 ? "Ender Chest " + (index + 1) : "Backpack " + (index - 8);
    }

    /** Unknown items/empty packets must not be treated as evidence that a page is locked. */
    static int access(String name, boolean redPane) {
        name = name.strip().toLowerCase(java.util.Locale.ROOT);
        if (name.equals("locked page") || redPane && name.contains("locked")) return -1;
        return name.matches("ender chest page \\d+") ? 1 : 0;
    }
}
