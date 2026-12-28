package dev.sanctuaryorbs.itemlist;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class NeuSearchAndFilterTest {
    @TempDir Path temp;

    private NeuData buildFixture() throws Exception {
        Path file = temp.resolve("catalog.zip");
        try (var zip = new ZipOutputStream(Files.newOutputStream(file))) {
            write(
                    zip,
                    "items/ASPECT_OF_THE_DRAGONS.json",
                    """
                    {"internalname":"ASPECT_OF_THE_DRAGONS","displayname":"§6Aspect of the Dragons",
                     "lore":["§7Damage: §c+225","§6§lLEGENDARY SWORD"]}
                    """);
            write(
                    zip,
                    "items/HYPERION.json",
                    """
                    {"internalname":"HYPERION","displayname":"§dHyperion",
                     "lore":["§7Ability: Wither Impact","§6§lLEGENDARY DUNGEON SWORD"]}
                    """);
            write(
                    zip,
                    "items/NECRON_BOOTS.json",
                    """
                    {"internalname":"NECRON_BOOTS","displayname":"§6Necron's Boots",
                     "lore":["§6§lLEGENDARY DUNGEON BOOTS"]}
                    """);
            write(
                    zip,
                    "items/NECRON_HELMET.json",
                    """
                    {"internalname":"NECRON_HELMET","displayname":"§6Necron's Helmet",
                     "lore":["§6§lLEGENDARY DUNGEON HELMET"]}
                    """);
            write(
                    zip,
                    "items/NECRON_CHESTPLATE.json",
                    """
                    {"internalname":"NECRON_CHESTPLATE","displayname":"§6Necron's Chestplate",
                     "lore":["§6§lLEGENDARY DUNGEON CHESTPLATE"]}
                    """);
            write(
                    zip,
                    "items/NECRON_LEGGINGS.json",
                    """
                    {"internalname":"NECRON_LEGGINGS","displayname":"§6Necron's Leggings",
                     "lore":["§6§lLEGENDARY DUNGEON LEGGINGS"]}
                    """);
            write(
                    zip,
                    "items/GOLDEN_DRAGON;4.json",
                    """
                    {"internalname":"GOLDEN_DRAGON;4","displayname":"§7[Lvl {LVL}] §6Golden Dragon",
                     "lore":["§8Combat Pet","§6§lLEGENDARY"]}
                    """);
            write(
                    zip,
                    "items/GOLDEN_DRAGON;3.json",
                    """
                    {"internalname":"GOLDEN_DRAGON;3","displayname":"§7[Lvl {LVL}] §5Golden Dragon",
                     "lore":["§8Combat Pet","§5§lEPIC"]}
                    """);
            write(
                    zip,
                    "items/ZOMBIE_RING.json",
                    """
                    {"internalname":"ZOMBIE_RING","displayname":"§aZombie Ring",
                     "lore":["§a§lUNCOMMON ACCESSORY"]}
                    """);
            write(
                    zip,
                    "items/ZOMBIE_TALISMAN.json",
                    """
                    {"internalname":"ZOMBIE_TALISMAN","displayname":"§fZombie Talisman",
                     "lore":["§f§lCOMMON ACCESSORY"]}
                    """);
            write(
                    zip,
                    "items/GRAVEYARD_ZOMBIE_MONSTER.json",
                    """
                    {"internalname":"GRAVEYARD_ZOMBIE_MONSTER","displayname":"§aGraveyard Zombie §7(Monster)",
                     "lore":["§7Undead mob"]}
                    """);
            write(
                    zip,
                    "items/STONE.json",
                    """
                    {"internalname":"STONE","displayname":"§fStone","vanilla":true,
                     "lore":["§f§lCOMMON"]}
                    """);
            write(
                    zip,
                    "items/ATTRIBUTE_SHARD_CHARMED;1.json",
                    """
                    {"internalname":"ATTRIBUTE_SHARD_CHARMED;1","displayname":"§6Naga Shard",
                     "lore":["§6§lLEGENDARY WATER SHARD §8(ID L11)"]}
                    """);
            write(
                    zip,
                    "items/SHARD_OF_THE_SHREDDED.json",
                    """
                    {"internalname":"SHARD_OF_THE_SHREDDED","displayname":"§6Shard of the Shredded",
                     "lore":["§6§lLEGENDARY"]}
                    """);
            write(
                    zip,
                    "items/PRISMARINE_SHARD.json",
                    """
                    {"internalname":"PRISMARINE_SHARD","displayname":"§fPrismarine Shard",
                     "lore":["§f§lCOMMON"]}
                    """);
            write(
                    zip,
                    "constants/parents.json",
                    "{\"ZOMBIE_TALISMAN\":[\"ZOMBIE_RING\"],\"GOLDEN_DRAGON;4\":[\"GOLDEN_DRAGON;3\"]}");
            write(zip, "constants/petnums.json", "{}");
        }
        return NeuData.readZip(file);
    }

    @Test
    void searchSupportsAcronymsFieldPrefixesAndBooleanOps() throws Exception {
        var data = buildFixture();
        var index = NeuSearchIndex.build(data);

        // Acronym search: aotd -> Aspect of the Dragons
        assertTrue(index.search("aotd").contains("ASPECT_OF_THE_DRAGONS"));

        // Prefix & consecutive words
        assertTrue(index.search("aspect of").contains("ASPECT_OF_THE_DRAGONS"));
        assertFalse(index.search("dragons aspect").contains("ASPECT_OF_THE_DRAGONS"));

        // Field prefixes
        assertEquals(Set.of("HYPERION"), index.search("title:hyper"));
        assertEquals(Set.of("HYPERION"), index.search("desc:wither impact"));
        assertTrue(
                index.search("id:NECRON_")
                        .containsAll(
                                List.of(
                                        "NECRON_HELMET",
                                        "NECRON_CHESTPLATE",
                                        "NECRON_LEGGINGS",
                                        "NECRON_BOOTS")));

        // AND / OR / NOT (both & | and && ||)
        assertEquals(Set.of("HYPERION"), index.search("sword & !dragon"));
        assertEquals(Set.of("HYPERION", "STONE"), index.search("id:HYPERION || id:STONE"));

        // Single-item matcher matches same rules for Inventory Search Highlight
        assertTrue(
                NeuSearchIndex.matchesItem(
                        "§6Aspect of the Dragons", "Damage +225", "ASPECT_OF_THE_DRAGONS", "aotd"));
        assertTrue(
                NeuSearchIndex.matchesItem(
                        "§dHyperion",
                        "Ability: Wither Impact",
                        "HYPERION",
                        "desc:wither & !dragon"));
        assertTrue(
                NeuSearchIndex.matchesItem(
                        "§6Necron's Boots", "", "NECRON_BOOTS", "id:NECRON_BOOTS"));
        assertFalse(NeuSearchIndex.matchesItem("§fStone", "COMMON", "STONE", "id:HYPERION"));
    }

    @Test
    void filtersCategoriesVanillaAndMonstersCorrectly() throws Exception {
        var data = buildFixture();
        var index = NeuSearchIndex.build(data);

        var allDefault =
                NeuCatalogFilter.compute(
                        data,
                        index,
                        "",
                        new NeuCatalogFilter.Options(
                                NeuCatalogFilter.SortMode.ALPHABETICAL,
                                true,
                                false,
                                false,
                                NeuCatalogFilter.FilterMode.ALL,
                                false,
                                false,
                                false,
                                Set.of()),
                        MarketPrices.EMPTY);
        assertFalse(allDefault.visibleIds().contains("STONE"));
        assertFalse(allDefault.visibleIds().contains("GRAVEYARD_ZOMBIE_MONSTER"));

        var mobs =
                NeuCatalogFilter.compute(
                        data,
                        index,
                        "",
                        new NeuCatalogFilter.Options(
                                NeuCatalogFilter.SortMode.ALPHABETICAL,
                                true,
                                false,
                                false,
                                NeuCatalogFilter.FilterMode.MOB,
                                true,
                                false,
                                false,
                                Set.of()),
                        MarketPrices.EMPTY);
        assertEquals(List.of("GRAVEYARD_ZOMBIE_MONSTER"), mobs.visibleIds());

        var pets =
                NeuCatalogFilter.compute(
                        data,
                        index,
                        "",
                        new NeuCatalogFilter.Options(
                                NeuCatalogFilter.SortMode.ALPHABETICAL,
                                true,
                                false,
                                false,
                                NeuCatalogFilter.FilterMode.PET,
                                true,
                                false,
                                false,
                                Set.of()),
                        MarketPrices.EMPTY);
        assertEquals(Set.of("GOLDEN_DRAGON;4", "GOLDEN_DRAGON;3"), Set.copyOf(pets.visibleIds()));

        var tools =
                NeuCatalogFilter.compute(
                        data,
                        index,
                        "",
                        new NeuCatalogFilter.Options(
                                NeuCatalogFilter.SortMode.ALPHABETICAL,
                                true,
                                false,
                                false,
                                NeuCatalogFilter.FilterMode.TOOL,
                                true,
                                false,
                                false,
                                Set.of()),
                        MarketPrices.EMPTY);
        assertEquals(Set.of("ASPECT_OF_THE_DRAGONS", "HYPERION"), Set.copyOf(tools.visibleIds()));

        var armor =
                NeuCatalogFilter.compute(
                        data,
                        index,
                        "",
                        new NeuCatalogFilter.Options(
                                NeuCatalogFilter.SortMode.ALPHABETICAL,
                                true,
                                false,
                                false,
                                NeuCatalogFilter.FilterMode.ARMOR,
                                true,
                                false,
                                false,
                                Set.of()),
                        MarketPrices.EMPTY);
        // Armor set grouping orders Helmet -> Chestplate -> Leggings -> Boots
        assertEquals(
                List.of("NECRON_HELMET", "NECRON_CHESTPLATE", "NECRON_LEGGINGS", "NECRON_BOOTS"),
                armor.visibleIds());

        var acc =
                NeuCatalogFilter.compute(
                        data,
                        index,
                        "",
                        new NeuCatalogFilter.Options(
                                NeuCatalogFilter.SortMode.ALPHABETICAL,
                                true,
                                false,
                                false,
                                NeuCatalogFilter.FilterMode.ACCESSORY,
                                true,
                                false,
                                true,
                                Set.of()),
                        MarketPrices.EMPTY);
        // Collapsed parent hides child from main grid and attaches it to subgroup
        assertEquals(List.of("ZOMBIE_TALISMAN"), acc.visibleIds());
        assertEquals(List.of("ZOMBIE_RING"), acc.subgroups().get("ZOMBIE_TALISMAN"));

        // Searching only child keeps child visible even when collapsing is enabled
        var onlyChild =
                NeuCatalogFilter.compute(
                        data,
                        index,
                        "title:zombie ring",
                        new NeuCatalogFilter.Options(
                                NeuCatalogFilter.SortMode.ALPHABETICAL,
                                true,
                                false,
                                false,
                                NeuCatalogFilter.FilterMode.ACCESSORY,
                                true,
                                false,
                                true,
                                Set.of()),
                        MarketPrices.EMPTY);
        assertEquals(List.of("ZOMBIE_RING"), onlyChild.visibleIds());

        var shards =
                NeuCatalogFilter.compute(
                        data,
                        index,
                        "",
                        new NeuCatalogFilter.Options(
                                NeuCatalogFilter.SortMode.ALPHABETICAL,
                                true,
                                false,
                                false,
                                NeuCatalogFilter.FilterMode.SHARD,
                                true,
                                false,
                                false,
                                Set.of()),
                        MarketPrices.EMPTY);
        assertEquals(List.of("ATTRIBUTE_SHARD_CHARMED;1"), shards.visibleIds());
    }

    @Test
    void sortsByFavouritesRarityAndMarketValue() throws Exception {
        var data = buildFixture();
        var index = NeuSearchIndex.build(data);
        var prices =
                new MarketPrices(
                        Map.of(
                                "HYPERION",
                                1_500_000_000L,
                                "ASPECT_OF_THE_DRAGONS",
                                1_000_000L,
                                "ZOMBIE_TALISMAN",
                                500L),
                        Map.of(),
                        Map.of(),
                        1L,
                        1L);

        var byValueDesc =
                NeuCatalogFilter.compute(
                        data,
                        index,
                        "",
                        new NeuCatalogFilter.Options(
                                NeuCatalogFilter.SortMode.VALUE,
                                true,
                                false,
                                false,
                                NeuCatalogFilter.FilterMode.ALL,
                                true,
                                false,
                                false,
                                Set.of("STONE")),
                        prices);
        // Favourite STONE is pinned first, then highest value HYPERION, AOTD, ZOMBIE_TALISMAN
        assertEquals("STONE", byValueDesc.visibleIds().get(0));
        assertEquals("HYPERION", byValueDesc.visibleIds().get(1));
        assertEquals("ASPECT_OF_THE_DRAGONS", byValueDesc.visibleIds().get(2));
        assertEquals("ZOMBIE_TALISMAN", byValueDesc.visibleIds().get(3));

        var byRarityDesc =
                NeuCatalogFilter.compute(
                        data,
                        index,
                        "id:GOLDEN_DRAGON",
                        new NeuCatalogFilter.Options(
                                NeuCatalogFilter.SortMode.RARITY,
                                true,
                                false,
                                false,
                                NeuCatalogFilter.FilterMode.PET,
                                true,
                                false,
                                false,
                                Set.of()),
                        prices);
        assertEquals(List.of("GOLDEN_DRAGON;4", "GOLDEN_DRAGON;3"), byRarityDesc.visibleIds());
    }

    private static void write(ZipOutputStream zip, String name, String text) throws Exception {
        zip.putNextEntry(new ZipEntry("NEU-fixture/" + name));
        zip.write(text.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
