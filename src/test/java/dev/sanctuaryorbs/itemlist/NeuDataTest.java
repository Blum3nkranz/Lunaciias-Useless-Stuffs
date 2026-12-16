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
    @Test void readsFourRealRepositoryRecipeShapesAndIndexesUsages()throws Exception {
        Path file=temp.resolve("fixture.zip");
        try(var zip=new ZipOutputStream(Files.newOutputStream(file))){
            write(zip,"items/TEST.json","""
                {"internalname":"TEST","recipe":{"A1":"DIAMOND:16","B2":"STRING:2"},"count":3,
                 "recipes":[{"type":"forge","inputs":["DIAMOND:2"],"count":2,"overrideOutputId":"REFINED","duration":28800},
                 {"type":"npc_shop","cost":["SKYBLOCK_COIN:8.5","STRING:2"],"result":"BONE:1"},
                 {"type":"katgrade","input":"SHEEP;2","output":"SHEEP;3","coins":25000,"time":900,"items":["ENCHANTED_MUTTON:16"]}]}
                """);
            write(zip,"constants/parents.json","{\"SHEEP;2\":[\"SHEEP;3\"]}");write(zip,"constants/petnums.json","{}");write(zip,"itemsOverlay/4903/TEST.snbt","{id:\"minecraft:diamond\",count:1}");
        }
        var data=NeuData.readZip(file);assertEquals(1,data.items.size());assertEquals(4,data.recipes.size());
        assertEquals(9,data.recipes.getFirst().inputs().size());assertEquals("DIAMOND",data.recipes.getFirst().inputs().getFirst().id());assertEquals(16,data.recipes.getFirst().inputs().getFirst().amount());assertEquals(3,data.recipes.getFirst().output().amount());
        assertEquals(2,data.usagesByInput.get("DIAMOND").size());assertEquals(1,data.recipesByOutput.get("SHEEP;3").size());assertEquals(900,data.recipesByOutput.get("SHEEP;3").getFirst().seconds());
        assertEquals("TEST",data.recipesByOutput.get("BONE").getFirst().representative());assertEquals(8.5,data.recipesByOutput.get("BONE").getFirst().inputs().getFirst().amount());assertTrue(data.overlays.containsKey("TEST"));
    }
    @Test void ingredientVariantsAndCountsStayDistinct(){assertEquals(new NeuData.Ingredient("SHARPNESS;7",2),NeuData.Ingredient.of("SHARPNESS;7:2"));assertEquals(new NeuData.Ingredient("SHEEP;4",1),NeuData.Ingredient.of("SHEEP;4"));assertEquals(new NeuData.Ingredient("",0),NeuData.Ingredient.of(""));}
    @Test void unsupportedTypesDoNotInventRecipes(){var json=JsonParser.parseString("{\"recipes\":[{\"type\":\"mob\",\"drops\":[\"DIAMOND:1\"]}]}").getAsJsonObject();assertTrue(NeuData.parseRecipes("MOB",json).isEmpty());}
    @Test void corruptOrEmptyArchivesCannotReplaceLastCache()throws Exception {Path file=temp.resolve("bad.zip");try(var zip=new ZipOutputStream(Files.newOutputStream(file))){write(zip,"items/BAD.json","broken");}assertThrows(java.io.IOException.class,()->NeuData.readZip(file));}
    @Test void readsExistingPublicCacheWithoutNetworkOrModifyingFiles()throws Exception {
        Files.createDirectories(temp.resolve("items"));Files.createDirectories(temp.resolve("constants"));
        Path item=temp.resolve("items/TEST.json");String json="{\"internalname\":\"TEST\",\"recipe\":{\"A1\":\"DIAMOND:2\"}}";Files.writeString(item,json);
        Files.writeString(temp.resolve("constants/petnums.json"),"{}");
        var data=NeuData.readDirectory(temp);assertEquals(1,data.items.size());assertEquals(1,data.recipes.size());assertEquals(json,Files.readString(item));
    }
    @Test void negativeAndNanCountsUseFallback(){var object=new JsonObject();object.addProperty("count",-1);assertEquals(1,NeuData.number(object,"count",1));object.addProperty("count","NaN");assertEquals(1,NeuData.number(object,"count",1));}
    @Test void attributeNamesUseKnownCatalogueNamesWithoutInventingIds(){assertEquals("Hideonring",NeuData.shardName("§9Hideonring Shard"));assertEquals("Hideonring",NeuData.shardName("BUY Hideonring Shard"));assertEquals("Unknown",NeuData.shardName("Unknown"));}
    private static void write(ZipOutputStream zip,String name,String text)throws Exception {zip.putNextEntry(new ZipEntry("NEU-fixture/"+name));zip.write(text.getBytes(StandardCharsets.UTF_8));zip.closeEntry();}
}
