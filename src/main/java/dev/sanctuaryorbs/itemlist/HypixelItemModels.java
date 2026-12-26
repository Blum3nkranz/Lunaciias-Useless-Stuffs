// SkyBlock official resource pack matching rules and hypixel-item-models.json derived from
// Noamm9/PackDisabler (CC0-1.0, https://github.com/Noamm9/PackDisabler).
package dev.sanctuaryorbs.itemlist;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.fabric.api.resource.v1.reloader.SimpleReloadListener;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;

/**
 * Matches SkyBlock ItemList stacks to Hypixel official resource pack item models using
 * PackDisabler-aligned rules (runtime PackDisabler table, bundled static map, and unique
 * resource-pack leaf names), verified against currently loaded client resources to avoid missing
 * purple-black textures.
 */
public final class HypixelItemModels {
    public record Snapshot(Set<Identifier> loadedModels, Map<String, Identifier> uniqueLeafModels) {
        public static final Snapshot EMPTY = new Snapshot(Set.of(), Map.of());
    }

    private static final String STATIC_RESOURCE =
            "/assets/sanctuary_orbs/itemlist/hypixel-item-models.json";
    private static final Identifier LISTENER_ID =
            Identifier.fromNamespaceAndPath("sanctuary_orbs", "hypixel_item_models");
    private static final String HYPIXEL_NS = "hypixel_skyblock";
    private static final String MINECRAFT_NS = "minecraft";
    private static final long RUNTIME_RETRY_MS = 1_000L;

    private static volatile Snapshot snapshot = Snapshot.EMPTY;
    private static volatile Map<String, Identifier> staticMappings;
    private static volatile Map<String, Identifier> runtimeCache = Map.of();
    private static volatile long lastRuntimeCheckMs;
    private static boolean listenerRegistered;
    private static boolean packDisablerChecked;
    private static Method packDisablerGetModels;
    private static Object packDisablerCompanion;

    private HypixelItemModels() {}

    /** Matches PackDisabler Utils.normalizedId: replaces ':' with '-'. */
    public static String normalizeId(String raw) {
        if (raw == null || raw.isBlank()) return "";
        return raw.trim().replace(':', '-');
    }

    public static Snapshot snapshot() {
        return snapshot;
    }

    public static synchronized void registerReloadListener() {
        if (listenerRegistered) return;
        listenerRegistered = true;
        ResourceLoader.get(PackType.CLIENT_RESOURCES)
                .registerReloadListener(
                        LISTENER_ID,
                        new SimpleReloadListener<Snapshot>() {
                            @Override
                            protected Snapshot prepare(PreparableReloadListener.SharedState state) {
                                var keys =
                                        state.resourceManager()
                                                .listResources(
                                                        "items",
                                                        id ->
                                                                HYPIXEL_NS.equals(id.getNamespace())
                                                                        && id.getPath()
                                                                                .endsWith(".json"))
                                                .keySet();
                                return scanResourceIds(keys);
                            }

                            @Override
                            protected void apply(
                                    Snapshot next, PreparableReloadListener.SharedState state) {
                                boolean changed =
                                        !next.loadedModels().equals(snapshot.loadedModels());
                                snapshot = next;
                                if (changed) {
                                    ItemListFeature.LOG.info(
                                            "Hypixel official pack index updated: {} models ({}"
                                                + " unique item leaves)",
                                            next.loadedModels().size(),
                                            next.uniqueLeafModels().size());
                                    ItemListFeature.onResourcesReloaded();
                                }
                            }
                        });
    }

    /** Pure helper indexing loaded hypixel_skyblock item definition resource paths. */
    public static Snapshot scanResourceIds(Collection<Identifier> resourceIds) {
        if (resourceIds == null || resourceIds.isEmpty()) return Snapshot.EMPTY;
        Set<Identifier> loaded = new HashSet<>();
        Map<String, Identifier> leaves = new HashMap<>();
        Set<String> ambiguous = new HashSet<>();
        for (Identifier id : resourceIds) {
            if (!HYPIXEL_NS.equals(id.getNamespace())) continue;
            String path = id.getPath();
            if (!path.startsWith("items/") || !path.endsWith(".json")) continue;
            String modelPath = path.substring("items/".length(), path.length() - ".json".length());
            if (modelPath.isEmpty()) continue;
            Identifier modelId = Identifier.tryBuild(HYPIXEL_NS, modelPath);
            if (modelId == null) continue;
            loaded.add(modelId);
            // Exclude entity/ definitions from leaf fallback so combat entity assets cannot hijack
            // items.
            if (modelPath.startsWith("item/")) {
                int slash = modelPath.lastIndexOf('/');
                String leaf = modelPath.substring(slash + 1).toUpperCase(Locale.ROOT);
                if (!leaf.isEmpty() && !ambiguous.contains(leaf)) {
                    Identifier existing = leaves.putIfAbsent(leaf, modelId);
                    if (existing != null && !existing.equals(modelId)) {
                        leaves.remove(leaf);
                        ambiguous.add(leaf);
                    }
                }
            }
        }
        if (loaded.isEmpty()) return Snapshot.EMPTY;
        return new Snapshot(
                Collections.unmodifiableSet(loaded), Collections.unmodifiableMap(leaves));
    }

