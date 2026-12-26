package dev.sanctuaryorbs.storage;

import dev.sanctuaryorbs.itemlist.ItemIdentity;
import dev.sanctuaryorbs.itemlist.ItemListOverlay;
import dev.sanctuaryorbs.itemlist.NeuSearchIndex;
import java.util.IdentityHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.adventure.AdventureFeatures;
import dev.sanctuaryorbs.hud.HudComponent;
import dev.sanctuaryorbs.hud.InventoryHudRenderer;
import dev.sanctuaryorbs.ui.FontSizing;
import dev.sanctuaryorbs.ui.NativeUi;
import dev.sanctuaryorbs.ui.UiText;
import dev.sanctuaryorbs.ui.UiTheme;

/**
 * Shared container/HUD search. In StorageOverlay, keeps the standalone InventorySearch box (Item
 * List is hidden in Storage). In normal containers when Item List is active, hides the duplicate
 * standalone box and delegates slot highlighting to ItemListOverlay's Search Mode query.
 */
public final class InventorySearch {
    private static String query = "", calculation = "";
    private static InventoryQuery compiled = InventoryQuery.compile("", true);
    private static boolean caseMode = true, loreMode = true;
    private static EditBox field;
    private static Screen owner;
    private static int placementWidth, placementHeight, placementHash;

    private record Match(
            net.minecraft.network.chat.Component name, ItemLore lore, boolean matched) {}

    static long matchBuilds;
    private static String language = "";
    private static long fontRevision = -1;
    private static String lastDelegatedQuery = "";
    private static InventoryQuery delegatedFallback = InventoryQuery.compile("", true);

    public static void itemsChanged() {}

    private static final IdentityHashMap<ItemStack, Match> cache = new IdentityHashMap<>();

    public static void reset() {
        field = null;
        owner = null;
        placementWidth = -1;
        cache.clear();
    }

    public static String query() {
        return query;
    }

    public static void setQuery(String value) {
        query = value;
        recompile();
    }

    private static void recompile() {
        var c = OrbHudClient.config.inventorySearch;
        caseMode = c.ignoreCase;
        loreMode = c.lore;
        compiled = InventoryQuery.compile(query, caseMode);
        calculation = InventoryQuery.calculate(query);
        cache.clear();
    }

    /**
     * True when the current container uses Item List's embedded search bar instead of
     * InventorySearch's box.
     */
    public static boolean delegatedToItemList() {
        var mc = Minecraft.getInstance();
        return mc != null && ItemListOverlay.ownsSearchBar(mc.gui.screen());
    }

    public static boolean matches(ItemStack item) {
        if (item == null || item.isEmpty()) return false;
        if (delegatedToItemList()) {
            if (!ItemListOverlay.searchHighlightActive()) return false;
            String q = ItemListOverlay.query();
            if (!q.equals(lastDelegatedQuery)) {
                lastDelegatedQuery = q;
                delegatedFallback =
                        (q.indexOf('(') >= 0 || q.indexOf('"') >= 0)
                                ? InventoryQuery.compile(q, true)
                                : null;
                cache.clear();
            }
            var name = item.getHoverName();
            var lore = item.getOrDefault(DataComponents.LORE, ItemLore.EMPTY);
            var entry = cache.get(item);
            if (entry != null && entry.name.equals(name) && entry.lore.equals(lore))
                return entry.matched;
            var loreText = new StringBuilder();
            for (var line : lore.lines()) {
                if (!loreText.isEmpty()) loreText.append(' ');
                loreText.append(line.getString());
            }
            boolean found =
                    NeuSearchIndex.matchesItem(
                            name.getString(), loreText.toString(), ItemIdentity.neuId(item), q);
            if (!found && delegatedFallback != null && delegatedFallback.error.isEmpty()) {
                found =
                        delegatedFallback.matches(
                                AdventureFeatures.clean(name.getString() + "\n" + loreText));
            }
            if (cache.size() > 2048) cache.clear();
            var snapshot =
                    lore.lines().isEmpty()
                            ? ItemLore.EMPTY
                            : new ItemLore(
                                    lore.lines().stream()
                                            .map(line ->
                                                    (net.minecraft.network.chat.Component)
                                                            line.copy())
                                            .toList());
            cache.put(item, new Match(name.copy(), snapshot, found));
            matchBuilds++;
            return found;
        }

        if (OrbHudClient.config == null
                || !OrbHudClient.config.inventorySearch.enabled
                || query.isBlank()) return false;
        if (!lastDelegatedQuery.isEmpty()) {
            lastDelegatedQuery = "";
            cache.clear();
        }
        var c = OrbHudClient.config.inventorySearch;
        if (caseMode != c.ignoreCase || loreMode != c.lore) recompile();
        String currentLanguage = Minecraft.getInstance().options.languageCode;
        if (!currentLanguage.equals(language) || fontRevision != FontSizing.revision()) {
            language = currentLanguage;
            fontRevision = FontSizing.revision();
            cache.clear();
        }
        var name = item.getHoverName();
        var lore = c.lore ? item.getOrDefault(DataComponents.LORE, ItemLore.EMPTY) : ItemLore.EMPTY;
        var entry = cache.get(item);
        if (entry != null && entry.name.equals(name) && entry.lore.equals(lore))
            return entry.matched;
        var text = new StringBuilder(name.getString());
        if (c.lore) for (var line : lore.lines()) text.append('\n').append(line.getString());
        boolean found = compiled.matches(AdventureFeatures.clean(text.toString()));
        if (cache.size() > 2048) cache.clear();
        var snapshot =
                lore.lines().isEmpty()
                        ? ItemLore.EMPTY
                        : new ItemLore(
                                lore.lines().stream()
                                        .map(line ->
                                                (net.minecraft.network.chat.Component) line.copy())
                                        .toList());
        cache.put(item, new Match(name.copy(), snapshot, found));
        matchBuilds++;
        return found;
    }

