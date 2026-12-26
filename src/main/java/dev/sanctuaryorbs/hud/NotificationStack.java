package dev.sanctuaryorbs.hud;

import java.util.ArrayList;
import java.util.List;

/** Monotonic lifetimes. The persistent ESP card reserves the bottom slot. */
public final class NotificationStack {
    public static final long DURATION = 2_000_000_000L,
            MESSAGE_DURATION = 10_000_000_000L,
            EMPTY_GRACE = 5_000_000_000L;
    private static final long STACK_TIME = 260_000_000L;
    private final List<Entry> entries = new ArrayList<>();
    private int limit = 3;
    private long sequence;
    private Entry pinned;
    private long emptySince = -1;

    private static final class Entry {
        final long id, started;
        String title, body = "";
        final boolean enabled, info, persistent;
        long expires;
        double fromDepth, toDepth;
        long moved;

        Entry(
                long id,
                String title,
                boolean enabled,
                boolean info,
                boolean persistent,
                long now,
                long duration) {
            this.id = id;
            this.title = title;
            this.enabled = enabled;
            this.info = info;
            this.persistent = persistent;
            started = moved = now;
            expires = now + duration;
        }

        double depth(long now) {
            return fromDepth + (toDepth - fromDepth) * ease((now - moved) / (double) STACK_TIME);
        }
    }

    public record Frame(
            String title,
            boolean enabled,
            double opacity,
            double rise,
            double depth,
            double scale,
            boolean info,
            long id,
            String body,
            boolean pinned) {}

    public void setLimit(int value, long now) {
        limit = Math.clamp(value, 1, 7);
        expire(now);
        arrange(now);
    }

    public void message(String text, long now) {
        message(text, MESSAGE_DURATION, now);
    }

    public void message(String text, long duration, long now) {
        add(text, true, true, Math.max(1_000_000_000L, duration), now);
    }

    public void push(boolean enabled, long now) {
        push("", enabled, now);
    }

    public void push(String title, boolean enabled, long now) {
        add(title, enabled, false, DURATION, now);
    }

    private void add(String text, boolean enabled, boolean info, long duration, long now) {
        expire(now);
        entries.add(new Entry(++sequence, text, enabled, info, false, now, duration));
        arrange(now);
    }

    /** Clear stale counts immediately; keep only the empty card for the grace period. */
    public void esp(String title, String body, boolean enabled, long now) {
        expire(now);
        if (!enabled) {
            pinned = null;
            emptySince = -1;
            arrange(now);
            return;
        }
        if (body.isEmpty()) {
            if (pinned != null) pinned.body = "";
            if (pinned != null && emptySince < 0) {
                emptySince = now;
                pinned.expires = now + EMPTY_GRACE + 150_000_000L;
            }
            return;
        }
        emptySince = -1;
        if (pinned == null) pinned = new Entry(++sequence, title, true, true, true, now, 0);
        pinned.title = title;
        pinned.body = body;
        pinned.expires = Long.MAX_VALUE;
        arrange(now);
    }

    private void arrange(long now) {
        int capacity = limit - (pinned == null ? 0 : 1);
        while (entries.size() > capacity) entries.removeFirst();
        for (int i = 0; i < entries.size(); i++) {
            var e = entries.get(i);
            double target = entries.size() - 1 - i + (pinned == null ? 0 : 1);
            if (e.toDepth != target) {
                e.fromDepth = e.depth(now);
                e.toDepth = target;
                e.moved = now;
            }
        }
    }

    public void clear() {
        entries.clear();
        pinned = null;
        emptySince = -1;
    }

    public List<Frame> frames(long now) {
        expire(now);
        var result = new ArrayList<Frame>(entries.size() + 1);
        for (var e : entries) result.add(frame(e, now));
        if (pinned != null) result.add(frame(pinned, now));
        return result;
    }

    private Frame frame(Entry e, long now) {
        double age = Math.max(0, (now - e.started) / 1e9),
                left = (e.expires - now) / 1e9,
                depth = e.depth(now);
        double opacity = Math.min(ease(age / .12), ease(left / .15));
        double rise = 12 * (1 - ease(age / .45)) - 10 * ease((.4 - left) / .4);
        int unscaled = limit >= 6 ? 3 : limit >= 4 ? 2 : 1;
        return new Frame(
                e.title,
                e.enabled,
                opacity,
                rise,
                depth,
                Math.max(.72, 1 - Math.max(0, depth - (unscaled - 1)) * .07),
                e.info,
                e.id,
                e.body,
                e.persistent);
    }

    private void expire(long now) {
        boolean changed = entries.removeIf(e -> now >= e.expires);
        if (pinned != null && now >= pinned.expires) {
            pinned = null;
            emptySince = -1;
            changed = true;
        }
        if (changed) arrange(now);
    }

    private static double ease(double value) {
        double v = Math.clamp(value, 0, 1);
        return 1 - Math.pow(1 - v, 3);
    }
}
