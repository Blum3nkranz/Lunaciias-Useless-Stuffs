package dev.sanctuaryorbs.ui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;
import dev.sanctuaryorbs.core.OrbConfig;

class ScreenTweaksTest {
    @TempDir Path temp;

    @Test
    void cursorIsRestoredOnceInsideTheConfiguredWindow() {
        var c = new CursorMemory();
        c.save(120, 75, 550, 370, 1_000_000);
        assertEquals(new CursorMemory.Position(120, 75), c.take(550, 370, 150_999_999, 150));
        assertNull(c.take(550, 370, 150_999_999, 150));
    }

    @Test
    void cursorExpiresAtBoundary() {
        var c = new CursorMemory();
        c.save(120, 75, 550, 370, 1_000_000);
        assertNull(c.take(550, 370, 151_000_000, 150));
    }

    @Test
    void unlimitedTimeStillRequiresSameWindowGeometry() {
        var c = new CursorMemory();
        c.save(120, 75, 550, 370, 1);
        assertNotNull(c.take(550, 370, Long.MAX_VALUE / 2, 0));
        c.save(120, 75, 550, 370, 1);
        assertNull(c.take(551, 370, 2, 0));
        assertNull(c.take(550, 370, 3, 0));
    }

    @Test
    void disconnectOrDisableClearsPendingPosition() {
        var c = new CursorMemory();
        c.save(120, 75, 550, 370, 1);
        c.clear();
        assertNull(c.take(550, 370, 2, 0));
    }

    @Test
    void oldConfigurationKeepsNewFeaturesOff() throws Exception {
        var p = temp.resolve("config.json");
        Files.writeString(p, "{}");
        var c = OrbConfig.load(p).screens;
        assertFalse(c.preventClosingScreens);
        assertFalse(c.dontResetCursor);
        assertFalse(c.serverListButton);
        assertFalse(c.serverPreview);
        assertFalse(c.keepServerScroll);
        assertEquals(150, c.cursorResetMillis);
        Files.writeString(p, "{\"screens\":null}");
        assertNotNull(OrbConfig.load(p).screens);
    }

    @Test
    void settingsSurviveReloadAndTimeoutIsClamped() {
        var p = temp.resolve("config.json");
        var c = new OrbConfig();
        var s = c.screens;
        s.preventClosingScreens =
                s.dontResetCursor =
                        s.serverListButton = s.serverPreview = s.keepServerScroll = true;
        s.cursorResetMillis = 9999;
        c.save(p);
        var loaded = OrbConfig.load(p).screens;
        assertTrue(
                loaded.preventClosingScreens
                        && loaded.dontResetCursor
                        && loaded.serverListButton
                        && loaded.serverPreview
                        && loaded.keepServerScroll);
        assertEquals(5000, loaded.cursorResetMillis);
        s.cursorResetMillis = -2;
        c.save(p);
        assertEquals(0, OrbConfig.load(p).screens.cursorResetMillis);
    }

    @Test
    void allScreenFeaturesAreSearchableInBothLanguages() {
        var c = new OrbConfig();
        assertTrue(
                SettingsSearch.find(c, "鼠标").stream()
                        .anyMatch(e ->
                                e.section().equals("screens") && e.key().equals("screens.cursor")));
        assertTrue(
                SettingsSearch.find(c, "server preview").stream()
                        .anyMatch(e ->
                                e.section().equals("screens")
                                        && e.key().equals("screens.server_preview")));
        assertEquals(7, SettingsSearch.find(c, "界面优化").size());
        assertEquals(7, SettingsSearch.find(c, "Optimizations").size());
    }

    @Test
    void screenProtectionKeepsCloseGuardWithoutRejectingServerOpenScreen() throws Exception {
        try (var in = ScreenTweaksTest.class.getResourceAsStream("/lus.mixins.json")) {
            assertNotNull(in);
            String json = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            assertTrue(json.contains("\"ServerCloseScreenMixin\""));
            assertFalse(json.contains("\"ClientPacketHandlerMixin\""));
        }
        assertFalse(ScreenProtection.eligible(null));
        assertFalse(ScreenProtection.protects(null));
    }
}
