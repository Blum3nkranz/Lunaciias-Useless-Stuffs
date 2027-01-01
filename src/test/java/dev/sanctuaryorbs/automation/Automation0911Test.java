package dev.sanctuaryorbs.automation;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static dev.sanctuaryorbs.automation.SuperpairsHandler.*;
import dev.sanctuaryorbs.fishing.FishingCycle;
import dev.sanctuaryorbs.fishing.FishingSignals;

class Automation0911Test {
    @Test
    void realChronomatronTwoCellCaptureSelectsOdinsFirstNote() throws Exception {
        var h = new SequenceExperiment(SequenceExperiment.Type.CHRONOMATRON);
        try (var reader =
                new java.io.InputStreamReader(
                        getClass()
                                .getResourceAsStream(
                                        "/experiments/chronomatron-two-cell-note.json"),
                        java.nio.charset.StandardCharsets.UTF_8)) {
            var frames = com.google.gson.JsonParser.parseReader(reader).getAsJsonArray();
            long now = 1000;
            int clicks = 0;
            for (var value : frames) {
                var slots = value.getAsJsonObject().getAsJsonArray("slots");
                var center = slots.get(49).getAsJsonObject();
                var glint = new TreeSet<Integer>();
                var cells = new TreeMap<Integer, String>();
                for (int i = 10; i < 44; i++) {
                    var item = slots.get(i).getAsJsonObject();
                    if (item.get("foil").getAsBoolean()) glint.add(i);
                    cells.put(i, item.toString());
                }
                var phase =
                        center.get("item").getAsString().equals("minecraft:clock")
                                ? SequenceExperiment.Phase.INPUT
                                : SequenceExperiment.Phase.SHOW;
                h.observe(frame(phase, Map.of(), glint, cells, 1), now);
                int next = h.next(now);
                if (next >= 0) {
                    assertEquals(15, next);
                    h.submitted(next, now, 200);
                    clicks++;
                }
                now += 300;
            }
            assertEquals(
                    1,
                    clicks,
                    "captured Aqua note spans slots 15/24; submit one click, not zero or two");
        }
    }

    @Test
    void continuousAndHoldModesRespectTheMasterSwitch() {
        var c = new AutoClickerConfig();
        assertFalse(c.requested(true, false));
        c.enabled = true;
        assertFalse(c.requested(false, false));
        assertTrue(c.requested(true, false));
        c.toggleMode = true;
        assertTrue(c.requested(false, false));
        c.enabled = false;
        assertFalse(c.requested(true, true));
    }

    @Test
    void emptyOpeningPacketsDoNotLatchAnAutomaticPause() {
        for (var type : SequenceExperiment.Type.values()) {
            var h = new SequenceExperiment(type);
            h.observe(frame(SequenceExperiment.Phase.UNKNOWN, Map.of(), Set.of(), Map.of(), -1), 0);
            assertTrue(h.running());
            assertEquals(-1, h.next(10));
            h.observe(
                    frame(
                            SequenceExperiment.Phase.SHOW,
                            Map.of(13, 1),
                            Set.of(),
                            Map.of(13, "show"),
                            1),
                    20);
            h.observe(
                    frame(
                            SequenceExperiment.Phase.INPUT,
                            Map.of(),
                            Set.of(13),
                            Map.of(13, "input"),
                            1),
                    30);
            assertEquals(13, h.next(100));
        }
    }

    @Test
    void temporaryUnknownPacketNeverAcknowledgesAnOutstandingClick() {
        var h = new SequenceExperiment(SequenceExperiment.Type.ULTRASEQUENCER);
        var input =
                frame(
                        SequenceExperiment.Phase.INPUT,
                        Map.of(),
                        Set.of(),
                        Map.of(12, "cover", 13, "cover"),
                        2);
        h.observe(
                frame(SequenceExperiment.Phase.SHOW, Map.of(12, 1, 13, 2), Set.of(), Map.of(), 2),
                0);
        h.observe(input, 1);
        h.submitted(12, 2, 100);
        h.observe(frame(SequenceExperiment.Phase.UNKNOWN, Map.of(), Set.of(), Map.of(), -1), 3);
        assertEquals(-1, h.next(104));
        h.observe(input, 105);
        assertEquals(-1, h.next(106));
    }

    private static Reward reward(String id, Tier tier, RewardKind kind) {
        return new Reward(id, id, tier, kind, 1);
    }

    private static Observation back(int i) {
        return new Observation(i, Kind.BACK, null, "back");
    }

    private static Observation shown(int i, Reward r) {
        return new Observation(i, Kind.REWARD, r, r.identity());
    }

    private static List<Observation> covered(int n) {
        var list = new ArrayList<Observation>();
        for (int i = 0; i < n; i++) list.add(back(i));
        return list;
    }

    private static SuperpairsHandler memory(Reward... rewards) {
        var h = new SuperpairsHandler(bound -> 0);
        var shown = new ArrayList<Observation>();
        for (int i = 0; i < rewards.length; i++) shown.add(shown(i, rewards[i]));
        h.observe(shown, 30, false, 0);
        h.observe(covered(rewards.length), 30, false, 1);
        return h;
    }

    @Test
    void loreTierUsesWordsNotColor() {
        assertEquals(Tier.ULTRA_RARE, tier(List.of("§5ULTRA-RARE BOOK!")));
        assertEquals(Tier.ULTRA_RARE, tier(List.of("ultra rare reward")));
        assertEquals(Tier.ULTRA_RARE, tier(List.of("ULTRA–RARE")));
        assertEquals(Tier.RARE, tier(List.of("RARE BOOK")));
        assertEquals(Tier.ULTRA_RARE, tier(List.of("§dLEGENDARY")));
        assertEquals(Tier.NORMAL, tier(List.of("Deals damage to legendary mobs", "COMMON")));
        assertEquals(Tier.NORMAL, tier(List.of("Skill Exp Reward")));
    }

    @Test
    void rarityWhitelistBottleAndXpOrder() {
        var ultra = reward("u", Tier.ULTRA_RARE, RewardKind.ITEM);
        var rare = reward("r", Tier.RARE, RewardKind.ITEM);
        var bottle = reward("b", Tier.NORMAL, RewardKind.BOTTLE);
        var xp = reward("x", Tier.NORMAL, RewardKind.EXPERIENCE);
        var h = memory(xp, xp, bottle, bottle, rare, rare, ultra, ultra);
        assertEquals(6, h.recommendation());
        h = memory(xp, xp, bottle, bottle, rare, rare);
        assertEquals(2, h.recommendation());
        h.whitelist(Set.of("r"));
        assertEquals(4, h.recommendation());
    }

    @Test
    void excludedRewardsAreNotPairedOrReopened() {
        var rare = reward("r", Tier.RARE, RewardKind.ITEM);
        var common = reward("c", Tier.NORMAL, RewardKind.ITEM);
        var h = memory(rare, rare, common, common);
        assertEquals(-1, h.recommendation());
        h.observe(List.of(shown(0, rare), back(1), back(2), back(3)), 12, false, 10);
        assertEquals(-1, h.recommendation());
    }

