package dev.sanctuaryorbs.itemlist;

import dev.sanctuaryorbs.core.ModHttp;
import java.net.http.HttpClient;

/** Shared HTTP client and dynamic User-Agent for Item List and Market Price requests. */
public final class ItemListHttp {
    private static final String USER_AGENT = ModHttp.userAgent("LUS-ItemList");

    private ItemListHttp() {}

    public static HttpClient client() {
        return ModHttp.client();
    }

    public static String userAgent() {
        return USER_AGENT;
    }
}
