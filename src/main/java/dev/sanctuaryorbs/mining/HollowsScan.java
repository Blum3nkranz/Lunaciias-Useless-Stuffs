package dev.sanctuaryorbs.mining;

import java.util.*;
import static dev.sanctuaryorbs.mining.HollowsPatterns.*;

/** Incremental chunk jobs and section-palette checks, all on the client thread. */
public final class HollowsScan {
    public interface World extends View {
        boolean loaded(int chunkX, int chunkZ);

        default boolean mayContain(Type type, Pos p) {
            return true;
        }
    }

    public enum Status {
        SCANNING,
        WAITING,
        NOT_FOUND,
        FOUND
    }

    private final Map<Type, Map<Long, List<Job>>> jobs = new EnumMap<>(Type.class);
    private final PriorityQueue<Job> ready =
            new PriorityQueue<>(Comparator.comparingLong(j -> j.priority));
    private final Set<Job> waiting = new LinkedHashSet<>();
    private final ArrayDeque<Builder> builders = new ArrayDeque<>();
    private final Set<Long> changed = new LinkedHashSet<>();
    private final Set<Type> enabled = EnumSet.noneOf(Type.class);
    private final Map<Type, Integer> generations = new EnumMap<>(Type.class);
    private final Map<Type, int[]> counts = new EnumMap<>(Type.class);
    private final Map<Type, Pos> found = new EnumMap<>(Type.class);
    private final Map<Type, Pos> results = Collections.unmodifiableMap(found);
    private Pos origin = new Pos(512, 100, 512);
    private int clock;

    private static final class Builder {
        final Type type;
        final Region region;
        final int generation, minZ, maxX, maxZ;
        int x, z;

        Builder(Type type, Region region, int generation) {
            this.type = type;
            this.region = region;
            this.generation = generation;
            x = Math.max(ALL.x0(), region.x0()) >> 4;
            z = minZ = Math.max(ALL.z0(), region.z0()) >> 4;
            maxX = Math.min(ALL.x1(), region.x1()) >> 4;
            maxZ = Math.min(ALL.z1(), region.z1()) >> 4;
        }

        boolean advance() {
            if (++z > maxZ) {
                z = minZ;
                x++;
            }
            return x <= maxX;
        }
    }

    private static final class Job {
        final int generation;
        final long priority;
        final Type type;
        final Region region;
        final int cx, cz, x0, z0, y0, nx, nz, ny;
        int cursor, after, section = Integer.MIN_VALUE;
        boolean mayContain, missing, done, dirty, queued;
        Status state = Status.SCANNING;

        Job(Type t, Region r, int cx, int cz, int generation, Pos origin) {
            this.generation = generation;
            priority =
                    (long) (cx * 16 - origin.x()) * (cx * 16 - origin.x())
                            + (long) (cz * 16 - origin.z()) * (cz * 16 - origin.z());
            type = t;
            region = r;
            this.cx = cx;
            this.cz = cz;
            x0 = align(Math.max(ALL.x0(), Math.max(r.x0(), cx * 16)), r.x0(), t.stepXZ());
            z0 = align(Math.max(ALL.z0(), Math.max(r.z0(), cz * 16)), r.z0(), t.stepXZ());
            y0 = align(Math.max(ALL.y0(), Math.max(r.y0(), t.minY)), r.y0(), t.stepY());
            nx =
                    HollowsScan.size(
                            x0, Math.min(ALL.x1(), Math.min(r.x1(), cx * 16 + 15)), t.stepXZ());
            nz =
                    HollowsScan.size(
                            z0, Math.min(ALL.z1(), Math.min(r.z1(), cz * 16 + 15)), t.stepXZ());
            ny = HollowsScan.size(y0, Math.min(ALL.y1(), Math.min(r.y1(), t.maxY)), t.stepY());
        }

        Pos current() {
            return new Pos(
                    x0 + (cursor % nx) * type.stepXZ(),
                    y0 + (cursor / (nx * nz)) * type.stepY(),
                    z0 + ((cursor / nx) % nz) * type.stepXZ());
        }

        int size() {
            return nx * nz * ny;
        }

        void skipSection(int y) {
            int layer = (align(((y >> 4) + 1) * 16, y0, type.stepY()) - y0) / type.stepY();
            cursor = Math.min(size(), layer * nx * nz);
        }

        void reset() {
            cursor = after = 0;
            section = Integer.MIN_VALUE;
            missing = done = dirty = false;
        }
    }

    private static int size(int start, int end, int step) {
        return end < start ? 0 : (end - start) / step + 1;
    }

    private static int align(int n, int origin, int step) {
        return n + Math.floorMod(origin - n, step);
    }

    public void update(Set<Type> requested, Pos origin) {
        this.origin = origin;
        if (enabled.equals(requested)) return;
        for (Type t : Type.values()) {
            if (enabled.contains(t) && !requested.contains(t)) {
                jobs.remove(t);
                counts.remove(t);
                found.remove(t);
                enabled.remove(t);
            }
            if (requested.contains(t) && enabled.add(t)) {
                int generation = generations.merge(t, 1, Integer::sum);
                jobs.put(t, new HashMap<>());
                counts.put(t, new int[3]);
                for (Region r : t.regions()) builders.addLast(new Builder(t, r, generation));
            }
        }
    }

    private boolean current(Type type, int generation) {
        return enabled.contains(type) && generations.get(type) == generation;
    }

    private boolean current(Job j) {
        return current(j.type, j.generation);
    }

