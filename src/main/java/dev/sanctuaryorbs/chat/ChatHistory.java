package dev.sanctuaryorbs.chat;

import com.google.gson.*;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.*;
import org.slf4j.LoggerFactory;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.core.SkyblockContext;
import dev.sanctuaryorbs.storage.StorageValuation;

/** Owns local history IO. It never sends messages or invokes archived click events. */
public final class ChatHistory {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("lus-chat-history");
    private static final String SESSION = UUID.randomUUID().toString();
    private static final ScheduledExecutorService WRITES =
            Executors.newSingleThreadScheduledExecutor(r -> daemon(r, "LUS chat writes"));
    private static final ExecutorService READS =
            Executors.newSingleThreadExecutor(r -> daemon(r, "LUS chat queries"));
    private static final ExecutorService IMPORTS =
            Executors.newSingleThreadExecutor(r -> daemon(r, "LUS chat import"));
    private static final ConcurrentLinkedQueue<ChatHistoryStore.Message> PENDING =
            new ConcurrentLinkedQueue<>();
    private static volatile boolean started, ready, paused, stopping;
    private static volatile String status = "", failure = "";
    private static ChatHistoryStore writer;
    private static volatile ChatHistoryStore reader;
    private static final java.util.concurrent.atomic.AtomicLong queryGeneration =
            new java.util.concurrent.atomic.AtomicLong();
    private static ClientPacketListener connectionIdentity;
    private static ClientLevel worldIdentity;
    private static long contextSerial;
    private static String contextSession = SESSION + "/0";
    private static Path root, database;

    private ChatHistory() {}

    private static Thread daemon(Runnable r, String name) {
        var t = new Thread(r, name);
        t.setDaemon(true);
        return t;
    }

    public static void init() {
        root = FabricLoader.getInstance().getGameDir();
        database = root.resolve("lus/chat-history.sqlite");
        LOG.info("{}{}", ChatLogImporter.START, SESSION);
        started = true;
        WRITES.execute(() -> {
            try {
                writer = new ChatHistoryStore(database);
                paused = writer.paused();
                writer.ownSession(SESSION);
                writer.pauseAt(SESSION, 0, paused);
                if (paused) PENDING.clear();
                ready = true;
                importLogs();
            } catch (Exception ex) {
                failed(ex);
            }
        });
        WRITES.scheduleWithFixedDelay(ChatHistory::drain, 250, 250, TimeUnit.MILLISECONDS);
    }

    private static void importLogs() {
        IMPORTS.execute(() -> {
            try (var store = new ChatHistoryStore(database)) {
                var failures = new ArrayList<String>();
                ChatLogImporter.scan(
                        root.resolve("logs"),
                        store,
                        () -> stopping,
                        name -> {
                            status = name;
                            if (name.startsWith("! ")) {
                                failures.add(name);
                                LOG.warn("Chat log import skipped {}", name);
                            }
                        },
                        SESSION);
                status = String.join("; ", failures);
            } catch (Exception ex) {
                failed(ex);
            }
        });
    }