    @Test
    void openAllowedMateWins() {
        var rare = reward("r", Tier.RARE, RewardKind.ITEM);
        var xp = reward("x", Tier.NORMAL, RewardKind.EXPERIENCE);
        var h = memory(xp, xp, rare, rare);
        h.whitelist(Set.of("r"));
        h.observe(List.of(shown(0, xp), back(1), back(2), back(3)), 20, false, 10);
        assertEquals(1, h.recommendation());
    }

    @Test
    void unrelatedUpdatesDoNotAcknowledgePendingClick() {
        var h = new SuperpairsHandler(bound -> 0);
        h.observe(covered(4), 10, false, 0);
        h.start();
        assertEquals(0, h.next(1000, 200));
        h.submitted(0, 1000);
        h.observe(covered(4), 9, false, 1050);
        assertTrue(h.waiting());
        assertEquals(-1, h.next(1200, 200));
        h.observe(
                List.of(
                        shown(0, reward("x", Tier.NORMAL, RewardKind.EXPERIENCE)),
                        back(1),
                        back(2),
                        back(3)),
                9,
                false,
                1300);
        assertFalse(h.waiting());
        assertEquals(1, h.next(1400, 200));
    }

    @Test
    void timeoutDoesNotResendAndManualPauseCancels() {
        var h = new SuperpairsHandler(bound -> 0);
        h.observe(covered(2), 5, false, 0);
        h.start();
        h.submitted(0, 1000);
        assertEquals(-1, h.next(3000, 100));
        assertFalse(h.running());
        assertEquals("experiments.timeout", h.reason());
        h.start();
        h.submitted(0, 3100);
        h.pause("manual");
        assertFalse(h.waiting());
        assertEquals(-1, h.next(9999, 100));
    }

    @Test
    void pairIsNotMatchedWithoutServerEvidence() {
        var r = reward("x", Tier.NORMAL, RewardKind.EXPERIENCE);
        var h = new SuperpairsHandler(bound -> 0);
        h.observe(List.of(shown(0, r), shown(1, r)), 8, false, 1);
        assertEquals(-1, h.recommendation());
        assertTrue(h.cards().stream().allMatch(c -> c.state() == State.REVEALED));
        h.observe(
                List.of(
                        new Observation(0, Kind.MATCHED, null, "matched"),
                        new Observation(1, Kind.MATCHED, null, "matched")),
                8,
                false,
                2);
        assertTrue(h.cards().stream().allMatch(c -> c.state() == State.MATCHED));
    }

    @Test
    void instantFindSelectsBestKnownSingleAndResetDropsMemory() {
        var a = reward("a", Tier.ULTRA_RARE, RewardKind.ITEM);
        var b = reward("b", Tier.NORMAL, RewardKind.BOTTLE);
        var h = memory(b, a);
        h.observe(covered(2), 1, true, 3);
        assertEquals(1, h.recommendation());
        h.reset();
        assertTrue(h.cards().isEmpty());
        assertFalse(h.running());
    }

    @Test
    void identitiesIncludeLevelQuantity() {
        var h =
                memory(
                        reward("book:protection:6:1", Tier.RARE, RewardKind.ITEM),
                        reward("book:protection:7:1", Tier.ULTRA_RARE, RewardKind.ITEM),
                        reward("bottle:titanic:1", Tier.NORMAL, RewardKind.BOTTLE),
                        reward("bottle:titanic:2", Tier.NORMAL, RewardKind.BOTTLE));
        h.whitelist(Set.of("book:protection:6:1"));
        assertEquals(-1, h.recommendation());
    }

    @Test
    void powerupIsConsumedOnce() {
        var h = new SuperpairsHandler(bound -> 0);
        h.observe(covered(2), 3, false, 1);
        h.start();
        h.submitted(0, 1000);
        h.observe(
                List.of(new Observation(0, Kind.POWERUP, null, "+3 Clicks"), back(1)),
                5,
                false,
                1100);
        assertFalse(h.waiting());
        assertEquals(1, h.next(1300, 200));
    }

    private static SequenceExperiment.Frame frame(
            SequenceExperiment.Phase p,
            Map<Integer, Integer> numbers,
            Set<Integer> glint,
            Map<Integer, String> cells,
            int round) {
        return new SequenceExperiment.Frame(p, numbers, glint, cells, round);
    }

    @Test
    void numericSequenceWaitsForCompleteMapAndEachAcknowledgement() {
        var h = new SequenceExperiment(SequenceExperiment.Type.ULTRASEQUENCER);
        h.observe(frame(SequenceExperiment.Phase.SHOW, Map.of(13, 2), Set.of(), Map.of(), 2), 0);
        h.observe(
                frame(
                        SequenceExperiment.Phase.SHOW,
                        Map.of(13, 2, 18, 1),
                        Set.of(),
                        Map.of(13, "two", 18, "one"),
                        2),
                1);
        h.observe(
                frame(
                        SequenceExperiment.Phase.INPUT,
                        Map.of(),
                        Set.of(),
                        Map.of(13, "cover", 18, "cover"),
                        2),
                2);
        assertEquals(18, h.next(1000));
        h.submitted(18, 1000, 200);
        assertEquals(-1, h.next(1500));
        h.observe(
                frame(
                        SequenceExperiment.Phase.INPUT,
                        Map.of(),
                        Set.of(),
                        Map.of(13, "cover", 18, "done"),
                        2),
                1550);
        assertEquals(13, h.next(1600));
    }

    @Test
    void chronomatronPartialTransitionAndRepeatedColor() {
        var h = new SequenceExperiment(SequenceExperiment.Type.CHRONOMATRON);
        h.observe(
                frame(SequenceExperiment.Phase.SHOW, Map.of(), Set.of(), Map.of(10, "off"), 1), 0);
        h.observe(
                frame(SequenceExperiment.Phase.INPUT, Map.of(), Set.of(), Map.of(10, "off"), 1), 1);
        h.observe(
                frame(SequenceExperiment.Phase.INPUT, Map.of(), Set.of(10), Map.of(10, "on"), 1),
                2);
        assertEquals(10, h.next(100));
        h.submitted(10, 100, 200);
        h.observe(
                frame(SequenceExperiment.Phase.INPUT, Map.of(), Set.of(), Map.of(10, "clicked"), 1),
                200);
        h.observe(
                frame(SequenceExperiment.Phase.SHOW, Map.of(), Set.of(), Map.of(10, "off"), 2),
                300);
        assertEquals(1, h.completed());
        h.observe(
                frame(SequenceExperiment.Phase.INPUT, Map.of(), Set.of(10), Map.of(10, "on"), 2),
                400);
        assertEquals(10, h.next(500));
    }

    @Test
    void rarePickerHidesQuantityButKeepsLevelsAndXpAmounts() {
        assertEquals("Protection VI", RareRewardScreen.displayName("Protection VI ×6"));
        assertEquals(
                "Titanic Experience Bottle",
                RareRewardScreen.displayName("2x Titanic Experience Bottle"));
        assertEquals(
                "Titanic Experience Bottle",
                RareRewardScreen.displayName("Titanic Experience Bottle x2"));
        assertEquals("100k XP", RareRewardScreen.displayName("100k XP"));
    }

