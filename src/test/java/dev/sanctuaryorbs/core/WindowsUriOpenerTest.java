package dev.sanctuaryorbs.core;

import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WindowsUriOpenerTest {
    @Test
    void buildsExplorerCommandForLocalPathsWithCjkAndSpaces() {
        Path p =
                Path.of("D:\\skb 高版本\\.minecraft\\versions\\26.3-Fabric 0.20.1\\resourcepacks")
                        .toAbsolutePath()
                        .normalize();
        URI uri = p.toUri();
        assertEquals(List.of("explorer.exe", p.toString()), WindowsUriOpener.buildCommand(uri));
    }

    @Test
    void buildsRundll32CommandForHttpAndHttpsWithQueryParams() {
        URI https =
                URI.create(
                        "https://hypixelskyblock.minecraft.wiki/w/Special:Search?search=Golden+Dragon&foo=bar");
        assertEquals(
                List.of("rundll32", "url.dll,FileProtocolHandler", https.toString()),
                WindowsUriOpener.buildCommand(https));
        URI http = URI.create("http://example.com/test");
        assertEquals(
                List.of("rundll32", "url.dll,FileProtocolHandler", http.toString()),
                WindowsUriOpener.buildCommand(http));
    }

    @Test
    void rejectsNullAndUnsupportedSchemes() {
        assertTrue(WindowsUriOpener.buildCommand(null).isEmpty());
        assertTrue(WindowsUriOpener.buildCommand(URI.create("mailto:test@example.com")).isEmpty());
        assertTrue(WindowsUriOpener.buildCommand(URI.create("relative/path")).isEmpty());
    }
}
