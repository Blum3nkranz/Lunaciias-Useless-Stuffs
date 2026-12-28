package dev.sanctuaryorbs.itemlist;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipFile;

/**
 * Independent reader for the MIT NEU-REPO data format (items, overlays, parents, petnums,
 * essencecosts and all 7 NEU recipe types). Zero Minecraft client/screen dependencies.
 */
public final class NeuData {
    public enum Kind {
        CRAFTING,
        FORGE,
        NPC_SHOP,
        KAT,
        TRADE,
        MOB_LOOT,
        ESSENCE
    }

    public record Ingredient(String id, double amount) {
        public static Ingredient of(String text) {
            if (text == null || text.isBlank()) return new Ingredient("", 0);
            int colon = text.lastIndexOf(':');
            if (colon > 0) {
                try {
                    double n = Double.parseDouble(text.substring(colon + 1));
                    if (Double.isFinite(n) && n >= 0)
                        return new Ingredient(text.substring(0, colon), n);
                } catch (NumberFormatException ignored) {
                }
            }
            return new Ingredient(text, 1);
        }
    }

    public record MobDrop(Ingredient item, String chance, List<String> extra) {
        public String formattedChance() {
            if (chance == null || chance.isBlank()) return "";
            if (!chance.endsWith("%")) return chance;
            try {
                double pct = Double.parseDouble(chance.substring(0, chance.length() - 1).trim());
                if (pct > 0 && pct <= 100) {
                    double oneIn = 100.0 / pct;
                    var fmt =
                            new java.text.DecimalFormat(
                                    "#,##0.##",
                                    java.text.DecimalFormatSymbols.getInstance(Locale.ROOT));
                    return "1/" + fmt.format(oneIn) + " (" + chance + ")";
                }
            } catch (NumberFormatException ignored) {
            }
            return chance;
        }
    }

    public record MobLootInfo(
            String mobName,
            int level,
            int coins,
            int combatXp,
            int fishingXp,
            int xp,
            List<String> extra,
            List<MobDrop> drops) {}

    public record EssenceTier(String label, int essenceCost, List<Ingredient> extraItems) {}

    public record EssenceInfo(String essenceType, List<EssenceTier> tiers) {
        public String essenceItemId() {
            return essenceType == null || essenceType.isBlank()
                    ? ""
                    : "ESSENCE_" + essenceType.trim().toUpperCase(Locale.ROOT);
        }
    }

    public record Recipe(
            Kind kind,
            List<Ingredient> inputs,
            Ingredient output,
            String text,
            int seconds,
            String representative,
            int minCost,
            int maxCost,
            MobLootInfo mobLoot,
            EssenceInfo essence) {
        public Recipe(
                Kind kind,
                List<Ingredient> inputs,
                Ingredient output,
                String text,
                int seconds,
                String representative) {
            this(kind, inputs, output, text, seconds, representative, -1, -1, null, null);
        }

        public boolean hasVariableCost() {
            return minCost >= 0 && maxCost >= 0;
        }
    }

    public record Item(
            String id,
            String displayName,
            String cleanName,
            List<String> lore,
            boolean vanilla,
            String clickCommand,
            String infoType,
            List<String> info,
            int rarity,
            String itemId,
            int damage,
            String nbtTag,
            int categoryMask,
            int armorSlotOrder) {
        public Item(
                String id,
                String displayName,
                String cleanName,
                List<String> lore,
                boolean vanilla,
                String clickCommand,
                String infoType,
                List<String> info,
                int rarity,
                String itemId,
                int damage,
                String nbtTag) {
            this(
                    id,
                    displayName,
                    cleanName,
                    lore,
                    vanilla,
                    clickCommand,
                    infoType,
                    info,
                    rarity,
                    itemId,
                    damage,
                    nbtTag,
                    NeuCatalogFilter.computeCategoryMask(id, displayName, lore),
                    NeuCatalogFilter.computeArmorSlotOrder(lore));
        }

        public static Item fromJson(String id, JsonObject json) {
            String displayName = text(json, "displayname", id);
            String cleanName = stripFormatting(displayName);
            List<String> lore = stringList(json, "lore");
            boolean vanilla =
                    json != null
                            && json.has("vanilla")
                            && json.get("vanilla").isJsonPrimitive()
                            && json.get("vanilla").getAsJsonPrimitive().isBoolean()
                            && json.get("vanilla").getAsBoolean();
            String clickCommand = text(json, "clickcommand", "");
            String infoType = text(json, "infoType", "");
            List<String> info = stringList(json, "info");
            int rarity = parseRarityFromLore(lore);
            String itemId = text(json, "itemid", "minecraft:barrier");
            int damage = (int) number(json, "damage", 0);
            String nbtTag = text(json, "nbttag", "{}");
            int mask = NeuCatalogFilter.computeCategoryMask(id, displayName, lore);
            int armorSlot = NeuCatalogFilter.computeArmorSlotOrder(lore);
            return new Item(
                    id,
                    displayName,
                    cleanName,
                    lore,
                    vanilla,
                    clickCommand,
                    infoType,
                    info,
                    rarity,
                    itemId,
                    damage,
                    nbtTag,
                    mask,
                    armorSlot);
        }
    }

