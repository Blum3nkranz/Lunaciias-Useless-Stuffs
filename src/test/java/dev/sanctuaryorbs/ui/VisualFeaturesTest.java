package dev.sanctuaryorbs.ui;

import java.nio.file.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import net.minecraft.network.chat.Component;
import dev.sanctuaryorbs.core.BuildEdition;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.core.SkyblockContext;
import dev.sanctuaryorbs.hud.ScoreboardConfig;
import dev.sanctuaryorbs.hud.ScoreboardDisplay;

class VisualFeaturesTest {
    @TempDir Path temp;

    @Test
    void dateAndServerIdAreIndependent() {
        var c = new ScoreboardConfig();
        var row = Component.literal("10/15/26 m127DA");
        assertSame(row, ScoreboardDisplay.transform(row, true, false, c));
        c.hideDate = true;
        assertEquals("m127DA", ScoreboardDisplay.transform(row, true, false, c).getString());
        c.hideServerId = true;
        assertNull(ScoreboardDisplay.transform(row, true, false, c));
        c.hideDate = false;
        assertEquals("10/15/26", ScoreboardDisplay.transform(row, true, false, c).getString());
        assertEquals("10/15/26", ScoreboardDisplay.transform(row, false, false, c).getString());
        assertEquals(
                "10/15/26",
                ScoreboardDisplay.transform(
                                Component.literal("§710/15/26 §8mini13F"), true, false, c)
                        .getString());
    }

    @Test
    void footerIsReplacedByPositionAndOtherRowsKeepComponents() {
        var c = new ScoreboardConfig();
        c.replaceIp = true;
        c.serverIp = "Lunaciia";
        var ip = Component.literal("www.hypixel.net");
        assertEquals("Lunaciia", ScoreboardDisplay.transform(ip, false, true, c).getString());
        assertSame(ip, ScoreboardDisplay.transform(ip, false, false, c));
        var purse = Component.literal("Purse: 1,224,919");
        assertSame(purse, ScoreboardDisplay.transform(purse, false, false, c));
        var season = Component.literal("Late Spring 27th");
        c.hideDate = c.hideServerId = true;
        assertSame(season, ScoreboardDisplay.transform(season, true, false, c));
        c.serverIp = "";
        assertNull(ScoreboardDisplay.transform(ip, false, true, c));
    }

    @Test
    void protocolDecorationAndBlankRowsDoNotPreventMatching() {
        var c = new ScoreboardConfig();
        c.hideDate = true;
        var date = Component.literal("§710/15/26§r\u200b\u00a0§8m127DA\ue001");
        assertEquals("m127DA", ScoreboardDisplay.transform(date, false, false, c).getString());
        c.hideDate = false;
        c.hideServerId = true;
        assertEquals("10/15/26", ScoreboardDisplay.transform(date, false, false, c).getString());
        c.hideDate = true;
        assertNull(ScoreboardDisplay.transform(date, false, false, c));
        c.replaceIp = true;
        c.serverIp = "江中缘 - mcjzy.net";
        assertEquals(
                c.serverIp,
                ScoreboardDisplay.transform(
                                Component.literal("§ewww.hypi\u200bxel.net\ue002"), false, true, c)
                        .getString());
        var other = Component.literal("examplehypixel.net/claim");
        assertSame(other, ScoreboardDisplay.transform(other, true, false, c));
    }

    private static java.util.List<net.minecraft.network.chat.Style> styles(Component text) {
        var result = new java.util.ArrayList<net.minecraft.network.chat.Style>();
        text.getVisualOrderText()
                .accept((i, style, cp) -> {
                    result.add(style);
                    return true;
                });
        return result;
    }

    @Test
    void titleOverridesAllServerColorsAndFormatting() {
        var c = new ScoreboardConfig();
        c.replaceTitle = true;
        c.customTitle = "LUS";
        var yellow = Component.literal("§e§lSKY§fBLOCK");
        var red = Component.literal("§c§lSKYBLOCK");
        assertTrue(SkyblockContext.hasSkyblockSidebar(true, yellow.getString()));
        assertEquals("LUS", ScoreboardDisplay.title(yellow, c).getString());
        assertEquals(
                styles(ScoreboardDisplay.title(yellow, c)),
                styles(ScoreboardDisplay.title(red, c)));
        assertEquals(
                0xffffff, styles(ScoreboardDisplay.title(red, c)).getFirst().getColor().getValue());
        assertFalse(styles(ScoreboardDisplay.title(red, c)).getFirst().isBold());
        c.customTitle = "&a&lLUS &fTest";
        var custom = ScoreboardDisplay.title(red, c);
        assertEquals("LUS Test", custom.getString());
        assertEquals(0x55ff55, styles(custom).getFirst().getColor().getValue());
        assertTrue(styles(custom).getFirst().isBold());
        assertEquals(0xffffff, styles(custom).getLast().getColor().getValue());
        assertFalse(styles(custom).getLast().isBold());
        assertEquals("§e§lSKY§fBLOCK", yellow.getString());
        c.replaceTitle = false;
        assertSame(yellow, ScoreboardDisplay.title(yellow, c));
    }

