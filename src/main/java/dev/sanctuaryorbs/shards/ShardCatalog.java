package dev.sanctuaryorbs.shards;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.sanctuaryorbs.itemlist.NeuData;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.zip.GZIPInputStream;

/**
 * Immutable catalog of Hypixel SkyBlock Attribute Shards and fusion recipes parsed from SkyShards
 * {@code fusion-data.json} (or gzipped equivalent). Zero Minecraft client dependencies.
 */
public final class ShardCatalog {
    public static final String BUNDLED_RESOURCE =
            "/assets/sanctuary_orbs/data/shard-fusion-data.json.gz";

    private final Map<String, ShardDefinition> byId;
    private final Map<String, ShardDefinition> byIdLower;
    private final Map<String, ShardDefinition> byInternalId;
    private final Map<String, ShardDefinition> byLowerName;
    private final List<ShardDefinition> allShards;
    private final Map<String, List<FusionRecipe>> recipesByOutput;
    private final Map<String, Set<String>> dependentsByInput;
    private final int recipeCount;

    private ShardCatalog(
            Map<String, ShardDefinition> byId,
            Map<String, List<FusionRecipe>> recipesByOutput,
            Map<String, Set<String>> dependentsByInput,
            int recipeCount) {
        this.byId = Collections.unmodifiableMap(new LinkedHashMap<>(byId));
        var idLower = new LinkedHashMap<String, ShardDefinition>(byId.size());
        var internal = new LinkedHashMap<String, ShardDefinition>(byId.size());
        var lowerName = new LinkedHashMap<String, ShardDefinition>(byId.size());
        for (ShardDefinition shard : byId.values()) {
            idLower.put(shard.id().toLowerCase(Locale.ROOT), shard);
            if (shard.internalId() != null && !shard.internalId().isEmpty()) {
                internal.putIfAbsent(shard.internalId().toUpperCase(Locale.ROOT), shard);
            }
            if (shard.name() != null && !shard.name().isEmpty()) {
                lowerName.putIfAbsent(shard.name().toLowerCase(Locale.ROOT), shard);
            }
        }
        this.byIdLower = Collections.unmodifiableMap(idLower);
        this.byInternalId = Collections.unmodifiableMap(internal);
        this.byLowerName = Collections.unmodifiableMap(lowerName);
        this.allShards = List.copyOf(byId.values());

        var recipesCopy = new LinkedHashMap<String, List<FusionRecipe>>(recipesByOutput.size());
        for (var e : recipesByOutput.entrySet()) {
            recipesCopy.put(e.getKey(), List.copyOf(e.getValue()));
        }
        this.recipesByOutput = Collections.unmodifiableMap(recipesCopy);

        var depCopy = new LinkedHashMap<String, Set<String>>(dependentsByInput.size());
        for (var e : dependentsByInput.entrySet()) {
            depCopy.put(e.getKey(), Collections.unmodifiableSet(new LinkedHashSet<>(e.getValue())));
        }
        this.dependentsByInput = Collections.unmodifiableMap(depCopy);
        this.recipeCount = recipeCount;
    }

    public static ShardCatalog loadBundled() {
        try (InputStream raw = ShardCatalog.class.getResourceAsStream(BUNDLED_RESOURCE)) {
            if (raw == null) {
                throw new IllegalStateException(
                        "Missing bundled shard fusion data resource: " + BUNDLED_RESOURCE);
            }
            return parse(raw);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load bundled shard fusion data", e);
        }
    }

    public static ShardCatalog parse(InputStream in) throws IOException {
        if (in == null) throw new IllegalArgumentException("InputStream must not be null");
        try (BufferedInputStream buffered = new BufferedInputStream(in, 8192)) {
            buffered.mark(2);
            int b1 = buffered.read();
            int b2 = buffered.read();
            buffered.reset();
            boolean isGzip = (b1 == 0x1f && b2 == 0x8b);
            try (InputStream stream = isGzip ? new GZIPInputStream(buffered) : buffered;
                    InputStreamReader reader =
                            new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                JsonElement el = JsonParser.parseReader(reader);
                if (el == null || !el.isJsonObject()) {
                    throw new IOException("Expected JSON object for shard fusion data");
                }
                return parseJson(el.getAsJsonObject());
            }
        }
    }

