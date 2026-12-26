package dev.sanctuaryorbs.invbuttons;

import com.mojang.blaze3d.platform.InputConstants;
import dev.sanctuaryorbs.ui.NativeUi;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.ui.UiText;
import dev.sanctuaryorbs.ui.UiTheme;
import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Visual editor for positioning, styling, searching icons, configuring folders,
 * importing/exporting, and saving profiles.
 */
public final class InvButtonEditorScreen extends Screen {
    private static final Identifier INVENTORY_TEXTURE =
            Identifier.fromNamespaceAndPath("minecraft", "textures/gui/container/inventory.png");
    private static final Identifier BUTTONS_TEXTURE =
            OrbHudClient.id("textures/invbuttons/buttons.png");
    private static final Identifier INFO_ICON_TEXTURE =
            OrbHudClient.id("textures/invbuttons/icons/info.png");
    private static final Identifier TRASH_ICON_TEXTURE =
            OrbHudClient.id("textures/invbuttons/icons/delete_trashcan.png");

    private static final int INV_W = InvButtonLayout.STANDARD_INV_WIDTH;
    private static final int INV_H = InvButtonLayout.STANDARD_INV_HEIGHT;
    private static final int EDITOR_W = 156;
    private static final int EDITOR_H = 266;
    private static final int GRID_COLS = 7;
    private static final int GRID_CELL = 19;

    enum FilterMode {
        ALL(Items.COMPASS, "invbuttons.editor.filter.all"),
        ITEMS(Items.DIAMOND_SWORD, "invbuttons.editor.filter.items"),
        BLOCKS(Items.GRASS_BLOCK, "invbuttons.editor.filter.blocks"),
        SKULLS(Items.PLAYER_HEAD, "invbuttons.editor.filter.skulls"),
        MISC(Items.PAINTING, "invbuttons.editor.filter.misc");

        final ItemStack icon;
        final String key;

        FilterMode(Item item, String key) {
            this.icon = new ItemStack(item);
            this.key = key;
        }
    }

    interface IconResult {
        void render(GuiGraphicsExtractor g, int x, int y);

        String displayName();

        String configId();
    }

    private record ItemStackResult(ItemStack stack, String name, String id) implements IconResult {
        @Override
        public void render(GuiGraphicsExtractor g, int x, int y) {
            g.item(stack, x, y);
        }

        @Override
        public String displayName() {
            return name;
        }

        @Override
        public String configId() {
            return id;
        }
    }

    private record TextureResult(String name, Identifier textureId) implements IconResult {
        @Override
        public void render(GuiGraphicsExtractor g, int x, int y) {
            g.blit(RenderPipelines.GUI_TEXTURED, textureId, x, y, 0f, 0f, 16, 16, 16, 16);
        }

        @Override
        public String displayName() {
            return name;
        }

        @Override
        public String configId() {
            return textureId.toString();
        }
    }

    private record HypixelResult(HypixelSkullCatalog.HypixelItem item) implements IconResult {
        @Override
        public void render(GuiGraphicsExtractor g, int x, int y) {
            g.item(item.iconStack(), x, y);
        }

        @Override
        public String displayName() {
            return item.name();
        }

        @Override
        public String configId() {
            return item.configId();
        }
    }

    private final Screen parent;
    private FilterMode currentMode = FilterMode.ALL;
    private int guiLeft, guiTop, editorLeft, editorTop;
    private int dragOffsetX, dragOffsetY;
    private double pressX, pressY;
    private boolean isDragging, dragMoved, pressedSameButton, isEditorOpen, isSavePanelOpen;
    private boolean localGridSnap;
    private boolean suppressFieldResponder;

    private InvButtonData editingButton;
    private InvButtonData editingChild;
    private EditBox commandTextField, iconTextField, addSkullField, saveProfileField;
    private InvCommandSuggestor commandSuggestor;

    private final List<IconResult> searchedIcons = new ArrayList<>();
    private final Map<String, ItemStack> presetSkullCache = new HashMap<>();
    private int iconScroll;
    private String actionStatusText = "";
    private long actionStatusEndTime;
    private long lastCatalogRefreshCheck;

    public InvButtonEditorScreen(Screen parent) {
        super(UiText.of("invbuttons.editor.title"));
        this.parent = parent;
        this.localGridSnap = InvButtonsConfig.get().gridSnap;
    }

    private InvButtonData activeTarget() {
        return editingChild != null ? editingChild : editingButton;
    }

    private boolean editingFolderMeta() {
        return editingButton != null && editingButton.folder && editingChild == null;
    }

    private int iconSectionTop() {
        return editingFolderMeta() ? editorTop + 136 : editorTop + 96;
    }

    @Override
    protected void init() {
        UiTheme.apply();
        HypixelSkullCatalog.loadAsync();
        guiLeft = (width - INV_W) / 2;
        guiTop = Math.max(24, (height - INV_H) / 2 - 10);
        updateEditorCoordinates();

        commandTextField =
                new UiTheme.RoundedEditBox(
                        font,
                        editorLeft + 6,
                        editorTop + 34,
                        EDITOR_W - 12,
                        16,
                        UiText.of("invbuttons.editor.command"));
        commandTextField.setMaxLength(256);
        commandTextField.setHint(UiText.of("invbuttons.editor.command_hint"));
        commandTextField.setResponder(text -> {
            if (suppressFieldResponder) return;
            if (editingFolderMeta()) {
                editingButton.folderName = text;
                InvButtonsConfig.save();
                if (commandSuggestor != null) commandSuggestor.hide();
            } else if (activeTarget() != null) {
                activeTarget().command = text;
                InvButtonsConfig.save();
                if (commandSuggestor != null) commandSuggestor.refresh();
            }
        });
        addWidget(commandTextField);
        commandSuggestor = new InvCommandSuggestor(minecraft, commandTextField);

        iconTextField =
                new UiTheme.RoundedEditBox(
                        font,
                        editorLeft + 6,
                        iconSectionTop() + 11,
                        EDITOR_W - 12,
                        15,
                        UiText.of("invbuttons.editor.icon"));
        iconTextField.setMaxLength(120);
        iconTextField.setHint(UiText.of("invbuttons.editor.icon_hint"));
        iconTextField.setResponder(s -> {
            iconScroll = 0;
            search(s);
        });
        addWidget(iconTextField);

        addSkullField =
                new UiTheme.RoundedEditBox(
                        font,
                        editorLeft + 6,
                        iconSectionTop() + 109,
                        EDITOR_W - 26,
                        15,
                        UiText.of("invbuttons.editor.skull"));
        addSkullField.setMaxLength(256);
        addSkullField.setHint(UiText.of("invbuttons.editor.skull_hint"));
        addWidget(addSkullField);

        int saveW = 190, saveX = (width - saveW) / 2, saveY = (height - 84) / 2 + 28;
        saveProfileField =
                new UiTheme.RoundedEditBox(
                        font,
                        saveX + 10,
                        saveY,
                        saveW - 20,
                        18,
                        UiText.of("invbuttons.editor.profile_name"));
        saveProfileField.setMaxLength(48);
        saveProfileField.setHint(UiText.of("invbuttons.editor.profile_name"));
        addWidget(saveProfileField);

        syncEditorFields();
        syncWidgetVisibility();
        search(iconTextField.getValue());
    }

