package dev.sanctuaryorbs;

import java.util.*;

/**
 * Pure Java state and game rules for the singleplayer Experimentation Table simulator.
 * Zero Minecraft or Cheat-only imports so both editions compile and JUnit can test directly.
 */
public final class ExperimentSimState {
    public static final int MAX_RENEWALS = 3;
    public static final int RENEW_XP_COST = 100;
    public static final int[] RENEW_BITS_COSTS = {150, 300, 500};

    public enum ChronoTier {
        HIGH("High Experiment", 3, 2, "Enchanting XX"),
        GRAND("Grand Experiment", 5, 2, "Enchanting XXV"),
        SUPREME("Supreme Experiment", 7, 2, "Enchanting XXX"),
        TRANSCENDENT("Transcendent Experiment", 8, 2, "Enchanting XXXV"),
        METAPHYSICAL("Metaphysical Experiment", 10, 3, "Enchanting XL");

        public final String itemName;
        public final int colorCount;
        public final int maxBonus;
        public final String requirement;

        ChronoTier(String itemName, int colorCount, int maxBonus, String requirement) {
            this.itemName = itemName;
            this.colorCount = colorCount;
            this.maxBonus = maxBonus;
            this.requirement = requirement;
        }
    }

    public enum UltraTier {
        SUPREME("Supreme Experiment", 3, 7, 2, "Enchanting XXV"),
        TRANSCENDENT("Transcendent Experiment", 4, 7, 3, "Enchanting XXX"),
        METAPHYSICAL("Metaphysical Experiment", 4, 9, 3, "Enchanting XL");

        public final String itemName;
        public final int rows;
        public final int cols;
        public final int maxBonus;
        public final String requirement;

        UltraTier(String itemName, int rows, int cols, int maxBonus, String requirement) {
            this.itemName = itemName;
            this.rows = rows;
            this.cols = cols;
            this.maxBonus = maxBonus;
            this.requirement = requirement;
        }
    }

    public enum PairsTier {
        BEGINNER("Beginner Experiment", 25, 14, 12, "Enchanting X"),
        HIGH("High Experiment", 50, 14, 14, "Enchanting XV"),
        GRAND("Grand Experiment", 75, 20, 16, "Enchanting XX"),
        SUPREME("Supreme Experiment", 100, 20, 18, "Enchanting XXV"),
        TRANSCENDENT("Transcendent Experiment", 200, 28, 20, "Enchanting XXX"),
        METAPHYSICAL("Metaphysical Experiment", 350, 28, 22, "Enchanting XL");

        public final String itemName;
        public final int xpCost;
        public final int boardSize;
        public final int baseClicks;
        public final String requirement;

        PairsTier(String itemName, int xpCost, int boardSize, int baseClicks, String requirement) {
            this.itemName = itemName;
            this.xpCost = xpCost;
            this.boardSize = boardSize;
            this.baseClicks = baseClicks;
            this.requirement = requirement;
        }
    }

    public enum BottleType {
        NORMAL("Experience Bottle", 5),
        GRAND("Grand Experience Bottle", 35),
        TITANIC("Titanic Experience Bottle", 200),
        COLOSSAL("Colossal Experience Bottle", 350);

        public final String itemName;
        public final int levelGain;

        BottleType(String itemName, int levelGain) {
            this.itemName = itemName;
            this.levelGain = levelGain;
        }
    }

    public record ColorPair(int topSlot, int bottomSlot, String name, String glassItem, String terracottaItem) {
        public boolean contains(int slot) {
            return slot == topSlot || slot == bottomSlot;
        }
    }

    public record SuperpairsCard(
        String pairKey,
        String name,
        String itemKey,
        List<String> lore,
        boolean powerup,
        int clickBonus,
        boolean instantFind
    ) {}

    public enum ClickOutcome {
        IGNORED,
        POWERUP_BONUS,
        POWERUP_INSTANT,
        REVEALED_FIRST,
        MATCHED_PAIR,
        INSTANT_MATCHED,
        MISMATCH_RESOLVING
    }

