package dev.sanctuaryorbs.fishing;

import static dev.sanctuaryorbs.fishing.FishingCycle.Action.*;

import static org.junit.jupiter.api.Assertions.*;

import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.fishing.ReelPlan.Action;
import dev.sanctuaryorbs.fishing.ReelPlan.Step;
import dev.sanctuaryorbs.fishing.ReelSequence.Item;
import dev.sanctuaryorbs.fishing.ReelSequence.Type;
import dev.sanctuaryorbs.ui.SettingsSearch;
import dev.sanctuaryorbs.ui.UiLanguage;
import dev.sanctuaryorbs.ui.UiStrings;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

class ReelSequenceTest {
    private static final Item ROD = new Item(Type.ROD, "rod-id", "Rod");
    private static final Item WHIP = new Item(Type.WHIP, "whip-id", "Whip");
    private static final Item OTHER = new Item(Type.OTHER, "other-id", "Blade");

    static final class Bar implements ReelSequence.Hotbar {
        int slot = 7;
        boolean available = true, success = true, blocked;
        final List<String> calls = new ArrayList<>();
        final Map<Integer, Item> items = new HashMap<>(Map.of(2, WHIP, 4, OTHER, 7, ROD));

        public boolean available() {
            return available;
        }

        public int selected() {
            return slot;
        }

        public Item item(int index) {
            return items.get(index);
        }

        public void select(int index) {
            if (!blocked) slot = index;
            calls.add("select" + index);
        }

        public boolean use() {
            calls.add("use" + slot);
            return success;
        }

        public void attack() {
            calls.add("attack" + slot);
        }
    }

    private final Bar bar = new Bar();
    private final ReelPlan plan = new ReelPlan();
    private final FishingCycle cycle = new FishingCycle();
    private final UUID hook = UUID.randomUUID(), signal = UUID.randomUUID();

    private void reel() {
        assertEquals(NONE, cycle.tick(hook, 100, 0));
        assertTrue(cycle.signal(signal, hook, 120, 80));
        assertFalse(cycle.signal(signal, hook, 125, 0));
        assertEquals(NONE, cycle.tick(hook, 179, 0));
        assertEquals(REEL, cycle.tick(hook, 180, 0));
        assertTrue(cycle.catchReel());
    }

    private void prepare() {
        reel();
        plan.enabled = true;
        assertTrue(cycle.arm(plan, bar));
        assertFalse(cycle.arm(plan, bar));
    }

    private void equip() {
        prepare();
        assertEquals(NONE, cycle.tick(null, 200, 0));
        assertEquals(NONE, cycle.tick(null, 300, 0));
        assertEquals(2, bar.slot);
    }

    @Test
    void presetIsTimedFromHookRemovalAndRecastsOnlyOnce() {
        prepare();
        assertEquals(NONE, cycle.tick(hook, 600, 0));
        assertTrue(bar.calls.isEmpty());
        assertEquals(NONE, cycle.tick(null, 900, 0));
        assertEquals(FishingCycle.Phase.AFTER_REEL, cycle.phase());
        assertEquals(NONE, cycle.tick(null, 999, 5000));
        assertTrue(bar.calls.isEmpty());
        assertEquals(NONE, cycle.tick(null, 1000, 5000));
        assertEquals(NONE, cycle.tick(null, 1099, 5000));
        assertEquals(List.of("select2"), bar.calls);
        assertEquals(NONE, cycle.tick(null, 1100, 5000));
        assertEquals(NONE, cycle.tick(null, 1349, 5000));
        assertEquals(2, bar.slot);
        assertEquals(NONE, cycle.tick(null, 1350, 5000));
        assertEquals(7, bar.slot);
        assertEquals(NONE, cycle.tick(null, 1499, 5000));
        assertEquals(CAST, cycle.tick(null, 1500, 5000));
        assertEquals(NONE, cycle.tick(null, 2500, 0));
        assertEquals(TIMEOUT, cycle.tick(null, 3500, 0));
        assertEquals(NONE, cycle.tick(null, 4500, 0));
        assertFalse(cycle.runningPlan());
        assertEquals(List.of("select2", "use2", "select7"), bar.calls);
    }

