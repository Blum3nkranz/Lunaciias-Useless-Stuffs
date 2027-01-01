package dev.sanctuaryorbs.automation;

import java.util.*;
import java.util.regex.Pattern;
import dev.sanctuaryorbs.core.SkyblockContext;

/** Client-independent memory and decision engine. Only observations can confirm a flip or match. */
public final class SuperpairsHandler {
    private static final Pattern TRAILING_COLON_DIGITS = Pattern.compile(":\\d+$");
    private static final Pattern LEADING_LVL = Pattern.compile("^\\[lvl\\s*\\d+]\\s*");
    private static final Pattern QTY_EDGE = Pattern.compile("^\\d+\\s*[x×]\\s+|\\s*[x×]\\s*\\d+$");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern DASHES = Pattern.compile("[‐‑‒–—−]");
    public static final String CUSTOM_PREFIX = "custom:";
    public static final long DISABLE_XP = Long.MAX_VALUE;
    public static final Map<String, String> BUILT_IN_RARE = buildRareCatalog();

    private static Map<String, String> buildRareCatalog() {
        var map = new LinkedHashMap<String, String>();
        for (String label :
                List.of(
                        "Blast Protection VI",
                        "Chance IV",
                        "Drain IV",
                        "Ender Slayer VI",
                        "Fire Protection VI",
                        "Giant Killer VI",
                        "Growth VI",
                        "Life Steal IV",
                        "Power VI",
                        "Projectile Protection VI",
                        "Protection VI",
                        "Respite III",
                        "Scavenger V",
                        "Sharpness VI",
                        "Thunderbolt VI",
                        "Titan Killer VI",
                        "Venomous VI",
                        "Woodsplitter VI",
                        "Experiment the Fish",
                        "Metaphysical Serum",
                        "Guardian Pet")) map.put(CUSTOM_PREFIX + normalizeRareKey(label), label);
        return Collections.unmodifiableMap(map);
    }

    public enum State {
        UNKNOWN,
        REVEALED,
        HIDDEN_KNOWN,
        MATCHED
    }

    public enum Kind {
        BACK,
        REWARD,
        MATCHED,
        POWERUP,
        UNRECOGNIZED
    }

    public enum Tier {
        ULTRA_RARE,
        RARE,
        NORMAL
    }

    public enum RewardKind {
        ITEM,
        BOTTLE,
        EXPERIENCE
    }

    public enum Turn {
        UNKNOWN,
        FIRST,
        SECOND,
        RESOLVING,
        INSTANT
    }

    public record Policy(
            boolean huntUltraRare,
            boolean exploreFirst,
            int harvestClicks,
            boolean pairNormalBottle,
            boolean pairGrandBottle,
            boolean pairTitanicBottle,
            ExperimentConfig.InstantFindMode instantFindMode) {
        public static final Policy LEGACY =
                new Policy(
                        false,
                        false,
                        0,
                        true,
                        true,
                        true,
                        ExperimentConfig.InstantFindMode.BEST_KNOWN);
    }

    public record Reward(String identity, String name, Tier tier, RewardKind kind, long amount) {
        public int priority(Set<String> rare) {
            return priority(rare, 0, true, true, true);
        }

        public int priority(Set<String> rare, long minXp) {
            return priority(rare, minXp, true, true, true);
        }

        public int priority(Set<String> rare, long minXp, Policy p) {
            return p == null
                    ? priority(rare, minXp, true, true, true)
                    : priority(
                            rare,
                            minXp,
                            p.pairNormalBottle,
                            p.pairGrandBottle,
                            p.pairTitanicBottle);
        }

