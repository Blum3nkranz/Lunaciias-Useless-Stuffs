package dev.sanctuaryorbs.dungeon;

import java.util.*;
import java.util.regex.Pattern;
import static dev.sanctuaryorbs.dungeon.LeapConfig.Context.*;
import static dev.sanctuaryorbs.dungeon.LeapConfig.PlayerClass;
import dev.sanctuaryorbs.core.SkyblockContext;

/**
 * GPL-3.0: Java adaptation of Quoi AutoLeap / Floor7 / Dungeon, jcnlk and contributors. Source:
 * 51c1eb006ff33ce537d9e1a227afa65779af5cb3; modified 2026-10-14. Retains manual target priority and
 * coordinates. Observers never perform actions.
 */
public final class LeapState {
    private static final Pattern FLOOR = Pattern.compile("The Catacombs \\(([FM][1-7]|E)\\)");
    private static final Pattern MEMBER =
            Pattern.compile(
                    "^\\[\\d+] (?:\\[[^]]+] )*(\\w{1,16})"
                        + " .*?\\((Healer|Mage|Berserk|Archer|Tank|DEAD)(?: [^)]*)?\\)$",
                    Pattern.CASE_INSENSITIVE);
    private static final Pattern DOOR_OPEN =
            Pattern.compile("^(?:\\[[^]]+] )?([A-Za-z0-9_]{1,16}) opened a (WITHER|Blood) door!$");
    private static final Pattern PARTY =
            Pattern.compile("^Party > (?:\\[[^]]+] )*([A-Za-z0-9_]{1,16}): (.+)$");
    private static final Pattern MELODY =
            Pattern.compile("(?i)(?:melody|(?:^|\\W)(?:1/3|2/3|33%|66%|67%)(?:$|\\W))");
    private static final Pattern MENU_NAME =
            Pattern.compile("^(?:\\[[^]]+]\\s*)*([A-Za-z0-9_]{1,16})$");

    public record Member(String name, PlayerClass playerClass, boolean dead) {}

    public record Position(double x, double y, double z) {}

    public record Selection(LeapConfig.Context context, String name, String error) {
        public boolean ready() {
            return error == null;
        }
    }

    private String floor = "", doorOpener = "", melody = "";
    private int bossPhase;
    private boolean bloodOpen;
    private final Map<String, Member> members = new LinkedHashMap<>();

    public static String clean(String text) {
        return SkyblockContext.stripFormatting(text).strip();
    }

    public boolean inDungeon() {
        return !floor.isEmpty();
    }

    public String targetLabel(String target) {
        var member = members.get(target.toLowerCase(Locale.ROOT));
        String abbreviation =
                member == null
                        ? "?"
                        : switch (member.playerClass()) {
                            case ARCHER -> "A";
                            case BERSERK -> "B";
                            case MAGE -> "M";
                            case TANK -> "T";
                            case HEALER -> "H";
                            default -> "?";
                        };
        return (member == null ? target : member.name()) + "[" + abbreviation + "]";
    }

    public void reset() {
        floor = "";
        doorOpener = "";
        melody = "";
        bossPhase = 0;
        bloodOpen = false;
        members.clear();
    }

    public void sidebar(Collection<String> lines) {
        String detected = "";
        for (String line : lines) {
            var match = FLOOR.matcher(clean(line));
            if (match.find()) {
                detected = match.group(1);
                break;
            }
        }
        if (!floor.equals(detected)) {
            reset();
            floor = detected;
        }
    }

    public void tab(Collection<String> lines) {
        var current = new LinkedHashMap<String, Member>();
        for (String line : lines) {
            var match = MEMBER.matcher(clean(line));
            if (!match.matches()) continue;
            String name = match.group(1), key = name.toLowerCase(Locale.ROOT);
            boolean dead = match.group(2).equalsIgnoreCase("DEAD");
            var previous = members.get(key);
            var clazz =
                    dead
                            ? previous == null ? PlayerClass.UNKNOWN : previous.playerClass()
                            : PlayerClass.valueOf(match.group(2).toUpperCase(Locale.ROOT));
            current.put(key, new Member(name, clazz, dead));
        }
        members.clear();
        members.putAll(current);
    }

    public void chat(String raw) {
        if (!inDungeon()) return;
        String message = clean(raw);
        var door = DOOR_OPEN.matcher(message);
        if (door.matches()) {
            doorOpener = door.group(1);
            if (door.group(2).equals("Blood")) bloodOpen = true;
        }
        if (message.equals("The BLOOD DOOR has been opened!")) bloodOpen = true;
        switch (message) {
            case "[BOSS] Maxor: WELL! WELL! WELL! LOOK WHO'S HERE!" -> bossPhase = 1;
            case "[BOSS] Storm: Pathetic Maxor, just like expected." -> bossPhase = 2;
            case "[BOSS] Goldor: Who dares trespass into my domain?" -> {
                bossPhase = 3;
                melody = "";
            }
            case "[BOSS] Necron: Finally, I heard so much about you. The Eye likes you very much.",
                    "[BOSS] Necron: You went further than any human before, congratulations." ->
                    bossPhase = 4;
            default -> {}
        }
        var party = PARTY.matcher(message);
        if (party.matches()
                && !party.group(2).endsWith(")")
                && MELODY.matcher(party.group(2)).find()) {
            var sender = members.get(party.group(1).toLowerCase(Locale.ROOT));
            if (sender != null && !sender.dead()) melody = sender.name();
        }
    }

