// SPDX-License-Identifier: GPL-3.0-only
// Adapted from MicrocontrollersDev/Better-Screens, commit 3c6f994.
// Cursor behavior originates in nea89o/Firmament; protection in MoulberrysTweaks.
// See THIRD_PARTY_NOTICES.md for attribution and adaptation details.
package dev.sanctuaryorbs.ui;

import dev.sanctuaryorbs.OrbHudClient;

public final class ScreenTweaks {
    public static final CursorMemory CURSOR = new CursorMemory();

    public static ScreenTweaksConfig config() {
        return OrbHudClient.config.screens;
    }

    public static boolean cursorEnabled() {
        return OrbHudClient.config != null && config().dontResetCursor;
    }
}