        public int priority(
                Set<String> rare,
                long minXp,
                boolean pairNormalBottle,
                boolean pairGrandBottle,
                boolean pairTitanicBottle) {
            if (tier == Tier.ULTRA_RARE) return 0;
            if (matchesRare(rare)) return 1;
            if (kind == RewardKind.BOTTLE) {
                String s = (identity + " " + name).toLowerCase(Locale.ROOT);
                if (s.contains("titanic") || s.contains("colossal"))
                    return pairTitanicBottle ? 2 : Integer.MAX_VALUE;
                if (s.contains("grand")) return pairGrandBottle ? 2 : Integer.MAX_VALUE;
                return pairNormalBottle ? 2 : Integer.MAX_VALUE;
            }
            if (kind == RewardKind.EXPERIENCE)
                return minXp == DISABLE_XP
                        ? Integer.MAX_VALUE
                        : (minXp <= 0 || amount >= minXp ? 3 : Integer.MAX_VALUE);
            return Integer.MAX_VALUE;
        }

        public boolean matchesRare(Set<String> rare) {
            if (rare == null || rare.isEmpty()) return false;
            if (tier == Tier.RARE && rare.contains(identity)) return true;
            String normalizedName = normalizeRareKey(name);
            String normalizedId =
                    normalizeRareKey(TRAILING_COLON_DIGITS.matcher(identity).replaceAll(""));
            if (!normalizedName.isEmpty() && rare.contains(CUSTOM_PREFIX + normalizedName))
                return true;
            if (!normalizedId.isEmpty() && rare.contains(CUSTOM_PREFIX + normalizedId)) return true;
            for (String entry : rare) {
                if (entry.startsWith(CUSTOM_PREFIX)) {
                    String key = normalizeRareKey(entry.substring(CUSTOM_PREFIX.length()));
                    if (!key.isEmpty() && (key.equals(normalizedName) || key.equals(normalizedId)))
                        return true;
                }
            }
            return false;
        }
    }

    public static String normalizeRareKey(String text) {
        if (text == null) return "";
        String s = normalize(text).replace('_', ' ');
        s = LEADING_LVL.matcher(s).replaceAll("");
        s = QTY_EDGE.matcher(s).replaceAll("");
        s = WHITESPACE.matcher(s).replaceAll(" ").strip();
        int space = s.lastIndexOf(' ');
        if (space >= 0) {
            String tail =
                    switch (s.substring(space + 1)) {
                        case "i" -> "1";
                        case "ii" -> "2";
                        case "iii" -> "3";
                        case "iv" -> "4";
                        case "v" -> "5";
                        case "vi" -> "6";
                        case "vii" -> "7";
                        case "viii" -> "8";
                        case "ix" -> "9";
                        case "x" -> "10";
                        default -> null;
                    };
            if (tail != null) s = s.substring(0, space + 1) + tail;
        }
        if (s.equals("syphon 4")) return "drain 4";
        if (s.equals("guardian")) return "guardian pet";
        return s;
    }

    public record Observation(int slot, Kind kind, Reward reward, String fingerprint) {}

    public record Card(int slot, State state, Reward reward) {}

    private final TreeMap<Integer, Card> cards = new TreeMap<>();
    private final List<Integer> explorationOrder = new ArrayList<>();
    private final Set<Long> rejectedPairs = new HashSet<>();
    private final Set<Integer> alertedUltraSlots = new HashSet<>();
    private final List<Card> pendingUltraAlerts = new ArrayList<>();
    private final java.util.function.IntUnaryOperator randomIndex;
    private Map<Integer, Observation> previous = Map.of();
    private Observation pendingBefore;
    private Turn turn = Turn.UNKNOWN;
    private Set<String> rare = Set.of();
    private Policy policy = Policy.LEGACY;
    private long minXp;
    private boolean running, instantFind, unknownState, pendingInstant;
    private int instantCredits;
    private int remaining = -1, pending = -1, lastPairA = -1, lastPairB = -1;
    private long submitted, sequence, pendingSequence, lastClick, resolutionSince;
    private String reason = "experiments.wait_start";

    public SuperpairsHandler() {
        this(bound -> java.util.concurrent.ThreadLocalRandom.current().nextInt(bound));
    }

    SuperpairsHandler(java.util.function.IntUnaryOperator randomIndex) {
        this.randomIndex = randomIndex;
    }

