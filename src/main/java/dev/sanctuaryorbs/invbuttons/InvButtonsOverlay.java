package dev.sanctuaryorbs.invbuttons;

import com.mojang.blaze3d.platform.InputConstants;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.StorageOverlay;
import dev.sanctuaryorbs.mixin.ContainerAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

/** Renders configured inventory shortcut buttons and handles left-click command dispatch. */
public final class InvButtonsOverlay {
    public static final Identifier BUTTONS_TEXTURE = OrbHudClient.id("textures/invbuttons/buttons.png");

    private InvButtonsOverlay() {}

    public static boolean shouldShow(AbstractContainerScreen<?> screen) {
        if (screen == null) return false;
        InvButtonsConfig cfg = InvButtonsConfig.get();
        if (!cfg.enabled) return false;
        if (StorageOverlay.active() || StorageOverlay.owns(screen)) return false;
        if (cfg.hideInCreative) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.gameMode != null && mc.gameMode.getPlayerMode().isCreative()) return false;
        }
        return true;
    }

    public static void render(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (!shouldShow(screen)) return;
        InvButtonsConfig cfg = InvButtonsConfig.get();
        if (cfg.buttons.isEmpty()) return;

        ContainerAccess access = (ContainerAccess) screen;
        int guiLeft = access.lus$left();
        int guiTop = access.lus$top();
        int imageWidth = access.lus$imageWidth();
        int imageHeight = access.lus$imageHeight();
        boolean isPlayerInventory = screen instanceof InventoryScreen;
        var font = Minecraft.getInstance().font;

        InvButtonData hoveredBtn = null;
        InvButtonLayout.Pos hoveredPos = null;

        for (var btn : cfg.buttons) {
            InvButtonLayout.Pos pos = InvButtonLayout.resolvePosition(btn, guiLeft, guiTop, imageWidth, imageHeight, isPlayerInventory);
            if (pos == null) continue;
            int bgIdx = Math.clamp(btn.backgroundIndex, 0, InvButtonLayout.BACKGROUND_COUNT - 1);
            g.blit(RenderPipelines.GUI_TEXTURED, BUTTONS_TEXTURE, pos.x(), pos.y(), bgIdx * 18f, 18f, 18, 18, 90, 36);

            Identifier customTex = InvButtonData.resolveCustomTexture(btn.itemId);
            if (customTex != null) {
                g.blit(RenderPipelines.GUI_TEXTURED, customTex, pos.x() + 1, pos.y() + 1, 0f, 0f, 16, 16, 16, 16);
            } else {
                ItemStack stack = btn.getItemStack();
                if (!stack.isEmpty()) {
                    g.item(stack, pos.x() + 1, pos.y() + 1);
                } else {
                    g.centeredText(font, Component.literal("?"), pos.x() + 9, pos.y() + 5, 0xFFFFFFFF);
                }
            }

            if (InvButtonLayout.contains(pos, mouseX, mouseY)) {
                hoveredBtn = btn;
                hoveredPos = pos;
            }
        }

        if (hoveredBtn != null && hoveredPos != null) {
            drawBorder(g, hoveredPos.x(), hoveredPos.y(), InvButtonLayout.BUTTON_SIZE, InvButtonLayout.BUTTON_SIZE, 0xFFFFFFFF);
            if (cfg.showTooltips && hoveredBtn.command != null && !hoveredBtn.command.isBlank()) {
                g.setTooltipForNextFrame(font, Component.literal(hoveredBtn.command), mouseX, mouseY);
            }
        }
    }

    public static boolean hit(AbstractContainerScreen<?> screen, double mouseX, double mouseY) {
        if (!shouldShow(screen)) return false;
        ContainerAccess access = (ContainerAccess) screen;
        int guiLeft = access.lus$left();
        int guiTop = access.lus$top();
        int imageWidth = access.lus$imageWidth();
        int imageHeight = access.lus$imageHeight();
        boolean isPlayerInventory = screen instanceof InventoryScreen;
        for (var btn : InvButtonsConfig.get().buttons) {
            InvButtonLayout.Pos pos = InvButtonLayout.resolvePosition(btn, guiLeft, guiTop, imageWidth, imageHeight, isPlayerInventory);
            if (InvButtonLayout.contains(pos, mouseX, mouseY)) return true;
        }
        return false;
    }

    public static boolean click(AbstractContainerScreen<?> screen, MouseButtonEvent e) {
        if (e.button() != InputConstants.MOUSE_BUTTON_LEFT || !shouldShow(screen)) return false;
        var buttons = InvButtonsConfig.get().buttons;
        if (buttons.isEmpty()) return false;

        ContainerAccess access = (ContainerAccess) screen;
        int guiLeft = access.lus$left();
        int guiTop = access.lus$top();
        int imageWidth = access.lus$imageWidth();
        int imageHeight = access.lus$imageHeight();
        boolean isPlayerInventory = screen instanceof InventoryScreen;

        for (int i = buttons.size() - 1; i >= 0; i--) {
            var btn = buttons.get(i);
            InvButtonLayout.Pos pos = InvButtonLayout.resolvePosition(btn, guiLeft, guiTop, imageWidth, imageHeight, isPlayerInventory);
            if (!InvButtonLayout.contains(pos, e.x(), e.y())) continue;

            Minecraft mc = Minecraft.getInstance();
            String cmd = btn.command == null ? "" : btn.command.trim();
            if (cmd.startsWith("/")) cmd = cmd.substring(1).trim();
            if (!cmd.isEmpty() && mc.getConnection() != null) {
                mc.getConnection().sendCommand(cmd);
            }
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
            return true;
        }
        return false;
    }

    private static void drawBorder(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y + 1, x + 1, y + h - 1, color);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }
}