    private static final java.util.regex.Pattern RARE_DROP_PATTERN =
            java.util.regex.Pattern.compile(
                    "(?i)^(?:(?:VERY|CRAZY|INSANE)\\s+)?RARE\\s+DROP!|^PRAY TO"
                        + " RNGESUS\\s+(?:RARE\\s+)?DROP!|^PET DROP!|^RNG"
                        + " METER!?(?:\\s+(?:reset|reseting|resetting|activated|guaranteed|dropped)\\b)|^(?:GREAT|GOOD|OUTSTANDING)"
                        + " CATCH!|^MYTHIC FISH\\b|^DUNGEON"
                        + " CHEST\\b.*(?:HANDLE|SCROLL|CLAYMORE)|^OH!\\s+YOU\\s+FOUND\\s+A\\s+.*RECOMBOBULATOR");
    private static final java.util.regex.Pattern RNG_METER_PROGRESS_PATTERN =
            java.util.regex.Pattern.compile(
                    "(?i)^rng\\s+meter\\s*[-–—]\\s*[\\d,.]+\\s*stored\\s+xp\\b");
    private static final java.util.regex.Pattern PLAYER_CHAT_PREFIX =
            java.util.regex.Pattern.compile("^(?:\\[[^\\]]+]\\s*)*[A-Za-z0-9_]{1,16}\\s*:");
    private static final java.util.regex.Pattern DROP_PAREN_ITEM =
            java.util.regex.Pattern.compile(
                    "(?:DROP!|CATCH!)\\s*\\((?:([\\d,]+)\\s*x\\s+)?([^)]+)\\)",
                    java.util.regex.Pattern.CASE_INSENSITIVE);
    private static final java.util.regex.Pattern DROP_PLAIN_ITEM =
            java.util.regex.Pattern.compile(
                    "(?:DROP!|CATCH!)\\s+(?:([\\d,]+)\\s*x\\s+)?(.+?)(?:\\s*\\([^)]*(?:Magic"
                        + " Find|MF|Pet Luck|✯)[^)]*\\))?$",
                    java.util.regex.Pattern.CASE_INSENSITIVE);
    private static final java.util.regex.Pattern COIN_THRESHOLD =
            java.util.regex.Pattern.compile("^\\s*([0-9]+(?:\\.[0-9]+)?)\\s*([kmbKMB]?)\\s*$");
    private static final java.util.regex.Pattern COLOR_BEFORE_NAME =
            java.util.regex.Pattern.compile(
                    "(?i)(?:DROP!|CATCH!)\\s*(?:\\(\\s*(?:[\\d,]+\\s*x\\s+)?)?(?:§[lrno])*§([0-9a-f])");
    private static final int[] LEGACY_RGB = {
        0x000000, 0x0000aa, 0x00aa00, 0x00aaaa, 0xaa0000, 0xaa00aa, 0xffaa00, 0xaaaaaa,
        0x555555, 0x5555ff, 0x55ff55, 0x55ffff, 0xff5555, 0xff55ff, 0xffff55, 0xffffff
    };
    private static final char[] LEGACY_CHARS = "0123456789abcdef".toCharArray();

    private static volatile dev.sanctuaryorbs.itemlist.NeuData cachedDropData;
    private static volatile Map<String, List<String>> dropIdsByName = Map.of();

    public record ParsedDrop(String itemName, int count, char colorCode) {}

    public static boolean isRareDropMessage(String rawText) {
        if (rawText == null || rawText.isBlank()) return false;
        String clean = SkyblockContext.stripFormatting(rawText).strip();
        if (clean.isEmpty() || PLAYER_CHAT_PREFIX.matcher(clean).find()) return false;
        if (RNG_METER_PROGRESS_PATTERN.matcher(clean).find()) return false;
        return RARE_DROP_PATTERN.matcher(clean).find();
    }

    public static ParsedDrop parseDropItem(String rawText) {
        if (rawText == null || rawText.isBlank()) return null;
        String clean = SkyblockContext.stripFormatting(rawText).strip();
        char color = 0;
        var cm = COLOR_BEFORE_NAME.matcher(rawText);
        if (cm.find()) color = Character.toLowerCase(cm.group(1).charAt(0));
        var m = DROP_PAREN_ITEM.matcher(clean);
        if (!m.find()) {
            m = DROP_PLAIN_ITEM.matcher(clean);
            if (!m.find()) return null;
        }
        int count = 1;
        if (m.group(1) != null && !m.group(1).isBlank()) {
            try {
                count = Math.max(1, Integer.parseInt(m.group(1).replace(",", "")));
            } catch (NumberFormatException ignored) {
            }
        }
        String name =
                m.group(2)
                        .replaceFirst("(?i)^You caught (?:a|an)\\s+", "")
                        .replaceAll("!+$", "")
                        .strip();
        return name.isEmpty() ? null : new ParsedDrop(name, count, color);
    }

