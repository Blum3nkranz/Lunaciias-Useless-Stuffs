package dev.sanctuaryorbs.mining;

import java.util.*;
import static dev.sanctuaryorbs.mining.HollowsPatterns.Pos;

/**
 * Counts magenta glass blocks and panes in a radius-64 sphere; never infers a structure boundary.
 */
public final class GrottoPaneCounter {
    public static final int RADIUS = 64;

    public interface World {
        boolean loaded(int cx, int cz);

        boolean hasPanes(int cx, int sy, int cz);

        boolean pane(Pos position);
    }

    public enum Status {
        SCANNING,
        PARTIAL,
        COMPLETE
    }

    private static final class Job {
        final int x, y, z;
        int cursor, working, count;
        boolean done, missing;

        Job(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        Pos position() {
            return new Pos(
                    x * 16 + cursor % 16, y * 16 + cursor / 256, z * 16 + (cursor / 16) % 16);
        }
    }

    private Pos center;
    private final List<Job> jobs = new ArrayList<>();
    private int next, clock, refreshAt;
    private Status status = Status.SCANNING;

    public void clear() {
        center = null;
        jobs.clear();
        next = clock = refreshAt = 0;
        status = Status.SCANNING;
    }

    public void start(Pos position) {
        if (Objects.equals(center, position)) return;
        clear();
        center = position;
        if (center == null) return;
        for (int x = (center.x() - RADIUS) >> 4; x <= (center.x() + RADIUS) >> 4; x++)
            for (int y = (center.y() - RADIUS) >> 4; y <= (center.y() + RADIUS) >> 4; y++)
                for (int z = (center.z() - RADIUS) >> 4; z <= (center.z() + RADIUS) >> 4; z++) {
                    int dx = Math.max(x * 16 - center.x(), Math.max(0, center.x() - (x * 16 + 15)));
                    int dy = Math.max(y * 16 - center.y(), Math.max(0, center.y() - (y * 16 + 15)));
                    int dz = Math.max(z * 16 - center.z(), Math.max(0, center.z() - (z * 16 + 15)));
                    if (dx * dx + dy * dy + dz * dz <= RADIUS * RADIUS) jobs.add(new Job(x, y, z));
                }
    }

    public void tick(World world, int budget, long nanos) {
        if (center == null) return;
        clock++;
        long end = System.nanoTime() + nanos;
        if (refreshAt > 0) {
            if (clock < refreshAt) return;
            refreshAt = 0;
            for (var j : jobs) {
                j.done = false;
                j.cursor = j.working = 0;
            }
        }
        int visits = jobs.size();
        while (budget > 0 && visits-- > 0 && System.nanoTime() < end) {
            var j = jobs.get(next);
            next = (next + 1) % jobs.size();
            if (j.done) continue;
            if (!world.loaded(j.x, j.z)) {
                j.missing = true;
                j.cursor = j.working = 0;
                continue;
            }
            j.missing = false;
            if (j.cursor == 0 && !world.hasPanes(j.x, j.y, j.z)) {
                j.count = 0;
                j.done = true;
                continue;
            }
            int batch = Math.min(256, budget);
            while (batch-- > 0 && j.cursor < 4096 && System.nanoTime() < end) {
                var p = j.position();
                j.cursor++;
                budget--;
                int dx = p.x() - center.x(), dy = p.y() - center.y(), dz = p.z() - center.z();
                if (dx * dx + dy * dy + dz * dz <= RADIUS * RADIUS && world.pane(p)) j.working++;
            }
            if (j.cursor == 4096) {
                j.count = j.working;
                j.done = true;
            }
        }
        boolean scanning = false, missing = false;
        for (var j : jobs) {
            if (!world.loaded(j.x, j.z)) {
                j.missing = true;
                j.done = false;
                j.cursor = j.working = 0;
            }
            missing |= j.missing;
            scanning |= !j.done && !j.missing;
        }
        status = scanning ? Status.SCANNING : missing ? Status.PARTIAL : Status.COMPLETE;
        if (!scanning) refreshAt = clock + 40;
    }

    public int count() {
        int count = 0;
        for (var j : jobs) if (!j.missing) count += j.count;
        return count;
    }

    public Status status() {
        return status;
    }
}