    @Test
    void customPlanPinsTwoItemsAndTakesASnapshot() {
        plan.steps =
                new ArrayList<>(
                        List.of(
                                new Step(Action.SELECT, 0, 4, "other-id", "Blade"),
                                Step.of(Action.ATTACK, 0),
                                Step.of(Action.WAIT, 75),
                                Step.whip(40),
                                Step.of(Action.USE, 80)));
        plan.returnMs = plan.castMs = 0;
        prepare();
        plan.steps.clear();
        plan.castMs = 4000;
        assertEquals(NONE, cycle.tick(null, 200, 0));
        assertEquals(List.of("select4"), bar.calls);
        assertEquals(NONE, cycle.tick(null, 250, 0));
        assertEquals(NONE, cycle.tick(null, 325, 0));
        assertEquals(NONE, cycle.tick(null, 365, 0));
        assertEquals(NONE, cycle.tick(null, 444, 0));
        assertEquals(List.of("select4", "attack4", "select2"), bar.calls);
        assertEquals(NONE, cycle.tick(null, 445, 0));
        assertEquals(NONE, cycle.tick(null, 495, 0));
        assertEquals(CAST, cycle.tick(null, 545, 0));
        UUID next = UUID.randomUUID();
        assertEquals(NONE, cycle.tick(next, 650, 0));
        assertFalse(cycle.runningPlan());
        assertTrue(cycle.acceptsSignals(next));
        assertFalse(cycle.signal(signal, next, 700, 0));
        assertTrue(cycle.signal(UUID.randomUUID(), next, 701, 0));
        assertEquals(List.of("select4", "attack4", "select2", "use2", "select7"), bar.calls);
    }

    @Test
    void waitsUseActualPreviousStepAndNeverCatchUpInABurst() {
        equip();
        assertEquals(NONE, cycle.tick(null, 900, 0));
        assertEquals(2, bar.slot);
        assertEquals(NONE, cycle.tick(null, 1149, 0));
        assertEquals(2, bar.slot);
        assertEquals(NONE, cycle.tick(null, 1150, 0));
        assertEquals(7, bar.slot);
        assertEquals(CAST, cycle.tick(null, 1300, 0));
    }

    @Test
    void disabledPreservesVanillaSchedulerAndRetries() {
        reel();
        assertFalse(plan.enabled);
        assertFalse(cycle.arm(plan, bar));
        assertEquals(NONE, cycle.tick(null, 200, 300));
        assertEquals(CAST, cycle.tick(null, 480, 300));
        assertEquals(CAST, cycle.tick(null, 1480, 300));
        assertEquals(CAST, cycle.tick(null, 2480, 300));
        assertEquals(TIMEOUT, cycle.tick(null, 3480, 300));
        assertTrue(bar.calls.isEmpty());
    }

    @Test
    void groundRecoveryNeverUsesAnItem() {
        cycle.tick(hook, 100, 0);
        cycle.groundRecovery(hook, 120, 0);
        assertEquals(REEL, cycle.tick(hook, 120, 0));
        plan.enabled = true;
        assertFalse(cycle.catchReel());
        assertFalse(cycle.arm(plan, bar));
        assertEquals(CAST, cycle.tick(null, 500, 300));
        assertTrue(bar.calls.isEmpty());
    }

    @Test
    void menuPauseAndWorldResetDiscardTheQueue() {
        equip();
        cycle.pause(null);
        assertFalse(cycle.runningPlan());
        assertEquals(NONE, cycle.tick(null, 1000, 0));
        cycle.reset();
        assertEquals(NONE, cycle.tick(null, 2000, 0));
        assertEquals(List.of("select2"), bar.calls);
    }

    @Test
    void manualSlotChangeDoesNotFightThePlayer() {
        equip();
        bar.slot = 4;
        assertEquals(CANCELLED, cycle.tick(null, 400, 0));
        assertEquals(NONE, cycle.tick(null, 1000, 0));
        assertEquals(4, bar.slot);
        assertEquals(List.of("select2"), bar.calls);
    }

    @Test
    void itemReplacedWithIdenticalNameIsRejected() {
        equip();
        bar.items.put(2, new Item(Type.WHIP, "replacement", "Whip"));
        assertEquals(CANCELLED, cycle.tick(null, 400, 0));
        assertEquals(List.of("select2"), bar.calls);
    }

    @Test
    void missingRodCancelsBeforeUse() {
        equip();
        bar.items.remove(7);
        assertEquals(CANCELLED, cycle.tick(null, 400, 0));
        assertEquals(List.of("select2"), bar.calls);
    }

    @Test
    void lostPlayerOrDisabledInputCancelsWhileWaitingForRemoval() {
        prepare();
        bar.available = false;
        assertEquals(CANCELLED, cycle.tick(hook, 250, 0));
        assertFalse(cycle.runningPlan());
        assertTrue(bar.calls.isEmpty());
    }

    @Test
    void stalledClientNeverReplaysOverdueClick() {
        equip();
        assertEquals(TIMEOUT, cycle.tick(null, 2400, 0));
        assertFalse(cycle.runningPlan());
        assertEquals(List.of("select2"), bar.calls);
    }

