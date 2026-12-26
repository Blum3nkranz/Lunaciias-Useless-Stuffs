package dev.sanctuaryorbs.invbuttons;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;
import net.minecraft.world.item.ItemStack;
import org.slf4j.LoggerFactory;

/**
 * Built-in SkyBlock skull icons plus lazy background catalog fetched only when the editor opens.
 */
public final class HypixelSkullCatalog {
    public static final Map<String, String> PRESET_SKULLS = new LinkedHashMap<>();
    public static final List<HypixelItem> SKULL_ITEMS = new CopyOnWriteArrayList<>();
    private static volatile boolean loaded;
    private static final Pattern PERCENT_TAG_PATTERN = Pattern.compile("%%.*?%%");

    static {
        PRESET_SKULLS.put(
                "Personal Bank",
                "skull:e36e94f6c34a35465fce4a90f2e25976389eb9709a12273574ff70fd4daa6852");
        PRESET_SKULLS.put(
                "Skyblock Hub",
                "skull:d7cc6687423d0570d556ac53e0676cb563bbdd9717cd8269bdebed6f6d4e7bf8");
        PRESET_SKULLS.put(
                "Private Island",
                "skull:c9c8881e42915a9d29bb61a16fb26d059913204d265df5b439b3d792acd56");
        PRESET_SKULLS.put(
                "Castle", "skull:f4559d75464b2e40a518e4de8e6cf3085f0a3ca0b1b7012614c4cd96fed60378");
        PRESET_SKULLS.put(
                "Sirius Shack",
                "skull:7ab83858ebc8ee85c3e54ab13aabfcc1ef2ad446d6a900e471c3f33b78906a5b");
        PRESET_SKULLS.put(
                "Crypts", "skull:25d2f31ba162fe6272e831aed17f53213db6fa1c4cbe4fc827f3963cc98b9");
        PRESET_SKULLS.put(
                "Spiders Den",
                "skull:c754318a3376f470e481dfcd6c83a59aa690ad4b4dd7577fdad1c2ef08d8aee6");
        PRESET_SKULLS.put(
                "Top Of The Nest",
                "skull:9d7e3b19ac4f3dee9c5677c135333b9d35a7f568b63d1ef4ada4b068b5a25");
        PRESET_SKULLS.put(
                "The End", "skull:7840b87d52271d2a755dedc82877e0ed3df67dcc42ea479ec146176b02779a5");
        PRESET_SKULLS.put(
                "The End Dragons Nest",
                "skull:a1cd6d2d03f135e7c6b5d6cdae1b3a68743db4eb749faf7341e9fb347aa283b");
        PRESET_SKULLS.put(
                "The Park", "skull:a221f813dacee0fef8c59f76894dbb26415478d9ddfc44c2e708a6d3b7549b");
        PRESET_SKULLS.put(
                "The Park Jungle",
                "skull:79ca3540621c1c79c32bf42438708ff1f5f7d0af9b14a074731107edfeb691c");
        PRESET_SKULLS.put(
                "The Park Howling Cave",
                "skull:1832d53997b451635c9cf9004b0f22bb3d99ab5a093942b5b5f6bb4e4de47065");
        PRESET_SKULLS.put(
                "Gold Mines",
                "skull:73bc965d579c3c6039f0a17eb7c2e6faf538c7a5de8e60ec7a719360d0a857a9");
        PRESET_SKULLS.put(
                "Deep Caverns",
                "skull:569a1f114151b4521373f34bc14c2963a5011cdc25a6554c48c708cd96ebfc");
        PRESET_SKULLS.put(
                "The Barn", "skull:4d3a6bd98ac1833c664c4909ff8d2dc62ce887bdcf3cc5b3848651ae5af6b");
        PRESET_SKULLS.put(
                "Mushroom Desert",
                "skull:6b20b23c1aa2be0270f016b4c90d6ee6b8330a17cfef87869d6ad60b2ffbf3b5");
        PRESET_SKULLS.put(
                "Dungeon Hub",
                "skull:9b56895b9659896ad647f58599238af532d46db9c1b0389b8bbeb70999dab33d");
        PRESET_SKULLS.put(
                "Dwarven Mines",
                "skull:51539dddf9ed255ece6348193cd75012c82c93aec381f05572cecf7379711b3b");
        PRESET_SKULLS.put(
                "HOTM Heart Of The Mountain",
                "skull:86f06eaa3004aeed09b3d5b45d976de584e691c0e9cade133635de93d23b9edb");
        PRESET_SKULLS.put(
                "Bazaar Dude",
                "skull:c232e3820897429157619b0ee099fec0628f602fff12b695de54aef11d923ad7");
        PRESET_SKULLS.put(
                "Museum", "skull:438cf3f8e54afc3b3f91d20a49f324dca1486007fe545399055524c17941f4dc");
        PRESET_SKULLS.put(
                "Crystal Hollows",
                "skull:21dbe30b027acbceb612563bd877cd7ebb719ea6ed1399027dcee58bb9049d4a");
        PRESET_SKULLS.put(
                "Dwarven Forge",
                "skull:5cbd9f5ec1ed007259996491e69ff649a3106cf920227b1bb3a71ee7a89863f");
        PRESET_SKULLS.put(
                "Forgotton Skull",
                "skull:6becc645f129c8bc2faa4d8145481fab11ad2ee75749d628dcd999aa94e7");
        PRESET_SKULLS.put(
                "Crystal Nucleus",
                "skull:34d42f9c461cee1997b67bf3610c6411bf852b9e5db607bbf626527cfb42912c");
        PRESET_SKULLS.put(
                "Void Sepulture",
                "skull:eb07594e2df273921a77c101d0bfdfa1115abed5b9b2029eb496ceba9bdbb4b3");
        PRESET_SKULLS.put(
                "Crimson Isle",
                "skull:c3687e25c632bce8aa61e0d64c24e694c3eea629ea944f4cf30dcfb4fbce071");
        PRESET_SKULLS.put(
                "Trapper Den",
                "skull:6102f82148461ced1f7b62e326eb2db3a94a33cba81d4281452af4d8aeca4991");
        PRESET_SKULLS.put(
                "Arachne Sanctuary",
                "skull:35e248da2e108f09813a6b848a0fcef111300978180eda41d3d1a7a8e4dba3c3");
        PRESET_SKULLS.put(
                "Garden", "skull:f4880d2c1e7b86e87522e20882656f45bafd42f94932b2c5e0d6ecaa490cb4c");
        PRESET_SKULLS.put(
                "Winter", "skull:6dd663136cafa11806fdbca6b596afd85166b4ec02142c8d5ac8941d89ab7");
        PRESET_SKULLS.put(
                "Wizard Tower",
                "skull:838564e28aba98301dbda5fafd86d1da4e2eaeef12ea94dcf440b883e559311c");
        PRESET_SKULLS.put(
                "Dwarven Mines Base Camp",
                "skull:2461ec3bd654f62ca9a393a32629e21b4e497c877d3f3380bcf2db0e20fc0244");
    }