    static boolean shouldHighlight(
            boolean delegated, boolean itemListActive, boolean boxActive, String q) {
        return delegated ? itemListActive : (boxActive && q != null && !q.isBlank());
    }

    public static boolean hasQuery() {
        return shouldHighlight(
                delegatedToItemList(), ItemListOverlay.searchHighlightActive(), active(), query);
    }

    public static void highlight(GuiGraphicsExtractor g, ItemStack item, int x, int y) {
        if (!hasQuery()) return;
        if (matches(item)) {
            int raw =
                    OrbHudClient.config != null
                            ? OrbHudClient.config.inventorySearch.color
                            : 0x55ff88;
            int color = raw | 0xff000000;
            g.fill(x - 2, y - 2, x + 18, y - 1, 0xd0000000);
            g.fill(x - 2, y + 17, x + 18, y + 18, 0xd0000000);
            g.fill(x - 2, y - 1, x - 1, y + 17, 0xd0000000);
            g.fill(x + 17, y - 1, x + 18, y + 17, 0xd0000000);
            g.fill(x, y, x + 16, y + 16, (color & 0xffffff) | 0x66000000);
            g.fill(x - 1, y - 1, x + 17, y + 1, color);
            g.fill(x - 1, y + 15, x + 17, y + 17, color);
            g.fill(x - 1, y + 1, x + 1, y + 15, color);
            g.fill(x + 15, y + 1, x + 17, y + 15, color);
        } else {
            g.fill(x, y, x + 16, y + 16, 0xa8000000);
        }
    }

    public static boolean active() {
        if (delegatedToItemList()) return false;
        return OrbHudClient.config != null
                && OrbHudClient.config.inventorySearch.enabled
                && Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?>;
    }

    private static EditBox field() {
        var mc = Minecraft.getInstance();
        if (field == null || owner != mc.gui.screen()) {
            owner = mc.gui.screen();
            placementWidth = -1;
            field = new UiTheme.RoundedEditBox(mc.font, 200, 22, UiText.of("search.title"));
            field.setMaxLength(512);
            field.setValue(query);
            field.setResponder(InventorySearch::setQuery);
        }
        int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
        int hash = OrbHudClient.config.hudPositions.positions.hashCode();
        if (w != placementWidth || h != placementHeight || hash != placementHash) {
            var r =
                    InventoryHudRenderer.layout(OrbHudClient.config, w, h)
                            .bounds(HudComponent.SEARCH);
            field.setRectangle((int) r.width(), (int) r.height(), (int) r.x(), (int) r.y());
            placementWidth = w;
            placementHeight = h;
            placementHash = hash;
        }
        return field;
    }

    public static boolean focused() {
        return active() && field().isFocused();
    }

    public static boolean hit(double x, double y) {
        return active() && field().isMouseOver(x, y);
    }

    public static boolean click(MouseButtonEvent event, boolean twice) {
        if (!active()) return false;
        var box = field();
        boolean hit = box.isMouseOver(event.x(), event.y());
        box.setFocused(hit);
        return hit && box.mouseClicked(event, twice);
    }

    public static boolean key(KeyEvent event) {
        if (!active()) return false;
        var box = field();
        if (event.hasControlDown()
                && event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_F) {
            box.setFocused(!box.isFocused());
            return true;
        }
        if (!box.isFocused()) return false;
        if (event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {
            box.setFocused(false);
            return true;
        }
        box.keyPressed(event);
        return true;
    }

    public static boolean character(CharacterEvent event) {
        return focused() && field().charTyped(event);
    }

    public static void render(GuiGraphicsExtractor g, int mx, int my, float delta) {
        if (!active()) return;
        UiTheme.apply();
        var box = field();
        box.extractRenderState(g, mx, my, delta);
        String label =
                !calculation.isEmpty()
                        ? "= " + calculation
                        : compiled.error.isEmpty() ? "" : UiText.of(compiled.error).getString();
        if (!label.isEmpty()) {
            var font = Minecraft.getInstance().font;
            label = font.plainSubstrByWidth(label, box.getWidth());
            g.text(
                    font,
                    label,
                    box.getX(),
                    Math.max(2, box.getY() - FontSizing.height(12)),
                    UiTheme.ACCENT,
                    true);
        }
    }

    public static void renderEditor(GuiGraphicsExtractor g) {
        if (!OrbHudClient.config.inventorySearch.enabled) return;
        UiTheme.apply();
        var r =
                InventoryHudRenderer.layout(OrbHudClient.config, g.guiWidth(), g.guiHeight())
                        .bounds(HudComponent.SEARCH);
        NativeUi.rounded(
                g,
                (int) r.x(),
                (int) r.y(),
                (int) r.width(),
                (int) r.height(),
                5,
                UiTheme.CARD,
                false);
        g.text(
                Minecraft.getInstance().font,
                UiText.of("search.title"),
                (int) r.x() + 6,
                (int) r.y() + 6,
                UiTheme.TEXT,
                false);
    }
}
