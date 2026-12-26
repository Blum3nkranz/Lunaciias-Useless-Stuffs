package dev.sanctuaryorbs.chat;

import dev.sanctuaryorbs.itemlist.MarketPrices;
import dev.sanctuaryorbs.itemlist.NeuData;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class DropLedgerTest {
    @TempDir Path temp;

    @Test
    void summarizesDropsRecoversRarityColorsAndGroupsSessions() throws Exception {
        Path repo = temp.resolve("neu.zip");
        try (var zip = new ZipOutputStream(Files.newOutputStream(repo))) {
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
            write(
                    zip,
                    "items/HAMSTER_WHEEL.json",
                    "{\"internalname\":\"HAMSTER_WHEEL\",\"displayname\":\"§9Hamster"
                        + " Wheel\",\"lore\":[\"§9RARE\"]}");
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
                                        25_000, 20_000, 25_000, 20_000, 100, 100)),
                        1L,
                        1L);

        String goldStyles =
                "[{\"text\":\"PET DROP!"
                    + " \",\"color\":16755200},{\"text\":\"Phoenix\",\"color\":16755200}]";
        String purpleStyles =
                "[{\"text\":\"PET DROP!"
                    + " \",\"color\":16755200},{\"text\":\"Phoenix\",\"color\":11141290}]";

        var messages =
                List.of(
                        new ChatHistoryStore.Message(
                                1,
                                1000L,
                                0,
                                "runA/0",
                                "acc",
                                "mc.hypixel.net",
                                "SYSTEM_SERVER",
                                "PET DROP! Phoenix",
                                goldStyles,
                                false,
                                true),
                        new ChatHistoryStore.Message(
                                2,
                                2000L,
                                0,
                                "runA/1",
                                "acc",
                                "mc.hypixel.net",
                                "SYSTEM_SERVER",
                                "RNG Meter - 423,550 Stored XP",
                                "",
                                false,
                                false),
                        new ChatHistoryStore.Message(
                                3,
                                3000L,
                                0,
                                "runA/1",
                                "acc",
                                "mc.hypixel.net",
                                "PLAYER",
                                "[MVP+] Fake: PET DROP! Phoenix",
                                goldStyles,
                                false,
                                false),
                        new ChatHistoryStore.Message(
                                4,
                                4000L,
                                0,
                                "runB/0",
                                "acc",
                                "mc.hypixel.net",
                                "SYSTEM_SERVER",
                                "VERY RARE DROP! (4x Hamster Wheel) (+130 Magic Find)",
                                "",
                                false,
                                true),
                        new ChatHistoryStore.Message(
                                5,
                                5000L,
                                0,
                                "runB/0",
                                "acc",
                                "mc.hypixel.net",
                                "SYSTEM_SERVER",
                                "PET DROP! Phoenix",
                                purpleStyles,
                                false,
                                true));

        var summary = DropLedger.summarize(messages, data, prices);
        assertEquals(3, summary.totalDrops());
        assertEquals(3, summary.pricedDrops());
        assertEquals(130_100_000.0, summary.totalValue(), 1e-6);
        assertEquals(2, summary.sessions().size());

        // Newest session first (runB)
        assertEquals("runB", summary.sessions().get(0).session());
        assertEquals(2, summary.sessions().get(0).drops());
        assertEquals(10_100_000.0, summary.sessions().get(0).totalValue(), 1e-6);

        assertEquals("runA", summary.sessions().get(1).session());
        assertEquals(1, summary.sessions().get(1).drops());
        assertEquals(120_000_000.0, summary.sessions().get(1).totalValue(), 1e-6);
    }

    private static void write(ZipOutputStream zip, String name, String text) throws Exception {
        zip.putNextEntry(new ZipEntry("NEU-fixture/" + name));
        zip.write(text.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
