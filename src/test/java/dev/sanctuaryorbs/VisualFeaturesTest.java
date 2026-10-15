package dev.sanctuaryorbs;
import java.nio.file.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import net.minecraft.network.chat.Component;
class VisualFeaturesTest {
    @TempDir Path temp;
    @Test void dateAndServerIdAreIndependent(){
        var c=new ScoreboardConfig();var row=Component.literal("10/15/26 m127DA");
        assertSame(row,ScoreboardDisplay.transform(row,true,false,c));
        c.hideDate=true;assertEquals("m127DA",ScoreboardDisplay.transform(row,true,false,c).getString());
        c.hideServerId=true;assertNull(ScoreboardDisplay.transform(row,true,false,c));
        c.hideDate=false;assertEquals("10/15/26",ScoreboardDisplay.transform(row,true,false,c).getString());
        assertSame(row,ScoreboardDisplay.transform(row,false,false,c));
        assertEquals("10/15/26",ScoreboardDisplay.transform(Component.literal("§710/15/26 §8mini13F"),true,false,c).getString());
    }
    @Test void onlyAddressFooterIsReplacedAndOtherRowsKeepComponents(){
        var c=new ScoreboardConfig();c.replaceIp=true;c.serverIp="Lunaciia";
        var ip=Component.literal("www.hypixel.net");assertEquals("Lunaciia",ScoreboardDisplay.transform(ip,false,true,c).getString());
        assertSame(ip,ScoreboardDisplay.transform(ip,false,false,c));
        var purse=Component.literal("Purse: 1,224,919");assertSame(purse,ScoreboardDisplay.transform(purse,false,true,c));
        var season=Component.literal("Late Spring 27th");c.hideDate=c.hideServerId=true;assertSame(season,ScoreboardDisplay.transform(season,true,false,c));
        c.serverIp="";assertNull(ScoreboardDisplay.transform(ip,false,true,c));
    }
    @Test void newModulesDefaultOffAndSurviveConfigRoundTrip()throws Exception{
        var file=temp.resolve("c.json");Files.writeString(file,"{}");var c=OrbConfig.load(file);
        assertFalse(c.scoreboard.enabled);assertFalse(c.motionBlur.enabled);assertEquals(50,c.motionBlur.strength);
        c.scoreboard.enabled=c.scoreboard.hideDate=c.scoreboard.hideServerId=c.scoreboard.replaceIp=true;c.scoreboard.serverIp="LUS";
        c.motionBlur.enabled=true;c.motionBlur.strength=90;c.save(file);var loaded=OrbConfig.load(file);
        assertTrue(loaded.scoreboard.enabled&&loaded.scoreboard.hideDate&&loaded.scoreboard.hideServerId&&loaded.scoreboard.replaceIp);
        assertEquals("LUS",loaded.scoreboard.serverIp);assertTrue(loaded.motionBlur.enabled);assertEquals(.9f,loaded.motionBlur.factor());
        Files.writeString(file,"{\"scoreboard\":null,\"motionBlur\":{\"strength\":300}}");loaded=OrbConfig.load(file);assertNotNull(loaded.scoreboard);assertEquals(99,loaded.motionBlur.strength);
    }
    @Test void settingsSearchBothLanguagesInBothEditions(){
        var c=new OrbConfig();assertTrue(BuildEdition.feature("scoreboard")&&BuildEdition.feature("motionblur"));
        for(String term:new String[]{"计分板","scoreboard","服务器 id"})assertTrue(SettingsSearch.find(c,term).stream().anyMatch(e->e.section().equals("scoreboard")));
        for(String term:new String[]{"动态模糊","motion blur"})assertTrue(SettingsSearch.find(c,term).stream().anyMatch(e->e.section().equals("motionblur")));
    }
}