    public static ShardCatalog parseJson(JsonObject root) {
        if (root == null) throw new IllegalArgumentException("JsonObject must not be null");

        var shards = new LinkedHashMap<String, ShardDefinition>();
        if (root.has("shards") && root.get("shards").isJsonObject()) {
            JsonObject shardsObj = root.getAsJsonObject("shards");
            for (var entry : shardsObj.entrySet()) {
                if (!entry.getValue().isJsonObject()) continue;
                String id = entry.getKey();
                JsonObject obj = entry.getValue().getAsJsonObject();
                String name = NeuData.text(obj, "name", id);
                String family = NeuData.text(obj, "family", "");
                String type = NeuData.text(obj, "type", "");
                String rarity = NeuData.text(obj, "rarity", "");
                int fuseAmount = Math.max(1, (int) NeuData.number(obj, "fuse_amount", 1));
                String internalId = NeuData.text(obj, "internal_id", "");
                shards.put(
                        id,
                        new ShardDefinition(
                                id, name, family, type, rarity, fuseAmount, internalId));
            }
        }

        var recipesByOutput = new LinkedHashMap<String, List<FusionRecipe>>();
        var dependentsByInput = new LinkedHashMap<String, Set<String>>();
        for (String id : shards.keySet()) {
            recipesByOutput.put(id, new ArrayList<>());
            dependentsByInput.put(id, new LinkedHashSet<>());
        }

        int totalRecipes = 0;
        if (root.has("recipes") && root.get("recipes").isJsonObject()) {
            JsonObject recipesObj = root.getAsJsonObject("recipes");
            for (var outEntry : recipesObj.entrySet()) {
                String outputId = outEntry.getKey();
                if (!shards.containsKey(outputId) || !outEntry.getValue().isJsonObject()) continue;
                JsonObject byQty = outEntry.getValue().getAsJsonObject();
                List<FusionRecipe> outList =
                        recipesByOutput.computeIfAbsent(outputId, k -> new ArrayList<>());
                for (var qtyEntry : byQty.entrySet()) {
                    int outputQty;
                    try {
                        outputQty = Integer.parseInt(qtyEntry.getKey());
                    } catch (NumberFormatException ignored) {
                        continue;
                    }
                    if (outputQty <= 0 || !qtyEntry.getValue().isJsonArray()) continue;
                    JsonArray pairs = qtyEntry.getValue().getAsJsonArray();
                    for (JsonElement pairEl : pairs) {
                        if (!pairEl.isJsonArray()) continue;
                        JsonArray pair = pairEl.getAsJsonArray();
                        if (pair.size() != 2) continue;
                        if (!pair.get(0).isJsonPrimitive() || !pair.get(1).isJsonPrimitive())
                            continue;
                        String input1 = pair.get(0).getAsString();
                        String input2 = pair.get(1).getAsString();
                        ShardDefinition s1 = shards.get(input1);
                        ShardDefinition s2 = shards.get(input2);
                        if (s1 == null || s2 == null) continue;
                        boolean reptile = s1.isReptile() || s2.isReptile();
                        outList.add(new FusionRecipe(outputId, input1, input2, outputQty, reptile));
                        dependentsByInput
                                .computeIfAbsent(input1, k -> new LinkedHashSet<>())
                                .add(outputId);
                        dependentsByInput
                                .computeIfAbsent(input2, k -> new LinkedHashSet<>())
                                .add(outputId);
                        totalRecipes++;
                    }
                }
            }
        }

        return new ShardCatalog(shards, recipesByOutput, dependentsByInput, totalRecipes);
    }

    public ShardDefinition shard(String id) {
        return id == null ? null : byId.get(id);
    }