    @Test
    void recordedServerTransitionsCloseAfterNineAndSixWithoutExtraClicks() throws Exception {
        try (var in =
                new java.io.InputStreamReader(
                        getClass().getResourceAsStream("/experiments/serum3-round-progress.json"),
                        java.nio.charset.StandardCharsets.UTF_8)) {
            var replay = com.google.gson.JsonParser.parseReader(in).getAsJsonObject();
            for (var type : SequenceExperiment.Type.values()) {
                var h = new SequenceExperiment(type);
                int clicks = 0, target = type == SequenceExperiment.Type.CHRONOMATRON ? 45 : 21;
                boolean closed = false;
                for (var value :
                        replay.getAsJsonArray(type.name().toLowerCase(java.util.Locale.ROOT))) {
                    var r = value.getAsJsonObject();
                    long now = r.get("time").getAsLong();
                    String event = r.get("event").getAsString();
                    if (event.startsWith("click:")) {
                        assertTrue(
                                clicks < target,
                                "must close before an extra round starts: "
                                        + type
                                        + " completed="
                                        + h.completed());
                        int slot = Integer.parseInt(event.substring(6));
                        h.submitted(slot, now, 0);
                        clicks++;
                    } else if (event.equals("update")) {
                        var cells = new TreeMap<Integer, String>();
                        r.getAsJsonObject("cells")
                                .entrySet()
                                .forEach(e ->
                                        cells.put(
                                                Integer.parseInt(e.getKey()),
                                                e.getValue().getAsString()));
                        var nums = new TreeMap<Integer, Integer>();
                        r.getAsJsonObject("numbers")
                                .entrySet()
                                .forEach(e ->
                                        nums.put(
                                                Integer.parseInt(e.getKey()),
                                                e.getValue().getAsInt()));
                        var glint = new TreeSet<Integer>();
                        r.getAsJsonArray("glint").forEach(v -> glint.add(v.getAsInt()));
                        h.observe(
                                frame(
                                        SequenceExperiment.Phase.valueOf(
                                                r.get("phase").getAsString()),
                                        nums,
                                        glint,
                                        cells,
                                        r.get("round").getAsInt()),
                                now);
                    }
                    if (h.readyToClose(3, false)) {
                        assertEquals(
                                target,
                                clicks,
                                "all target notes must be submitted, but no extra round");
                        closed = true;
                        break;
                    }
                }
                assertTrue(closed, "server-confirmed target must close: " + type);
            }
        }
    }

    @Test
    void autoCloseTargetsDependOnSerum() {
        for (var type : SequenceExperiment.Type.values())
            for (boolean max : List.of(false, true))
                for (int serum = 0; serum <= 3; serum++) {
                    // Explicit acceptance table, including the reported Serum 3 regression (9, not
                    // 8).
                    int[] normal =
                            type == SequenceExperiment.Type.CHRONOMATRON
                                    ? new int[] {12, 11, 10, 9}
                                    : new int[] {9, 8, 7, 6};
                    var h = new SequenceExperiment(type);
                    int target =
                            max
                                    ? (type == SequenceExperiment.Type.CHRONOMATRON ? 15 : 20)
                                    : normal[serum];
                    long now = 1000;
                    for (int round = 1; round <= target; round++) {
                        var nums = new TreeMap<Integer, Integer>();
                        var cells = new TreeMap<Integer, String>();
                        for (int n = 1; n <= round; n++) {
                            nums.put(9 + n, n);
                            cells.put(9 + n, "cover");
                        }
                        h.observe(
                                frame(
                                        SequenceExperiment.Phase.SHOW,
                                        nums,
                                        Set.of(),
                                        Map.copyOf(cells),
                                        round),
                                now++);
                        h.observe(
                                frame(
                                        SequenceExperiment.Phase.INPUT,
                                        Map.of(),
                                        Set.of(10),
                                        Map.copyOf(cells),
                                        round),
                                now++);
                        assertFalse(
                                h.readyToClose(serum, max),
                                "never close on partial next-round input");
                        for (int n = 0; n < round; n++) {
                            now += 300;
                            int slot = h.next(now);
                            assertTrue(slot >= 0);
                            h.submitted(slot, now, 200);
                            cells.put(slot, "ack " + n);
                            h.observe(
                                    frame(
                                            SequenceExperiment.Phase.INPUT,
                                            Map.of(),
                                            Set.of(),
                                            Map.copyOf(cells),
                                            round),
                                    now + 1);
                        }
                        assertFalse(h.readyToClose(serum, max), "await server round transition");
                        h.observe(
                                frame(
                                        SequenceExperiment.Phase.SHOW,
                                        Map.of(),
                                        Set.of(),
                                        Map.of(),
                                        round + 1),
                                ++now);
                        assertEquals(round == target, h.readyToClose(serum, max));
                    }
                }
    }

    @Test
    void incompleteNewNumericRoundCannotReuseOldOrder() {
        var h = new SequenceExperiment(SequenceExperiment.Type.ULTRASEQUENCER);
        h.observe(frame(SequenceExperiment.Phase.SHOW, Map.of(12, 1), Set.of(), Map.of(), 1), 1);
        h.observe(
                frame(SequenceExperiment.Phase.INPUT, Map.of(), Set.of(), Map.of(12, "cover"), 1),
                2);
        h.submitted(12, 3, 100);
        h.observe(
                frame(SequenceExperiment.Phase.INPUT, Map.of(), Set.of(), Map.of(12, "done"), 1),
                4);
        h.observe(frame(SequenceExperiment.Phase.SHOW, Map.of(13, 1), Set.of(), Map.of(), 2), 5);
        h.observe(frame(SequenceExperiment.Phase.INPUT, Map.of(), Set.of(), Map.of(), 2), 6);
        assertEquals(-1, h.next(999));
        assertEquals("experiments.sequence_missing", h.reason());
    }

    @Test
    void manualResumeWaitsForANewDemonstration() {
        var h = new SequenceExperiment(SequenceExperiment.Type.ULTRASEQUENCER);
        h.observe(frame(SequenceExperiment.Phase.SHOW, Map.of(12, 1), Set.of(), Map.of(), 1), 1);
        h.observe(
                frame(SequenceExperiment.Phase.INPUT, Map.of(), Set.of(), Map.of(12, "cover"), 1),
                2);
        h.pause("experiments.manual_pause");
        h.resume();
        assertEquals(-1, h.next(999));
        assertEquals("experiments.wait_round", h.reason());
        h.observe(
                frame(SequenceExperiment.Phase.SHOW, Map.of(13, 1, 14, 2), Set.of(), Map.of(), 2),
                1000);
        h.resume();
        h.observe(frame(SequenceExperiment.Phase.INPUT, Map.of(), Set.of(), Map.of(), 2), 1001);
        assertEquals(13, h.next(1002));
    }

