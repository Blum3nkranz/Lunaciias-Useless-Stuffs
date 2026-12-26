package dev.sanctuaryorbs.lite;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.*;
import java.util.function.Function;

/** Index in file coordinates. Moving and rotating a placement do not rebuild the index. */
final class LiteScene {
    static final int RADIUS = 64, DRAW_LIMIT = 12000, CHECK_LIMIT = 100000;
    private static final Direction[] SIDES = Direction.values();
    private static final Rotation[] ROTATIONS = {
        Rotation.NONE, Rotation.CLOCKWISE_90, Rotation.CLOCKWISE_180, Rotation.COUNTERCLOCKWISE_90
    };
    final LitePlan plan;
    final String name;
    private final Long2ObjectOpenHashMap<IntArrayList> sections = new Long2ObjectOpenHashMap<>();
    private final BlockState[][] rotated;
    int unknown, inexact;

    LiteScene(String name, LitePlan plan) {
        this.name = name;
        this.plan = plan;
        rotated = new BlockState[4][plan.palette().size()];
        for (int i = 0; i < plan.size(); i++) {
            long key = section(plan.x(i) >> 4, plan.y(i) >> 4, plan.z(i) >> 4);
            IntArrayList bucket = sections.get(key);
            if (bucket == null) {
                bucket = new IntArrayList();
                sections.put(key, bucket);
            }
            bucket.add(i);
        }
    }

    /** Resolve only registered blocks. Older properties may have changed in 26.3. */
    void resolve() {
        unknown = inexact = 0;
        for (int i = 0; i < plan.palette().size(); i++) {
            var item = plan.palette().get(i);
            Identifier id = Identifier.tryParse(item.name());
            if (id == null || !BuiltInRegistries.BLOCK.containsKey(id)) {
                unknown++;
                continue;
            }
            var block = BuiltInRegistries.BLOCK.getValue(id);
            var state = block.defaultBlockState();
            boolean approximate = false;
            for (var e : item.properties().entrySet()) {
                var p = block.getStateDefinition().getProperty(e.getKey());
                var updated = p == null ? null : apply(state, p, e.getValue());
                if (updated != null) state = updated;
                else approximate = true;
            }
            if (approximate) inexact++;
            for (int r = 0; r < 4; r++) rotated[r][i] = r == 0 ? state : state.rotate(ROTATIONS[r]);
        }
    }

    private static <T extends Comparable<T>> BlockState apply(
            BlockState state, Property<T> p, String text) {
        return p.getValue(text).map(value -> state.setValue(p, value)).orElse(null);
    }

    int width(int r) {
        return (r & 1) == 0 ? plan.width() : plan.length();
    }

    int length(int r) {
        return (r & 1) == 0 ? plan.length() : plan.width();
    }

    BlockPos at(int i, BlockPos o, int r) {
        int x = plan.x(i), y = plan.y(i), z = plan.z(i);
        return switch (r) {
            case 1 -> o.offset(plan.length() - 1 - z, y, x);
            case 2 -> o.offset(plan.width() - 1 - x, y, plan.length() - 1 - z);
            case 3 -> o.offset(z, y, plan.width() - 1 - x);
            default -> o.offset(x, y, z);
        };
    }

    BlockPos local(BlockPos world, BlockPos o, int r) {
        int x = world.getX() - o.getX(), y = world.getY() - o.getY(), z = world.getZ() - o.getZ();
        return switch (r) {
            case 1 -> new BlockPos(z, y, plan.length() - 1 - x);
            case 2 -> new BlockPos(plan.width() - 1 - x, y, plan.length() - 1 - z);
            case 3 -> new BlockPos(plan.width() - 1 - z, y, x);
            default -> new BlockPos(x, y, z);
        };
    }

    // The parser limits each axis to 2^24. Section coordinates therefore fit in 20 bits.
    private static long section(int x, int y, int z) {
        return ((long) x << 40) | ((long) y << 20) | z;
    }

    private record Near(int distance, IntArrayList indices) {}

    record Frame(
            List<LiteRender.Cell> cells, int missing, int wrong, int correct, boolean clipped) {}

    /** Actual returns null for unloaded chunks or positions outside the level. */
    Frame compare(
            BlockPos origin,
            BlockPos player,
            int r,
            int layer,
            Function<BlockPos, BlockState> actual) {
        var here = local(player, origin, r);
        int px = here.getX(), py = here.getY(), pz = here.getZ();
        var near = new ArrayList<Near>();
        int minY = layer == 0 ? 0 : (layer - 1) >> 4;
        int maxY = layer == 0 ? (plan.height() - 1) >> 4 : minY;
        for (int x = Math.max(0, (px - RADIUS) >> 4);
                x <= Math.min((plan.width() - 1) >> 4, (px + RADIUS) >> 4);
                x++)
            for (int z = Math.max(0, (pz - RADIUS) >> 4);
                    z <= Math.min((plan.length() - 1) >> 4, (pz + RADIUS) >> 4);
                    z++)
                for (int y = Math.max(minY, (py - RADIUS) >> 4);
                        y <= Math.min(maxY, (py + RADIUS) >> 4);
                        y++) {
                    var indices = sections.get(section(x, y, z));
                    if (indices == null) continue;
                    int dx = x * 16 + 8 - px, dy = y * 16 + 8 - py, dz = z * 16 + 8 - pz;
                    near.add(new Near(dx * dx + dy * dy + dz * dz, indices));
                }
        near.sort(Comparator.comparingInt(Near::distance));
        int missing = 0, wrong = 0, correct = 0, checked = 0;
        boolean clipped = false;
        var cells = new ArrayList<LiteRender.Cell>();
        var expected = new Long2ObjectOpenHashMap<BlockState>();
        outer:
        for (var bucket : near) {
            var indices = bucket.indices;
            for (int j = 0; j < indices.size(); j++) {
                int i = indices.getInt(j);
                if (layer != 0 && plan.y(i) != layer - 1) continue;
                int dx = plan.x(i) - px, dy = plan.y(i) - py, dz = plan.z(i) - pz;
                if (dx * dx + dy * dy + dz * dz > RADIUS * RADIUS) continue;
                var want = rotated[r][plan.state(i)];
                if (want == null || want.isAir()) continue;
                if (++checked > CHECK_LIMIT || cells.size() >= DRAW_LIMIT) {
                    clipped = true;
                    break outer;
                }
                var pos = at(i, origin, r);
                var got = actual.apply(pos);
                if (got == null) continue;
                if (got == want) {
                    correct++;
                    continue;
                }
                boolean conflict = !got.isAir() && !got.canBeReplaced();
                if (conflict) wrong++;
                else missing++;
                cells.add(new LiteRender.Cell(pos, want, conflict, 0));
                expected.put(pos.asLong(), want);
            }
        }
        for (int i = 0; i < cells.size(); i++) {
            var cell = cells.get(i);
            int hidden = 0;
            for (Direction d : SIDES) {
                var other = expected.get(BlockPos.offset(cell.pos().asLong(), d));
                if (other != null
                        && (other.isSolidRender() || cell.state().skipRendering(other, d)))
                    hidden |= 1 << d.ordinal();
            }
            if (hidden != 0)
                cells.set(i, new LiteRender.Cell(cell.pos(), cell.state(), cell.wrong(), hidden));
        }
        return new Frame(cells, missing, wrong, correct, clipped);
    }
}
