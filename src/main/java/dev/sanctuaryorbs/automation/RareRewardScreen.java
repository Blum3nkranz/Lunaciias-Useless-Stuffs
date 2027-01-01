package dev.sanctuaryorbs.automation;

import java.util.*;
import java.util.regex.Pattern;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.itemlist.ItemListFeature;
import dev.sanctuaryorbs.itemlist.MarketPriceService;
import dev.sanctuaryorbs.itemlist.MarketPrices;
import dev.sanctuaryorbs.itemlist.NeuData;
import dev.sanctuaryorbs.ui.FontSizing;
import dev.sanctuaryorbs.ui.UiText;
import dev.sanctuaryorbs.ui.UiTheme;

/**
 * Built-in Superpairs RARE catalog, observed server rewards, and manually added custom whitelist
 * entries.
 */
public final class RareRewardScreen extends Screen {
    private static final int PRICE_COLOR = 0xffffcc55;

    private record Row(String key, String rawName, UiTheme.FlatButton toggle, UiTheme.FlatButton remove) {}

    private final Screen parent;
    private EditBox search;
    private UiTheme.FlatButton addButton;
    private final List<Row> rows = new ArrayList<>();
    private final Map<String, List<String>> legacyKeys = new HashMap<>();
    private double scroll;
    private long lastPriceRevision = -1L;
    private NeuData lastData;