    @Test
    void duplicateInstantPowerupCannotSupplyInfiniteCredits() {
        var r = reward("xp", Tier.NORMAL, RewardKind.EXPERIENCE);
        var h = memory(r, reward("b", Tier.NORMAL, RewardKind.BOTTLE));
        var power = new Observation(0, Kind.POWERUP, null, "Instant Find");
        h.observe(List.of(power, back(1)), 5, false, 2);
        h.observe(List.of(power, back(1)), 5, false, 3);
        assertEquals(1, h.recommendation());
        h.start();
        h.submitted(1, 1000);
        h.observe(List.of(power, shown(1, r)), 4, false, 1100);
        assertTrue(h.waiting(), "Instant Find waits for the mate, not just the selected card");
        h.observe(List.of(power, new Observation(1, Kind.MATCHED, r, "matched")), 4, false, 1200);
        assertFalse(h.waiting());
        h.observe(List.of(power, back(1)), 4, false, 1300);
        assertEquals(-1, h.recommendation());
    }

    @Test
    void successfulPairNeedsNextTurnEvidenceAndRemainsMatched() {
        var r = reward("xp", Tier.NORMAL, RewardKind.EXPERIENCE);
        var h = new SuperpairsHandler(bound -> 0);
        h.observe(covered(4), 10, false, Turn.FIRST, 0);
        h.start();
        var pair = List.of(shown(0, r), shown(1, r), back(2), back(3));
        h.observe(pair, 8, false, Turn.SECOND, 100);
        assertEquals(-1, h.recommendation());
        h.observe(pair, 8, false, Turn.UNKNOWN, 200);
        assertTrue(h.cards().stream().limit(2).allMatch(c -> c.state() == State.REVEALED));
        h.observe(pair, 8, false, Turn.FIRST, 300);
        assertEquals(2, h.next(400, 100));
        h.observe(pair, 8, false, Turn.FIRST, 1000);
        assertEquals(2, h.next(3000, 100));
        assertTrue(h.running());
        h.observe(
                List.of(
                        shown(0, r),
                        shown(1, r),
                        shown(2, reward("new", Tier.NORMAL, RewardKind.BOTTLE)),
                        back(3)),
                7,
                false,
                Turn.SECOND,
                3100);
        assertTrue(h.cards().stream().limit(2).allMatch(c -> c.state() == State.MATCHED));
        assertEquals(3, h.recommendation());
    }

    @Test
    void instantFindPrefersSingleUltraOverKnownLowPriorityPair() {
        var xp = reward("xp", Tier.NORMAL, RewardKind.EXPERIENCE);
        var ultra = reward("u", Tier.ULTRA_RARE, RewardKind.ITEM);
        var rare = reward("r", Tier.RARE, RewardKind.ITEM);
        var bottle = reward("b", Tier.NORMAL, RewardKind.BOTTLE);
        var h = memory(xp, xp, rare, bottle, ultra);
        h.whitelist(Set.of("r"));
        h.observe(covered(5), 8, true, Turn.INSTANT, 20);
        assertEquals(4, h.recommendation());
        // The active effect also takes priority over completing a low-priority open pair.
        h.observe(
                List.of(shown(0, xp), back(1), back(2), back(3), back(4)),
                8,
                true,
                Turn.INSTANT,
                30);
        assertEquals(4, h.recommendation());
        h = memory(xp, xp, rare, bottle);
        h.whitelist(Set.of("r"));
        h.observe(covered(4), 8, true, Turn.INSTANT, 40);
        assertEquals(2, h.recommendation());
        h.whitelist(Set.of());
        assertEquals(3, h.recommendation());
    }

    @Test
    void instantFindWaitsForSplitPairUpdateAndConsumesOnce() {
        var u = reward("u", Tier.ULTRA_RARE, RewardKind.ITEM);
        var h = new SuperpairsHandler(bound -> 0);
        h.observe(List.of(shown(0, u), back(1), back(2), back(3)), 8, false, 0);
        var power = new Observation(3, Kind.POWERUP, null, "Instant Find");
        h.observe(List.of(back(0), back(1), back(2), power), 8, true, Turn.INSTANT, 1);
        h.start();
        assertEquals(0, h.next(1000, 200));
        h.submitted(0, 1000);
        h.observe(List.of(shown(0, u), back(1), back(2), power), 7, false, Turn.UNKNOWN, 1100);
        assertTrue(h.waiting());
        assertEquals(-1, h.next(1300, 200));
        h.observe(List.of(shown(0, u), shown(1, u), back(2), power), 7, false, Turn.FIRST, 1400);
        assertFalse(h.waiting());
        assertEquals(2, h.next(1500, 200));
        h.observe(List.of(shown(0, u), shown(1, u), back(2), power), 7, false, Turn.FIRST, 1600);
        assertEquals(2, h.recommendation());
        assertTrue(h.cards().stream().limit(2).allMatch(c -> c.state() == State.MATCHED));
    }

    @Test
    void randomExplorationIsStablePerGameAndNeverRepeatsFinishedSlots() {
        var h = new SuperpairsHandler(new Random(9137)::nextInt);
        var observations = covered(28);
        var order = new ArrayList<Integer>();
        h.observe(observations, 40, false, Turn.FIRST, 0);
        for (int n = 0; n < 28; n++) {
            int next = h.recommendation();
            assertTrue(next >= 0);
            for (int i = 0; i < 20; i++) assertEquals(next, h.recommendation());
            assertFalse(order.contains(next));
            order.add(next);
            observations.set(next, new Observation(next, Kind.MATCHED, null, "matched"));
            h.observe(observations, 39 - n, false, Turn.FIRST, 100 + n);
        }
        assertEquals(28, new HashSet<>(order).size());
        assertNotEquals(java.util.stream.IntStream.range(0, 28).boxed().toList(), order);
        h.reset();
        h.observe(covered(28), 40, false, Turn.FIRST, 1000);
        var second = (List<Integer>) getOrder(h);
        assertNotEquals(order, second, "fresh game reshuffles instead of reusing the first order");
    }

    private static List<Integer> getOrder(SuperpairsHandler h) {
        var result = new ArrayList<Integer>();
        var obs = covered(28);
        for (int i = 0; i < 28; i++) {
            int slot = h.recommendation();
            result.add(slot);
            obs.set(slot, new Observation(slot, Kind.MATCHED, null, "matched"));
            h.observe(obs, 39 - i, false, Turn.FIRST, 1100 + i);
        }
        return result;
    }

    @Test
    void unresolvedRevealedPairPausesInsteadOfGuessingMatch() {
        var h = new SuperpairsHandler(bound -> 0);
        h.observe(covered(4), 10, false, 0);
        h.start();
        var r = reward("xp", Tier.NORMAL, RewardKind.EXPERIENCE);
        h.observe(List.of(shown(0, r), shown(1, r), back(2), back(3)), 8, false, 100);
        assertEquals(-1, h.next(2200, 200));
        assertEquals("experiments.timeout", h.reason());
    }

