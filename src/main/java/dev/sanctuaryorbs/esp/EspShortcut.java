package dev.sanctuaryorbs.esp;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.hud.NotificationHud;

public final class EspShortcut {
    private static KeyMapping key;

    public static void init(KeyMapping.Category category) {
        key =
                KeyMappingHelper.registerKeyMapping(
                        new KeyMapping(
                                "key.sanctuary_orbs.esp",
                                InputConstants.UNKNOWN.getValue(),
                                category));
    }

    public static Component binding() {
        return key == null ? Component.literal("—") : key.getTranslatedKeyMessage();
    }

    public static void toggle() {
        setEnabled(!OrbHudClient.config.esp.enabled);
    }

    public static void setEnabled(boolean enabled) {
        var config = OrbHudClient.config;
        if (config.esp.enabled == enabled) return;
        config.esp.enabled = enabled;
        CustomEsp.invalidate();
        if (!enabled) NotificationHud.esp("", false);
        config.save();
        NotificationHud.showEsp(enabled);
    }

    private static boolean inGame() {
        var mc = Minecraft.getInstance();
        return mc.level != null
                && mc.player != null
                && mc.gui.screen() == null
                && OrbHudClient.config != null;
    }

    public static boolean key(KeyEvent event, int action) {
        if (key == null || !key.matches(event) || !inGame()) return false;
        if (action == InputConstants.PRESS) toggle();
        return action != InputConstants.RELEASE;
    }

    public static boolean mouse(MouseButtonEvent event, int action) {
        if (key == null || !key.matchesMouse(event) || !inGame() || action != InputConstants.PRESS)
            return false;
        toggle();
        return true;
    }
}
