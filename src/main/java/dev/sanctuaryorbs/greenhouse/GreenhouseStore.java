package dev.sanctuaryorbs.greenhouse;

import com.google.gson.*;
import java.nio.file.*;
import net.fabricmc.loader.api.FabricLoader;

public final class GreenhouseStore {
    static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();

    static Path directory() {
        return FabricLoader.getInstance().getConfigDir().resolve("lus-greenhouse");
    }

    static Path current() {
        return directory().resolve("current.json");
    }

    static GreenhousePreset load() {
        try {
            var p = JSON.fromJson(Files.readString(current()), GreenhousePreset.class);
            p.validate();
            return p;
        } catch (Exception e) {
            return new GreenhousePreset();
        }
    }

    static void save(GreenhousePreset p) throws Exception {
        p.validate();
        dev.sanctuaryorbs.core.AtomicFiles.writeString(current(), JSON.toJson(p));
    }

    static Path export(GreenhousePreset p) throws Exception {
        save(p);
        var file = directory().resolve("preset-" + System.currentTimeMillis() + ".json");
        Files.writeString(file, JSON.toJson(p));
        return file;
    }
}
