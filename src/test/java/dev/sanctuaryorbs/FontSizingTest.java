package dev.sanctuaryorbs;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class FontSizingTest {
    @AfterEach void reset(){FontSizing.activate(1,1);}
    @Test void oldConfigurationAndSavingSizes(@TempDir Path dir)throws Exception{
        var path=dir.resolve("settings.json");Files.writeString(path,"{\"fonts\":{\"chinese\":\"宋体\",\"latin\":\"Consolas\"}}");
        var c=OrbConfig.load(path);assertEquals(1,c.fonts.chineseScale);assertEquals(1,c.fonts.latinScale);
        c.fonts.chineseScale=1.51;c.fonts.latinScale=.73;c.save(path);var next=OrbConfig.load(path);
        assertEquals(1.51,next.fonts.chineseScale);assertEquals(.73,next.fonts.latinScale);assertEquals("宋体",next.fonts.chinese);
        c.fonts.chineseScale=1;c.fonts.latinScale=1;c.save(path);next=OrbConfig.load(path);
        assertEquals(1,next.fonts.chineseScale);assertEquals(1,next.fonts.latinScale);assertEquals("Consolas",next.fonts.latin);
    }
    @Test void scaleRangeAndPercentPrecision(){
        assertEquals(.5,FontSettings.normalizeScale(-1));assertEquals(2,FontSettings.normalizeScale(9));
        assertEquals(1,FontSettings.normalizeScale(Double.NaN));assertEquals(1,FontSettings.normalizeScale(Double.POSITIVE_INFINITY));
        assertEquals(1.51,FontSettings.normalizeScale(1.514));assertEquals(1.52,FontSettings.normalizeScale(1.516));
    }
    @Test void graphemesRetainMarksAndDoNotScaleEmojiOrOtherScripts(){
        String s="中e\u0301A1️⃣♥😀Жא\u05b0\uD840\uDC00";char[] text=s.toCharArray();
        var runs=FontSizing.runs(text,0,text.length,2,.5f);var sizes=new float[text.length];
        for(var run:runs)Arrays.fill(sizes,run.start(),run.limit(),run.scale());
        for(int i=0;i<text.length;i++)assertEquals(i==0||i>=text.length-2?2:i>=1&&i<=3?.5:1,sizes[i],.00001,"UTF-16 offset "+i);
    }
    @Test void deviceRoundingPreservesExactRequestedScale(){
        for(int base:new int[]{8,16,24,48})for(int percent=50;percent<=200;percent++){
            float size=percent/100f;
            assertEquals(base*size,FontSizing.deviceSize(base,size)*FontSizing.rasterCorrection(base,size),.00002);
        }
    }
    @Test void lineHeightHasOriginalMinimumAndTracksLargestScript(){
        FontSizing.activate(.5,.75);assertEquals(9,FontSizing.height(9));assertEquals(20,FontSizing.height(20));
        FontSizing.activate(1.5,2);assertEquals(18,FontSizing.height(9));assertEquals(29,FontSizing.height(20));assertEquals(14,FontSizing.baseline());
        assertEquals(1.5,FontSizing.scale('中'));assertEquals(2,FontSizing.scale('8'));assertEquals(1,FontSizing.scale('♥'));
    }
    @Test void englishAttributeNamesAndChineseAliasesRemainSearchable(){
        var c=new OrbConfig();
        for(var pair:List.of(new String[]{"life","Health","血量"},new String[]{"shield","Shield","护盾"},new String[]{"defense","Defense","防御"},
                new String[]{"reduction","Damage Reduction","减伤率"},new String[]{"mana","Mana","魔力"},new String[]{"overflow","Overflow Mana","溢出魔力"},
                new String[]{"vitality","Vitality","Vitality"},new String[]{"level","Level","等级"})){
            String key="hud.text."+pair[0];assertTrue(UiStrings.text(UiLanguage.ZH_CN,"zh_cn",key).contains(pair[1]));
            for(String query:List.of(pair[1],pair[2]))assertTrue(SettingsSearch.find(c,query).stream().anyMatch(e->e.key().equals(key)),query);
        }
        assertTrue(UiStrings.text(UiLanguage.ZH_CN,"zh_cn","hud.experience").contains("Experience"));
        assertEquals("显示 Overflow Mana",UiStrings.text(UiLanguage.ZH_CN,"zh_cn","hud.overflow"));
        for(String key:List.of("ui.fonts.chinese_size","ui.fonts.latin_size"))assertTrue(SettingsSearch.find(c,"字号").stream().anyMatch(e->e.key().equals(key)));
        assertEquals("恢复字号为 100%",UiStrings.text(UiLanguage.ZH_CN,"zh_cn","ui.fonts.reset_sizes"));
    }
}
