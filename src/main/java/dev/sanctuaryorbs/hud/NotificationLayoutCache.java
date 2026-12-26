package dev.sanctuaryorbs.hud;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/** Text layouts follow content and font metrics, never animation time or screen position. */
public final class NotificationLayoutCache<T> {
    private record Key(
            String title,
            String body,
            boolean enabled,
            boolean info,
            boolean pinned,
            Object metrics) {}

    private record Entry<T>(Key key, T value) {}

    private final Map<Long, Entry<T>> entries = new HashMap<>();

    public T get(NotificationStack.Frame frame, Object metrics, Supplier<T> create) {
        var key =
                new Key(
                        frame.title(),
                        frame.body(),
                        frame.enabled(),
                        frame.info(),
                        frame.pinned(),
                        metrics);
        var entry = entries.get(frame.id());
        if (entry != null && entry.key.equals(key)) return entry.value;
        T value = create.get();
        entries.put(frame.id(), new Entry<>(key, value));
        return value;
    }

    public void retain(Set<Long> ids) {
        entries.keySet().retainAll(ids);
    }

    public void clear() {
        entries.clear();
    }
}