    @Test
    void userCodesAreParsedToComponentsAndResetToLocalDefaults() {
        var text =
                ScoreboardDisplay.formatted(
                        "&cR§bB&lL&rN &z?", net.minecraft.ChatFormatting.YELLOW);
        assertEquals("RBLN &z?", text.getString());
        var style = styles(text);
        assertEquals(0xff5555, style.get(0).getColor().getValue());
        assertEquals(0x55ffff, style.get(1).getColor().getValue());
        assertTrue(style.get(2).isBold());
        assertFalse(style.get(3).isBold());
        assertEquals(0xffff55, style.get(3).getColor().getValue());
    }

    @Test
    void lastContentRowIsOverwrittenRegardlessOfAddressEncodingOrScoreColumn() {
        var c = new ScoreboardConfig();
        c.enabled = c.replaceIp = true;
        c.serverIp = "&dNew &fIP";
        var keep =
                new ScoreboardDisplay.Row(
                        Component.literal("Visit hypixel.net"), Component.literal("5"));
        var blank =
                new ScoreboardDisplay.Row(Component.literal("§r\u200b\ue002"), Component.empty());
        for (var footer :
                java.util.List.of(
                        new ScoreboardDisplay.Row(
                                Component.literal("ＷＷＷ．ＨＹＰＩＸＥＬ．ＮＥＴ"), Component.empty()),
                        new ScoreboardDisplay.Row(
                                Component.literal("play.example.org"), Component.empty()),
                        new ScoreboardDisplay.Row(
                                Component.empty(), Component.literal("www.hypixel.net")))) {
            var input = java.util.List.of(keep, footer, blank);
            var output = ScoreboardDisplay.transformRows(input, c);
            assertSame(keep.name(), output.getFirst().name());
            assertSame(keep.score(), output.getFirst().score());
            assertEquals("New IP", output.get(1).name().getString());
            assertEquals("", output.get(1).score().getString());
            assertEquals(0xff55ff, styles(output.get(1).name()).getFirst().getColor().getValue());
            assertSame(blank.name(), output.getLast().name());
            c.enabled = false;
            assertSame(input, ScoreboardDisplay.transformRows(input, c));
            c.enabled = true;
        }
        c.serverIp = "";
        assertEquals(
                2,
                ScoreboardDisplay.transformRows(
                                java.util.List.of(
                                        keep,
                                        new ScoreboardDisplay.Row(
                                                Component.literal("footer"), Component.empty()),
                                        blank),
                                c)
                        .size());
    }

    @Test
    void gradientsMatchReferenceAndPreserveLegacyFormatting() {
        String code = "&l<gradient:#23B3CA:#1EA6D9:#0F8BE0>江中缘</gradient>&r!";
        var text = ScoreboardDisplay.formatted(code, net.minecraft.ChatFormatting.WHITE);
        var style = styles(text);
        assertEquals("江中缘!", text.getString());
        assertEquals(0x23b3ca, style.get(0).getColor().getValue());
        assertEquals(0x1ea6d9, style.get(1).getColor().getValue());
        assertEquals(0x0f8be0, style.get(2).getColor().getValue());
        assertTrue(style.get(0).isBold());
        assertTrue(style.get(2).isBold());
        assertFalse(style.get(3).isBold());
        assertEquals(0xffffff, style.get(3).getColor().getValue());
        var linear =
                styles(
                        ScoreboardDisplay.formatted(
                                "<gradient:#000000:#ffffff>ABC</gradient>",
                                net.minecraft.ChatFormatting.WHITE));
        assertEquals(0x808080, linear.get(1).getColor().getValue());
    }

