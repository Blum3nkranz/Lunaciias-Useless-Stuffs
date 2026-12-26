package dev.sanctuaryorbs.slayer;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.world.phys.Vec3;

/**
 * Reusable authoritative server-position and teleport-trail tracker keyed by entity identity. Pure
 * data structure with zero Minecraft client dependencies (generic over key type for unit tests).
 */
public final class EntityMotionTracker<K> {
    public record ServerPos(Vec3 pos, long atMs) {}

    public record Trail(
            Vec3 from, Vec3 to, boolean highlighted, boolean own, boolean major, long startedMs) {}

    private final Map<K, ServerPos> positions = new IdentityHashMap<>();
    private final List<Trail> trails = new ArrayList<>();
    private volatile List<Trail> snapshot = List.of();

    public void recordPosition(K entity, Vec3 pos, long nowMs) {
        if (entity == null || pos == null) return;
        positions.put(entity, new ServerPos(pos, nowMs));
    }

    public ServerPos latestPosition(K entity, long nowMs, long ttlMs) {
        if (entity == null) return null;
        ServerPos sp = positions.get(entity);
        if (sp == null) return null;
        return (nowMs - sp.atMs <= ttlMs) ? sp : null;
    }

    public void addTrail(Trail trail, int maxTrails) {
        if (trail == null) return;
        trails.add(trail);
        int cap = Math.max(1, maxTrails);
        while (trails.size() > cap) {
            trails.removeFirst();
        }
        snapshot = List.copyOf(trails);
    }

    public void pruneTrails(long nowMs, long trailTtlMs) {
        boolean removed = trails.removeIf(tr -> nowMs - tr.startedMs > trailTtlMs);
        if (removed || snapshot.size() != trails.size()) {
            snapshot = trails.isEmpty() ? List.of() : List.copyOf(trails);
        }
    }

    public void prune(long nowMs, long posTtlMs, long trailTtlMs, Predicate<K> isGone) {
        positions
                .entrySet()
                .removeIf(e ->
                        (isGone != null && isGone.test(e.getKey()))
                                || nowMs - e.getValue().atMs > posTtlMs);
        pruneTrails(nowMs, trailTtlMs);
    }

    public List<Trail> trails() {
        return snapshot;
    }

    public int positionCount() {
        return positions.size();
    }

    public void clear() {
        positions.clear();
        trails.clear();
        snapshot = List.of();
    }
}
