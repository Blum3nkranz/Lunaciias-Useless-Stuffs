// Adapted from SkyPocket (FriedLoop/Skypocket-for-hypixel-skyblock),
// commit e58cae9993181a285aebe2c91b1e122d0eab499f, Copyright (C) 2026 bitveil,
// licensed under GNU LGPL v3 or later (licenses/SkyPocket-LGPL-3.0.txt).
package dev.sanctuaryorbs.mixin;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Display.TextDisplay.class)
public interface TextDisplayAccessor {
    @Invoker("getText")
    Component lus$getText();
}
