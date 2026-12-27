package dev.sanctuaryorbs.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

/** Pure Gson reading helpers with explicit primitive type guards and zero Minecraft dependencies. */
public final class JsonUtil {
    private JsonUtil() {}

    public static boolean isString(JsonElement el) {
        return el != null && el.isJsonPrimitive() && el.getAsJsonPrimitive().isString();
    }

    public static boolean isNumber(JsonElement el) {
        return el != null && el.isJsonPrimitive() && el.getAsJsonPrimitive().isNumber();
    }

    public static boolean isBoolean(JsonElement el) {
        return el != null && el.isJsonPrimitive() && el.getAsJsonPrimitive().isBoolean();
    }

    /** Returns the string value strictly when the field is a JSON string primitive. */
    public static String string(JsonObject obj, String key, String fallback) {
        if (obj == null || !obj.has(key)) return fallback;
        JsonElement el = obj.get(key);
        return isString(el) ? el.getAsString() : fallback;
    }

    /** Returns the string representation for any non-null JSON primitive (legacy schemas). */
    public static String stringAny(JsonObject obj, String key, String fallback) {
        if (obj == null || !obj.has(key)) return fallback;
        JsonElement el = obj.get(key);
        return el != null && !el.isJsonNull() && el.isJsonPrimitive() ? el.getAsString() : fallback;
    }

    /** Returns the boolean value strictly when the field is a JSON boolean primitive. */
    public static boolean bool(JsonObject obj, String key, boolean fallback) {
        if (obj == null || !obj.has(key)) return fallback;
        JsonElement el = obj.get(key);
        return isBoolean(el) ? el.getAsBoolean() : fallback;
    }

    /** Returns the boolean value for any JSON primitive (legacy schemas). */
    public static boolean boolAny(JsonObject obj, String key, boolean fallback) {
        if (obj == null || !obj.has(key)) return fallback;
        JsonElement el = obj.get(key);
        return el != null && el.isJsonPrimitive() ? el.getAsBoolean() : fallback;
    }

    /** Returns a finite double value from a JSON primitive, or fallback on missing/invalid data. */
    public static double number(JsonObject obj, String key, double fallback) {
        if (obj == null || !obj.has(key)) return fallback;
        JsonElement el = obj.get(key);
        if (el == null || !el.isJsonPrimitive()) return fallback;
        try {
            double v = el.getAsDouble();
            return Double.isFinite(v) ? v : fallback;
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    /** Returns a finite non-negative double value, or fallback when negative/invalid. */
    public static double nonNegativeNumber(JsonObject obj, String key, double fallback) {
        double v = number(obj, key, fallback);
        return Double.isFinite(v) && v >= 0 ? v : fallback;
    }

    /** Returns an int value from a JSON primitive, or fallback on missing/invalid data. */
    public static int intValue(JsonObject obj, String key, int fallback) {
        if (obj == null || !obj.has(key)) return fallback;
        JsonElement el = obj.get(key);
        if (el == null || !el.isJsonPrimitive()) return fallback;
        try {
            return el.getAsInt();
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    /** Reads only JSON string elements from an array field into an immutable list. */
    public static List<String> stringList(JsonObject obj, String key) {
        if (obj == null || !obj.has(key) || !obj.get(key).isJsonArray()) return List.of();
        var out = new ArrayList<String>();
        for (var v : obj.getAsJsonArray(key)) {
            if (isString(v)) out.add(v.getAsString());
        }
        return List.copyOf(out);
    }
}