    @Test
    void customWhitelistMatchesNormalizedEnchantsAndItems() {
        var rarePower6 =
                new Reward("book:[power vi]:6", "power vi ×6", Tier.RARE, RewardKind.ITEM, 6);
        var taggedPower6 = new Reward("book:{power=6}:1", "power 6", Tier.RARE, RewardKind.ITEM, 1);
        var prot7 =
                new Reward(
                        "book:[protection vii]:1", "protection vii", Tier.RARE, RewardKind.ITEM, 1);
        var fish =
                new Reward(
                        "EXPERIMENT_THE_FISH:1",
                        "Experiment the Fish",
                        Tier.NORMAL,
                        RewardKind.ITEM,
                        1);
        var list =
                Set.of(
                        CUSTOM_PREFIX + normalizeRareKey("Power VI"),
                        CUSTOM_PREFIX + normalizeRareKey("Protection VI"),
                        CUSTOM_PREFIX + normalizeRareKey("Experiment the Fish"));
        assertTrue(rarePower6.matchesRare(list));
        assertEquals(1, rarePower6.priority(list));
        assertTrue(taggedPower6.matchesRare(list));
        assertEquals(1, taggedPower6.priority(list));
        assertFalse(prot7.matchesRare(list));
        assertEquals(Integer.MAX_VALUE, prot7.priority(list));
        assertTrue(fish.matchesRare(list));
        assertEquals(1, fish.priority(list));
    }

    @Test
    void fishingOwnSignalAndCancellation() {
        assertTrue(FishingSignals.ownBite(1, 2));
        assertFalse(FishingSignals.ownBite(1, .5));
        var c = new FishingCycle();
        UUID hook = UUID.randomUUID(), signal = UUID.randomUUID();
        c.tick(hook, 100, 300);
        assertTrue(c.signal(signal, hook, 150, 700));
        assertEquals(FishingCycle.Action.NONE, c.tick(hook, 799, 300));
        assertEquals(FishingCycle.Action.REEL, c.tick(hook, 800, 300));
        c.pause(hook);
        assertEquals(FishingCycle.Action.NONE, c.tick(null, 1200, 300));
        assertFalse(c.signal(signal, hook, 1500, 700));
    }

    @Test
    void rejectedNonMatchingPairIsNeverRetried() {
        var xpRed =
                new Reward(
                        "xp:minecraft:red_dye:133000:1",
                        "133k Enchanting Exp",
                        Tier.NORMAL,
                        RewardKind.EXPERIENCE,
                        133_000);
        var xpGreen =
                new Reward(
                        "xp:minecraft:green_dye:133000:1",
                        "133k Enchanting Exp",
                        Tier.NORMAL,
                        RewardKind.EXPERIENCE,
                        133_000);
        assertNotEquals(xpRed.identity(), xpGreen.identity());
        var collidingA =
                new Reward(
                        "xp:colliding:133000:1",
                        "133k Enchanting Exp",
                        Tier.NORMAL,
                        RewardKind.EXPERIENCE,
                        133_000);
        var collidingB =
                new Reward(
                        "xp:colliding:133000:1",
                        "133k Enchanting Exp",
                        Tier.NORMAL,
                        RewardKind.EXPERIENCE,
                        133_000);
        var h = new SuperpairsHandler(bound -> 0);
        h.observe(List.of(shown(0, collidingA), shown(1, collidingB)), 10, false, Turn.SECOND, 0);
        h.observe(List.of(back(0), back(1)), 9, false, Turn.FIRST, 100);
        assertEquals(
                -1,
                h.recommendation(),
                "rejected pair must not loop forever even if identities collide");
        h.reset();
        h.observe(List.of(shown(0, collidingA), back(1)), 10, false, Turn.SECOND, 200);
        h.observe(List.of(back(0), back(1)), 10, false, Turn.FIRST, 210);
        h.observe(List.of(back(0), shown(1, collidingB)), 10, false, Turn.SECOND, 220);
        h.observe(List.of(back(0), back(1)), 10, false, Turn.FIRST, 230);
        assertEquals(0, h.recommendation(), "reset clears prior rejected pair history");
    }

    @Test
    void minExperienceThresholdFiltersLowXpPairs() {
        var xp50 =
                new Reward(
                        "xp:minecraft:yellow_dye:50000:1",
                        "50k Enchanting Exp",
                        Tier.NORMAL,
                        RewardKind.EXPERIENCE,
                        50_000);
        var xp100 =
                new Reward(
                        "xp:minecraft:red_dye:100000:1",
                        "100k Enchanting Exp",
                        Tier.NORMAL,
                        RewardKind.EXPERIENCE,
                        100_000);
        var dummy = reward("c", Tier.NORMAL, RewardKind.ITEM);
        assertEquals(3, xp50.priority(Set.of(), 0));
        assertEquals(Integer.MAX_VALUE, xp50.priority(Set.of(), 100_000));
        assertEquals(3, xp100.priority(Set.of(), 100_000));
        var h = memory(xp50, xp50, dummy);
        assertEquals(0, h.recommendation());
        h.minExperience(100_000);
        assertEquals(
                0,
                h.recommendation(),
                "when all slots are already known and XP pairing is enabled, remaining XP is"
                    + " paired");
        h = new SuperpairsHandler(bound -> 0);
        h.minExperience(100_000);
        h.observe(List.of(shown(0, xp50), shown(1, xp50), shown(2, dummy), back(3)), 10, false, 0);
        h.observe(covered(4), 10, false, 1);
        assertEquals(
                3, h.recommendation(), "while unknown slots remain, below-threshold XP is skipped");
        h = memory(xp50, xp50, xp100, xp100);
        h.minExperience(100_000);
        assertEquals(2, h.recommendation());
        h = memory(xp50, xp100);
        h.observe(covered(2), 5, true, Turn.INSTANT, 20);
        h.minExperience(100_000);
        assertEquals(1, h.recommendation());
        var xpMillion =
                new Reward(
                        "xp:minecraft:purple_dye:1000000:1",
                        "1m Enchanting Exp",
                        Tier.NORMAL,
                        RewardKind.EXPERIENCE,
                        1_000_000);
        assertEquals(Integer.MAX_VALUE, xpMillion.priority(Set.of(), DISABLE_XP));
        h = memory(xpMillion, xpMillion, dummy);
        h.minExperience(DISABLE_XP);
        assertEquals(-1, h.recommendation());
        h = memory(xpMillion, xp100);
        h.observe(covered(2), 5, true, Turn.INSTANT, 30);
        h.minExperience(DISABLE_XP);
        assertEquals(-1, h.recommendation());
    }

    @Test
    void builtInRareCatalogContainsAllDropsAndMatchesAliases() {
        assertEquals(21, BUILT_IN_RARE.size());
        assertTrue(BUILT_IN_RARE.containsKey(CUSTOM_PREFIX + normalizeRareKey("Drain IV")));
        assertTrue(BUILT_IN_RARE.containsKey(CUSTOM_PREFIX + normalizeRareKey("Woodsplitter VI")));
        assertTrue(
                BUILT_IN_RARE.containsKey(CUSTOM_PREFIX + normalizeRareKey("Metaphysical Serum")));
        assertTrue(BUILT_IN_RARE.containsKey(CUSTOM_PREFIX + normalizeRareKey("Guardian Pet")));
        var drainSet = Set.of(CUSTOM_PREFIX + normalizeRareKey("Drain IV"));
        var syphonBook =
                new Reward("book:[syphon iv]:4", "syphon iv", Tier.RARE, RewardKind.ITEM, 1);
        var drainBook = new Reward("book:{drain=4}:1", "drain 4", Tier.RARE, RewardKind.ITEM, 1);
        assertTrue(syphonBook.matchesRare(drainSet));
        assertTrue(drainBook.matchesRare(drainSet));
        var guardianSet = Set.of(CUSTOM_PREFIX + normalizeRareKey("Guardian Pet"));
        var pet = new Reward("GUARDIAN:1", "[Lvl 1] Guardian", Tier.RARE, RewardKind.ITEM, 1);
        assertTrue(pet.matchesRare(guardianSet));
        var cfg = new ExperimentConfig();
        assertTrue(cfg.pairXp);
        cfg.minXp = 999_999;
        cfg.normalize();
        assertEquals(150_000, cfg.minXp);
        assertEquals(150_000L, cfg.effectiveMinXp());
        cfg.pairXp = false;
        assertEquals(DISABLE_XP, cfg.effectiveMinXp());
    }