    public static final class SuperpairsBoard {
        private final List<Integer> slots;
        private final Map<Integer, SuperpairsCard> cards = new HashMap<>();
        private final Set<Integer> matched = new HashSet<>();
        private final List<SuperpairsCard> wonRewards = new ArrayList<>();
        private int remainingClicks;
        private int firstSlot = -1;
        private int secondSlot = -1;
        private boolean resolving;
        private boolean instantFind;

        public SuperpairsBoard(List<Integer> slots, Map<Integer, SuperpairsCard> layout, int startingClicks) {
            this.slots = List.copyOf(slots);
            this.cards.putAll(layout);
            this.remainingClicks = Math.max(0, startingClicks);
        }

        public List<Integer> slots() { return slots; }
        public SuperpairsCard card(int slot) { return cards.get(slot); }
        public int remainingClicks() { return remainingClicks; }
        public int firstSlot() { return firstSlot; }
        public int secondSlot() { return secondSlot; }
        public boolean isResolving() { return resolving; }
        public boolean isInstantFind() { return instantFind; }
        public boolean isMatched(int slot) { return matched.contains(slot); }
        public boolean isVisible(int slot) { return matched.contains(slot) || slot == firstSlot || slot == secondSlot; }
        public List<SuperpairsCard> wonRewards() { return List.copyOf(wonRewards); }

        public boolean allMatched() {
            for (int slot : slots) {
                SuperpairsCard c = cards.get(slot);
                if (c != null && !c.powerup && !matched.contains(slot)) return false;
            }
            return true;
        }

        public ClickOutcome click(int slot) {
            if (resolving || remainingClicks <= 0) return ClickOutcome.IGNORED;
            SuperpairsCard card = cards.get(slot);
            if (card == null || matched.contains(slot) || slot == firstSlot || slot == secondSlot) {
                return ClickOutcome.IGNORED;
            }
            if (card.powerup) {
                matched.add(slot);
                if (card.instantFind) {
                    instantFind = true;
                    return ClickOutcome.POWERUP_INSTANT;
                }
                remainingClicks += card.clickBonus;
                return ClickOutcome.POWERUP_BONUS;
            }

            remainingClicks--;
            if (firstSlot < 0) {
                if (instantFind) {
                    instantFind = false;
                    int mate = findMate(slot, card.pairKey);
                    matched.add(slot);
                    if (mate >= 0) matched.add(mate);
                    wonRewards.add(card);
                    return ClickOutcome.INSTANT_MATCHED;
                }
                firstSlot = slot;
                return ClickOutcome.REVEALED_FIRST;
            }

            SuperpairsCard firstCard = cards.get(firstSlot);
            if (firstCard != null && firstCard.pairKey.equals(card.pairKey)) {
                matched.add(firstSlot);
                matched.add(slot);
                wonRewards.add(firstCard);
                firstSlot = -1;
                secondSlot = -1;
                return ClickOutcome.MATCHED_PAIR;
            }
            secondSlot = slot;
            resolving = true;
            return ClickOutcome.MISMATCH_RESOLVING;
        }

        public void finishResolve() {
            if (!resolving) return;
            firstSlot = -1;
            secondSlot = -1;
            resolving = false;
        }

        private int findMate(int slot, String pairKey) {
            for (int s : slots) {
                if (s == slot || matched.contains(s)) continue;
                SuperpairsCard c = cards.get(s);
                if (c != null && !c.powerup && c.pairKey.equals(pairKey)) return s;
            }
            return -1;
        }
    }

    private static final ColorPair[] ALL_COLOR_PAIRS = {
        new ColorPair(11, 20, "Red", "minecraft:red_stained_glass", "minecraft:red_terracotta"),
        new ColorPair(12, 21, "Blue", "minecraft:blue_stained_glass", "minecraft:blue_terracotta"),
        new ColorPair(13, 22, "Lime", "minecraft:lime_stained_glass", "minecraft:lime_terracotta"),
        new ColorPair(14, 23, "Yellow", "minecraft:yellow_stained_glass", "minecraft:yellow_terracotta"),
        new ColorPair(15, 24, "Aqua", "minecraft:light_blue_stained_glass", "minecraft:light_blue_terracotta"),
        new ColorPair(29, 38, "Pink", "minecraft:pink_stained_glass", "minecraft:pink_terracotta"),
        new ColorPair(30, 39, "Green", "minecraft:green_stained_glass", "minecraft:green_terracotta"),
        new ColorPair(31, 40, "Cyan", "minecraft:cyan_stained_glass", "minecraft:cyan_terracotta"),
        new ColorPair(32, 41, "Orange", "minecraft:orange_stained_glass", "minecraft:orange_terracotta"),
        new ColorPair(33, 42, "Purple", "minecraft:purple_stained_glass", "minecraft:purple_terracotta")
    };

