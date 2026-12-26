package dev.sanctuaryorbs.itemlist;

import java.util.*;

/**
 * Pure 50-entry navigation history stack for Recipe / Usage viewer screens.
 * Adapted from NotEnoughUpdates RecipeHistory (LGPL-3.0-or-later).
 */
public final class RecipeHistory<T> {
    public static final int MAX_SIZE = 50;
    private final ArrayList<T> entries = new ArrayList<>();
    private int index = -1;

    public void push(T entry) {
        if (entry == null) return;
        if (index >= 0 && index < entries.size() - 1) {
            entries.subList(index + 1, entries.size()).clear();
        }
        entries.add(entry);
        if (entries.size() > MAX_SIZE) {
            entries.removeFirst();
        }
        index = entries.size() - 1;
    }

    public boolean canGoBack() {
        return index > 0;
    }

    public boolean canGoForward() {
        return index >= 0 && index < entries.size() - 1;
    }

    public T back() {
        if (!canGoBack()) return null;
        return entries.get(--index);
    }

    public T forward() {
        if (!canGoForward()) return null;
        return entries.get(++index);
    }

    public T current() {
        return index >= 0 && index < entries.size() ? entries.get(index) : null;
    }

    public int size() {
        return entries.size();
    }

    public void clear() {
        entries.clear();
        index = -1;
    }
}
