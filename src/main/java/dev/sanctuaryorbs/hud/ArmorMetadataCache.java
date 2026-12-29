package dev.sanctuaryorbs.hud;

import java.util.Arrays;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/**
 * Pure 4-slot armor cache retaining full item metadata (lore/rarity) when server equipment packets
 * temporarily replace worn armor with stripped visual stacks.
 */
public final class ArmorMetadataCache<T> {
    public static final int SLOT_COUNT = 4;

    private final T empty;
    private final Predicate<T> isEmpty;
    private final Predicate<T> hasMetadata;
    private final BiPredicate<T, T> sameItemType;
    private final UnaryOperator<T> copy;
    private final T[] cached;
    private final T[] lastLive;

    @SuppressWarnings("unchecked")
    public ArmorMetadataCache(
            T empty,
            Predicate<T> isEmpty,
            Predicate<T> hasMetadata,
            BiPredicate<T, T> sameItemType,
            UnaryOperator<T> copy) {
        this.empty = empty;
        this.isEmpty = isEmpty;
        this.hasMetadata = hasMetadata;
        this.sameItemType = sameItemType;
        this.copy = copy;
        this.cached = (T[]) new Object[SLOT_COUNT];
        this.lastLive = (T[]) new Object[SLOT_COUNT];
        clear();
    }

    public void observe(int slot, T live) {
        if (slot < 0 || slot >= SLOT_COUNT) return;
        if (live == null || isEmpty.test(live)) {
            cached[slot] = empty;
            lastLive[slot] = empty;
            return;
        }
        if (hasMetadata.test(live)) {
            if (live != lastLive[slot]) {
                cached[slot] = copy.apply(live);
                lastLive[slot] = live;
            }
            return;
        }
        T prev = cached[slot];
        if (!isEmpty.test(prev) && !sameItemType.test(prev, live)) {
            cached[slot] = empty;
            lastLive[slot] = empty;
        }
    }

    public T resolve(int slot, T live) {
        observe(slot, live);
        if (live == null || isEmpty.test(live)) return empty;
        if (hasMetadata.test(live)) return live;
        if (slot >= 0 && slot < SLOT_COUNT) {
            T prev = cached[slot];
            if (!isEmpty.test(prev) && sameItemType.test(prev, live)) {
                return prev;
            }
        }
        return live;
    }

    public void clear() {
        Arrays.fill(cached, empty);
        Arrays.fill(lastLive, empty);
    }
}