    public static final String[] RARITY_NAMES = {
        "COMMON",
        "UNCOMMON",
        "RARE",
        "EPIC",
        "LEGENDARY",
        "MYTHIC",
        "DIVINE",
        "SPECIAL",
        "VERY SPECIAL",
        "ULTIMATE",
        "SUPREME"
    };

    public final Map<String, Item> items;
    public final List<Recipe> recipes;
    public final Map<String, List<Recipe>> recipesByOutput, usagesByInput;
    public final Map<String, String> overlays;
    public final Map<String, String> shardIdsByName;
    public final Map<String, String> shardIdsByNameLower;
    public final Map<String, String> shardBazaarByNeuId;
    public final Map<String, String> shardNeuIdByBazaar;
    public final Map<String, String> shardNeuIdByCode;
    public final Map<String, String> shardNeuIdByAbilityLower;
    public final Map<String, String> parentByChild;
    public final JsonObject parents, petNumbers, essenceCosts;
    public final int skipped;

    private static final java.util.regex.Pattern SHARD_ID_CODE_PATTERN =
            java.util.regex.Pattern.compile(
                    "\\((?:ID\\s+)?([CURLE]\\d{1,3})\\)", java.util.regex.Pattern.CASE_INSENSITIVE);
    private static final java.util.regex.Pattern TRAILING_COUNT_PATTERN =
            java.util.regex.Pattern.compile(
                    "\\s+(?:x\\d+|\\(x?\\d+\\))$", java.util.regex.Pattern.CASE_INSENSITIVE);
    private static final java.util.regex.Pattern TRAILING_ROMAN_PATTERN =
            java.util.regex.Pattern.compile("\\s+[IVX]+$");
    private static final java.util.regex.Pattern ENCHANT_BOOK_TITLE_PATTERN =
            java.util.regex.Pattern.compile("^[A-Za-z][A-Za-z0-9'\\- ]+\\s+(?:[IVX]+|\\d+)$");

