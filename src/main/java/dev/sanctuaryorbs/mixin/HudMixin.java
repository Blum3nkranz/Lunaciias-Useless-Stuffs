package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.hud.HudMessageLayout;
import dev.sanctuaryorbs.hud.ScoreboardDisplay;
import dev.sanctuaryorbs.ui.FontSizing;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.scores.Objective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(Hud.class)
public abstract class HudMixin {
    @Shadow private ItemStack lastToolHighlight;
    @Shadow private int toolHighlightTimer;
    @Shadow private Component overlayMessageString;
    @Shadow private int overlayMessageTime;

    @ModifyArgs(
            method = "extractSelectedItemName",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/gui/GuiGraphicsExtractor;textWithBackdrop(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIII)V"))
    private void lus$itemPosition(Args args, GuiGraphicsExtractor graphics) {
        if (OrbHudClient.active()) args.set(3, lus$positions(graphics, args.get(1)).itemY());
    }

    @ModifyArgs(
            method = "extractOverlayMessage",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/gui/GuiGraphicsExtractor;textWithBackdrop(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIII)V"))
    private void lus$actionPosition(Args args, GuiGraphicsExtractor graphics, DeltaTracker delta) {
        // Vanilla translates the actionbar origin to height - 68, then draws at local y = -4.
        if (OrbHudClient.active())
            args.set(3, lus$positions(graphics, null).actionY() - (graphics.guiHeight() - 68));
    }

    @Unique
    private HudMessageLayout.Positions lus$positions(GuiGraphicsExtractor g, Component itemName) {
        var mc = Minecraft.getInstance();
        var font = mc.font;
        boolean itemVisible = toolHighlightTimer > 0 && !lastToolHighlight.isEmpty();
        if (itemName == null && itemVisible) {
            var name =
                    Component.empty()
                            .append(lastToolHighlight.getHoverName())
                            .withStyle(lastToolHighlight.getRarity().color());
            if (lastToolHighlight.has(DataComponents.CUSTOM_NAME))
                name.withStyle(ChatFormatting.ITALIC);
            itemName = name;
        }
        int itemWidth = itemVisible ? font.width(itemName) : 0;
        boolean actionVisible = overlayMessageString != null && overlayMessageTime > 0;
        int actionWidth = actionVisible ? font.width(overlayMessageString) : 0;
        int lineHeight = FontSizing.height(9),
                itemY =
                        g.guiHeight()
                                - 59
                                + (mc.gameMode != null && !mc.gameMode.canHurtPlayer() ? 14 : 0);
        return HudMessageLayout.resolve(
                OrbHudClient.config,
                dev.sanctuaryorbs.hud.InventoryHudRenderer.layout(
                        OrbHudClient.config, g.guiWidth(), g.guiHeight()),
                new HudMessageLayout.Line(
                        (g.guiWidth() - itemWidth) / 2, itemY, itemWidth, lineHeight, itemVisible),
                new HudMessageLayout.Line(
                        g.guiWidth() / 2 - actionWidth / 2,
                        g.guiHeight() - 72,
                        actionWidth,
                        lineHeight,
                        actionVisible));
    }

    @Inject(method = "displayScoreboardSidebar", at = @At("HEAD"), cancellable = true)
    private void lus$sidebar(GuiGraphicsExtractor graphics, Objective objective, CallbackInfo ci) {
        if (ScoreboardDisplay.render(graphics, objective)) ci.cancel();
    }
}
