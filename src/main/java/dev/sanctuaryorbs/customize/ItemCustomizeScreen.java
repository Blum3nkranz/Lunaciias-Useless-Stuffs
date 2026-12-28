package dev.sanctuaryorbs.customize;

import com.mojang.blaze3d.platform.InputConstants;
import dev.sanctuaryorbs.ui.FontSizing;
import dev.sanctuaryorbs.core.ItemTooltipBridge;
import dev.sanctuaryorbs.hud.NotificationHud;
import dev.sanctuaryorbs.ui.NvgUi;
import dev.sanctuaryorbs.ui.UiText;
import dev.sanctuaryorbs.ui.UiTheme;
import dev.sanctuaryorbs.itemlist.ItemListFeature;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Full NEU-style visual customizer screen for LUS (Name / Gradient / Rainbow, Model / Skull /
 * Glint, Leather Dye presets / Hex / Rainbow, Share Codes, and Manage All list).
 */
public final class ItemCustomizeScreen extends Screen {
    private record ModelEntry(String id, String label, ItemStack stack) {}

    private record SavedRow(String key, boolean isUuid, ItemCustomizeConfig.Rule rule) {}

    private record GridHit(int x, int y, int w, int h, ModelEntry entry) {}

    private record BbRowHit(int x, int y, int w, int h, String path) {}

    private static final int MODEL_COLS = 7;
    private static final int MODEL_ROWS = 3;
    private static final int MODEL_PAGE_SIZE = MODEL_COLS * MODEL_ROWS;
    private static final int BB_VISIBLE_ROWS = 5;
    private static final String[] COLOR_CODES = {
        "0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "a", "b", "c", "d", "e", "f"
    };
    private static final int[] COLOR_RGB = {
        0xff000000, 0xff0000aa, 0xff00aa00, 0xff00aaaa,
        0xffaa0000, 0xffaa00aa, 0xffffaa00, 0xffaaaaaa,
        0xff555555, 0xff5555ff, 0xff55ff55, 0xff55ffff,
        0xffff5555, 0xffff55ff, 0xffffff55, 0xffffffff
    };
    private static final String[] FORMAT_CODES = {"&l", "&o", "&n", "&m", "&k", "&z", "&r"};
    private static final String[] QUICK_SYMBOLS = {"✪", "❤", "❁", "❈", "✦", "✯", "✎", "➊", "➎"};

    private final Screen parent;
    private boolean manageMode;
    private int tab = 0; // 0=Name, 1=Model & Glint, 2=BBModel, 3=Leather Dye
    private int panelX, panelY, panelW, panelH;
    private int leftW, rightX, rightW, bodyTop;
    private int previewX, previewY, previewSize;

    private ItemStack heldStack = ItemStack.EMPTY;
    private ItemCustomize.Target target;
    private EditBox nameBox;
    private EditBox modelSearchBox;
    private EditBox skullBox;
    private EditBox hexBox;
    private String lastNameDraft = "";
    private String lastModelQuery = "";
    private String statusText = "";
    private int statusColor = UiTheme.MUTED;
    private boolean confirmClearAll = false;

    private List<ModelEntry> allModels = List.of();
    private List<ModelEntry> filteredModels = List.of();
    private int modelPage = 0;
    private final List<GridHit> modelHits = new ArrayList<>();
    private final List<BbRowHit> bbHits = new ArrayList<>();
    private final java.util.Map<String, ItemStack> previewCache = new java.util.HashMap<>();
    private List<String> bbModels = List.of();
    private int bbScroll = 0;
    private List<SavedRow> savedRows = List.of();
    private int listScroll = 0;

    public ItemCustomizeScreen(Screen parent, boolean manageAll) {
        super(UiText.of("itemcustomize.title"));
        this.parent = parent;
        this.manageMode = manageAll;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        UiTheme.apply();
        if (minecraft != null && minecraft.player != null) {
            heldStack = minecraft.player.getMainHandItem();
            target = ItemCustomize.targetFor(heldStack);
        }
        if (target == null && !manageMode) {
            manageMode = true;
            statusText =
                    zh()
                            ? "未手持带 UUID/ID 的 SkyBlock 物品，已切换至管理列表"
                            : "No SkyBlock item held; showing saved list";
            statusColor = 0xffffcc55;
        }
        if (allModels.isEmpty()) buildModelCatalog();
        layout();
        refreshWidgets();
    }

    private boolean zh() {
        return dev.sanctuaryorbs.ui.UiText.isZh();
    }

    private void layout() {
        panelW = Math.min(620, width - 20);
        panelH = Math.min(390, height - 20);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;
        leftW = Math.min(196, Math.max(150, panelW / 3 - 10));
        rightX = panelX + 12 + leftW + 10;
        rightW = panelX + panelW - 12 - rightX;
        bodyTop = panelY + 34;
    }

    private void buildModelCatalog() {
        var list = new ArrayList<ModelEntry>();
        var seenIds = new java.util.HashSet<String>();
        var neuData = ItemListFeature.data();
        for (var e : ItemListFeature.stacks().entrySet()) {
            String id = e.getKey();
            var item = neuData != null ? neuData.items.get(id) : null;
            String label = item != null ? item.cleanName() : id;
            list.add(new ModelEntry(id, label, e.getValue()));
            seenIds.add(id);
        }
        var snap = dev.sanctuaryorbs.itemlist.HypixelItemModels.snapshot();
        if (snap != null && !snap.loadedModels().isEmpty()) {
            var modelIds = new ArrayList<net.minecraft.resources.Identifier>();
            for (var modelId : snap.loadedModels()) {
                if ("hypixel_skyblock".equals(modelId.getNamespace())
                        && modelId.getPath().startsWith("item/")) {
                    modelIds.add(modelId);
                }
            }
            modelIds.sort(
                    java.util.Comparator.comparing(net.minecraft.resources.Identifier::toString));
            for (var modelId : modelIds) {
                String key = modelId.toString();
                if (!seenIds.add(key)) continue;
                int slash = modelId.getPath().lastIndexOf('/');
                String label =
                        (slash >= 0 ? modelId.getPath().substring(slash + 1) : modelId.getPath())
                                .replace('_', ' ');
                var st = new ItemStack(net.minecraft.world.item.Items.STONE);
                st.set(net.minecraft.core.component.DataComponents.ITEM_MODEL, modelId);
                st.set(
                        net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                        net.minecraft.world.item.component.CustomData.of(
                                ItemCustomize.makeVisualProxyTag("")));
                list.add(new ModelEntry(key, label, st));
            }
        }
        for (var id : BuiltInRegistries.ITEM.keySet()) {
            var item = BuiltInRegistries.ITEM.getValue(id);
            if (item == net.minecraft.world.item.Items.AIR) continue;
            String key = id.toString();
            if (!seenIds.add(key)) continue;
            list.add(new ModelEntry(key, id.getPath().replace('_', ' '), new ItemStack(item)));
        }
        previewCache.clear();
        allModels = list;
        filterModels();
    }

