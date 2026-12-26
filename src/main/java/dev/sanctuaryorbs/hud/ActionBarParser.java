package dev.sanctuaryorbs.hud;

import java.util.regex.Pattern;
import dev.sanctuaryorbs.core.SkyblockContext;

/** Independent parser for the public SkyBlock action-bar protocol. */
public final class ActionBarParser {
    private static final String NUMBER = "([0-9][0-9,]*(?:\\.[0-9]+)?)";
    private static final Pattern HEALTH =
            Pattern.compile(NUMBER + "\\s*/\\s*" + NUMBER + "\\s*[❤♥\\uE010]");
    private static final Pattern MANA =
            Pattern.compile(
                    NUMBER
                            + "\\s*/\\s*"
                            + NUMBER
                            + "\\s*[✎\\uE003](?:\\s*Mana)?(?:\\s*"
                            + NUMBER
                            + "\\s*[ʬ\\uE017])?");
    private static final Pattern DEFENSE = Pattern.compile(NUMBER + "\\s*[❈\\uE008]");
    private static final Pattern VITALITY =
            Pattern.compile(NUMBER + "\\s*/\\s*" + NUMBER + "\\s*[♨\\uE028]");

    public record Resource(double current, double max) {
        public double ratio() {
            return Math.clamp(current / max, 0, 1);
        }
    }

    public record Update(
            Resource health, Resource mana, Double defense, Double overflow, Resource vitality) {}

    public static Update parse(String input) {
        String text = SkyblockContext.stripFormatting(input).replace('\u00a0', ' ');
        var h = HEALTH.matcher(text);
        var m = MANA.matcher(text);
        var d = DEFENSE.matcher(text);
        var v = VITALITY.matcher(text);
        Resource hp = h.find() ? resource(h.group(1), h.group(2)) : null;
        boolean hasMana = m.find();
        Resource mp = hasMana ? resource(m.group(1), m.group(2)) : null;
        Double overflow = hasMana ? (m.group(3) == null ? 0d : number(m.group(3))) : null;
        return new Update(
                hp,
                mp,
                d.find() ? number(d.group(1)) : null,
                overflow,
                v.find() ? resource(v.group(1), v.group(2)) : null);
    }

    private static Resource resource(String value, String max) {
        double a = number(value), b = number(max);
        return Double.isFinite(a) && Double.isFinite(b) && b > 0 ? new Resource(a, b) : null;
    }

    private static double number(String text) {
        return Double.parseDouble(text.replace(",", ""));
    }
}
