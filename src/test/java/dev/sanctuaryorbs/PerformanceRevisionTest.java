package dev.sanctuaryorbs;

import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import dev.sanctuaryorbs.core.LocalWrites;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.esp.EspCondition;
import dev.sanctuaryorbs.esp.EspConfig;
import dev.sanctuaryorbs.esp.EspMatcher;
import dev.sanctuaryorbs.hud.HudComponent;
import dev.sanctuaryorbs.hud.HudLayout;
import dev.sanctuaryorbs.hud.HudPlacementConfig;

class PerformanceRevisionTest {
    @TempDir Path directory;

    @Test
    void layoutReusesUnchangedValuesButTracksInPlacePlacementsAndFonts() {
        var c = new OrbConfig();
        var first = HudLayout.resolve(c, 900, 500);
        for (int i = 0; i < 1000; i++) assertSame(first, HudLayout.resolve(c, 900, 500));
        c.lifeColor = 0xff000000;
        c.orbGap = 80;
        c.orbOpacity = .2;
        assertSame(first, HudLayout.resolve(c, 900, 500));
        c.hudPositions.positions.put(HudComponent.HEALTH, new HudPlacementConfig.Placement(.2, .3));
        var moved = HudLayout.resolve(c, 900, 500);
        assertNotSame(first, moved);
        c.hudPositions.positions.get(HudComponent.HEALTH).x = .7;
        assertNotEquals(
                moved.bounds(HudComponent.HEALTH).x(),
                HudLayout.resolve(c, 900, 500).bounds(HudComponent.HEALTH).x());
        var inventory = HudLayout.resolve(c, 900, 500);
        c.inventoryHud.enabled = true;
        inventory = HudLayout.resolve(c, 900, 500);
        assertNotSame(moved, inventory);
        assertTrue(inventory.enabled(HudComponent.INVENTORY));
        assertTrue(
                inventory.bounds(HudComponent.EXPERIENCE).y()
                        < moved.bounds(HudComponent.EXPERIENCE).y());
        c.inventoryHud.inventoryScale = 2;
        assertEquals(364, HudLayout.resolve(c, 900, 500).bounds(HudComponent.INVENTORY).width());
        c.hudPositions.resetAll();
        assertEquals(
                first.bounds(HudComponent.MANA).x(),
                HudLayout.resolve(c, 900, 500).bounds(HudComponent.MANA).x());
        assertNotSame(HudLayout.resolve(c, 900, 500), HudLayout.resolve(c, 500, 300));
    }

    private static EspCondition distance(EspCondition.Type type, double value) {
        var c = new EspCondition();
        c.type = type;
        c.distance = value;
        return c;
    }

    @Test
    void storageLinkageUsesActualDefaultInventoryPosition() {
        var c = new OrbConfig();
        c.inventoryHud.enabled = true;
        var original = HudLayout.resolve(c, 900, 500);
        assertTrue(original.inventoryAtDefault());
        var bounds = original.bounds(HudComponent.INVENTORY);
        c.hudPositions.place(HudComponent.INVENTORY, bounds, 900, 500);
        assertTrue(
                HudLayout.resolve(c, 900, 500).inventoryAtDefault(),
                "a manual placement at the exact default remains linked");
        c.hudPositions.place(HudComponent.INVENTORY, bounds.move(-10, 0), 900, 500);
        assertFalse(HudLayout.resolve(c, 900, 500).inventoryAtDefault());
        c.hudPositions.reset(HudComponent.INVENTORY);
        c.inventoryHud.inventoryScale = 1.5;
        c.inventoryHud.replaceHotbar = true;
        c.inventoryHud.hotbarScale = 1.5;
        assertTrue(
                HudLayout.resolve(c, 900, 500).inventoryAtDefault(),
                "automatic size and toggle layout remains linked");
        c.hudPositions.place(HudComponent.MANA, new HudLayout.Rect(1, 1, 84, 83), 900, 500);
        assertTrue(
                HudLayout.resolve(c, 900, 500).inventoryAtDefault(),
                "moving other HUD components does not disable inventory linkage");
    }

    private static EspCondition group(EspCondition.Type type, EspCondition... nodes) {
        var c = new EspCondition();
        c.type = type;
        c.children = new ArrayList<>(List.of(nodes));
        return c;
    }

    @Test
    void distanceBoundsPreserveOrAndNotAndEveryMatchingSubject() {
        var name = new EspCondition();
        name.text = "zombie";
        var bounded =
                group(EspCondition.Type.AND, name, distance(EspCondition.Type.DISTANCE_LT, 40));
        var mixed = group(EspCondition.Type.OR, bounded, name);
        var negated = group(EspCondition.Type.NOT, bounded);
        assertEquals(40, bounded.upperDistance());
        assertEquals(Double.POSITIVE_INFINITY, mixed.upperDistance());
        assertEquals(Double.POSITIVE_INFINITY, negated.upperDistance());
        for (var condition :
                List.of(
                        bounded,
                        mixed,
                        negated,
                        group(
                                EspCondition.Type.OR,
                                bounded,
                                distance(EspCondition.Type.DISTANCE_LT, 80)))) {
            var cfg = new EspConfig();
            var rule = new EspConfig.Rule();
            rule.simpleMode = false;
            rule.condition = condition;
            cfg.rules.add(rule);
            var matcher = new EspMatcher(cfg);
            for (int d = 0; d < 500; d++)
                for (String text : List.of("zombie", "skeleton")) {
                    var subject = new EspCondition.Subject(List.of(text), d);
                    if (matcher.match(subject) != null)
                        assertTrue(d <= matcher.maxDistance(), condition.type + " " + d);
                }
        }
    }

    @Test
    void queuedSnapshotsPreserveNewestVersionAndEveryRecordInOrder() throws Exception {
        var file = directory.resolve("persistent.json");
        var log = directory.resolve("records.jsonl");
        var completions = new ArrayList<CompletableFuture<Void>>();
        for (int i = 0; i < 150; i++) {
            var value = new JsonObject();
            value.addProperty("version", i);
            value.addProperty("pet", "Sheep 黑色");
            completions.add(LocalWrites.replace(file, value));
            completions.add(LocalWrites.append(log, value));
        }
        LocalWrites.await();
        for (var completion : completions) completion.join();
        assertEquals(
                149,
                JsonParser.parseString(Files.readString(file))
                        .getAsJsonObject()
                        .get("version")
                        .getAsInt());
        var lines = Files.readAllLines(log);
        assertEquals(150, lines.size());
        for (int i = 0; i < 150; i++)
            assertEquals(
                    i,
                    JsonParser.parseString(lines.get(i))
                            .getAsJsonObject()
                            .get("version")
                            .getAsInt());
        assertTrue(Files.readString(file).contains("Sheep 黑色"));
        assertFalse(Files.exists(directory.resolve("persistent.json.tmp")));
    }

    @Test
    void writeFailureIsReportedAndDoesNotStopLaterSaves() throws Exception {
        var parent = directory.resolve("blocked");
        Files.writeString(parent, "existing data");
        var failed = LocalWrites.replace(parent.resolve("file.json"), new JsonObject());
        var good = LocalWrites.replace(directory.resolve("after.json"), new JsonObject());
        LocalWrites.await();
        assertThrows(CompletionException.class, failed::join);
        good.join();
        assertEquals("existing data", Files.readString(parent));
        assertTrue(Files.exists(directory.resolve("after.json")));
    }
}