    private void filterModels() {
        String q = lastModelQuery.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            filteredModels = allModels;
        } else {
            var out = new ArrayList<ModelEntry>();
            for (var m : allModels) {
                if (m.id.toLowerCase(Locale.ROOT).contains(q)
                        || m.label.toLowerCase(Locale.ROOT).contains(q)) {
                    out.add(m);
                    if (out.size() >= 420) break;
                }
            }
            filteredModels = out;
        }
        int maxPage = Math.max(0, (filteredModels.size() - 1) / MODEL_PAGE_SIZE);
        modelPage = Math.clamp(modelPage, 0, maxPage);
    }

    private void rebuildSavedRows() {
        var list = new ArrayList<SavedRow>();
        var cfg = ItemCustomize.config();
        for (Map.Entry<String, ItemCustomizeConfig.Rule> e : cfg.items.entrySet()) {
            list.add(new SavedRow(e.getKey(), true, e.getValue()));
        }
        for (Map.Entry<String, ItemCustomizeConfig.Rule> e : cfg.byItemId.entrySet()) {
            list.add(new SavedRow(e.getKey(), false, e.getValue()));
        }
        savedRows = list;
        int maxScroll = Math.max(0, savedRows.size() - visibleManageRows());
        listScroll = Math.clamp(listScroll, 0, maxScroll);
    }

    private int visibleManageRows() {
        return Math.max(3, (panelH - 86) / 28);
    }

    private ItemCustomizeConfig.Rule currentRuleOrEmpty() {
        var r = target == null ? null : ItemCustomize.ruleForTarget(target);
        return r != null ? r : new ItemCustomizeConfig.Rule();
    }

    private void refreshWidgets() {
        clearWidgets();
        nameBox = null;
        modelSearchBox = null;
        skullBox = null;
        hexBox = null;
        modelHits.clear();

        int btnH = 20;
        int headerBtnY = panelY + 8;
        var doneBtn =
                btn(
                        zh() ? "完成" : "Done",
                        () -> {
                            if (minecraft != null) minecraft.gui.setScreen(parent);
                        });
        doneBtn.setRectangle(52, btnH, panelX + panelW - 60, headerBtnY);
        addRenderableWidget(doneBtn);

        int count = ItemCustomize.config().totalRules();
        String modeLabel =
                manageMode
                        ? (zh() ? "编辑手持物品" : "Edit Held")
                        : (zh() ? "管理全部 (" + count + ")" : "Manage All (" + count + ")");
        var modeBtn =
                btn(
                        modeLabel,
                        () -> {
                            if (manageMode && target == null) {
                                setStatus(
                                        zh() ? "请先手持一件 SkyBlock 物品" : "Hold a SkyBlock item first",
                                        0xffff6666);
                                return;
                            }
                            manageMode = !manageMode;
                            confirmClearAll = false;
                            refreshWidgets();
                        });
        modeBtn.setRectangle(
                Math.max(82, font.width(modeLabel) + 14),
                btnH,
                doneBtn.getX() - 6 - Math.max(82, font.width(modeLabel) + 14),
                headerBtnY);
        addRenderableWidget(modeBtn);

        if (manageMode) {
            buildManageWidgets();
            return;
        }
        buildEditWidgets();
    }

    private void buildManageWidgets() {
        rebuildSavedRows();
        int rowTop = bodyTop + 26;
        int rowW = panelW - 24;
        int vis = visibleManageRows();
        for (int i = 0; i < vis; i++) {
            int idx = listScroll + i;
            if (idx >= savedRows.size()) break;
            SavedRow row = savedRows.get(idx);
            int y = rowTop + i * 28;
            var del =
                    btn(
                            zh() ? "删除" : "Delete",
                            () -> {
                                ItemCustomize.deleteKey(row.key, row.isUuid);
                                setStatus(zh() ? "已删除自定义规则" : "Deleted rule", 0xff55ff55);
                                refreshWidgets();
                            });
            del.setRectangle(48, 18, panelX + 12 + rowW - 52, y + 3);
            addRenderableWidget(del);
        }

        int footY = panelY + panelH - 28;
        var clearAll =
                btn(
                        confirmClearAll
                                ? (zh() ? "确认清空?" : "Confirm?")
                                : (zh() ? "清空全部" : "Clear All"),
                        () -> {
                            if (!confirmClearAll) {
                                confirmClearAll = true;
                                refreshWidgets();
                                return;
                            }
                            confirmClearAll = false;
                            ItemCustomize.clearAll();
                            setStatus(zh() ? "已清空全部自定义规则" : "Cleared all rules", 0xffffcc55);
                            refreshWidgets();
                        });
        clearAll.setRectangle(84, 20, panelX + panelW - 96, footY);
        addRenderableWidget(clearAll);

        if (savedRows.size() > vis) {
            var up =
                    btn(
                            "▲",
                            () -> {
                                listScroll = Math.max(0, listScroll - 1);
                                refreshWidgets();
                            });
            up.setRectangle(22, 20, panelX + 12, footY);
            addRenderableWidget(up);
            var dn =
                    btn(
                            "▼",
                            () -> {
                                listScroll = Math.min(savedRows.size() - vis, listScroll + 1);
                                refreshWidgets();
                            });
            dn.setRectangle(22, 20, panelX + 38, footY);
            addRenderableWidget(dn);
        }
    }

    private void buildEditWidgets() {
        var rule = currentRuleOrEmpty();
        int leftX = panelX + 12;
        int footY = panelY + panelH - 28;

        // Left action buttons
        int halfW = (leftW - 4) / 2;
        var exportBtn =
                btn(
                        zh() ? "导出分享码" : "Export",
                        () -> {
                            var cur = ItemCustomize.ruleForTarget(target);
                            if (cur == null || cur.isEmpty()) {
                                setStatus(zh() ? "暂无可导出内容" : "Nothing to export", 0xffffcc55);
                                return;
                            }
                            minecraft.keyboardHandler.setClipboard(
                                    ItemCustomizeConfig.exportRule(cur));
                            setStatus(
                                    zh() ? "已复制 LUS-IC1 分享码" : "Copied LUS-IC1 share code",
                                    0xff55ff55);
                            NotificationHud.showNamed(statusText, true);
                        });
        exportBtn.setRectangle(halfW, 18, leftX, footY - 22);
        addRenderableWidget(exportBtn);

        var importBtn =
                btn(
                        zh() ? "导入分享码" : "Import",
                        () -> {
                            try {
                                var imported =
                                        ItemCustomizeConfig.importRule(
                                                minecraft.keyboardHandler.getClipboard());
                                ItemCustomize.applyRule(target, imported);
                                lastNameDraft = imported.customName;
                                setStatus(zh() ? "已导入分享码" : "Imported share code", 0xff55ff55);
                                refreshWidgets();
                            } catch (IllegalArgumentException e) {
                                setStatus(
                                        (zh() ? "导入失败: " : "Import failed: ") + e.getMessage(),
                                        0xffff6666);
                            }
                        });
        importBtn.setRectangle(leftW - halfW - 4, 18, leftX + halfW + 4, footY - 22);
        addRenderableWidget(importBtn);

        var resetBtn =
                btn(
                        zh() ? "重置此物品" : "Reset Held Item",
                        () -> {
                            ItemCustomize.clearRule(target);
                            lastNameDraft = "";
                            setStatus(zh() ? "已重置此物品外观" : "Reset held item", 0xffffcc55);
                            refreshWidgets();
                        });
        resetBtn.setRectangle(leftW, 18, leftX, footY);
        addRenderableWidget(resetBtn);

        // Right tabs
        String[] tabLabels = {
            zh() ? "名称" : "Name",
            zh() ? "模型光效" : "Model/Glint",
            zh() ? "BB模型" : "BBModel",
            zh() ? "皮革染色" : "Dye"
        };
        int tabGap = 4;
        int tabW = (rightW - tabGap * (tabLabels.length - 1)) / tabLabels.length;
        for (int i = 0; i < tabLabels.length; i++) {
            final int ti = i;
            var tb =
                    btn(
                            tabLabels[i],
                            () -> {
                                tab = ti;
                                refreshWidgets();
                            });
            tb.selected = tab == i;
            int bx = rightX + i * (tabW + tabGap);
            int bw = i == tabLabels.length - 1 ? (rightX + rightW - bx) : tabW;
            tb.setRectangle(bw, 20, bx, bodyTop);
            addRenderableWidget(tb);
        }

        int y = bodyTop + 28;
        if (tab == 0) buildNameTab(y, rule);
        else if (tab == 1) buildModelTab(y, rule);
        else if (tab == 2) buildBbmodelTab(y, rule);
        else buildDyeTab(y, rule);
    }

    private void buildBbmodelTab(int y, ItemCustomizeConfig.Rule rule) {
        bbModels = BbmodelManager.listAvailable();
        int maxScroll = Math.max(0, bbModels.size() - BB_VISIBLE_ROWS);
        bbScroll = Math.clamp(bbScroll, 0, maxScroll);

        int gap = 4;
        int thirdW = (rightW - gap * 2) / 3;
        var folderBtn =
                btn(
                        zh() ? "打开目录" : "Folder",
                        () -> {
                            BbmodelManager.openModelsFolder();
                            setStatus(
                                    zh() ? "已打开 config/lus-models/" : "Opened config/lus-models/",
                                    0xff55ff55);
                        });
        folderBtn.setRectangle(thirdW, 18, rightX, y);
        addRenderableWidget(folderBtn);

        var reloadBtn =
                btn(
                        zh() ? "刷新" : "Reload",
                        () -> {
                            BbmodelManager.reload();
                            bbModels = BbmodelManager.listAvailable();
                            setStatus(
                                    zh()
                                            ? "已刷新: " + bbModels.size() + " 个模型"
                                            : "Reloaded: " + bbModels.size() + " models",
                                    0xff55ff55);
                            refreshWidgets();
                        });
        reloadBtn.setRectangle(thirdW, 18, rightX + thirdW + gap, y);
        addRenderableWidget(reloadBtn);

        var clearBtn =
                btn(
                        zh() ? "清除模型" : "Clear",
                        () -> {
                            ItemCustomize.updateRule(target, r -> r.bbmodel = "");
                            setStatus(zh() ? "已清除 BBModel" : "Cleared BBModel", 0xffffcc55);
                            refreshWidgets();
                        });
        clearBtn.setRectangle(rightW - (thirdW + gap) * 2, 18, rightX + (thirdW + gap) * 2, y);
        addRenderableWidget(clearBtn);

        int animY = y + 150;
        String animDisplay =
                rule.bbmodelAnim.isEmpty()
                        ? (zh() ? "动画: 自动" : "Anim: Auto")
                        : (rule.bbmodelAnim.equalsIgnoreCase("none")
                                ? (zh() ? "动画: 关闭" : "Anim: Off")
                                : (zh() ? "动画: " : "Anim: ") + rule.bbmodelAnim);
        var animBtn =
                btn(font.plainSubstrByWidth(animDisplay, rightW - 140), () -> cycleBbAnim(rule));
        animBtn.setRectangle(rightW - 122, 18, rightX, animY);
        addRenderableWidget(animBtn);

        var animSlow = btn("-", () -> adjustBbAnimSpeed(-0.2f));
        animSlow.setRectangle(22, 18, rightX + rightW - 48, animY);
        addRenderableWidget(animSlow);
        var animFast = btn("+", () -> adjustBbAnimSpeed(0.2f));
        animFast.setRectangle(22, 18, rightX + rightW - 22, animY);
        addRenderableWidget(animFast);

        int footY = y + 176;
        var scaleDown = btn("-", () -> adjustBbScale(-0.1f));
        scaleDown.setRectangle(22, 18, rightX + 66, footY);
        addRenderableWidget(scaleDown);
        var scaleUp = btn("+", () -> adjustBbScale(0.1f));
        scaleUp.setRectangle(22, 18, rightX + 92, footY);
        addRenderableWidget(scaleUp);

        var gui3dBtn =
                btn(
                        "GUI 3D: " + (rule.bbmodelGui3d ? "ON" : "OFF"),
                        () -> {
                            ItemCustomize.updateRule(target, r -> r.bbmodelGui3d = !r.bbmodelGui3d);
                            refreshWidgets();
                        });
        gui3dBtn.selected = rule.bbmodelGui3d;
        gui3dBtn.setRectangle(96, 18, rightX + rightW - 96, footY);
        addRenderableWidget(gui3dBtn);
    }

    private void cycleBbAnim(ItemCustomizeConfig.Rule rule) {
        var options = new ArrayList<String>();
        options.add(""); // auto
        options.add("none");
        if (!rule.bbmodel.isBlank()) {
            options.addAll(BbmodelManager.listAnimations(rule.bbmodel));
        }
        int idx = 0;
        for (int i = 0; i < options.size(); i++) {
            if (options.get(i).equalsIgnoreCase(rule.bbmodelAnim)) {
                idx = i;
                break;
            }
        }
        String next = options.get((idx + 1) % options.size());
        ItemCustomize.updateRule(target, r -> r.bbmodelAnim = next);
        refreshWidgets();
    }

    private void adjustBbAnimSpeed(float delta) {
        ItemCustomize.updateRule(
                target,
                r ->
                        r.bbmodelAnimSpeed =
                                Math.clamp(
                                        Math.round((r.bbmodelAnimSpeed + delta) * 10f) / 10f,
                                        0.1f,
                                        3.0f));
        refreshWidgets();
    }

    private void adjustBbScale(float delta) {
        ItemCustomize.updateRule(
                target,
                r ->
                        r.bbmodelScale =
                                Math.clamp(
                                        Math.round((r.bbmodelScale + delta) * 10f) / 10f,
                                        0.2f,
                                        3.0f));
        refreshWidgets();
    }

    private void buildNameTab(int y, ItemCustomizeConfig.Rule rule) {
        lastNameDraft = rule.customName;
        nameBox =
                new UiTheme.RoundedEditBox(
                        font, rightX, y + 12, rightW, 20, Component.literal("Name"));
        nameBox.setMaxLength(512);
        nameBox.setValue(rule.customName);
        nameBox.setHint(
                Component.literal(
                        zh() ? "支持 &a、&#ff88cc、<渐变>、&z 彩虹" : "&a, &#ff88cc, <#a:#b>text</>, &z"));
        nameBox.setResponder(s -> {
            lastNameDraft = s;
            ItemCustomize.updateRule(target, r -> r.customName = s);
        });
        addRenderableWidget(nameBox);

        int cy = y + 38;
        // 16 color swatches in 2 rows of 8
        int chipW = (rightW - 7 * 3) / 8;
        for (int i = 0; i < 16; i++) {
            final String code = "&" + COLOR_CODES[i];
            int row = i / 8, col = i % 8;
            var cb = btn(COLOR_CODES[i], () -> insertNameToken(code));
            cb.swatch = COLOR_RGB[i];
            cb.setRectangle(chipW, 18, rightX + col * (chipW + 3), cy + row * 21);
            addRenderableWidget(cb);
        }

        // Format codes row
        int fy = cy + 48;
        int fw = (rightW - (FORMAT_CODES.length) * 3) / (FORMAT_CODES.length + 1);
        for (int i = 0; i < FORMAT_CODES.length; i++) {
            final String tok = FORMAT_CODES[i];
            String label = tok.equals("&z") ? (zh() ? "彩虹" : "Rbw") : tok;
            var fb = btn(label, () -> insertNameToken(tok));
            fb.setRectangle(fw, 18, rightX + i * (fw + 3), fy);
            addRenderableWidget(fb);
        }
        var gradBtn = btn(zh() ? "渐变" : "Grad", () -> insertNameToken("<#FF66CC:#66CCFF>Text</>"));
        gradBtn.setRectangle(
                rightW - FORMAT_CODES.length * (fw + 3),
                18,
                rightX + FORMAT_CODES.length * (fw + 3),
                fy);
        addRenderableWidget(gradBtn);

        // Quick symbol row
        int sy = fy + 24;
        int sw = (rightW - (QUICK_SYMBOLS.length - 1) * 3) / QUICK_SYMBOLS.length;
        for (int i = 0; i < QUICK_SYMBOLS.length; i++) {
            final String sym = QUICK_SYMBOLS[i];
            var sb = btn(sym, () -> insertNameToken(sym));
            sb.setRectangle(sw, 18, rightX + i * (sw + 3), sy);
            addRenderableWidget(sb);
        }

        // Toggles
        int ty = sy + 26;
        int halfW = (rightW - 6) / 2;
        var starsBtn =
                btn(
                        (zh() ? "保留原星级: " : "Keep Stars: ") + (rule.keepStars ? "ON" : "OFF"),
                        () -> {
                            ItemCustomize.updateRule(target, r -> r.keepStars = !r.keepStars);
                            refreshWidgets();
                        });
        starsBtn.selected = rule.keepStars;
        starsBtn.setRectangle(halfW, 20, rightX, ty);
        addRenderableWidget(starsBtn);

        var rbwBtn =
                btn(
                        (zh() ? "整行动态彩虹: " : "Rainbow Name: ")
                                + (rule.animatedRainbowName ? "ON" : "OFF"),
                        () -> {
                            ItemCustomize.updateRule(
                                    target, r -> r.animatedRainbowName = !r.animatedRainbowName);
                            refreshWidgets();
                        });
        rbwBtn.selected = rule.animatedRainbowName;
        rbwBtn.setRectangle(rightW - halfW - 6, 20, rightX + halfW + 6, ty);
        addRenderableWidget(rbwBtn);

        // Speed row + Clear name
        int spdY = ty + 26;
        var slowBtn = btn("-", () -> adjustRainbowSpeed(-0.2f));
        slowBtn.setRectangle(22, 18, rightX + 108, spdY);
        addRenderableWidget(slowBtn);
        var fastBtn = btn("+", () -> adjustRainbowSpeed(0.2f));
        fastBtn.setRectangle(22, 18, rightX + 134, spdY);
        addRenderableWidget(fastBtn);

        var clearNameBtn =
                btn(
                        zh() ? "清除名称" : "Clear Name",
                        () -> {
                            lastNameDraft = "";
                            ItemCustomize.updateRule(
                                    target,
                                    r -> {
                                        r.customName = "";
                                        r.animatedRainbowName = false;
                                    });
                            refreshWidgets();
                        });
        clearNameBtn.setRectangle(84, 18, rightX + rightW - 84, spdY);
        addRenderableWidget(clearNameBtn);
    }

    private void buildModelTab(int y, ItemCustomizeConfig.Rule rule) {
        String glintLabel =
                switch (rule.glint) {
                    case DEFAULT -> zh() ? "附魔光效: 默认" : "Glint: Default";
                    case FORCE_ON -> zh() ? "附魔光效: 强制开启" : "Glint: Force ON";
                    case FORCE_OFF -> zh() ? "附魔光效: 强制关闭" : "Glint: Force OFF";
                };
        var glintBtn =
                btn(
                        glintLabel,
                        () -> {
                            ItemCustomize.updateRule(target, r -> r.glint = r.glint.next());
                            refreshWidgets();
                        });
        glintBtn.selected = rule.glint != ItemCustomizeConfig.GlintMode.DEFAULT;
        glintBtn.setRectangle(rightW - 86, 20, rightX, y);
        addRenderableWidget(glintBtn);

        var clearModelBtn =
                btn(
                        zh() ? "清除模型" : "Clear Model",
                        () -> {
                            ItemCustomize.updateRule(target, r -> r.customItem = "");
                            setStatus(zh() ? "已清除模型替换" : "Cleared model override", 0xffffcc55);
                            refreshWidgets();
                        });
        clearModelBtn.setRectangle(82, 20, rightX + rightW - 82, y);
        addRenderableWidget(clearModelBtn);

        modelSearchBox =
                new UiTheme.RoundedEditBox(
                        font, rightX, y + 26, rightW - 56, 18, Component.literal("Model Search"));
        modelSearchBox.setValue(lastModelQuery);
        modelSearchBox.setHint(
                Component.literal(
                        zh()
                                ? "搜索 SkyBlock / 原版物品 ID 或名称..."
                                : "Search SkyBlock / vanilla item..."));
        modelSearchBox.setResponder(q -> {
            lastModelQuery = q;
            modelPage = 0;
            filterModels();
        });
        addRenderableWidget(modelSearchBox);

        var prev = btn("<", () -> modelPage = Math.max(0, modelPage - 1));
        prev.setRectangle(24, 18, rightX + rightW - 52, y + 26);
        addRenderableWidget(prev);
        var next =
                btn(
                        ">",
                        () -> {
                            int max = Math.max(0, (filteredModels.size() - 1) / MODEL_PAGE_SIZE);
                            modelPage = Math.min(max, modelPage + 1);
                        });
        next.setRectangle(24, 18, rightX + rightW - 24, y + 26);
        addRenderableWidget(next);

        // Skull input at bottom of model tab
        int skullY = y + 144;
        skullBox =
                new UiTheme.RoundedEditBox(
                        font, rightX, skullY + 12, rightW - 104, 18, Component.literal("Skull"));
        skullBox.setMaxLength(4096);
        skullBox.setValue(rule.customSkullTexture);
        skullBox.setHint(
                Component.literal(
                        zh() ? "玩家名 / 64位纹理哈希 / Base64" : "Player / 64-hex hash / Base64"));
        addRenderableWidget(skullBox);

        var applySkull =
                btn(
                        zh() ? "应用" : "Apply",
                        () -> {
                            String raw = skullBox == null ? "" : skullBox.getValue().trim();
                            if (raw.isEmpty()) {
                                ItemCustomize.updateRule(target, r -> r.customSkullTexture = "");
                                refreshWidgets();
                                return;
                            }
                            boolean valid =
                                    !ItemCustomizeFormat.normalizeSkullBase64(raw).isEmpty()
                                            || !ItemCustomizeFormat.extractPlayerName(raw)
                                                    .isEmpty();
                            if (!valid) {
                                setStatus(zh() ? "无效头颅值" : "Invalid skull value", 0xffff6666);
                                return;
                            }
                            ItemCustomize.updateRule(
                                    target,
                                    r -> {
                                        r.customSkullTexture = raw;
                                        r.customItem = "";
                                        r.bbmodel = "";
                                    });
                            setStatus(zh() ? "已应用头颅外观" : "Applied custom skull", 0xff55ff55);
                            refreshWidgets();
                        });
        applySkull.setRectangle(48, 18, rightX + rightW - 100, skullY + 12);
        addRenderableWidget(applySkull);

        var clearSkull =
                btn(
                        zh() ? "清除" : "Clear",
                        () -> {
                            ItemCustomize.updateRule(target, r -> r.customSkullTexture = "");
                            setStatus(zh() ? "已清除头颅外观" : "Cleared custom skull", 0xffffcc55);
                            refreshWidgets();
                        });
        clearSkull.setRectangle(48, 18, rightX + rightW - 48, skullY + 12);
        addRenderableWidget(clearSkull);
    }

    private void buildDyeTab(int y, ItemCustomizeConfig.Rule rule) {
        String modeLabel =
                switch (rule.dyeMode) {
                    case DEFAULT -> zh() ? "染色模式: 默认" : "Dye Mode: Default";
                    case SOLID -> zh() ? "染色模式: 纯色" : "Dye Mode: Solid";
                    case RAINBOW -> zh() ? "染色模式: 动态彩虹" : "Dye Mode: Rainbow";
                };
        var modeBtn =
                btn(
                        modeLabel,
                        () -> {
                            ItemCustomize.updateRule(target, r -> r.dyeMode = r.dyeMode.next());
                            refreshWidgets();
                        });
        modeBtn.selected = rule.dyeMode != ItemCustomizeConfig.DyeMode.DEFAULT;
        modeBtn.setRectangle(rightW, 20, rightX, y);
        addRenderableWidget(modeBtn);

        hexBox =
                new UiTheme.RoundedEditBox(
                        font, rightX, y + 28, rightW - 86, 18, Component.literal("Hex"));
        hexBox.setMaxLength(10);
        hexBox.setValue(ItemCustomizeFormat.formatHexRgb(rule.dyeColor));
        hexBox.setHint(Component.literal("#RRGGBB"));
        addRenderableWidget(hexBox);

        var applyHex =
                btn(
                        zh() ? "应用颜色" : "Apply",
                        () -> {
                            int rgb =
                                    ItemCustomizeFormat.parseHexRgb(
                                            hexBox == null ? "" : hexBox.getValue());
                            if (rgb < 0) {
                                setStatus(
                                        zh() ? "请输入有效 #RRGGBB 色值" : "Enter a valid #RRGGBB hex",
                                        0xffff6666);
                                return;
                            }
                            ItemCustomize.updateRule(
                                    target,
                                    r -> {
                                        r.dyeMode = ItemCustomizeConfig.DyeMode.SOLID;
                                        r.dyeColor = rgb;
                                    });
                            setStatus(
                                    zh()
                                            ? "已应用染色 " + ItemCustomizeFormat.formatHexRgb(rgb)
                                            : "Applied " + ItemCustomizeFormat.formatHexRgb(rgb),
                                    0xff55ff55);
                            refreshWidgets();
                        });
        applyHex.setRectangle(62, 18, rightX + rightW - 62, y + 28);
        addRenderableWidget(applyHex);

        // 14 SkyBlock dye presets (2 cols x 7 rows)
        int py = y + 54;
        int colW = (rightW - 6) / 2;
        for (int i = 0; i < ItemCustomizeFormat.DYE_PRESETS.size(); i++) {
            var p = ItemCustomizeFormat.DYE_PRESETS.get(i);
            int row = i / 2, col = i % 2;
            var pb =
                    btn(
                            zh() ? p.zh() : p.en(),
                            () -> {
                                ItemCustomize.updateRule(
                                        target,
                                        r -> {
                                            r.dyeMode = ItemCustomizeConfig.DyeMode.SOLID;
                                            r.dyeColor = p.rgb();
                                        });
                                setStatus(
                                        (zh() ? "已套用染料: " : "Applied dye: ")
                                                + (zh() ? p.zh() : p.en()),
                                        0xff55ff55);
                                refreshWidgets();
                            });
            pb.swatch = 0xff000000 | p.rgb();
            pb.selected =
                    rule.dyeMode == ItemCustomizeConfig.DyeMode.SOLID && rule.dyeColor == p.rgb();
            pb.setRectangle(colW, 18, rightX + col * (colW + 6), py + row * 21);
            addRenderableWidget(pb);
        }

        int spdY = py + 7 * 21 + 6;
        var slowBtn = btn("-", () -> adjustRainbowSpeed(-0.2f));
        slowBtn.setRectangle(22, 18, rightX + 108, spdY);
        addRenderableWidget(slowBtn);
        var fastBtn = btn("+", () -> adjustRainbowSpeed(0.2f));
        fastBtn.setRectangle(22, 18, rightX + 134, spdY);
        addRenderableWidget(fastBtn);
    }

    private void insertNameToken(String tok) {
        if (nameBox == null) return;
        String cur = nameBox.getValue();
        int pos = Math.clamp(nameBox.getCursorPosition(), 0, cur.length());
        String next = cur.substring(0, pos) + tok + cur.substring(pos);
        nameBox.setValue(next);
        nameBox.setCursorPosition(pos + tok.length());
        setFocused(nameBox);
    }

    private void adjustRainbowSpeed(float delta) {
        ItemCustomize.updateRule(
                target,
                r ->
                        r.rainbowSpeed =
                                Math.clamp(
                                        Math.round((r.rainbowSpeed + delta) * 10f) / 10f,
                                        0.2f,
                                        3.0f));
        refreshWidgets();
    }

    private void setStatus(String text, int color) {
        statusText = text;
        statusColor = color;
    }

    private UiTheme.FlatButton btn(String label, Runnable action) {
        return new UiTheme.FlatButton(Component.literal(label), action);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        UiTheme.apply();
        g.fill(0, 0, width, height, 0x7a000000);
        NvgUi.rounded(g, panelX, panelY, panelW, panelH, UiTheme.rounding + 2, UiTheme.BG);
        UiTheme.border(g, panelX, panelY, panelW, panelH, UiTheme.BORDER);
        g.text(
                font,
                Component.literal(zh() ? "Selene 物品外观自定义" : "Selene Item Customizer"),
                panelX + 12,
                panelY + 13,
                UiTheme.TEXT,
                true);

        if (manageMode) {
            renderManage(g);
        } else {
            renderEdit(g, mx, my);
        }

        if (!statusText.isEmpty()) {
            int maxW = panelW - 140;
            g.text(
                    font,
                    font.plainSubstrByWidth(statusText, Math.max(40, maxW)),
                    panelX + 12,
                    panelY + panelH - 12,
                    statusColor,
                    false);
        }
        super.extractRenderState(g, mx, my, delta);
    }

    private void renderManage(GuiGraphicsExtractor g) {
        g.text(
                font,
                Component.literal((zh() ? "已保存规则: " : "Saved rules: ") + savedRows.size()),
                panelX + 12,
                bodyTop + 6,
                UiTheme.MUTED,
                false);
        int rowTop = bodyTop + 26;
        int rowW = panelW - 24;
        int vis = visibleManageRows();
        if (savedRows.isEmpty()) {
            g.centeredText(
                    font,
                    Component.literal(zh() ? "暂无已自定义的物品" : "No customized items yet"),
                    panelX + panelW / 2,
                    rowTop + 40,
                    UiTheme.MUTED);
            return;
        }
        for (int i = 0; i < vis; i++) {
            int idx = listScroll + i;
            if (idx >= savedRows.size()) break;
            SavedRow row = savedRows.get(idx);
            int y = rowTop + i * 28;
            NvgUi.rounded(g, panelX + 12, y, rowW, 24, 3, UiTheme.CARD);
            UiTheme.border(g, panelX + 12, y, rowW, 24, UiTheme.BORDER);
            String title =
                    row.rule.customName.isBlank()
                            ? (row.rule.lastOriginalName.isBlank()
                                    ? row.key
                                    : row.rule.lastOriginalName)
                            : row.rule.customName;
            Component renderedTitle =
                    ItemCustomizeFormat.toComponent(
                            ItemCustomizeFormat.parse(
                                    title,
                                    row.rule.animatedRainbowName,
                                    System.currentTimeMillis(),
                                    row.rule.rainbowSpeed));
            g.text(font, renderedTitle, panelX + 18, y + 4, UiTheme.TEXT, false);
            String tags = summaryTags(row.rule);
            String idText =
                    (row.isUuid ? "UUID " : "ID ")
                            + (row.key.length() > 12 ? row.key.substring(0, 12) : row.key)
                            + (tags.isEmpty() ? "" : " · " + tags);
            g.text(font, idText, panelX + 18, y + 14, UiTheme.MUTED, false);
        }
    }

    private String summaryTags(ItemCustomizeConfig.Rule r) {
        var list = new ArrayList<String>();
        if (!r.customItem.isBlank()) list.add(zh() ? "模型" : "Model");
        if (!r.bbmodel.isBlank()) list.add(zh() ? "BB模型" : "BBModel");
        if (!r.customSkullTexture.isBlank()) list.add(zh() ? "头颅" : "Skull");
        if (r.glint != ItemCustomizeConfig.GlintMode.DEFAULT) list.add(zh() ? "光效" : "Glint");
        if (r.dyeMode != ItemCustomizeConfig.DyeMode.DEFAULT) list.add(zh() ? "染色" : "Dye");
        if (r.animatedRainbowName) list.add(zh() ? "彩虹" : "Rainbow");
        return String.join("/", list);
    }

    private void renderEdit(GuiGraphicsExtractor g, int mx, int my) {
        int leftX = panelX + 12;
        int leftH = panelH - 86;
        NvgUi.rounded(g, leftX, bodyTop, leftW, leftH, 4, UiTheme.SIDE);
        UiTheme.border(g, leftX, bodyTop, leftW, leftH, UiTheme.BORDER);

        // Large live item preview box
        previewSize = 72;
        previewX = leftX + (leftW - previewSize) / 2;
        previewY = bodyTop + 14;
        NvgUi.rounded(g, previewX, previewY, previewSize, previewSize, 5, UiTheme.CARD);
        UiTheme.border(g, previewX, previewY, previewSize, previewSize, UiTheme.ACCENT);

        if (!heldStack.isEmpty()) {
            float sc = 3.5f;
            float drawX = previewX + (previewSize - 16f * sc) / 2f;
            float drawY = previewY + (previewSize - 16f * sc) / 2f;
            g.pose().pushMatrix();
            g.pose().translate(drawX, drawY);
            g.pose().scale(sc, sc);
            g.item(heldStack, 0, 0);
            g.pose().popMatrix();

            // Live formatted name
            Component display = heldStack.getStyledHoverName();
            int ny = previewY + previewSize + 12;
            g.centeredText(font, display, leftX + leftW / 2, ny, UiTheme.TEXT);

            String idBadge =
                    target.isUuid()
                            ? "UUID: "
                                    + (target.key().length() > 8
                                            ? target.key().substring(0, 8) + "…"
                                            : target.key())
                            : "ID: " + target.key();
            g.centeredText(
                    font, Component.literal(idBadge), leftX + leftW / 2, ny + 14, UiTheme.MUTED);

            String orig = zh() ? "原名: " : "Orig: ";
            g.centeredText(
                    font,
                    Component.literal(
                            font.plainSubstrByWidth(orig + target.originalName(), leftW - 12)),
                    leftX + leftW / 2,
                    ny + 26,
                    UiTheme.MUTED);

            if (mx >= previewX
                    && mx <= previewX + previewSize
                    && my >= previewY
                    && my <= previewY + previewSize) {
                ItemTooltipBridge.queue(g, heldStack, mx, my);
            }
        }

        // Right tab body labels & custom grid
        int y = bodyTop + 28;
        var rule = currentRuleOrEmpty();
        if (tab == 0) {
            g.text(
                    font,
                    zh() ? "自定义名称（实时生效）" : "Custom Name (live)",
                    rightX,
                    y + 1,
                    UiTheme.MUTED,
                    false);
            int spdY = y + 38 + 48 + 24 + 26 + 26;
            g.text(
                    font,
                    (zh() ? "彩虹速度: " : "Rainbow: ")
                            + String.format(Locale.ROOT, "%.1fx", rule.rainbowSpeed),
                    rightX,
                    spdY + 5,
                    UiTheme.MUTED,
                    false);
        } else if (tab == 1) {
            renderModelGrid(g, y + 50, mx, my, rule);
            int skullY = y + 144;
            g.text(
                    font,
                    zh() ? "自定义头颅纹理（玩家名 / 哈希 / Base64）" : "Custom Skull (player / hash / Base64)",
                    rightX,
                    skullY + 1,
                    UiTheme.MUTED,
                    false);
        } else if (tab == 2) {
            renderBbmodelList(g, y + 24, mx, my, rule);
            int animY = y + 150;
            String spdText =
                    (zh() ? "速率 " : "Spd ")
                            + String.format(Locale.ROOT, "%.1fx", rule.bbmodelAnimSpeed);
            g.text(font, spdText, rightX + rightW - 116, animY + 5, UiTheme.MUTED, false);
            int footY = y + 176;
            g.text(
                    font,
                    (zh() ? "缩放: " : "Scale: ")
                            + String.format(Locale.ROOT, "%.1fx", rule.bbmodelScale),
                    rightX,
                    footY + 5,
                    UiTheme.MUTED,
                    false);
        } else {
            int swatchX = rightX + rightW - 82;
            int swatchY = y + 28;
            NvgUi.rounded(g, swatchX, swatchY, 18, 18, 3, 0xff000000 | rule.dyeColor);
            UiTheme.border(g, swatchX, swatchY, 18, 18, UiTheme.BORDER);
            int spdY = y + 54 + 7 * 21 + 6;
            g.text(
                    font,
                    (zh() ? "彩虹速度: " : "Rainbow: ")
                            + String.format(Locale.ROOT, "%.1fx", rule.rainbowSpeed),
                    rightX,
                    spdY + 5,
                    UiTheme.MUTED,
                    false);
        }
    }

    private void renderBbmodelList(
            GuiGraphicsExtractor g, int listTop, int mx, int my, ItemCustomizeConfig.Rule rule) {
        bbHits.clear();
        if (bbModels.isEmpty()) {
            NvgUi.rounded(g, rightX, listTop, rightW, 118, 4, UiTheme.CARD);
            UiTheme.border(g, rightX, listTop, rightW, 118, UiTheme.BORDER);
            g.centeredText(
                    font,
                    Component.literal(zh() ? "未找到 .bbmodel 文件" : "No .bbmodel files found"),
                    rightX + rightW / 2,
                    listTop + 40,
                    UiTheme.TEXT);
            g.centeredText(
                    font,
                    Component.literal(
                            zh()
                                    ? "放入 config/lus-models/ 后点击刷新"
                                    : "Drop files into config/lus-models/ and Reload"),
                    rightX + rightW / 2,
                    listTop + 58,
                    UiTheme.MUTED);
            return;
        }
        int rowH = 21;
        int rowGap = 3;
        for (int i = 0; i < BB_VISIBLE_ROWS; i++) {
            int idx = bbScroll + i;
            if (idx >= bbModels.size()) break;
            String path = bbModels.get(idx);
            int y = listTop + i * (rowH + rowGap);
            boolean sel = path.equals(rule.bbmodel);
            boolean hov = mx >= rightX && mx <= rightX + rightW && my >= y && my <= y + rowH;
            int bg =
                    sel
                            ? UiTheme.mix(UiTheme.CARD, UiTheme.ACCENT, 0.35f)
                            : (hov ? UiTheme.mix(UiTheme.CARD, UiTheme.TEXT, 0.12f) : UiTheme.CARD);
            NvgUi.rounded(g, rightX, y, rightW, rowH, 3, bg);
            UiTheme.border(g, rightX, y, rightW, rowH, sel ? UiTheme.ACCENT : UiTheme.BORDER);
            g.text(
                    font,
                    font.plainSubstrByWidth(path, rightW - 12),
                    rightX + 6,
                    y + 6,
                    sel ? UiTheme.ACCENT : UiTheme.TEXT,
                    false);
            bbHits.add(new BbRowHit(rightX, y, rightW, rowH, path));
        }
        String info =
                (bbScroll + 1)
                        + "-"
                        + Math.min(bbModels.size(), bbScroll + BB_VISIBLE_ROWS)
                        + " / "
                        + bbModels.size()
                        + (rule.bbmodel.isEmpty() ? "" : "  · " + rule.bbmodel);
        g.text(
                font,
                font.plainSubstrByWidth(info, rightW),
                rightX,
                listTop + BB_VISIBLE_ROWS * (rowH + rowGap) + 2,
                UiTheme.MUTED,
                false);
    }

    private void renderModelGrid(
            GuiGraphicsExtractor g, int gridTop, int mx, int my, ItemCustomizeConfig.Rule rule) {
        modelHits.clear();
        int cellW = (rightW - (MODEL_COLS - 1) * 4) / MODEL_COLS;
        int cellH = 26;
        int start = modelPage * MODEL_PAGE_SIZE;
        ModelEntry hovered = null;
        for (int i = 0; i < MODEL_PAGE_SIZE; i++) {
            int idx = start + i;
            if (idx >= filteredModels.size()) break;
            var entry = filteredModels.get(idx);
            int row = i / MODEL_COLS, col = i % MODEL_COLS;
            int x = rightX + col * (cellW + 4);
            int y = gridTop + row * (cellH + 3);
            boolean sel = entry.id.equals(rule.customItem);
            boolean hov = mx >= x && mx <= x + cellW && my >= y && my <= y + cellH;
            int bg =
                    sel
                            ? UiTheme.mix(UiTheme.CARD, UiTheme.ACCENT, 0.35f)
                            : (hov ? UiTheme.mix(UiTheme.CARD, UiTheme.TEXT, 0.12f) : UiTheme.CARD);
            NvgUi.rounded(g, x, y, cellW, cellH, 3, bg);
            UiTheme.border(g, x, y, cellW, cellH, sel ? UiTheme.ACCENT : UiTheme.BORDER);
            ItemStack previewStack =
                    entry.id.indexOf(':') >= 0
                            ? entry.stack
                            : previewCache.computeIfAbsent(
                                    entry.id, k -> ItemCustomize.cleanPreviewStack(entry.stack, k));
            g.item(previewStack, x + (cellW - 16) / 2, y + 5);
            modelHits.add(new GridHit(x, y, cellW, cellH, entry));
            if (hov) hovered = entry;
        }
        int maxPage = Math.max(1, (filteredModels.size() + MODEL_PAGE_SIZE - 1) / MODEL_PAGE_SIZE);
        String pageInfo =
                (modelPage + 1)
                        + "/"
                        + maxPage
                        + "  "
                        + (rule.customItem.isEmpty()
                                ? ""
                                : (zh() ? "当前: " : "Current: ") + rule.customItem);
        g.text(
                font,
                font.plainSubstrByWidth(pageInfo, rightW),
                rightX,
                gridTop + MODEL_ROWS * (cellH + 3) + 1,
                UiTheme.MUTED,
                false);
        if (hovered != null) {
            g.setTooltipForNextFrame(
                    font,
                    List.of(
                            Component.literal(hovered.label),
                            Component.literal(hovered.id)
                                    .withStyle(net.minecraft.ChatFormatting.GRAY)),
                    java.util.Optional.empty(),
                    mx,
                    my);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (!manageMode && tab == 1 && e.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            for (var hit : modelHits) {
                if (e.x() >= hit.x
                        && e.x() <= hit.x + hit.w
                        && e.y() >= hit.y
                        && e.y() <= hit.y + hit.h) {
                    ItemCustomize.updateRule(
                            target,
                            r -> {
                                r.customItem = hit.entry.id;
                                r.customSkullTexture = "";
                                r.bbmodel = "";
                            });
                    setStatus((zh() ? "已更换模型: " : "Set model: ") + hit.entry.id, 0xff55ff55);
                    refreshWidgets();
                    return true;
                }
            }
        }
        if (!manageMode && tab == 2 && e.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            for (var hit : bbHits) {
                if (e.x() >= hit.x
                        && e.x() <= hit.x + hit.w
                        && e.y() >= hit.y
                        && e.y() <= hit.y + hit.h) {
                    ItemCustomize.updateRule(
                            target,
                            r -> {
                                r.bbmodel = hit.path;
                                r.customItem = "";
                                r.customSkullTexture = "";
                            });
                    setStatus((zh() ? "已绑定 BBModel: " : "Bound BBModel: ") + hit.path, 0xff55ff55);
                    refreshWidgets();
                    return true;
                }
            }
        }
        return super.mouseClicked(e, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (manageMode) {
            int max = Math.max(0, savedRows.size() - visibleManageRows());
            listScroll = Math.clamp(listScroll - (int) Math.signum(sy), 0, max);
            refreshWidgets();
            return true;
        }
        if (tab == 1) {
            int max = Math.max(0, (filteredModels.size() - 1) / MODEL_PAGE_SIZE);
            modelPage = Math.clamp(modelPage - (int) Math.signum(sy), 0, max);
            return true;
        }
        if (tab == 2) {
            int max = Math.max(0, bbModels.size() - BB_VISIBLE_ROWS);
            bbScroll = Math.clamp(bbScroll - (int) Math.signum(sy), 0, max);
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }
}
