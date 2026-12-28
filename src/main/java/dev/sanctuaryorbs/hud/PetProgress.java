package dev.sanctuaryorbs.hud;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Pure calculation from server-observed petInfo; never extrapolates skill XP. Numeric XP ladder:
 * NotEnoughUpdates-REPO/constants/pets.json, MIT, Moulberry (2020). Cross-checked with Wiki
 * Pet/LevelingData revision 853914; see REFERENCES.md.
 */
public record PetProgress(
        boolean known,
        String type,
        String tier,
        int level,
        int maxLevel,
        double levelXp,
        double levelRequiredXp,
        double totalXp,
        double maxXp) {
    private static final PetProgress UNKNOWN = new PetProgress(false, "", "", 0, 0, 0, 0, 0, 0);
    private static final Pattern ITEM_LEVEL = Pattern.compile("^\\[Lvl (\\d{1,4})]\\s+\\S.*$");

    /** A server-displayed level is useful even when this mod does not know the XP curve. */
    public record ObservedLevel(boolean known, String type, int level, int maxLevel) {
        public boolean maxed() {
            return known && level == maxLevel;
        }
    }

    private static final ObservedLevel UNKNOWN_LEVEL = new ObservedLevel(false, "", 0, 0);
    private static final int[] COSTS = {
        100, 110, 120, 130, 145, 160, 175, 190, 210, 230, 250, 275, 300, 330, 360, 400, 440, 490,
        540, 600, 660, 730, 800, 880, 960, 1050, 1150, 1260, 1380, 1510, 1650, 1800, 1960, 2130,
        2310, 2500, 2700, 2920, 3160, 3420, 3700, 4000, 4350, 4750, 5200, 5700, 6300, 7000, 7800,
        8700, 9700, 10800, 12000, 13300, 14700, 16200, 17800, 19500, 21300, 23200, 25200, 27400,
        29800, 32400, 35200, 38200, 41400, 44800, 48400, 52200, 56200, 60400, 64800, 69400, 74200,
        79200, 84700, 90700, 97200, 104200, 111700, 119700, 128200, 137200, 146700, 156700, 167700,
        179700, 192700, 206700, 221700, 237700, 254700, 272700, 291700, 311700, 333700, 357700,
        383700, 411700, 441700, 476700, 516700, 561700, 611700, 666700, 726700, 791700, 861700,
        936700, 1016700, 1101700, 1191700, 1286700, 1386700, 1496700, 1616700, 1746700, 1886700
    };
    private static final Map<String, Integer> OFFSETS =
            Map.of(
                    "COMMON",
                    0,
                    "UNCOMMON",
                    6,
                    "RARE",
                    11,
                    "EPIC",
                    16,
                    "LEGENDARY",
                    20,
                    "MYTHIC",
                    20,
                    "SPECIAL",
                    16,
                    "VERY_SPECIAL",
                    20);
    private static final Set<String> DRAGONS =
            Set.of("GOLDEN_DRAGON", "JADE_DRAGON", "ROSE_DRAGON");
    // A future/unrecognized pet may have a special curve: do not assume it is a level-100 pet.
    // Montezuma uses souls, and Eagle starts at level 100; neither has an ordinary XP ladder.
    private static final Set<String> TYPES =
            Set.of(
                    "ANKYLOSAURUS",
                    "AMMONITE",
                    "ARMADILLO",
                    "BABY_YETI",
                    "BAL",
                    "BAT",
                    "BEE",
                    "BINGO",
                    "BLACK_CAT",
                    "BLAZE",
                    "BLUE_WHALE",
                    "CHICKEN",
                    "CROW",
                    "DOLPHIN",
                    "EERIE",
                    "ELEPHANT",
                    "ENDER_DRAGON",
                    "ENDERMAN",
                    "ENDERMITE",
                    "FLYING_FISH",
                    "FROG",
                    "GHOUL",
                    "GIRAFFE",
                    "GLACITE_GOLEM",
                    "GOBLIN",
                    "GOLDEN_DRAGON",
                    "GOLEM",
                    "GRANDMA_WOLF",
                    "GRIFFIN",
                    "GUARDIAN",
                    "HEDGEHOG",
                    "HERMIT_CRAB",
                    "HORSE",
                    "HOUND",
                    "JADE_DRAGON",
                    "JELLYFISH",
                    "JERRY",
                    "KUUDRA",
                    "LION",
                    "MAGMA_CUBE",
                    "MAMMOTH",
                    "MEGALODON",
                    "MITHRIL_GOLEM",
                    "MOLE",
                    "MONKEY",
                    "MOOSHROOM_COW",
                    "MOSQUITO",
                    "OCELOT",
                    "ORCHID_MANTIS",
                    "OWL",
                    "PARROT",
                    "PENGUIN",
                    "PHOENIX",
                    "PIG",
                    "PIGMAN",
                    "PRECURSOR_DRONE",
                    "RABBIT",
                    "RAT",
                    "REINDEER",
                    "RIFT_FERRET",
                    "ROCK",
                    "ROSE_DRAGON",
                    "SCATHA",
                    "SEAL",
                    "SHEEP",
                    "SILVERFISH",
                    "SKELETON",
                    "SKELETON_HORSE",
                    "SLOTH",
                    "SLUG",
                    "SNAIL",
                    "SNOWMAN",
                    "SPIDER",
                    "SPINOSAURUS",
                    "SPIRIT",
                    "SQUID",
                    "TYRANNOSAURUS",
                    "TARANTULA",
                    "TIGER",
                    "TURTLE",
                    "DROPLET_WISP",
                    "FROST_WISP",
                    "GLACIAL_WISP",
                    "SUBZERO_WISP",
                    "WITCH",
                    "WITHER_SKELETON",
                    "WOLF",
                    "ZOMBIE");

    public static PetProgress unknown() {
        return UNKNOWN;
    }

    public static ObservedLevel unknownLevel() {
        return UNKNOWN_LEVEL;
    }

    // #if CHEAT
    /** Unrecognized pet names cannot safely imply a level-100 cap. */
    public static ObservedLevel alertLevel(String name, int level) {
        String type = normalize(name);
        if (type.equals("GOLDEN_DRAGON_EGG")) type = "GOLDEN_DRAGON";
        return TYPES.contains(type) ? observedLevel(type, level) : UNKNOWN_LEVEL;
    }
    // #endif

    public static ObservedLevel observedLevel(String type, int level) {
        type = normalize(type);
        int cap = DRAGONS.contains(type) ? 200 : 100;
        if (!type.matches("[A-Z][A-Z0-9_]*") || level < 1 || level > cap) return UNKNOWN_LEVEL;
        return new ObservedLevel(true, type, level, cap);
    }

    /**
     * Only call with the current real, menu-confirmed Pet stack, never a repository placeholder.
     */
    public static ObservedLevel itemLevel(String petInfo, String displayName) {
        try {
            var info = JsonParser.parseString(petInfo).getAsJsonObject();
            if (!info.has("type")
                    || !info.get("type").isJsonPrimitive()
                    || !info.getAsJsonPrimitive("type").isString()) return UNKNOWN_LEVEL;
            var match = ITEM_LEVEL.matcher(EquipmentPetData.clean(displayName));
            return match.matches()
                    ? observedLevel(
                            info.get("type").getAsString(), Integer.parseInt(match.group(1)))
                    : UNKNOWN_LEVEL;
        } catch (RuntimeException ignored) {
            return UNKNOWN_LEVEL;
        }
    }

    public static PetProgress parse(String petInfo) {
        if (petInfo == null || petInfo.isBlank()) return UNKNOWN;
        try {
            return parse(JsonParser.parseString(petInfo).getAsJsonObject());
        } catch (RuntimeException ignored) {
            return UNKNOWN;
        }
    }

    public static PetProgress parse(JsonObject petInfo) {
        if (petInfo == null) return UNKNOWN;
        try {
            // Missing XP is unknown, not zero. Item-repository placeholder pets are not
            // observations.
            if (!petInfo.has("type")
                    || !petInfo.has("tier")
                    || !petInfo.has("exp")
                    || !petInfo.get("exp").isJsonPrimitive()
                    || !petInfo.getAsJsonPrimitive("exp").isNumber()) return UNKNOWN;
            String type = normalize(petInfo.get("type").getAsString());
            String tier = normalize(petInfo.get("tier").getAsString());
            if (petInfo.has("heldItem")
                    && !petInfo.get("heldItem").isJsonNull()
                    && "PET_ITEM_TIER_BOOST".equals(petInfo.get("heldItem").getAsString())) {
                tier =
                        switch (tier) {
                            case "COMMON" -> "UNCOMMON";
                            case "UNCOMMON" -> "RARE";
                            case "RARE" -> "EPIC";
                            case "EPIC" -> "LEGENDARY";
                            default -> tier;
                        };
            }
            return calculate(type, tier, petInfo.get("exp").getAsDouble());
        } catch (RuntimeException ignored) {
            return UNKNOWN;
        }
    }

    /** tier is the effective rarity (including a Tier Boost, if present). */
    public static PetProgress calculate(String type, String tier, double totalXp) {
        type = normalize(type);
        tier = normalize(tier);
        Integer offset = OFFSETS.get(tier);
        if (offset == null || !TYPES.contains(type) || !Double.isFinite(totalXp) || totalXp < 0)
            return UNKNOWN;
        boolean dragon = DRAGONS.contains(type);
        if (dragon && !tier.equals("LEGENDARY")) return UNKNOWN;
        if (type.equals("BINGO")) offset = 0;
        int cap = dragon ? 200 : 100;
        double max = 0;
        for (int i = 0; i < cap - 1; i++) max += cost(i, offset);
        if (totalXp >= max) return new PetProgress(true, type, tier, cap, cap, 0, 0, totalXp, max);
        double spent = 0;
        for (int i = 0; i < cap - 1; i++) {
            int required = cost(i, offset);
            if (totalXp < spent + required)
                return new PetProgress(
                        true, type, tier, i + 1, cap, totalXp - spent, required, totalXp, max);
            spent += required;
        }
        return UNKNOWN;
    }

    /** Converts an observed current-level XP value; no unobserved gain is estimated. */
    public static PetProgress fromLevel(String type, String tier, int level, double levelXp) {
        var base = calculate(type, tier, 0);
        if (!base.known
                || level < 1
                || level > base.maxLevel
                || !Double.isFinite(levelXp)
                || levelXp < 0) return UNKNOWN;
        // A confirmed maximum level proves the threshold was reached, not any overflow amount.
        if (level == base.maxLevel)
            return levelXp == 0 ? calculate(base.type, base.tier, base.maxXp) : UNKNOWN;
        int offset = base.type.equals("BINGO") ? 0 : OFFSETS.get(base.tier);
        int required = cost(level - 1, offset);
        if (levelXp >= required)
            return UNKNOWN; // Mixed level/XP packet updates do not define a stable observation.
        double total = levelXp;
        for (int i = 0; i < level - 1; i++) total += cost(i, offset);
        return calculate(base.type, base.tier, total);
    }

    private static int cost(int index, int offset) {
        return index < 99 ? COSTS[index + offset] : 1_886_700;
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
    }

    public boolean maxed() {
        return known && level >= (DRAGONS.contains(type) ? 200 : 100);
    }

    public double levelFraction() {
        return !known ? 0 : maxed() ? 1 : Math.clamp(levelXp / levelRequiredXp, 0, 1);
    }

    public double totalFraction() {
        return !known ? 0 : Math.clamp(totalXp / maxXp, 0, 1);
    }

    public double remainingXp() {
        return known ? Math.max(0, maxXp - totalXp) : 0;
    }
}
