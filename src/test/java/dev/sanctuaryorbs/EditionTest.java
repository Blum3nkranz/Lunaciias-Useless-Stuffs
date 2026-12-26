package dev.sanctuaryorbs;

import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class EditionTest {
    @TempDir Path dir;
    @Test void removedImplementationsAreNotOnTheLegitClasspath() {
        for(String name:List.of("ManualLeap","LeapConfig","LeapState","AutoCloseChest","CloseChestConfig","HollowsScanner","HollowsPatterns","HollowsScan","GrottoPaneCounter","HollowsSummaryHud","MineshaftRoute","AutoFishing","FishingCycle","AutoClicker","AutoExperiments","SuperpairsHandler","SequenceExperiment","ExperimentRewards"))
            assertEquals(BuildEdition.CHEAT,getClass().getResource("/dev/sanctuaryorbs/"+name+".class")!=null,name);
    }
    @Test void oldConfigCannotEnableRemovedFeaturesOrBypassDepth() throws Exception {
        Path p=dir.resolve("old.json");
        Files.writeString(p,"""
            {"orbScale":0.9,"esp":{"enabled":true,"depthCheck":false,"rules":[{"name":"Keep me","nameContains":"Zombie"}]},
             "leap":{"enabled":true},"hollows":{"enabled":true},
             "fishing":{"enabled":true,"autoFish":true,"jump":true,"move":true,"rotate":true,"bigAlerts":false},
             "corpses":{"enabled":true}}
            """);
        var c=OrbConfig.load(p);
        assertEquals(!BuildEdition.CHEAT,c.esp.depthCheck);
        assertEquals(.9,c.orbScale);assertEquals("Keep me",c.esp.rules.getFirst().name);
        assertTrue(c.fishing.hotspots);assertTrue(c.corpses.enabled);
        c.esp.depthCheck=false;
        assertEquals(!BuildEdition.CHEAT,BuildEdition.espDepth(c.esp.depthCheck));
        c.save(p);var json=com.google.gson.JsonParser.parseString(Files.readString(p)).getAsJsonObject();
        assertEquals(BuildEdition.CHEAT,json.has("leap"));assertEquals(BuildEdition.CHEAT,json.has("hollows"));
        for(String field:List.of("autoFish","jump","move","rotate","lotusKeepJump","reelDelayMs","recastDelayMs"))
            assertEquals(BuildEdition.CHEAT,json.getAsJsonObject("fishing").has(field),field);
    }
    @Test void searchAndNotificationSettingsRespectEdition() {
        var c=new OrbConfig();
        for(String id:List.of("leap","hollows")){
            assertEquals(BuildEdition.CHEAT,BuildEdition.feature(id));
            assertEquals(BuildEdition.CHEAT,NotificationConfig.MODULES.contains(id));
            assertEquals(BuildEdition.CHEAT,SettingsSearch.entries(c).stream().anyMatch(e->e.section().equals(id)));
        }
        for(String key:List.of("esp.through_walls","fishing.auto","fishing.jump","fishing.move","fishing.rotate","fishing.lotus_jump","fishing.reel_delay","fishing.recast_delay"))
            assertEquals(BuildEdition.CHEAT,SettingsSearch.entries(c).stream().anyMatch(e->e.key().equals(key)),key);
        for(String query:List.of("尸体","corpse","HOTSPOT","ESP","血条"))
            assertFalse(SettingsSearch.find(c,query).isEmpty(),query);
        if(!BuildEdition.CHEAT)for(String query:List.of("自动钓鱼","Quick Leap","Crystal Hollows","穿墙"))assertTrue(SettingsSearch.find(c,query).isEmpty(),query);
    }
    @Test void editionMetadataAndMixinListMatchCompiledCode() throws Exception {
        try(var in=getClass().getResourceAsStream("/fabric.mod.json")){
            var json=com.google.gson.JsonParser.parseString(new String(in.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            assertTrue(json.get("name").getAsString().endsWith("("+BuildEdition.NAME+")"));
            assertEquals(BuildEdition.NAME.toLowerCase(Locale.ROOT),json.getAsJsonObject("custom").get("lusEdition").getAsString());
        }
        try(var in=getClass().getResourceAsStream("/lus.mixins.json")){
            var mixins=com.google.gson.JsonParser.parseString(new String(in.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("client");
            for(var entry:mixins)assertNotNull(getClass().getResource("/dev/sanctuaryorbs/mixin/"+entry.getAsString()+".class"));
            for(String name:List.of("HollowsPacketMixin","LeapScreenMixin","CloseChestPacketMixin"))
                assertEquals(BuildEdition.CHEAT,mixins.asList().stream().anyMatch(e->e.getAsString().equals(name)));
        }
    }
}
