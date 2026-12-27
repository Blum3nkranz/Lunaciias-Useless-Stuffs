package dev.sanctuaryorbs.itemlist;

import java.net.http.HttpClient;
import java.time.Duration;
import net.fabricmc.loader.api.FabricLoader;

/** Shared HTTP client and dynamic User-Agent for Item List and Market Price requests. */
public final class ItemListHttp {
    private static final HttpClient CLIENT =
            HttpClient.newBuilder()
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .connectTimeout(Duration.ofSeconds(15))
                    .build();
    private static final String USER_AGENT = resolveUserAgent();

    private ItemListHttp() {}

    public static HttpClient client() {
        return CLIENT;
    }

    public static String userAgent() {
        return USER_AGENT;
    }

    private static String resolveUserAgent() {
        try {
            var opt = FabricLoader.getInstance().getModContainer("sanctuary_orbs");
            if (opt.isPresent()) {
                return "LUS-ItemList/" + opt.get().getMetadata().getVersion().getFriendlyString();
            }
        } catch (Throwable ignored) {
            // Unit tests run without a FabricLoader runtime.
        }
        return "LUS-ItemList/1.0.6";
    }
}
