package dev.sanctuaryorbs.chat;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/** Opt-in volume test: LUS_CHAT_BENCHMARK=1, isolated temporary data only. */
@EnabledIfEnvironmentVariable(named = "LUS_CHAT_BENCHMARK", matches = "1")
class ChatHistoryBenchmarkTest {
    @TempDir Path directory;

    @Test
    void millionMessagesArePagedWithoutLoadingTheArchive() throws Exception {
        try (var store = new ChatHistoryStore(directory.resolve("million.sqlite"))) {
            long start = System.nanoTime();
            for (int batch = 0; batch < 1000; batch++) {
                store.begin();
                for (int i = 0; i < 1000; i++) {
                    int n = batch * 1000 + i;
                    store.add(
                            new ChatHistoryStore.Message(
                                    0,
                                    n * 1000L,
                                    0,
                                    "benchmark/session",
                                    "fixture",
                                    "local-only",
                                    "SYSTEM_SERVER",
                                    "合成聊天 "
                                            + n
                                            + " item "
                                            + (n % 10 == 0 ? "Hyperion" : "ordinary"),
                                    "",
                                    false,
                                    false),
                            null);
                }
                store.commit();
            }
            System.out.println(
                    "LUS_CHAT_MILLION_INSERT_MS " + (System.nanoTime() - start) / 1_000_000d);
            start = System.nanoTime();
            var page =
                    store.query(
                            new ChatHistoryStore.Filter("hyperion", null, null, "", "", "", false),
                            0,
                            100);
            System.out.println(
                    "LUS_CHAT_MILLION_FTS_PAGE_MS " + (System.nanoTime() - start) / 1_000_000d);
            assertEquals(100, page.size());
            start = System.nanoTime();
            page =
                    store.query(
                            new ChatHistoryStore.Filter("聊天", null, null, "", "", "", false),
                            0,
                            100);
            System.out.println(
                    "LUS_CHAT_MILLION_SHORT_PAGE_MS " + (System.nanoTime() - start) / 1_000_000d);
            assertEquals(100, page.size());
            start = System.nanoTime();
            assertTrue(
                    store.query(
                                    new ChatHistoryStore.Filter(
                                            "不存在的记录", null, null, "", "", "", false),
                                    0,
                                    100)
                            .isEmpty());
            System.out.println(
                    "LUS_CHAT_MILLION_NO_MATCH_MS " + (System.nanoTime() - start) / 1_000_000d);
        }
    }
}
