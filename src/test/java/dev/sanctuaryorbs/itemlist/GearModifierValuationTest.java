package dev.sanctuaryorbs.itemlist;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GearModifierValuationTest {
    @Test
    void detectsGearAndExcludesCommodities() {
        assertTrue(GearModifierValuation.isGear(true, 64, List.of(), "NECRON_HELMET", null));
        assertTrue(GearModifierValuation.isGear(false, 1, List.of(), "ASPECT_OF_THE_VOID", null));
        assertTrue(
                GearModifierValuation.isGear(
                        false, 64, List.of("MYTHIC DUNGEON SWORD"), "HYPERION", null));
        assertTrue(
                GearModifierValuation.isGear(
                        false, 64, List.of("LEGENDARY NECKLACE"), "MOLTEN_NECKLACE", null));
        assertFalse(
                GearModifierValuation.isGear(
                        false, 64, List.of("RARE", "Mining Material"), "ENCHANTED_DIAMOND", null));
        assertFalse(
                GearModifierValuation.isGear(false, 64, List.of("UNCOMMON"), "WOLF_TOOTH", null));
    }

    @Test
    void sumsHyperionModifiersAndFormatsShiftBreakdown() {
        var lbin =
                Map.<String, Long>of(
                        "HYPERION", 800_000_000L,
                        "FIRST_MASTER_STAR", 15_000_000L,
                        "SECOND_MASTER_STAR", 25_000_000L,
                        "SHADOW_WARP_SCROLL", 220_000_000L,
                        "IMPLOSION_SCROLL", 230_000_000L,
                        "WITHER_SHIELD_SCROLL", 210_000_000L);
        var bz =
                Map.ofEntries(
                        Map.entry("RECOMBOBULATOR_3000", bz(8_000_000)),
                        Map.entry("HOT_POTATO_BOOK", bz(60_000)),
                        Map.entry("FUMING_POTATO_BOOK", bz(1_000_000)),
                        Map.entry("WITHER_BLOOD", bz(2_000_000)),
                        Map.entry("PERFECT_JASPER_GEM", bz(20_000_000)),
                        Map.entry("PERFECT_SAPPHIRE_GEM", bz(15_000_000)),
                        Map.entry("ULTIMATE_CHIMERA;1", bz(100_000_000)),
                        Map.entry("SHARPNESS;7", bz(50_000_000)),
                        Map.entry("THE_ART_OF_WAR", bz(25_000_000)),
                        Map.entry("ETHERWARP_MERGER", bz(10_000_000)),
                        Map.entry("ETHERWARP_CONDUIT", bz(20_000_000)));
        var prices = new MarketPrices(lbin, Map.of(), bz, 1L, 1L);

        var mods =
                new GearModifierValuation.ParsedModifiers(
                        "HYPERION",
                        true,
                        1,
                        15,
                        Map.of("CHIMERA", 5, "SHARPNESS", 7),
                        "withered",
                        List.of("PERFECT_JASPER_GEM", "PERFECT_SAPPHIRE_GEM"),
                        List.of("SHADOW_WARP_SCROLL", "IMPLOSION_SCROLL", "WITHER_SHIELD_SCROLL"),
                        7,
                        1,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        true,
                        false,
                        "",
                        "",
                        "",
                        List.of(),
                        List.of(),
                        Map.of(),
                        "");

        var result = GearModifierValuation.evaluate(mods, "HYPERION", null, prices);
        double expectedMods =
                8_000_000 // Recomb
                        + 10 * 60_000
                        + 5 * 1_000_000 // 10 HPB + 5 Fuming
                        + 2_000_000 // Withered
                        + 20_000_000
                        + 15_000_000 // Gems
                        + 220_000_000
                        + 230_000_000
                        + 210_000_000 // Scrolls
                        + 16 * 100_000_000L
                        + 50_000_000 // Chimera V (16x I) + Sharpness VII
                        + 15_000_000
                        + 25_000_000 // 2 Master Stars
                        + 25_000_000 // Art of War
                        + 30_000_000; // Etherwarp

        assertEquals(800_000_000.0, result.baseValue(), 1e-6);
        assertEquals(expectedMods, result.modifiersTotal(), 1e-6);
        assertEquals(800_000_000.0 + expectedMods, result.totalValue(), 1e-6);

        var normalZh = GearModifierValuation.formatLines(result, false, true, false);
        assertTrue(
                normalZh.stream().anyMatch(l -> l.contains("词条总价:") && l.contains("[SHIFT 详情]")));
        assertTrue(normalZh.stream().anyMatch(l -> l.contains("装备总价:")));
        assertFalse(normalZh.stream().anyMatch(l -> l.contains("SHIFT show x64")));

        var shiftZh = GearModifierValuation.formatLines(result, true, true, false);
        assertTrue(shiftZh.stream().anyMatch(l -> l.contains("• Enchantments (2):")));
        assertTrue(shiftZh.stream().anyMatch(l -> l.contains("• Scrolls (3):")));

        var compact = GearModifierValuation.formatLines(result, false, true, true);
        assertEquals(1, compact.size());
        assertTrue(compact.getFirst().contains("词条总价:") && compact.getFirst().contains("总估值:"));
    }

    @Test
    void pricesStackingEnchantsAsTierOneAndEfficiencyAboveFiveAsSilex() {
        var bz =
                Map.of(
                        "COMPACT;1", bz(5_000_000),
                        "EFFICIENCY;5", bz(10_000),
                        "SIL_EX", bz(3_000_000));
        var prices = new MarketPrices(Map.of(), Map.of(), bz, 0L, 1L);
        var mods =
                new GearModifierValuation.ParsedModifiers(
                        "DIVAN_DRILL",
                        true,
                        0,
                        0,
                        Map.of("COMPACT", 10, "EFFICIENCY", 10),
                        "",
                        List.of(),
                        List.of(),
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        false,
                        false,
                        "",
                        "",
                        "",
                        List.of(),
                        List.of(),
                        Map.of(),
                        "");

        var result = GearModifierValuation.evaluate(mods, "DIVAN_DRILL", null, prices);
        assertEquals(5_000_000 + 10_000 + 5 * 3_000_000, result.modifiersTotal(), 1e-6);
    }

    private static MarketPrices.BazaarEntry bz(double price) {
        return new MarketPrices.BazaarEntry(price, price * 0.9, price, price * 0.9, 100, 100);
    }
}
