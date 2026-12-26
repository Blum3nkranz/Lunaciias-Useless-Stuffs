package dev.sanctuaryorbs.core;

import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Avoids MC 26.3 SDL3 SDL_OpenURL deadlocks on Windows (especially on non-STA IO threads or file://
 * URIs containing spaces/CJK characters) by spawning explorer.exe / rundll32 as an external
 * process.
 */
public final class WindowsUriOpener {
    private static final Logger LOG = LoggerFactory.getLogger("lus-uri");

    private WindowsUriOpener() {}

    static boolean isWindows() {
        String os = System.getProperty("os.name", "");
        return os.toLowerCase(Locale.ROOT).contains("win");
    }

    static List<String> buildCommand(URI uri) {
        if (uri == null || uri.getScheme() == null) return List.of();
        String scheme = uri.getScheme().toLowerCase(Locale.ROOT);
        if ("file".equals(scheme)) {
            try {
                Path path = Path.of(uri).toAbsolutePath().normalize();
                return List.of("explorer.exe", path.toString());
            } catch (IllegalArgumentException e) {
                return List.of();
            }
        }
        if ("http".equals(scheme) || "https".equals(scheme)) {
            return List.of("rundll32", "url.dll,FileProtocolHandler", uri.toString());
        }
        return List.of();
    }

    public static boolean tryOpen(URI uri) {
        if (!isWindows()) return false;
        List<String> cmd = buildCommand(uri);
        if (cmd.isEmpty()) return false;
        CompletableFuture.runAsync(() -> {
            try {
                new ProcessBuilder(cmd).start();
            } catch (Exception e) {
                LOG.warn("Failed to open URI {} via {}", uri, cmd.getFirst(), e);
            }
        });
        return true;
    }
}
