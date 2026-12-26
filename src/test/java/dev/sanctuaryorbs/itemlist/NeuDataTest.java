package dev.sanctuaryorbs.itemlist;

import com.google.gson.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class NeuDataTest {
    @TempDir Path temp;

    @Test
    void readsAllSevenRepositoryRecipeShapesAndIndexesUsages() throws Exception {
        Path file = temp.resolve("fixture.zip");
        try (var zip = new ZipOutputStream(Files.newOutputStream(file))) {
            write(
                    zip,
                    "items/TEST.json",
                    """
                    {"internalname":"TEST","displayname":"§6Test Item","lore":["§7Desc","§6§lLEGENDARY SWORD"],
                     "recipe":{"A1":"DIAMOND:16","B2":"STRING:2"},"count":3,
                     "recipes":[
                       {"type":"forge","inputs":["DIAMOND:2"],"count":2,"overrideOutputId":"REFINED","duration":28800},
                       {"type":"npc_shop","cost":["SKYBLOCK_COIN:8.5","STRING:2"],"result":"BONE:1"},
                       {"type":"katgrade","input":"SHEEP;2","output":"SHEEP;3","coins":25000,"time":900,"items":["ENCHANTED_MUTTON:16"]},
                       {"type":"trade","cost":"EMERALD:25","result":"ANVIL:1"}
                     ]}
                    """);
            write(
                    zip,
                    "items/MINER_SC.json",
                    """
                    {"internalname":"MINER_SC","displayname":"§5Abyssal Miner","lore":["§6§lLEGENDARY SEA CREATURE"],
                     "recipes":[{"type":"drops","name":"§5Abyssal Miner","level":182,"coins":364,"fishing_xp":3185,
                       "drops":[{"id":"DYE_AQUAMARINE","chance":"0.002%"},{"id":"FINE_JADE_GEM:2","chance":"20%"}]}]}
                    """);
            write(zip, "constants/parents.json", "{\"SHEEP;2\":[\"SHEEP;3\"]}");
            write(zip, "constants/petnums.json", "{}");
            write(
                    zip,
                    "constants/essencecosts.json",
                    """
                    {"TEST":{"type":"Wither","dungeonize":100,"1":20,"2":40,"items":{"2":["SKYBLOCK_COIN:10000"]}}}
                    """);
            write(zip, "itemsOverlay/4903/TEST.snbt", "{id:\"minecraft:diamond\",count:1}");
        }
        var data = NeuData.readZip(file);
        assertEquals(2, data.items.size());
        assertEquals(7, data.recipes.size());

        // Crafting
        assertEquals(9, data.recipes.getFirst().inputs().size());
        assertEquals("DIAMOND", data.recipes.getFirst().inputs().getFirst().id());
        assertEquals(16, data.recipes.getFirst().inputs().getFirst().amount());
        assertEquals(3, data.recipes.getFirst().output().amount());

        // Forge, NPC Shop, Kat
        assertEquals(2, data.usagesByInput.get("DIAMOND").size());
        assertEquals(1, data.recipesByOutput.get("SHEEP;3").size());
        assertEquals(900, data.recipesByOutput.get("SHEEP;3").getFirst().seconds());
        assertEquals("TEST", data.recipesByOutput.get("BONE").getFirst().representative());
        assertEquals(8.5, data.recipesByOutput.get("BONE").getFirst().inputs().getFirst().amount());

        // Trade
        assertEquals(1, data.recipesByOutput.get("ANVIL").size());
        assertEquals(NeuData.Kind.TRADE, data.recipesByOutput.get("ANVIL").getFirst().kind());
        assertEquals(1, data.usagesByInput.get("EMERALD").size());

        // Mob Loot
        var dyeRecipes = data.recipesByOutput.get("DYE_AQUAMARINE");
        assertEquals(1, dyeRecipes.size());
        assertEquals(NeuData.Kind.MOB_LOOT, dyeRecipes.getFirst().kind());
        assertEquals(
                "1/50,000 (0.002%)",
                dyeRecipes.getFirst().mobLoot().drops().getFirst().formattedChance());
        assertEquals(1, data.recipesByOutput.get("MINER_SC").size());

        // Essence upgrades
        var testRecipes = data.recipesByOutput.get("TEST");
        var essence =
                testRecipes.stream()
                        .filter(r -> r.kind() == NeuData.Kind.ESSENCE)
                        .findFirst()
                        .orElseThrow();
        assertEquals("Wither", essence.essence().essenceType());
        assertEquals(3, essence.essence().tiers().size());
        assertEquals("Dungeonize", essence.essence().tiers().get(0).label());
        assertEquals(100, essence.essence().tiers().get(0).essenceCost());
        assertEquals(1, data.usagesByInput.get("ESSENCE_WITHER").size());

        // Metadata & rarity
        assertEquals(4, data.items.get("TEST").rarity());
        assertTrue(data.overlays.containsKey("TEST"));
    }

    @Test
    void ingredientVariantsAndCountsStayDistinct() {
        assertEquals(
                new NeuData.Ingredient("SHARPNESS;7", 2), NeuData.Ingredient.of("SHARPNESS;7:2"));
        assertEquals(new NeuData.Ingredient("SHEEP;4", 1), NeuData.Ingredient.of("SHEEP;4"));
        assertEquals(new NeuData.Ingredient("", 0), NeuData.Ingredient.of(""));
    }

    @Test
    void unsupportedTypesDoNotInventRecipes() {
        var json =
                JsonParser.parseString(
                                "{\"recipes\":[{\"type\":\"mob\",\"drops\":[\"DIAMOND:1\"]}]}")
                        .getAsJsonObject();
        assertTrue(NeuData.parseRecipes("MOB", json).isEmpty());
    }

    @Test
    void corruptOrEmptyArchivesCannotReplaceLastCache() throws Exception {
        Path file = temp.resolve("bad.zip");
        try (var zip = new ZipOutputStream(Files.newOutputStream(file))) {
            write(zip, "items/BAD.json", "broken");
        }
        assertThrows(java.io.IOException.class, () -> NeuData.readZip(file));
    }

    @Test
    void readsExistingPublicCacheWithoutNetworkOrModifyingFiles() throws Exception {
        Files.createDirectories(temp.resolve("items"));
        Files.createDirectories(temp.resolve("constants"));
        Path item = temp.resolve("items/TEST.json");
        String json = "{\"internalname\":\"TEST\",\"recipe\":{\"A1\":\"DIAMOND:2\"}}";
        Files.writeString(item, json);
        Files.writeString(temp.resolve("constants/petnums.json"), "{}");
        var data = NeuData.readDirectory(temp);
        assertEquals(1, data.items.size());
        assertEquals(1, data.recipes.size());
        assertEquals(json, Files.readString(item));
    }

    @Test
    void negativeAndNanCountsUseFallback() {
        var object = new JsonObject();
        object.addProperty("count", -1);
        assertEquals(1, NeuData.number(object, "count", 1));
        object.addProperty("count", "NaN");
        assertEquals(1, NeuData.number(object, "count", 1));
    }

    @Test
    void attributeNamesUseKnownCatalogueNamesWithoutInventingIds() {
        assertEquals("Hideonring", NeuData.shardName("§9Hideonring Shard"));
        assertEquals("Hideonring", NeuData.shardName("BUY Hideonring Shard"));
        assertEquals("Hideonring", NeuData.shardName("Hideonring x12"));
        assertEquals("Hideonring", NeuData.shardName("Hideonring (x12)"));
        assertEquals("Hideonring", NeuData.shardName("SELL Hideonring (12)"));
        assertEquals("Unknown", NeuData.shardName("Unknown"));

        assertEquals("SHARD_HIDEONRING", NeuData.fallbackShardBazaarId("§9Hideonring Shard"));
        assertEquals("SHARD_SEA_EMPEROR", NeuData.fallbackShardBazaarId("Loch Emperor Shard"));
        assertEquals(
                "SHARD_ENDSTONE_PROTECTOR",
                NeuData.fallbackShardBazaarId("End Stone Protector Shard"));
        assertEquals("SHARD_PACKRAT_SKULL", NeuData.fallbackShardBazaarId("Packrat Shard"));
        assertEquals("", NeuData.fallbackShardBazaarId("   "));
    }

    @Test
    void loadsAttributeShardsConstantAndResolvesShardIdentities() throws Exception {
        String shardsJson =
                """
                {"attributes":[
                  {"bazaarName":"SHARD_GROVE","displayName":"Grove","internalName":"ATTRIBUTE_SHARD_NATURE_ELEMENTAL;1","abilityName":"Nature Elemental","shardId":"C1"},
                  {"bazaarName":"SHARD_HIDEONRING","displayName":"Hideonring","internalName":"ATTRIBUTE_SHARD_ACCESSORY_SIZE;1","abilityName":"Accessory Size","shardId":"R34"},
                  {"bazaarName":"SHARD_SEA_EMPEROR","displayName":"Loch Emperor","internalName":"ATTRIBUTE_SHARD_FISHING_EXPERIENCE;1","abilityName":"Fishing Experience","shardId":"L12"},
                  {"bazaarName":"","displayName":"Rainbug","internalName":"ATTRIBUTE_SHARD_MIRACLE_CHANCE;1","abilityName":"Miracle Chance","shardId":"L49"}
                ]}
                """;
        Path zipFile = temp.resolve("shards.zip");
        try (var zip = new ZipOutputStream(Files.newOutputStream(zipFile))) {
            write(
                    zip,
                    "items/ATTRIBUTE_SHARD_NATURE_ELEMENTAL;1.json",
                    "{\"internalname\":\"ATTRIBUTE_SHARD_NATURE_ELEMENTAL;1\",\"displayname\":\"§fGrove"
                        + " Shard\"}");
            write(
                    zip,
                    "items/ATTRIBUTE_SHARD_ACCESSORY_SIZE;1.json",
                    "{\"internalname\":\"ATTRIBUTE_SHARD_ACCESSORY_SIZE;1\",\"displayname\":\"§9Hideonring"
                        + " Shard\"}");
            write(
                    zip,
                    "items/ATTRIBUTE_SHARD_FISHING_EXPERIENCE;1.json",
                    "{\"internalname\":\"ATTRIBUTE_SHARD_FISHING_EXPERIENCE;1\",\"displayname\":\"§6Loch"
                        + " Emperor Shard\"}");
            write(
                    zip,
                    "items/ATTRIBUTE_SHARD_MIRACLE_CHANCE;1.json",
                    "{\"internalname\":\"ATTRIBUTE_SHARD_MIRACLE_CHANCE;1\",\"displayname\":\"§6Rainbug"
                        + " Shard\"}");
            write(
                    zip,
                    "items/ATTRIBUTE_SHARD_CUSTOM_UNLISTED;1.json",
                    "{\"internalname\":\"ATTRIBUTE_SHARD_CUSTOM_UNLISTED;1\",\"displayname\":\"§aCustom"
                        + " Beast Shard\"}");
            write(zip, "constants/attribute_shards.json", shardsJson);
            write(zip, "constants/petnums.json", "{}");
        }
        Path dirRoot = temp.resolve("shards-dir");
        Files.createDirectories(dirRoot.resolve("items"));
        Files.createDirectories(dirRoot.resolve("constants"));
        Files.writeString(
                dirRoot.resolve("items/ATTRIBUTE_SHARD_NATURE_ELEMENTAL;1.json"),
                "{\"internalname\":\"ATTRIBUTE_SHARD_NATURE_ELEMENTAL;1\",\"displayname\":\"§fGrove"
                    + " Shard\"}");
        Files.writeString(dirRoot.resolve("constants/attribute_shards.json"), shardsJson);
        Files.writeString(dirRoot.resolve("constants/petnums.json"), "{}");

        var zipData = NeuData.readZip(zipFile);
        var dirData = NeuData.readDirectory(dirRoot);

        // Both readZip and readDirectory load attribute_shards.json
        assertEquals(
                "SHARD_GROVE",
                zipData.shardBazaarByNeuId.get("ATTRIBUTE_SHARD_NATURE_ELEMENTAL;1"));
        assertEquals(
                "SHARD_GROVE",
                dirData.shardBazaarByNeuId.get("ATTRIBUTE_SHARD_NATURE_ELEMENTAL;1"));
        assertEquals(
                "ATTRIBUTE_SHARD_NATURE_ELEMENTAL;1",
                zipData.shardNeuIdByBazaar.get("SHARD_GROVE"));

        // Mismatched displayName vs bazaarName uses authoritative constant
        assertEquals(
                "SHARD_SEA_EMPEROR",
                zipData.shardBazaarByNeuId.get("ATTRIBUTE_SHARD_FISHING_EXPERIENCE;1"));
        assertEquals(
                "ATTRIBUTE_SHARD_FISHING_EXPERIENCE;1",
                zipData.shardNeuIdByBazaar.get("SHARD_SEA_EMPEROR"));

        // Explicitly listed shard with blank bazaarName must NOT receive a synthetic alias
        assertFalse(zipData.shardBazaarByNeuId.containsKey("ATTRIBUTE_SHARD_MIRACLE_CHANCE;1"));
        assertFalse(zipData.shardNeuIdByBazaar.containsKey("SHARD_RAINBUG"));

        // Unlisted shard item falls back to displayName normalization
        assertEquals(
                "SHARD_CUSTOM_BEAST",
                zipData.shardBazaarByNeuId.get("ATTRIBUTE_SHARD_CUSTOM_UNLISTED;1"));

        // resolveShardNeuId strategies
        assertEquals(
                "ATTRIBUTE_SHARD_ACCESSORY_SIZE;1",
                zipData.resolveShardNeuId("Unknown Title", List.of("RARE FOREST SHARD (ID R34)")));
        assertEquals(
                "ATTRIBUTE_SHARD_ACCESSORY_SIZE;1",
                zipData.resolveShardNeuId(
                        "Attribute Menu", List.of("Source: Hideonring Shard (R34)")));
        assertEquals(
                "ATTRIBUTE_SHARD_ACCESSORY_SIZE;1",
                zipData.resolveShardNeuId("§9BUY Hideonring Shard", List.of()));
        assertEquals(
                "ATTRIBUTE_SHARD_ACCESSORY_SIZE;1",
                zipData.resolveShardNeuId("Hideonring x12", List.of()));
        assertEquals(
                "ATTRIBUTE_SHARD_NATURE_ELEMENTAL;1",
                zipData.resolveShardNeuId(
                        "§6Nature Elemental III",
                        List.of("You can Syphon this shard from your Hunting Box.")));
        assertEquals("", zipData.resolveShardNeuId("Diamond", List.of("COMMON")));

        // ItemIdentity.resolveShard pure checks
        assertEquals(
                "ATTRIBUTE_SHARD_FISHING_EXPERIENCE;1",
                ItemIdentity.resolveShard(
                        "ATTRIBUTE_SHARD",
                        "fishing_experience",
                        1,
                        "Something",
                        List.of(),
                        zipData));
        assertEquals(
                "SHARD_SEA_EMPEROR",
                ItemIdentity.resolveShard(
                        "ATTRIBUTE_SHARD", "", 0, "§6Loch Emperor Shard", List.of(), null));
        assertEquals(
                "ATTRIBUTE_SHARD_ACCESSORY_SIZE;1",
                ItemIdentity.resolveShard(
                        "", "", 0, "§9Hideonring Shard", List.of("Owned: 5"), zipData));
        assertEquals(
                "ATTRIBUTE_SHARD_NATURE_ELEMENTAL;1",
                ItemIdentity.resolveShard(
                        "", "", 0, "§6Nature Elemental II", List.of("Hunting Box"), zipData));
        assertEquals(
                "SHARD_HIDEONRING",
                ItemIdentity.resolveShard("", "", 0, "§9Hideonring Shard", List.of(), null));
        assertEquals(
                "ATTRIBUTE_SHARD_FISHING_EXPERIENCE;1",
                ItemIdentity.resolveShard("SHARD_SEA_EMPEROR", "", 0, "", List.of(), zipData));
        assertEquals(
                "SHARD_SEA_EMPEROR",
                ItemIdentity.resolveShard("SHARD_SEA_EMPEROR", "", 0, "", List.of(), null));
        assertEquals(
                "",
                ItemIdentity.resolveShard(
                        "", "", 0, "Accessory Bag", List.of("Click to open!"), zipData));
    }

    @Test
    void resolvesWikiFromDirectInfoParentAndSearchFallback() throws Exception {
        Path file = temp.resolve("wiki.zip");
        try (var zip = new ZipOutputStream(Files.newOutputStream(file))) {
            write(
                    zip,
                    "items/PARENT.json",
                    "{\"internalname\":\"PARENT\",\"info\":[\"https://wiki.example.com/bad\",\"https://hypixelskyblock.minecraft.wiki/w/Parent_Item\"]}");
            write(zip, "items/CHILD.json", "{\"internalname\":\"CHILD\"}");
            write(zip, "items/NO_INFO.json", "{\"internalname\":\"NO_INFO\"}");
            write(zip, "constants/parents.json", "{\"PARENT\":[\"CHILD\"]}");
            write(zip, "constants/petnums.json", "{}");
        }
        var data = NeuData.readZip(file);
        assertEquals("PARENT", data.parentByChild.get("CHILD"));
        assertEquals(
                "https://hypixelskyblock.minecraft.wiki/w/Parent_Item",
                ItemListFeature.wikiUrl("PARENT", "Parent Item", data));
        assertEquals(
                "https://hypixelskyblock.minecraft.wiki/w/Parent_Item",
                ItemListFeature.wikiUrl("CHILD", "Child Item", data));
        assertEquals(
                "https://hypixelskyblock.minecraft.wiki/w/Special:Search?search=Golden+Dragon",
                ItemListFeature.wikiUrl("NO_INFO", "§6[Lv200] Golden Dragon", data));
        assertTrue(ItemListFeature.validWiki("https://hypixelskyblock.minecraft.wiki/w/Hyperion"));
        assertFalse(ItemListFeature.validWiki("http://hypixelskyblock.minecraft.wiki/w/Hyperion"));
        assertFalse(ItemListFeature.validWiki("https://evil.example.com/w/Hyperion"));
    }

    @Test
    void configClampsGridDimensionsAndOpacity() {
        var c = new ItemListConfig();
        c.gridColumns = 99;
        c.gridRows = -5;
        c.itemSpacing = 25;
        c.backgroundOpacity = Float.NaN;
        c.slotOpacity = 2.5f;
        c.backgroundColor = 0xff112233;
        c.normalize();
        assertEquals(20, c.gridColumns);
        assertEquals(0, c.gridRows);
        assertEquals(12, c.itemSpacing);
        assertEquals(0.78f, c.backgroundOpacity, 0.001f);
        assertEquals(1.0f, c.slotOpacity, 0.001f);
        c.backgroundOpacity = 0f;
        assertEquals(0x00112233, c.resolvedBackgroundColor());
        assertEquals(0x00abcdef, c.resolvedBorderColor(0xffabcdef));
    }

    private static void write(ZipOutputStream zip, String name, String text) throws Exception {
        zip.putNextEntry(new ZipEntry("NEU-fixture/" + name));
        zip.write(text.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
