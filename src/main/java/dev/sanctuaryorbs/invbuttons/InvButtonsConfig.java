package dev.sanctuaryorbs.invbuttons;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;

/**
 * Persistence and profile management for inventory buttons, compatible with
 * config/inventorybuttons/invbuttons.json.
 */
public final class InvButtonsConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type BUTTON_LIST_TYPE = new TypeToken<List<InvButtonData>>() {}.getType();
    private static volatile InvButtonsConfig instance = new InvButtonsConfig();

    public boolean enabled = true;
    public boolean showTooltips = true;
    public boolean gridSnap = false;
    public boolean hideInCreative = false;
    public boolean hoverExpandFolders = true;
    public boolean closeFolderOnClick = true;
    public List<InvButtonData> buttons = new ArrayList<>();

    public static InvButtonsConfig get() {
        return instance;
    }

    public static void set(InvButtonsConfig config) {
        instance = config == null ? new InvButtonsConfig() : config.normalize();
    }

    public static Path configDir() {
        return FabricLoader.getInstance().getConfigDir().resolve("inventorybuttons");
    }

    public static Path configPath() {
        return configDir().resolve("invbuttons.json");
    }

    public static Path profilesDir() {
        return configDir().resolve("profiles");
    }

    public InvButtonsConfig normalize() {
        if (buttons == null) buttons = new ArrayList<>();
        buttons.removeIf(b -> b == null);
        for (var b : buttons) b.normalize();
        return this;
    }

    public static void load() {
        instance = load(configPath());
    }

    public static InvButtonsConfig load(Path path) {
        try {
            if (Files.exists(path)) {
                try (var reader = Files.newBufferedReader(path)) {
                    var loaded = GSON.fromJson(reader, InvButtonsConfig.class);
                    if (loaded != null) return loaded.normalize();
                }
            }
        } catch (Exception e) {
            LoggerFactory.getLogger("sanctuary_orbs")
                    .error("Failed to load inventory buttons config from {}", path, e);
        }
        return new InvButtonsConfig().normalize();
    }

    public static void save() {
        save(instance, configPath());
    }

    public static void save(InvButtonsConfig config, Path path) {
        try {
            if (path.getParent() != null) Files.createDirectories(path.getParent());
            try (var writer = Files.newBufferedWriter(path)) {
                GSON.toJson(config == null ? new InvButtonsConfig() : config, writer);
            }
        } catch (IOException e) {
            LoggerFactory.getLogger("sanctuary_orbs")
                    .error("Failed to save inventory buttons config to {}", path, e);
        }
    }

    public static boolean validProfileName(String name) {
        return name != null
                && !name.isBlank()
                && !name.contains("/")
                && !name.contains("\\")
                && !name.contains("..");
    }

    public static void saveProfile(String name) {
        saveProfile(profilesDir(), name, instance.buttons);
        save();
    }

    public static void saveProfile(Path dir, String name, List<InvButtonData> list) {
        if (!validProfileName(name)) return;
        try {
            Files.createDirectories(dir);
            Path profilePath = dir.resolve(name.trim() + ".json");
            try (var writer = Files.newBufferedWriter(profilePath)) {
                GSON.toJson(list == null ? List.of() : list, writer);
            }
        } catch (IOException e) {
            LoggerFactory.getLogger("sanctuary_orbs").error("Failed to save profile {}", name, e);
        }
    }

    public static boolean loadProfile(String name) {
        List<InvButtonData> loaded = loadProfile(profilesDir(), name);
        if (loaded == null) return false;
        instance.buttons = loaded;
        instance.normalize();
        save();
        return true;
    }

    public static List<InvButtonData> loadProfile(Path dir, String name) {
        if (!validProfileName(name)) return null;
        Path profilePath = dir.resolve(name.trim() + ".json");
        if (!Files.exists(profilePath)) return null;
        try (var reader = Files.newBufferedReader(profilePath)) {
            List<InvButtonData> loaded = GSON.fromJson(reader, BUTTON_LIST_TYPE);
            if (loaded == null) return null;
            loaded.removeIf(b -> b == null);
            for (var b : loaded) b.normalize();
            return new ArrayList<>(loaded);
        } catch (Exception e) {
            LoggerFactory.getLogger("sanctuary_orbs").error("Failed to load profile {}", name, e);
            return null;
        }
    }

    public static void deleteProfile(String name) {
        deleteProfile(profilesDir(), name);
    }

    public static void deleteProfile(Path dir, String name) {
        if (!validProfileName(name)) return;
        try {
            Files.deleteIfExists(dir.resolve(name.trim() + ".json"));
        } catch (IOException e) {
            LoggerFactory.getLogger("sanctuary_orbs").error("Failed to delete profile {}", name, e);
        }
    }

    public static List<String> getProfileNames() {
        return getProfileNames(profilesDir());
    }

    public static List<String> getProfileNames(Path dir) {
        if (!Files.exists(dir)) return Collections.emptyList();
        try (var stream = Files.list(dir)) {
            return stream.filter(p ->
                            !Files.isDirectory(p) && p.getFileName().toString().endsWith(".json"))
                    .map(p ->
                            p.getFileName()
                                    .toString()
                                    .substring(
                                            0,
                                            p.getFileName().toString().length() - ".json".length()))
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .collect(Collectors.toList());
        } catch (IOException e) {
            LoggerFactory.getLogger("sanctuary_orbs")
                    .error("Failed to list profiles in {}", dir, e);
            return Collections.emptyList();
        }
    }
}