    public static long parseCoinThreshold(String raw) {
        if (raw == null) return -1L;
        String cleaned = raw.replace(",", "").strip();
        if (cleaned.isEmpty()) return 0L;
        var m = COIN_THRESHOLD.matcher(cleaned);
        if (!m.matches()) return -1L;
        try {
            double num = Double.parseDouble(m.group(1));
            double mult =
                    switch (m.group(2).toLowerCase(Locale.ROOT)) {
                        case "k" -> 1_000d;
                        case "m" -> 1_000_000d;
                        case "b" -> 1_000_000_000d;
                        default -> 1d;
                    };
            double val = num * mult;
            if (!Double.isFinite(val) || val < 0) return -1L;
            return Math.min(1_000_000_000L, Math.round(val));
        } catch (NumberFormatException e) {
            return -1L;
        }
    }

    private static Map<String, List<String>> dropIndex(dev.sanctuaryorbs.itemlist.NeuData data) {
        if (data == null) return Map.of();
        if (data == cachedDropData) return dropIdsByName;
        var map = new HashMap<String, List<String>>();
        for (var item : data.items.values()) {
            String key =
                    item.cleanName()
                            .replaceFirst("^\\[Lvl?\\s*[^\\]]+]\\s*", "")
                            .strip()
                            .toLowerCase(Locale.ROOT);
            if (!key.isEmpty()) map.computeIfAbsent(key, k -> new ArrayList<>(1)).add(item.id());
        }
        cachedDropData = data;
        dropIdsByName = map;
        return map;
    }

    public static String resolveDropNeuId(String rawText, dev.sanctuaryorbs.itemlist.NeuData data) {
        if (data == null) return "";
        ParsedDrop drop = parseDropItem(rawText);
        if (drop == null) return "";
        var ids = dropIndex(data).get(drop.itemName().toLowerCase(Locale.ROOT));
        if (ids == null || ids.isEmpty()) return "";
        String chosen = ids.getFirst();
        if (ids.size() > 1 && drop.colorCode() != 0) {
            String raritySuffix =
                    switch (drop.colorCode()) {
                        case 'f' -> ";0";
                        case 'a' -> ";1";
                        case '9' -> ";2";
                        case '5' -> ";3";
                        case '6' -> ";4";
                        case 'd' -> ";5";
                        default -> "";
                    };
            if (!raritySuffix.isEmpty()) {
                for (String id : ids)
                    if (id.endsWith(raritySuffix)) {
                        chosen = id;
                        break;
                    }
            }
        }
        return chosen;
    }

    public static double estimateDropValue(
            String rawText,
            dev.sanctuaryorbs.itemlist.NeuData data,
            dev.sanctuaryorbs.itemlist.MarketPrices prices) {
        if (prices == null || !prices.hasData() || data == null) return -1.0;
        ParsedDrop drop = parseDropItem(rawText);
        if (drop == null) return -1.0;
        String chosen = resolveDropNeuId(rawText, data);
        if (chosen.isEmpty()) return -1.0;
        return StorageValuation.itemValue(chosen, drop.count(), prices);
    }

    public static char nearestLegacyColor(int rgb) {
        int r = (rgb >>> 16) & 0xff, g = (rgb >>> 8) & 0xff, b = rgb & 0xff;
        int bestIdx = 15, bestDist = Integer.MAX_VALUE;
        for (int i = 0; i < LEGACY_RGB.length; i++) {
            int pr = (LEGACY_RGB[i] >>> 16) & 0xff,
                    pg = (LEGACY_RGB[i] >>> 8) & 0xff,
                    pb = LEGACY_RGB[i] & 0xff;
            int dr = r - pr, dg = g - pg, db = b - pb;
            int dist = dr * dr + dg * dg + db * db;
            if (dist < bestDist) {
                bestDist = dist;
                bestIdx = i;
            }
        }
        return LEGACY_CHARS[bestIdx];
    }

