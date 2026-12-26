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
}
