package dev.sanctuaryorbs.chat;

import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ChatHistoryTest {
    @TempDir Path directory;

    private ChatHistoryStore open() throws Exception {
        return new ChatHistoryStore(directory.resolve("history.sqlite"));
    }

    private static ChatHistoryStore.Message message(long time, String session, String text) {
        return new ChatHistoryStore.Message(
                0,
                time,
                28800,
                session,
                "Alex / uuid",
                "mc.example",
                "SYSTEM_SERVER",
                text,
                "",
                false,
                false);
    }

    @Test
    void persistenceSearchLiteralUnicodeDatesAndFavorites() throws Exception {
        try (var store = open()) {
            store.begin();
            store.add(message(100, "a", "中文聊天 HELLO 100%"), null);
            store.add(message(200, "a", "中文聊天 HELLO 100%"), null);
            store.add(message(300, "b", "第三条 ★"), null);
            store.commit();
            assertEquals(
                    2,
                    store.query(
                                    new ChatHistoryStore.Filter(
                                            "中文", null, null, "", "", "", false),
                                    0,
                                    100)
                            .size());
            assertEquals(
                    2,
                    store.query(
                                    new ChatHistoryStore.Filter(
                                            "hello", null, null, "", "", "", false),
                                    0,
                                    100)
                            .size());
            assertEquals(
                    2,
                    store.query(
                                    new ChatHistoryStore.Filter(
                                            "100%", null, null, "", "", "", false),
                                    0,
                                    100)
                            .size());
            assertEquals(
                    1,
                    store.query(
                                    new ChatHistoryStore.Filter(
                                            "",
                                            150L,
                                            250L,
                                            "alex",
                                            "example",
                                            "SYSTEM_SERVER",
                                            false),
                                    0,
                                    100)
                            .size());
            assertTrue(
                    store.query(
                                    new ChatHistoryStore.Filter(
                                            "\"' OR 1=1", null, null, "", "", "", false),
                                    0,
                                    100)
                            .isEmpty());
            var messages = store.query(ChatHistoryStore.Filter.all(), 0, 100);
            store.favorite(List.of(messages.getFirst().id()), true);
            store.paused(true);
        }
        try (var store = open()) {
            assertTrue(store.paused());
            assertEquals(3, store.query(ChatHistoryStore.Filter.all(), 0, 100).size());
            assertEquals(
                    1,
                    store.query(
                                    new ChatHistoryStore.Filter("", null, null, "", "", "", true),
                                    0,
                                    100)
                            .size());
        }
    }

    @Test
    void importGrowingFileGzipAndTrueRepeatsAreIdempotent() throws Exception {
        Path logs = directory.resolve("logs");
        Files.createDirectory(logs);
        Path log = logs.resolve("2026-10-17-1.log");
        String first =
                "[12:00:00] [Render thread/INFO]: setup\n"
                    + "[12:00:01] [Render thread/INFO]: [CHAT] repeat\n"
                    + "[12:00:01] [Render thread/INFO]: [CHAT] repeat\n";
        Files.writeString(log, first);
        try (var store = open()) {
            ChatLogImporter.scan(logs, store, () -> false, s -> {});
            assertEquals(2, store.query(ChatHistoryStore.Filter.all(), 0, 100).size());
            Files.writeString(
                    log,
                    "[12:00:02] [Render thread/INFO]: [CHAT] added\n",
                    StandardOpenOption.APPEND);
            ChatLogImporter.scan(logs, store, () -> false, s -> {});
            assertEquals(3, store.query(ChatHistoryStore.Filter.all(), 0, 100).size());
            try (var gzip =
                    new GZIPOutputStream(
                            Files.newOutputStream(logs.resolve("2026-10-17-1.log.gz")))) {
                gzip.write(Files.readAllBytes(log));
            }
            ChatLogImporter.scan(logs, store, () -> false, s -> {});
            assertEquals(3, store.query(ChatHistoryStore.Filter.all(), 0, 100).size());
        }
    }

    @Test
    void ownedLiveSectionsDoNotReimportPausedChatAndUnknownMarkersRecoverArchive()
            throws Exception {
        Path logs = directory.resolve("logs");
        Files.createDirectory(logs);
        Files.writeString(
                logs.resolve("2026-10-17-1.log"),
                "[12:00:00] [Render thread/INFO]: [CHAT] before\n"
                    + "[12:00:01] [Render thread/INFO]: LUS_CHAT_HISTORY_SESSION ours\n"
                    + "[12:00:02] [Render thread/INFO]: [CHAT] already captured or paused\n"
                    + "[12:00:03] [Render thread/INFO]: LUS_CHAT_HISTORY_END ours\n"
                    + "[12:00:04] [Render thread/INFO]: [CHAT] after\n"
                    + "[12:00:05] [Render thread/INFO]: LUS_CHAT_HISTORY_SESSION other-db\n"
                    + "[12:00:06] [Render thread/INFO]: [CHAT] recovered\n");
        try (var store = open()) {
            store.ownSession("ours");
            store.pauseAt("ours", 0, true);
            ChatLogImporter.scan(logs, store, () -> false, s -> {});
            assertEquals(
                    List.of("recovered", "after", "before"),
                    store.query(ChatHistoryStore.Filter.all(), 0, 100).stream()
                            .map(ChatHistoryStore.Message::text)
                            .toList());
        }
    }

    @Test
    void contextStaysInSessionAndImportsHandleMidnight() throws Exception {
        Path logs = directory.resolve("logs");
        Files.createDirectory(logs);
        Files.writeString(
                logs.resolve("2026-10-17-1.log"),
                "[23:59:59] [Render thread/INFO]: [CHAT] yesterday\n"
                    + "[00:00:01] [Render thread/INFO]: [CHAT] tomorrow\n");
        try (var store = open()) {
            ChatLogImporter.scan(logs, store, () -> false, s -> {});
            var values = store.query(ChatHistoryStore.Filter.all(), 0, 100);
            assertEquals(2000, values.getFirst().time() - values.getLast().time());
            store.add(message(values.getFirst().time(), "different", "other"), null);
            assertEquals(2, store.context(values.getFirst(), 20).size());
        }
    }

    @Test
    void damagedArchiveDoesNotBlockOthersAndCrashTailIsRecovered() throws Exception {
        Path logs = directory.resolve("logs");
        Files.createDirectory(logs);
        Files.writeString(logs.resolve("2026-10-17-0.log.gz"), "broken gzip");
        Files.writeString(
                logs.resolve("2026-10-17-1.log"),
                "[12:00:00] [Render thread/INFO]: LUS_CHAT_HISTORY_SESSION ours\n"
                    + "[12:00:01] [Render thread/INFO]: [CHAT] repeat\n"
                    + "[12:00:01] [Render thread/INFO]: [CHAT] repeat\n"
                    + "[12:00:02] [Render thread/INFO]: [CHAT] crash tail\n");
        long time =
                LocalDate.of(2026, 10, 17)
                        .atTime(12, 0, 1)
                        .atZone(ZoneId.systemDefault())
                        .toInstant()
                        .toEpochMilli();
        try (var store = open()) {
            store.ownSession("ours");
            store.pauseAt("ours", 0, false);
            store.add(message(time, "ours/context1", "repeat"), null);
            var status = new ArrayList<String>();
            ChatLogImporter.scan(logs, store, () -> false, status::add);
            assertEquals(3, store.query(ChatHistoryStore.Filter.all(), 0, 100).size());
            assertTrue(status.stream().anyMatch(s -> s.startsWith("! 2026-10-17-0.log.gz")));
            ChatLogImporter.scan(logs, store, () -> false, status::add);
            assertEquals(3, store.query(ChatHistoryStore.Filter.all(), 0, 100).size());
        }
    }

    @Test
    void pauseAndResumeWithinOneLogSecondCannotLeakPausedMessages() throws Exception {
        Path logs = directory.resolve("logs");
        Files.createDirectory(logs);
        Files.writeString(
                logs.resolve("2026-10-17-1.log"),
                "[12:00:00] [Render thread/INFO]: LUS_CHAT_HISTORY_SESSION ours\n"
                    + "[12:00:01] [Render thread/INFO]: [CHAT] while paused\n"
                    + "[12:00:02] [Render thread/INFO]: [CHAT] after resume\n");
        long second =
                LocalDate.of(2026, 10, 17)
                        .atTime(12, 0, 1)
                        .atZone(ZoneId.systemDefault())
                        .toInstant()
                        .toEpochMilli();
        try (var store = open()) {
            store.ownSession("ours");
            store.pauseAt("ours", 0, false);
            store.pauseAt("ours", second + 100, true);
            store.pauseAt("ours", second + 900, false);
            ChatLogImporter.scan(logs, store, () -> false, s -> {});
            assertEquals(
                    List.of("after resume"),
                    store.query(ChatHistoryStore.Filter.all(), 0, 100).stream()
                            .map(ChatHistoryStore.Message::text)
                            .toList());
            store.pauseAt("same-millisecond", second, true);
            store.pauseAt("same-millisecond", second, false);
            assertTrue(store.pausedDuring("same-millisecond", second, second + 1000));
        }
    }

    @Test
    void undatedLogsAnchorFinalDayAndLiteralBackslashesDoNotDuplicateLiveChat() throws Exception {
        Path logs = directory.resolve("logs");
        Files.createDirectory(logs);
        Path log = logs.resolve("latest.log");
        Files.writeString(
                log,
                "[23:59:59] [Render thread/INFO]: LUS_CHAT_HISTORY_SESSION ours\n"
                    + "[23:59:59] [Render thread/INFO]: [CHAT] C:\\new\n"
                    + "[00:00:01] [Render thread/INFO]: [CHAT] next day\n");
        long before =
                LocalDate.of(2026, 10, 17)
                        .atTime(23, 59, 59)
                        .atZone(ZoneId.systemDefault())
                        .toInstant()
                        .toEpochMilli();
        Files.setLastModifiedTime(log, java.nio.file.attribute.FileTime.fromMillis(before + 3000));
        try (var store = open()) {
            store.ownSession("ours");
            store.pauseAt("ours", 0, false);
            store.add(message(before, "ours/context1", "C:\\new"), null);
            ChatLogImporter.scan(logs, store, () -> false, s -> {});
            var values = store.query(ChatHistoryStore.Filter.all(), 0, 100);
            assertEquals(2, values.size());
            assertEquals("C:\\new", values.getLast().text());
            assertEquals(2000, values.getFirst().time() - values.getLast().time());
            assertTrue(values.getFirst().estimated());
        }
    }

    @Test
    void favoriteRowTimestampIncludesDate() {
        long epoch =
                LocalDateTime.of(2026, 12, 26, 3, 15, 42)
                        .toInstant(ZoneOffset.ofHours(8))
                        .toEpochMilli();
        var normal =
                new ChatHistoryStore.Message(
                        1,
                        epoch,
                        28800,
                        "s",
                        "Alex",
                        "mc",
                        "SYSTEM_SERVER",
                        "hello",
                        "",
                        false,
                        false);
        var favorite =
                new ChatHistoryStore.Message(
                        2,
                        epoch,
                        28800,
                        "s",
                        "Alex",
                        "mc",
                        "SYSTEM_SERVER",
                        "rare drop",
                        "",
                        false,
                        true);
        assertEquals("[03:15:42]", ChatHistoryScreen.formatRowTimestamp(normal));
        assertEquals("[2026-12-26 03:15:42]", ChatHistoryScreen.formatRowTimestamp(favorite));
    }
}