    public void whitelist(Collection<String> ids) {
        rare = Set.copyOf(ids);
    }

    public void minExperience(long minXp) {
        this.minXp = Math.max(0, minXp);
    }

    public void policy(Policy next) {
        policy = next == null ? Policy.LEGACY : next;
    }

    public List<Card> drainNewUltraRares() {
        if (pendingUltraAlerts.isEmpty()) return List.of();
        var copy = List.copyOf(pendingUltraAlerts);
        pendingUltraAlerts.clear();
        return copy;
    }

    public Collection<Card> cards() {
        return List.copyOf(cards.values());
    }

    public String reason() {
        return reason;
    }

    public boolean running() {
        return running;
    }

    public boolean waiting() {
        return pending >= 0;
    }

    public int remaining() {
        return remaining;
    }

    public boolean allKnown() {
        return !cards.isEmpty() && cards.values().stream().noneMatch(c -> c.state == State.UNKNOWN);
    }

    public void start() {
        if (remaining <= 0 || cards.isEmpty() || unknownState) return;
        running = true;
        reason = "experiments.running";
    }

    public void pause(String why) {
        running = false;
        pending = -1;
        pendingBefore = null;
        pendingInstant = false;
        reason = why;
    }

    public void reset() {
        cards.clear();
        explorationOrder.clear();
        rejectedPairs.clear();
        alertedUltraSlots.clear();
        pendingUltraAlerts.clear();
        previous = Map.of();
        turn = Turn.UNKNOWN;
        remaining = -1;
        pending = -1;
        lastPairA = -1;
        lastPairB = -1;
        pendingBefore = null;
        running = false;
        instantFind = unknownState = pendingInstant = false;
        instantCredits = 0;
        sequence = pendingSequence = submitted = lastClick = resolutionSince = 0;
        reason = "experiments.wait_start";
    }

    public void observe(List<Observation> observations, int clicks, boolean instant, long now) {
        observe(observations, clicks, instant, Turn.UNKNOWN, now);
    }

