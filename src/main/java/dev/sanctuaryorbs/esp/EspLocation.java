package dev.sanctuaryorbs.esp;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.core.AdventureLocation;
import dev.sanctuaryorbs.core.SkyblockContext;
import dev.sanctuaryorbs.ui.UiText;

/** Skyblocker-aligned SkyBlock locations and Odin-aligned Dungeon boss phases. */
public final class EspLocation {
    public record Option(String id, String label, boolean dungeonPhase) {}

    public static final String ANY = "any";
    public static final String UNKNOWN = "unknown";
    public static final String DUNGEON = "dungeon";

    public static final List<Option> OPTIONS =
            List.of(
                    new Option(ANY, "Any World", false),
                    new Option("dynamic", "Private Island", false),
                    new Option("garden", "Garden", false),
                    new Option("hub", "Hub", false),
                    new Option("farming_1", "The Farming Islands", false),
                    new Option("foraging_1", "The Park", false),
                    new Option("combat_1", "Spider's Den", false),
                    new Option("combat_2", "Blazing Fortress", false),
                    new Option("combat_3", "The End", false),
                    new Option("crimson_isle", "Crimson Isle", false),
                    new Option("mining_1", "Gold Mine", false),
                    new Option("mining_2", "Deep Caverns", false),
                    new Option("mining_3", "Dwarven Mines", false),
                    new Option("fishing_1", "Backwater Bayou", false),
                    new Option("dungeon_hub", "Dungeon Hub", false),
                    new Option("winter", "Jerry's Workshop", false),
                    new Option("rift", "The Rift", false),
                    new Option("dark_auction", "Dark Auction", false),
                    new Option("crystal_hollows", "Crystal Hollows", false),
                    new Option(DUNGEON, "Dungeons", false),
                    new Option("kuudra", "Kuudra's Hollow", false),
                    new Option("mineshaft", "Glacite Mineshafts", false),
                    new Option("foraging_2", "Moonglade Marsh", false),
                    new Option("foraging_3", "Torrhus Canyon", false),
                    new Option("safari", "Safari", false),
                    new Option("lotus_atoll", "Lotus Atoll", false),
                    new Option(UNKNOWN, "Unknown", false),
                    new Option("dungeon:clear", "Dungeon Clear", true),
                    new Option("dungeon:f1_boss", "F1 / M1 Boss", true),
                    new Option("dungeon:f2_boss", "F2 / M2 Boss", true),
                    new Option("dungeon:f3_boss", "F3 / M3 Boss", true),
                    new Option("dungeon:f4_boss", "F4 / M4 Boss", true),
                    new Option("dungeon:f5_boss", "F5 / M5 Boss", true),
                    new Option("dungeon:f6_terracottas", "F6 Terracottas", true),
                    new Option("dungeon:f6_giants", "F6 Giants", true),
                    new Option("dungeon:f6_cleared", "F6 Cleared", true),
                    new Option("dungeon:f7_maxor", "F7 Maxor", true),
                    new Option("dungeon:f7_storm", "F7 Storm", true),
                    new Option("dungeon:f7_terminals", "F7 Terminals", true),
                    new Option("dungeon:f7_goldor", "F7 Goldor", true),
                    new Option("dungeon:f7_necron", "F7 Necron", true),
                    new Option("dungeon:f7_cleared", "F7 Cleared", true));

    private static final Set<String> KNOWN_MODES =
            Set.of(
                    "dynamic",
                    "garden",
                    "hub",
                    "farming_1",
                    "foraging_1",
                    "combat_1",
                    "combat_2",
                    "combat_3",
                    "crimson_isle",
                    "mining_1",
                    "mining_2",
                    "mining_3",
                    "fishing_1",
                    "dungeon_hub",
                    "winter",
                    "rift",
                    "dark_auction",
                    "crystal_hollows",
                    DUNGEON,
                    "kuudra",
                    "mineshaft",
                    "foraging_2",
                    "foraging_3",
                    "safari",
                    "lotus_atoll");

    private static final Pattern FLOOR_PATTERN =
            Pattern.compile("\\((?:[FM])([1-7])\\)", Pattern.CASE_INSENSITIVE);

    private static ClientLevel trackedLevel;
    private static int dungeonFloor;
    private static String dungeonPhase = "dungeon:clear";

    private EspLocation() {}

    public static boolean isValid(String id) {
        if (id == null || id.isBlank()) return false;
        for (var opt : OPTIONS) if (opt.id.equals(id)) return true;
        return false;
    }

