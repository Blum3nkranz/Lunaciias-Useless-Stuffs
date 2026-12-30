package dev.sanctuaryorbs.storage;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class StorageProfileStateTest {
    @Test
    void coopNameMatchesConfirmedIdAndNeverDowngrades() {
        var state = new StorageProfileState();
        state.onConnectionChanged("acc-1");

        var t1 = state.onMessage("Profile: Raspberry");
        assertTrue(t1.contextChanged());
        assertTrue(t1.upgradeFromProvisional());
        assertEquals("acc-1/name:Raspberry/normal", state.contextKey());

        var t2 = state.onMessage("Profile ID: 6965ade5-ced1-4e75-8833-ea4cf07490a8");
        assertTrue(t2.contextChanged());
        assertTrue(t2.upgradeFromProvisional());
        assertTrue(t2.aliasChanged());
        assertEquals("acc-1/id:6965ade5ced14e758833ea4cf07490a8/normal", state.contextKey());
        assertEquals("acc-1/name:Raspberry/normal", state.legacyNameContextKey());

        var t3 = state.onMessage("You are playing on profile: Raspberry (Co-op)");
        assertFalse(t3.contextChanged());
        assertEquals("acc-1/id:6965ade5ced14e758833ea4cf07490a8/normal", state.contextKey());

        var t4 = state.onMessage("Profile: Raspberry ♲");
        assertFalse(t4.contextChanged());
        assertEquals("acc-1/id:6965ade5ced14e758833ea4cf07490a8/normal", state.contextKey());
    }

    @Test
    void worldChangeKeepsConfirmedProfileAndAliasesRoundTrip() {
        var state = new StorageProfileState();
        state.onConnectionChanged("acc-1");
        state.onMessage("Profile: Raspberry");
        state.onMessage("Profile ID: 6965ade5-ced1-4e75-8833-ea4cf07490a8");

        String beforeWarp = state.contextKey();
        state.onWorldChanged();
        assertEquals(beforeWarp, state.contextKey());

        // Switching to a different profile changes context cleanly.
        var sw = state.onMessage("You are playing on profile: Coconut (Ironman)");
        assertTrue(sw.contextChanged());
        assertFalse(sw.upgradeFromProvisional());
        assertEquals("acc-1/name:Coconut/normal", state.contextKey());

        // Re-opening after restart with restored aliases resolves straight to the UUID context.
        var encoded = state.encodeAliases();
        var fresh = new StorageProfileState();
        fresh.restoreAliases(encoded);
        fresh.onConnectionChanged("acc-1");
        var resolved = fresh.onMessage("Profile: Raspberry");
        assertTrue(resolved.upgradeFromProvisional());
        assertEquals(beforeWarp, fresh.contextKey());
    }
}
