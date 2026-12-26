package dev.sanctuaryorbs.input;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Configuration and persistent per-kind input history for Better Input. */
public final class BetterInputConfig {
    public boolean enabled = true;
    public BetterInputLogic.InputMode defaultAuctionPriceMode = BetterInputLogic.InputMode.NORMAL;
    public boolean rememberLastText = false;
    public boolean rememberLastMode = false;
    public int maxHistory = BetterInputLogic.MAX_HISTORY;
    public Map<String, List<String>> history = new LinkedHashMap<>();

    public void normalize() {
        if (defaultAuctionPriceMode == null) {
            defaultAuctionPriceMode = BetterInputLogic.InputMode.NORMAL;
        }
        maxHistory = Math.clamp(maxHistory, 1, BetterInputLogic.MAX_HISTORY);
        var normalized = new LinkedHashMap<String, List<String>>();
        if (history != null) {
            for (var kind : BetterInputLogic.InputKind.values()) {
                List<String> raw = history.get(kind.name());
                if (raw != null && !raw.isEmpty()) {
                    var clean = BetterInputLogic.normalizeHistory(raw, maxHistory);
                    if (!clean.isEmpty()) normalized.put(kind.name(), clean);
                }
            }
        }
        history = normalized;
    }

    public List<String> historyFor(BetterInputLogic.InputKind kind) {
        if (kind == null) return List.of();
        if (history == null) history = new LinkedHashMap<>();
        return List.copyOf(history.getOrDefault(kind.name(), List.of()));
    }

    public void record(BetterInputLogic.InputKind kind, String value) {
        if (kind == null || value == null) return;
        if (history == null) history = new LinkedHashMap<>();
        var updated = BetterInputLogic.recordHistory(history.get(kind.name()), value, maxHistory);
        if (updated.isEmpty()) {
            history.remove(kind.name());
        } else {
            history.put(kind.name(), new ArrayList<>(updated));
        }
    }

    public void remove(BetterInputLogic.InputKind kind, int index) {
        if (kind == null || history == null) return;
        var current = history.get(kind.name());
        if (current == null) return;
        var updated = BetterInputLogic.removeHistory(current, index);
        if (updated.isEmpty()) {
            history.remove(kind.name());
        } else {
            history.put(kind.name(), new ArrayList<>(updated));
        }
    }

    public void clearAllHistory() {
        if (history != null) history.clear();
    }
}