    private void updateEditorCoordinates() {
        int rightX = guiLeft + INV_W + 10;
        if (rightX + EDITOR_W <= width - 4) {
            editorLeft = rightX;
        } else {
            editorLeft = Math.max(4, guiLeft - EDITOR_W - 10);
        }
        editorTop = Math.clamp((height - EDITOR_H) / 2, 4, Math.max(4, height - EDITOR_H - 4));
        int iconTop = iconSectionTop();
        if (commandTextField != null) commandTextField.setPosition(editorLeft + 6, editorTop + 34);
        if (iconTextField != null) iconTextField.setPosition(editorLeft + 6, iconTop + 11);
        if (addSkullField != null) addSkullField.setPosition(editorLeft + 6, iconTop + 109);
    }

    private void syncEditorFields() {
        updateEditorCoordinates();
        if (commandTextField == null) return;
        suppressFieldResponder = true;
        try {
            if (editingFolderMeta()) {
                commandTextField.setHint(UiText.of("invbuttons.editor.folder_name_hint"));
                commandTextField.setValue(
                        editingButton.folderName == null ? "" : editingButton.folderName);
            } else if (activeTarget() != null) {
                commandTextField.setHint(UiText.of("invbuttons.editor.command_hint"));
                commandTextField.setValue(
                        activeTarget().command == null ? "/" : activeTarget().command);
            }
        } finally {
            suppressFieldResponder = false;
        }
        if (commandSuggestor != null) commandSuggestor.hide();
    }

    private void syncWidgetVisibility() {
        boolean ed = isEditorOpen && editingButton != null && !isSavePanelOpen;
        if (commandTextField != null) {
            commandTextField.visible = ed;
            commandTextField.active = ed;
        }
        if (iconTextField != null) {
            iconTextField.visible = ed;
            iconTextField.active = ed;
        }
        if (addSkullField != null) {
            addSkullField.visible = ed;
            addSkullField.active = ed;
        }
        if (saveProfileField != null) {
            saveProfileField.visible = isSavePanelOpen;
            saveProfileField.active = isSavePanelOpen;
        }
    }

    private void selectButton(InvButtonData btn, boolean openPanel) {
        this.editingButton = btn;
        this.editingChild = null;
        this.isEditorOpen = openPanel && btn != null;
        syncEditorFields();
        syncWidgetVisibility();
    }

    private void selectChild(InvButtonData child) {
        this.editingChild = child;
        syncEditorFields();
        syncWidgetVisibility();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        UiTheme.apply();
        long now = System.currentTimeMillis();
        if (isEditorOpen
                && currentMode == FilterMode.SKULLS
                && now - lastCatalogRefreshCheck > 1500) {
            lastCatalogRefreshCheck = now;
            if (!HypixelSkullCatalog.SKULL_ITEMS.isEmpty()
                    && searchedIcons.size() <= HypixelSkullCatalog.PRESET_SKULLS.size()) {
                search(iconTextField == null ? "" : iconTextField.getValue());
            }
        }

        g.fill(0, 0, width, height, 0xB8090B10);
        g.centeredText(font, getTitle(), width / 2, 7, UiTheme.TEXT);

        // Vanilla inventory texture preview
        g.blit(
                RenderPipelines.GUI_TEXTURED,
                INVENTORY_TEXTURE,
                guiLeft,
                guiTop,
                0f,
                0f,
                INV_W,
                INV_H,
                256,
                256);

        if (localGridSnap) {
            for (var slot : InvButtonLayout.INVENTORY_FIXED_SLOTS) {
                g.fill(
                        guiLeft + slot.x(),
                        guiTop + slot.y(),
                        guiLeft + slot.x() + 18,
                        guiTop + slot.y() + 18,
                        0x2855FFAA);
            }
        }

        // Draw buttons
        InvButtonData hoveredBtn = null;
        InvButtonLayout.Pos hoveredPos = null;
        InvButtonLayout.Pos editingFolderAnchor = null;
        for (var btn : InvButtonsConfig.get().buttons) {
            InvButtonLayout.Pos pos =
                    InvButtonLayout.resolvePosition(btn, guiLeft, guiTop, INV_W, INV_H, true);
            if (pos == null) continue;
            boolean expandedPreview = btn == editingButton && btn.folder;
            if (expandedPreview) editingFolderAnchor = pos;
            InvButtonsOverlay.drawButtonVisual(g, font, btn, pos.x(), pos.y(), expandedPreview);
            if (btn == editingButton) {
                drawBorder(g, pos.x() - 1, pos.y() - 1, 20, 20, 0xFFFFD54F);
            }
            if (InvButtonLayout.contains(pos, mouseX, mouseY)) {
                hoveredBtn = btn;
                hoveredPos = pos;
            }
        }
        if (hoveredBtn != null && hoveredPos != null && !isSavePanelOpen) {
            drawBorder(g, hoveredPos.x(), hoveredPos.y(), 18, 18, 0xFFFFFFFF);
        }

        // Live expanded folder preview on the inventory canvas
        if (editingButton != null
                && editingButton.folder
                && editingFolderAnchor != null
                && !editingButton.children.isEmpty()) {
            var layout =
                    InvButtonLayout.resolveFolderLayout(
                            editingButton,
                            editingFolderAnchor,
                            guiLeft,
                            guiTop,
                            INV_W,
                            INV_H,
                            width,
                            height);
            if (layout != null && !layout.childPositions().isEmpty()) {
                NativeUi.rounded(
                        g,
                        layout.trayX(),
                        layout.trayY(),
                        layout.trayW(),
                        layout.trayH(),
                        4,
                        0xd015171d,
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
                        i < layout.childPositions().size() && i < editingButton.children.size();
                        i++) {
                    var child = editingButton.children.get(i);
                    var cpos = layout.childPositions().get(i);
                    InvButtonsOverlay.drawButtonVisual(g, font, child, cpos.x(), cpos.y(), false);
                    if (child == editingChild) {
                        drawBorder(g, cpos.x() - 1, cpos.y() - 1, 20, 20, 0xFF6EE7B7);
                    }
                }
            }
        }

        // Bottom hints + action buttons
        int hintY = Math.min(height - 52, guiTop + INV_H + 10);
        g.centeredText(
                font,
                UiText.of("invbuttons.editor.hint_drag"),
                guiLeft + INV_W / 2,
                hintY,
                0xFFCCCCCC);
        g.centeredText(
                font,
                UiText.of("invbuttons.editor.hint_create"),
                guiLeft + INV_W / 2,
                hintY + 11,
                0xFF99AABB);
        renderBottomBar(g, mouseX, mouseY);

        if (now < actionStatusEndTime && !actionStatusText.isEmpty()) {
            g.centeredText(
                    font,
                    Component.literal(actionStatusText),
                    width / 2,
                    Math.max(18, guiTop - 14),
                    0xFF7CF5A4);
        }

        if (isEditorOpen && editingButton != null) {
            g.nextStratum();
            renderEditorPanel(g, mouseX, mouseY, delta);
        }
        if (isSavePanelOpen) {
            g.nextStratum();
            renderSaveProfilePanel(g, mouseX, mouseY, delta);
        }
    }

