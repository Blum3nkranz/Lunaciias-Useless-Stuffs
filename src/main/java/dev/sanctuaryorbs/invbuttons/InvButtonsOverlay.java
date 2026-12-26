package dev.sanctuaryorbs.invbuttons;

import com.mojang.blaze3d.platform.InputConstants;
import dev.sanctuaryorbs.ui.NativeUi;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.storage.StorageOverlay;
import dev.sanctuaryorbs.ui.UiText;
import dev.sanctuaryorbs.ui.UiTheme;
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

/**
 * Renders configured inventory shortcut buttons (including expandable folders) and dispatches
 * clicks.
 */
public final class InvButtonsOverlay {
    public static final Identifier BUTTONS_TEXTURE =
            OrbHudClient.id("textures/invbuttons/buttons.png");
    private static final long HOVER_CLOSE_GRACE_MS = 120L;
    private static InvButtonData expandedFolder;
    private static boolean expandedByHover;
    private static long hoverLeaveMs;

    private InvButtonsOverlay() {}

    public static void onScreenChanged() {
        expandedFolder = null;
        expandedByHover = false;
        hoverLeaveMs = 0L;
    }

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

    public static void render(
            AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (!shouldShow(screen)) {
            expandedFolder = null;
            return;
        }
        InvButtonsConfig cfg = InvButtonsConfig.get();
        if (cfg.buttons.isEmpty()) {
            expandedFolder = null;
            return;
        }
        if (expandedFolder != null
                && (!cfg.buttons.contains(expandedFolder) || !expandedFolder.folder)) {
            expandedFolder = null;
        }

        ContainerAccess access = (ContainerAccess) screen;
        int guiLeft = access.lus$left();
        int guiTop = access.lus$top();
        int imageWidth = access.lus$imageWidth();
        int imageHeight = access.lus$imageHeight();
        boolean isPlayerInventory = screen instanceof InventoryScreen;
        var font = Minecraft.getInstance().font;

        InvButtonData hoveredBtn = null;
        InvButtonLayout.Pos hoveredPos = null;
        InvButtonLayout.Pos expandedAnchor = null;

        for (var btn : cfg.buttons) {
            InvButtonLayout.Pos pos =
                    InvButtonLayout.resolvePosition(
                            btn, guiLeft, guiTop, imageWidth, imageHeight, isPlayerInventory);
            if (pos == null) continue;
            boolean isExpanded = btn == expandedFolder;
            if (isExpanded) expandedAnchor = pos;
            drawButtonVisual(g, font, btn, pos.x(), pos.y(), isExpanded);

            if (InvButtonLayout.contains(pos, mouseX, mouseY)) {
                hoveredBtn = btn;
                hoveredPos = pos;
            }
        }

        if (hoveredBtn != null
                && hoveredBtn.folder
                && cfg.hoverExpandFolders
                && !expandedByHover
                && expandedFolder != hoveredBtn) {
            expandedFolder = hoveredBtn;
            expandedAnchor = hoveredPos;
            expandedByHover = true;
            hoverLeaveMs = 0L;
        } else if (hoveredBtn != null
                && hoveredBtn.folder
                && cfg.hoverExpandFolders
                && expandedByHover
                && expandedFolder != hoveredBtn) {
            expandedFolder = hoveredBtn;
            expandedAnchor = hoveredPos;
            hoverLeaveMs = 0L;
        }

        // Render expanded folder child tray on an elevated stratum
        InvButtonData hoveredChild = null;
        InvButtonLayout.Pos hoveredChildPos = null;
        if (expandedFolder != null
                && expandedAnchor != null
                && expandedFolder.children != null
                && !expandedFolder.children.isEmpty()) {
            var layout =
                    InvButtonLayout.resolveFolderLayout(
                            expandedFolder,
                            expandedAnchor,
                            guiLeft,
                            guiTop,
                            imageWidth,
                            imageHeight,
                            screen.width,
                            screen.height);
            if (layout != null && !layout.childPositions().isEmpty()) {
                if (expandedByHover) {
                    boolean over =
                            InvButtonLayout.contains(expandedAnchor, mouseX, mouseY)
                                    || layout.contains(mouseX, mouseY)
                                    || bridgeContains(expandedAnchor, layout, mouseX, mouseY);
                    if (over) {
                        hoverLeaveMs = 0L;
                    } else {
                        long now = System.currentTimeMillis();
                        if (hoverLeaveMs == 0L) hoverLeaveMs = now;
                        else if (now - hoverLeaveMs >= HOVER_CLOSE_GRACE_MS) {
                            expandedFolder = null;
                            expandedByHover = false;
                            hoverLeaveMs = 0L;
                            layout = null;
                        }
                    }
                }
            }
            if (layout != null && !layout.childPositions().isEmpty()) {
                g.nextStratum();
                UiTheme.apply();
                NativeUi.rounded(
                        g,
                        layout.trayX(),
                        layout.trayY(),
                        layout.trayW(),
                        layout.trayH(),
                        4,
                        0xd815171d,
                        false);
                NativeUi.rounded(
                        g,
                        layout.trayX(),
                        layout.trayY(),
                        layout.trayW(),
                        layout.trayH(),
                        4,
                        UiTheme.ACCENT,
                        true);
                for (int i = 0;
                        i < layout.childPositions().size() && i < expandedFolder.children.size();
                        i++) {
                    var child = expandedFolder.children.get(i);
                    var cpos = layout.childPositions().get(i);
                    drawButtonVisual(g, font, child, cpos.x(), cpos.y(), false);
                    if (InvButtonLayout.contains(cpos, mouseX, mouseY)) {
                        hoveredChild = child;
                        hoveredChildPos = cpos;
                    }
                }
            }
        }

        if (hoveredChild != null && hoveredChildPos != null) {
            drawBorder(
                    g,
                    hoveredChildPos.x(),
                    hoveredChildPos.y(),
                    InvButtonLayout.BUTTON_SIZE,
                    InvButtonLayout.BUTTON_SIZE,
                    0xFFFFFFFF);
            if (cfg.showTooltips
                    && hoveredChild.command != null
                    && !hoveredChild.command.isBlank()) {
                g.setTooltipForNextFrame(
                        font, Component.literal(hoveredChild.command), mouseX, mouseY);
            }
        } else if (hoveredBtn != null && hoveredPos != null) {
            drawBorder(
                    g,
                    hoveredPos.x(),
                    hoveredPos.y(),
                    InvButtonLayout.BUTTON_SIZE,
                    InvButtonLayout.BUTTON_SIZE,
                    0xFFFFFFFF);
            if (cfg.showTooltips) {
                if (hoveredBtn.folder) {
                    String title =
                            (hoveredBtn.folderName != null && !hoveredBtn.folderName.isBlank())
                                    ? hoveredBtn.folderName
                                    : UiText.of("invbuttons.folder.default_name").getString();
                    int n = hoveredBtn.children == null ? 0 : hoveredBtn.children.size();
                    g.setTooltipForNextFrame(
                            font, Component.literal(title + " (" + n + ")"), mouseX, mouseY);
                } else if (hoveredBtn.command != null && !hoveredBtn.command.isBlank()) {
                    g.setTooltipForNextFrame(
                            font, Component.literal(hoveredBtn.command), mouseX, mouseY);
                }
            }
        }
    }

