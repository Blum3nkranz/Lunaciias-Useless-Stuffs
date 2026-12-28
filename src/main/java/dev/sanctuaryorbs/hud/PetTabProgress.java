package dev.sanctuaryorbs.hud;

import java.util.List;
import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Pattern;
import dev.sanctuaryorbs.core.SkyblockContext;

/**
 * Passive Pet widget text only. Returned XP follows the server's displayed precision. Protocol
 * reference: NEU PetInfoOverlay's TAB_LIST_XP / TAB_LIST_PET_NAME formats; this parser is
 * independently written and does not use NEU's skills-based estimates.
 */
public final class PetTabProgress {
    private static final Pattern NAME =
            Pattern.compile("^\\[Lvl (\\d{1,4})]\\s*(?:\\[\\d+\\s*✦]\\s*)?(.+?)\\s*✦?$");
    private static final String NUMBER = "([0-9][0-9,]*(?:\\.[0-9]+)?[kKmMbB]?)";
    private static final Pattern XP =
            Pattern.compile(
                    "^"
                            + NUMBER
                            + "\\s*/\\s*"
                            + NUMBER
                            + "\\s+XP(?:\\s+\\([0-9]+(?:\\.[0-9]+)?%\\))?$");

    private PetTabProgress() {}

    /**
     * Call only for the currently confirmed, unambiguous cached pet. Unknown means there is no
     * complete matching observation; retain the menu snapshot.
     */
    public static PetProgress parse(List<String> tab, String expectedName, PetProgress cached) {
        if (tab == null || expectedName == null || cached == null || !cached.known())
            return PetProgress.unknown();
        String expected = petName(expectedName);
        if (expected.isEmpty()) return PetProgress.unknown();
        PetProgress found = PetProgress.unknown();
        for (var widget : widgets(tab)) {
            int level = widget.level;
            String name = widget.name, xpText = widget.xpText;
            boolean egg =
                    cached.type().equals("GOLDEN_DRAGON")
                            && level < 100
                            && name.equals("golden dragon egg")
                            && expected.equals("golden dragon");
            if (level < 1 || level > cached.maxLevel() || (!name.equals(expected) && !egg))
                continue;
            if (level == cached.maxLevel()) {
                if (found.known()) return PetProgress.unknown();
                // Full Pet identity plus its displayed cap proves completion even if the XP
                // row is absent or says +XP. Do not invent overflow or discard known menu XP.
                found =
                        cached.maxed()
                                ? cached
                                : PetProgress.fromLevel(cached.type(), cached.tier(), level, 0);
                continue;
            }
            if (xpText == null) continue;
            var matcher = XP.matcher(xpText);
            if (!matcher.matches()) continue;
            double current = number(matcher.group(1)), required = number(matcher.group(2));
            var progress = PetProgress.fromLevel(cached.type(), cached.tier(), level, current);
            if (!progress.known() || !Double.isFinite(required) || required <= 0) continue;
            // Abbreviated denominator can be rounded or truncated. It must still identify this
            // curve.
            double tolerance = precision(matcher.group(2));
            if (Math.abs(progress.levelRequiredXp() - required) > tolerance) continue;
            if (found.known()) return PetProgress.unknown(); // More than one widget is ambiguous.
            found = progress;
        }
        return found;
    }

    /** Level-only observation keeps unknown XP curves unknown while honoring a confirmed cap. */
    public static PetProgress.ObservedLevel level(
            List<String> tab, String expectedName, String type) {
        if (tab == null || expectedName == null) return PetProgress.unknownLevel();
        String expected = petName(expectedName);
        if (expected.isEmpty()) return PetProgress.unknownLevel();
        var found = PetProgress.unknownLevel();
        for (var widget : widgets(tab)) {
            var observed = PetProgress.observedLevel(type, widget.level);
            boolean egg =
                    observed.type().equals("GOLDEN_DRAGON")
                            && widget.level < 100
                            && widget.name.equals("golden dragon egg")
                            && expected.equals("golden dragon");
            if (!observed.known() || !widget.name.equals(expected) && !egg) continue;
            if (found.known()) return PetProgress.unknownLevel();
            found = observed;
        }
        return found;
    }

    // #if CHEAT
    public static PetProgress.ObservedLevel activeLevel(List<String> tab) {
        if (tab == null) return PetProgress.unknownLevel();
        var entries = widgets(tab);
        if (entries.size() != 1) return PetProgress.unknownLevel();
        var pet = entries.getFirst();
        return PetProgress.alertLevel(pet.name, pet.level);
    }
    // #endif

    private record Widget(int level, String name, String xpText) {}

    private static List<Widget> widgets(List<String> tab) {
        var widgets = new ArrayList<Widget>();
        for (int i = 0; i < tab.size(); i++) {
            String heading = clean(tab.get(i));
            if (!heading.equals("Pet") && !heading.startsWith("Pet:")) continue;
            String inline = heading.startsWith("Pet:") ? heading.substring(4).trim() : "";
            int level = -1;
            String name = "", xpText = null;
            boolean malformed = false;
            for (int j = inline.isEmpty() ? i + 1 : i; j < tab.size() && j <= i + 6; j++) {
                String line = j == i ? inline : clean(tab.get(j));
                if (line.isEmpty() || line.contains(":") || line.equals("Pet")) break;
                var named = NAME.matcher(line);
                if (named.matches()) {
                    if (level != -1) {
                        malformed = true;
                        break;
                    }
                    level = Integer.parseInt(named.group(1));
                    name = petName(named.group(2));
                } else if (XP.matcher(line).matches()) {
                    if (xpText != null) {
                        malformed = true;
                        break;
                    }
                    xpText = line;
                }
            }
            if (!malformed && level > 0) widgets.add(new Widget(level, name, xpText));
        }
        return widgets;
    }

    private static double number(String text) {
        try {
            String numeric = text.replace(",", "").toLowerCase(Locale.ROOT);
            double factor =
                    switch (numeric.charAt(numeric.length() - 1)) {
                        case 'k' -> 1_000;
                        case 'm' -> 1_000_000;
                        case 'b' -> 1_000_000_000;
                        default -> 1;
                    };
            return Double.parseDouble(
                            factor == 1 ? numeric : numeric.substring(0, numeric.length() - 1))
                    * factor;
        } catch (RuntimeException ignored) {
            return Double.NaN;
        }
    }

    private static double precision(String text) {
        char suffix = Character.toLowerCase(text.charAt(text.length() - 1));
        double multiplier =
                switch (suffix) {
                    case 'k' -> 1_000;
                    case 'm' -> 1_000_000;
                    case 'b' -> 1_000_000_000;
                    default -> 0;
                };
        if (multiplier == 0) return .00001;
        int point = text.indexOf('.');
        return multiplier / Math.pow(10, point < 0 ? 0 : text.length() - point - 2);
    }

    private static String clean(String text) {
        return SkyblockContext.stripFormatting(text).trim();
    }

    private static String petName(String text) {
        return clean(text).replace("✦", "").trim().toLowerCase(Locale.ROOT);
    }
}
