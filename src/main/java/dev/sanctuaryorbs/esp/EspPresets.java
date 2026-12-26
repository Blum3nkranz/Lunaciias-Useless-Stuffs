package dev.sanctuaryorbs.esp;

import java.util.List;
import java.util.function.Supplier;

/** Built-in one-click Custom ESP rule templates (compatible with both Cheat and Legit editions). */
public final class EspPresets {
    public record Preset(String id, String key, Supplier<EspConfig.Rule> factory) {}

    public static final List<Preset> ALL =
            List.of(
                    new Preset(
                            "dungeon_star",
                            "esp.preset.dungeon_star",
                            () -> {
                                var r = new EspConfig.Rule();
                                r.name = "Star Mob";
                                r.simpleMode = true;
                                r.nameContains = "✯";
                                r.location = EspLocation.DUNGEON;
                                r.color = "#FFD54F";
                                r.width = 2.5f;
                                r.maxDistance = 64;
                                return r;
                            }),
                    new Preset(
                            "dungeon_bat",
                            "esp.preset.dungeon_bat",
                            () -> {
                                var r = new EspConfig.Rule();
                                r.name = "Secret Bat";
                                r.simpleMode = true;
                                r.mobType = "minecraft:bat";
                                r.location = EspLocation.DUNGEON;
                                r.color = "#55FF88";
                                r.width = 2.5f;
                                r.tracer = true;
                                r.maxDistance = 48;
                                return r;
                            }),
                    new Preset(
                            "crimson_miniboss",
                            "esp.preset.crimson_miniboss",
                            () -> {
                                var r = new EspConfig.Rule();
                                r.name = "Crimson Miniboss";
                                r.simpleMode = false;
                                r.color = "#FF5555";
                                r.width = 3.0f;
                                r.condition =
                                        and(
                                                loc("crimson_isle"),
                                                or(
                                                        name("Ashfang"),
                                                        name("Mage Outlaw"),
                                                        name("Barbarian Duke"),
                                                        name("Bladesoul"),
                                                        name("Magma Boss")));
                                return r;
                            }),
                    new Preset(
                            "mythological",
                            "esp.preset.mythological",
                            () -> {
                                var r = new EspConfig.Rule();
                                r.name = "Mythological";
                                r.simpleMode = false;
                                r.color = "#F59E0B";
                                r.width = 2.5f;
                                r.condition =
                                        and(
                                                loc("hub"),
                                                or(
                                                        name("Minos"),
                                                        name("Gaia Construct"),
                                                        name("Siamese"),
                                                        name("Minotaur")));
                                return r;
                            }));

    private static EspCondition name(String term) {
        var c = new EspCondition();
        c.type = EspCondition.Type.NAME_CONTAINS;
        c.text = term;
        return c;
    }

    private static EspCondition loc(String location) {
        var c = new EspCondition();
        c.type = EspCondition.Type.IN_LOCATION;
        c.location = location;
        return c;
    }

    private static EspCondition or(EspCondition... items) {
        var c = new EspCondition();
        c.type = EspCondition.Type.OR;
        c.children.addAll(List.of(items));
        return c;
    }

    private static EspCondition and(EspCondition... items) {
        var c = new EspCondition();
        c.type = EspCondition.Type.AND;
        c.children.addAll(List.of(items));
        return c;
    }

    private EspPresets() {}
}
