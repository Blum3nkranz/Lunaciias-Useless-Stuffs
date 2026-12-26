package dev.sanctuaryorbs.lite;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import java.io.*;
import java.util.Arrays;
import java.util.Map;
import java.util.zip.GZIPOutputStream;

class LitePlanTest {
    @FunctionalInterface
    private interface Writer {
        void write(DataOutputStream out) throws IOException;
    }

    private static final int[] ZERO = {0, 0, 0};
    private static final int[] ONE = {1, 1, 1};

    private static void tag(DataOutputStream d, int type, String name) throws IOException {
        d.writeByte(type);
        d.writeUTF(name);
    }

    private static void vec(DataOutputStream d, String name, int[] xyz) throws IOException {
        tag(d, 10, name);
        for (int i = 2; i >= 0; --i) {
            tag(d, 3, "xyz".substring(i, i + 1));
            d.writeInt(xyz[i]);
        }
        d.writeByte(0);
    }

    private static void region(DataOutputStream d, String id, int[] pos, int[] size, long[] data)
            throws IOException {
        tag(d, 10, id);
        tag(d, 12, "BlockStates");
        d.writeInt(data.length);
        for (long v : data) d.writeLong(v);
        vec(d, "Position", pos);
        vec(d, "Size", size);
        tag(d, 9, "BlockStatePalette");
        d.writeByte(10);
        d.writeInt(5);
        for (String name :
                new String[] {
                    "air",
                    "minecraft:stone",
                    "minecraft:cave_air",
                    "minecraft:void_air",
                    "minecraft:oak_log"
                }) {
            if (name.endsWith("oak_log")) {
                tag(d, 10, "properties");
                tag(d, 8, "axis");
                d.writeUTF("x");
                d.writeByte(0);
            }
            tag(d, 8, name.endsWith("oak_log") ? "id" : "Name");
            d.writeUTF(name);
            d.writeByte(0);
        }
        tag(d, 9, "Entities");
        d.writeByte(10);
        d.writeInt(1);
        tag(d, 8, "Command");
        d.writeUTF("Ignored metadata");
        d.writeByte(0);
        tag(d, 9, "TileEntities");
        d.writeByte(0);
        d.writeInt(0);
        d.writeByte(0);
    }

    private static byte[] file(int version, boolean gzip, Writer writer) throws IOException {
        var raw = new ByteArrayOutputStream();
        try (var d = new DataOutputStream(gzip ? new GZIPOutputStream(raw) : raw)) {
            tag(d, 10, "");
            tag(d, 10, "Regions");
            writer.write(d);
            d.writeByte(0);
            tag(d, 3, "Version");
            d.writeInt(version);
            d.writeByte(0);
        }
        return raw.toByteArray();
    }

    private static LitePlan parse(byte[] bytes) throws IOException {
        return LitePlan.read(new ByteArrayInputStream(bytes));
    }

    static LitePlan multiRegion(int version) throws IOException {
        return parse(
                file(
                        version,
                        version != 4,
                        out -> {
                            // At three bits per index, index 21 starts at bit 63. Value 4 crosses
                            // the word boundary.
                            region(
                                    out,
                                    "一",
                                    new int[] {9, 8, 7},
                                    new int[] {-4, -3, -2},
                                    new long[] {1 | 2 << 3 | 3 << 6, 2});
                            region(out, "二", new int[] {-2, 12, 1}, ONE, new long[] {1});
                            region(out, "三", new int[] {6, 6, 6}, ONE, new long[] {4});
                            region(out, "空", new int[] {-3, 5, 1}, ONE, new long[] {0});
                        }));
    }

    @Test
    void versionsNegativeSizesOverlapAndBitPacking() throws IOException {
        for (int v = 4; v <= 7; v++) {
            var p = multiRegion(v);
            assertEquals(13, p.width());
            assertEquals(8, p.height());
            assertEquals(7, p.length());
            assertEquals(3, p.size());
            int[][] positions = {{9, 1, 5}, {10, 3, 6}, {1, 7, 0}};
            for (int i = 0; i < positions.length; i++)
                assertArrayEquals(positions[i], new int[] {p.x(i), p.y(i), p.z(i)});
            assertEquals("minecraft:oak_log", p.palette().get(p.state(0)).name());
            assertEquals(Map.of("axis", "x"), p.palette().get(p.state(1)).properties());
            assertEquals("minecraft:stone", p.palette().get(p.state(2)).name());
        }
    }

    @Test
    void rejectsTruncationBadCrcAndUnsupportedVersion() throws IOException {
        Writer sample = out -> region(out, "r", ZERO, ONE, new long[] {1});
        var data = file(7, true, sample);
        assertThrows(IOException.class, () -> parse(Arrays.copyOf(data, data.length - 3)));
        data[data.length - 8] ^= 1;
        assertThrows(IOException.class, () -> parse(data));
        assertThrows(IOException.class, () -> parse(file(8, false, sample)));
    }

    @Test
    void rejectsMalformedIndicesAndOversizedRegions() {
        reject(d -> region(d, "r", ZERO, ONE, new long[] {7}));
        reject(d -> region(d, "r", ZERO, ONE, new long[0]));
        reject(d -> region(d, "r", ZERO, new int[] {0, 1, 1}, new long[0]));
        reject(d -> region(d, "r", ZERO, new int[] {Integer.MIN_VALUE, 1, 1}, new long[0]));
        reject(
                d ->
                        region(
                                d,
                                "r",
                                new int[] {Integer.MAX_VALUE, 0, 0},
                                new int[] {2, 1, 1},
                                new long[] {1}));
        reject(d -> region(d, "r", ZERO, new int[] {1 << 24, 2, 1}, new long[0]));
    }

    @Test
    void boundsUntrustedNbtBeforeAllocation() {
        reject(
                d -> {
                    tag(d, 10, "r");
                    tag(d, 12, "BlockStates");
                    d.writeInt(Integer.MAX_VALUE);
                });
        reject(
                d -> {
                    tag(d, 10, "r");
                    for (int i = 0; i < 60; i++) tag(d, 10, "x");
                });
    }

    private static void reject(Writer writer) {
        assertThrows(IOException.class, () -> parse(file(7, true, writer)));
    }
}