    private record BarAction(
            String id, int x, int y, int w, int h, String label, boolean selected) {}

    private List<BarAction> barActions() {
        int y = height - 26;
        int wSnap = 96, wSave = 84, wExport = 62, wImport = 62, wDone = 58;
        int gap = 6;
        int totalW = wSnap + wSave + wExport + wImport + wDone + gap * 4;
        int x = Math.max(4, (width - totalW) / 2);
        List<BarAction> list = new ArrayList<>();
        String snapLabel =
                UiText.of(
                                "invbuttons.editor.grid_snap",
                                UiText.of(localGridSnap ? "lus.on" : "lus.off").getString())
                        .getString();
        list.add(new BarAction("snap", x, y, wSnap, 18, snapLabel, localGridSnap));
        x += wSnap + gap;
        list.add(
                new BarAction(
                        "save",
                        x,
                        y,
                        wSave,
                        18,
                        UiText.of("invbuttons.editor.save_profile").getString(),
                        false));
        x += wSave + gap;
        list.add(
                new BarAction(
                        "export",
                        x,
                        y,
                        wExport,
                        18,
                        UiText.of("invbuttons.editor.export").getString(),
                        false));
        x += wExport + gap;
        list.add(
                new BarAction(
                        "import",
                        x,
                        y,
                        wImport,
                        18,
                        UiText.of("invbuttons.editor.import").getString(),
                        false));
        x += wImport + gap;
        list.add(
                new BarAction(
                        "done", x, y, wDone, 18, UiText.of("hud.editor.done").getString(), false));
        return list;
    }

    private void renderBottomBar(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        for (var act : barActions()) {
            boolean hover =
                    !isSavePanelOpen
                            && mouseX >= act.x
                            && mouseX <= act.x + act.w
                            && mouseY >= act.y
                            && mouseY <= act.y + act.h;
            int fill = act.selected ? 0xDD2A5A3E : (hover ? 0xDD323846 : 0xDD1E222B);
            int border = act.selected ? 0xFF6EE7B7 : (hover ? UiTheme.ACCENT : 0xFF4A5060);
            g.fill(act.x, act.y, act.x + act.w, act.y + act.h, fill);
            drawBorder(g, act.x, act.y, act.w, act.h, border);
            g.centeredText(
                    font,
                    font.plainSubstrByWidth(act.label, act.w - 6),
                    act.x + act.w / 2,
                    act.y + 5,
                    0xFFFFFFFF);
        }
    }

