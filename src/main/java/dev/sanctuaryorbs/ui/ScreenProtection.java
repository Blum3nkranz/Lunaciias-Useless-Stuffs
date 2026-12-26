// SPDX-License-Identifier: GPL-3.0-only
// Adapted from MicrocontrollersDev/Better-Screens, commit 3c6f994.
// Cursor behavior originates in nea89o/Firmament; protection in MoulberrysTweaks.
// See THIRD_PARTY_NOTICES.md for attribution and adaptation details.
package dev.sanctuaryorbs.ui;

import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.client.gui.screens.social.SocialInteractionsScreen;
import dev.sanctuaryorbs.OrbHudClient;

public final class ScreenProtection {
    public static boolean protects(Screen screen) {
        return OrbHudClient.config != null
                && OrbHudClient.config.screens.preventClosingScreens
                && eligible(screen);
    }

    public static boolean eligible(Screen screen) {
        if (screen == null || screen instanceof AbstractContainerScreen<?>) return false;
        return screen instanceof ChatScreen
                || screen instanceof PauseScreen
                || screen instanceof OptionsScreen
                || screen instanceof OptionsSubScreen
                || screen instanceof PackSelectionScreen
                || screen instanceof SocialInteractionsScreen
                || screen instanceof LusScreen
                || screen instanceof ColorPickerScreen;
    }
}
