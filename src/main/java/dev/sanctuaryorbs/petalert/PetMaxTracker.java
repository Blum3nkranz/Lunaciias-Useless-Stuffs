package dev.sanctuaryorbs.petalert;

import dev.sanctuaryorbs.hud.EquipmentPetData;
import dev.sanctuaryorbs.hud.PetProgress;
import dev.sanctuaryorbs.hud.PetTabProgress;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** A level-up event is sufficient. A TAB snapshot by itself is never a level-up. */
final class PetMaxTracker {
    private static final Pattern LEVEL_UP =
            Pattern.compile(
                    "^Your (?:\\[Lvl \\d{1,3}] )?(?:\\[\\d+\\s*✦] )?([A-Za-z0-9' -]{1,56}?)(?: ✦)?"
                            + " levell?ed up to level (\\d{1,3})!$");
    private final Map<String, Long> recent = new HashMap<>();
    private PetProgress.ObservedLevel last = PetProgress.unknownLevel();
    private String identity = "";
    private long ignoreTabUntil = Long.MIN_VALUE;

    record Notice(String name, int level) {}

    void reset() {
        recent.clear();
        last = PetProgress.unknownLevel();
        identity = "";
        ignoreTabUntil = Long.MIN_VALUE;
    }

    Notice message(String text, long now) {
        if (text == null || text.length() > 256) return null;
        if (EquipmentPetData.chatPet(text) != null) {
            last = PetProgress.unknownLevel();
            identity = "";
            // Autopet chat can arrive before the old TAB row disappears.
            ignoreTabUntil = now + 1500;
            return null;
        }
        var match = LEVEL_UP.matcher(EquipmentPetData.clean(text));
        if (!match.matches()) return null;
        var current = PetProgress.alertLevel(match.group(1), Integer.parseInt(match.group(2)));
        return current.maxed() ? notice(current, now) : null;
    }

    Notice tab(List<String> lines, String uuid, long now) {
        var current = PetTabProgress.activeLevel(lines);
        var before = last;
        boolean same = identity.equals(uuid);
        identity = uuid;
        last = now < ignoreTabUntil ? PetProgress.unknownLevel() : current;
        if (!same
                || !last.maxed()
                || !before.known()
                || before.maxed()
                || !before.type().equals(last.type())) return null;
        return notice(last, now);
    }

    private Notice notice(PetProgress.ObservedLevel level, long now) {
        Long previous = recent.get(level.type());
        if (previous != null && now - previous < 15000) return null;
        recent.put(level.type(), now);
        StringBuilder name = new StringBuilder();
        for (String word : level.type().split("_")) {
            if (!name.isEmpty()) name.append(' ');
            name.append(word.charAt(0)).append(word.substring(1).toLowerCase(Locale.ROOT));
        }
        return new Notice(name.toString(), level.level());
    }
}
