package dev.sanctuaryorbs.chat;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.nio.file.*;
import java.security.*;
import java.time.*;
import java.util.*;
import java.util.function.*;
import java.util.regex.*;
import java.util.zip.GZIPInputStream;

/**
 * Streams only CHAT lines. Cumulative line hashes survive append, gzip rotation and copied files.
 */
public final class ChatLogImporter {
    public static final String START = "LUS_CHAT_HISTORY_SESSION ", END = "LUS_CHAT_HISTORY_END ";
    private static final Pattern DATE = Pattern.compile("^(\\d{4}-\\d{2}-\\d{2})");
    private static final Pattern CLOCK = Pattern.compile("^\\[(\\d{2}:\\d{2}:\\d{2})(?:\\.\\d+)?]");

    private ChatLogImporter() {}

    public static int scan(
            Path directory,
            ChatHistoryStore store,
            BooleanSupplier cancelled,
            Consumer<String> progress)
            throws Exception {
        return scan(directory, store, cancelled, progress, "");
    }

    public static int scan(
            Path directory,
            ChatHistoryStore store,
            BooleanSupplier cancelled,
            Consumer<String> progress,
            String activeSession)
            throws Exception {
        if (!Files.isDirectory(directory)) return 0;
        List<Path> files;
        try (var paths = Files.list(directory)) {
            files =
                    paths.filter(Files::isRegularFile)
                            .filter(p -> {
                                String n = p.getFileName().toString();
                                return n.endsWith(".log") || n.endsWith(".log.gz");
                            })
                            .sorted()
                            .toList();
        }
        int added = 0;
        for (var path : files) {
            if (cancelled.getAsBoolean()) break;
            long size = Files.size(path), mtime = Files.getLastModifiedTime(path).toMillis();
            if (store.unchanged(path, size, mtime)) continue;
            progress.accept(path.getFileName().toString());
            try {
                added += read(path, size, mtime, store, cancelled, activeSession);
                if (!cancelled.getAsBoolean()) store.imported(path, size, mtime);
            } catch (Exception ex) {
                if (cancelled.getAsBoolean()) break;
                progress.accept("! " + path.getFileName() + ": " + ex.getClass().getSimpleName());
            }
        }
        return added;
    }

    private static final int CHARSET_SAMPLE_BYTES = 65_536;
    private static final Charset FALLBACK_CHARSET;

    static {
        Charset cs;
        try {
            cs = Charset.forName("GB18030");
        } catch (Exception e) {
            cs = Charset.defaultCharset();
        }
        FALLBACK_CHARSET = cs;
    }

