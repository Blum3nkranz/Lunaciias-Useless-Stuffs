package dev.sanctuaryorbs.hud;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.ui.SettingsSearch;

class NotificationStackTest {
    @Test
    void distinctFeaturesKeepTheirTitlesAndIndependentState() {
        var stack = new NotificationStack();
        stack.push("Resource Orb HUD", true, 0);
        stack.push("Quick Leap", false, 100_000_000);
        var frames = stack.frames(400_000_000);
        assertEquals("Resource Orb HUD", frames.getFirst().title());
        assertEquals("Quick Leap", frames.getLast().title());
        assertTrue(frames.getFirst().enabled());
        assertFalse(frames.getLast().enabled());
    }

    @Test
    void lifetimeAndFastFadesUseWallTime() {
        var stack = new NotificationStack();
        stack.push(true, 0);
        assertEquals(0, stack.frames(0).getFirst().opacity());
        assertEquals(1, stack.frames(120_000_000L).getFirst().opacity());
        assertEquals(1, stack.frames(1_850_000_000L).getFirst().opacity());
        assertTrue(stack.frames(1_950_000_000L).getFirst().opacity() < 1);
        assertTrue(stack.frames(2_000_000_000L).isEmpty());
    }

    @Test
    void appearanceAndDisappearanceBothMoveUp() {
        var stack = new NotificationStack();
        stack.push(true, 0);
        assertTrue(
                stack.frames(50_000_000L).getFirst().rise()
                        > stack.frames(250_000_000L).getFirst().rise());
        assertEquals(0, stack.frames(800_000_000L).getFirst().rise());
        assertTrue(
                stack.frames(1_650_000_000L).getFirst().rise()
                        > stack.frames(1_900_000_000L).getFirst().rise());
    }

    @Test
    void newMessagesPushOlderOnesUpAndShrinkWithoutJumping() {
        var stack = new NotificationStack();
        stack.push(true, 0);
        stack.push(false, 400_000_000);
        var initial = stack.frames(400_000_000);
        assertEquals(0, initial.getFirst().depth());
        var middle = stack.frames(500_000_000);
        assertTrue(middle.getFirst().depth() > 0);
        assertTrue(middle.getFirst().depth() < 1);
        assertTrue(middle.getFirst().scale() < middle.getLast().scale());
        double depth = middle.getFirst().depth();
        stack.push(true, 500_000_000);
        assertEquals(depth, stack.frames(500_000_000).getFirst().depth());
        var done = stack.frames(800_000_000);
        assertEquals(2, done.getFirst().depth());
        assertEquals(0, done.getLast().depth());
        assertTrue(done.getFirst().enabled());
        assertFalse(done.get(1).enabled());
        assertEquals(
                2,
                stack.frames(2_000_000_000L).size(),
                "new messages do not restart old lifetimes");
    }

    @Test
    void burstsAreBoundedAndResetDropsEverything() {
        var stack = new NotificationStack();
        for (int i = 0; i < 20; i++) stack.push(i % 2 == 0, i * 10_000_000L);
        var frames = stack.frames(500_000_000);
        assertEquals(3, frames.size());
        assertEquals(2, frames.getFirst().depth());
        assertEquals(.86, frames.getFirst().scale(), .0001);
        stack.clear();
        assertTrue(stack.frames(500_000_000).isEmpty());
    }

    @Test
    void shortcutCanBeFoundInBothLanguages() {
        for (String query : new String[] {"自定义高亮 快捷键", "Custom ESP hotkey"})
            assertTrue(
                    SettingsSearch.find(new OrbConfig(), query).stream()
                            .anyMatch(e -> e.key().equals("esp.binding")));
    }
}
