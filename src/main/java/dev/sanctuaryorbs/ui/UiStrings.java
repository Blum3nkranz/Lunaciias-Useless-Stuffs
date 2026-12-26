package dev.sanctuaryorbs.ui;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;

/** Mod-local translations: switching these never reloads or changes the game's language. */
public final class UiStrings {
    private static final Map<String, String> EN = load("en_us"), ZH = load("zh_cn");

    private static Map<String, String> load(String language) {
        try (var stream =
                UiStrings.class.getResourceAsStream(
                        "/assets/sanctuary_orbs/lang/" + language + ".json")) {
            if (stream == null) throw new IllegalStateException("Missing language: " + language);
            return new Gson()
                    .fromJson(
                            new InputStreamReader(stream, StandardCharsets.UTF_8),
                            new TypeToken<Map<String, String>>() {}.getType());
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static String text(
            UiLanguage language, String gameLanguage, String key, Object... args) {
        var translations = language.resolve(gameLanguage).equals("zh_cn") ? ZH : EN;
        return String.format(
                Locale.ROOT, translations.getOrDefault(key, EN.getOrDefault(key, key)), args);
    }
}