    private void renderEditorPanel(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        updateEditorCoordinates();
        var target = activeTarget();
        if (target == null) return;

        g.fill(editorLeft, editorTop, editorLeft + EDITOR_W, editorTop + EDITOR_H, 0xEE181B22);
        drawBorder(g, editorLeft, editorTop, EDITOR_W, EDITOR_H, UiTheme.BORDER);

        // Top mode header (Button/Folder toggle OR Back-to-Folder + child reorder)
        int topY = editorTop + 6;
        if (editingChild == null) {
            int chipW = (EDITOR_W - 16) / 2;
            drawToggleChip(
                    g,
                    editorLeft + 6,
                    topY,
                    chipW,
                    14,
                    UiText.of("invbuttons.editor.type_button").getString(),
                    !editingButton.folder,
                    mouseX,
                    mouseY);
            drawToggleChip(
                    g,
                    editorLeft + 10 + chipW,
                    topY,
                    chipW,
                    14,
                    UiText.of("invbuttons.editor.type_folder").getString(),
                    editingButton.folder,
                    mouseX,
                    mouseY);
        } else {
            int idx = editingButton.children.indexOf(editingChild);
            drawToggleChip(
                    g,
                    editorLeft + 6,
                    topY,
                    74,
                    14,
                    UiText.of("invbuttons.editor.back_folder").getString(),
                    false,
                    mouseX,
                    mouseY);
            drawToggleChip(g, editorLeft + 84, topY, 16, 14, "◀", idx > 0, mouseX, mouseY);
            drawToggleChip(
                    g,
                    editorLeft + 102,
                    topY,
                    16,
                    14,
                    "▶",
                    idx >= 0 && idx < editingButton.children.size() - 1,
                    mouseX,
                    mouseY);
            g.centeredText(
                    font,
                    (idx + 1) + "/" + editingButton.children.size(),
                    editorLeft + 136,
                    topY + 3,
                    UiTheme.MUTED);
        }

        // Command or Folder Name input
        g.text(
                font,
                UiText.of(
                        editingFolderMeta()
                                ? "invbuttons.editor.folder_name"
                                : "invbuttons.editor.command"),
                editorLeft + 6,
                editorTop + 23,
                UiTheme.TEXT,
                false);
        commandTextField.extractRenderState(g, mouseX, mouseY, delta);

        // Background selector + delete button
        g.text(
                font,
                UiText.of("invbuttons.editor.style"),
                editorLeft + 6,
                editorTop + 53,
                UiTheme.MUTED,
                false);
        int bgY = editorTop + 63;
        for (int i = 0; i < InvButtonLayout.BACKGROUND_COUNT; i++) {
            int bx = editorLeft + 6 + i * 21;
            g.blit(
                    RenderPipelines.GUI_TEXTURED,
                    BUTTONS_TEXTURE,
                    bx,
                    bgY,
                    i * 18f,
                    18f,
                    18,
                    18,
                    90,
                    36);
            if (target.backgroundIndex == i) drawBorder(g, bx - 1, bgY - 1, 20, 20, 0xFFFFD54F);
        }
        int delX = editorLeft + EDITOR_W - 22, delY = bgY;
        boolean hoverDel =
                mouseX >= delX && mouseX <= delX + 16 && mouseY >= delY && mouseY <= delY + 18;
        g.fill(delX, delY, delX + 16, delY + 18, hoverDel ? 0xAA882222 : 0x66441111);
        g.blit(
                RenderPipelines.GUI_TEXTURED,
                TRASH_ICON_TEXTURE,
                delX,
                delY + 1,
                0f,
                0f,
                16,
                16,
                16,
                16);
        if (hoverDel)
            g.setTooltipForNextFrame(font, UiText.of("invbuttons.editor.delete"), mouseX, mouseY);

        // Anchor toggles (for top-level) or folder controls
        if (editingChild == null) {
            int ancY = editorTop + 83;
            int ancW = (EDITOR_W - 16) / 2;
            drawToggleChip(
                    g,
                    editorLeft + 6,
                    ancY,
                    ancW,
                    13,
                    UiText.of("invbuttons.editor.anchor_right").getString(),
                    editingButton.anchorRight,
                    mouseX,
                    mouseY);
            drawToggleChip(
                    g,
                    editorLeft + 10 + ancW,
                    ancY,
                    ancW,
                    13,
                    UiText.of("invbuttons.editor.anchor_bottom").getString(),
                    editingButton.anchorBottom,
                    mouseX,
                    mouseY);
        }

        // Folder-specific controls: Expand Direction + Child Button Strip
        if (editingFolderMeta()) {
            int dirY = editorTop + 99;
            String dirLbl =
                    UiText.of(
                                    "invbuttons.editor.expand_dir",
                                    UiText.of(
                                                    "invbuttons.dir."
                                                            + editingButton.expandDirection
                                                                    .toLowerCase(Locale.ROOT))
                                            .getString())
                            .getString();
            drawToggleChip(
                    g, editorLeft + 6, dirY, EDITOR_W - 12, 13, dirLbl, false, mouseX, mouseY);

            int childY = editorTop + 115;
            int cx = editorLeft + 6;
            int maxShown = Math.min(editingButton.children.size(), 6);
            for (int i = 0; i < maxShown; i++) {
                var child = editingButton.children.get(i);
                InvButtonsOverlay.drawButtonVisual(g, font, child, cx, childY, false);
                if (mouseX >= cx && mouseX < cx + 18 && mouseY >= childY && mouseY < childY + 18) {
                    drawBorder(g, cx, childY, 18, 18, 0xFFFFFFFF);
                    String tip =
                            (child.command == null || child.command.isBlank())
                                    ? "#" + (i + 1)
                                    : child.command;
                    g.setTooltipForNextFrame(font, Component.literal(tip), mouseX, mouseY);
                }
                cx += 20;
            }
            // Add child '+' button
            if (cx + 18 <= editorLeft + EDITOR_W - 4) {
                boolean hoverAdd =
                        mouseX >= cx
                                && mouseX < cx + 18
                                && mouseY >= childY
                                && mouseY < childY + 18;
                g.fill(cx, childY, cx + 18, childY + 18, hoverAdd ? 0xAA2B5B46 : 0xAA1F2937);
                drawBorder(g, cx, childY, 18, 18, hoverAdd ? 0xFF6EE7B7 : UiTheme.BORDER);
                g.centeredText(font, "+", cx + 9, childY + 5, 0xFF7CF5A4);
                if (hoverAdd)
                    g.setTooltipForNextFrame(
                            font, UiText.of("invbuttons.editor.add_child"), mouseX, mouseY);
            }
        }

        // Shared Icon Picker section
        int iconTop = iconSectionTop();
        g.text(
                font,
                UiText.of("invbuttons.editor.icon"),
                editorLeft + 6,
                iconTop,
                UiTheme.MUTED,
                false);
        iconTextField.extractRenderState(g, mouseX, mouseY, delta);

        int tabY = iconTop + 29;
        FilterMode[] modes = FilterMode.values();
        int tabW = (EDITOR_W - 12 - (modes.length - 1) * 2) / modes.length;
        for (int i = 0; i < modes.length; i++) {
            int tx = editorLeft + 6 + i * (tabW + 2);
            boolean sel = currentMode == modes[i];
            boolean hov =
                    mouseX >= tx && mouseX <= tx + tabW && mouseY >= tabY && mouseY <= tabY + 18;
            g.fill(
                    tx,
                    tabY,
                    tx + tabW,
                    tabY + 18,
                    sel ? 0x884466AA : (hov ? 0x55333A4A : 0x44101218));
            if (sel) drawBorder(g, tx, tabY, tabW, 18, UiTheme.ACCENT);
            g.item(modes[i].icon, tx + (tabW - 16) / 2, tabY + 1);
            if (hov) g.setTooltipForNextFrame(font, UiText.of(modes[i].key), mouseX, mouseY);
        }

        int listX = editorLeft + 6, listY = iconTop + 50, listW = EDITOR_W - 12, listH = 44;
        renderIconList(g, listX, listY, listW, listH, mouseX, mouseY);

        g.text(
                font,
                UiText.of("invbuttons.editor.skull"),
                editorLeft + 6,
                iconTop + 98,
                UiTheme.MUTED,
                false);
        addSkullField.extractRenderState(g, mouseX, mouseY, delta);
        int infoX = editorLeft + EDITOR_W - 16, infoY = iconTop + 111;
        g.blit(
                RenderPipelines.GUI_TEXTURED,
                INFO_ICON_TEXTURE,
                infoX,
                infoY,
                0f,
                0f,
                10,
                10,
                10,
                10);
        if (mouseX >= infoX - 1
                && mouseX <= infoX + 11
                && mouseY >= infoY - 1
                && mouseY <= infoY + 11) {
            g.setTooltipForNextFrame(
                    font, UiText.of("invbuttons.editor.skull_info"), mouseX, mouseY);
        }

        if (!editingFolderMeta()) {
            g.nextStratum();
            commandSuggestor.render(g, mouseX, mouseY, width, height);
        }
    }