    /** Extracts the enchantment title line from modern or legacy NEU-REPO enchanted books. */
    public static String enchantedBookTitleLine(Item item) {
        if (item == null || item.lore().isEmpty()) return "";
        String clean = item.cleanName() == null ? "" : item.cleanName().trim();
        if (!clean.toLowerCase(Locale.ROOT).endsWith("enchanted book")) return "";
        for (String line : item.lore()) {
            if (line == null || line.isBlank()) continue;
            String trimmed = stripFormatting(line).trim();
            if (trimmed.isEmpty()) continue;
            if (trimmed.equalsIgnoreCase("Sources:")
                    || trimmed.equalsIgnoreCase("Applied To:")
                    || trimmed.equalsIgnoreCase("Requirements:")) break;
            if (line.startsWith("§8") || trimmed.equalsIgnoreCase("Combinable in Anvil")) continue;
            if (trimmed.contains(":") || trimmed.endsWith(".") || trimmed.endsWith("!")) continue;
            if (ENCHANT_BOOK_TITLE_PATTERN.matcher(trimmed).matches()) return line;
        }
        for (String line : item.lore()) {
            if (line == null || line.isBlank()) continue;
            String trimmed = stripFormatting(line).trim();
            if (trimmed.isEmpty()
                    || line.startsWith("§8")
                    || trimmed.equalsIgnoreCase("Combinable in Anvil")) continue;
            return line;
        }
        return item.lore().getFirst();
    }
    private static final Map<String, String> SHARD_BAZAAR_EXCEPTIONS =
            Map.ofEntries(
                    Map.entry("bogged", "SHARD_SEA_ARCHER"),
                    Map.entry("lotusfish", "SHARD_LOTUS_FISH"),
                    Map.entry("inkling", "SHARD_NIGHT_SQUID"),
                    Map.entry("loch emperor", "SHARD_SEA_EMPEROR"),
                    Map.entry("inferno demonlord", "SHARD_BURNINGSOUL"),
                    Map.entry("end stone protector", "SHARD_ENDSTONE_PROTECTOR"),
                    Map.entry("cinderbat", "SHARD_CINDER_BAT"),
                    Map.entry("beetle", "SHARD_CROPEETLE"),
                    Map.entry("abyssal lanternfish", "SHARD_ABYSSAL_LANTERN"),
                    Map.entry("seashine", "SHARD_SEA_SHINE"),
                    Map.entry("wither spectre", "SHARD_WITHER_SPECTER"),
                    Map.entry("field mouse", "SHARD_PEST"),
                    Map.entry("zealot bruiser", "SHARD_BRUISER"),
                    Map.entry("stridersurfer", "SHARD_STRIDER_SURFER"),
                    Map.entry("earthworm", "SHARD_TERMITE"),
                    Map.entry("flipflopper", "SHARD_FLIP_FLOPPER"),
                    Map.entry("packrat", "SHARD_PACKRAT_SKULL"));