    private static final String[] ULTRA_RARE_BOOKS = {
        "Sharpness VII", "Growth VII", "Protection VII", "Giant Killer VII", "Looting V"
    };

    private static final SuperpairsCard[] RARE_POOL = {
        new SuperpairsCard("rare:sharp6", "Enchanted Book", "minecraft:enchanted_book", List.of("Sharpness VI", "", "RARE"), false, 0, false),
        new SuperpairsCard("rare:growth6", "Enchanted Book", "minecraft:enchanted_book", List.of("Growth VI", "", "RARE"), false, 0, false),
        new SuperpairsCard("rare:prot6", "Enchanted Book", "minecraft:enchanted_book", List.of("Protection VI", "", "RARE"), false, 0, false),
        new SuperpairsCard("rare:gk6", "Enchanted Book", "minecraft:enchanted_book", List.of("Giant Killer VI", "", "RARE"), false, 0, false),
        new SuperpairsCard("rare:tk6", "Enchanted Book", "minecraft:enchanted_book", List.of("Titan Killer VI", "", "RARE"), false, 0, false),
        new SuperpairsCard("rare:serum", "Metaphysical Serum", "minecraft:amethyst_shard", List.of("Increases Superpairs clicks!", "", "RARE"), false, 0, false),
        new SuperpairsCard("rare:fish", "Experiment the Fish", "minecraft:cod", List.of("Special reward", "", "RARE"), false, 0, false),
        new SuperpairsCard("rare:guardian", "[Lvl 1] Guardian", "minecraft:prismarine_shard", List.of("Enchanting Pet", "", "RARE"), false, 0, false)
    };

    private static final SuperpairsCard[] XP_POOL = {
        new SuperpairsCard("xp:42k", "42k Enchanting Exp", "minecraft:cocoa_beans", List.of("Enchanting Exp"), false, 0, false),
        new SuperpairsCard("xp:85k", "85k Enchanting Exp", "minecraft:lime_dye", List.of("Enchanting Exp"), false, 0, false),
        new SuperpairsCard("xp:125k", "125k Enchanting Exp", "minecraft:orange_dye", List.of("Enchanting Exp"), false, 0, false),
        new SuperpairsCard("xp:136k", "136k Enchanting Exp", "minecraft:red_dye", List.of("Enchanting Exp"), false, 0, false),
        new SuperpairsCard("xp:148k", "148k Enchanting Exp", "minecraft:yellow_dye", List.of("Enchanting Exp"), false, 0, false),
        new SuperpairsCard("xp:165k", "165k Enchanting Exp", "minecraft:cyan_dye", List.of("Enchanting Exp"), false, 0, false),
        new SuperpairsCard("xp:210k", "210k Enchanting Exp", "minecraft:light_blue_dye", List.of("Enchanting Exp"), false, 0, false),
        new SuperpairsCard("xp:280k", "280k Enchanting Exp", "minecraft:purple_dye", List.of("Enchanting Exp"), false, 0, false),
        new SuperpairsCard("xp:310k", "310k Enchanting Exp", "minecraft:magenta_dye", List.of("Enchanting Exp"), false, 0, false),
        new SuperpairsCard("xp:360k", "360k Enchanting Exp", "minecraft:pink_dye", List.of("Enchanting Exp"), false, 0, false)
    };

    public int bits;
    public int renewalsToday;
    public int normalBottles;
    public int grandBottles;
    public int titanicBottles;
    public int colossalBottles;
    public boolean chronoDone;
    public boolean ultraDone;
    public boolean superpairsDone;
    public int bonusClicks;

    public ExperimentSimState() {
        resetDay();
    }

