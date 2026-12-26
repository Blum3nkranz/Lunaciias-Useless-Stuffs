package dev.sanctuaryorbs.lite;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipException;

/** Geometry only. Never instantiates entities, applies block NBT, or interprets commands. */
public final class LitePlan {
    public record State(String name, Map<String, String> properties) {
        public State {
            properties = Map.copyOf(properties);
        }
    }

    private static final int MAX_BLOCKS = 1_000_000;
    private static final int MAX_VOLUME = 1 << 24;
    private static final int MAX_PALETTE = 65_536;
    private static final int MAX_BYTES = 96 << 20;
    private final int width, height, length, count;
    private final int[] blocks; // consecutive x, y, z, palette index
    private final List<State> palette;

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public int length() {
        return length;
    }

    public int size() {
        return count;
    }

    public List<State> palette() {
        return palette;
    }

    public int x(int i) {
        return blocks[4 * Objects.checkIndex(i, count)];
    }

    public int y(int i) {
        return blocks[4 * Objects.checkIndex(i, count) + 1];
    }

    public int z(int i) {
        return blocks[4 * Objects.checkIndex(i, count) + 2];
    }

    public int state(int i) {
        return blocks[4 * Objects.checkIndex(i, count) + 3];
    }

    private LitePlan(Parser p) {
        width = p.max[0] - p.min[0] + 1;
        height = p.max[1] - p.min[1] + 1;
        length = p.max[2] - p.min[2] + 1;
        palette = List.copyOf(p.palette.keySet());
        blocks = p.blocks;
        int n = p.used / 4;
        for (int i = 0; i < p.used; i += 4) {
            blocks[i] -= p.min[0];
            blocks[i + 1] -= p.min[1];
            blocks[i + 2] -= p.min[2];
        }
        count = p.regions > 1 && n > 1 ? mergeOverlaps(n) : n;
    }

    // Keep the last non-air entry at shared coordinates, retaining insertion order.
    private int mergeOverlaps(int n) {
        int[] slots = new int[Integer.highestOneBit(n) * 4];
        int mask = slots.length - 1, out = 0;
        for (int i = 0; i < n * 4; i += 4) {
            long h =
                    (blocks[i] * 0x9e3779b97f4a7c15L)
                            ^ (blocks[i + 1] * 0xc2b2ae3d27d4eb4fL)
                            ^ (blocks[i + 2] * 0x165667b19e3779f9L);
            int s = (int) (h ^ (h >>> 32)) & mask;
            while (slots[s] != 0) {
                int j = slots[s] - 1;
                if (blocks[i] == blocks[j]
                        && blocks[i + 1] == blocks[j + 1]
                        && blocks[i + 2] == blocks[j + 2]) {
                    blocks[j + 3] = blocks[i + 3];
                    break;
                }
                s = (s + 1) & mask;
            }
            if (slots[s] == 0) {
                slots[s] = out + 1;
                if (out != i) System.arraycopy(blocks, i, blocks, out, 4);
                out += 4;
            }
        }
        return out / 4;
    }