    public void observe(
            List<Observation> observations, int clicks, boolean instant, Turn nextTurn, long now) {
        var current = new TreeMap<Integer, Observation>();
        for (var o : observations) current.put(o.slot, o);
        if (current.equals(previous)
                && clicks == remaining
                && nextTurn == turn
                && (!instant || instantFind)) return;
        if (remaining == 0
                && clicks > 0
                && current.values().stream().allMatch(o -> o.kind == Kind.BACK)) reset();
        sequence++;
        boolean confirmed = false;
        if (pending >= 0) {
            var after = current.get(pending);
            confirmed =
                    sequence > pendingSequence
                            && after != null
                            && !Objects.equals(pendingBefore, after)
                            && after.kind != Kind.BACK
                            && after.kind != Kind.UNRECOGNIZED;
        }
        if (!cards.isEmpty() && !cards.keySet().equals(current.keySet())) {
            pause("experiments.changed");
            confirmed = false;
            cards.clear();
            explorationOrder.clear();
            rejectedPairs.clear();
            alertedUltraSlots.clear();
            pendingUltraAlerts.clear();
            lastPairA = lastPairB = -1;
        }
        if (explorationOrder.isEmpty()) {
            explorationOrder.addAll(current.keySet());
            for (int i = 0; i < explorationOrder.size() - 1; i++)
                Collections.swap(
                        explorationOrder,
                        i,
                        i + randomIndex.applyAsInt(explorationOrder.size() - i));
        }
        boolean unknown = clicks < 0;
        for (var o : observations) {
            var old = cards.get(o.slot);
            Reward reward = o.reward != null ? o.reward : old == null ? null : old.reward;
            if (o.kind == Kind.POWERUP
                    && (old == null || old.state != State.MATCHED)
                    && normalize(o.fingerprint).matches(".*(?:instant find|insta-find).*"))
                instantCredits++;
            State state =
                    switch (o.kind) {
                        case BACK ->
                                old != null && old.state == State.MATCHED
                                        ? State.MATCHED
                                        : reward == null ? State.UNKNOWN : State.HIDDEN_KNOWN;
                        case REWARD ->
                                old != null && old.state == State.MATCHED
                                        ? State.MATCHED
                                        : State.REVEALED;
                        case MATCHED, POWERUP -> State.MATCHED;
                        case UNRECOGNIZED -> {
                            unknown = true;
                            yield old == null ? State.UNKNOWN : old.state;
                        }
                    };
            cards.put(o.slot, new Card(o.slot, state, reward));
            if (o.kind == Kind.REWARD
                    && reward != null
                    && reward.tier() == Tier.ULTRA_RARE
                    && state != State.MATCHED
                    && alertedUltraSlots.add(o.slot))
                pendingUltraAlerts.add(new Card(o.slot, state, reward));
        }
        // Captured server success: both identical rewards stay visible, while all remaining
        // covers return to the next-turn prompt. Equal rewards alone are not an acknowledgement.
        if (!unknown && (nextTurn == Turn.FIRST || nextTurn == Turn.INSTANT)) {
            var revealed = cards.values().stream().filter(c -> c.state == State.REVEALED).toList();
            if (revealed.size() == 2 && same(revealed.get(0), revealed.get(1)))
                for (var card : revealed)
                    cards.put(card.slot, new Card(card.slot, State.MATCHED, card.reward));
        }
        var nowRevealed = cards.values().stream().filter(c -> c.state == State.REVEALED).toList();
        if (nowRevealed.size() == 2) {
            lastPairA = nowRevealed.get(0).slot;
            lastPairB = nowRevealed.get(1).slot;
        } else if (lastPairA >= 0 && lastPairB >= 0) {
            var ca = cards.get(lastPairA);
            var cb = cards.get(lastPairB);
            if (ca == null
                    || cb == null
                    || ca.state == State.MATCHED
                    || cb.state == State.MATCHED) {
                lastPairA = lastPairB = -1;
            } else if (ca.state == State.HIDDEN_KNOWN && cb.state == State.HIDDEN_KNOWN) {
                rejectedPairs.add(pairKey(lastPairA, lastPairB));
                lastPairA = lastPairB = -1;
            }
        }
        // Instant Find may reveal its selected card and its mate in separate packets. Wait
        // for the completed pair before spending the effect or dispatching another click.
        if (confirmed
                && pendingInstant
                && current.get(pending).kind == Kind.REWARD
                && cards.get(pending).state != State.MATCHED) confirmed = false;
        if (confirmed && instantCredits > 0) {
            var after = current.get(pending);
            if (after.kind != Kind.POWERUP
                    || !normalize(after.fingerprint).matches(".*(?:instant find|insta-find).*"))
                instantCredits--;
        }
        previous = current;
        turn = nextTurn;
        remaining = clicks;
        instantFind = instant || instantCredits > 0;
        unknownState = unknown;
        if (cards.values().stream().filter(c -> c.state == State.REVEALED).count() > 1) {
            if (resolutionSince == 0) resolutionSince = now;
        } else resolutionSince = 0;
        if (confirmed) {
            pending = -1;
            pendingBefore = null;
            pendingInstant = false;
        }
        if (unknown) pause("experiments.unknown");
        if (clicks == 0) pause("experiments.complete");
        checkTimeout(now);
    }

    public void checkTimeout(long now) {
        if (running
                && (pending >= 0 && now - submitted >= 2000
                        || resolutionSince > 0 && now - resolutionSince >= 2000))
            pause("experiments.timeout");
    }

    private int prio(Card c) {
        return c.reward == null ? Integer.MAX_VALUE : c.reward.priority(rare, minXp, policy);
    }