    public static String normalize(String id) {
        if (id == null || id.isBlank() || ANY.equals(id)) return "";
        return isValid(id) ? id : "";
    }

    public static String label(String id) {
        String key = (id == null || id.isBlank()) ? ANY : id;
        for (var opt : OPTIONS) {
            if (opt.id.equals(key)) {
                if (ANY.equals(key)) return UiText.of("esp.location.any").getString();
                return opt.label;
            }
        }
        return UiText.of("esp.location.any").getString();
    }

    public static boolean matches(
            String wanted, boolean skyblock, String currentMode, String currentPhase) {
        if (wanted == null || wanted.isBlank() || ANY.equals(wanted)) return true;
        if (wanted.startsWith("dungeon:")) {
            return skyblock && DUNGEON.equals(currentMode) && wanted.equals(currentPhase);
        }
        if (UNKNOWN.equals(wanted)) {
            return !skyblock
                    || currentMode == null
                    || currentMode.isBlank()
                    || !KNOWN_MODES.contains(currentMode);
        }
        return skyblock && wanted.equals(currentMode);
    }

    public static void reset() {
        trackedLevel = null;
        dungeonFloor = 0;
        dungeonPhase = "dungeon:clear";
    }

    public static void syncLevel() {
        var mc = Minecraft.getInstance();
        var level = mc == null ? null : mc.level;
        if (level != trackedLevel) {
            trackedLevel = level;
            dungeonFloor = 0;
            dungeonPhase = "dungeon:clear";
        }
        if (level == null || !AdventureLocation.is(DUNGEON)) return;
        if (dungeonFloor == 0) {
            dungeonFloor = detectFloorFromSidebar();
        }
    }

    private static int detectFloorFromSidebar() {
        for (String line : OrbHudClient.sidebarLines()) {
            int floor = parseFloor(line);
            if (floor > 0) return floor;
        }
        return 0;
    }

    static int parseFloor(String text) {
        if (text == null || text.isBlank()) return 0;
        String clean = SkyblockContext.stripFormatting(text);
        var m = FLOOR_PATTERN.matcher(clean);
        if (!m.find()) return 0;
        return Integer.parseInt(m.group(1));
    }

    public static void onMessage(String raw) {
        if (!AdventureLocation.is(DUNGEON) || raw == null || raw.isBlank()) return;
        String clean = SkyblockContext.stripFormatting(raw).trim();
        String next = transitionPhase(dungeonFloor, dungeonPhase, clean);
        if (!next.equals(dungeonPhase)) dungeonPhase = next;
    }

    static String transitionPhase(int floor, String current, String cleanMessage) {
        if (cleanMessage == null || cleanMessage.isEmpty()) return current;
        String lower = cleanMessage.toLowerCase(Locale.ROOT);
        if (lower.startsWith("[boss] bonzo:")) return "dungeon:f1_boss";
        if (lower.startsWith("[boss] scarf:")) return "dungeon:f2_boss";
        if (lower.startsWith("[boss] the professor:")) return "dungeon:f3_boss";
        if (lower.startsWith("[boss] thorn:")) return "dungeon:f4_boss";
        if (lower.startsWith("[boss] livid:")) return "dungeon:f5_boss";
        if (lower.startsWith("[boss] sadan:")) {
            if (lower.contains("enough!")) return "dungeon:f6_giants";
            if (lower.contains("i am sorry") || lower.contains("father"))
                return "dungeon:f6_cleared";
            return current.startsWith("dungeon:f6_") ? current : "dungeon:f6_terracottas";
        }
        if (lower.startsWith("[boss] maxor:")) return "dungeon:f7_maxor";
        if (lower.startsWith("[boss] storm:")) return "dungeon:f7_storm";
        if (lower.startsWith("[boss] goldor:")) return "dungeon:f7_terminals";
        if (lower.contains("the core entrance is opening!")) return "dungeon:f7_goldor";
        if (lower.startsWith("[boss] necron:")) return "dungeon:f7_necron";
        if (lower.contains("extra stats")) {
            if (floor == 6 || current.startsWith("dungeon:f6_")) return "dungeon:f6_cleared";
            if (floor == 7 || current.startsWith("dungeon:f7_")) return "dungeon:f7_cleared";
        }
        if (lower.contains("defeated sadan")) return "dungeon:f6_cleared";
        if (lower.contains("defeated necron")) return "dungeon:f7_cleared";
        return current;
    }

    public static String currentDungeonPhase() {
        return dungeonPhase;
    }

    public static int currentDungeonFloor() {
        return dungeonFloor;
    }
}
