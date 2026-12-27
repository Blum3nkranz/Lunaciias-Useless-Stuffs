package dev.sanctuaryorbs.core;

import java.net.http.HttpClient;
import java.time.Duration;
import net.fabricmc.loader.api.FabricLoader;

/** Shared HTTP clients and mod version / User-Agent helpers. */
public final class ModHttp {
    private static final HttpClient CLIENT =
            HttpClient.newBuilder()
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .connectTimeout(Duration.ofSeconds(15))
                    .build();
    private static final HttpClient NO_REDIRECT_CLIENT =
            HttpClient.newBuilder()
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .connectTimeout(Duration.ofSeconds(5))
                    .build();
    private static final String MOD_VERSION = resolveModVersion();

    private ModHttp() {}

    public static HttpClient client() {
        return CLIENT;
    }

    public static HttpClient noRedirectClient() {
        return NO_REDIRECT_CLIENT;
    }

    public static String modVersion() {
        return MOD_VERSION;
    }

    public static String userAgent(String product) {
        return product + "/" + MOD_VERSION;
    }

    private static String resolveModVersion() {
        try {
            var opt = FabricLoader.getInstance().getModContainer("sanctuary_orbs");
            if (opt.isPresent()) {
                return opt.get().getMetadata().getVersion().getFriendlyString();
            }
        } catch (Throwable ignored) {
            // Unit tests run without a FabricLoader runtime.
        }
        return "1.0.9";
    }
}