    public int recommendation() {
        if (remaining <= 0 || cards.isEmpty()) return -1;
        if (turn == Turn.RESOLVING) return -1;
        var opened = cards.values().stream().filter(c -> c.state == State.REVEALED).toList();
        if (opened.size() > 1)
            return -1; // Wait for the server's match/cover result, never infer success.
        int firstUnknown = -1;
        for (int slot : explorationOrder)
            if (cards.get(slot).state == State.UNKNOWN) {
                firstUnknown = slot;
                break;
            }
        boolean hasUnknown = firstUnknown >= 0;
        boolean hasUnmatchedUltra =
                cards.values().stream()
                        .anyMatch(c ->
                                (c.state == State.HIDDEN_KNOWN || c.state == State.REVEALED)
                                        && c.reward != null
                                        && c.reward.tier() == Tier.ULTRA_RARE);
        boolean ultraHuntActive = policy.huntUltraRare && hasUnmatchedUltra && hasUnknown;
        boolean deferNonUltra =
                ultraHuntActive
                        || (policy.exploreFirst && hasUnknown && remaining > policy.harvestClicks);
        var priority =
                Comparator.comparingInt(this::prio)
                        .thenComparing(
                                Comparator.comparingLong((Card c) -> c.reward.amount()).reversed())
                        .thenComparingInt(c -> explorationOrder.indexOf(c.slot));
        if (instantFind) {
            var eligible =
                    cards.values().stream()
                            .filter(c ->
                                    (c.state == State.HIDDEN_KNOWN
                                                    || turn == Turn.INSTANT
                                                            && c.state == State.REVEALED)
                                            && c.reward != null
                                            && prio(c) < Integer.MAX_VALUE)
                            .toList();
            var ultra = eligible.stream().filter(c -> prio(c) == 0).min(priority);
            if (ultra.isPresent()) return ultra.get().slot;
            var mode =
                    policy.instantFindMode == null
                            ? ExperimentConfig.InstantFindMode.T7_OR_BLIND
                            : policy.instantFindMode;
            switch (mode) {
                case T7_OR_BLIND -> {
                    if (hasUnknown) return firstUnknown;
                    var best = eligible.stream().min(priority);
                    if (best.isPresent()) return best.get().slot;
                }
                case HIGH_OR_BLIND -> {
                    var high = eligible.stream().filter(c -> prio(c) <= 1).min(priority);
                    if (high.isPresent()) return high.get().slot;
                    if (hasUnknown) return firstUnknown;
                    var best = eligible.stream().min(priority);
                    if (best.isPresent()) return best.get().slot;
                }
                case BEST_KNOWN -> {
                    var best = eligible.stream().min(priority);
                    if (best.isPresent()) return best.get().slot;
                    if (hasUnknown) return firstUnknown;
                }
            }
        }
        if (opened.size() == 1) {
            var first = opened.getFirst();
            if (first.reward != null && prio(first) == 0)
                for (var c : cards.values())
                    if (c.state == State.HIDDEN_KNOWN && same(first, c)) return c.slot;
        }
        if (opened.isEmpty() && remaining >= 2) {
            var ultras =
                    cards.values().stream()
                            .filter(c ->
                                    c.state == State.HIDDEN_KNOWN
                                            && c.reward != null
                                            && prio(c) == 0)
                            .sorted(priority)
                            .toList();
            for (var c : ultras)
                for (var b : ultras) if (c.slot != b.slot && same(c, b)) return c.slot;
        }
        List<Card> ordered = List.of();
        if (!deferNonUltra) {
            if (opened.size() == 1) {
                var first = opened.getFirst();
                if (first.reward != null && prio(first) < Integer.MAX_VALUE)
                    for (var c : cards.values())
                        if (c.state == State.HIDDEN_KNOWN && same(first, c)) return c.slot;
            }
            ordered =
                    cards.values().stream()
                            .filter(c ->
                                    c.state == State.HIDDEN_KNOWN
                                            && c.reward != null
                                            && prio(c) < Integer.MAX_VALUE)
                            .sorted(priority)
                            .toList();
            if (opened.isEmpty() && remaining >= 2)
                for (var c : ordered)
                    for (var b : ordered) if (c.slot != b.slot && same(c, b)) return c.slot;
        }
        if (hasUnknown) return firstUnknown;
        // Once every slot has been revealed, spend remaining clicks on the highest-XP pairs
        // instead of stalling on experiments.no_target (unless XP pairing is completely disabled).
        if (minXp != DISABLE_XP) {
            var xpFallback =
                    cards.values().stream()
                            .filter(c ->
                                    c.state == State.HIDDEN_KNOWN
                                            && c.reward != null
                                            && c.reward.kind == RewardKind.EXPERIENCE)
                            .sorted(
                                    Comparator.comparingLong((Card c) -> c.reward.amount())
                                            .reversed()
                                            .thenComparingInt(
                                                    c -> explorationOrder.indexOf(c.slot)))
                            .toList();
            if (instantFind && !xpFallback.isEmpty()) return xpFallback.getFirst().slot;
            if (opened.size() == 1) {
                var first = opened.getFirst();
                if (first.reward != null && first.reward.kind == RewardKind.EXPERIENCE)
                    for (var c : xpFallback) if (same(first, c)) return c.slot;
            }
            if (opened.isEmpty() && remaining >= 2)
                for (var c : xpFallback)
                    for (var b : xpFallback) if (c.slot != b.slot && same(c, b)) return c.slot;
            if (opened.size() == 1)
                for (var c : xpFallback) if (!same(c, opened.getFirst())) return c.slot;
        }
        // An unwanted first card may need a nonmatching allowed card to let the server cover both.
        if (opened.size() == 1)
            for (var c : ordered) if (!same(c, opened.getFirst())) return c.slot;
        return -1;
    }

