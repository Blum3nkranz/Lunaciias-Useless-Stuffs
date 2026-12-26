package dev.sanctuaryorbs.dungeon;

import java.util.EnumMap;
import java.util.Locale;

/** Manual-only adaptation of Quoi AutoLeap settings; see THIRD_PARTY_NOTICES.md. */
public final class LeapConfig {
    public boolean enabled;
    public boolean menuOnly;
    public boolean disableAfterBloodOpen;
    public boolean melodyTarget;
    public Mode mode = Mode.NAME;
    public EnumMap<Context, Target> targets = defaults();
    public PlayerClass preset = PlayerClass.UNKNOWN;
    public EnumMap<PlayerClass, Preset> presets = new EnumMap<>(PlayerClass.class);

    public static final class Preset {
        public Mode mode = Mode.CLASS;
        public boolean disableAfterBloodOpen, melodyTarget;
        public EnumMap<Context, Target> targets = defaults();
    }

    public String presetKey() {
        return preset == PlayerClass.UNKNOWN ? "leap.preset.custom" : preset.key();
    }

    public void selectPreset(PlayerClass next) {
        if (next == null || next == preset) return;
        var current = new Preset();
        current.mode = mode;
        current.targets = targets;
        current.disableAfterBloodOpen = disableAfterBloodOpen;
        current.melodyTarget = melodyTarget;
        presets.put(preset, current);
        var selected = presets.computeIfAbsent(next, k -> new Preset());
        preset = next;
        mode = selected.mode;
        targets = selected.targets;
        disableAfterBloodOpen = selected.disableAfterBloodOpen;
        melodyTarget = selected.melodyTarget;
    }

    public enum Mode {
        NAME,
        CLASS;

        public String key() {
            return "leap.mode." + name().toLowerCase(Locale.ROOT);
        }
    }

    public enum PlayerClass {
        UNKNOWN,
        HEALER,
        MAGE,
        BERSERK,
        ARCHER,
        TANK;

        public String key() {
            return "leap.class." + name().toLowerCase(Locale.ROOT);
        }

        public PlayerClass next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    public enum Context {
        DOOR,
        CRYSTAL,
        P1,
        PREDEV,
        GREEN,
        YELLOW,
        PURPLE,
        PY,
        STORM,
        I4,
        S1,
        S2,
        S3,
        S4,
        MIDDLE,
        P5,
        RELIC;

        public String key() {
            return "leap.context." + name().toLowerCase(Locale.ROOT);
        }
    }

    public static final class Target {
        public boolean enabled;
        public String name = "";
        public PlayerClass playerClass = PlayerClass.UNKNOWN;
    }

    private static EnumMap<Context, Target> defaults() {
        var map = new EnumMap<Context, Target>(Context.class);
        for (var context : Context.values()) map.put(context, new Target());
        map.get(Context.S1).playerClass = PlayerClass.HEALER;
        map.get(Context.S2).playerClass = PlayerClass.ARCHER;
        map.get(Context.S3).playerClass = PlayerClass.MAGE;
        map.get(Context.S4).playerClass = PlayerClass.MAGE;
        return map;
    }

    public void normalize() {
        if (mode == null) mode = Mode.NAME;
        if (preset == null) preset = PlayerClass.UNKNOWN;
        if (presets == null) presets = new EnumMap<>(PlayerClass.class);
        for (var p : presets.values())
            if (p != null) {
                if (p.mode == null) p.mode = Mode.CLASS;
                p.targets = normalizeTargets(p.targets);
            }
        presets.values().removeIf(java.util.Objects::isNull);
        targets = normalizeTargets(targets);
    }

    private static EnumMap<Context, Target> normalizeTargets(EnumMap<Context, Target> targets) {
        var defaults = defaults();
        if (targets == null) targets = defaults;
        for (var context : Context.values()) {
            if (targets.get(context) == null) targets.put(context, defaults.get(context));
            var target = targets.get(context);
            target.name = target.name == null ? "" : target.name.strip();
            if (target.playerClass == null) target.playerClass = PlayerClass.UNKNOWN;
        }
        return targets;
    }

    public boolean enabled(Context context) {
        return targets.get(context).enabled;
    }
}