    @Test
    void fullBoardFallsBackToHighestRemainingXpWhenEnabledAndSkipsWhenDisabled() {
        var xp131 =
                new Reward(
                        "xp:minecraft:orange_dye:131000:1",
                        "131k Enchanting Exp",
                        Tier.NORMAL,
                        RewardKind.EXPERIENCE,
                        131_000);
        var xp149 =
                new Reward(
                        "xp:minecraft:cocoa_beans:149000:1",
                        "149k Enchanting Exp",
                        Tier.NORMAL,
                        RewardKind.EXPERIENCE,
                        149_000);
        var h = new SuperpairsHandler(bound -> 0);
        h.minExperience(150_000);
        // While slot 4 is still UNKNOWN, keep exploring instead of wasting clicks on <150k XP
        // pairs.
        h.observe(
                List.of(
                        shown(0, xp131),
                        shown(1, xp131),
                        shown(2, xp149),
                        shown(3, xp149),
                        back(4)),
                10,
                false,
                0);
        h.observe(covered(5), 10, false, 1);
        assertEquals(
                4,
                h.recommendation(),
                "unknown slots are explored before below-threshold XP fallback");
        // Reveal slot 4 as an unmatched item so zero UNKNOWN slots remain.
        h.observe(
                List.of(
                        back(0),
                        back(1),
                        back(2),
                        back(3),
                        shown(4, reward("unmatched", Tier.NORMAL, RewardKind.ITEM))),
                9,
                false,
                2);
        h.observe(covered(5), 9, false, 3);
        assertTrue(h.allKnown());
        assertEquals(
                2,
                h.recommendation(),
                "full board falls back to highest-XP pair (149k before 131k)");
        // When XP pairing is completely disabled, full board must still skip XP cards.
        h.minExperience(DISABLE_XP);
        assertEquals(-1, h.recommendation(), "disabled XP pairing never falls back to XP pairs");
    }

    @Test
    void huntUltraRareDefersOtherPairsAndUsesInstantFindOnUltra() {
        var prosecute =
                new Reward(
                        "book:[prosecute vi]:6",
                        "Prosecute VI",
                        Tier.ULTRA_RARE,
                        RewardKind.ITEM,
                        6);
        var grand =
                new Reward(
                        "bottle:GRAND_EXP_BOTTLE:1",
                        "Grand Experience Bottle",
                        Tier.NORMAL,
                        RewardKind.BOTTLE,
                        1);
        var titanic =
                new Reward(
                        "bottle:TITANIC_EXP_BOTTLE:1",
                        "Titanic Experience Bottle",
                        Tier.RARE,
                        RewardKind.BOTTLE,
                        1);
        var cfg = new ExperimentConfig();
        cfg.huntUltraRare = true;
        cfg.exploreFirst = false;
        cfg.pairGrandBottle = true;
        cfg.pairTitanicBottle = true;
        cfg.pairNormalBottle = false;
        var h = new SuperpairsHandler(bound -> 0);
        h.policy(cfg.superpairsPolicy());
        // Reveal Prosecute VI at slot 0, Grand pair at 1/2, Titanic pair at 3/4, leave slot 5
        // UNKNOWN.
        h.observe(
                List.of(
                        shown(0, prosecute),
                        shown(1, grand),
                        shown(2, grand),
                        shown(3, titanic),
                        shown(4, titanic),
                        back(5)),
                2,
                false,
                Turn.FIRST,
                0);
        h.observe(covered(6), 2, false, Turn.FIRST, 1);
        assertEquals(
                5,
                h.recommendation(),
                "T7 hunt mode must keep exploring unknowns instead of pairing Grand/Titanic");
        // Turn 2 after revealing Titanic whose mate is known: still flip unknown slot 5!
        h.observe(
                List.of(back(0), back(1), back(2), shown(3, titanic), back(4), back(5)),
                1,
                false,
                Turn.SECOND,
                2);
        assertEquals(
                5,
                h.recommendation(),
                "T7 hunt mode Turn 2 must not match Titanic when unknowns remain");
        // When Instant Find activates, immediately claim the known single ULTRA_RARE.
        h.observe(covered(6), 1, true, Turn.INSTANT, 3);
        assertEquals(
                0,
                h.recommendation(),
                "Instant Find must immediately select the single known ULTRA_RARE");
    }

    @Test
    void exploreFirstRespectsHarvestClicksThreshold() {
        var titanic =
                new Reward(
                        "bottle:TITANIC_EXP_BOTTLE:1",
                        "Titanic Experience Bottle",
                        Tier.RARE,
                        RewardKind.BOTTLE,
                        1);
        var h = new SuperpairsHandler(bound -> 0);
        h.policy(
                new Policy(
                        true,
                        true,
                        4,
                        false,
                        false,
                        true,
                        ExperimentConfig.InstantFindMode.T7_OR_BLIND));
        h.observe(List.of(shown(0, titanic), back(1), back(2)), 6, false, Turn.SECOND, 0);
        h.observe(covered(3), 6, false, Turn.FIRST, 1);
        h.observe(List.of(back(0), shown(1, titanic), back(2)), 6, false, Turn.SECOND, 2);
        h.observe(covered(3), 6, false, Turn.FIRST, 3);
        assertEquals(2, h.recommendation(), "remaining=6 > harvestClicks=4 must explore unknown");
        h.observe(covered(3), 4, false, Turn.FIRST, 4);
        assertEquals(
                0, h.recommendation(), "remaining=4 <= harvestClicks=4 must harvest Titanic pair");
        // With harvestClicks=0, keep exploring until full board.
        h.policy(
                new Policy(
                        true,
                        true,
                        0,
                        false,
                        false,
                        true,
                        ExperimentConfig.InstantFindMode.T7_OR_BLIND));
        h.observe(covered(3), 2, false, Turn.FIRST, 5);
        assertEquals(
                2, h.recommendation(), "harvestClicks=0 must keep exploring even at remaining=2");
    }