    static Charset detectCharset(Path path, long size, boolean gzip) throws IOException {
        byte[] sample;
        try (InputStream raw = Files.newInputStream(path);
                InputStream bounded = new Limited(raw, size);
                InputStream input = gzip ? new GZIPInputStream(bounded) : bounded) {
            sample = input.readNBytes(CHARSET_SAMPLE_BYTES);
        }
        int len = sample.length;
        // If we hit the sample cap, back up past any incomplete trailing UTF-8 continuation bytes.
        if (len == CHARSET_SAMPLE_BYTES) {
            int back = 0;
            while (back < 3 && len - 1 - back >= 0 && (sample[len - 1 - back] & 0xC0) == 0x80)
                back++;
            if (back > 0 && len - 1 - back >= 0 && (sample[len - 1 - back] & 0x80) != 0)
                len -= (back + 1);
            else if (len > 0 && (sample[len - 1] & 0x80) != 0) len--;
        }
        try {
            StandardCharsets.UTF_8
                    .newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(sample, 0, len));
            return StandardCharsets.UTF_8;
        } catch (CharacterCodingException e) {
            return FALLBACK_CHARSET;
        }
    }

    static int read(
            Path path,
            long size,
            long mtime,
            ChatHistoryStore store,
            BooleanSupplier cancelled,
            String activeSession)
            throws Exception {
        boolean gzip = path.toString().endsWith(".gz");
        Charset charset = detectCharset(path, size, gzip);
        var zone = ZoneId.systemDefault();
        var match = DATE.matcher(path.getFileName().toString());
        boolean estimated = !match.find();
        LocalDate date =
                estimated
                        ? Instant.ofEpochMilli(mtime).atZone(zone).toLocalDate()
                        : LocalDate.parse(match.group(1));
        if (estimated) date = date.minusDays(rollovers(path, size, gzip, charset, cancelled));
        LocalTime previous = null;
        String session = "log:" + path.getFileName();
        boolean owned = false;
        int added = 0, batch = 0;
        var occurrences = new HashMap<String, Integer>();
        var originalCounts = new HashMap<String, Long>();
        var digest = MessageDigest.getInstance("SHA-256");
        digest.update((date + "\n").getBytes(StandardCharsets.UTF_8));
        try (InputStream raw = Files.newInputStream(path);
                InputStream bounded = new Limited(raw, size);
                InputStream input = gzip ? new GZIPInputStream(bounded) : bounded;
                var reader = new BufferedReader(new InputStreamReader(input, charset))) {
            store.begin();
            try {
                for (String line;
                        (line = reader.readLine()) != null && !cancelled.getAsBoolean(); ) {
                    digest.update((line + '\n').getBytes(StandardCharsets.UTF_8));
                    var clock = CLOCK.matcher(line);
                    LocalTime time = clock.find() ? LocalTime.parse(clock.group(1)) : null;
                    if (time != null) {
                        if (previous != null
                                && previous.isAfter(time)
                                && Duration.between(time, previous).toHours() > 12)
                            date = date.plusDays(1);
                        previous = time;
                    }
                    int marker = line.indexOf(START);
                    if (marker >= 0 && !line.contains("[CHAT]")) {
                        String id =
                                line.substring(marker + START.length()).strip().split("\\s+", 2)[0];
                        owned = store.ownsSession(id);
                        session = id;
                        occurrences.clear();
                        originalCounts.clear();
                        continue;
                    }
                    if (line.contains(END) && !line.contains("[CHAT]")) {
                        owned = false;
                        session = "log:" + path.getFileName();
                        continue;
                    }
                    if (time == null) continue;
                    int chat = line.indexOf("[CHAT] ");
                    if (chat < 0 || session.equals(activeSession)) continue;
                    // The vanilla log does not escape literal backslashes. Keep ambiguous \n text
                    // verbatim.
                    String text = line.substring(chat + 7);
                    var timestamp = date.atTime(time).atZone(zone);
                    String key =
                            HexFormat.of().formatHex(((MessageDigest) digest.clone()).digest());
                    long second = timestamp.toInstant().toEpochMilli();
                    if (owned) {
                        // Old logs only have seconds. A partially paused second cannot safely be
                        // recovered.
                        if (store.pausedDuring(session, second, second + 1000)) continue;
                        String observedKey = second + "\n" + text;
                        int occurrence = occurrences.merge(observedKey, 1, Integer::sum);
                        if (!originalCounts.containsKey(observedKey))
                            originalCounts.put(observedKey, store.observed(session, second, text));
                        if (occurrence <= originalCounts.get(observedKey)) continue;
                    }
                    store.add(
                            new ChatHistoryStore.Message(
                                    0,
                                    timestamp.toInstant().toEpochMilli(),
                                    timestamp.getOffset().getTotalSeconds(),
                                    session,
                                    "",
                                    "",
                                    "IMPORTED",
                                    text,
                                    "",
                                    estimated,
                                    false),
                            key);
                    added++;
                    if (++batch >= 100) {
                        store.commit();
                        store.begin();
                        batch = 0;
                    }
                }
                store.commit();
            } catch (Exception ex) {
                store.rollback();
                throw ex;
            }
        }
        return added;
    }

    private static int rollovers(
            Path path, long size, boolean gzip, Charset charset, BooleanSupplier cancelled)
            throws IOException {
        int days = 0;
        LocalTime previous = null;
        try (InputStream raw = Files.newInputStream(path);
                InputStream bounded = new Limited(raw, size);
                InputStream input = gzip ? new GZIPInputStream(bounded) : bounded;
                var reader = new BufferedReader(new InputStreamReader(input, charset))) {
            for (String line; (line = reader.readLine()) != null && !cancelled.getAsBoolean(); ) {
                var clock = CLOCK.matcher(line);
                if (!clock.find()) continue;
                LocalTime time = LocalTime.parse(clock.group(1));
                if (previous != null
                        && previous.isAfter(time)
                        && Duration.between(time, previous).toHours() > 12) days++;
                previous = time;
            }
        }
        return days;
    }

    private static final class Limited extends FilterInputStream {
        long remaining;

        Limited(InputStream in, long length) {
            super(in);
            remaining = length;
        }

        public int read() throws IOException {
            if (remaining <= 0) return -1;
            int b = in.read();
            if (b >= 0) remaining--;
            return b;
        }

        public int read(byte[] b, int off, int len) throws IOException {
            if (remaining <= 0) return -1;
            int n = in.read(b, off, (int) Math.min(len, remaining));
            if (n > 0) remaining -= n;
            return n;
        }
    }
}
