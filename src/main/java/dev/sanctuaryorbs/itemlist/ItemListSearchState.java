package dev.sanctuaryorbs.itemlist;

/**
 * Pure state machine for Item List's embedded search-bar inventory highlight.
 * Starts enabled by default (highlighting activates whenever the query is non-blank),
 * while still supporting explicit [S] / double-click toggle and optional inactivity pause.
 */
public final class ItemListSearchState {
    public static final long DEFAULT_TIMEOUT_MS = 120_000L;

    private boolean enabled = true;
    private boolean timedOut = false;
    private long lastActivityMs = 0L;

    public boolean isEnabled() {
        return enabled;
    }

    public boolean isEffectivelyOn(String query, boolean autoTurnOff, long nowMs) {
        if (!enabled) return false;
        if (query == null || query.isBlank()) {
            timedOut = false;
            return true;
        }
        if (autoTurnOff && lastActivityMs > 0L && nowMs - lastActivityMs > DEFAULT_TIMEOUT_MS) {
            timedOut = true;
            return false;
        }
        return !timedOut;
    }

    public boolean isHighlightActive(String query, boolean autoTurnOff, long nowMs) {
        return query != null && !query.isBlank() && isEffectivelyOn(query, autoTurnOff, nowMs);
    }

    public void onQueryChanged(String query, long nowMs) {
        timedOut = false;
        lastActivityMs = (query != null && !query.isBlank()) ? nowMs : 0L;
    }

    public void onSearchBarInteracted(String query, long nowMs) {
        if (enabled && query != null && !query.isBlank()) {
            timedOut = false;
            lastActivityMs = nowMs;
        }
    }

    public boolean toggle(String query, boolean autoTurnOff, long nowMs) {
        boolean currentlyOn = isEffectivelyOn(query, autoTurnOff, nowMs);
        if (currentlyOn) {
            enabled = false;
            timedOut = false;
        } else {
            enabled = true;
            timedOut = false;
            lastActivityMs = (query != null && !query.isBlank()) ? nowMs : 0L;
        }
        return enabled;
    }

    public void activate(long nowMs) {
        enabled = true;
        timedOut = false;
        lastActivityMs = nowMs;
    }

    public void reset() {
        enabled = true;
        timedOut = false;
        lastActivityMs = 0L;
    }
}
