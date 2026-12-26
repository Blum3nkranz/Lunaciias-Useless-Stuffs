package dev.sanctuaryorbs.slayer;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EntityMotionTrackerTest {
    @Test
    void tracksPositionsWithTtlAndCapsTrails() {
        var tracker = new EntityMotionTracker<Object>();
        Object key = new Object();
        tracker.recordPosition(key, new Vec3(1, 2, 3), 1000L);

        assertNotNull(tracker.latestPosition(key, 1200L, 400L));
        assertEquals(new Vec3(1, 2, 3), tracker.latestPosition(key, 1400L, 400L).pos());
        assertNull(tracker.latestPosition(key, 1401L, 400L));

        for (int i = 0; i < 5; i++) {
            tracker.addTrail(
                    new EntityMotionTracker.Trail(
                            new Vec3(i, 0, 0),
                            new Vec3(i + 1, 0, 0),
                            i % 2 == 0,
                            true,
                            true,
                            1000L + i * 100L),
                    3);
        }
        assertEquals(3, tracker.trails().size());
        assertEquals(2.0, tracker.trails().getFirst().from().x, 1e-6);

        tracker.prune(1600L, 400L, 300L, k -> false);
        assertEquals(0, tracker.positionCount());
        assertEquals(2, tracker.trails().size());

        tracker.clear();
        assertEquals(0, tracker.positionCount());
        assertTrue(tracker.trails().isEmpty());
    }
}