    public void resetDay() {
        bits = 5000;
        renewalsToday = 0;
        normalBottles = 20;
        grandBottles = 20;
        titanicBottles = 10;
        colossalBottles = 5;
        chronoDone = false;
        ultraDone = false;
        superpairsDone = false;
        bonusClicks = 0;
    }

    public int nextRenewBitsCost() {
        return RENEW_BITS_COSTS[Math.clamp(renewalsToday, 0, RENEW_BITS_COSTS.length - 1)];
    }

    public boolean canRenew(int playerXp) {
        return renewalsToday < MAX_RENEWALS && bits >= nextRenewBitsCost() && playerXp >= RENEW_XP_COST;
    }

    /** Deducts Bits and increments renewalsToday, clearing round flags. Returns XP level cost, or -1 if blocked. */
    public int tryRenew(int playerXp) {
        if (!canRenew(playerXp)) return -1;
        bits -= nextRenewBitsCost();
        renewalsToday++;
        chronoDone = false;
        ultraDone = false;
        superpairsDone = false;
        bonusClicks = 0;
        return RENEW_XP_COST;
    }

    public int bottleStock(BottleType type) {
        return switch (type) {
            case NORMAL -> normalBottles;
            case GRAND -> grandBottles;
            case TITANIC -> titanicBottles;
            case COLOSSAL -> colossalBottles;
        };
    }

    public void setBottleStock(BottleType type, int count) {
        int clamped = Math.max(0, count);
        switch (type) {
            case NORMAL -> normalBottles = clamped;
            case GRAND -> grandBottles = clamped;
            case TITANIC -> titanicBottles = clamped;
            case COLOSSAL -> colossalBottles = clamped;
        }
    }

    public int levelAfterBottle(int currentXp, BottleType type) {
        return currentXp + type.levelGain;
    }

    /** Consumes one bottle if owned. Returns the player's new XP level, or -1 if out of stock. */
    public int consumeBottle(BottleType type, int currentXp) {
        int stock = bottleStock(type);
        if (stock <= 0) return -1;
        setBottleStock(type, stock - 1);
        return levelAfterBottle(currentXp, type);
    }

    public static int chronoBonusClicks(ChronoTier tier, int bestChain) {
        if (bestChain >= 9 && tier.maxBonus >= 3) return 3;
        if (bestChain >= 6) return 2;
        if (bestChain >= 2) return 1;
        return 0;
    }

    public static int ultraBonusClicks(UltraTier tier, int bestSeries) {
        if (bestSeries >= 6 && tier.maxBonus >= 3) return 3;
        if (bestSeries >= 4) return 2;
        if (bestSeries >= 2) return 1;
        return 0;
    }

    public static List<Integer> superpairsSlots(int boardSize) {
        var list = new ArrayList<Integer>(boardSize);
        if (boardSize == 14) {
            for (int r = 2; r <= 3; r++) for (int c = 1; c <= 7; c++) list.add(r * 9 + c);
        } else if (boardSize == 20) {
            for (int r = 1; r <= 4; r++) for (int c = 2; c <= 6; c++) list.add(r * 9 + c);
        } else {
            for (int r = 1; r <= 4; r++) for (int c = 1; c <= 7; c++) list.add(r * 9 + c);
        }
        return list;
    }

    public static List<Integer> ultrasequencerSlots(UltraTier tier) {
        var list = new ArrayList<Integer>(tier.rows * tier.cols);
        int startCol = tier.cols == 9 ? 0 : 1;
        for (int r = 1; r <= tier.rows; r++) {
            for (int c = startCol; c < startCol + tier.cols; c++) {
                list.add(r * 9 + c);
            }
        }
        return list;
    }