    private NeuData(
            Map<String, Item> items,
            List<Recipe> recipes,
            Map<String, String> overlays,
            JsonObject parents,
            JsonObject pets,
            JsonObject essenceCosts,
            JsonObject attributeShards,
            int skipped) {
        this.items = Collections.unmodifiableMap(new LinkedHashMap<>(items));
        this.overlays = Map.copyOf(overlays);
        this.parents = parents == null ? new JsonObject() : parents;
        this.petNumbers = pets == null ? new JsonObject() : pets;
        this.essenceCosts = essenceCosts == null ? new JsonObject() : essenceCosts;
        this.skipped = skipped;

        var allRecipes = new ArrayList<>(recipes);
        allRecipes.addAll(parseEssenceRecipes(this.essenceCosts));
        this.recipes = List.copyOf(allRecipes);

        var parentLookup = new HashMap<String, String>();
        for (var entry : this.parents.entrySet()) {
            if (!entry.getValue().isJsonArray()) continue;
            for (var child : entry.getValue().getAsJsonArray()) {
                if (child.isJsonPrimitive() && child.getAsJsonPrimitive().isString()) {
                    parentLookup.putIfAbsent(child.getAsString(), entry.getKey());
                }
            }
        }
        parentByChild = Map.copyOf(parentLookup);

        var shards = new HashMap<String, String>();
        var shardsLower = new HashMap<String, String>();
        var shardToBazaar = new HashMap<String, String>();
        var bazaarToShard = new HashMap<String, String>();
        var shardByCode = new HashMap<String, String>();
        var shardByAbilityLower = new HashMap<String, String>();
        var explicitlyListedInternalNames = new HashSet<String>();
        if (attributeShards != null
                && attributeShards.has("attributes")
                && attributeShards.get("attributes").isJsonArray()) {
            for (var el : attributeShards.getAsJsonArray("attributes")) {
                if (!el.isJsonObject()) continue;
                var obj = el.getAsJsonObject();
                String internalName = text(obj, "internalName", "").trim();
                if (internalName.isEmpty()) continue;
                explicitlyListedInternalNames.add(internalName);
                String display = text(obj, "displayName", "").trim();
                if (!display.isEmpty()) {
                    String normName = shardName(display);
                    if (!normName.isEmpty()) {
                        shards.putIfAbsent(normName, internalName);
                        shardsLower.putIfAbsent(normName.toLowerCase(Locale.ROOT), internalName);
                    }
                }
                String bzName = text(obj, "bazaarName", "").trim();
                if (!bzName.isEmpty()) {
                    shardToBazaar.putIfAbsent(internalName, bzName);
                    bazaarToShard.putIfAbsent(bzName, internalName);
                }
                String code = text(obj, "shardId", "").trim().toUpperCase(Locale.ROOT);
                if (!code.isEmpty()) {
                    shardByCode.putIfAbsent(code, internalName);
                }
                String ability = text(obj, "abilityName", "").trim().toLowerCase(Locale.ROOT);
                if (!ability.isEmpty()) {
                    shardByAbilityLower.putIfAbsent(ability, internalName);
                }
            }
        }
        for (var item : items.values()) {
            if (item.id().startsWith("ATTRIBUTE_SHARD_")) {
                String name = shardName(item.displayName());
                if (!name.isEmpty()) {
                    shards.putIfAbsent(name, item.id());
                    shardsLower.putIfAbsent(name.toLowerCase(Locale.ROOT), item.id());
                }
                if (!explicitlyListedInternalNames.contains(item.id())
                        && !shardToBazaar.containsKey(item.id())) {
                    String fallbackBz = fallbackShardBazaarId(item.displayName());
                    if (!fallbackBz.isEmpty()) {
                        shardToBazaar.putIfAbsent(item.id(), fallbackBz);
                        bazaarToShard.putIfAbsent(fallbackBz, item.id());
                    }
                }
            }
        }
        shardIdsByName = Map.copyOf(shards);
        shardIdsByNameLower = Map.copyOf(shardsLower);
        shardBazaarByNeuId = Map.copyOf(shardToBazaar);
        shardNeuIdByBazaar = Map.copyOf(bazaarToShard);
        shardNeuIdByCode = Map.copyOf(shardByCode);
        shardNeuIdByAbilityLower = Map.copyOf(shardByAbilityLower);

        var outputs = new HashMap<String, List<Recipe>>();
        var inputs = new HashMap<String, List<Recipe>>();
        for (var recipe : this.recipes) {
            if (!recipe.output.id.isEmpty()) {
                addUnique(outputs, recipe.output.id, recipe);
            }
            if (recipe.kind == Kind.MOB_LOOT && recipe.mobLoot != null) {
                if (!recipe.representative.isEmpty()) {
                    addUnique(outputs, recipe.representative, recipe);
                    addUnique(inputs, recipe.representative, recipe);
                }
                for (var drop : recipe.mobLoot.drops()) {
                    if (!drop.item().id().isEmpty()) {
                        addUnique(outputs, drop.item().id(), recipe);
                    }
                }
            } else if (recipe.kind == Kind.NPC_SHOP && !recipe.representative.isEmpty()) {
                addUnique(outputs, recipe.representative, recipe);
                addUnique(inputs, recipe.representative, recipe);
            }
            for (var ing : recipe.inputs) {
                if (!ing.id.isEmpty()) {
                    addUnique(inputs, ing.id, recipe);
                }
            }
        }
        outputs.replaceAll((k, v) -> List.copyOf(v));
        inputs.replaceAll((k, v) -> List.copyOf(v));
        recipesByOutput = Map.copyOf(outputs);
        usagesByInput = Map.copyOf(inputs);
    }

    private static void addUnique(Map<String, List<Recipe>> map, String key, Recipe recipe) {
        var list = map.computeIfAbsent(key, k -> new ArrayList<>());
        if (!list.contains(recipe)) list.add(recipe);
    }

