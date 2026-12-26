package dev.sanctuaryorbs.core;

import java.util.*;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DiscoveryGroupingTest {
    final DiscoveryMessages state = new DiscoveryMessages();
    final DiscoveryConfig config = new DiscoveryConfig();
    final List<String> local = new ArrayList<>(), sent = new ArrayList<>();

    void add(String source, int id, int x, long now) {
        add(source, id, x, now, () -> true);
    }

    void add(String source, int id, int x, long now, BooleanSupplier valid) {
        state.observeGroup(
                new DiscoveryMessages.Key(source, id),
                () -> config,
                source,
                x,
                99,
                17,
                Math.abs(x),
                valid,
                local::add,
                (name, n) -> name + " found " + n,
                now);
    }

    void tick(long now) {
        state.tick(now, sent::add);
    }

    @Test
    void windowDeduplicatesAndSelectsNearestWithoutSuffixInLocalChat() {
        config.localCoordinates = config.sendCoordinates = true;
        add("A", 1, 10, 0);
        add("A", 1, 9, 100);
        add("A", 2, 2, 100);
        tick(1_999_999_999L);
        assertTrue(local.isEmpty());
        assertTrue(sent.isEmpty());
        tick(2_000_000_000L);
        assertEquals(List.of("x: 2, y: 99, z: 17 | (A found 2)"), local);
        assertEquals("pc " + local.getFirst(), DiscoveryTest.bare(sent.getFirst()));
        add("A", 1, 8, 3_000_000_000L);
        tick(4_000_000_000L);
        assertEquals(1, sent.size());
        assertEquals(1, local.size());
    }

    @Test
    void mergedBatchSilencesFifteenSecondsAndDoesNotReplaySuppressedEntities() {
        config.sendCoordinates = true;
        add("A", 1, 2, 0);
        add("A", 2, 3, 0);
        tick(2_000_000_000L);
        add("A", 3, 1, 3_000_000_000L);
        tick(17_000_000_000L);
        assertEquals(1, sent.size());
        add("A", 3, 1, 17_000_000_000L);
        tick(19_000_000_000L);
        assertEquals(1, sent.size());
        add("A", 4, 4, 17_000_000_000L);
        tick(19_000_000_000L);
        assertEquals(2, sent.size());
        add("A", 5, 5, 20_000_000_000L);
        tick(22_000_000_000L);
        assertEquals(3, sent.size());
        assertTrue(DiscoveryTest.bare(sent.getLast()).contains("found 1"));
    }

    @Test
    void filtersAreIndependentButShareTwoSecondGlobalDispatchSpacing() {
        config.sendCoordinates = true;
        add("A", 1, 2, 0);
        add("B", 2, 3, 0);
        state.observe(
                new DiscoveryMessages.Key("structure", 1), config, "City", () -> true, local::add);
        tick(0);
        tick(2_000_000_000L);
        assertEquals(2, sent.size());
        tick(3_999_999_999L);
        assertEquals(2, sent.size());
        tick(4_000_000_000L);
        assertEquals(3, sent.size());
        assertTrue(DiscoveryTest.bare(sent.get(1)).contains("A found 1"));
        assertTrue(DiscoveryTest.bare(sent.get(2)).contains("B found 1"));
    }

    @Test
    void waitingBatchKeepsMergingAndDropsInvalidMembers() {
        config.sendCoordinates = true;
        var alive = new boolean[] {true};
        add("A", 1, 2, 0, () -> alive[0]);
        add("A", 2, 9, 0);
        state.observe(
                new DiscoveryMessages.Key("structure", 1), config, "City", () -> true, local::add);
        tick(1_000_000_000L);
        tick(2_000_000_000L);
        add("A", 3, 4, 2_500_000_000L);
        alive[0] = false;
        tick(3_000_000_000L);
        assertEquals(2, sent.size());
        assertEquals("pc x: 4, y: 99, z: 17 | (A found 2)", DiscoveryTest.bare(sent.getLast()));
    }

    @Test
    void independentOutputsRespectCurrentSettingsAndResetClearsPendingGroups() {
        config.localCoordinates = true;
        add("A", 1, 2, 0);
        tick(2_000_000_000L);
        assertEquals(1, local.size());
        assertTrue(sent.isEmpty());
        config.sendCoordinates = true;
        add("A", 1, 3, 3_000_000_000L);
        tick(5_000_000_000L);
        assertEquals(1, sent.size());
        assertEquals(1, local.size());
        add("B", 2, 4, 6_000_000_000L);
        config.sendCoordinates = config.localCoordinates = false;
        tick(8_000_000_000L);
        assertEquals(1, sent.size());
        assertEquals(1, local.size());
        config.sendCoordinates = true;
        add("C", 3, 5, 9_000_000_000L);
        state.clear();
        tick(20_000_000_000L);
        assertEquals(1, sent.size());
    }

    @Test
    void silenceDoesNotCancelSameBatchRemoteOutputOrAccumulateNewDiscoveries() {
        config.localCoordinates = config.sendCoordinates = true;
        add("A", 1, 2, 0);
        add("A", 2, 3, 0);
        var other = new DiscoveryConfig();
        other.sendCoordinates = true;
        state.observe(
                new DiscoveryMessages.Key("structure", 1), other, "City", () -> true, local::add);
        tick(1_000_000_000L);
        tick(2_000_000_000L);
        assertEquals(1, local.size());
        add("A", 3, 1, 2_500_000_000L);
        tick(3_000_000_000L);
        assertEquals(2, sent.size());
        assertTrue(DiscoveryTest.bare(sent.getLast()).contains("x: 2, y: 99, z: 17 | (A found 2)"));
        tick(20_000_000_000L);
        add("A", 3, 1, 20_000_000_000L);
        tick(22_000_000_000L);
        assertEquals(2, sent.size());
        assertEquals(1, local.size());
    }

    @Test
    void onlySurvivingSingleTargetDoesNotTriggerSilence() {
        config.sendCoordinates = true;
        add("A", 1, 2, 0, () -> false);
        add("A", 2, 3, 0);
        tick(2_000_000_000L);
        add("A", 3, 4, 3_000_000_000L);
        tick(5_000_000_000L);
        assertEquals(2, sent.size());
        assertTrue(DiscoveryTest.bare(sent.getFirst()).contains("found 1"));
    }
}
