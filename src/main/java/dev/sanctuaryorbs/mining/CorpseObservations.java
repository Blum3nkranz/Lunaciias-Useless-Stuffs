package dev.sanctuaryorbs.mining;

import java.util.*;
import java.util.function.BiPredicate;

/** Observations are scoped to a world identity; absence of an entity is not proof of absence. */
public final class CorpseObservations {
    public enum State {
        OBSERVED,
        CHUNK_UNLOADED,
        NOT_OBSERVED
    }

    public record Seen(UUID uuid, CorpseIdentity type, double x, double y, double z, State state) {}

    private final Map<UUID, Seen> seen = new LinkedHashMap<>();
    private final Set<UUID> thisPass = new HashSet<>();
    private final Set<UUID> claimed = new HashSet<>();
    private Object session;

    public void begin(Object session) {
        if (!Objects.equals(this.session, session)) {
            clear();
            this.session = session;
        }
        thisPass.clear();
    }

    public boolean observe(UUID id, String helmet, double x, double y, double z) {
        var type = CorpseIdentity.identify(helmet);
        if (type == null) return false;
        boolean fresh = !seen.containsKey(id);
        seen.put(id, new Seen(id, type, x, y, z, State.OBSERVED));
        thisPass.add(id);
        return fresh;
    }

    public void finish(BiPredicate<Integer, Integer> loaded) {
        seen.replaceAll((uuid, s) ->
                thisPass.contains(uuid)
                        ? s
                        : new Seen(
                                uuid,
                                s.type,
                                s.x,
                                s.y,
                                s.z,
                                loaded.test(
                                                ((int) Math.floor(s.x)) >> 4,
                                                ((int) Math.floor(s.z)) >> 4)
                                        ? State.NOT_OBSERVED
                                        : State.CHUNK_UNLOADED));
    }

    public boolean isClaimed(UUID id) {
        return claimed.contains(id);
    }

    public long claimedCount() {
        long n = 0;
        for (var id : seen.keySet()) if (claimed.contains(id)) n++;
        return n;
    }

    public boolean markClaimed(
            CorpseIdentity type, double px, double py, double pz, double maxDistance) {
        double maxSq = maxDistance * maxDistance;
        UUID best = null;
        double bestSq = Double.MAX_VALUE;
        for (var s : seen.values()) {
            if (claimed.contains(s.uuid)) continue;
            if (type != null && s.type != type) continue;
            double dx = s.x - px,
                    dy = s.y - py,
                    dz = s.z - pz,
                    distSq = dx * dx + dy * dy + dz * dz;
            if (distSq <= maxSq && distSq < bestSq) {
                bestSq = distSq;
                best = s.uuid;
            }
        }
        if (best == null) return false;
        claimed.add(best);
        return true;
    }

    public Collection<Seen> values() {
        return Collections.unmodifiableCollection(seen.values());
    }

    public void clear() {
        seen.clear();
        thisPass.clear();
        claimed.clear();
        session = null;
    }
}