    public Optional<ShardDefinition> find(String query) {
        if (query == null) return Optional.empty();
        String trimmed = query.trim();
        if (trimmed.isEmpty()) return Optional.empty();

        String lower = trimmed.toLowerCase(Locale.ROOT);
        String upper = trimmed.toUpperCase(Locale.ROOT);

        // 1. Exact ID (case-insensitive)
        ShardDefinition hit = byIdLower.get(lower);
        if (hit != null) return Optional.of(hit);

        // 2. Exact internalId (case-insensitive)
        hit = byInternalId.get(upper);
        if (hit != null) return Optional.of(hit);

        // 3. Exact name (case-insensitive)
        hit = byLowerName.get(lower);
        if (hit != null) return Optional.of(hit);

        // 4. Stripped trailing " shard"
        String stripped =
                lower.endsWith(" shard")
                        ? lower.substring(0, lower.length() - " shard".length()).trim()
                        : lower;
        if (!stripped.equals(lower) && !stripped.isEmpty()) {
            hit = byIdLower.get(stripped);
            if (hit != null) return Optional.of(hit);
            hit = byInternalId.get(stripped.toUpperCase(Locale.ROOT));
            if (hit != null) return Optional.of(hit);
            hit = byLowerName.get(stripped);
            if (hit != null) return Optional.of(hit);
        }

        // 5. Prefix match on name or internalId
        for (ShardDefinition s : allShards) {
            if (s.name().toLowerCase(Locale.ROOT).startsWith(stripped)) {
                return Optional.of(s);
            }
        }
        String strippedUpper = stripped.toUpperCase(Locale.ROOT);
        for (ShardDefinition s : allShards) {
            if (s.internalId().toUpperCase(Locale.ROOT).startsWith(strippedUpper)) {
                return Optional.of(s);
            }
        }

        // 6. Substring contains match on name or internalId
        for (ShardDefinition s : allShards) {
            if (s.name().toLowerCase(Locale.ROOT).contains(stripped)) {
                return Optional.of(s);
            }
        }
        for (ShardDefinition s : allShards) {
            if (s.internalId().toUpperCase(Locale.ROOT).contains(strippedUpper)) {
                return Optional.of(s);
            }
        }

        return Optional.empty();
    }

    public Optional<ShardDefinition> findByNeuId(String neuId, NeuData neuData) {
        if (neuId == null || neuId.isBlank()) return Optional.empty();
        String trimmed = neuId.trim();
        if (neuData != null) {
            String bzId = neuData.shardBazaarByNeuId.get(trimmed);
            if (bzId == null
                    && trimmed.startsWith("ATTRIBUTE_SHARD_")
                    && trimmed.indexOf(';') < 0) {
                bzId = neuData.shardBazaarByNeuId.get(trimmed + ";1");
            }
            if (bzId != null && !bzId.isEmpty()) {
                ShardDefinition hit = byInternalId.get(bzId.toUpperCase(Locale.ROOT));
                if (hit != null) return Optional.of(hit);
            }
            NeuData.Item item = neuData.items.get(trimmed);
            if (item != null && item.cleanName() != null && !item.cleanName().isEmpty()) {
                Optional<ShardDefinition> byName = find(item.cleanName());
                if (byName.isPresent()) return byName;
            }
        }
        ShardDefinition direct = byInternalId.get(trimmed.toUpperCase(Locale.ROOT));
        if (direct != null) return Optional.of(direct);
        return find(trimmed);
    }

    public List<FusionRecipe> recipesFor(String shardId) {
        if (shardId == null) return List.of();
        return recipesByOutput.getOrDefault(shardId, List.of());
    }

    public Set<String> dependentsOf(String shardId) {
        if (shardId == null) return Set.of();
        return dependentsByInput.getOrDefault(shardId, Set.of());
    }

    public Map<String, ShardDefinition> byId() {
        return byId;
    }

    public Map<String, ShardDefinition> byInternalId() {
        return byInternalId;
    }

    public Map<String, ShardDefinition> byLowerName() {
        return byLowerName;
    }

    public Map<String, List<FusionRecipe>> recipesByOutput() {
        return recipesByOutput;
    }

    public Map<String, Set<String>> dependentsByInput() {
        return dependentsByInput;
    }

    public List<ShardDefinition> allShards() {
        return allShards;
    }

    public int shardCount() {
        return allShards.size();
    }

    public int recipeCount() {
        return recipeCount;
    }
}
