package dev.sanctuaryorbs.hud;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Pure alignment/snap guide solver for the HUD Editor. Zero Minecraft client dependencies. */
public final class HudSnap {
    public static final double DEFAULT_THRESHOLD = 5.0;

    public record Guide(boolean vertical, double coord, double start, double end, boolean center) {}

    public record Result(double dx, double dy, List<Guide> guides) {}

    private HudSnap() {}

    public static Result snap(
            HudLayout layout,
            Set<HudComponent> moving,
            double rawDx,
            double rawDy,
            int width,
            int height,
            double threshold) {
        if (layout == null || moving == null || moving.isEmpty()) {
            return new Result(rawDx, rawDy, List.of());
        }
        HudLayout.Rect union = null;
        for (var c : moving) {
            if (!layout.enabled(c)) continue;
            var r = layout.hitBounds(c);
            union = union == null ? r : union.union(r);
        }
        if (union == null) return new Result(rawDx, rawDy, List.of());

        double minDx = -union.x();
        double maxDx = Math.max(minDx, width - union.right());
        double minDy = -union.y();
        double maxDy = Math.max(minDy, height - union.bottom());
        double dx = Math.clamp(rawDx, minDx, maxDx);
        double dy = Math.clamp(rawDy, minDy, maxDy);

        if (!(threshold > 0.0) || !Double.isFinite(threshold)) {
            return new Result(dx, dy, List.of());
        }

        double[] movingX = {
            union.x() + dx, union.x() + dx + union.width() / 2.0, union.right() + dx
        };
        double[] movingY = {
            union.y() + dy, union.y() + dy + union.height() / 2.0, union.bottom() + dy
        };

        double bestXDist = threshold + 1e-9;
        double bestXShift = 0.0;
        Guide bestXGuide = null;

        double bestYDist = threshold + 1e-9;
        double bestYShift = 0.0;
        Guide bestYGuide = null;

        // Screen edges & center lines
        double[] screenX = {0.0, width / 2.0, width};
        for (int i = 0; i < screenX.length; i++) {
            double target = screenX[i];
            boolean isCenter = i == 1;
            for (double mx : movingX) {
                double diff = target - mx;
                double dist = Math.abs(diff);
                if (dist < bestXDist && dx + diff >= minDx - 1e-9 && dx + diff <= maxDx + 1e-9) {
                    bestXDist = dist;
                    bestXShift = diff;
                    bestXGuide = new Guide(true, target, 0.0, height, isCenter);
                }
            }
        }
        double[] screenY = {0.0, height / 2.0, height};
        for (int i = 0; i < screenY.length; i++) {
            double target = screenY[i];
            boolean isCenter = i == 1;
            for (double my : movingY) {
                double diff = target - my;
                double dist = Math.abs(diff);
                if (dist < bestYDist && dy + diff >= minDy - 1e-9 && dy + diff <= maxDy + 1e-9) {
                    bestYDist = dist;
                    bestYShift = diff;
                    bestYGuide = new Guide(false, target, 0.0, width, isCenter);
                }
            }
        }

        // Neighbor enabled non-moving components
        for (var other : HudComponent.values()) {
            if (moving.contains(other) || !layout.enabled(other)) continue;
            var r = layout.hitBounds(other);
            double[] ox = {r.x(), r.x() + r.width() / 2.0, r.right()};
            for (double target : ox) {
                for (double mx : movingX) {
                    double diff = target - mx;
                    double dist = Math.abs(diff);
                    if (dist < bestXDist
                            && dx + diff >= minDx - 1e-9
                            && dx + diff <= maxDx + 1e-9) {
                        bestXDist = dist;
                        bestXShift = diff;
                        bestXGuide = new Guide(true, target, 0.0, height, false);
                    }
                }
            }
            double[] oy = {r.y(), r.y() + r.height() / 2.0, r.bottom()};
            for (double target : oy) {
                for (double my : movingY) {
                    double diff = target - my;
                    double dist = Math.abs(diff);
                    if (dist < bestYDist
                            && dy + diff >= minDy - 1e-9
                            && dy + diff <= maxDy + 1e-9) {
                        bestYDist = dist;
                        bestYShift = diff;
                        bestYGuide = new Guide(false, target, 0.0, width, false);
                    }
                }
            }
        }

        dx = Math.clamp(dx + bestXShift, minDx, maxDx);
        dy = Math.clamp(dy + bestYShift, minDy, maxDy);

        List<Guide> guides = new ArrayList<>(2);
        if (bestXGuide != null) {
            double top = Math.min(union.y() + dy, bestXGuide.start());
            double bottom = Math.max(union.bottom() + dy, bestXGuide.end());
            guides.add(new Guide(true, bestXGuide.coord(), top, bottom, bestXGuide.center()));
        }
        if (bestYGuide != null) {
            double left = Math.min(union.x() + dx, bestYGuide.start());
            double right = Math.max(union.right() + dx, bestYGuide.end());
            guides.add(new Guide(false, bestYGuide.coord(), left, right, bestYGuide.center()));
        }
        return new Result(dx, dy, guides.isEmpty() ? List.of() : List.copyOf(guides));
    }
}
