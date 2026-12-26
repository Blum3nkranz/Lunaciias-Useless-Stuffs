package dev.sanctuaryorbs;

import dev.sanctuaryorbs.invbuttons.InvButtonData;
import dev.sanctuaryorbs.invbuttons.InvButtonLayout;
import dev.sanctuaryorbs.invbuttons.InvButtonsConfig;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.ui.SettingsSearch;

class InvButtonsTest {
    @TempDir Path dir;

    @Test
    void configSchemaRoundTripsExactUserJsonFormat() throws Exception {
        Path file = dir.resolve("invbuttons.json");
        String sample =
                """
                {
                  "enabled": true,
                  "showTooltips": true,
                  "gridSnap": false,
                  "hideInCreative": false,
                  "buttons": [
                    {
                      "x": 76,
                      "y": 25,
                      "command": "/gfs toxic_arrow_poison 24",
                      "itemId": "minecraft:lime_dye",
                      "backgroundIndex": 1,
                      "anchorRight": false,
                      "anchorBottom": false
                    },
                    {
                      "x": 119,
                      "y": -18,
                      "command": "/viewstash item",
                      "itemId": "minecraft:blaze_spawn_egg",
                      "backgroundIndex": 0,
                      "anchorRight": false,
                      "anchorBottom": false
                    }
                  ]
                }
                """;
        Files.writeString(file, sample);
        InvButtonsConfig loaded = InvButtonsConfig.load(file);
        assertTrue(loaded.enabled);
        assertTrue(loaded.showTooltips);
        assertFalse(loaded.gridSnap);
        assertFalse(loaded.hideInCreative);
        assertEquals(2, loaded.buttons.size());
        assertEquals("/gfs toxic_arrow_poison 24", loaded.buttons.get(0).command);
        assertEquals(1, loaded.buttons.get(0).backgroundIndex);
        assertEquals(-18, loaded.buttons.get(1).y);

        Path savedFile = dir.resolve("saved.json");
        InvButtonsConfig.save(loaded, savedFile);
        InvButtonsConfig reloaded = InvButtonsConfig.load(savedFile);
        assertEquals(2, reloaded.buttons.size());
        assertEquals("minecraft:blaze_spawn_egg", reloaded.buttons.get(1).itemId);
    }

    @Test
    void profileSaveLoadListDeleteAndSanitization() {
        Path profilesDir = dir.resolve("profiles");
        var btns = List.of(new InvButtonData(10, 20, "/sacks", "minecraft:chest"));
        InvButtonsConfig.saveProfile(profilesDir, "Dungeons", btns);
        InvButtonsConfig.saveProfile(profilesDir, "Mining", btns);
        InvButtonsConfig.saveProfile(profilesDir, "../evil", btns);

        assertEquals(List.of("Dungeons", "Mining"), InvButtonsConfig.getProfileNames(profilesDir));
        var loaded = InvButtonsConfig.loadProfile(profilesDir, "Dungeons");
        assertNotNull(loaded);
        assertEquals(1, loaded.size());
        assertEquals("/sacks", loaded.getFirst().command);
        assertNull(InvButtonsConfig.loadProfile(profilesDir, "../evil"));

        InvButtonsConfig.deleteProfile(profilesDir, "Mining");
        assertEquals(List.of("Dungeons"), InvButtonsConfig.getProfileNames(profilesDir));
    }

    @Test
    void layoutResolvesPlayerInventoryContainerHidingAndAnchors() {
        InvButtonData upperInterior = new InvButtonData(76, 25, "/pb", "minecraft:potion");
        InvButtonData topExterior = new InvButtonData(119, -18, "/sacks", "minecraft:apple");
        InvButtonData rightFlushExterior =
                new InvButtonData(176, 2, "/call maxwell", "minecraft:raw_gold");
        InvButtonData lowerSlot =
                new InvButtonData(98, 90, "/wardrobe", "minecraft:leather_chestplate");
        InvButtonData anchored = new InvButtonData(-22, -22, "/hub", "minecraft:compass");
        anchored.anchorRight = true;
        anchored.anchorBottom = true;

        assertEquals(
                new InvButtonLayout.Pos(176, 75),
                InvButtonLayout.resolvePosition(upperInterior, 100, 50, 176, 166, true));
        assertNull(InvButtonLayout.resolvePosition(upperInterior, 100, 50, 176, 222, false));
        assertEquals(
                new InvButtonLayout.Pos(219, 32),
                InvButtonLayout.resolvePosition(topExterior, 100, 50, 176, 222, false));
        assertEquals(
                new InvButtonLayout.Pos(276, 52),
                InvButtonLayout.resolvePosition(rightFlushExterior, 100, 50, 176, 222, false));
        assertEquals(
                new InvButtonLayout.Pos(198, 50 + 90 + (222 - 166)),
                InvButtonLayout.resolvePosition(lowerSlot, 100, 50, 176, 222, false));
        assertEquals(
                new InvButtonLayout.Pos(100 + 176 - 22, 50 + 222 - 22),
                InvButtonLayout.resolvePosition(anchored, 100, 50, 176, 222, false));
    }