    public static NeuData readZip(Path path) throws IOException {
        var items = new TreeMap<String, Item>();
        var recipes = new ArrayList<Recipe>();
        var overlays = new HashMap<String, String>();
        var parents = new JsonObject();
        var pets = new JsonObject();
        var essenceCosts = new JsonObject();
        var attributeShards = new JsonObject();
        int skipped = 0;
        try (var zip = new ZipFile(path.toFile())) {
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                if (entry.isDirectory()) continue;
                String name = entry.getName();
                int slash = name.indexOf('/');
                if (slash < 0) continue;
                String relative = name.substring(slash + 1);
                boolean item = relative.startsWith("items/") && relative.endsWith(".json");
                boolean overlay =
                        relative.startsWith("itemsOverlay/4903/") && relative.endsWith(".snbt");
                boolean isParent = relative.equals("constants/parents.json");
                boolean isPets = relative.equals("constants/petnums.json");
                boolean isEssence = relative.equals("constants/essencecosts.json");
                boolean isAttributeShards = relative.equals("constants/attribute_shards.json");
                if (!item && !overlay && !isParent && !isPets && !isEssence && !isAttributeShards)
                    continue;
                if (entry.getSize() > 8_000_000)
                    throw new IOException("Oversized NEU entry: " + relative);
                try (var reader =
                        new InputStreamReader(zip.getInputStream(entry), StandardCharsets.UTF_8)) {
                    if (overlay) {
                        overlays.put(
                                relative.substring(
                                        relative.lastIndexOf('/') + 1, relative.length() - 5),
                                readText(reader));
                        continue;
                    }
                    var json = JsonParser.parseReader(reader).getAsJsonObject();
                    if (item) {
                        String id =
                                text(
                                        json,
                                        "internalname",
                                        relative.substring(6, relative.length() - 5));
                        items.put(id, Item.fromJson(id, json));
                        recipes.addAll(parseRecipes(id, json));
                    } else if (isParent) {
                        parents = json;
                    } else if (isPets) {
                        pets = json;
                    } else if (isEssence) {
                        essenceCosts = json;
                    } else {
                        attributeShards = json;
                    }
                } catch (RuntimeException e) {
                    skipped++;
                }
            }
        }
        if (items.isEmpty()) throw new IOException("Repository contains no readable item data");
        return new NeuData(
                items, recipes, overlays, parents, pets, essenceCosts, attributeShards, skipped);
    }

    static String readText(Reader reader) throws IOException {
        var out = new StringBuilder();
        char[] b = new char[8192];
        int n;
        while ((n = reader.read(b)) >= 0) {
            out.append(b, 0, n);
            if (out.length() > 8_000_000) throw new IOException("Oversized data");
        }
        return out.toString();
    }

    /** Read the existing public NEU data directory, without Git/network or modifying it. */
    public static NeuData readDirectory(Path root) throws IOException {
        var items = new TreeMap<String, Item>();
        var recipes = new ArrayList<Recipe>();
        var overlays = new HashMap<String, String>();
        int skipped = 0;
        try (var files = Files.list(root.resolve("items"))) {
            for (Path file :
                    files.filter(p -> Files.isRegularFile(p) && p.toString().endsWith(".json"))
                            .sorted()
                            .toList()) {
                try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    var json = JsonParser.parseString(readText(reader)).getAsJsonObject();
                    String name = file.getFileName().toString();
                    String id = text(json, "internalname", name.substring(0, name.length() - 5));
                    items.put(id, Item.fromJson(id, json));
                    recipes.addAll(parseRecipes(id, json));
                } catch (RuntimeException e) {
                    skipped++;
                }
            }
        }
        Path overlayRoot = root.resolve("itemsOverlay/4903");
        if (Files.isDirectory(overlayRoot)) {
            try (var files = Files.list(overlayRoot)) {
                for (Path file :
                        files.filter(p -> Files.isRegularFile(p) && p.toString().endsWith(".snbt"))
                                .toList()) {
                    try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                        String name = file.getFileName().toString();
                        overlays.put(name.substring(0, name.length() - 5), readText(reader));
                    }
                }
            }
        }
        if (items.isEmpty()) throw new IOException("Repository contains no readable item data");
        return new NeuData(
                items,
                recipes,
                overlays,
                constant(root, "parents"),
                constant(root, "petnums"),
                constantOptional(root, "essencecosts"),
                constantOptional(root, "attribute_shards"),
                skipped);
    }

    private static JsonObject constant(Path root, String name) throws IOException {
        Path file = root.resolve("constants/" + name + ".json");
        if (!Files.isRegularFile(file)) return new JsonObject();
        try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return JsonParser.parseString(readText(reader)).getAsJsonObject();
        } catch (RuntimeException e) {
            throw new IOException("Invalid NEU constant " + name, e);
        }
    }

    private static JsonObject constantOptional(Path root, String name) {
        try {
            return constant(root, name);
        } catch (IOException e) {
            return new JsonObject();
        }
    }

    public static List<Recipe> parseRecipes(String owner, JsonObject item) {
        var out = new ArrayList<Recipe>();
        if (item.has("recipe") && item.get("recipe").isJsonObject()) {
            out.add(crafting(owner, item, item.getAsJsonObject("recipe")));
        }
        if (item.has("recipes") && item.get("recipes").isJsonArray()) {
            for (var value : item.getAsJsonArray("recipes")) {
                if (!value.isJsonObject()) continue;
                var r = value.getAsJsonObject();
                String type = text(r, "type", "");
                switch (type) {
                    case "crafting" -> out.add(crafting(owner, r, r));
                    case "forge" ->
                            out.add(
                                    new Recipe(
                                            Kind.FORGE,
                                            ingredients(r, "inputs"),
                                            new Ingredient(
                                                    text(r, "overrideOutputId", owner),
                                                    number(r, "count", 1)),
                                            text(r, "crafttext", text(item, "crafttext", "")),
                                            (int) number(r, "duration", 0),
                                            ""));
                    case "npc_shop" ->
                            out.add(
                                    new Recipe(
                                            Kind.NPC_SHOP,
                                            ingredients(r, "cost"),
                                            Ingredient.of(text(r, "result", "")),
                                            "",
                                            0,
                                            owner));
                    case "katgrade" -> {
                        var inputs = new ArrayList<Ingredient>();
                        inputs.add(Ingredient.of(text(r, "input", "")));
                        inputs.addAll(ingredients(r, "items"));
                        double coins = number(r, "coins", 0);
                        if (coins > 0) inputs.add(new Ingredient("SKYBLOCK_COIN", coins));
                        out.add(
                                new Recipe(
                                        Kind.KAT,
                                        List.copyOf(inputs),
                                        Ingredient.of(text(r, "output", owner)),
                                        "",
                                        (int) number(r, "time", 0),
                                        "KAT_NPC"));
                    }
                    case "trade" -> {
                        var cost = Ingredient.of(text(r, "cost", ""));
                        var result = Ingredient.of(text(r, "result", owner));
                        int min = r.has("min") ? (int) number(r, "min", -1) : -1;
                        int max = r.has("max") ? (int) number(r, "max", -1) : -1;
                        if (!cost.id().isEmpty() && !result.id().isEmpty()) {
                            out.add(
                                    new Recipe(
                                            Kind.TRADE,
                                            List.of(cost),
                                            result,
                                            "",
                                            0,
                                            "",
                                            min,
                                            max,
                                            null,
                                            null));
                        }
                    }
                    case "drops" -> {
                        var parsed = parseMobLoot(owner, item, r);
                        if (parsed != null) out.add(parsed);
                    }
                    default -> {}
                }
            }
        }
        return out.stream().filter(r -> r.kind == Kind.MOB_LOOT || !r.output.id.isBlank()).toList();
    }

    private static Recipe parseMobLoot(String owner, JsonObject item, JsonObject r) {
        if (!r.has("drops") || !r.get("drops").isJsonArray()) return null;
        var drops = new ArrayList<MobDrop>();
        for (var el : r.getAsJsonArray("drops")) {
            if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isString()) {
                var ing = Ingredient.of(el.getAsString());
                if (!ing.id().isEmpty()) drops.add(new MobDrop(ing, "", List.of()));
            } else if (el.isJsonObject()) {
                var obj = el.getAsJsonObject();
                var ing = Ingredient.of(text(obj, "id", ""));
                if (!ing.id().isEmpty()) {
                    drops.add(new MobDrop(ing, text(obj, "chance", ""), stringList(obj, "extra")));
                }
            }
        }
        if (drops.isEmpty()) return null;
        String mobName = text(r, "name", text(item, "displayname", owner));
        var info =
                new MobLootInfo(
                        mobName,
                        (int) number(r, "level", 0),
                        (int) number(r, "coins", 0),
                        (int) number(r, "combat_xp", 0),
                        (int) number(r, "fishing_xp", 0),
                        (int) number(r, "xp", 0),
                        stringList(r, "extra"),
                        List.copyOf(drops));
        return new Recipe(
                Kind.MOB_LOOT,
                List.of(),
                new Ingredient(owner, 1),
                "",
                0,
                owner,
                -1,
                -1,
                info,
                null);
    }

    public static List<Recipe> parseEssenceRecipes(JsonObject essenceCosts) {
        if (essenceCosts == null || essenceCosts.isEmpty()) return List.of();
        var out = new ArrayList<Recipe>();
        for (var entry : essenceCosts.entrySet()) {
            if (!entry.getValue().isJsonObject()) continue;
            String itemId = entry.getKey();
            var obj = entry.getValue().getAsJsonObject();
            String type = text(obj, "type", "");
            if (type.isBlank()) continue;
            var itemsMap =
                    obj.has("items") && obj.get("items").isJsonObject()
                            ? obj.getAsJsonObject("items")
                            : new JsonObject();
            var tiers = new ArrayList<EssenceTier>();
            var allInputs = new ArrayList<Ingredient>();
            String essenceId = "ESSENCE_" + type.trim().toUpperCase(Locale.ROOT);
            int totalEssence = 0;

            if (obj.has("dungeonize")) {
                int cost = (int) number(obj, "dungeonize", 0);
                var extras = ingredients(itemsMap, "dungeonize");
                if (cost > 0 || !extras.isEmpty()) {
                    tiers.add(new EssenceTier("Dungeonize", cost, extras));
                    totalEssence += cost;
                    allInputs.addAll(extras);
                }
            }
            for (int star = 1; star <= 15; star++) {
                String key = Integer.toString(star);
                if (!obj.has(key) && !itemsMap.has(key)) continue;
                int cost = (int) number(obj, key, 0);
                var extras = ingredients(itemsMap, key);
                if (cost > 0 || !extras.isEmpty()) {
                    tiers.add(new EssenceTier(star + "★", cost, extras));
                    totalEssence += cost;
                    allInputs.addAll(extras);
                }
            }
            if (tiers.isEmpty()) continue;
            if (totalEssence > 0) {
                allInputs.addFirst(new Ingredient(essenceId, totalEssence));
            }
            out.add(
                    new Recipe(
                            Kind.ESSENCE,
                            List.copyOf(allInputs),
                            new Ingredient(itemId, 1),
                            type,
                            0,
                            itemId,
                            -1,
                            -1,
                            null,
                            new EssenceInfo(type, List.copyOf(tiers))));
        }
        return out;
    }

    private static Recipe crafting(String owner, JsonObject meta, JsonObject grid) {
        var inputs = new ArrayList<Ingredient>(9);
        for (char row = 'A'; row <= 'C'; row++) {
            for (int col = 1; col <= 3; col++) {
                inputs.add(Ingredient.of(text(grid, "" + row + col, "")));
            }
        }
        String result = text(meta, "overrideOutputId", owner);
        return new Recipe(
                Kind.CRAFTING,
                List.copyOf(inputs),
                new Ingredient(result, number(meta, "count", 1)),
                text(meta, "crafttext", text(meta, "extraText", "")),
                0,
                "");
    }

    private static List<Ingredient> ingredients(JsonObject o, String key) {
        if (o == null || !o.has(key) || !o.get(key).isJsonArray()) return List.of();
        var out = new ArrayList<Ingredient>();
        for (var v : o.getAsJsonArray(key)) {
            if (v.isJsonPrimitive() && v.getAsJsonPrimitive().isString()) {
                var ing = Ingredient.of(v.getAsString());
                if (!ing.id().isEmpty()) out.add(ing);
            }
        }
        return List.copyOf(out);
    }

    private static List<String> stringList(JsonObject o, String key) {
        return dev.sanctuaryorbs.core.JsonUtil.stringList(o, key);
    }

    public static int parseRarityFromLore(List<String> lore) {
        if (lore == null || lore.isEmpty()) return -1;
        for (int i = lore.size() - 1; i >= 0; i--) {
            String clean = stripFormatting(lore.get(i)).trim().toUpperCase(Locale.ROOT);
            if (clean.isEmpty()) continue;
            // Strip optional recombobulated obfuscated markers ("a " / "a") at start/end
            String trimmed = clean.replaceFirst("^[A-Z]\\s+", "");
            for (int r = RARITY_NAMES.length - 1; r >= 0; r--) {
                String name = RARITY_NAMES[r];
                if (clean.equals(name)
                        || clean.startsWith(name + " ")
                        || trimmed.equals(name)
                        || trimmed.startsWith(name + " ")) {
                    return r;
                }
            }
        }
        return -1;
    }

    public static String rarityLabel(int rarity) {
        return rarity >= 0 && rarity < RARITY_NAMES.length ? RARITY_NAMES[rarity] : "";
    }

    public static int rarityColor(int rarity) {
        return switch (rarity) {
            case 0 -> 0xffffffff; // COMMON
            case 1 -> 0xff55ff55; // UNCOMMON
            case 2 -> 0xff5555ff; // RARE
            case 3 -> 0xffaa00aa; // EPIC
            case 4 -> 0xffffaa00; // LEGENDARY
            case 5 -> 0xffff55ff; // MYTHIC
            case 6 -> 0xff55ffff; // DIVINE
            case 7, 8 -> 0xffff5555; // SPECIAL / VERY SPECIAL
            case 9, 10 -> 0xffaa0000; // ULTIMATE / SUPREME
            default -> 0xffaaaaaa;
        };
    }

    public static String stripFormatting(String s) {
        return dev.sanctuaryorbs.core.SkyblockContext.stripFormatting(s);
    }

    public static String text(JsonObject o, String key, String fallback) {
        return dev.sanctuaryorbs.core.JsonUtil.string(o, key, fallback);
    }

    public static double number(JsonObject o, String key, double fallback) {
        return dev.sanctuaryorbs.core.JsonUtil.nonNegativeNumber(o, key, fallback);
    }

    public static String shardName(String name) {
        name = stripFormatting(name).trim();
        if (name.startsWith("BUY ")) name = name.substring(4).trim();
        else if (name.startsWith("SELL ")) name = name.substring(5).trim();
        int end = name.indexOf(" Shard");
        if (end >= 0) name = name.substring(0, end);
        else name = TRAILING_COUNT_PATTERN.matcher(name).replaceFirst("");
        return name.trim();
    }

    public static String fallbackShardBazaarId(String displayName) {
        String base = shardName(displayName);
        if (base.isEmpty()) return "";
        String exc = SHARD_BAZAAR_EXCEPTIONS.get(base.toLowerCase(Locale.ROOT));
        if (exc != null) return exc;
        String token =
                base.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_").replaceAll("^_|_$", "");
        return token.isEmpty() ? "" : "SHARD_" + token;
    }

    public String resolveShardNeuId(String displayName, List<String> cleanLore) {
        if (cleanLore != null) {
            for (String line : cleanLore) {
                if (line == null || line.isEmpty()) continue;
                String upper = line.toUpperCase(Locale.ROOT);
                if (!upper.contains("SHARD") && !upper.contains("SOURCE:")) continue;
                var m = SHARD_ID_CODE_PATTERN.matcher(line);
                while (m.find()) {
                    String found = shardNeuIdByCode.get(m.group(1).toUpperCase(Locale.ROOT));
                    if (found != null) return found;
                }
            }
        }
        String norm = shardName(displayName).toLowerCase(Locale.ROOT);
        if (!norm.isEmpty()) {
            String byName = shardIdsByNameLower.get(norm);
            if (byName != null) return byName;
        }
        boolean hasShardContext = false;
        if (cleanLore != null) {
            for (String line : cleanLore) {
                if (line == null || line.isEmpty()) continue;
                String trimmed = line.trim();
                String lower = trimmed.toLowerCase(Locale.ROOT);
                if (lower.startsWith("source:")) {
                    hasShardContext = true;
                    String after =
                            shardName(trimmed.substring("source:".length()))
                                    .toLowerCase(Locale.ROOT);
                    if (!after.isEmpty()) {
                        String bySource = shardIdsByNameLower.get(after);
                        if (bySource != null) return bySource;
                    }
                } else if (lower.contains("shard")
                        || lower.contains("hunting box")
                        || lower.contains("syphon")) {
                    hasShardContext = true;
                }
            }
        }
        if (hasShardContext && displayName != null && !displayName.isEmpty()) {
            String ability =
                    TRAILING_ROMAN_PATTERN
                            .matcher(stripFormatting(displayName).trim())
                            .replaceFirst("")
                            .trim()
                            .toLowerCase(Locale.ROOT);
            if (!ability.isEmpty()) {
                String byAbility = shardNeuIdByAbilityLower.get(ability);
                if (byAbility != null) return byAbility;
            }
        }
        return "";
    }
}