    @Test
    void gradientsHandleGraphemesEmptySpansAndIncompleteInput() {
        var combining =
                styles(
                        ScoreboardDisplay.formatted(
                                "<gradient:#ff0000:#0000ff>e\u0301Z</gradient>",
                                net.minecraft.ChatFormatting.WHITE));
        assertEquals(combining.get(0).getColor(), combining.get(1).getColor());
        assertEquals(0x0000ff, combining.get(2).getColor().getValue());
        var emoji =
                ScoreboardDisplay.formatted(
                        "<gradient:#ff0000:#0000ff>😀Z</gradient>",
                        net.minecraft.ChatFormatting.WHITE);
        assertEquals("😀Z", emoji.getString());
        assertEquals(
                "",
                ScoreboardDisplay.formatted(
                                "<gradient:#ff0000:#0000ff></gradient>",
                                net.minecraft.ChatFormatting.WHITE)
                        .getString());
        assertEquals(
                0xff0000,
                styles(
                                ScoreboardDisplay.formatted(
                                        "<gradient:#ff0000:#0000ff>A</gradient>",
                                        net.minecraft.ChatFormatting.WHITE))
                        .getFirst()
                        .getColor()
                        .getValue());
        String incomplete = "<gradient:#ff0000:#0000ff>typing";
        assertEquals(
                incomplete,
                ScoreboardDisplay.formatted(incomplete, net.minecraft.ChatFormatting.WHITE)
                        .getString());
        var adjacent =
                ScoreboardDisplay.formatted(
                        "<gradient:#ff0000:#0000ff>A</gradient>"
                            + " <gradient:#00ff00:#ffffff>B</gradient>",
                        net.minecraft.ChatFormatting.WHITE);
        assertEquals("A B", adjacent.getString());
        assertEquals(0x00ff00, styles(adjacent).getLast().getColor().getValue());
    }

    @Test
    void longerGradientSettingsSurviveSaving() throws Exception {
        var config = new OrbConfig();
        String text = "<gradient:#23B3CA:#1EA6D9:#0F8BE0>" + "江中缘服务器".repeat(12) + "</gradient>";
        config.scoreboard.customTitle = config.scoreboard.serverIp = text;
        var file = temp.resolve("gradient.json");
        config.save(file);
        var loaded = OrbConfig.load(file);
        assertEquals(text, loaded.scoreboard.customTitle);
        assertEquals(text, loaded.scoreboard.serverIp);
    }

    @Test
    void newModulesDefaultOffAndSurviveConfigRoundTrip() throws Exception {
        var file = temp.resolve("c.json");
        Files.writeString(file, "{}");
        var c = OrbConfig.load(file);
        assertFalse(c.scoreboard.enabled);
        assertFalse(c.motionBlur.enabled);
        assertEquals(50, c.motionBlur.strength);
        c.scoreboard.enabled =
                c.scoreboard.hideDate = c.scoreboard.hideServerId = c.scoreboard.replaceIp = true;
        c.scoreboard.serverIp = "LUS";
        c.scoreboard.replaceTitle = true;
        c.scoreboard.customTitle = "测试标题";
        c.motionBlur.enabled = true;
        c.motionBlur.strength = 90;
        c.save(file);
        var loaded = OrbConfig.load(file);
        assertTrue(
                loaded.scoreboard.enabled
                        && loaded.scoreboard.hideDate
                        && loaded.scoreboard.hideServerId
                        && loaded.scoreboard.replaceIp);
        assertEquals("LUS", loaded.scoreboard.serverIp);
        assertTrue(loaded.scoreboard.replaceTitle);
        assertEquals("测试标题", loaded.scoreboard.customTitle);
        assertTrue(loaded.motionBlur.enabled);
        assertEquals(.9f, loaded.motionBlur.factor());
        Files.writeString(file, "{\"scoreboard\":null,\"motionBlur\":{\"strength\":300}}");
        loaded = OrbConfig.load(file);
        assertNotNull(loaded.scoreboard);
        assertEquals(99, loaded.motionBlur.strength);
    }

    @Test
    void settingsSearchBothLanguagesInBothEditions() {
        var c = new OrbConfig();
        assertTrue(BuildEdition.feature("scoreboard") && BuildEdition.feature("motionblur"));
        for (String term : new String[] {"计分板", "scoreboard", "服务器 id"})
            assertTrue(
                    SettingsSearch.find(c, term).stream()
                            .anyMatch(e -> e.section().equals("scoreboard")));
        for (String term : new String[] {"动态模糊", "motion blur"})
            assertTrue(
                    SettingsSearch.find(c, term).stream()
                            .anyMatch(e -> e.section().equals("motionblur")));
    }
}