    @Test
    void bottleTogglesControlPriorityAndFullBoard() {
        var normal =
                new Reward(
                        "bottle:EXP_BOTTLE:1",
                        "Experience Bottle",
                        Tier.NORMAL,
                        RewardKind.BOTTLE,
                        1);
        var grand =
                new Reward(
                        "bottle:GRAND_EXP_BOTTLE:1",
                        "Grand Experience Bottle",
                        Tier.NORMAL,
                        RewardKind.BOTTLE,
                        1);
        var titanic =
                new Reward(
                        "bottle:TITANIC_EXP_BOTTLE:1",
                        "Titanic Experience Bottle",
                        Tier.RARE,
                        RewardKind.BOTTLE,
                        1);
        var p =
                new Policy(
                        true,
                        true,
                        4,
                        false,
                        false,
                        true,
                        ExperimentConfig.InstantFindMode.BEST_KNOWN);
        assertEquals(Integer.MAX_VALUE, normal.priority(Set.of(), 0, p));
        assertEquals(Integer.MAX_VALUE, grand.priority(Set.of(), 0, p));
        assertEquals(2, titanic.priority(Set.of(), 0, p));
        var h = memory(normal, normal, grand, grand);
        h.policy(p);
        h.minExperience(DISABLE_XP);
        assertEquals(
                -1,
                h.recommendation(),
                "disabled Normal/Grand bottles are skipped even on full board");
        h = memory(normal, normal, grand, grand, titanic, titanic);
        h.policy(p);
        h.minExperience(DISABLE_XP);
        assertEquals(4, h.recommendation(), "enabled Titanic bottle is still paired");
    }

    @Test
    void instantFindModesAndRemainingOneTurn() {
        var ultra = reward("u", Tier.ULTRA_RARE, RewardKind.ITEM);
        var rare = reward("r", Tier.RARE, RewardKind.ITEM);
        var titanic =
                new Reward(
                        "bottle:TITANIC_EXP_BOTTLE:1",
                        "Titanic Experience Bottle",
                        Tier.RARE,
                        RewardKind.BOTTLE,
                        1);

        // T7_OR_BLIND: with Rare + Titanic + Unknown, blind-draws Unknown; with Ultra, picks Ultra.
        var h = new SuperpairsHandler(bound -> 0);
        h.whitelist(Set.of("r"));
        h.policy(
                new Policy(
                        true,
                        true,
                        4,
                        false,
                        false,
                        true,
                        ExperimentConfig.InstantFindMode.T7_OR_BLIND));
        h.observe(List.of(shown(0, titanic), shown(1, rare), back(2)), 5, false, Turn.SECOND, 0);
        h.observe(covered(3), 5, true, Turn.INSTANT, 1);
        assertEquals(
                2,
                h.recommendation(),
                "T7_OR_BLIND blind-draws unknown when no ULTRA_RARE is known");
        h.observe(
                List.of(shown(0, titanic), shown(1, rare), shown(2, ultra), back(3)),
                5,
                false,
                Turn.SECOND,
                2);
        h.observe(covered(4), 5, true, Turn.INSTANT, 3);
        assertEquals(2, h.recommendation(), "T7_OR_BLIND picks known ULTRA_RARE immediately");

        // HIGH_OR_BLIND: picks whitelisted Rare over Unknown, but blind-draws if only Titanic is
        // known.
        h = new SuperpairsHandler(bound -> 0);
        h.whitelist(Set.of("r"));
        h.policy(
                new Policy(
                        true,
                        true,
                        4,
                        false,
                        false,
                        true,
                        ExperimentConfig.InstantFindMode.HIGH_OR_BLIND));
        h.observe(List.of(shown(0, titanic), shown(1, rare), back(2)), 5, false, Turn.SECOND, 0);
        h.observe(covered(3), 5, true, Turn.INSTANT, 1);
        assertEquals(1, h.recommendation(), "HIGH_OR_BLIND picks whitelisted Rare");
        h.whitelist(Set.of());
        assertEquals(2, h.recommendation(), "HIGH_OR_BLIND blind-draws when only Titanic is known");

        // BEST_KNOWN: picks Titanic over Unknown.
        h.policy(
                new Policy(
                        true,
                        true,
                        4,
                        false,
                        false,
                        true,
                        ExperimentConfig.InstantFindMode.BEST_KNOWN));
        assertEquals(0, h.recommendation(), "BEST_KNOWN picks highest known reward");

        // Turn 1 with remaining=1 and known Titanic pair + Unknown: gambles on unknown for powerup.
        h = new SuperpairsHandler(bound -> 0);
        h.policy(
                new Policy(
                        true,
                        true,
                        4,
                        false,
                        false,
                        true,
                        ExperimentConfig.InstantFindMode.T7_OR_BLIND));
        h.observe(List.of(shown(0, titanic), shown(1, titanic), back(2)), 1, false, Turn.FIRST, 0);
        h.observe(covered(3), 1, false, Turn.FIRST, 1);
        assertEquals(
                2,
                h.recommendation(),
                "remaining=1 Turn 1 must flip unknown slot instead of known pair");
    }

    @Test
    void ultraRareAlertDrainsOnceAndResets() {
        var ultra =
                new Reward(
                        "book:[prosecute vi]:6",
                        "Prosecute VI",
                        Tier.ULTRA_RARE,
                        RewardKind.ITEM,
                        6);
        var h = new SuperpairsHandler(bound -> 0);
        h.observe(List.of(shown(0, ultra), back(1)), 10, false, Turn.SECOND, 0);
        var first = h.drainNewUltraRares();
        assertEquals(1, first.size());
        assertEquals(0, first.getFirst().slot());
        assertTrue(h.drainNewUltraRares().isEmpty(), "drained alert must not repeat");
        h.observe(List.of(back(0), back(1)), 10, false, Turn.FIRST, 1);
        h.observe(List.of(shown(0, ultra), back(1)), 9, false, Turn.SECOND, 2);
        assertTrue(h.drainNewUltraRares().isEmpty(), "re-observing same slot must not re-alert");
        h.reset();
        h.observe(List.of(shown(0, ultra), back(1)), 10, false, Turn.SECOND, 3);
        assertEquals(1, h.drainNewUltraRares().size(), "reset clears alerted ULTRA_RARE history");
    }

    @Test
    void configNormalizesNewSuperpairsProtectionFields() {
        var cfg = new ExperimentConfig();
        assertTrue(cfg.huntUltraRare);
        assertTrue(cfg.exploreFirst);
        assertEquals(4, cfg.harvestClicks);
        assertTrue(cfg.pairTitanicBottle);
        assertFalse(cfg.pairGrandBottle);
        assertFalse(cfg.pairNormalBottle);
        assertEquals(ExperimentConfig.InstantFindMode.T7_OR_BLIND, cfg.instantFindMode);
        assertTrue(cfg.alertOnUltraRare);
        assertFalse(cfg.pauseOnUltraRare);
        cfg.harvestClicks = -1;
        cfg.instantFindMode = null;
        cfg.normalize();
        assertEquals(0, cfg.harvestClicks);
        assertEquals(ExperimentConfig.InstantFindMode.T7_OR_BLIND, cfg.instantFindMode);
        cfg.harvestClicks = 99;
        cfg.normalize();
        assertEquals(20, cfg.harvestClicks);
    }

