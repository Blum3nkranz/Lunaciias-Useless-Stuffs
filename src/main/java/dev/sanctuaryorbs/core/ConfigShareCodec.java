package dev.sanctuaryorbs.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;
import dev.sanctuaryorbs.esp.EspConfig;

/**
 * Compact raw-DEFLATE + URL-safe Base64 share codes with strict decompression caps. Shared across
 * InvButtons (LUS-IB1:), Custom ESP rules (LUS-ESP1:), and full OrbConfig (LUS-CFG1:).
 */
public final class ConfigShareCodec {
    public static final String ESP_PREFIX = "LUS-ESP1:";
    public static final String CONFIG_PREFIX = "LUS-CFG1:";
    public static final int MAX_DECOMPRESSED_BYTES = 262_144;
    private static final Gson GSON = new GsonBuilder().create();
    private static final Type ESP_RULE_LIST_TYPE =
            new TypeToken<List<EspConfig.Rule>>() {}.getType();

    private ConfigShareCodec() {}

    public static String compress(String prefix, String utf8Payload) {
        if (utf8Payload == null) throw new IllegalArgumentException("Payload is null");
        byte[] raw = utf8Payload.getBytes(StandardCharsets.UTF_8);
        Deflater deflater = new Deflater(Deflater.BEST_COMPRESSION, true);
        try (var out = new ByteArrayOutputStream()) {
            try (var stream = new DeflaterOutputStream(out, deflater)) {
                stream.write(raw);
            }
            return prefix
                    + Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray());
        } catch (IOException e) {
            throw new IllegalArgumentException("Compression failed", e);
        } finally {
            deflater.end();
        }
    }

    public static String decompress(String prefix, String code, int maxBytes) {
        if (code == null) throw new IllegalArgumentException("Empty share code");
        String trimmed = code.strip();
        if (!trimmed.startsWith(prefix))
            throw new IllegalArgumentException("Invalid share code prefix");
        String body = trimmed.substring(prefix.length()).strip();
        if (body.isEmpty()) throw new IllegalArgumentException("Empty share code body");
        byte[] compressed;
        try {
            compressed = Base64.getUrlDecoder().decode(body);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid base64 share code", e);
        }
        Inflater inflater = new Inflater(true);
        try (var in = new InflaterInputStream(new ByteArrayInputStream(compressed), inflater)) {
            byte[] buf = in.readNBytes(maxBytes + 1);
            if (buf.length > maxBytes)
                throw new IllegalArgumentException("Share code exceeds size limit");
            return new String(buf, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalArgumentException("Corrupted share code", e);
        } finally {
            inflater.end();
        }
    }

    public static String exportEspRules(List<EspConfig.Rule> rules) {
        return compress(ESP_PREFIX, GSON.toJson(rules == null ? List.of() : rules));
    }

    public static List<EspConfig.Rule> importEspRules(String code) {
        if (code == null) throw new IllegalArgumentException("Empty share code");
        String trimmed = code.strip();
        String json =
                trimmed.startsWith(ESP_PREFIX)
                        ? decompress(ESP_PREFIX, trimmed, MAX_DECOMPRESSED_BYTES)
                        : trimmed;
        JsonElement root = JsonParser.parseString(json);
        List<EspConfig.Rule> parsed;
        if (root.isJsonArray()) {
            parsed = GSON.fromJson(root, ESP_RULE_LIST_TYPE);
        } else if (root.isJsonObject()) {
            var obj = root.getAsJsonObject();
            if (obj.has("rules") && obj.get("rules").isJsonArray()) {
                JsonArray arr = obj.getAsJsonArray("rules");
                parsed = GSON.fromJson(arr, ESP_RULE_LIST_TYPE);
            } else {
                var single = GSON.fromJson(obj, EspConfig.Rule.class);
                parsed = single == null ? List.of() : List.of(single);
            }
        } else {
            throw new IllegalArgumentException("Invalid ESP rules format");
        }
        if (parsed == null) throw new IllegalArgumentException("No ESP rules found");
        var temp = new EspConfig();
        temp.rules = new ArrayList<>(parsed);
        temp.normalize();
        if (temp.rules.isEmpty()) throw new IllegalArgumentException("No valid ESP rules found");
        return temp.rules;
    }

    public static String exportConfig(OrbConfig config) {
        return compress(CONFIG_PREFIX, GSON.toJson(config == null ? new OrbConfig() : config));
    }

    public static OrbConfig importConfig(String code) {
        if (code == null) throw new IllegalArgumentException("Empty share code");
        String trimmed = code.strip();
        String jsonText =
                trimmed.startsWith(CONFIG_PREFIX)
                        ? decompress(CONFIG_PREFIX, trimmed, MAX_DECOMPRESSED_BYTES)
                        : trimmed;
        var json = JsonParser.parseString(jsonText).getAsJsonObject();
        EspConfig.migrate(json);
        var loaded = GSON.fromJson(json, OrbConfig.class);
        if (loaded == null) throw new IllegalArgumentException("Invalid config payload");
        loaded.normalizeAll();
        return loaded;
    }
}