    public RareRewardScreen(Screen parent) {
        super(UiText.of("experiments.rare_list"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        UiTheme.apply();
        int addW = 76,
                boxW = Math.min(280, Math.max(120, width - addW - 22)),
                startX = Math.max(8, width / 2 - (boxW + 6 + addW) / 2);
        search =
                new UiTheme.RoundedEditBox(
                        font, startX, 28, boxW, 22, UiText.of("experiments.rare_input"));
        search.setMaxLength(120);
        search.setHint(UiText.of("experiments.rare_input"));
        addRenderableWidget(search);
        search.setResponder(s -> {
            scroll = 0;
            rebuild();
        });
        addButton = new UiTheme.FlatButton(UiText.of("experiments.rare_add"), this::addCustom);
        addButton.setRectangle(addW, 22, startX + boxW + 6, 28);
        addRenderableWidget(addButton);
        int btnW = Math.min(96, Math.max(64, (width - 32) / 3)),
                gap = 6,
                bx = Math.max(8, width / 2 - (btnW * 3 + gap * 2) / 2),
                by = height - 28;
        var selectAll =
                new UiTheme.FlatButton(
                        UiText.of("experiments.rare_select_all"), this::selectAllVisible);
        selectAll.setRectangle(btnW, 22, bx, by);
        addRenderableWidget(selectAll);
        var clearAll =
                new UiTheme.FlatButton(UiText.of("experiments.rare_clear_all"), this::clearAll);
        clearAll.setRectangle(btnW, 22, bx + btnW + gap, by);
        addRenderableWidget(clearAll);
        var done = new UiTheme.FlatButton(UiText.of("hud.editor.done"), this::onClose);
        done.setRectangle(btnW, 22, bx + (btnW + gap) * 2, by);
        addRenderableWidget(done);
        MarketPriceService.tick(true);
        rebuild();
    }

    void addCustom() {
        String raw = search.getValue().strip();
        String norm = SuperpairsHandler.normalizeRareKey(raw);
        if (norm.isEmpty()) return;
        String key = SuperpairsHandler.CUSTOM_PREFIX + norm;
        var c = OrbHudClient.config.experiments;
        c.rareCatalog.put(key, raw);
        if (!c.rareRewards.contains(key)) c.rareRewards.add(key);
        OrbHudClient.config.save();
        search.setValue("");
        scroll = 0;
        rebuild();
    }

    private void selectAllVisible() {
        var c = OrbHudClient.config.experiments;
        for (var row : rows) if (!c.rareRewards.contains(row.key)) c.rareRewards.add(row.key);
        OrbHudClient.config.save();
        rebuild();
    }

    private void clearAll() {
        OrbHudClient.config.experiments.rareRewards.clear();
        OrbHudClient.config.save();
        rebuild();
    }

    private boolean isSelected(ExperimentConfig c, String key) {
        if (c.rareRewards.contains(key)) return true;
        var aliases = legacyKeys.get(key);
        if (aliases != null)
            for (String alias : aliases) if (c.rareRewards.contains(alias)) return true;
        return false;
    }

    private void toggleKey(ExperimentConfig c, String key) {
        if (isSelected(c, key)) {
            c.rareRewards.remove(key);
            var aliases = legacyKeys.get(key);
            if (aliases != null) c.rareRewards.removeAll(aliases);
        } else {
            c.rareRewards.add(key);
        }
        OrbHudClient.config.save();
        rebuild();
    }

    private void rebuild() {
        for (var row : rows) {
            removeWidget(row.toggle);
            if (row.remove != null) removeWidget(row.remove);
        }
        rows.clear();
        legacyKeys.clear();
        if (addButton != null)
            addButton.active = !SuperpairsHandler.normalizeRareKey(search.getValue()).isEmpty();
        var c = OrbHudClient.config.experiments;
        var catalog = new LinkedHashMap<String, String>(SuperpairsHandler.BUILT_IN_RARE);
        var extra = new TreeMap<String, String>(c.rareCatalog);
        extra.putAll(AutoExperiments.rareRewards());
        for (var entry : extra.entrySet()) {
            String normKey =
                    SuperpairsHandler.CUSTOM_PREFIX
                            + SuperpairsHandler.normalizeRareKey(displayName(entry.getValue()));
            if (SuperpairsHandler.BUILT_IN_RARE.containsKey(normKey)) {
                legacyKeys.computeIfAbsent(normKey, k -> new ArrayList<>()).add(entry.getKey());
            } else {
                catalog.putIfAbsent(entry.getKey(), entry.getValue());
            }
        }
        for (String key : c.rareRewards) {
            if (key.startsWith(SuperpairsHandler.CUSTOM_PREFIX)) {
                String normKey =
                        SuperpairsHandler.CUSTOM_PREFIX
                                + SuperpairsHandler.normalizeRareKey(
                                        key.substring(SuperpairsHandler.CUSTOM_PREFIX.length()));
                if (SuperpairsHandler.BUILT_IN_RARE.containsKey(normKey)) {
                    legacyKeys.computeIfAbsent(normKey, k -> new ArrayList<>()).add(key);
                } else {
                    catalog.putIfAbsent(
                            key, key.substring(SuperpairsHandler.CUSTOM_PREFIX.length()));
                }
            } else if (!catalog.containsKey(key) && !extra.containsKey(key)) {
                catalog.put(key, key);
            }
        }
        String query = search.getValue().toLowerCase(Locale.ROOT);
        for (var entry : catalog.entrySet())
            if ((entry.getValue() + " " + entry.getKey())
                    .toLowerCase(Locale.ROOT)
                    .contains(query)) {
                String key = entry.getKey();
                boolean selected = isSelected(c, key);
                String label = (selected ? "✓ " : "☐ ") + displayName(entry.getValue());
                var toggle =
                        new UiTheme.FlatButton(Component.literal(label), () -> toggleKey(c, key));
                toggle.selected = selected;
                addRenderableWidget(toggle);
                UiTheme.FlatButton remove = null;
                if (key.startsWith(SuperpairsHandler.CUSTOM_PREFIX)
                        && !SuperpairsHandler.BUILT_IN_RARE.containsKey(key)) {
                    remove =
                            new UiTheme.FlatButton(
                                    Component.literal("×"),
                                    () -> {
                                        c.rareRewards.remove(key);
                                        c.rareCatalog.remove(key);
                                        OrbHudClient.config.save();
                                        rebuild();
                                    });
                    addRenderableWidget(remove);
                }
                rows.add(new Row(key, entry.getValue(), toggle, remove));
            }
        refreshPrices(true);
        layout();
    }

    private void refreshPrices(boolean force) {
        long rev = MarketPriceService.revision();
        NeuData data = ItemListFeature.data();
        if (!force && rev == lastPriceRevision && data == lastData) return;
        lastPriceRevision = rev;
        lastData = data;
        MarketPrices prices = MarketPriceService.snapshot();
        for (var row : rows) {
            var info = RareRewardPricing.resolve(row.key, row.rawName, prices, data);
            row.toggle.rightLabel = info.text();
            row.toggle.rightColor = info.priced() ? PRICE_COLOR : UiTheme.MUTED;
        }
    }

    private static final Pattern QTY_EDGE =
            Pattern.compile("(?i)^\\d+\\s*[x×]\\s+|\\s+[x×]\\s*\\d+$");

    static String displayName(String name) {
        return QTY_EDGE.matcher(name).replaceAll("").strip();
    }

    private void layout() {
        int h = FontSizing.height(26), available = Math.max(1, height - 98);
        scroll = Math.clamp(scroll, 0, Math.max(0, rows.size() * h - available));
        int rowW = Math.min(440, width - 16), rowX = Math.max(8, width / 2 - rowW / 2), delW = 24;
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            int y = 58 + i * h - (int) scroll;
            boolean visible = y >= 56 && y + h <= height - 36;
            if (row.remove != null) {
                row.toggle.setRectangle(rowW - delW - 4, h - 3, rowX, y);
                row.remove.setRectangle(delW, h - 3, rowX + rowW - delW, y);
                row.remove.visible = visible;
            } else row.toggle.setRectangle(rowW, h - 3, rowX, y);
            row.toggle.visible = visible;
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (search != null
                && search.isFocused()
                && (event.key() == InputConstants.KEY_RETURN
                        || event.key() == InputConstants.KEY_NUMPADENTER)
                && addButton != null
                && addButton.active) {
            addCustom();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        scroll -= vertical * 30;
        layout();
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float delta) {
        MarketPriceService.tick(true);
        refreshPrices(false);
        UiTheme.apply();
        g.fill(0, 0, width, height, UiTheme.BG);
        g.centeredText(font, getTitle(), width / 2, 10, UiTheme.TEXT);
        if (rows.isEmpty())
            g.centeredText(font, UiText.of("experiments.rare_empty"), width / 2, 65, UiTheme.MUTED);
        super.extractRenderState(g, x, y, delta);
    }

    @Override
    public void onClose() {
        OrbHudClient.config.save();
        minecraft.gui.setScreen(parent);
    }
}