    static String toLegacyColoredText(Component component) {
        if (component == null) return "";
        var sb = new StringBuilder();
        component.visit(
                (style, value) -> {
                    if (value == null || value.isEmpty()) return Optional.empty();
                    if (style.getColor() != null && !value.isBlank()) {
                        sb.append('§').append(nearestLegacyColor(style.getColor().getValue()));
                    }
                    sb.append(value);
                    return Optional.empty();
                },
                Style.EMPTY);
        return sb.toString();
    }

    static String reconstructColoredText(ChatHistoryStore.Message m) {
        if (m == null) return "";
        if (m.styles() == null || m.styles().isBlank()) return m.text();
        try {
            var arr = JsonParser.parseString(m.styles()).getAsJsonArray();
            var sb = new StringBuilder();
            for (var el : arr) {
                if (!el.isJsonObject()) continue;
                var p = el.getAsJsonObject();
                String text =
                        p.has("text") && p.get("text").isJsonPrimitive()
                                ? p.get("text").getAsString()
                                : "";
                if (text.isEmpty()) continue;
                if (p.has("color")
                        && p.get("color").isJsonPrimitive()
                        && p.get("color").getAsJsonPrimitive().isNumber()
                        && !text.isBlank()) {
                    sb.append('§').append(nearestLegacyColor(p.get("color").getAsInt()));
                }
                sb.append(text);
            }
            return sb.isEmpty() ? m.text() : sb.toString();
        } catch (Exception ignored) {
            return m.text();
        }
    }

    public static String currentRunId() {
        return SESSION;
    }

    public static boolean shouldAutoFavorite(
            String rawText,
            boolean enabled,
            long minValue,
            dev.sanctuaryorbs.itemlist.NeuData data,
            dev.sanctuaryorbs.itemlist.MarketPrices prices) {
        if (!enabled || !isRareDropMessage(rawText)) return false;
        if (minValue <= 0L) return true;
        double est = estimateDropValue(rawText, data, prices);
        return est >= minValue;
    }

    public static void capture(GuiMessage message) {
        if (!started || paused || stopping) return;
        var mc = Minecraft.getInstance();
        var now = ZonedDateTime.now();
        if (connectionIdentity != mc.getConnection() || worldIdentity != mc.level) {
            connectionIdentity = mc.getConnection();
            worldIdentity = mc.level;
            contextSession = SESSION + "/" + (++contextSerial);
        }
        String server =
                mc.getSingleplayerServer() != null
                        ? "Singleplayer: "
                                + mc.getSingleplayerServer().getWorldData().getLevelName()
                        : mc.getCurrentServer() == null ? "" : mc.getCurrentServer().ip;
        String source = message.source().name();
        String text = message.content().getString();
        String coloredText = toLegacyColoredText(message.content());
        boolean autoFav =
                OrbHudClient.config != null
                        && !"PLAYER".equals(source)
                        && shouldAutoFavorite(
                                coloredText,
                                OrbHudClient.config.chatAutoFavoriteDrops,
                                OrbHudClient.config.chatAutoFavoriteMinValue,
                                dev.sanctuaryorbs.itemlist.ItemListFeature.data(),
                                dev.sanctuaryorbs.itemlist.ItemListFeature.prices());
        PENDING.add(
                new ChatHistoryStore.Message(
                        0,
                        now.toInstant().toEpochMilli(),
                        now.getOffset().getTotalSeconds(),
                        contextSession,
                        mc.getUser().getName() + " / " + mc.getUser().getProfileId(),
                        server,
                        source,
                        text,
                        styleSnapshot(message.content()),
                        false,
                        autoFav));
    }

