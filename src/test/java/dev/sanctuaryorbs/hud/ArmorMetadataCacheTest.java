package dev.sanctuaryorbs.hud;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ArmorMetadataCacheTest {
    private record FakeItem(String type, String lore, int dye) {
        static final FakeItem EMPTY = new FakeItem("", "", 0);

        boolean isEmpty() {
            return type.isEmpty();
        }

        boolean hasMetadata() {
            return !lore.isEmpty();
        }
    }

    private static ArmorMetadataCache<FakeItem> newCache() {
        return new ArmorMetadataCache<>(
                FakeItem.EMPTY,
                FakeItem::isEmpty,
                FakeItem::hasMetadata,
                (a, b) -> a.type().equals(b.type()),
                i -> new FakeItem(i.type(), i.lore(), i.dye()));
    }

    @Test
    void retainsRichMetadataWhenStrippedPacketOfSameTypeArrives() {
        var cache = newCache();
        var rich = new FakeItem("leather_chestplate", "MYTHIC CHESTPLATE", 0x111111);
        var stripped = new FakeItem("leather_chestplate", "", 0x222222);

        assertSame(rich, cache.resolve(1, rich));
        var resolved = cache.resolve(1, stripped);
        assertEquals("MYTHIC CHESTPLATE", resolved.lore());
        assertEquals("leather_chestplate", resolved.type());
    }

    @Test
    void updatesCacheWhenNewRichArmorIsEquipped() {
        var cache = newCache();
        var first = new FakeItem("leather_chestplate", "LEGENDARY CHESTPLATE", 0x111111);
        var second = new FakeItem("leather_chestplate", "MYTHIC CHESTPLATE", 0x333333);
        var stripped = new FakeItem("leather_chestplate", "", 0x444444);

        cache.resolve(1, first);
        assertSame(second, cache.resolve(1, second));
        assertEquals("MYTHIC CHESTPLATE", cache.resolve(1, stripped).lore());
    }

    @Test
    void clearsSlotWhenUnequipped() {
        var cache = newCache();
        var rich = new FakeItem("leather_leggings", "MYTHIC LEGGINGS", 0x111111);
        var stripped = new FakeItem("leather_leggings", "", 0x222222);

        cache.resolve(2, rich);
        assertSame(FakeItem.EMPTY, cache.resolve(2, FakeItem.EMPTY));
        assertSame(stripped, cache.resolve(2, stripped));
    }

    @Test
    void clearsSlotWhenStrippedPacketHasDifferentItemType() {
        var cache = newCache();
        var leather = new FakeItem("leather_boots", "MYTHIC BOOTS", 0x111111);
        var chainmailStripped = new FakeItem("chainmail_boots", "", 0);
        var leatherStripped = new FakeItem("leather_boots", "", 0x222222);

        cache.resolve(3, leather);
        assertSame(chainmailStripped, cache.resolve(3, chainmailStripped));
        assertSame(leatherStripped, cache.resolve(3, leatherStripped));
    }

    @Test
    void clearResetsAllSlots() {
        var cache = newCache();
        var rich = new FakeItem("leather_helmet", "MYTHIC HELMET", 0x111111);
        var stripped = new FakeItem("leather_helmet", "", 0x222222);

        cache.resolve(0, rich);
        cache.clear();
        assertSame(stripped, cache.resolve(0, stripped));
    }
}