    static void drawButtonVisual(
            GuiGraphicsExtractor g,
            net.minecraft.client.gui.Font font,
            InvButtonData btn,
            int x,
            int y,
            boolean expanded) {
        int bgIdx = Math.clamp(btn.backgroundIndex, 0, InvButtonLayout.BACKGROUND_COUNT - 1);
        g.blit(
                RenderPipelines.GUI_TEXTURED,
                BUTTONS_TEXTURE,
                x,
                y,
                bgIdx * 18f,
                18f,
                18,
                18,
                90,
                36);

        if (btn.folder && btn.usesDefaultFolderIcon()) {
            Identifier tex =
                    expanded ? InvButtonData.FOLDER_OPEN_TEX : InvButtonData.FOLDER_CLOSED_TEX;
            g.blit(RenderPipelines.GUI_TEXTURED, tex, x + 1, y + 1, 0f, 0f, 16, 16, 16, 16);
        } else {
            Identifier customTex = btn.getCustomTexture();
            if (customTex != null) {
                g.blit(
                        RenderPipelines.GUI_TEXTURED,
                        customTex,
                        x + 1,
                        y + 1,
                        0f,
                        0f,
                        16,
                        16,
                        16,
                        16);
            } else {
                ItemStack stack = btn.getItemStack();
                if (!stack.isEmpty()) {
                    g.item(stack, x + 1, y + 1);
                } else {
                    g.centeredText(font, Component.literal("?"), x + 9, y + 5, 0xFFFFFFFF);
                }
            }
            if (btn.folder) {
                // Crisp corner badge when user chose a custom item/skull icon for a folder
                g.fill(x + 11, y + 11, x + 17, y + 17, 0xcc15171d);
                g.fill(x + 12, y + 13, x + 16, y + 15, expanded ? 0xff7cf5a4 : 0xfff5c648);
                if (!expanded) g.fill(x + 13, y + 12, x + 15, y + 16, 0xfff5c648);
            }
        }
        if (expanded) {
            drawBorder(
                    g, x, y, InvButtonLayout.BUTTON_SIZE, InvButtonLayout.BUTTON_SIZE, 0xFFFFD54F);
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

        if (expandedFolder != null
                && expandedFolder.folder
                && expandedFolder.children != null
                && !expandedFolder.children.isEmpty()) {
            var anchor =
                    InvButtonLayout.resolvePosition(
                            expandedFolder,
                            guiLeft,
                            guiTop,
                            imageWidth,
                            imageHeight,
                            isPlayerInventory);
            var layout =
                    InvButtonLayout.resolveFolderLayout(
                            expandedFolder,
                            anchor,
                            guiLeft,
                            guiTop,
                            imageWidth,
                            imageHeight,
                            screen.width,
                            screen.height);
            if (layout != null && layout.contains(mouseX, mouseY)) return true;
        }
        for (var btn : InvButtonsConfig.get().buttons) {
            InvButtonLayout.Pos pos =
                    InvButtonLayout.resolvePosition(
                            btn, guiLeft, guiTop, imageWidth, imageHeight, isPlayerInventory);
            if (InvButtonLayout.contains(pos, mouseX, mouseY)) return true;
        }
        return false;
    }

    public static boolean click(AbstractContainerScreen<?> screen, MouseButtonEvent e) {
        if (!shouldShow(screen)) return false;
        var buttons = InvButtonsConfig.get().buttons;
        if (buttons.isEmpty()) return false;

        ContainerAccess access = (ContainerAccess) screen;
        int guiLeft = access.lus$left();
        int guiTop = access.lus$top();
        int imageWidth = access.lus$imageWidth();
        int imageHeight = access.lus$imageHeight();
        boolean isPlayerInventory = screen instanceof InventoryScreen;

        // 1. Check clicks inside expanded folder tray first
        if (expandedFolder != null
                && expandedFolder.folder
                && expandedFolder.children != null
                && !expandedFolder.children.isEmpty()) {
            var anchor =
                    InvButtonLayout.resolvePosition(
                            expandedFolder,
                            guiLeft,
                            guiTop,
                            imageWidth,
                            imageHeight,
                            isPlayerInventory);
            var layout =
                    InvButtonLayout.resolveFolderLayout(
                            expandedFolder,
                            anchor,
                            guiLeft,
                            guiTop,
                            imageWidth,
                            imageHeight,
                            screen.width,
                            screen.height);
            if (layout != null && layout.contains(e.x(), e.y())) {
                if (e.button() == InputConstants.MOUSE_BUTTON_LEFT) {
                    for (int i = 0;
                            i < layout.childPositions().size()
                                    && i < expandedFolder.children.size();
                            i++) {
                        if (InvButtonLayout.contains(
                                layout.childPositions().get(i), e.x(), e.y())) {
                            dispatchCommand(expandedFolder.children.get(i));
                            if (InvButtonsConfig.get().closeFolderOnClick) {
                                expandedFolder = null;
                                expandedByHover = false;
                                hoverLeaveMs = 0L;
                            }
                            return true;
                        }
                    }
                }
                return true;
            }
        }

        if (e.button() != InputConstants.MOUSE_BUTTON_LEFT) {
            if (expandedFolder != null) {
                expandedFolder = null;
                expandedByHover = false;
                hoverLeaveMs = 0L;
            }
            return false;
        }

        // 2. Check top-level buttons (folders toggle expand/collapse; normal buttons run command)
        for (int i = buttons.size() - 1; i >= 0; i--) {
            var btn = buttons.get(i);
            InvButtonLayout.Pos pos =
                    InvButtonLayout.resolvePosition(
                            btn, guiLeft, guiTop, imageWidth, imageHeight, isPlayerInventory);
            if (!InvButtonLayout.contains(pos, e.x(), e.y())) continue;

            if (btn.folder) {
                if (expandedFolder == btn && !expandedByHover) {
                    expandedFolder = null;
                } else {
                    expandedFolder = btn;
                }
                expandedByHover = false;
                hoverLeaveMs = 0L;
                Minecraft.getInstance()
                        .getSoundManager()
                        .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
                return true;
            }
            expandedFolder = null;
            expandedByHover = false;
            hoverLeaveMs = 0L;
            dispatchCommand(btn);
            return true;
        }

        // Clicking outside collapses any open folder without consuming the container click
        if (expandedFolder != null) {
            expandedFolder = null;
            expandedByHover = false;
            hoverLeaveMs = 0L;
        }
        return false;
    }

    private static boolean bridgeContains(
            InvButtonLayout.Pos anchor, InvButtonLayout.FolderLayout layout, double mx, double my) {
        if (anchor == null || layout == null) return false;
        int ax1 = anchor.x(),
                ay1 = anchor.y(),
                ax2 = ax1 + InvButtonLayout.BUTTON_SIZE,
                ay2 = ay1 + InvButtonLayout.BUTTON_SIZE;
        int tx1 = layout.trayX(),
                ty1 = layout.trayY(),
                tx2 = tx1 + layout.trayW(),
                ty2 = ty1 + layout.trayH();
        int minX = Math.min(ax1, tx1), maxX = Math.max(ax2, tx2);
        int minY = Math.min(ay1, ty1), maxY = Math.max(ay2, ty2);
        return switch (layout.direction()) {
            case "RIGHT" ->
                    mx >= ax2 - 1
                            && mx <= tx1 + 1
                            && my >= Math.min(ay1, ty1)
                            && my <= Math.max(ay2, ty2);
            case "LEFT" ->
                    mx >= tx2 - 1
                            && mx <= ax1 + 1
                            && my >= Math.min(ay1, ty1)
                            && my <= Math.max(ay2, ty2);
            case "DOWN" ->
                    my >= ay2 - 1
                            && my <= ty1 + 1
                            && mx >= Math.min(ax1, tx1)
                            && mx <= Math.max(ax2, tx2);
            case "UP" ->
                    my >= ty2 - 1
                            && my <= ay1 + 1
                            && mx >= Math.min(ax1, tx1)
                            && mx <= Math.max(ax2, tx2);
            default -> mx >= minX && mx <= maxX && my >= minY && my <= maxY;
        };
    }

    private static void dispatchCommand(InvButtonData btn) {
        Minecraft mc = Minecraft.getInstance();
        String cmd = btn.command == null ? "" : btn.command.trim();
        if (cmd.startsWith("/")) cmd = cmd.substring(1).trim();
        if (!cmd.isEmpty() && mc.getConnection() != null) {
            mc.getConnection().sendCommand(cmd);
        }
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }

    private static void drawBorder(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y + 1, x + 1, y + h - 1, color);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }
}