    private static String styleSnapshot(Component text) {
        var runs = new JsonArray();
        text.visit(
                (style, value) -> {
                    var part = new JsonObject();
                    part.addProperty("text", value);
                    if (style.getColor() != null)
                        part.addProperty("color", style.getColor().getValue());
                    part.addProperty("bold", style.isBold());
                    part.addProperty("italic", style.isItalic());
                    part.addProperty("underlined", style.isUnderlined());
                    part.addProperty("strikethrough", style.isStrikethrough());
                    runs.add(part);
                    return Optional.empty();
                },
                Style.EMPTY);
        return runs.toString();
    }

    public static Component component(ChatHistoryStore.Message message) {
        if (message.styles().isBlank())
            return ChatHistoryFormatting.parse(message.text(), Style.EMPTY);
        try {
            var output = Component.empty();
            for (var element : JsonParser.parseString(message.styles()).getAsJsonArray()) {
                var p = element.getAsJsonObject();
                var style =
                        Style.EMPTY
                                .withBold(p.get("bold").getAsBoolean())
                                .withItalic(p.get("italic").getAsBoolean())
                                .withUnderlined(p.get("underlined").getAsBoolean())
                                .withStrikethrough(p.get("strikethrough").getAsBoolean());
                if (p.has("color")) style = style.withColor(p.get("color").getAsInt());
                ChatHistoryFormatting.parse(p.get("text").getAsString(), style)
                        .getSiblings()
                        .forEach(output::append);
            }
            return output;
        } catch (Exception ex) {
            return ChatHistoryFormatting.parse(message.text(), Style.EMPTY);
        }
    }

    private static void drain() {
        if (writer == null || PENDING.isEmpty()) return;
        var batch = new ArrayList<ChatHistoryStore.Message>();
        for (int i = 0; i < 256; i++) {
            var value = PENDING.poll();
            if (value == null) break;
            batch.add(value);
        }
        try {
            writer.begin();
            for (var value : batch) writer.add(value, null);
            writer.commit();
        } catch (Exception ex) {
            try {
                writer.rollback();
            } catch (Exception ignored) {
            }
            for (var value : batch) PENDING.add(value);
            failed(ex);
        }
    }

    public static boolean paused() {
        return paused;
    }

    public static void paused(boolean value) {
        paused = value;
        long at = System.currentTimeMillis();
        WRITES.execute(() -> {
            try {
                if (writer != null) {
                    writer.paused(value);
                    writer.pauseAt(SESSION, at, value);
                }
            } catch (Exception ex) {
                failed(ex);
            }
        });
    }

    public static boolean ready() {
        return ready;
    }

    public static String status() {
        return failure.isEmpty() ? status : failure;
    }

    private static ChatHistoryStore reader() throws Exception {
        if (reader == null) reader = new ChatHistoryStore(database);
        return reader;
    }

    public static CompletableFuture<List<ChatHistoryStore.Message>> query(
            ChatHistoryStore.Filter filter, int page) {
        long token = queryGeneration.incrementAndGet();
        var current = reader;
        if (current != null) current.cancelQuery();
        return read(store -> {
            if (token != queryGeneration.get()) throw new CancellationException();
            return store.query(filter, page, 100);
        });
    }

    public static CompletableFuture<List<ChatHistoryStore.Message>> queryDrops(
            ChatHistoryStore.Filter filter, int limit) {
        long token = queryGeneration.incrementAndGet();
        var current = reader;
        if (current != null) current.cancelQuery();
        return read(store -> {
            if (token != queryGeneration.get()) throw new CancellationException();
            return store.queryDrops(filter, limit);
        });
    }

    public static void cancelSearch() {
        queryGeneration.incrementAndGet();
        var current = reader;
        if (current != null) current.cancelQuery();
    }

    public static CompletableFuture<List<ChatHistoryStore.Message>> context(
            ChatHistoryStore.Message anchor, int radius) {
        cancelSearch();
        long token = queryGeneration.get();
        return read(store -> {
            if (token != queryGeneration.get()) throw new CancellationException();
            return store.context(anchor, radius);
        });
    }

    private interface Query<T> {
        T run(ChatHistoryStore store) throws Exception;
    }