    private void state(Job j, Status next) {
        if (j.state == next) return;
        var c = counts.get(j.type);
        c[j.state.ordinal()]--;
        c[next.ordinal()]++;
        j.state = next;
    }

    private void queue(Job j) {
        if (!j.queued) {
            j.queued = true;
            state(j, Status.SCANNING);
            ready.add(j);
        }
    }

    public void tick(World world, int maxCandidates, long maxNanos) {
        long end = System.nanoTime() + maxNanos;
        clock++;
        // Dirty-chunk lookup is local; no full-job pass or sort after a block update.
        int changes = 32;
        var iterator = changed.iterator();
        while (changes-- > 0 && iterator.hasNext() && System.nanoTime() < end) {
            long key = iterator.next();
            iterator.remove();
            for (Type t : enabled) {
                if (found.containsKey(t)) continue;
                var affected = jobs.get(t).get(key);
                if (affected == null) continue;
                for (Job j : affected) {
                    j.section = Integer.MIN_VALUE;
                    if (j.done) {
                        j.reset();
                        queue(j);
                    } else {
                        j.dirty = true;
                        if (j.state == Status.WAITING) {
                            waiting.remove(j);
                            j.after = 0;
                            queue(j);
                        }
                    }
                }
            }
        }
        // Building the scan itself is budgeted too. A bounded heap replaces repeated global
        // sorting.
        int create = 128;
        while (create-- > 0 && !builders.isEmpty() && System.nanoTime() < end) {
            var b = builders.getFirst();
            if (!current(b.type, b.generation) || found.containsKey(b.type)) {
                builders.removeFirst();
                continue;
            }
            var j = new Job(b.type, b.region, b.x, b.z, b.generation, origin);
            if (j.size() > 0) {
                jobs.get(j.type)
                        .computeIfAbsent(chunkKey(j.cx, j.cz), ignored -> new ArrayList<>())
                        .add(j);
                counts.get(j.type)[0]++;
                queue(j);
            }
            if (!b.advance()) builders.removeFirst();
        }
        int probes = Math.min(128, waiting.size());
        while (probes-- > 0 && System.nanoTime() < end) {
            var probe = waiting.iterator();
            var j = probe.next();
            probe.remove();
            if (!current(j) || found.containsKey(j.type)) continue;
            if (j.after <= clock) {
                if (world.loaded(j.cx, j.cz)) queue(j);
                else {
                    j.after = clock + 20;
                    waiting.add(j);
                }
            } else waiting.add(j);
        }
        int remaining = maxCandidates, visits = Math.min(512, ready.size());
        while (remaining > 0 && visits-- > 0 && !ready.isEmpty() && System.nanoTime() < end) {
            Job j = ready.remove();
            j.queued = false;
            if (!current(j) || found.containsKey(j.type) || j.done) continue;
            if (!world.loaded(j.cx, j.cz)) {
                state(j, Status.WAITING);
                j.after = clock + 20;
                waiting.add(j);
                continue;
            }
            int batch = Math.min(1024, remaining);
            while (batch-- > 0 && j.cursor < j.size() && System.nanoTime() < end) {
                Pos p = j.current();
                remaining--;
                if (j.section != (p.y() >> 4)) {
                    j.section = p.y() >> 4;
                    j.mayContain = world.mayContain(j.type, p);
                }
                if (!j.mayContain) {
                    j.skipSection(p.y());
                    continue;
                }
                j.cursor++;
                if (!j.type.candidate(j.region, p)) continue;
                var result = match(j.type, world, p);
                if (result.state() == State.MATCH) {
                    found.put(j.type, result.position());
                    break;
                }
                if (result.state() == State.UNLOADED) j.missing = true;
            }
            if (found.containsKey(j.type)) continue;
            if (j.cursor < j.size()) queue(j);
            else if (j.missing || j.dirty) {
                boolean missing = j.missing;
                j.reset();
                if (missing) {
                    state(j, Status.WAITING);
                    j.after = clock + 20;
                    waiting.add(j);
                } else queue(j);
            } else {
                j.done = true;
                state(j, Status.NOT_FOUND);
            }
        }
    }

    private static long chunkKey(int x, int z) {
        return (long) x << 32 | (z & 0xffffffffL);
    }

    public void chunkChanged(int x, int z) {
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) changed.add(chunkKey(x + dx, z + dz));
    }

    public Map<Type, Pos> results() {
        return results;
    }

    /** Caller supplies a loaded armor-stand nameplate in the current Crystal Hollows world. */
    public boolean observeXalx(String name, Pos position) {
        return enabled.contains(Type.XALX)
                && isXalxNameplate(name)
                && position != null
                && found.putIfAbsent(Type.XALX, position) == null;
    }

    public Status status(Type type) {
        if (found.containsKey(type)) return Status.FOUND;
        if (!enabled.contains(type)) return Status.NOT_FOUND;
        if (type == Type.XALX) return Status.WAITING;
        if (builders.stream().anyMatch(b -> b.type == type && current(b.type, b.generation)))
            return Status.SCANNING;
        var c = counts.get(type);
        return c[0] > 0 ? Status.SCANNING : c[1] > 0 ? Status.WAITING : Status.NOT_FOUND;
    }

    public void clear() {
        jobs.clear();
        ready.clear();
        waiting.clear();
        builders.clear();
        changed.clear();
        enabled.clear();
        found.clear();
        counts.clear();
        generations.clear();
        clock = 0;
    }
}