    static Map<String, Identifier> loadStaticMappings() {
        Map<String, Identifier> cached = staticMappings;
        if (cached != null) return cached;
        synchronized (HypixelItemModels.class) {
            cached = staticMappings;
            if (cached != null) return cached;
            try (var stream = HypixelItemModels.class.getResourceAsStream(STATIC_RESOURCE)) {
                if (stream == null) {
                    ItemListFeature.LOG.warn("Missing bundled {}", STATIC_RESOURCE);
                    staticMappings = Map.of();
                    return staticMappings;
                }
                try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                    staticMappings = parseStaticMappings(reader);
                    return staticMappings;
                }
            } catch (Exception e) {
                ItemListFeature.LOG.warn("Could not read bundled {}", STATIC_RESOURCE, e);
                staticMappings = Map.of();
                return staticMappings;
            }
        }
    }

    static Map<String, Identifier> parseStaticMappings(Reader reader) {
        var json = JsonParser.parseReader(reader).getAsJsonObject();
        Map<String, Identifier> out = new LinkedHashMap<>(json.size());
        for (var entry : json.entrySet()) {
            if (!entry.getValue().isJsonPrimitive()
                    || !entry.getValue().getAsJsonPrimitive().isString()) continue;
            String key = normalizeId(entry.getKey());
            String rawValue = entry.getValue().getAsString().trim();
            if (rawValue.indexOf(':') < 0) continue;
            Identifier model = Identifier.tryParse(rawValue);
            if (!key.isEmpty() && model != null) {
                out.put(key, model);
            }
        }
        return Collections.unmodifiableMap(out);
    }

    static Map<String, Identifier> runtimePackDisablerMappings() {
        Map<String, Identifier> cached = runtimeCache;
        if (!cached.isEmpty()) return cached;
        long now = System.currentTimeMillis();
        if (now - lastRuntimeCheckMs < RUNTIME_RETRY_MS) return cached;
        lastRuntimeCheckMs = now;
        try {
            if (!FabricLoader.getInstance().isModLoaded("packdisabler")) return Map.of();
            if (!packDisablerChecked) {
                packDisablerChecked = true;
                Class<?> mainClass = Class.forName("com.github.noamm9.packdisabler.PackDisabler");
                packDisablerCompanion = mainClass.getField("Companion").get(null);
                packDisablerGetModels =
                        packDisablerCompanion.getClass().getMethod("getIdToHypixelModel");
            }
            if (packDisablerCompanion == null || packDisablerGetModels == null) return Map.of();
            Object raw = packDisablerGetModels.invoke(packDisablerCompanion);
            if (!(raw instanceof Map<?, ?> map) || map.isEmpty()) return Map.of();
            Map<String, Identifier> copy = new HashMap<>(map.size());
            for (var entry : map.entrySet()) {
                if (entry.getKey() instanceof String key
                        && entry.getValue() instanceof Identifier model) {
                    String normalized = normalizeId(key);
                    if (!normalized.isEmpty()) copy.put(normalized, model);
                }
            }
            if (!copy.isEmpty()) {
                runtimeCache = Collections.unmodifiableMap(copy);
            }
            return runtimeCache;
        } catch (Throwable t) {
            ItemListFeature.LOG.debug(
                    "PackDisabler runtime model table unavailable; using bundled map", t);
            return Map.of();
        }
    }

    public static Identifier resolve(
            String skinId, String skyblockId, String neuId, Snapshot snap) {
        if (snap == null || snap.loadedModels().isEmpty()) return null;
        return resolve(
                skinId,
                skyblockId,
                neuId,
                snap,
                runtimePackDisablerMappings(),
                loadStaticMappings(),
                BuiltInRegistries.ITEM::containsKey);
    }

    /**
     * Pure testable resolution obeying PackDisabler precedence: candidate order skin -> skyblockId
     * -> neuId; table order runtime PackDisabler -> bundled static map -> unique resource-pack leaf
     * name.
     */
    static Identifier resolve(
            String skinId,
            String skyblockId,
            String neuId,
            Snapshot snap,
            Map<String, Identifier> runtimeMap,
            Map<String, Identifier> staticMap,
            Predicate<Identifier> vanillaItemExists) {
        if (snap == null || snap.loadedModels().isEmpty()) return null;
        Set<String> candidates = new LinkedHashSet<>(3);
        addCandidate(candidates, skinId);
        addCandidate(candidates, skyblockId);
        addCandidate(candidates, neuId);
        for (String id : candidates) {
            Identifier runtimeHit =
                    validModel(
                            runtimeMap == null ? null : runtimeMap.get(id),
                            snap,
                            vanillaItemExists);
            if (runtimeHit != null) return runtimeHit;
            Identifier staticHit =
                    validModel(
                            staticMap == null ? null : staticMap.get(id), snap, vanillaItemExists);
            if (staticHit != null) return staticHit;
            Identifier leafHit =
                    validModel(snap.uniqueLeafModels().get(id), snap, vanillaItemExists);
            if (leafHit != null) return leafHit;
        }
        return null;
    }

    private static void addCandidate(Set<String> out, String raw) {
        String normalized = normalizeId(raw);
        if (!normalized.isEmpty()) out.add(normalized);
    }

    private static Identifier validModel(
            Identifier model, Snapshot snap, Predicate<Identifier> vanillaItemExists) {
        if (model == null) return null;
        if (HYPIXEL_NS.equals(model.getNamespace())) {
            return snap.loadedModels().contains(model) ? model : null;
        }
        if (MINECRAFT_NS.equals(model.getNamespace())) {
            return vanillaItemExists != null && vanillaItemExists.test(model) ? model : null;
        }
        return null;
    }
}
