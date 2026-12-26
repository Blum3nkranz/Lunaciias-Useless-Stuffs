package dev.sanctuaryorbs.dungeon;

import java.util.List;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.ui.SettingsSearch;

class AutoCloseChestTest {
    @Test
    void matchesTranslatableChestKeysRegardlessOfLocale() {
        assertTrue(
                AutoCloseChest.isSecretChestTitle(
                        Component.translatable("container.chest"), "箱子", "大型箱子"));
        assertTrue(
                AutoCloseChest.isSecretChestTitle(
                        Component.translatable("container.chestDouble"), "箱子", "大型箱子"));
        assertTrue(
                AutoCloseChest.isSecretChestTitle(
                        Component.translatable("container.chest"), "チェスト", "ラージチェスト"));
        assertFalse(
                AutoCloseChest.isSecretChestTitle(
                        Component.translatable("container.enderchest"), "箱子", "大型箱子"));
    }

    @Test
    void matchesEnglishChineseAndCurrentLocaleLiteralTitles() {
        assertTrue(AutoCloseChest.isSecretChestTitle(Component.literal("Chest"), "箱子", "大型箱子"));
        assertTrue(
                AutoCloseChest.isSecretChestTitle(Component.literal("Large Chest"), "箱子", "大型箱子"));
        assertTrue(AutoCloseChest.isSecretChestTitle(Component.literal("箱子"), "箱子", "大型箱子"));
        assertTrue(AutoCloseChest.isSecretChestTitle(Component.literal("大型箱子"), "箱子", "大型箱子"));
        assertTrue(AutoCloseChest.isSecretChestTitle(Component.literal("§8箱子"), "箱子", "大型箱子"));
        assertTrue(AutoCloseChest.isSecretChestTitle(Component.literal("儲物箱"), "儲物箱", "大型儲物箱"));
        assertTrue(AutoCloseChest.isSecretChestTitle(Component.literal("大型儲物箱"), "儲物箱", "大型儲物箱"));
    }

    @Test
    void rejectsNamedDungeonAndSkyblockMenus() {
        for (String name :
                List.of(
                        "Wood Chest",
                        "Gold Chest",
                        "Diamond Chest",
                        "Emerald Chest",
                        "Obsidian Chest",
                        "Bedrock Chest",
                        "Ender Chest",
                        "Spirit Leap",
                        "Wardrobe (1/2)",
                        "SkyBlock Menu",
                        "Croesus",
                        "Click in order!",
                        "container.chest",
                        "container.chestDouble",
                        "")) {
            assertFalse(
                    AutoCloseChest.isSecretChestTitle(
                            Component.literal(name), "container.chest", "container.chestDouble"),
                    name);
        }
    }

    @Test
    void detectsDungeonFloorAndBossRoom() {
        assertEquals(
                "M5",
                AutoCloseChest.detectFloor(
                        List.of("SKYBLOCK", " §7⏣ §cThe Catacombs §7(M5)", "Cleared: 60%")));
        assertEquals("F7", AutoCloseChest.detectFloor(List.of(" §7⏣ §cThe Catacombs (F7)")));
        assertEquals("E", AutoCloseChest.detectFloor(List.of("The Catacombs (E)")));
        assertEquals("", AutoCloseChest.detectFloor(List.of("Dungeon Hub")));

        assertFalse(AutoCloseChest.isInBoss("M5", -100, -100, "dungeon:clear"));
        assertTrue(AutoCloseChest.isInBoss("M5", 0, 10, "dungeon:clear"));
        assertTrue(AutoCloseChest.isInBoss("M5", -100, -100, "dungeon:f5_boss"));
        assertFalse(AutoCloseChest.isInBoss("F7", -50, -50, "dungeon:clear"));
        assertTrue(AutoCloseChest.isInBoss("F7", 40, 40, "dungeon:clear"));
        assertFalse(AutoCloseChest.isInBoss("", 0, 0, "dungeon:clear"));
    }

    @Test
    void configDefaultsAndSearchIntegration() {
        var cfg = new OrbConfig();
        assertNotNull(cfg.closeChest);
        assertFalse(cfg.closeChest.enabled);
        assertTrue(cfg.closeChest.dungeonOnly);
        assertTrue(cfg.closeChest.skipBoss);

        for (String q : List.of("自动关闭箱子", "自动关箱", "Auto Close Chest", "secret chest")) {
            assertTrue(
                    SettingsSearch.find(cfg, q).stream()
                            .anyMatch(e -> e.section().equals("closechest")),
                    q);
        }
    }
}