    @Test
    void snapAndOverlapCheckEnforceCleanPlacement() {
        assertEquals(new InvButtonLayout.Pos(25, 8), InvButtonLayout.snapPosition(24, 9, true));
        assertEquals(new InvButtonLayout.Pos(178, 2), InvButtonLayout.snapPosition(177, 1, true));
        assertEquals(
                new InvButtonLayout.Pos(42, -19), InvButtonLayout.snapPosition(42, -19, false));

        InvButtonData existing = new InvButtonData(25, 8, "/a", "minecraft:stone");
        assertTrue(InvButtonLayout.isOverlapping(List.of(existing), null, 30, 10));
        assertFalse(InvButtonLayout.isOverlapping(List.of(existing), existing, 25, 8));
        assertFalse(InvButtonLayout.isOverlapping(List.of(existing), null, 57, 8));
    }

    @Test
    void importExportRoundTripsAndNormalizesLegacyIds() {
        InvButtonData a = new InvButtonData(10, -20, "/cf", "minecraft:cookie");
        a.backgroundIndex = 2;
        a.anchorRight = true;
        String encoded = InvButtonLayout.exportButtons(List.of(a));
        List<InvButtonData> decoded = InvButtonLayout.importButtons(encoded);
        assertEquals(1, decoded.size());
        assertEquals("/cf", decoded.getFirst().command);
        assertEquals(2, decoded.getFirst().backgroundIndex);
        assertTrue(decoded.getFirst().anchorRight);

        String legacyJson =
                "{\"buttons\":[{\"x\":0,\"y\":0,\"cmd\":\"/pets\",\"item\":\"skull_item\"},{\"x\":20,\"y\":0,\"action\":\"/arm\",\"icon\":{\"id\":\"gold_barding\"}}]}";
        List<InvButtonData> legacy = InvButtonLayout.importButtons(legacyJson);
        assertEquals(2, legacy.size());
        assertEquals("minecraft:player_head", legacy.get(0).itemId);
        assertEquals("minecraft:golden_horse_armor", legacy.get(1).itemId);

        assertThrows(
                IllegalArgumentException.class,
                () -> InvButtonLayout.importButtons("not valid json"));
        assertThrows(IllegalArgumentException.class, () -> InvButtonLayout.importButtons("{}"));
    }

    @Test
    void customTexturesSupportBothNativeAndLegacyNamespaces() {
        assertNotNull(
                InvButtonData.resolveCustomTexture(
                        "sanctuary_orbs:textures/invbuttons/custom/pet.png"));
        assertNotNull(
                InvButtonData.resolveCustomTexture(
                        "inventorybuttons:textures/icons/custom/pet.png"));
        assertNull(InvButtonData.resolveCustomTexture("minecraft:diamond"));
    }

    @Test
    void bilingualSearchFindsInventoryButtonsInBothEditions() {
        var config = new OrbConfig();
        assertTrue(
                SettingsSearch.find(config, "背包按钮").stream()
                        .anyMatch(e -> e.section().equals("invbuttons")));
        assertTrue(
                SettingsSearch.find(config, "Inventory Buttons").stream()
                        .anyMatch(e -> e.section().equals("invbuttons")));
        assertTrue(
                SettingsSearch.find(config, "快捷按钮 编辑器").stream()
                        .anyMatch(e -> e.key().equals("invbuttons.open_editor")));
    }

    @Test
    void folderButtonNormalizesExpandsAndRoundTripsExportImport() {
        InvButtonData folder =
                new InvButtonData(178, 10, "/", InvButtonData.FOLDER_CLOSED_TEX.toString());
        folder.folder = true;
        folder.folderName = "Warps";
        folder.expandDirection = "auto";
        InvButtonData nested = new InvButtonData(0, 0, "/warp hub", "minecraft:compass");
        nested.folder = true; // Nested folders must be flattened on normalize
        folder.children.add(nested);
        folder.children.add(new InvButtonData(0, 0, "/ec", "minecraft:ender_chest"));
        folder.normalize();

        assertTrue(folder.folder);
        assertEquals("AUTO", folder.expandDirection);
        assertTrue(folder.usesDefaultFolderIcon());
        assertFalse(folder.children.get(0).folder);
        assertNotNull(
                InvButtonData.resolveCustomTexture(InvButtonData.FOLDER_CLOSED_TEX.toString()));
        assertNotNull(InvButtonData.resolveCustomTexture(InvButtonData.FOLDER_OPEN_TEX.toString()));

        // Right-side folder auto-expands RIGHT when room is available
        var anchor = InvButtonLayout.resolvePosition(folder, 100, 60, 176, 166, true);
        var layout =
                InvButtonLayout.resolveFolderLayout(folder, anchor, 100, 60, 176, 166, 640, 360);
        assertNotNull(layout);
        assertEquals("RIGHT", layout.direction());
        assertEquals(2, layout.childPositions().size());
        assertTrue(layout.trayX() > anchor.x());

        // Export & import preserves folder metadata and children
        String encoded = InvButtonLayout.exportButtons(List.of(folder));
        var restored = InvButtonLayout.importButtons(encoded);
        assertEquals(1, restored.size());
        assertTrue(restored.getFirst().folder);
        assertEquals("Warps", restored.getFirst().folderName);
        assertEquals(2, restored.getFirst().children.size());
        assertEquals("/warp hub", restored.getFirst().children.get(0).command);
        assertEquals("/ec", restored.getFirst().children.get(1).command);
    }
}