    private static long pairKey(int a, int b) {
        int lo = Math.min(a, b), hi = Math.max(a, b);
        return (((long) lo) << 32) | (hi & 0xffffffffL);
    }

    private boolean same(Card a, Card b) {
        return a.reward != null
                && b.reward != null
                && a.reward.identity.equals(b.reward.identity)
                && !rejectedPairs.contains(pairKey(a.slot, b.slot));
    }

    public int next(long now, int interval) {
        checkTimeout(now);
        if (!running || pending >= 0 || now - lastClick < interval) return -1;
        int slot = recommendation();
        if (slot < 0 && resolutionSince == 0 && turn != Turn.RESOLVING)
            pause("experiments.no_target");
        return slot;
    }

    public void submitted(int slot, long now) {
        if (!running || pending >= 0) throw new IllegalStateException("One outstanding click only");
        pending = slot;
        pendingBefore = previous.get(slot);
        pendingInstant = instantFind;
        submitted = lastClick = now;
        pendingSequence = sequence;
    }

    public static Tier tier(List<String> lore) {
        if (lore == null || lore.isEmpty()) return Tier.NORMAL;
        String lastNonBlank = "";
        for (String line : lore) {
            if (line == null) continue;
            String text = normalize(line);
            if (text.isEmpty()) continue;
            lastNonBlank = text;
            if (text.matches(".*\\bultra[\\s-]+rare\\b.*")
                    || text.matches(".*\\bcombinable in anvil\\b.*")) return Tier.ULTRA_RARE;
        }
        String footer = lastNonBlank.replaceAll("^[^a-z0-9]+|[^a-z0-9]+$", "");
        if (footer.matches("^(?:legendary|mythic|divine|supreme)(?:\\s+.*)?$"))
            return Tier.ULTRA_RARE;
        if (footer.matches("^(?:epic|(?:very\\s+)?special)(?:\\s+.*)?$")) return Tier.RARE;
        for (String line : lore)
            if (line != null && normalize(line).matches(".*\\brare\\b.*")) return Tier.RARE;
        return Tier.NORMAL;
    }

    private static String normalize(String s) {
        return DASHES.matcher(SkyblockContext.stripFormatting(s).toLowerCase(Locale.ROOT))
                .replaceAll("-");
    }
}
