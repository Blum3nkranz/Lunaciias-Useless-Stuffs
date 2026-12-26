package dev.sanctuaryorbs.ui;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class UiMotionTest {
    @Test
    void entryFadesAndRisesThenSettlesExactly() {
        var motion = new UiMotion(0);
        assertEquals(0, motion.frame(0).alpha());
        assertEquals(8, motion.frame(0).y());
        double alpha = 0, y = 8;
        for (long now = 0; now <= UiMotion.OPEN; now += 10_000_000) {
            var f = motion.frame(now);
            assertTrue(f.alpha() >= alpha);
            assertTrue(f.y() <= y);
            alpha = f.alpha();
            y = f.y();
        }
        assertEquals(1, alpha);
        assertEquals(0, y);
        assertTrue(motion.interactive(UiMotion.OPEN));
        assertFalse(motion.interactive(UiMotion.OPEN - 1));
        assertFalse(motion.frame(10_000_000_000L).finished());
    }

    @Test
    void exitFadesUpAndCompletesWithoutWaitingForFrames() {
        var motion = new UiMotion(0);
        motion.close(UiMotion.OPEN);
        assertTrue(motion.closing());
        assertFalse(motion.interactive(UiMotion.OPEN));
        var half = motion.frame(UiMotion.OPEN + UiMotion.CLOSE / 2);
        assertTrue(half.alpha() > 0 && half.alpha() < 1);
        assertTrue(half.y() < 0);
        assertFalse(half.finished());
        var end = motion.frame(UiMotion.OPEN + UiMotion.CLOSE);
        assertTrue(end.finished());
        assertEquals(0, end.alpha());
        assertEquals(-8, end.y());
    }

    @Test
    void closeDuringEntryIsContinuousAndRepeatedCloseDoesNotRestart() {
        var motion = new UiMotion(0);
        var before = motion.frame(40_000_000);
        motion.close(40_000_000);
        assertEquals(before.alpha(), motion.frame(40_000_000).alpha());
        assertEquals(before.y(), motion.frame(40_000_000).y());
        motion.close(100_000_000);
        assertTrue(motion.frame(40_000_000 + UiMotion.CLOSE).finished());
    }

    @Test
    void nestedOpacityMultipliesOnceAndRestoresUnrelatedRendering() {
        double parent = UiOpacity.multiply(.5);
        try {
            assertEquals(0x80123456, UiOpacity.color(0xff123456));
            double nested = UiOpacity.multiply(.5);
            try {
                assertEquals(0x40123456, UiOpacity.color(0xff123456));
                assertEquals(0x20123456, UiOpacity.color(0x80123456));
            } finally {
                UiOpacity.restore(nested);
            }
            assertEquals(0x80123456, UiOpacity.color(0xff123456));
        } finally {
            UiOpacity.restore(parent);
        }
        assertEquals(0xff123456, UiOpacity.color(0xff123456));
    }
}
