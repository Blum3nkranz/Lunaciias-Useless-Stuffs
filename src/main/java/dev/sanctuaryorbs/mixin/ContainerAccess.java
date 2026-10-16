package dev.sanctuaryorbs.mixin;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.*;
@Mixin(AbstractContainerScreen.class)
public interface ContainerAccess {
    @Invoker("getHoveredSlot") Slot lus$hovered(double x,double y);
    @Accessor("leftPos") int lus$left();
    @Accessor("topPos") int lus$top();
}