    public static List<ColorPair> chronoColorPairs(ChronoTier tier) {
        return switch (tier) {
            case HIGH -> List.of(ALL_COLOR_PAIRS[1], ALL_COLOR_PAIRS[2], ALL_COLOR_PAIRS[3]);
            case GRAND -> List.of(ALL_COLOR_PAIRS[0], ALL_COLOR_PAIRS[1], ALL_COLOR_PAIRS[2], ALL_COLOR_PAIRS[3], ALL_COLOR_PAIRS[4]);
            case SUPREME -> List.of(
                ALL_COLOR_PAIRS[0], ALL_COLOR_PAIRS[1], ALL_COLOR_PAIRS[2], ALL_COLOR_PAIRS[3],
                ALL_COLOR_PAIRS[5], ALL_COLOR_PAIRS[6], ALL_COLOR_PAIRS[7]
            );
            case TRANSCENDENT -> List.of(
                ALL_COLOR_PAIRS[0], ALL_COLOR_PAIRS[1], ALL_COLOR_PAIRS[2], ALL_COLOR_PAIRS[3],
                ALL_COLOR_PAIRS[5], ALL_COLOR_PAIRS[6], ALL_COLOR_PAIRS[7], ALL_COLOR_PAIRS[8]
            );
            case METAPHYSICAL -> List.of(ALL_COLOR_PAIRS);
        };
    }

    public static SuperpairsBoard generateSuperpairs(PairsTier tier, int bonusClicks, Random rng) {
        List<Integer> slots = superpairsSlots(tier.boardSize);
        List<SuperpairsCard> deck = new ArrayList<>(slots.size());
        int remaining = slots.size();

        if (tier.boardSize >= 20) {
            deck.add(new SuperpairsCard(
                "powerup:click", "+479,095 XP", "minecraft:lapis_block",
                List.of("+1 Click", "Instant powerup!", "Click any to proceed!"),
                true, 1, false
            ));
            deck.add(new SuperpairsCard(
                "powerup:instant", "Instant Find", "minecraft:diamond",
                List.of("Powerup for next click!", "Finds the pair of your next click!"),
                true, 0, true
            ));
            remaining -= 2;
        }

        int pairCount = remaining / 2;
        int pairsAdded = 0;

        boolean highTier = tier == PairsTier.TRANSCENDENT || tier == PairsTier.METAPHYSICAL;
        if (highTier && pairsAdded < pairCount && rng.nextDouble() < 0.35) {
            String book = ULTRA_RARE_BOOKS[rng.nextInt(ULTRA_RARE_BOOKS.length)];
            var card = new SuperpairsCard(
                "ultra:" + book.toLowerCase(Locale.ROOT), "Enchanted Book", "minecraft:enchanted_book",
                List.of(book, "", "ULTRA-RARE"), false, 0, false
            );
            deck.add(card);
            deck.add(card);
            pairsAdded++;
        }

        var rares = new ArrayList<>(List.of(RARE_POOL));
        Collections.shuffle(rares, rng);
        int rarePairs = tier.boardSize >= 28 ? 2 : 1;
        for (int i = 0; i < rarePairs && pairsAdded < pairCount; i++) {
            var card = rares.get(i);
            deck.add(card);
            deck.add(card);
            pairsAdded++;
        }

        int bottlePairs = tier.boardSize >= 28 ? 2 : 1;
        SuperpairsCard grandBottle = new SuperpairsCard(
            "bottle:grand", "Grand Experience Bottle", "minecraft:experience_bottle",
            List.of("Experience Bottle"), false, 0, false
        );
        SuperpairsCard titanicBottle = new SuperpairsCard(
            "bottle:titanic", "Titanic Experience Bottle", "minecraft:experience_bottle",
            List.of("Experience Bottle"), false, 0, false
        );
        for (int i = 0; i < bottlePairs && pairsAdded < pairCount; i++) {
            var card = i == 0 ? grandBottle : titanicBottle;
            deck.add(card);
            deck.add(card);
            pairsAdded++;
        }

        var xps = new ArrayList<>(List.of(XP_POOL));
        Collections.shuffle(xps, rng);
        int xpIdx = 0;
        while (pairsAdded < pairCount) {
            var card = xps.get(xpIdx % xps.size());
            xpIdx++;
            deck.add(card);
            deck.add(card);
            pairsAdded++;
        }

        Collections.shuffle(deck, rng);
        var layout = new HashMap<Integer, SuperpairsCard>();
        for (int i = 0; i < slots.size(); i++) {
            layout.put(slots.get(i), deck.get(i));
        }
        return new SuperpairsBoard(slots, layout, tier.baseClicks + Math.max(0, bonusClicks));
    }
}