    private static <T> CompletableFuture<T> read(Query<T> query) {
        return CompletableFuture.supplyAsync(
                () -> {
                    try {
                        return query.run(reader());
                    } catch (Exception ex) {
                        throw new CompletionException(ex);
                    }
                },
                READS);
    }

    public static CompletableFuture<Void> favorite(Collection<Long> ids, boolean value) {
        return CompletableFuture.runAsync(
                () -> {
                    try {
                        writer.favorite(ids, value);
                    } catch (Exception ex) {
                        throw new CompletionException(ex);
                    }
                },
                WRITES);
    }

    /** Lifecycle/tests only; normal UI reads remain asynchronous. */
    public static CompletableFuture<Void> flush() {
        return CompletableFuture.runAsync(
                () -> {
                    while (writer != null && !PENDING.isEmpty()) {
                        int before = PENDING.size();
                        drain();
                        if (PENDING.size() >= before) break;
                    }
                    if (!PENDING.isEmpty())
                        throw new CompletionException(
                                new IllegalStateException(
                                        "Chat history still has unsaved records"));
                },
                WRITES);
    }

    public static String copied(List<ChatHistoryStore.Message> messages) {
        var text = new StringBuilder();
        for (var m : messages) {
            if (!text.isEmpty()) text.append('\n');
            text.append(
                            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
                                    .format(
                                            Instant.ofEpochMilli(m.time())
                                                    .atOffset(
                                                            ZoneOffset.ofTotalSeconds(m.offset()))))
                    .append(" | ")
                    .append(m.server().isBlank() ? "Unknown" : m.server())
                    .append(" | ")
                    .append(m.text());
        }
        return text.toString();
    }

    public static CompletableFuture<Path> export(
            ChatHistoryStore.Filter filter, List<ChatHistoryStore.Message> selected) {
        return CompletableFuture.supplyAsync(
                () -> {
                    try (var store = new ChatHistoryStore(database)) {
                        Path directory = root.resolve("lus/chat-exports");
                        Files.createDirectories(directory);
                        Path file =
                                directory.resolve(
                                        "chat-"
                                                + DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS")
                                                        .format(LocalDateTime.now())
                                                + ".txt");
                        store
                                .begin(); // Keep paged exports on one read snapshot while new chat
                                          // continues to arrive.
                        try (var out = Files.newBufferedWriter(file)) {
                            if (!selected.isEmpty()) out.write(copied(selected));
                            else
                                for (int page = 0; !stopping; page++) {
                                    var batch = store.query(filter, page, 100);
                                    if (batch.isEmpty()) break;
                                    out.write(copied(batch));
                                    out.newLine();
                                }
                        }
                        store.commit();
                        return file;
                    } catch (Exception ex) {
                        throw new CompletionException(ex);
                    }
                },
                IMPORTS);
    }

    private static void failed(Exception ex) {
        failure = ex.getClass().getSimpleName() + ": " + Objects.toString(ex.getMessage(), "");
        LOG.error("Chat history operation failed", ex);
    }

    public static void shutdown() {
        stopping = true;
        IMPORTS.shutdownNow();
        cancelSearch();
        try {
            WRITES.submit(
                            () -> {
                                while (writer != null && !PENDING.isEmpty()) {
                                    int before = PENDING.size();
                                    drain();
                                    if (PENDING.size() >= before) break;
                                }
                                try {
                                    if (writer != null) writer.close();
                                } catch (Exception ex) {
                                    failed(ex);
                                }
                            })
                    .get(8, TimeUnit.SECONDS);
            if (PENDING.isEmpty()) LOG.info("{}{}", ChatLogImporter.END, SESSION);
        } catch (Exception ex) {
            failed(ex);
        }
        WRITES.shutdownNow();
        READS.execute(() -> {
            try {
                if (reader != null) reader.close();
            } catch (Exception ex) {
                failed(ex);
            }
        });
        READS.shutdown();
    }
}