    @Test
    void allowBackgroundUnblocksUnfocusedExperimentsButAlwaysPausesForOverlay() {
        assertFalse(AutoExperiments.isFocusPaused(false, true, false));
        assertTrue(AutoExperiments.isFocusPaused(false, false, false));
        assertTrue(AutoExperiments.isFocusPaused(false, true, true));

        assertFalse(AutoExperiments.isFocusPaused(true, false, false));
        assertFalse(AutoExperiments.isFocusPaused(true, true, false));
        assertTrue(AutoExperiments.isFocusPaused(true, false, true));
        assertTrue(AutoExperiments.isFocusPaused(true, true, true));

        var cfg = new dev.sanctuaryorbs.core.OrbConfig();
        assertFalse(cfg.experiments.allowBackground);
        assertTrue(
                dev.sanctuaryorbs.ui.SettingsSearch.find(cfg, "后台").stream()
                        .anyMatch(e -> e.key().equals("experiments.allow_background")));
        assertTrue(
                dev.sanctuaryorbs.ui.SettingsSearch.find(cfg, "background").stream()
                        .anyMatch(e -> e.key().equals("experiments.allow_background")));
    }

    @Test
    void goldenBountyAndNonBookJackpotsAreUltraRare() {
        var goldenBountyLore =
                List.of(
                        "Combinable in Anvil",
                        "",
                        "When applied to a weapon, increases",
                        "its Scavenger level by 1!",
                        "Can be applied once.",
                        "Requires Scavenger V!",
                        "",
                        "LEGENDARY");
        assertEquals(Tier.ULTRA_RARE, tier(goldenBountyLore));
        assertEquals(Tier.ULTRA_RARE, tier(List.of("Enchanting Pet", "", "LEGENDARY PET")));
        assertEquals(Tier.RARE, tier(List.of("Fish me once", "", "SPECIAL")));
        assertEquals(Tier.RARE, tier(List.of("Special fish", "", "VERY SPECIAL")));
        assertEquals(Tier.ULTRA_RARE, tier(List.of("Cosmetic", "", "MYTHIC")));
        assertEquals(Tier.RARE, tier(List.of("Permanent boost", "", "EPIC")));
        assertEquals(Tier.RARE, tier(List.of("Enchanting Pet", "", "EPIC PET")));
        assertEquals(
                Tier.NORMAL,
                tier(List.of("Deals bonus damage to legendary sea creatures", "UNCOMMON")));

        for (String id :
                List.of(
                        "PESTHUNTING_GUIDE",
                        "CHAIN_END_TIMES",
                        "ENDSTONE_IDOL",
                        "ENSNARED_SNAIL",
                        "FATEFUL_STINGER",
                        "GOLD_BOTTLE_CAP",
                        "GOLDEN_BOUNTY",
                        "OCTOPUS_TENDRIL",
                        "SEVERED_HAND",
                        "SEVERED_PINCER",
                        "TROUBLED_BUBBLE",
                        "VIBRANT_CORAL",
                        "DYE_NADESHIKO")) {
            assertTrue(
                    ExperimentRewards.isUltraRareItem(id, "", Map.of(), List.of()),
                    "Expected ULTRA_RARE for id=" + id);
        }
        assertTrue(
                ExperimentRewards.isUltraRareItem("DYE_CYCLAMEN", "Cyclamen Dye", Map.of(), List.of()));
        assertTrue(ExperimentRewards.isUltraRareItem("", "Golden Bounty", Map.of(), List.of()));
        assertFalse(
                ExperimentRewards.isUltraRareItem(
                        "EXPERIMENT_THE_FISH", "Experiment the Fish", Map.of(), List.of()));
        for (String book :
                List.of(
                        "Cleave VI",
                        "Cubism VI",
                        "Execute VI",
                        "Gravity VI",
                        "Prosecute VI",
                        "Chance V",
                        "Drain V",
                        "Syphon V",
                        "First Strike V",
                        "Life Steal V",
                        "Looting V",
                        "Triple-Strike V",
                        "Snipe IV")) {
            assertTrue(
                    ExperimentRewards.isUltraRareItem(
                            "", "Enchanted Book", Map.of(), List.of(book)),
                    "Expected ULTRA_RARE for book=" + book);
        }
        assertTrue(
                ExperimentRewards.isUltraRareItem(
                        "", "Enchanted Book", Map.of("prosecute", 6), List.of()));
        assertTrue(
                ExperimentRewards.isUltraRareItem(
                        "", "Enchanted Book", Map.of("power", 7), List.of()));
        assertTrue(
                ExperimentRewards.isUltraRareItem(
                        "", "Enchanted Book", Map.of(), List.of("critical vii")));
        for (String rareBook :
                List.of("Power VI", "Sharpness VI", "Drain IV", "Chance IV", "Venomous VI")) {
            assertFalse(
                    ExperimentRewards.isUltraRareItem(
                            "", "Enchanted Book", Map.of(), List.of(rareBook)),
                    "Regular RARE book must not be ULTRA_RARE: " + rareBook);
        }
        assertFalse(
                ExperimentRewards.isUltraRareItem(
                        "TITANIC_EXP_BOTTLE", "Titanic Experience Bottle", Map.of(), List.of()));
    }

    @Test
    void goldenBountyInstantFindAndPairMatch() {
        var goldenBounty =
                new Reward(
                        "GOLDEN_BOUNTY:1",
                        "Golden Bounty",
                        tier(
                                List.of(
                                        "Combinable in Anvil",
                                        "",
                                        "When applied to a weapon, increases",
                                        "its Scavenger level by 1!",
                                        "LEGENDARY")),
                        RewardKind.ITEM,
                        1);
        assertEquals(Tier.ULTRA_RARE, goldenBounty.tier());
        var xp = reward("xp:1", Tier.NORMAL, RewardKind.EXPERIENCE);

        var h = new SuperpairsHandler(bound -> 0);
        h.policy(
                new Policy(
                        true,
                        true,
                        4,
                        false,
                        false,
                        true,
                        ExperimentConfig.InstantFindMode.HIGH_OR_BLIND));
        h.observe(List.of(shown(28, goldenBounty), back(21), back(15)), 21, true, Turn.INSTANT, 1);
        assertEquals(
                28,
                h.recommendation(),
                "Instant Find must immediately pick known Golden Bounty");

        // Without Instant Find: after both Golden Bounty cards are revealed, immediately pair 21 & 28.
        var h2 = new SuperpairsHandler(bound -> 0);
        h2.policy(
                new Policy(
                        true,
                        true,
                        4,
                        false,
                        false,
                        true,
                        ExperimentConfig.InstantFindMode.HIGH_OR_BLIND));
        h2.observe(List.of(shown(28, goldenBounty), back(21), back(15)), 18, false, Turn.FIRST, 1);
        h2.observe(List.of(back(28), back(21), shown(15, xp)), 17, false, Turn.SECOND, 2);
        h2.observe(List.of(back(28), shown(21, goldenBounty), back(15)), 16, false, Turn.FIRST, 3);
        int first = h2.recommendation();
        assertTrue(first == 21 || first == 28, "Must immediately start pairing Golden Bounty");
        h2.observe(List.of(shown(21, goldenBounty), back(28), back(15)), 15, false, Turn.SECOND, 4);
        assertEquals(28, h2.recommendation(), "Must complete the Golden Bounty pair");
    }
}