    private void drawToggleChip(
            GuiGraphicsExtractor g,
            int x,
            int y,
            int w,
            int h,
            String label,
            boolean on,
            int mouseX,
            int mouseY) {
        boolean hov = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
        g.fill(x, y, x + w, y + h, on ? 0xAA2B5B46 : (hov ? 0xAA333A48 : 0xAA222630));
        drawBorder(g, x, y, w, h, on ? 0xFF6EE7B7 : 0xFF4A5060);
        g.centeredText(
                font,
                font.plainSubstrByWidth(label, w - 4),
                x + w / 2,
                y + (h - 8) / 2,
                0xFFFFFFFF);
    }

    private void renderIconList(
            GuiGraphicsExtractor g,
            int listX,
            int listY,
            int listW,
            int listH,
            int mouseX,
            int mouseY) {
        g.fill(listX, listY, listX + listW, listY + listH, 0xAA0C0E14);
        drawBorder(g, listX, listY, listW, listH, 0xFF3A4050);

        int totalRows = (searchedIcons.size() + GRID_COLS - 1) / GRID_COLS;
        int maxScroll = Math.max(0, totalRows * GRID_CELL - listH + 4);
        iconScroll = Math.clamp(iconScroll, 0, maxScroll);

        g.enableScissor(listX + 1, listY + 1, listX + listW - 1, listY + listH - 1);
        IconResult hoveredIcon = null;
        for (int i = 0; i < searchedIcons.size(); i++) {
            int row = i / GRID_COLS, col = i % GRID_COLS;
            int ix = listX + 3 + col * GRID_CELL;
            int iy = listY + 3 + row * GRID_CELL - iconScroll;
            if (iy + 18 < listY || iy > listY + listH) continue;
            IconResult res = searchedIcons.get(i);
            boolean hov =
                    mouseX >= listX
                            && mouseX <= listX + listW
                            && mouseY >= listY
                            && mouseY <= listY + listH
                            && mouseX >= ix
                            && mouseX < ix + 18
                            && mouseY >= iy
                            && mouseY < iy + 18;
            if (hov) {
                g.fill(ix, iy, ix + 18, iy + 18, 0x55FFFFFF);
                hoveredIcon = res;
            }
            res.render(g, ix + 1, iy + 1);
        }
        g.disableScissor();

        if (hoveredIcon != null && !hoveredIcon.displayName().isBlank()) {
            g.setTooltipForNextFrame(
                    font, Component.literal(hoveredIcon.displayName()), mouseX, mouseY);
        }
    }

    private void renderSaveProfilePanel(
            GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        int w = 190, h = 84, x = (width - w) / 2, y = (height - h) / 2;
        g.fill(x, y, x + w, y + h, 0xF0151820);
        drawBorder(g, x, y, w, h, UiTheme.ACCENT);
        g.centeredText(
                font, UiText.of("invbuttons.editor.save_profile"), x + w / 2, y + 8, UiTheme.TEXT);
        saveProfileField.setPosition(x + 10, y + 26);
        saveProfileField.extractRenderState(g, mouseX, mouseY, delta);

        int btnW = 76, btnY = y + 54;
        drawToggleChip(
                g, x + 12, btnY, btnW, 18, UiText.of("ui.apply").getString(), true, mouseX, mouseY);
        drawToggleChip(
                g,
                x + w - 12 - btnW,
                btnY,
                btnW,
                18,
                UiText.of("ui.cancel").getString(),
                false,
                mouseX,
                mouseY);
    }