    public static LitePlan read(Path file) throws IOException {
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS))
            throw new IOException("找不到可读取的投影文件");
        if (Files.size(file) > MAX_BYTES) throw new IOException("投影文件超过 96 MiB");
        return read(Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS));
    }

    static LitePlan read(InputStream input) throws IOException {
        if (input == null) throw new IOException("找不到示例投影");
        try (BufferedInputStream raw = new BufferedInputStream(input)) {
            raw.mark(2);
            int header = (raw.read() << 8) | raw.read();
            raw.reset();
            if (header != 0x1f8b && (header >>> 8) != 10)
                throw new IOException("不是有效的 .litematic 文件");
            try (InputStream source = header == 0x1f8b ? new GZIPInputStream(raw, 32768) : raw;
                    DataInputStream data =
                            new DataInputStream(
                                    new BufferedInputStream(new Bounded(source), 32768))) {
                return new Parser(data).parse();
            }
        } catch (EOFException | ZipException | UTFDataFormatException e) {
            throw new IOException("投影文件损坏、截断或 NBT 编码无效", e);
        }
    }

    /** Skip through read() too, so skipped payloads still count against the expansion limit. */
    private static final class Bounded extends InputStream {
        private final InputStream source;
        private int remaining = MAX_BYTES;

        Bounded(InputStream source) {
            this.source = source;
        }

        @Override
        public int read() throws IOException {
            int b = source.read();
            if (b != -1 && --remaining < 0) throw new IOException("投影解压后超过 96 MiB");
            return b;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            int n = source.read(b, off, Math.min(len, remaining + 1));
            if (n > 0 && (remaining -= n) < 0) throw new IOException("投影解压后超过 96 MiB");
            return n;
        }
    }

    private static final class Parser {
        private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
        private final DataInputStream in;
        private final int[] min = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE};
        private final int[] max = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        private final LinkedHashMap<State, Integer> palette = new LinkedHashMap<>();
        private int[] blocks = new int[4096];
        private int used, regions, volume, paletteEntries, properties, textChars;
        private int budget = 2_000_000;

        Parser(DataInputStream in) {
            this.in = in;
        }

        LitePlan parse() throws IOException {
            require(in.readUnsignedByte() == 10, "NBT 根节点必须是复合标签");
            in.skipNBytes(in.readUnsignedShort());
            Integer version = null;
            boolean seenRegions = false;
            for (int t; (t = tag()) != 0; ) {
                switch (in.readUTF()) {
                    case "Version" -> {
                        require(t == 3 && version == null, "投影版本字段无效");
                        version = in.readInt();
                        require(version >= 4 && version <= 7, "仅支持 .litematic 格式版本 4 到 7");
                    }
                    case "Regions" -> {
                        require(t == 10 && !seenRegions, "区域列表无效或重复");
                        seenRegions = true;
                        for (int r; (r = tag()) != 0; ) {
                            require(r == 10 && ++regions <= 4096, "区域无效或超过 4096 个");
                            in.skipNBytes(in.readUnsignedShort());
                            region();
                        }
                    }
                    default -> skip(t, 0);
                }
            }
            require(version != null && regions != 0, "缺少版本或有效投影区域");
            require(in.read() == -1, "NBT 末尾存在多余数据");
            return new LitePlan(this);
        }

        private void region() throws IOException {
            int[] pos = null, dims = null, ids = null;
            long[] data = null;
            for (int t; (t = tag()) != 0; ) {
                switch (in.readUTF()) {
                    case "Position" -> {
                        require(t == 10 && pos == null, "区域位置无效");
                        pos = vector();
                    }
                    case "Size" -> {
                        require(t == 10 && dims == null, "区域尺寸无效");
                        dims = vector();
                    }
                    case "BlockStatePalette" -> {
                        require(t == 9 && ids == null && in.readUnsignedByte() == 10, "区域方块表无效");
                        int count = length(MAX_PALETTE - paletteEntries);
                        require(count > 0, "区域方块表为空");
                        paletteEntries += count;
                        ids = new int[count];
                        for (int i = 0; i < count; i++) ids[i] = entry();
                    }
                    case "BlockStates" -> {
                        require(t == 12 && data == null, "方块数据格式无效");
                        data = new long[length(MAX_VOLUME / 4)];
                        for (int i = 0; i < data.length; i++) data[i] = in.readLong();
                    }
                    default -> skip(t, 0);
                }
            }
            require(
                    pos != null && dims != null && ids != null && data != null,
                    "区域缺少位置、尺寸、方块表或方块数据");
            int cells = 1;
            for (int axis = 0; axis < 3; axis++) {
                int d = dims[axis];
                long extent = Math.abs((long) d);
                require(extent > 0 && extent <= MAX_VOLUME / cells, "区域尺寸无效或体积超过 16,777,216 格");
                cells *= (int) extent;
                long lo = pos[axis] + (d < 0 ? d + 1L : 0L);
                long hi = lo + extent - 1;
                require(lo >= Integer.MIN_VALUE && hi <= Integer.MAX_VALUE, "区域坐标溢出");
                pos[axis] = (int) lo;
                dims[axis] = (int) extent;
                min[axis] = Math.min(min[axis], (int) lo);
                max[axis] = Math.max(max[axis], (int) hi);
                require((long) max[axis] - min[axis] < MAX_VOLUME, "投影总跨度过大");
            }
            require((volume += cells) <= MAX_VOLUME, "投影总体积超过 16,777,216 格");
            int bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(ids.length - 1));
            require(data.length == (cells * bits + 63) / 64, "方块数据长度与区域尺寸不符");
            int mask = (1 << bits) - 1;
            // Litematica packs X first, then Z, then Y. Adjacent words have no padding.
            for (int i = 0, bit = 0; i < cells; i++, bit += bits) {
                int index = bit >>> 6, shift = bit & 63;
                long value = data[index] >>> shift;
                if (shift + bits > 64) value |= data[index + 1] << (64 - shift);
                int local = (int) value & mask;
                require(local < ids.length, "方块索引超出方块表范围");
                int state = ids[local];
                if (state < 0) continue;
                require(used < 4 * MAX_BLOCKS, "非空气方块超过 1,000,000 个");
                if (used == blocks.length)
                    blocks = Arrays.copyOf(blocks, Math.min(used * 2, 4 * MAX_BLOCKS));
                int row = i / dims[0];
                blocks[used++] = pos[0] + i % dims[0];
                blocks[used++] = pos[1] + row / dims[2];
                blocks[used++] = pos[2] + row % dims[2];
                blocks[used++] = state;
            }
        }

        private int[] vector() throws IOException {
            int[] values = new int[3];
            int seen = 0;
            for (int t; (t = tag()) != 0; ) {
                String key = in.readUTF();
                int axis = key.length() == 1 ? "xyz".indexOf(key.charAt(0)) : -1;
                if (axis < 0) {
                    skip(t, 0);
                    continue;
                }
                require(t == 3 && (seen & (1 << axis)) == 0, "无效的坐标分量");
                seen |= 1 << axis;
                values[axis] = in.readInt();
            }
            require(seen == 7, "区域坐标不完整");
            return values;
        }

        private int entry() throws IOException {
            String name = null;
            Map<String, String> props = null;
            for (int t; (t = tag()) != 0; ) {
                switch (in.readUTF()) {
                    case "Name", "id" -> {
                        require(t == 8 && name == null, "方块名称无效");
                        name = text();
                    }
                    case "Properties", "properties" -> {
                        require(t == 10 && props == null, "方块属性格式无效");
                        props = new HashMap<>();
                        for (int v; (v = tag()) != 0; ) {
                            require(
                                    v == 8 && props.size() < 64 && ++properties <= 196608,
                                    "方块属性无效或过多");
                            require(props.put(text(), text()) == null, "方块属性重复");
                        }
                    }
                    default -> skip(t, 0);
                }
            }
            require(name != null, "方块缺少名称");
            if (!name.contains(":")) name = "minecraft:" + name;
            require(ID.matcher(name).matches(), "方块标识符无效");
            if (name.equals("minecraft:air")
                    || name.equals("minecraft:cave_air")
                    || name.equals("minecraft:void_air")) return -1;
            State state = new State(name, props == null ? Map.of() : props);
            return palette.computeIfAbsent(state, ignored -> palette.size());
        }

        private String text() throws IOException {
            String s = in.readUTF();
            require(
                    !s.isEmpty() && s.length() <= 512 && (textChars += s.length()) <= 8_388_608,
                    "方块名称或属性过长");
            return s;
        }

        private int tag() throws IOException {
            int t = in.readUnsignedByte();
            require(t <= 12 && --budget >= 0, "NBT 标签类型无效或数量过多");
            return t;
        }

        private int length(int limit) throws IOException {
            int n = in.readInt();
            require(n >= 0 && n <= limit, "NBT 数组或列表长度无效或超出限制");
            return n;
        }

        private void skip(int type, int depth) throws IOException {
            require(depth <= 48, "NBT 嵌套层数过多");
            switch (type) {
                case 1 -> in.skipNBytes(1);
                case 2 -> in.skipNBytes(2);
                case 3, 5 -> in.skipNBytes(4);
                case 4, 6 -> in.skipNBytes(8);
                case 7 -> in.skipNBytes(length(MAX_BYTES));
                case 8 -> in.skipNBytes(in.readUnsignedShort());
                case 9 -> {
                    int elem = in.readUnsignedByte();
                    int n = length(budget);
                    require(elem <= 12 && (elem > 0 || n == 0), "NBT 列表元素类型无效");
                    budget -= n;
                    for (int i = 0; i < n; i++) skip(elem, depth + 1);
                }
                case 10 -> {
                    for (int t; (t = tag()) != 0; ) {
                        in.skipNBytes(in.readUnsignedShort());
                        skip(t, depth + 1);
                    }
                }
                case 11 -> in.skipNBytes(4L * length(MAX_BYTES / 4));
                case 12 -> in.skipNBytes(8L * length(MAX_BYTES / 8));
                default -> throw new IOException("未知 NBT 标签");
            }
        }

        private static void require(boolean ok, String msg) throws IOException {
            if (!ok) throw new IOException(msg);
        }
    }
}
