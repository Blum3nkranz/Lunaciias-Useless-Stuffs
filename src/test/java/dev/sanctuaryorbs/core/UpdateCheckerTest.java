package dev.sanctuaryorbs.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class UpdateCheckerTest {
    @Test
    void versionParsingAndComparisonHandlePrefixesAndSuffixes() {
        assertArrayEquals(
                new int[] {0, 9, 13}, UpdateChecker.parseVersionNumbers("v0.9.13-mc26.3"));
        assertArrayEquals(
                new int[] {0, 9, 12, 1}, UpdateChecker.parseVersionNumbers("0.9.12.1-cheat+26.3"));
        assertTrue(UpdateChecker.compareVersions("0.9.13", "0.9.12") > 0);
        assertTrue(UpdateChecker.compareVersions("0.9.12.1", "0.9.12") > 0);
        assertEquals(0, UpdateChecker.compareVersions("v0.9.12-mc26.3", "0.9.12-cheat+26.3"));
        assertTrue(UpdateChecker.compareVersions("1.0.0", "0.9.99") > 0);
        assertTrue(UpdateChecker.compareVersions("0.9.11", "0.9.12") < 0);
    }

    @Test
    void findUpdateIgnoresCurrentReleaseDraftsPrereleasesAndOtherMcVersions() {
        String currentLiveJson =
                """
                [
                  {
                    "tag_name": "v0.9.12-mc26.3",
                    "name": "LUS 0.9.12 (MC 26.2 / 26.3)",
                    "draft": false,
                    "prerelease": false,
                    "html_url": "https://github.com/Blum3nkranz/Lunaciias-Useless-Stuffs/releases/tag/v0.9.12-mc26.3",
                    "body": "升级至 Minecraft 26.2 / 26.3",
                    "assets": [
                      {"name": "lunaciias-useless-stuffs-0.9.12-cheat+26.3.jar", "browser_download_url": "https://example.com/c263.jar"},
                      {"name": "lunaciias-useless-stuffs-0.9.12-legit+26.3.jar", "browser_download_url": "https://example.com/l263.jar"},
                      {"name": "lunaciias-useless-stuffs-0.9.12-cheat+26.2.jar", "browser_download_url": "https://example.com/c262.jar"},
                      {"name": "lunaciias-useless-stuffs-0.9.12-legit+26.2.jar", "browser_download_url": "https://example.com/l262.jar"}
                    ]
                  }
                ]
                """;
        assertNull(UpdateChecker.findUpdate(currentLiveJson, "0.9.12-cheat+26.3"));
        assertNull(UpdateChecker.findUpdate(currentLiveJson, "0.9.12-legit+26.2"));

        String mixedJson =
                """
                [
                  {
                    "tag_name": "v0.9.15",
                    "name": "Draft",
                    "draft": true,
                    "prerelease": false,
                    "html_url": "https://example.com/draft",
                    "assets": [{"name": "lunaciias-useless-stuffs-0.9.15-cheat+26.3.jar", "browser_download_url": "https://example.com/draft.jar"}]
                  },
                  {
                    "tag_name": "v0.9.14-beta",
                    "name": "Prerelease",
                    "draft": false,
                    "prerelease": true,
                    "html_url": "https://example.com/pre",
                    "assets": [{"name": "lunaciias-useless-stuffs-0.9.14-cheat+26.3.jar", "browser_download_url": "https://example.com/pre.jar"}]
                  },
                  {
                    "tag_name": "v0.9.14",
                    "name": "Only 26.1.2",
                    "draft": false,
                    "prerelease": false,
                    "html_url": "https://example.com/oldmc",
                    "assets": [{"name": "lunaciias-useless-stuffs-0.9.14-cheat+26.1.2.jar", "browser_download_url": "https://example.com/2612.jar"}]
                  },
                  {
                    "tag_name": "v0.9.13-mc26.3",
                    "name": "LUS 0.9.13",
                    "draft": false,
                    "prerelease": false,
                    "html_url": "https://github.com/Blum3nkranz/Lunaciias-Useless-Stuffs/releases/tag/v0.9.13-mc26.3",
                    "body": "# Changelog\\n- 新增自动更新检查推送\\n- 修复若干问题",
                    "assets": [
                      {"name": "lunaciias-useless-stuffs-0.9.13-cheat+26.3.jar", "browser_download_url": "https://example.com/0913-c263.jar"},
                      {"name": "lunaciias-useless-stuffs-0.9.13-legit+26.3.jar", "browser_download_url": "https://example.com/0913-l263.jar"},
                      {"name": "lunaciias-useless-stuffs-0.9.13-cheat+26.2.jar", "browser_download_url": "https://example.com/0913-c262.jar"},
                      {"name": "lunaciias-useless-stuffs-0.9.13-legit+26.2.jar", "browser_download_url": "https://example.com/0913-l262.jar"}
                    ]
                  }
                ]
                """;

        var cheat263 = UpdateChecker.findUpdate(mixedJson, "0.9.12-cheat+26.3");
        assertNotNull(cheat263);
        assertEquals("0.9.13", cheat263.latestVersion());
        assertEquals("https://example.com/0913-c263.jar", cheat263.directJarUrl());
        assertEquals("Changelog", cheat263.summary());

        var legit262 = UpdateChecker.findUpdate(mixedJson, "0.9.12-legit+26.2");
        assertNotNull(legit262);
        assertEquals("0.9.13", legit262.latestVersion());
        assertEquals("https://example.com/0913-l262.jar", legit262.directJarUrl());
    }

    @Test
    void configEnablesUpdateCheckByDefault() {
        assertTrue(new OrbConfig().checkUpdates);
    }

    @Test
    void findUpdateFromRedirectParsesLatestTagAndSkipsCurrent() {
        assertNull(
                UpdateChecker.findUpdateFromRedirect(
                        "https://github.com/Blum3nkranz/Lunaciias-Useless-Stuffs/releases/tag/v0.9.13-mc26.3",
                        "0.9.13-cheat+26.3"));
        var next =
                UpdateChecker.findUpdateFromRedirect(
                        "https://github.com/Blum3nkranz/Lunaciias-Useless-Stuffs/releases/tag/v0.9.14-mc26.3",
                        "0.9.13-cheat+26.3");
        assertNotNull(next);
        assertEquals("0.9.14", next.latestVersion());
        assertEquals("v0.9.14-mc26.3", next.tagName());
        assertEquals("", next.directJarUrl());
        assertNull(
                UpdateChecker.findUpdateFromRedirect(
                        "https://github.com/Blum3nkranz/Lunaciias-Useless-Stuffs/releases",
                        "0.9.13-cheat+26.3"));
    }

    @Test
    void matchesRenamedSeleneJarFromLegacyVersion() {
        String json =
                """
                [
                  {
                    "tag_name": "v1.1.0-mc26.3",
                    "name": "Selene 1.1.0 (MC 26.3)",
                    "draft": false,
                    "prerelease": false,
                    "html_url": "https://github.com/Blum3nkranz/Lunaciias-Useless-Stuffs/releases/tag/v1.1.0-mc26.3",
                    "body": "Renamed to Selene",
                    "assets": [
                      {"name": "selene-1.1.0-cheat+26.3.jar", "browser_download_url": "https://example.com/selene-1.1.0.jar"}
                    ]
                  }
                ]
                """;
        var update = UpdateChecker.findUpdate(json, "1.0.9-cheat+26.3");
        assertNotNull(update);
        assertEquals("1.1.0", update.latestVersion());
        assertEquals("https://example.com/selene-1.1.0.jar", update.directJarUrl());
    }
}