    public static final class HypixelItem {
        private final String name;
        private final String id;
        private final String configId;
        private ItemStack iconStack;

        public HypixelItem(String name, String id, String configId) {
            this.name = name;
            this.id = id;
            this.configId = configId;
        }

        public String name() {
            return name;
        }

        public String id() {
            return id;
        }

        public String configId() {
            return configId;
        }

        public ItemStack iconStack() {
            if (iconStack == null) iconStack = InvButtonData.getSkullStack(configId);
            return iconStack;
        }
    }

    private HypixelSkullCatalog() {}

    public static void loadAsync() {
        if (loaded) return;
        loaded = true;
        CompletableFuture.runAsync(() -> {
            try {
                HttpClient client =
                        HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
                HttpRequest req =
                        HttpRequest.newBuilder()
                                .uri(
                                        URI.create(
                                                "https://api.hypixel.net/v2/resources/skyblock/items"))
                                .timeout(Duration.ofSeconds(10))
                                .GET()
                                .build();
                HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
                if (resp.statusCode() == 200) {
                    parseItems(resp.body());
                    LoggerFactory.getLogger("sanctuary_orbs")
                            .info(
                                    "Loaded {} SkyBlock skull icons for Inventory Buttons",
                                    SKULL_ITEMS.size());
                } else {
                    LoggerFactory.getLogger("sanctuary_orbs")
                            .warn("Hypixel items API returned status {}", resp.statusCode());
                }
            } catch (Exception e) {
                LoggerFactory.getLogger("sanctuary_orbs")
                        .warn("Unable to fetch SkyBlock skull icons: {}", e.toString());
            }
        });
    }

    static void parseItems(String json) {
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            if (!root.has("items")) return;
            List<HypixelItem> parsed = new ArrayList<>();
            for (JsonElement el : root.getAsJsonArray("items")) {
                if (!el.isJsonObject()) continue;
                JsonObject obj = el.getAsJsonObject();
                String material = safeString(obj, "material", "STONE");
                if (!"SKULL_ITEM".equals(material) && !"PLAYER_HEAD".equals(material)) continue;
                if (!obj.has("skin")) continue;
                JsonElement skinEl = obj.get("skin");
                String skinBase64 = null;
                if (skinEl.isJsonPrimitive()) {
                    skinBase64 = skinEl.getAsString();
                } else if (skinEl.isJsonObject() && skinEl.getAsJsonObject().has("value")) {
                    skinBase64 = skinEl.getAsJsonObject().get("value").getAsString();
                }
                if (skinBase64 == null) continue;
                String hash = extractHash(skinBase64);
                if (hash == null || hash.isEmpty()) continue;
                String name = cleanName(safeString(obj, "name", "Unknown"));
                String id = safeString(obj, "id", "UNKNOWN_ID");
                parsed.add(new HypixelItem(name, id, "skull:" + hash));
            }
            SKULL_ITEMS.clear();
            SKULL_ITEMS.addAll(parsed);
        } catch (Exception e) {
            LoggerFactory.getLogger("sanctuary_orbs").warn("Error parsing Hypixel items JSON", e);
        }
    }

    private static String cleanName(String name) {
        if (name == null || name.isEmpty()) return "";
        String stripped =
                name.indexOf('%') >= 0 ? PERCENT_TAG_PATTERN.matcher(name).replaceAll("") : name;
        return dev.sanctuaryorbs.core.SkyblockContext.stripFormatting(stripped).trim();
    }

    private static String safeString(JsonObject obj, String key, String fallback) {
        if (obj.has(key) && obj.get(key).isJsonPrimitive()) return obj.get(key).getAsString();
        return fallback;
    }

    static String extractHash(String base64) {
        try {
            String decoded = new String(Base64.getDecoder().decode(base64), StandardCharsets.UTF_8);
            String prefix = "http://textures.minecraft.net/texture/";
            int start = decoded.indexOf(prefix);
            if (start == -1) return null;
            start += prefix.length();
            int end = decoded.indexOf('"', start);
            if (end == -1) end = decoded.length();
            return decoded.substring(start, end);
        } catch (Exception e) {
            return null;
        }
    }
}