    @Test
    void unexpectedReplacementHookAborts() {
        prepare();
        UUID replacement = UUID.randomUUID();
        assertEquals(NONE, cycle.tick(replacement, 300, 0));
        assertFalse(cycle.runningPlan());
        assertFalse(cycle.acceptsSignals(replacement));
        assertTrue(bar.calls.isEmpty());
    }

    @Test
    void newCastDuringPlanIsNotReeledIn() {
        equip();
        assertEquals(CANCELLED, cycle.tick(UUID.randomUUID(), 400, 0));
        assertEquals(List.of("select2"), bar.calls);
    }

    @Test
    void unresolvedHookTimesOutWithoutSelectingAnything() {
        prepare();
        cycle.tick(hook, 1000, 0);
        assertEquals(TIMEOUT, cycle.tick(hook, 2180, 0));
        assertFalse(cycle.runningPlan());
        assertTrue(bar.calls.isEmpty());
    }

    @Test
    void failedSelectionCannotUseTheRod() {
        prepare();
        bar.blocked = true;
        assertEquals(NONE, cycle.tick(null, 200, 0));
        assertEquals(CANCELLED, cycle.tick(null, 300, 0));
        assertEquals(List.of("select2"), bar.calls);
    }

    @Test
    void failedUseIsNotRetried() {
        equip();
        bar.success = false;
        assertEquals(CANCELLED, cycle.tick(null, 400, 0));
        assertEquals(NONE, cycle.tick(null, 900, 0));
        assertEquals(List.of("select2", "use2"), bar.calls);
    }

    @Test
    void preflightRejectsMissingWhipWrongSlotAndRodTargets() {
        reel();
        plan.enabled = true;
        bar.items.remove(2);
        assertFalse(cycle.arm(plan, bar));
        plan.steps.set(0, new Step(Action.SELECT, 10, 4, "different", "Blade"));
        assertFalse(cycle.arm(plan, bar));
        plan.steps.set(0, new Step(Action.SELECT, 10, 7, "rod-id", "Rod"));
        assertFalse(cycle.arm(plan, bar));
        assertTrue(bar.calls.isEmpty());
    }

    @Test
    void invalidOrderRangeAndNullsFailClosed() {
        plan.enabled = true;
        plan.steps.add(null);
        assertFalse(plan.valid());
        plan.steps = List.of(Step.of(Action.ATTACK, 0));
        assertFalse(plan.valid());
        plan.steps = List.of(Step.whip(5001));
        assertFalse(plan.valid());
        plan.steps = Collections.nCopies(ReelPlan.MAX_STEPS + 1, Step.whip(0));
        assertFalse(plan.valid());
        plan.steps = List.of(new Step(Action.SELECT, 0, 10, "slot", "slot"));
        assertFalse(plan.valid());
        plan.steps = List.of(Step.whip(0));
        plan.castMs = -1;
        assertFalse(plan.valid());
    }

    @Test
    void oldSavedAndMalformedConfigsAndSearch(@TempDir Path dir) throws Exception {
        Path p = dir.resolve("settings.json");
        Files.writeString(
                p,
                """
                {"fishing":{"autoFish":true,"recastDelayMs":314}}
                """);
        var c = OrbConfig.load(p);
        assertFalse(c.fishing.afterReel.enabled);
        assertEquals(314, c.fishing.recastDelayMs);
        c.fishing.afterReel.enabled = true;
        c.fishing.afterReel.steps.set(0, new Step(Action.SELECT, 180, 4, "other-id", "Blade"));
        c.fishing.afterReel.castMs = 617;
        c.save(p);
        var loaded = OrbConfig.load(p);
        assertTrue(loaded.fishing.afterReel.enabled);
        assertEquals(c.fishing.afterReel.steps, loaded.fishing.afterReel.steps);
        assertEquals(617, loaded.fishing.afterReel.castMs);
        assertTrue(
                SettingsSearch.find(loaded, "甩鞭").stream()
                        .anyMatch(e -> e.key().equals("fishing.plan.edit")));
        assertTrue(
                SettingsSearch.find(loaded, "Soul Whip").stream()
                        .anyMatch(e -> e.key().equals("fishing.plan.edit")));
        assertTrue(
                UiStrings.text(UiLanguage.EN_US, "en_us", "fishing.plan.total", 600)
                        .contains("600"));
        assertTrue(
                UiStrings.text(UiLanguage.ZH_CN, "zh_cn", "fishing.plan.total", 600)
                        .contains("600"));
        Files.writeString(
                p,
                """
                {"fishing":{"enabled":true,"afterReel":{"enabled":true,"steps":[null]}}}
                """);
        var malformed = OrbConfig.load(p).fishing;
        assertTrue(malformed.enabled);
        assertFalse(malformed.afterReel.enabled);
        assertTrue(malformed.afterReel.valid());
    }

