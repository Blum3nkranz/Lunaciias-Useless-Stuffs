package dev.sanctuaryorbs;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;
class FontSettingsTest {
    @Test void chineseIncludesSupplementaryHanAndPunctuation(){for(int cp:new int[]{'汉','國','，','。',0x20000})assertEquals(1,FontSettings.script(cp));}
    @Test void englishIncludesLatinAndNumbers(){for(int cp:new int[]{'A','z','é','1','!'})assertEquals(2,FontSettings.script(cp));}
    @Test void symbolsEmojiPrivateUseAndOtherScriptsRemainFallback(){for(int cp:new int[]{'♥','✎',0xE000,0x1F600,'Ж','א',0x0301})assertEquals(0,FontSettings.script(cp));}
    @Test void oldConfigsInheritAndChoicesPersist(@TempDir Path dir)throws Exception{
        Path p=dir.resolve("lus.json");Files.writeString(p,"{}");var c=OrbConfig.load(p);assertEquals("",c.fonts.chinese);assertEquals("",c.fonts.latin);
        c.fonts.chinese="config/lus/fonts/中文.ttf";c.fonts.latin="Segoe UI";c.save(p);var loaded=OrbConfig.load(p);assertEquals(c.fonts.chinese,loaded.fonts.chinese);assertEquals(c.fonts.latin,loaded.fonts.latin);
        Files.writeString(p,"{\"fonts\":null}");assertNotNull(OrbConfig.load(p).fonts);
    }
}
