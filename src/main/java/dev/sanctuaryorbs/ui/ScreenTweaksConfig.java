// SPDX-License-Identifier: GPL-3.0-only
// Adapted from MicrocontrollersDev/Better-Screens, commit 3c6f994.
// Cursor behavior originates in nea89o/Firmament; protection in MoulberrysTweaks.
// See THIRD_PARTY_NOTICES.md for attribution and adaptation details.
package dev.sanctuaryorbs.ui;

public final class ScreenTweaksConfig {
    public boolean preventClosingScreens = false, dontResetCursor = false;
    public int cursorResetMillis = 150;
    public boolean serverListButton = false, serverPreview = false, keepServerScroll = false;

    public void normalize() {
        cursorResetMillis = Math.clamp(cursorResetMillis, 0, 5000);
    }
}
