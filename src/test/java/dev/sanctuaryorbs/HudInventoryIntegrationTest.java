package dev.sanctuaryorbs;

import java.nio.file.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.ui.SettingsSearch;
import dev.sanctuaryorbs.ui.UiLanguage;
import dev.sanctuaryorbs.ui.UiStrings;

class HudInventoryIntegrationTest {
    @TempDir Path temp;

    @Test
    void oldConfigGainsDefaultsWithoutLosingLocalFixSettings() throws Exception {
        var file = temp.resolve("config.json");
        Files.writeString(
                file,
                "{\"orbGap\":80,\"lifeColor\":-123,\"scoreboard\":{\"replaceIp\":true,\"serverIp\":\"<gradient:#ff0000:#0000ff>Test</gradient>\"},\"fonts\":{\"latinScale\":1.5},\"notifications\":{\"seconds\":{\"clickgui\":17}}}");
        var c = OrbConfig.load(file);
        assertEquals(1, c.orbOpacity);
        assertFalse(
                c.inventoryHud.enabled || c.inventoryHud.equipment || c.inventoryHud.replaceHotbar);
        assertFalse(c.inventoryHud.petProgress);
        assertTrue(c.inventoryHud.petLevel);
        assertEquals(.6, c.inventoryHud.inventoryOpacity);
        assertEquals(1, c.inventoryHud.hotbarScale);
        assertEquals(-123, c.lifeColor);
        assertEquals(17, c.notifications.duration("fishing"));
        assertTrue(c.scoreboard.replaceIp);
        assertEquals("<gradient:#ff0000:#0000ff>Test</gradient>", c.scoreboard.serverIp);
        c.inventoryHud.enabled = c.inventoryHud.equipment = c.inventoryHud.replaceHotbar = true;
        c.orbOpacity = .37;
        c.inventoryHud.inventoryScale = 1.47;
        c.inventoryHud.hotbarColor = 0xff123456;
        c.inventoryHud.petProgress = true;
        c.inventoryHud.petLevel = false;
        c.save(file);
        var reloaded = OrbConfig.load(file);
        assertTrue(
                reloaded.inventoryHud.enabled
                        && reloaded.inventoryHud.equipment
                        && reloaded.inventoryHud.replaceHotbar);
        assertTrue(reloaded.inventoryHud.petProgress);
        assertFalse(reloaded.inventoryHud.petLevel);
        assertEquals(.37, reloaded.orbOpacity);
        assertEquals(1.47, reloaded.inventoryHud.inventoryScale);
        assertEquals(0xff123456, reloaded.inventoryHud.hotbarColor);
        assertEquals(c.scoreboard.serverIp, reloaded.scoreboard.serverIp);
    }

    @Test
    void malformedNewFieldsNormalizeAndLanguagesRemainSearchable() throws Exception {
        var file = temp.resolve("config.json");
        Files.writeString(file, "{\"orbOpacity\":10,\"inventoryHud\":null,\"hudPositions\":null}");
        var c = OrbConfig.load(file);
        assertEquals(1, c.orbOpacity);
        assertNotNull(c.inventoryHud);
        assertNotNull(c.hudPositions);
        for (String q :
                new String[] {
                    "Inventory HUD",
                    "背包",
                    "宠物",
                    "Equipment",
                    "hotbar",
                    "快捷栏",
                    "透明度",
                    "调整组件位置",
                    "Pet Growth",
                    "宠物 成长",
                    "满级",
                    "pet xp",
                    "pet experience"
                }) assertFalse(SettingsSearch.find(c, q).isEmpty(), q);
        assertTrue(SettingsSearch.entries(c).stream().noneMatch(e -> e.key().equals("hud.gap")));
        for (String key :
                new String[] {
                    "hud.editor",
                    "hud.opacity",
                    "hud.inventory.enabled",
                    "hud.hotbar.enabled",
                    "hud.inventory.equipment",
                    "hud.inventory.pet_progress",
                    "hud.inventory.pet_level",
                    "hud.inventory.pet_progress.hint",
                    "hud.inventory.pet_level.hint",
                    "pet.hud.current",
                    "pet.hud.total",
                    "pet.hud.level",
                    "pet.hud.unknown",
                    "pet.hud.none",
                    "pet.hud.cached",
                    "pet.hud.maxed",
                    "pet.hud.remaining"
                }) {
            assertNotEquals(key, UiStrings.text(UiLanguage.EN_US, "en_us", key));
            assertNotEquals(key, UiStrings.text(UiLanguage.ZH_CN, "zh_cn", key));
        }
    }

    @Test
    void enablingPetGrowthDoesNotEnableInventoryOrEquipment() throws Exception {
        var file = temp.resolve("pet-growth.json");
        Files.writeString(file, "{\"inventoryHud\":{\"petProgress\":true}}");
        var c = OrbConfig.load(file);
        assertTrue(c.inventoryHud.petProgress);
        assertTrue(c.inventoryHud.petLevel);
        assertFalse(c.inventoryHud.enabled);
        assertFalse(c.inventoryHud.equipment);
        assertFalse(c.inventoryHud.replaceHotbar);
        c.save(file);
        var reloaded = OrbConfig.load(file);
        assertTrue(reloaded.inventoryHud.petProgress);
        assertFalse(reloaded.inventoryHud.equipment);
    }

    @Test
    void storageOverlaySuppressesVanillaHudEvenWhenBetterHealthBarIsDisabled() {
        assertFalse(OrbHudClient.shouldRenderVanillaHud(true, false, true));
        assertFalse(OrbHudClient.shouldRenderVanillaHud(true, false, false));
        assertFalse(OrbHudClient.shouldRenderVanillaHud(true, true, false));
        assertTrue(OrbHudClient.shouldRenderVanillaHud(false, false, true));
        assertTrue(OrbHudClient.shouldRenderVanillaHud(false, true, false));
        assertFalse(OrbHudClient.shouldRenderVanillaHud(false, true, true));
    }

    @Test
    void shortCommandFallsBackToSeleOnConflict() {
        assertEquals("sel", OrbHudClient.resolveShortCommand(false));
        assertEquals("sele", OrbHudClient.resolveShortCommand(true));
    }
}
