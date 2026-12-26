// Identity priority adapted from Starred AutoClicker 0.0.2 (246a76d), BSD-3-Clause.
// Copyright (c) 2026, Starred. LUS: typed identities and independent persisted lists.
package dev.sanctuaryorbs.automation;

import java.util.*;

public final class AutoClickerConfig {
    public boolean enabled, toggleMode, gui, term, disableRend = true;
    public int minCps = 8, maxCps = 12, termCps = 5;
    public boolean whitelistEnabled;
    public List<ItemEntry> whitelist = new ArrayList<>();

    public record ItemEntry(String kind, String value, String name) {
        public boolean sameItem(ItemEntry other) {
            return other != null
                    && Objects.equals(kind, other.kind)
                    && Objects.equals(value, other.value);
        }

        public String label() {
            return name == null || name.isBlank() ? value : name;
        }

        boolean valid() {
            return Set.of("uuid", "id", "name").contains(kind == null ? "" : kind)
                    && value != null
                    && !value.isBlank();
        }
    }

    /** Reference identity priority, with typed keys to avoid UUID/ID/name collisions. */
    public static ItemEntry identity(String uuid, String id, String name) {
        if (uuid != null && !uuid.isBlank())
            return new ItemEntry("uuid", uuid.strip().toLowerCase(Locale.ROOT), name);
        if (id != null && !id.isBlank()) return new ItemEntry("id", id.strip(), name);
        return name == null || name.isBlank()
                ? null
                : new ItemEntry("name", name.strip(), name.strip());
    }

    public boolean permitsItem(ItemEntry held) {
        return !whitelistEnabled
                || held != null && whitelist.stream().anyMatch(e -> e.sameItem(held));
    }

    public boolean requested(boolean held, boolean termActive, ItemEntry item) {
        return requested(held, termActive) && permitsItem(item);
    }

    public boolean addItem(ItemEntry item) {
        if (item == null || !item.valid() || whitelist.stream().anyMatch(e -> e.sameItem(item)))
            return false;
        whitelist.add(item);
        return true;
    }

    public String modeKey() {
        return toggleMode ? "clicker.mode.continuous" : "clicker.mode.hold";
    }

    public boolean requested(boolean held, boolean termActive) {
        return enabled && (toggleMode || held || termActive);
    }

    public void normalize() {
        minCps = Math.clamp(minCps, 1, 20);
        maxCps = Math.clamp(maxCps, minCps, 20);
        termCps = Math.clamp(termCps, 5, 10);
        if (whitelist == null) whitelist = new ArrayList<>();
        else whitelist.removeIf(e -> e == null || !e.valid());
    }
}
