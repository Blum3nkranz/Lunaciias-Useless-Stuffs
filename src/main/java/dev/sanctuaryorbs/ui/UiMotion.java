package dev.sanctuaryorbs.ui;

/** Short wall-clock entrance/exit motion, independent of frame rate. */
public final class UiMotion {
    public static final long OPEN = 180_000_000L, CLOSE = 150_000_000L;
    private final long opened;
    private long closed = -1;
    private double closeAlpha, closeY;

    public UiMotion(long now) {
        opened = now;
    }

    public record Frame(double alpha, double y, boolean finished) {}

    private static double ease(double t) {
        return 1 - Math.pow(1 - Math.clamp(t, 0, 1), 3);
    }

    public Frame frame(long now) {
        if (closed < 0) {
            double t = (now - opened) / (double) OPEN;
            return new Frame(ease((now - opened) / 120_000_000d), 8 * (1 - ease(t)), false);
        }
        double t = (now - closed) / (double) CLOSE;
        return new Frame(closeAlpha * (1 - ease(t)), closeY - 8 * ease(t), t >= 1);
    }

    public void close(long now) {
        if (closed >= 0) return;
        var from = frame(now);
        closeAlpha = from.alpha;
        closeY = from.y;
        closed = now;
    }

    public boolean closing() {
        return closed >= 0;
    }

    public boolean interactive(long now) {
        return closed < 0 && now - opened >= OPEN;
    }
}
