package dev.sanctuaryorbs.itemlist;

import com.google.gson.Gson;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.ui.SettingsSearch;
import java.io.StringReader;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HypixelItemModelsTest {
    @Test
    void normalizesColonsAndLoadsBundledMappings() {
        assertEquals("ITEM-SUB_ID", HypixelItemModels.normalizeId(" ITEM:SUB_ID "));
        assertEquals("", HypixelItemModels.normalizeId("  "));
        assertEquals("", HypixelItemModels.normalizeId(null));

        var map = HypixelItemModels.loadStaticMappings();
        assertTrue(
                map.size() >= 1000,
                "Expected bundled hypixel-item-models.json to have >=1000 entries, got "
                        + map.size());
        assertEquals(
                Identifier.parse("hypixel_skyblock:item/island_relevant/dungeons/spirit_sceptre"),
                map.get("BAT_WAND"));
        assertEquals(
                Identifier.parse("hypixel_skyblock:item/abiphones/xiii/abiphone_xiii_jade"),
                map.get("ABIPHONE_XIII_PRO"));
    }

    @Test
    void scansResourceIdsExcludesEntityAndDropsAmbiguousLeaves() {
        var snap =
                HypixelItemModels.scanResourceIds(
                        List.of(
                                Identifier.parse(
                                        "hypixel_skyblock:items/item/uncategorized/aspect_of_the_dragon.json"),
                                Identifier.parse(
                                        "hypixel_skyblock:items/item/group_a/duplicate_blade.json"),
                                Identifier.parse(
                                        "hypixel_skyblock:items/item/group_b/duplicate_blade.json"),
                                Identifier.parse(
                                        "hypixel_skyblock:items/entity/golemheart_5/on.json"),
                                Identifier.parse("minecraft:items/diamond_sword.json")));

        assertEquals(4, snap.loadedModels().size());
        assertTrue(
                snap.loadedModels()
                        .contains(
                                Identifier.parse(
                                        "hypixel_skyblock:item/uncategorized/aspect_of_the_dragon")));
        assertTrue(
                snap.loadedModels()
                        .contains(Identifier.parse("hypixel_skyblock:entity/golemheart_5/on")));
        assertEquals(
                Identifier.parse("hypixel_skyblock:item/uncategorized/aspect_of_the_dragon"),
                snap.uniqueLeafModels().get("ASPECT_OF_THE_DRAGON"));
        assertNull(snap.uniqueLeafModels().get("DUPLICATE_BLADE"));
        assertNull(snap.uniqueLeafModels().get("ON"));
    }

    @Test
    void resolvesWithPrecedenceAndGuardsAgainstMissingTextures() {
        var skinModel = Identifier.parse("hypixel_skyblock:item/skins/custom_skin");
        var idModel = Identifier.parse("hypixel_skyblock:item/uncategorized/base_item");
        var leafModel = Identifier.parse("hypixel_skyblock:item/uncategorized/new_item");
        var runtimeModel = Identifier.parse("hypixel_skyblock:item/uncategorized/runtime_override");
        var vanillaOverride = Identifier.parse("minecraft:orange_dye");

        var snap =
                new HypixelItemModels.Snapshot(
                        Set.of(skinModel, idModel, leafModel, runtimeModel),
                        Map.of("NEW_ITEM", leafModel));
        var staticMap =
                Map.of(
                        "SKIN_A", skinModel,
                        "BASE_ITEM", idModel,
                        "CAKE_SOUL", vanillaOverride);
        var runtimeMap = Map.of("BASE_ITEM", runtimeModel);

        // No official pack loaded -> always null (zero purple-black missing textures).
        assertNull(
                HypixelItemModels.resolve(
                        "SKIN_A",
                        "BASE_ITEM",
                        "BASE_ITEM",
                        HypixelItemModels.Snapshot.EMPTY,
                        runtimeMap,
                        staticMap,
                        id -> true));

        // skin > skyblockId > neuId
        assertEquals(
                skinModel,
                HypixelItemModels.resolve(
                        "SKIN_A",
                        "BASE_ITEM",
                        "NEW_ITEM",
                        snap,
                        runtimeMap,
                        staticMap,
                        id -> true));

        // runtime PackDisabler map > static map
        assertEquals(
                runtimeModel,
                HypixelItemModels.resolve(
                        "", "BASE_ITEM", "BASE_ITEM", snap, runtimeMap, staticMap, id -> true));

        // dynamic unique leaf fallback when absent from static/runtime maps
        assertEquals(
                leafModel,
                HypixelItemModels.resolve(
                        "", "NEW_ITEM", "NEW_ITEM", snap, runtimeMap, staticMap, id -> true));

        // minecraft:* override allowed only when official pack loaded and vanilla item exists
        assertEquals(
                vanillaOverride,
                HypixelItemModels.resolve(
                        "",
                        "CAKE_SOUL",
                        "CAKE_SOUL",
                        snap,
                        Map.of(),
                        staticMap,
                        vanillaOverride::equals));
        assertNull(
                HypixelItemModels.resolve(
                        "", "CAKE_SOUL", "CAKE_SOUL", snap, Map.of(), staticMap, id -> false));

        // Unloaded hypixel_skyblock target falls through safely instead of returning missing model.
        var missing = Identifier.parse("hypixel_skyblock:item/missing");
        assertEquals(
                leafModel,
                HypixelItemModels.resolve(
                        "MISSING_SKIN",
                        "NEW_ITEM",
                        "NEW_ITEM",
                        snap,
                        Map.of(),
                        Map.of("MISSING_SKIN", missing),
                        id -> true));
    }

    @Test
    void parsesStaticMappingsAndValidatesConfigAndSearch() {
        var parsed =
                HypixelItemModels.parseStaticMappings(
                        new StringReader(
                                "{\"FOO:BAR\":\"hypixel_skyblock:item/foo_bar\",\"BAD\":123}"));
        assertEquals(1, parsed.size());
        assertEquals(Identifier.parse("hypixel_skyblock:item/foo_bar"), parsed.get("FOO-BAR"));

        var defaults = new ItemListConfig();
        assertTrue(defaults.officialTextures);
        assertTrue(defaults.rightClickWiki);

        // Legacy JSON missing new fields preserves initialized defaults via no-arg constructor.
        var loaded =
                new Gson()
                        .fromJson(
                                "{\"enabled\":true,\"collapseVariants\":false}",
                                ItemListConfig.class);
        assertTrue(loaded.enabled);
        assertFalse(loaded.collapseVariants);
        assertTrue(loaded.officialTextures);
        assertTrue(loaded.rightClickWiki);

        var cfg = new OrbConfig();
        for (String q : List.of("官方", "材质包", "Wiki", "右键", "official textures")) {
            assertTrue(
                    SettingsSearch.find(cfg, q).stream()
                            .anyMatch(e -> e.section().equals("itemlist")),
                    q);
        }
    }
}
