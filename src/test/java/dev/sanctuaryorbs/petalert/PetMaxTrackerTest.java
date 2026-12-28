package dev.sanctuaryorbs.petalert;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.Gson;

import dev.sanctuaryorbs.hud.InventoryHudConfig;

import org.junit.jupiter.api.Test;

import java.util.List;

class PetMaxTrackerTest {
    private final PetMaxTracker tracker = new PetMaxTracker();

    private static List<String> pet(int level, String name) {
        return List.of(
                "Pet:", "§6[Lvl " + level + "] " + name + " ✦", "50/100 XP (50%)", "Skills:");
    }

    private static String up(String name, int level) {
        return "Your " + name + " leveled up to level " + level + "!";
    }

    @Test
    void normalChat() {
        assertNull(tracker.message(up("Squid", 19), 0));
        assertEquals(
                new PetMaxTracker.Notice("Flying Fish", 100),
                tracker.message("§aYour §6Flying Fish§a leveled up to level §b100§a!", 10));
        assertEquals(
                new PetMaxTracker.Notice("Ender Dragon", 100),
                tracker.message(up("Ender Dragon", 100), 20));
        assertNotNull(tracker.message("Your [Lvl 99] Sheep ✦ levelled up to level 100!", 30));
    }

    @Test
    void dragonCap() {
        for (var s : List.of("Golden Dragon", "Rose Dragon", "Jade Dragon")) {
            assertNull(tracker.message(up(s, 100), 0));
            assertNull(tracker.message(up(s, 199), 1));
            assertEquals(new PetMaxTracker.Notice(s, 200), tracker.message(up(s, 200), 2));
        }
        assertNull(tracker.message(up("Golden Dragon Egg", 100), 3));
    }

    @Test
    void wrongAndUnknown() {
        for (String s :
                List.of(
                        "Steve: " + up("Sheep", 100),
                        up("Unknown Species", 100),
                        up("Sheep", 101),
                        up("Sheep", 0),
                        up("Eagle", 100),
                        "[Lvl 100] Sheep",
                        "You summoned your [Lvl 100] Sheep!",
                        "Pet Level 100",
                        "a".repeat(300))) assertNull(tracker.message(s, 0));
        assertNull(tracker.message(null, 2));
    }

    @Test
    void tabTransition() {
        assertNull(tracker.tab(pet(99, "Sheep"), "a", 10));
        assertNotNull(tracker.tab(pet(100, "Sheep"), "a", 11));
        assertNull(tracker.tab(pet(100, "Sheep"), "a", 20000));
        tracker.tab(pet(199, "Golden Dragon"), "", 10);
        assertNotNull(tracker.tab(pet(200, "Golden Dragon"), "", 11));
    }

    @Test
    void noInitialOrSwitchAlert() {
        assertNull(tracker.tab(pet(100, "Sheep"), "a", 0));
        tracker.tab(pet(99, "Sheep"), "a", 10);
        assertNull(tracker.tab(pet(100, "Sheep"), "b", 20));
        tracker.tab(pet(99, "Sheep"), "", 30);
        assertNull(tracker.tab(pet(100, "Rabbit"), "", 40));
        tracker.tab(pet(99, "Sheep"), "", 60);
        tracker.message("Autopet equipped your [Lvl 100] Sheep! VIEW RULE", 80);
        tracker.tab(pet(99, "Sheep"), "", 100);
        assertNull(tracker.tab(pet(100, "Sheep"), "", 1800));
    }

    @Test
    void missingOrAmbiguous() {
        for (var tab :
                List.of(
                        List.of("[Lvl 100] Sheep"),
                        List.of("Pet: [Lvl 100] Sheep", "Pet: [Lvl 99] Sheep"),
                        List.of("Pet:", "No pet equipped"),
                        List.of("Pet:", "[Lvl 100] Sheep", "[Lvl 100] Rabbit"))) {
            tracker.tab(pet(99, "Sheep"), "", 0);
            assertNull(tracker.tab(tab, "", 1));
            assertNull(tracker.tab(pet(100, "Sheep"), "", 2));
        }
    }

    @Test
    void chatAndTabDeduplicateBothWays() {
        tracker.tab(pet(99, "Sheep"), "a", 0);
        assertNotNull(tracker.message(up("Sheep", 100), 1));
        assertNull(tracker.tab(pet(100, "Sheep"), "a", 500));
        assertNull(tracker.message(up("Sheep", 100), 510));
        assertNotNull(tracker.message(up("Rabbit", 100), 540));
        tracker.tab(pet(99, "Sheep"), "a", 16000);
        assertNotNull(tracker.tab(pet(100, "Sheep"), "a", 17000));
        assertNull(tracker.message(up("Sheep", 100), 17100));
    }

    @Test
    void resetAcrossWorlds() {
        tracker.tab(pet(99, "Sheep"), "", 1);
        tracker.reset();
        assertNull(tracker.tab(pet(100, "Sheep"), "", 2));
        assertNotNull(tracker.message(up("Sheep", 100), 3));
        tracker.reset();
        assertNotNull(tracker.message(up("Sheep", 100), 4));
    }

    @Test
    void oldAndDamagedConfig() {
        var gson = new Gson();
        for (String json : List.of("{}", "{\"petAlert\":null}")) {
            var cfg = gson.fromJson(json, InventoryHudConfig.class);
            cfg.normalize();
            assertFalse(cfg.petAlert.enabled);
            assertTrue(cfg.petAlert.sound);
        }
        var c = new PetAlertConfig();
        c.pitch = -4;
        c.volume = 300;
        c.soundId = null;
        c.normalize();
        assertEquals(50, c.pitch);
        assertEquals(100, c.volume);
        assertEquals(PetAlertConfig.DEFAULT, c.soundId);
        c.enabled = true;
        c.soundId = "my_pack:alert";
        var copy = c.copy();
        copy.sound = false;
        var loaded = gson.fromJson(gson.toJson(copy), PetAlertConfig.class);
        assertTrue(c.sound);
        assertFalse(loaded.sound);
        assertTrue(loaded.enabled);
        assertEquals(c.soundId, loaded.soundId);
    }
}
