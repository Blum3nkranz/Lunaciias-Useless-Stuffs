package dev.sanctuaryorbs.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import dev.sanctuaryorbs.OrbHudClient;

public final class UiText {
    public static Component of(String key, Object... args) {
        return Component.literal(
                UiStrings.text(
                        OrbHudClient.config.language,
                        Minecraft.getInstance().options.languageCode,
                        key,
                        args));
    }

    /** Null-safe and headless-test-safe check for whether the active UI language is zh_cn. */
    public static boolean isZh() {
        try {
            var cfg = OrbHudClient.config;
            var mc = Minecraft.getInstance();
            return cfg != null
                    && mc != null
                    && mc.options != null
                    && cfg.language.resolve(mc.options.languageCode).equals("zh_cn");
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static String pick(String zh, String en) {
        return isZh() ? zh : en;
    }

    public static Component literal(String zh, String en) {
        return Component.literal(pick(zh, en));
    }
}