    @Test
    void longDelayIsNotAStalledClient() {
        plan.steps.set(0, Step.whip(5000));
        prepare();
        for (long now = 200; now < 5200; now += 250)
            assertEquals(NONE, cycle.tick(null, now, 0));
        assertTrue(bar.calls.isEmpty());
        assertEquals(NONE, cycle.tick(null, 5200, 0));
        assertEquals(List.of("select2"), bar.calls);
    }

    @Test
    void automaticChoiceIsPinnedWhenTheCatchStarts() {
        bar.items.put(6, new Item(Type.WHIP, "second", "Second"));
        prepare();
        bar.items.remove(2);
        assertEquals(CANCELLED, cycle.tick(null, 200, 0));
        assertTrue(bar.calls.isEmpty());
    }

    @Test
    void futureSlotChangesAlsoCancelTheSequence() {
        plan.steps.add(new Step(Action.SELECT, 20, 4, "other-id", "Blade"));
        equip();
        bar.items.remove(4);
        assertEquals(CANCELLED, cycle.tick(null, 400, 0));
        assertEquals(List.of("select2"), bar.calls);
    }

    @Test
    void rodIdentityIgnoresNameAndLoreUpdatesButDistinguishesUuidAndId() {
        String a = FishingHotbar.identityKey("minecraft:fishing_rod", "HELLFIRE_ROD", "uuid-1", "Hellfire Rod ✪");
        String b = FishingHotbar.identityKey("minecraft:fishing_rod", "HELLFIRE_ROD", "uuid-1", "Hellfire Rod ✪✪");
        String diffUuid = FishingHotbar.identityKey("minecraft:fishing_rod", "HELLFIRE_ROD", "uuid-2", "Hellfire Rod ✪");
        String diffId = FishingHotbar.identityKey("minecraft:fishing_rod", "MAGMA_ROD", "uuid-1", "Hellfire Rod ✪");
        String vanillaA = FishingHotbar.identityKey("minecraft:fishing_rod", "", "", "Rod A");
        String vanillaB = FishingHotbar.identityKey("minecraft:fishing_rod", "", "", "Rod B");

        assertEquals(a, b);
        assertNotEquals(a, diffUuid);
        assertNotEquals(a, diffId);
        assertNotEquals(vanillaA, vanillaB);
    }

    @Test
    void backgroundFishingAllowsOnlyChatScreenAndUnfocusedWindowWhenEnabled() {
        assertTrue(AutoFishing.allowsScreen(false, true, false));
        assertFalse(AutoFishing.allowsScreen(false, false, true));
        assertFalse(AutoFishing.allowsScreen(false, false, false));

        assertTrue(AutoFishing.allowsScreen(true, true, false));
        assertTrue(AutoFishing.allowsScreen(true, false, true));
        assertFalse(AutoFishing.allowsScreen(true, false, false));

        assertTrue(AutoFishing.focusAllowed(false, true));
        assertFalse(AutoFishing.focusAllowed(false, false));
        assertTrue(AutoFishing.focusAllowed(true, false));
        assertTrue(AutoFishing.focusAllowed(true, true));
    }

    @Test
    void legacyConfigDefaultsFishingAllowBackgroundFalseAndSearchFindsIt(@TempDir Path dir)
            throws Exception {
        var p = dir.resolve("legacy-fishing.json");
        Files.writeString(p, "{\"fishing\":{\"enabled\":true,\"autoFish\":true}}");
        var cfg = OrbConfig.load(p);
        assertFalse(cfg.fishing.allowBackground);
        assertTrue(
                SettingsSearch.find(cfg, "聊天栏").stream()
                        .anyMatch(e -> e.key().equals("fishing.allow_background")));
        assertTrue(
                SettingsSearch.find(cfg, "background").stream()
                        .anyMatch(e -> e.key().equals("fishing.allow_background")));
    }

    @Test
    void hasSignalsReflectsActiveBiteSignals() {
        var c = new FishingCycle();
        assertFalse(c.hasSignals());
        assertEquals(NONE, c.tick(hook, 100, 0));
        assertTrue(c.signal(signal, hook, 120, 80));
        assertTrue(c.hasSignals());
        c.retainSignals(Set.of());
        assertFalse(c.hasSignals());
        assertEquals(NONE, c.tick(UUID.randomUUID(), 200, 0));
        c.reset();
        assertFalse(c.hasSignals());
    }
}
