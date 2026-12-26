package dev.sanctuaryorbs.chat;

import dev.sanctuaryorbs.itemlist.MarketPrices;
import dev.sanctuaryorbs.itemlist.NeuData;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ChatRareDropTest {
    @TempDir Path dir;

    @Test
    void detectsSkyblockRareDropsAndRejectsPlayerSpoofing() {
        assertTrue(ChatHistory.isRareDropMessage("§6§lRARE DROP! §r§fEnchanted Bone"));
        assertTrue(
                ChatHistory.isRareDropMessage(
                        "§d§lCRAZY RARE DROP! §r§6(Judgement Core) §b(+215% Magic Find!)"));
        assertTrue(
                ChatHistory.isRareDropMessage(
                        "§c§lPRAY TO RNGESUS DROP! §r§5(Overflux Capacitor)"));
        assertTrue(ChatHistory.isRareDropMessage("§6§lPET DROP! §r§6Phoenix §b(+100% MF)"));
        assertTrue(ChatHistory.isRareDropMessage("§d§lRNG METER §freset for Warden Heart"));
        assertTrue(
                ChatHistory.isRareDropMessage(
                        "§6§lOUTSTANDING CATCH! §fYou caught a Titanic Experience Bottle!"));
        assertTrue(
                ChatHistory.isRareDropMessage(
                        "RARE  DROP! Rare Foraging Growth Boost (+135✯ Magic Find)"));
        assertTrue(
                ChatHistory.isRareDropMessage(
                        "CRAZY  RARE  DROP! (Pointy Eye) (+150✯ Magic Find)"));

        // RNG Meter progress lines must NOT be flagged as rare drops
        assertFalse(ChatHistory.isRareDropMessage("RNG Meter - 423,550 Stored XP"));
        assertFalse(ChatHistory.isRareDropMessage("  RNG Meter - 425,200 Stored XP"));
        assertFalse(ChatHistory.isRareDropMessage("§d  RNG Meter - 430,150 Stored XP"));

        assertFalse(ChatHistory.isRareDropMessage("[MVP+] PlayerName: RARE DROP! fake"));
        assertFalse(ChatHistory.isRareDropMessage("SomeGuy: PET DROP! Phoenix"));
        assertFalse(ChatHistory.isRareDropMessage("You earned 120 coins."));
    }

    @Test
    void storePersistsFavoriteFlagOnInsert() throws Exception {
        Path db = dir.resolve("chat.sqlite");
        try (var store = new ChatHistoryStore(db)) {
            store.add(
                    new ChatHistoryStore.Message(
                            0,
                            1000L,
                            0,
                            "s1/0",
                            "acc",
                            "mc.hypixel.net",
                            "SYSTEM_SERVER",
                            "RARE DROP! Test",
                            "",
                            false,
                            true),
                    null);
            store.add(
                    new ChatHistoryStore.Message(
                            0,
                            2000L,
                            0,
                            "s1/0",
                            "acc",
                            "mc.hypixel.net",
                            "SYSTEM_SERVER",
                            "Normal message",
                            "",
                            false,
                            false),
                    null);

            var favs =
                    store.query(
                            new ChatHistoryStore.Filter("", null, null, "", "", "", true), 0, 10);
            assertEquals(1, favs.size());
            assertTrue(favs.getFirst().favorite());
            assertEquals("RARE DROP! Test", favs.getFirst().text());
        }
    }

    @Test
    void importsGbkLogsCleanlyAndRepairsGarbledImports() throws Exception {
        Path logs = dir.resolve("logs");
        Files.createDirectory(logs);
        Charset gbk = Charset.forName("GB18030");
        String content =
                "[03:27:55] [Render thread/INFO]: [CHAT] §cAutopet §eequipped your §7[Lvl 100]"
                    + " §6Hound§e! 中文测试\n";
        Files.write(logs.resolve("2026-12-25-1.log"), content.getBytes(gbk));

        Path db = dir.resolve("gbk-chat.sqlite");
        try (var store = new ChatHistoryStore(db)) {
            int added = ChatLogImporter.scan(logs, store, () -> false, s -> {});
            assertEquals(1, added);
            var rows = store.query(ChatHistoryStore.Filter.all(), 0, 10);
            assertEquals(1, rows.size());
            String text = rows.getFirst().text();
            assertFalse(
                    text.contains("\uFFFD"), "Should not contain U+FFFD replacement char: " + text);
            assertTrue(text.contains("§cAutopet"), text);
            assertTrue(text.contains("中文测试"), text);
        }

        // Verify one-time repair deletes garbled IMPORTED rows while keeping clean rows
        Path repairDb = dir.resolve("repair.sqlite");
        try (var s =
                        java.sql.DriverManager.getConnection(
                                "jdbc:sqlite:" + repairDb.toAbsolutePath());
                var st = s.createStatement()) {
            st.execute(
                    "CREATE TABLE messages(id INTEGER PRIMARY KEY,time INTEGER NOT NULL,offset"
                        + " INTEGER NOT NULL,session TEXT NOT NULL,run TEXT NOT NULL DEFAULT"
                        + " '',account TEXT NOT NULL,server TEXT NOT NULL,source TEXT NOT NULL,text"
                        + " TEXT NOT NULL,styles TEXT NOT NULL,estimated INTEGER NOT NULL DEFAULT"
                        + " 0,favorite INTEGER NOT NULL DEFAULT 0,import_key TEXT UNIQUE)");
            st.execute(
                    "INSERT INTO messages(time,offset,session,account,server,source,text,styles)"
                        + " VALUES(100,0,'s','a','srv','IMPORTED','\uFFFD\uFFFDcAutopet','')");
            st.execute(
                    "INSERT INTO messages(time,offset,session,account,server,source,text,styles)"
                        + " VALUES(200,0,'s','a','srv','SYSTEM_SERVER','Clean live message','')");
        }
        try (var store = new ChatHistoryStore(repairDb)) {
            var rows = store.query(ChatHistoryStore.Filter.all(), 0, 10);
            assertEquals(1, rows.size());
            assertEquals("Clean live message", rows.getFirst().text());
        }
    }

    @Test
    void parsesDropValueAndEnforcesPriceThreshold() throws Exception {
        var wheel =
                ChatHistory.parseDropItem("VERY RARE DROP! (4x Hamster Wheel) (+130 Magic Find)");
        assertNotNull(wheel);
        assertEquals("Hamster Wheel", wheel.itemName());
        assertEquals(4, wheel.count());

        var core =
                ChatHistory.parseDropItem("§d§lCRAZY RARE DROP! §r§6(Judgement Core) §b(+215% MF)");
        assertNotNull(core);
        assertEquals("Judgement Core", core.itemName());
        assertEquals(1, core.count());

        var pet = ChatHistory.parseDropItem("§6§lPET DROP! §r§6Phoenix §b(+100% MF)");
        assertNotNull(pet);
        assertEquals("Phoenix", pet.itemName());
        assertEquals('6', pet.colorCode());

        assertEquals(0L, ChatHistory.parseCoinThreshold("0"));
        assertEquals(500_000L, ChatHistory.parseCoinThreshold("500k"));
        assertEquals(1_500_000L, ChatHistory.parseCoinThreshold("1.5m"));
        assertEquals(1_000_000_000L, ChatHistory.parseCoinThreshold("2b"));
        assertEquals(-1L, ChatHistory.parseCoinThreshold("abc"));

        Path repo = dir.resolve("neu.zip");
        try (var zip = new ZipOutputStream(Files.newOutputStream(repo))) {
            write(
                    zip,
                    "items/HAMSTER_WHEEL.json",
                    "{\"internalname\":\"HAMSTER_WHEEL\",\"displayname\":\"§9Hamster"
                        + " Wheel\",\"lore\":[\"§9RARE\"]}");
            write(
                    zip,
                    "items/PHOENIX;3.json",
                    "{\"internalname\":\"PHOENIX;3\",\"displayname\":\"§7[Lvl {LVL}]"
                        + " §5Phoenix\",\"lore\":[\"§5EPIC\"]}");
            write(
                    zip,
                    "items/PHOENIX;4.json",
                    "{\"internalname\":\"PHOENIX;4\",\"displayname\":\"§7[Lvl {LVL}]"
                        + " §6Phoenix\",\"lore\":[\"§6LEGENDARY\"]}");
            write(zip, "constants/parents.json", "{}");
            write(zip, "constants/petnums.json", "{}");
        }
        var data = NeuData.readZip(repo);
        var prices =
                new MarketPrices(
                        Map.of("PHOENIX;3", 10_000_000L, "PHOENIX;4", 120_000_000L),
                        Map.of(),
                        Map.of(
                                "HAMSTER_WHEEL",
                                new MarketPrices.BazaarEntry(
                                        20_000, 18_000, 20_000, 18_000, 100, 100)),
                        1L,
                        1L);

        // Threshold 0 stars all rare drops
        assertTrue(
                ChatHistory.shouldAutoFavorite(
                        "VERY RARE DROP! (4x Hamster Wheel)", true, 0L, data, prices));
        // 4x Hamster Wheel = 80k: below 100k, above 50k
        assertFalse(
                ChatHistory.shouldAutoFavorite(
                        "VERY RARE DROP! (4x Hamster Wheel)", true, 100_000L, data, prices));
        assertTrue(
                ChatHistory.shouldAutoFavorite(
                        "VERY RARE DROP! (4x Hamster Wheel)", true, 50_000L, data, prices));
        // Color-matched legendary Phoenix = 120M
        assertEquals(
                120_000_000.0,
                ChatHistory.estimateDropValue("§6§lPET DROP! §r§6Phoenix", data, prices),
                1e-6);
        assertTrue(
                ChatHistory.shouldAutoFavorite(
                        "§6§lPET DROP! §r§6Phoenix", true, 50_000_000L, data, prices));
        // Disabled toggle never stars
        assertFalse(
                ChatHistory.shouldAutoFavorite(
                        "§6§lPET DROP! §r§6Phoenix", false, 0L, data, prices));

        // Double-space drop parses cleanly
        var boost =
                ChatHistory.parseDropItem(
                        "RARE  DROP! Rare Foraging Growth Boost (+135✯ Magic Find)");
        assertNotNull(boost);
        assertEquals("Rare Foraging Growth Boost", boost.itemName());
        assertEquals(1, boost.count());
        var eye = ChatHistory.parseDropItem("CRAZY RARE DROP! (Pointy Eye) (+150✯ Magic Find)");
        assertNotNull(eye);
        assertEquals("Pointy Eye", eye.itemName());

        // Structured Component color extraction preserves Legendary vs Epic Phoenix rarity
        var goldComp =
                net.minecraft.network.chat.Component.empty()
                        .append(
                                net.minecraft.network.chat.Component.literal("PET DROP! ")
                                        .withColor(0xffaa00))
                        .append(
                                net.minecraft.network.chat.Component.literal("Phoenix")
                                        .withColor(0xffaa00));
        var epicComp =
                net.minecraft.network.chat.Component.empty()
                        .append(
                                net.minecraft.network.chat.Component.literal("PET DROP! ")
                                        .withColor(0xffaa00))
                        .append(
                                net.minecraft.network.chat.Component.literal("Phoenix")
                                        .withColor(0xaa00aa));
        assertEquals(
                "PHOENIX;4",
                ChatHistory.resolveDropNeuId(ChatHistory.toLegacyColoredText(goldComp), data));
        assertEquals(
                "PHOENIX;3",
                ChatHistory.resolveDropNeuId(ChatHistory.toLegacyColoredText(epicComp), data));
        assertEquals(
                120_000_000.0,
                ChatHistory.estimateDropValue(
                        ChatHistory.toLegacyColoredText(goldComp), data, prices),
                1e-6);
        assertEquals(
                10_000_000.0,
                ChatHistory.estimateDropValue(
                        ChatHistory.toLegacyColoredText(epicComp), data, prices),
                1e-6);
    }

    @Test
    void migrationUnstarsRngMeterProgressAndPreservesRealDrops() throws Exception {
        Path db = dir.resolve("rng-unstar.sqlite");
        try (var s = java.sql.DriverManager.getConnection("jdbc:sqlite:" + db.toAbsolutePath());
                var st = s.createStatement()) {
            st.execute(
                    "CREATE TABLE messages(id INTEGER PRIMARY KEY,time INTEGER NOT NULL,offset"
                        + " INTEGER NOT NULL,session TEXT NOT NULL,run TEXT NOT NULL DEFAULT"
                        + " '',account TEXT NOT NULL,server TEXT NOT NULL,source TEXT NOT NULL,text"
                        + " TEXT NOT NULL,styles TEXT NOT NULL,estimated INTEGER NOT NULL DEFAULT"
                        + " 0,favorite INTEGER NOT NULL DEFAULT 0,import_key TEXT UNIQUE)");
            st.execute(
                    "INSERT INTO"
                        + " messages(time,offset,session,account,server,source,text,styles,favorite)"
                        + " VALUES(100,0,'s','a','srv','SYSTEM_SERVER','RNG Meter - 423,550 Stored"
                        + " XP','',1)");
            st.execute(
                    "INSERT INTO"
                        + " messages(time,offset,session,account,server,source,text,styles,favorite)"
                        + " VALUES(200,0,'s','a','srv','SYSTEM_SERVER','CRAZY RARE DROP! (Pointy"
                        + " Eye) (+150✯ Magic Find)','',1)");
        }
        try (var store = new ChatHistoryStore(db)) {
            var favs =
                    store.query(
                            new ChatHistoryStore.Filter("", null, null, "", "", "", true), 0, 10);
            assertEquals(1, favs.size());
            assertEquals(
                    "CRAZY RARE DROP! (Pointy Eye) (+150✯ Magic Find)", favs.getFirst().text());
        }
    }

    private static void write(ZipOutputStream zip, String name, String text) throws Exception {
        zip.putNextEntry(new ZipEntry("NEU-fixture/" + name));
        zip.write(text.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
