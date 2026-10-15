package dev.sanctuaryorbs;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public final class UiText {
    public static Component of(String key,Object...args) {
        return Component.literal(UiStrings.text(OrbHudClient.config.language,Minecraft.getInstance().options.languageCode,key,args));
    }
}