    private boolean inBoss(Position p) {
        return switch (floor) {
            case "F1", "M1" -> p.x > -71 && p.z > -39;
            case "F2", "M2", "F3", "M3", "F4", "M4" -> p.x > -39 && p.z > -39;
            case "F5", "M5", "F6", "M6" -> p.x > -39 && p.z > -7;
            case "F7", "M7" -> p.x > -7 && p.z > -7;
            default -> false;
        };
    }

    public LeapConfig.Context context(LeapConfig c, Position p) {
        if (!inDungeon()) return null;
        if (!inBoss(p))
            return c.enabled(DOOR) && (!c.disableAfterBloodOpen || !bloodOpen) ? DOOR : null;
        if (!floor.equals("F7") && !floor.equals("M7")) return null;
        int phase = p.y > 210 ? 1 : p.y > 155 ? 2 : p.y > 100 ? 3 : p.y > 45 ? 4 : 5;
        boolean crystal =
                phase == 1
                        && (box(p, 78, 233, 46, 87, 243, 55) || box(p, 60, 233, 46, 69, 243, 55));
        boolean green = box(p, 24, 170, 4, 41, 172, 21), yellow = box(p, 24, 170, 86, 41, 172, 103);
        boolean purple = box(p, 95, 165, 86, 123, 172, 103),
                middle = box(p, 47, 64, 69, 62, 75, 84);
        if (c.enabled(CRYSTAL) && crystal) return CRYSTAL;
        if (c.enabled(PREDEV) && phase == 3 && (bossPhase == 1 || bossPhase == 2)) return PREDEV;
        if (c.enabled(RELIC) && phase == 5) return RELIC;
        if (c.enabled(P1) && phase == 1 && (!c.enabled(CRYSTAL) || !crystal)) return P1;
        if (c.enabled(P5) && middle) return P5;
        if (c.enabled(GREEN) && green) return GREEN;
        if (c.enabled(YELLOW) && yellow) return YELLOW;
        if (c.enabled(PURPLE) && purple) return PURPLE;
        if (c.enabled(PY) && bossPhase == 2 && box(p, 52, 169, 63, 59, 171, 70)) return PY;
        if (c.enabled(STORM) && phase == 2 && !purple && !green && !yellow) return STORM;
        if (c.enabled(MIDDLE) && phase == 4 && !middle) return MIDDLE;
        if (c.enabled(I4) && box(p, 62, 127, 34, 65, 130, 37)) return I4;
        if (phase != 3) return null;
        // Inclusive section bounds and ordering match Floor7.getStageAt().
        var section =
                p.x >= 89 && p.x <= 113 && p.z >= 30 && p.z <= 122
                        ? S1
                        : p.x >= 19 && p.x <= 111 && p.z >= 121 && p.z <= 145
                                ? S2
                                : p.x >= -6 && p.x <= 19 && p.z >= 51 && p.z <= 143
                                        ? S3
                                        : p.x >= -2 && p.x <= 90 && p.z >= 27 && p.z <= 51
                                                ? S4
                                                : null;
        return section != null && c.enabled(section) ? section : null;
    }

    private static boolean box(
            Position p, double x1, double y1, double z1, double x2, double y2, double z2) {
        return p.x >= x1 && p.x < x2 && p.y >= y1 && p.y < y2 && p.z >= z1 && p.z < z2;
    }

    public Selection select(LeapConfig c, Position p, String self) {
        var context = context(c, p);
        if (context == null) return new Selection(null, "", "leap.error.stage");
        var target = c.targets.get(context);
        String name;
        if (context == DOOR) name = doorOpener;
        else if (context == I4 && c.melodyTarget && !melody.isEmpty()) name = melody;
        else if (c.mode == LeapConfig.Mode.NAME) name = target.name.strip();
        else {
            if (target.playerClass == PlayerClass.UNKNOWN)
                return new Selection(context, "", "leap.error.target");
            var matches =
                    members.values().stream()
                            .filter(m ->
                                    !m.dead()
                                            && !m.name().equalsIgnoreCase(self)
                                            && m.playerClass() == target.playerClass)
                            .toList();
            if (matches.size() != 1)
                return new Selection(
                        context,
                        "",
                        matches.isEmpty() ? "leap.error.unavailable" : "leap.error.ambiguous");
            name = matches.getFirst().name();
        }
        if (name.isBlank()) return new Selection(context, "", "leap.error.target");
        if (name.equalsIgnoreCase(self)) return new Selection(context, name, "leap.error.self");
        var member = members.get(name.toLowerCase(Locale.ROOT));
        if (member != null && member.dead())
            return new Selection(context, name, "leap.error.unavailable");
        return new Selection(context, name, null);
    }

    /** A full username match; e.g. Ann must never select Anna. */
    public static boolean menuNameMatches(String display, String target) {
        var match = MENU_NAME.matcher(clean(display));
        return match.matches() && match.group(1).equalsIgnoreCase(target);
    }
}
