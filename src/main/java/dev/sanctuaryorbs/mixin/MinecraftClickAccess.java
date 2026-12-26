package dev.sanctuaryorbs.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Minecraft.class)
public interface MinecraftClickAccess {
    @Invoker("startAttack")
    boolean lus$attack();

    @Invoker("startUseItem")
    void lus$use();
}
