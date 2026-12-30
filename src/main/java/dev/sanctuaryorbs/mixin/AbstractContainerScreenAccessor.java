package dev.sanctuaryorbs.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.*;

@Mixin(AbstractContainerScreen.class)
public interface AbstractContainerScreenAccessor {
    @Invoker("getTooltipFromContainerItem")
    java.util.List<net.minecraft.network.chat.Component> lus$itemTooltip(
            net.minecraft.world.item.ItemStack item);

    @Invoker("extractTooltip")
    void lus$tooltip(net.minecraft.client.gui.GuiGraphicsExtractor g, int x, int y);

    @Invoker("getHoveredSlot")
    Slot lus$hovered(double x, double y);

    @Accessor("leftPos")
    int lus$left();

    @Accessor("topPos")
    int lus$top();

    @Accessor("imageWidth")
    int lus$imageWidth();

    @Accessor("imageHeight")
    int lus$imageHeight();
}
