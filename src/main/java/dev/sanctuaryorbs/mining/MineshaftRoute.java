package dev.sanctuaryorbs.mining;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Pure shortest-patrol route planner for unopened Mineshaft corpses (Cheat edition only). */
public final class MineshaftRoute {
    public record Stop(UUID id, double x, double y, double z) {}

    private static final int EXACT_LIMIT = 8;

    private MineshaftRoute() {}

    public static List<Stop> plan(double startX, double startY, double startZ, List<Stop> stops) {
        if (stops == null || stops.isEmpty()) return List.of();
        if (stops.size() == 1) return List.copyOf(stops);
        if (stops.size() <= EXACT_LIMIT) {
            return planExact(startX, startY, startZ, stops);
        }
        return planGreedy(startX, startY, startZ, stops);
    }

    public static double pathLength(
            double startX, double startY, double startZ, List<Stop> ordered) {
        double total = 0.0;
        double cx = startX, cy = startY, cz = startZ;
        for (Stop s : ordered) {
            total += dist(cx, cy, cz, s.x(), s.y(), s.z());
            cx = s.x();
            cy = s.y();
            cz = s.z();
        }
        return total;
    }

    private static List<Stop> planExact(
            double startX, double startY, double startZ, List<Stop> stops) {
        int n = stops.size();
        boolean[] used = new boolean[n];
        int[] current = new int[n];
        int[] bestOrder = new int[n];
        double[] bestDist = {Double.POSITIVE_INFINITY};
        dfs(startX, startY, startZ, stops, used, current, bestOrder, 0, 0.0, bestDist);
        List<Stop> result = new ArrayList<>(n);
        for (int idx : bestOrder) result.add(stops.get(idx));
        return List.copyOf(result);
    }

    private static void dfs(
            double cx,
            double cy,
            double cz,
            List<Stop> stops,
            boolean[] used,
            int[] current,
            int[] bestOrder,
            int depth,
            double acc,
            double[] bestDist) {
        int n = stops.size();
        if (depth == n) {
            if (acc < bestDist[0]) {
                bestDist[0] = acc;
                System.arraycopy(current, 0, bestOrder, 0, n);
            }
            return;
        }
        for (int i = 0; i < n; i++) {
            if (used[i]) continue;
            Stop s = stops.get(i);
            double next = acc + dist(cx, cy, cz, s.x(), s.y(), s.z());
            if (next >= bestDist[0]) continue;
            used[i] = true;
            current[depth] = i;
            dfs(s.x(), s.y(), s.z(), stops, used, current, bestOrder, depth + 1, next, bestDist);
            used[i] = false;
        }
    }

    private static List<Stop> planGreedy(
            double startX, double startY, double startZ, List<Stop> stops) {
        List<Stop> remaining = new ArrayList<>(stops);
        List<Stop> ordered = new ArrayList<>(stops.size());
        double cx = startX, cy = startY, cz = startZ;
        while (!remaining.isEmpty()) {
            int bestIdx = 0;
            double bestD = Double.POSITIVE_INFINITY;
            for (int i = 0; i < remaining.size(); i++) {
                Stop s = remaining.get(i);
                double d = dist(cx, cy, cz, s.x(), s.y(), s.z());
                if (d < bestD) {
                    bestD = d;
                    bestIdx = i;
                }
            }
            Stop next = remaining.remove(bestIdx);
            ordered.add(next);
            cx = next.x();
            cy = next.y();
            cz = next.z();
        }
        return List.copyOf(ordered);
    }

    private static double dist(double x1, double y1, double z1, double x2, double y2, double z2) {
        double dx = x2 - x1, dy = y2 - y1, dz = z2 - z1;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