    private void search(String query) {
        searchedIcons.clear();
        String q = query == null ? "" : query.toLowerCase(Locale.ROOT).trim();

        if (currentMode == FilterMode.ALL || currentMode == FilterMode.SKULLS) {
            for (var entry : HypixelSkullCatalog.PRESET_SKULLS.entrySet()) {
                if (q.isEmpty() || entry.getKey().toLowerCase(Locale.ROOT).contains(q)) {
                    ItemStack stack =
                            presetSkullCache.computeIfAbsent(
                                    entry.getValue(), InvButtonData::getSkullStack);
                    searchedIcons.add(new ItemStackResult(stack, entry.getKey(), entry.getValue()));
                }
            }
            for (var item : HypixelSkullCatalog.SKULL_ITEMS) {
                if (q.isEmpty()
                        || item.name().toLowerCase(Locale.ROOT).contains(q)
                        || item.id().toLowerCase(Locale.ROOT).contains(q)) {
                    searchedIcons.add(new HypixelResult(item));
                }
            }
        }

        if (currentMode == FilterMode.ALL || currentMode == FilterMode.MISC) {
            for (var entry : InvButtonData.CUSTOM_TEXTURES.entrySet()) {
                if (q.isEmpty() || entry.getKey().toLowerCase(Locale.ROOT).contains(q)) {
                    searchedIcons.add(new TextureResult(entry.getKey(), entry.getValue()));
                }
            }
        }

        if (currentMode == FilterMode.ALL
                || currentMode == FilterMode.ITEMS
                || currentMode == FilterMode.BLOCKS) {
            for (Item item : BuiltInRegistries.ITEM) {
                boolean isBlock = item instanceof BlockItem;
                if (currentMode == FilterMode.BLOCKS && !isBlock) continue;
                if (currentMode == FilterMode.ITEMS && isBlock) continue;
                Identifier key = BuiltInRegistries.ITEM.getKey(item);
                ItemStack stack = new ItemStack(item);
                if (stack.isEmpty()) continue;
                String hoverName = stack.getHoverName().getString();
                if (q.isEmpty()
                        || key.toString().toLowerCase(Locale.ROOT).contains(q)
                        || hoverName.toLowerCase(Locale.ROOT).contains(q)) {
                    searchedIcons.add(new ItemStackResult(stack, hoverName, key.toString()));
                    if (!q.isEmpty() && searchedIcons.size() > 500) break;
                }
            }
        }

        if (!q.isEmpty()) {
            searchedIcons.sort(
                    Comparator.comparing((IconResult r) ->
                                    !r.displayName().toLowerCase(Locale.ROOT).startsWith(q))
                            .thenComparingInt(r -> r.displayName().length())
                            .thenComparing(IconResult::displayName, String.CASE_INSENSITIVE_ORDER));
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
        double mx = e.x(), my = e.y();
        int btn = e.button();

        if (isSavePanelOpen) {
            int w = 190, h = 84, x = (width - w) / 2, y = (height - h) / 2;
            int btnW = 76, btnY = y + 54;
            if (btn == InputConstants.MOUSE_BUTTON_LEFT) {
                if (mx >= x + 12 && mx <= x + 12 + btnW && my >= btnY && my <= btnY + 18) {
                    confirmSaveProfile();
                    return true;
                }
                if (mx >= x + w - 12 - btnW && mx <= x + w - 12 && my >= btnY && my <= btnY + 18) {
                    isSavePanelOpen = false;
                    syncWidgetVisibility();
                    return true;
                }
            }
            if (saveProfileField.isMouseOver(mx, my)) {
                setFocused(saveProfileField);
                return saveProfileField.mouseClicked(e, doubled);
            }
            if (mx < x || mx > x + w || my < y || my > y + h) {
                isSavePanelOpen = false;
                syncWidgetVisibility();
                return true;
            }
            return true;
        }

        if (isEditorOpen && editingButton != null) {
            if (!editingFolderMeta() && commandSuggestor.mouseClicked(mx, my, btn)) return true;

            if (mx >= editorLeft
                    && mx <= editorLeft + EDITOR_W
                    && my >= editorTop
                    && my <= editorTop + EDITOR_H) {
                if (commandTextField.isMouseOver(mx, my)) {
                    setFocused(commandTextField);
                    return commandTextField.mouseClicked(e, doubled);
                }
                if (iconTextField.isMouseOver(mx, my)) {
                    setFocused(iconTextField);
                    return iconTextField.mouseClicked(e, doubled);
                }
                if (addSkullField.isMouseOver(mx, my)) {
                    setFocused(addSkullField);
                    return addSkullField.mouseClicked(e, doubled);
                }
                setFocused(null);
                commandSuggestor.hide();

                if (btn == InputConstants.MOUSE_BUTTON_LEFT) {
                    int topY = editorTop + 6;
                    if (my >= topY && my <= topY + 14) {
                        if (editingChild == null) {
                            int chipW = (EDITOR_W - 16) / 2;
                            if (mx >= editorLeft + 6
                                    && mx <= editorLeft + 6 + chipW
                                    && editingButton.folder) {
                                editingButton.folder = false;
                                if (editingButton.usesDefaultFolderIcon()
                                        || InvButtonData.FOLDER_CLOSED_TEX
                                                .toString()
                                                .equals(editingButton.itemId)) {
                                    editingButton.itemId = "minecraft:compass";
                                    editingButton.invalidateCache();
                                }
                                InvButtonsConfig.save();
                                syncEditorFields();
                                return true;
                            }
                            if (mx >= editorLeft + 10 + chipW
                                    && mx <= editorLeft + 10 + chipW * 2
                                    && !editingButton.folder) {
                                editingButton.folder = true;
                                if (editingButton.itemId == null
                                        || editingButton.itemId.isEmpty()
                                        || "minecraft:compass".equals(editingButton.itemId)) {
                                    editingButton.itemId =
                                            InvButtonData.FOLDER_CLOSED_TEX.toString();
                                    editingButton.invalidateCache();
                                }
                                editingButton.normalize();
                                InvButtonsConfig.save();
                                syncEditorFields();
                                return true;
                            }
                        } else {
                            if (mx >= editorLeft + 6 && mx <= editorLeft + 80) {
                                selectChild(null);
                                return true;
                            }
                            int idx = editingButton.children.indexOf(editingChild);
                            if (mx >= editorLeft + 84 && mx <= editorLeft + 100 && idx > 0) {
                                Collections.swap(editingButton.children, idx, idx - 1);
                                InvButtonsConfig.save();
                                return true;
                            }
                            if (mx >= editorLeft + 102
                                    && mx <= editorLeft + 118
                                    && idx >= 0
                                    && idx < editingButton.children.size() - 1) {
                                Collections.swap(editingButton.children, idx, idx + 1);
                                InvButtonsConfig.save();
                                return true;
                            }
                        }
                    }

                    int bgY = editorTop + 63;
                    for (int i = 0; i < InvButtonLayout.BACKGROUND_COUNT; i++) {
                        int bx = editorLeft + 6 + i * 21;
                        if (mx >= bx && mx <= bx + 18 && my >= bgY && my <= bgY + 18) {
                            activeTarget().backgroundIndex = i;
                            InvButtonsConfig.save();
                            return true;
                        }
                    }
                    int delX = editorLeft + EDITOR_W - 22;
                    if (mx >= delX && mx <= delX + 16 && my >= bgY && my <= bgY + 18) {
                        deleteActiveTarget();
                        return true;
                    }

                    if (editingChild == null) {
                        int ancY = editorTop + 83, ancW = (EDITOR_W - 16) / 2;
                        if (my >= ancY && my <= ancY + 13) {
                            if (mx >= editorLeft + 6 && mx <= editorLeft + 6 + ancW) {
                                toggleAnchorRight();
                                return true;
                            }
                            if (mx >= editorLeft + 10 + ancW && mx <= editorLeft + 10 + ancW * 2) {
                                toggleAnchorBottom();
                                return true;
                            }
                        }
                    }

                    if (editingFolderMeta()) {
                        int dirY = editorTop + 99;
                        if (mx >= editorLeft + 6
                                && mx <= editorLeft + EDITOR_W - 6
                                && my >= dirY
                                && my <= dirY + 13) {
                            int idx =
                                    InvButtonData.EXPAND_DIRECTIONS.indexOf(
                                            editingButton.expandDirection);
                            editingButton.expandDirection =
                                    InvButtonData.EXPAND_DIRECTIONS.get(
                                            (idx + 1) % InvButtonData.EXPAND_DIRECTIONS.size());
                            InvButtonsConfig.save();
                            return true;
                        }
                        int childY = editorTop + 115;
                        if (my >= childY && my <= childY + 18) {
                            int cx = editorLeft + 6;
                            int maxShown = Math.min(editingButton.children.size(), 6);
                            for (int i = 0; i < maxShown; i++) {
                                if (mx >= cx && mx < cx + 18) {
                                    selectChild(editingButton.children.get(i));
                                    return true;
                                }
                                cx += 20;
                            }
                            if (cx + 18 <= editorLeft + EDITOR_W - 4 && mx >= cx && mx < cx + 18) {
                                var created = new InvButtonData(0, 0, "/", "minecraft:compass");
                                editingButton.children.add(created);
                                InvButtonsConfig.save();
                                selectChild(created);
                                return true;
                            }
                        }
                    }

                    int iconTop = iconSectionTop();
                    int tabY = iconTop + 29;
                    FilterMode[] modes = FilterMode.values();
                    int tabW = (EDITOR_W - 12 - (modes.length - 1) * 2) / modes.length;
                    for (int i = 0; i < modes.length; i++) {
                        int tx = editorLeft + 6 + i * (tabW + 2);
                        if (mx >= tx && mx <= tx + tabW && my >= tabY && my <= tabY + 18) {
                            currentMode = modes[i];
                            iconScroll = 0;
                            search(iconTextField.getValue());
                            return true;
                        }
                    }
                    int listX = editorLeft + 6,
                            listY = iconTop + 50,
                            listW = EDITOR_W - 12,
                            listH = 44;
                    if (mx >= listX && mx <= listX + listW && my >= listY && my <= listY + listH) {
                        handleListClick(mx - listX, my - listY);
                        return true;
                    }
                }
                return true;
            }
        }

        // Click a child directly inside the live expanded folder preview on the canvas
        if (editingButton != null && editingButton.folder && !editingButton.children.isEmpty()) {
            var anchor =
                    InvButtonLayout.resolvePosition(
                            editingButton, guiLeft, guiTop, INV_W, INV_H, true);
            var layout =
                    InvButtonLayout.resolveFolderLayout(
                            editingButton, anchor, guiLeft, guiTop, INV_W, INV_H, width, height);
            if (layout != null && layout.contains(mx, my)) {
                for (int i = 0;
                        i < layout.childPositions().size() && i < editingButton.children.size();
                        i++) {
                    if (InvButtonLayout.contains(layout.childPositions().get(i), mx, my)) {
                        isEditorOpen = true;
                        selectChild(editingButton.children.get(i));
                        return true;
                    }
                }
                return true;
            }
        }

        // Bottom bar actions
        if (btn == InputConstants.MOUSE_BUTTON_LEFT) {
            for (var act : barActions()) {
                if (mx >= act.x && mx <= act.x + act.w && my >= act.y && my <= act.y + act.h) {
                    handleBarAction(act.id);
                    return true;
                }
            }
        }

        // Hit existing top-level button
        var buttons = InvButtonsConfig.get().buttons;
        for (int i = buttons.size() - 1; i >= 0; i--) {
            var b = buttons.get(i);
            InvButtonLayout.Pos pos =
                    InvButtonLayout.resolvePosition(b, guiLeft, guiTop, INV_W, INV_H, true);
            if (!InvButtonLayout.contains(pos, mx, my)) continue;
            setFocused(null);
            commandSuggestor.hide();
            if (btn == InputConstants.MOUSE_BUTTON_RIGHT) {
                selectButton(b, true);
                return true;
            }
            if (btn == InputConstants.MOUSE_BUTTON_LEFT) {
                pressedSameButton = (b == editingButton && editingChild == null);
                selectButton(b, isEditorOpen);
                isDragging = true;
                dragMoved = false;
                pressX = mx;
                pressY = my;
                dragOffsetX = (int) mx - pos.x();
                dragOffsetY = (int) my - pos.y();
                return true;
            }
        }

        // Right-click empty space -> add new button
        if (btn == InputConstants.MOUSE_BUTTON_RIGHT && my < height - 32) {
            setFocused(null);
            int relX = (int) Math.round(mx - 9 - guiLeft);
            int relY = (int) Math.round(my - 9 - guiTop);
            InvButtonLayout.Pos snapped = InvButtonLayout.snapPosition(relX, relY, localGridSnap);
            if (!InvButtonLayout.isOverlapping(buttons, null, snapped.x(), snapped.y())) {
                InvButtonData created =
                        new InvButtonData(snapped.x(), snapped.y(), "/", "minecraft:compass");
                buttons.add(created);
                InvButtonsConfig.save();
                selectButton(created, true);
            } else {
                setStatus(UiText.of("invbuttons.editor.status.overlap").getString());
            }
            return true;
        }

        setFocused(null);
        commandSuggestor.hide();
        isEditorOpen = false;
        editingChild = null;
        syncWidgetVisibility();
        return super.mouseClicked(e, doubled);
    }

    private void handleBarAction(String id) {
        switch (id) {
            case "snap" -> {
                localGridSnap = !localGridSnap;
                InvButtonsConfig.get().gridSnap = localGridSnap;
                InvButtonsConfig.save();
            }
            case "save" -> {
                isSavePanelOpen = true;
                syncWidgetVisibility();
                if (saveProfileField != null) {
                    saveProfileField.setValue("");
                    setFocused(saveProfileField);
                }
            }
            case "export" -> handleExport();
            case "import" -> handleImport();
            case "done" -> onClose();
        }
    }

    private void confirmSaveProfile() {
        if (saveProfileField == null) return;
        String name = saveProfileField.getValue().trim();
        if (InvButtonsConfig.validProfileName(name)) {
            InvButtonsConfig.saveProfile(name);
            setStatus(UiText.of("invbuttons.editor.status.profile_saved", name).getString());
            isSavePanelOpen = false;
            syncWidgetVisibility();
        } else {
            setStatus(UiText.of("invbuttons.editor.status.invalid_profile").getString());
        }
    }

    private void handleListClick(double relX, double relY) {
        var target = activeTarget();
        if (target == null) return;
        int col = (int) ((relX - 3) / GRID_CELL);
        int row = (int) ((relY - 3 + iconScroll) / GRID_CELL);
        if (col < 0 || col >= GRID_COLS || row < 0) return;
        int idx = row * GRID_COLS + col;
        if (idx >= 0 && idx < searchedIcons.size()) {
            target.itemId = searchedIcons.get(idx).configId();
            target.invalidateCache();
            InvButtonsConfig.save();
        }
    }

    private void toggleAnchorRight() {
        if (editingButton == null) return;
        editingButton.x += editingButton.anchorRight ? INV_W : -INV_W;
        editingButton.anchorRight = !editingButton.anchorRight;
        InvButtonsConfig.save();
    }

    private void toggleAnchorBottom() {
        if (editingButton == null) return;
        editingButton.y += editingButton.anchorBottom ? INV_H : -INV_H;
        editingButton.anchorBottom = !editingButton.anchorBottom;
        InvButtonsConfig.save();
    }

    private void deleteActiveTarget() {
        if (editingChild != null && editingButton != null) {
            editingButton.children.remove(editingChild);
            InvButtonsConfig.save();
            selectChild(null);
            return;
        }
        if (editingButton == null) return;
        InvButtonsConfig.get().buttons.remove(editingButton);
        InvButtonsConfig.save();
        selectButton(null, false);
    }

    private void handleExport() {
        try {
            String encoded = InvButtonLayout.exportShareCode(InvButtonsConfig.get().buttons);
            if (minecraft != null && minecraft.keyboardHandler != null) {
                minecraft.keyboardHandler.setClipboard(encoded);
                setStatus(UiText.of("invbuttons.editor.status.exported").getString());
            }
        } catch (Exception e) {
            setStatus(UiText.of("invbuttons.editor.status.export_failed").getString());
        }
    }

    private void handleImport() {
        try {
            if (minecraft == null || minecraft.keyboardHandler == null) return;
            List<InvButtonData> imported =
                    InvButtonLayout.importButtons(minecraft.keyboardHandler.getClipboard());
            InvButtonsConfig.get().buttons = new ArrayList<>(imported);
            InvButtonsConfig.save();
            selectButton(null, false);
            setStatus(UiText.of("invbuttons.editor.status.imported", imported.size()).getString());
        } catch (Exception e) {
            setStatus(UiText.of("invbuttons.editor.status.import_failed").getString());
        }
    }

    private void setStatus(String text) {
        actionStatusText = text == null ? "" : text;
        actionStatusEndTime = System.currentTimeMillis() + 3000L;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (isDragging && editingButton != null && e.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            if (Math.hypot(e.x() - pressX, e.y() - pressY) > 2.5) dragMoved = true;
            int relX = (int) Math.round(e.x() - dragOffsetX - guiLeft);
            int relY = (int) Math.round(e.y() - dragOffsetY - guiTop);
            InvButtonLayout.Pos snapped = InvButtonLayout.snapPosition(relX, relY, localGridSnap);
            int candX = snapped.x() - (editingButton.anchorRight ? INV_W : 0);
            int candY = snapped.y() - (editingButton.anchorBottom ? INV_H : 0);
            if (!InvButtonLayout.isOverlapping(
                    InvButtonsConfig.get().buttons, editingButton, candX, candY)) {
                editingButton.x = candX;
                editingButton.y = candY;
                updateEditorCoordinates();
            }
            return true;
        }
        return super.mouseDragged(e, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        if (isDragging && e.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            isDragging = false;
            if (dragMoved) {
                InvButtonsConfig.save();
            } else if (pressedSameButton && editingButton != null) {
                isEditorOpen = !isEditorOpen;
                syncWidgetVisibility();
            }
            return true;
        }
        return super.mouseReleased(e);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        if (isEditorOpen && editingButton != null) {
            if (!editingFolderMeta() && commandSuggestor.mouseScrolled(mx, my, vertical))
                return true;
            int listX = editorLeft + 6,
                    listY = iconSectionTop() + 50,
                    listW = EDITOR_W - 12,
                    listH = 44;
            if (mx >= listX && mx <= listX + listW && my >= listY && my <= listY + listH) {
                iconScroll -= (int) Math.round(vertical * 19);
                return true;
            }
        }
        return super.mouseScrolled(mx, my, horizontal, vertical);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (isSavePanelOpen) {
            if (key == InputConstants.KEY_ESCAPE) {
                isSavePanelOpen = false;
                syncWidgetVisibility();
                return true;
            }
            if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
                confirmSaveProfile();
                return true;
            }
            if (saveProfileField.isFocused()) return saveProfileField.keyPressed(event);
            return super.keyPressed(event);
        }

        boolean typing =
                isEditorOpen
                        && ((commandTextField != null && commandTextField.isFocused())
                                || (iconTextField != null && iconTextField.isFocused())
                                || (addSkullField != null && addSkullField.isFocused()));

        if (isEditorOpen
                && !editingFolderMeta()
                && commandTextField.isFocused()
                && commandSuggestor.keyPressed(event)) {
            return true;
        }

        if (isEditorOpen
                && addSkullField.isFocused()
                && (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER)) {
            String raw = addSkullField.getValue().trim();
            var target = activeTarget();
            if (!raw.isEmpty() && target != null) {
                target.itemId = raw.startsWith("skull:") ? raw : "skull:" + raw;
                target.invalidateCache();
                InvButtonsConfig.save();
                addSkullField.setValue("");
            }
            return true;
        }

        if (!typing && key == InputConstants.KEY_S) {
            handleBarAction("snap");
            return true;
        }

        if (!typing
                && editingButton != null
                && (key == InputConstants.KEY_BACKSPACE || key == InputConstants.KEY_DELETE)) {
            deleteActiveTarget();
            return true;
        }

        if (key == InputConstants.KEY_ESCAPE) {
            if (editingChild != null) {
                selectChild(null);
                return true;
            }
            if (isEditorOpen) {
                isEditorOpen = false;
                syncWidgetVisibility();
                return true;
            }
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return super.charTyped(event);
    }

    @Override
    public void onClose() {
        InvButtonsConfig.save();
        if (minecraft != null) minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static void drawBorder(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y + 1, x + 1, y + h - 1, color);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }
}
