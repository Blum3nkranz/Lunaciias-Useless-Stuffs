package dev.sanctuaryorbs.hud;

/** Resource math independent of Minecraft, shared by runtime, previews and tests. */
public final class ResourceMath {
    public record Health(ActionBarParser.Resource life, double shield) {}

    public record Layers(double base, double total) {}

    public static Health health(
            ActionBarParser.Resource actionbar, double vanillaHealth, double vanillaMax) {
        if (vanillaMax <= 0 || !Double.isFinite(vanillaHealth) || !Double.isFinite(vanillaMax))
            return new Health(
                    new ActionBarParser.Resource(
                            Math.min(actionbar.current(), actionbar.max()), actionbar.max()),
                    Math.max(0, actionbar.current() - actionbar.max()));
        // SkyBlock total HP includes absorption; vanilla HP gives the underlying life ratio.
        double life =
                Math.min(
                        actionbar.current(),
                        Math.round(Math.clamp(vanillaHealth / vanillaMax, 0, 1) * actionbar.max()));
        return new Health(
                new ActionBarParser.Resource(life, actionbar.max()),
                Math.max(0, actionbar.current() - life));
    }

    public static Layers layers(double current, double max, double extra) {
        double base = Math.clamp(current, 0, max), bonus = Math.max(0, extra);
        double capacity = Math.max(max, base + bonus);
        return new Layers(base / capacity, Math.min(1, (base + bonus) / capacity));
    }

    public static double reduction(double defense) {
        return Math.max(0, defense) / (Math.max(0, defense) + 100) * 100;
    }
}
