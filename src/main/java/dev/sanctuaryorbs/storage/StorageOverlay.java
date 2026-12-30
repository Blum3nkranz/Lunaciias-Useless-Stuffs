package dev.sanctuaryorbs.storage;

import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.adventure.AdventureFeatures;
import dev.sanctuaryorbs.core.AdventureLocation;
import dev.sanctuaryorbs.core.ItemTooltipBridge;
import dev.sanctuaryorbs.core.LocalWrites;
import dev.sanctuaryorbs.core.RarityBackgroundBridge;
import dev.sanctuaryorbs.hud.EquipmentPetData;
import dev.sanctuaryorbs.hud.HudComponent;
import dev.sanctuaryorbs.hud.HudLayout;
import dev.sanctuaryorbs.hud.InventoryHudRenderer;
import dev.sanctuaryorbs.ui.NativeUi;
import dev.sanctuaryorbs.ui.UiText;
import dev.sanctuaryorbs.ui.UiTheme;

/**
 * Local visited-page cache and screen geometry. Actual inventory gestures remain vanilla container
 * input.
 */
public final class StorageOverlay {
    private static final class Page {
        final List<ItemStack> items;
        final int rows;
        JsonArray encoded;

        Page(List<ItemStack> items, int rows) {
            this.items = items;
            this.rows = rows;
        }
    }

    private static final Map<String, Map<Integer, Page>> contexts = new HashMap<>();
    private static final Map<String, BitSet> lockedContexts = new HashMap<>();
    private static final StorageProfileState profileState = new StorageProfileState();
    private static final BitSet sessionModified = new BitSet(27);
    private static boolean aliasesLoaded;
    private static BitSet lockedEnder = new BitSet(9);
    private static Map<Integer, Page> pages = new HashMap<>();
    private static final Map<Integer, HudLayout.Rect> slots = new LinkedHashMap<>(),
            tiles = new LinkedHashMap<>();
    private static String context = "";
    private static ClientPacketListener connection;
    private static long flushAt, requestAt;
    private static double scroll;
    private static int pendingPage = -1;
    private static boolean dirty, drawing;
    private static StoragePage current;
    private static int currentId = -1;
    private static int profileTicks;
    private static HudLayout.Rect panel;
    private static AbstractContainerMenu receivedMenu;
    private static Screen geometryScreen;
    private static long geometryEpoch, cachedEpoch = -1, cachedKey, geometryBuilds;
    private static long contentEpoch,
            cachedValEpoch = -1,
            cachedValPriceRev = -1,
            cachedValThreshold = -1;
    private static String cachedValContext = "";
    private static StorageValuation.Summary cachedSummary = StorageValuation.Summary.EMPTY;
    private static Map<Integer, BitSet> cachedValuablePages = Map.of();
    private static long cachedOwnedEpoch = -1;
    private static String cachedOwnedContext = "";
    private static Map<Integer, List<StorageValuation.ItemEntry>> cachedStorageEntries = Map.of();
    private static final int MAX_SELECTED_SLOTS = 54;
    private static final ItemStack[] selectedValStacks = new ItemStack[MAX_SELECTED_SLOTS];
    private static final CustomData[] selectedValData = new CustomData[MAX_SELECTED_SLOTS];
    private static final int[] selectedValCounts = new int[MAX_SELECTED_SLOTS];
    private static final boolean[] selectedValFlags = new boolean[MAX_SELECTED_SLOTS];
    private static long selectedValPriceRev = -1;
    private static long selectedValThreshold = -1;
    private static int selectedValContainerId = -1;
    private static HudLayout hudLayout;
    private static boolean hudInventory, hudHotbar, hudEquipment;
    private static double pageScale;
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("lus-storage");

    public static boolean drawing() {
        return drawing;
    }

    public static boolean active() {
        return owns(Minecraft.getInstance().gui.screen());
    }

    public static boolean owns(net.minecraft.client.gui.screens.Screen candidate) {
        if (!(candidate instanceof AbstractContainerScreen<?> screen)
                || !(screen.getMenu() instanceof ChestMenu menu)) return false;
        var mc = Minecraft.getInstance();
        return OrbHudClient.config != null
                && OrbHudClient.config.storage.enabled
                && mc.player != null
                && OrbHudClient.onSkyblock()
                && (AdventureFeatures.clean(screen.getTitle().getString()).equals("Storage")
                        || StoragePage.parse(screen.getTitle().getString(), menu.getRowCount())
                                != null);
    }

    public static void reset() {
        flush();
        connection = null;
        profileState.onReset();
        context = "";
        current = null;
        receivedMenu = null;
        currentId = -1;
        pendingPage = -1;
        sessionModified.clear();
        slots.clear();
        tiles.clear();
        dirty = false;
        geometryEpoch++;
        contentEpoch++;
        clearSelectedValCache();
    }

    public static void received(AbstractContainerMenu menu) {
        receivedMenu = menu;
    }

    public static void worldChanged() {
        flush();
        profileState.onWorldChanged();
        if (profileState.profile().isBlank()) {
            context = "";
            sessionModified.clear();
        }
        receivedMenu = null;
        current = null;
        currentId = -1;
        pendingPage = -1;
        slots.clear();
        tiles.clear();
        dirty = false;
        profileTicks = 19;
        geometryEpoch++;
        contentEpoch++;
        clearSelectedValCache();
    }

    public static void message(String text) {
        if (OrbHudClient.config == null || !OrbHudClient.config.storage.enabled) return;
        selectContext();
        String beforeKey = context;
        Map<Integer, Page> beforePages = pages;
        BitSet beforeLocked = lockedEnder;
        var transition = profileState.onMessage(text);
        if (transition.aliasChanged()) saveAliases();
        if (transition.contextChanged()) {
            flush();
            if (transition.upgradeFromProvisional()) {
                String nextKey = profileState.contextKey();
                boolean needFlush = switchContext(nextKey, true, beforeKey, beforePages, beforeLocked);
                if (needFlush) {
                    dirty = true;
                    flushAt = System.nanoTime() / 1_000_000 + 500;
                }
            } else {
                context = "";
                sessionModified.clear();
                current = null;
                slots.clear();
                geometryEpoch++;
                contentEpoch++;
            }
        }
    }

    private static void selectContext() {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.getConnection() == null) return;
        ensureAliasesLoaded();
        String who = mc.getUser().getProfileId().toString();
        if (connection != mc.getConnection() || !who.equals(profileState.account())) {
            flush();
            connection = mc.getConnection();
            profileState.onConnectionChanged(who);
            context = "";
            sessionModified.clear();
        }
        if (AdventureLocation.skyblock() && !AdventureLocation.mode().isBlank())
            profileState.setRealm(AdventureLocation.mode());
        String key = profileState.contextKey();
        if (key.isBlank() || key.equals(context)) return;
        flush();
        switchContext(key, false, context, pages, lockedEnder);
    }

    private static boolean switchContext(
            String key,
            boolean migrateModified,
            String oldKey,
            Map<Integer, Page> oldPages,
            BitSet oldLocked) {
        context = key;
        lockedEnder = lockedContexts.computeIfAbsent(key, k -> new BitSet(9));
        pages = contexts.computeIfAbsent(key, k -> load(key));
        dirty = false;
        boolean migrated = false;
        if (migrateModified
                && oldPages != null
                && !oldPages.isEmpty()
                && !oldKey.isBlank()
                && !oldKey.equals(key)) {
            for (int i = sessionModified.nextSetBit(0); i >= 0; i = sessionModified.nextSetBit(i + 1)) {
                Page modified = oldPages.get(i);
                if (modified != null) {
                    pages.put(i, modified);
                    migrated = true;
                }
            }
            for (var entry : oldPages.entrySet()) {
                if (!pages.containsKey(entry.getKey())) {
                    pages.put(entry.getKey(), entry.getValue());
                    migrated = true;
                }
            }
            if (oldLocked != null && !oldLocked.isEmpty()) {
                for (int i = oldLocked.nextSetBit(0); i >= 0; i = oldLocked.nextSetBit(i + 1)) {
                    if (!pages.containsKey(i) && !lockedEnder.get(i)) {
                        lockedEnder.set(i);
                        migrated = true;
                    }
                }
            }
        } else if (!migrateModified) {
            sessionModified.clear();
        }
        slots.clear();
        geometryEpoch++;
        contentEpoch++;
        return migrated;
    }

    public static void tick() {
        if (!OrbHudClient.config.storage.enabled) return;
        // Profile polling and serialization have no work to do outside an actual storage screen.
        if (!active()) {
            if (dirty) flush();
            return;
        }
        selectContext();
        var mc = Minecraft.getInstance();
        if (++profileTicks % 20 == 0 && mc.getConnection() != null && OrbHudClient.onSkyblock())
            for (var info : mc.getConnection().getOnlinePlayers()) {
                var display = info.getTabListDisplayName();
                if (display == null) continue;
                String name = EquipmentPetData.profileName(display.getString());
                // A name is authoritative for a profile change, but must not downgrade its
                // confirmed UUID.
                if (!name.isBlank()) {
                    String before = profileState.profile();
                    message(display.getString());
                    if (!before.equals(profileState.profile())) {
                        selectContext();
                        updated();
                    }
                    break;
                }
            }
        if (dirty && System.nanoTime() / 1_000_000 >= flushAt) flush();
        if (pendingPage >= 0 && System.nanoTime() / 1_000_000 - requestAt > 2000) pendingPage = -1;
    }

    public static void screenClosed() {
        flush();
        pendingPage = -1;
        slots.clear();
        geometryEpoch++;
        clearSelectedValCache();
    }

    public static void updated() {
        if (!active()) return;
        selectContext();
        var screen = (AbstractContainerScreen<?>) Minecraft.getInstance().gui.screen();
        var menu = (ChestMenu) screen.getMenu();
        var next = StoragePage.parse(screen.getTitle().getString(), menu.getRowCount());
        if (!Objects.equals(next, current) || currentId != menu.containerId) geometryEpoch++;
        current = next;
        currentId = menu.containerId;
        if (receivedMenu != menu) return;
        if (current == null) {
            // Noamm's overview slots 9..17 are the authoritative Ender Chest unlock indicators.
            for (int index = 0; index < 9; index++) {
                var stack = menu.getSlot(index + 9).getItem();
                String name = AdventureFeatures.clean(stack.getHoverName().getString());
                int state =
                        StoragePage.access(
                                name,
                                stack.is(net.minecraft.world.item.Items.STAINED_GLASS_PANE.red()));
                if (state != 0 && lockedEnder.get(index) != (state < 0)) {
                    lockedEnder.set(index, state < 0);
                    dirty = true;
                    geometryEpoch++;
                }
            }
            if (dirty) flushAt = System.nanoTime() / 1_000_000 + 500;
            return;
        }
        if (current.index() < 9 && lockedEnder.get(current.index())) {
            lockedEnder.clear(current.index());
            dirty = true;
            geometryEpoch++;
        }
        if (pendingPage == current.index()) pendingPage = -1;
        int size = current.rows() * 9;
        var old = pages.get(current.index());
        boolean changed = old == null || old.items.size() != size;
        if (!changed)
            for (int i = 0; i < size; i++)
                if (!ItemStack.matches(old.items.get(i), menu.getSlot(i + 9).getItem())) {
                    changed = true;
                    break;
                }
        if (changed) {
            var content = new ArrayList<ItemStack>(size);
            for (int i = 0; i < size; i++) content.add(menu.getSlot(i + 9).getItem().copy());
            pages.put(current.index(), new Page(List.copyOf(content), current.rows()));
            sessionModified.set(current.index());
            dirty = true;
            contentEpoch++;
            flushAt = System.nanoTime() / 1_000_000 + 500;
        }
    }

    private static Path storageDir() {
        return FabricLoader.getInstance().getConfigDir().resolve("lus-storage");
    }

    private static Path aliasesPath() {
        return storageDir().resolve("profiles.json");
    }

    private static Path pathForKey(String key) {
        return storageDir()
                .resolve(UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)) + ".json");
    }

    private static Path path() {
        return pathForKey(context);
    }

    private static void ensureAliasesLoaded() {
        if (aliasesLoaded) return;
        aliasesLoaded = true;
        try {
            var file = aliasesPath();
            if (!Files.exists(file)) return;
            var json = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            if (json.isJsonObject()) profileState.restoreAliases(json.getAsJsonObject());
        } catch (Exception e) {
            LOG.warn("Cannot read local storage profile aliases", e);
        }
    }

    private static void saveAliases() {
        try {
            LocalWrites.replace(aliasesPath(), profileState.encodeAliases());
        } catch (Exception e) {
            LOG.warn("Cannot save local storage profile aliases", e);
        }
    }

    private static void readSnapshotFile(
            Path file,
            com.mojang.serialization.DynamicOps<JsonElement> ops,
            Map<Integer, Page> target,
            BitSet targetLocked,
            boolean overwrite)
            throws Exception {
        var json = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
        if (json.has("_lockedEnderPages"))
            for (var value : json.getAsJsonArray("_lockedEnderPages")) {
                int index = value.getAsInt();
                if (index >= 0 && index < 9 && (overwrite || !target.containsKey(index))) {
                    targetLocked.set(index);
                }
            }
        for (var entry : json.entrySet()) {
            if (entry.getKey().startsWith("_")) continue;
            int index = Integer.parseInt(entry.getKey());
            if (index < 0 || index >= 27) continue;
            if (!overwrite && target.containsKey(index)) continue;
            var array = entry.getValue().getAsJsonArray();
            if (array.size() < 9 || array.size() > 45 || array.size() % 9 != 0) continue;
            var stacks = new ArrayList<ItemStack>();
            for (var item : array)
                stacks.add(ItemStack.OPTIONAL_CODEC.parse(ops, item).getOrThrow());
            target.put(index, new Page(List.copyOf(stacks), stacks.size() / 9));
            if (index < 9) targetLocked.clear(index);
        }
    }

    private static Map<Integer, Page> load(String key) {
        var result = new HashMap<Integer, Page>();
        var mc = Minecraft.getInstance();
        if (profileState.profile().isBlank() || mc.level == null) return result;
        try {
            var ops = mc.level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
            var primary = pathForKey(key);
            boolean primaryExists = Files.exists(primary);
            String legacyKey = profileState.legacyNameContextKey();
            Path legacy = legacyKey.isBlank() ? null : pathForKey(legacyKey);
            boolean legacyExists = legacy != null && !legacy.equals(primary) && Files.exists(legacy);
            if (!primaryExists && !legacyExists) return result;
            if (primaryExists && !legacyExists) {
                readSnapshotFile(primary, ops, result, lockedEnder, true);
            } else if (!primaryExists) {
                readSnapshotFile(legacy, ops, result, lockedEnder, true);
                dirty = true;
                flushAt = System.nanoTime() / 1_000_000 + 500;
            } else {
                long primaryTime = Files.getLastModifiedTime(primary).toMillis();
                long legacyTime = Files.getLastModifiedTime(legacy).toMillis();
                if (legacyTime > primaryTime) {
                    readSnapshotFile(legacy, ops, result, lockedEnder, true);
                    readSnapshotFile(primary, ops, result, lockedEnder, false);
                    dirty = true;
                    flushAt = System.nanoTime() / 1_000_000 + 500;
                } else {
                    readSnapshotFile(primary, ops, result, lockedEnder, true);
                    int beforeCount = result.size();
                    readSnapshotFile(legacy, ops, result, lockedEnder, false);
                    if (result.size() > beforeCount) {
                        dirty = true;
                        flushAt = System.nanoTime() / 1_000_000 + 500;
                    }
                }
            }
        } catch (Exception e) {
            LOG.warn("Cannot read local storage snapshot", e);
        }
        return result;
    }

    private static void flush() {
        var mc = Minecraft.getInstance();
        if (!dirty || profileState.profile().isBlank() || context.isBlank() || mc.level == null)
            return;
        try {
            var json = new JsonObject();
            var ops = mc.level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
            for (var entry : pages.entrySet()) {
                Page page = entry.getValue();
                if (page.encoded == null) {
                    var array = new JsonArray();
                    for (var item : page.items)
                        array.add(ItemStack.OPTIONAL_CODEC.encodeStart(ops, item).getOrThrow());
                    page.encoded = array;
                }
                json.add(entry.getKey().toString(), page.encoded);
            }
            var locked = new JsonArray();
            lockedEnder.stream().forEach(locked::add);
            json.add("_lockedEnderPages", locked);
            LocalWrites.replace(path(), json);
            dirty = false;
        } catch (Exception e) {
            dirty = false;
            LOG.warn("Cannot save local storage snapshot", e);
        }
    }

    private static void geometry(AbstractContainerScreen<?> screen) {
        var mc = Minecraft.getInstance();
        int width = screen.width, height = screen.height;
        var c = OrbHudClient.config;
        var layout = InventoryHudRenderer.layout(c, width, height);
        long key = width * 100003L + height;
        key = key * 31 + c.storage.columns;
        key = key * 31 + Double.doubleToLongBits(c.storage.scale);
        key = key * 31 + Double.doubleToLongBits(scroll);
        key = key * 31 + (c.storage.hudInteraction ? 1 : 0);
        key = key * 31 + System.identityHashCode(c);
        key =
                key * 31
                        + (c.inventoryHud.enabled ? 1 : 0)
                        + (c.inventoryHud.equipment ? 2 : 0)
                        + (c.inventoryHud.replaceHotbar ? 4 : 0);
        key = key * 31 + Double.doubleToLongBits(c.inventoryHud.inventoryScale);
        key = key * 31 + Double.doubleToLongBits(c.inventoryHud.hotbarScale);
        key = key * 31 + Double.doubleToLongBits(c.inventoryHud.inventoryOverallOpacity);
        key = key * 31 + (OrbHudClient.active() ? 1 : 0);
        if (geometryScreen == screen
                && cachedEpoch == geometryEpoch
                && cachedKey == key
                && hudLayout == layout) return;
        geometryScreen = screen;
        cachedEpoch = geometryEpoch;
        cachedKey = key;
        geometryBuilds++;
        slots.clear();
        tiles.clear();
        var menu = (ChestMenu) screen.getMenu();
        current = StoragePage.parse(screen.getTitle().getString(), menu.getRowCount());
        currentId = menu.containerId;
        var grid =
                StorageGrid.fit(
                        width,
                        height,
                        c.storage.columns,
                        c.storage.scale,
                        27 - lockedEnder.cardinality(),
                        scroll);
        int columns = grid.columns();
        pageScale = grid.scale();
        double tileW = 184 * pageScale, tileH = 124 * pageScale;
        panel = grid.panel();
        scroll = grid.scroll();
        int visibleIndex = 0;
        for (int index = 0; index < 27; index++) {
            if (index < 9 && lockedEnder.get(index)) continue;
            var tile =
                    new HudLayout.Rect(
                            panel.x() + (visibleIndex % columns) * 188 * pageScale,
                            panel.y() + (visibleIndex / columns) * tileH - scroll,
                            tileW,
                            120 * pageScale);
            visibleIndex++;
            if (!tile.intersects(panel)) continue;
            tiles.put(index, tile);
            if (current != null && current.index() == index) {
                for (int i = 0; i < current.rows() * 9; i++) {
                    var r = cell(tile, i);
                    if (r.y() >= panel.y() && r.bottom() <= panel.bottom()) slots.put(i + 9, r);
                }
            }
        }
        hudLayout = layout;
        boolean hud = hudInteraction(layout);
        hudInventory =
                hud
                        && layout.enabled(HudComponent.INVENTORY)
                        && c.inventoryHud.inventoryOverallOpacity > 0;
        hudHotbar = hud && layout.enabled(HudComponent.HOTBAR);
        hudEquipment =
                hud
                        && layout.enabled(HudComponent.EQUIPMENT)
                        && c.inventoryHud.inventoryOverallOpacity > 0;
        var inv =
                hudInventory
                        ? layout.bounds(HudComponent.INVENTORY)
                        : new HudLayout.Rect((width - 182) / 2d, height - 96, 182, 62);
        var hot =
                hudHotbar
                        ? layout.bounds(HudComponent.HOTBAR)
                        : new HudLayout.Rect((width - 182) / 2d, height - 32, 182, 22);
        for (var slot : menu.slots)
            if (slot.container == mc.player.getInventory()) {
                int index = slot.getContainerSlot();
                if (index < 0 || index > 35) continue;
                var r = index < 9 ? hot : inv;
                int n = index < 9 ? index : index - 9;
                double scale = r.width() / 182;
                slots.put(
                        slot.index,
                        new HudLayout.Rect(
                                r.x() + (3 + n % 9 * 20) * scale,
                                r.y() + (3 + n / 9 * 20) * scale,
                                16 * scale,
                                16 * scale));
            }
    }

    private static boolean hudInteraction(HudLayout layout) {
        return OrbHudClient.active()
                && OrbHudClient.config.storage.hudInteraction
                && layout.inventoryAtDefault();
    }

    public static boolean equipmentAt(double x, double y) {
        if (!active()) return false;
        geometry((AbstractContainerScreen<?>) Minecraft.getInstance().gui.screen());
        var petFrame = hudLayout.petProgressBounds();
        return hudEquipment && hudLayout.bounds(HudComponent.EQUIPMENT).contains(x, y)
                || (hudInventory || hudEquipment) && petFrame != null && petFrame.contains(x, y);
    }

    public static Slot hovered(AbstractContainerScreen<?> screen, double x, double y) {
        if (equipmentAt(x, y) || InventorySearch.hit(x, y)) return null;
        geometry(screen);
        // Player HUD is drawn above page previews and therefore owns overlapping input too.
        Slot result = null;
        for (var entry : slots.entrySet())
            if (entry.getValue().contains(x, y)) result = screen.getMenu().getSlot(entry.getKey());
        return result;
    }

    public static boolean outside(AbstractContainerScreen<?> screen, double x, double y) {
        geometry(screen);
        if (equipmentAt(x, y) || InventorySearch.hit(x, y)) return false;
        if (panel.contains(x, y)) return false;
        for (var r : slots.values()) if (r.contains(x, y)) return false;
        return true;
    }

    public static ItemStack previewItem(AbstractContainerScreen<?> screen, double x, double y) {
        geometry(screen);
        if (!panel.contains(x, y) || equipmentAt(x, y) || InventorySearch.hit(x, y))
            return ItemStack.EMPTY;
        double size = 16 * pageScale,
                panelX = panel.x(),
                panelY = panel.y(),
                panelRight = panel.right(),
                panelBottom = panel.bottom();
        for (var entry : tiles.entrySet()) {
            if (current != null && current.index() == entry.getKey()) continue;
            var page = pages.get(entry.getKey());
            if (page == null) continue;
            var tile = entry.getValue();
            double tileX = tile.x(), tileY = tile.y();
            for (int i = 0, n = page.items.size(); i < n; i++) {
                double rx = tileX + (3 + i % 9 * 20) * pageScale,
                        ry = tileY + (20 + i / 9 * 20) * pageScale;
                if (ry >= panelY
                        && ry + size <= panelBottom
                        && rx + size > panelX
                        && rx < panelRight
                        && x >= rx
                        && x < rx + size
                        && y >= ry
                        && y < ry + size) return page.items.get(i);
            }
        }
        return ItemStack.EMPTY;
    }

    public static List<HudLayout.Rect> exclusionBounds(AbstractContainerScreen<?> screen) {
        geometry(screen);
        var result = new ArrayList<HudLayout.Rect>();
        result.add(panel);
        HudLayout.Rect inventory = hudInventory ? hudLayout.bounds(HudComponent.INVENTORY) : null;
        HudLayout.Rect hotbar = hudHotbar ? hudLayout.bounds(HudComponent.HOTBAR) : null;
        for (var entry : slots.entrySet())
            if (screen.getMenu().getSlot(entry.getKey()).container
                    == Minecraft.getInstance().player.getInventory()) {
                boolean hot = screen.getMenu().getSlot(entry.getKey()).getContainerSlot() < 9;
                if (hot ? hudHotbar : hudInventory) continue;
                var r = entry.getValue();
                var drawn = new HudLayout.Rect(r.x() - 1, r.y() - 1, r.width() + 2, r.height() + 2);
                if (hot) hotbar = hotbar == null ? drawn : hotbar.union(drawn);
                else inventory = inventory == null ? drawn : inventory.union(drawn);
            }
        // Independently moved rows must not exclude the empty space between them.
        if (inventory != null) result.add(inventory);
        if (hotbar != null) result.add(hotbar);
        if (hudEquipment) result.add(hudLayout.bounds(HudComponent.EQUIPMENT));
        if ((hudInventory || hudEquipment) && hudLayout.petProgressBounds() != null)
            result.add(hudLayout.petProgressBounds());
        return result;
    }

    public static boolean click(AbstractContainerScreen<?> screen, MouseButtonEvent event) {
        if (!active()) return false;
        if (equipmentAt(event.x(), event.y())) return true;
        geometry(screen);
        if (hovered(screen, event.x(), event.y()) != null) return false;
        if (!panel.contains(event.x(), event.y())) return false;
        for (var entry : tiles.entrySet())
            if (entry.getValue().contains(event.x(), event.y())) {
                if (event.button() != com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT
                        || !screen.getMenu().getCarried().isEmpty()
                        || pendingPage >= 0) return true;
                if (current != null && current.index() == entry.getKey()) return true;
                pendingPage = entry.getKey();
                requestAt = System.nanoTime() / 1_000_000;
                Minecraft.getInstance()
                        .getConnection()
                        .sendCommand(StoragePage.command(pendingPage));
                return true;
            }
        return true;
    }

    public static boolean scroll(double x, double y, double amount) {
        if (!active()) return false;
        geometry((AbstractContainerScreen<?>) Minecraft.getInstance().gui.screen());
        if (!panel.contains(x, y)) return false;
        scroll -= amount * 28;
        return true;
    }

    public static boolean slotInteractive(int slot) {
        return active() && slots.containsKey(slot);
    }

    private static void clearSelectedValCache() {
        Arrays.fill(selectedValStacks, null);
        Arrays.fill(selectedValData, null);
        selectedValPriceRev = -1;
        selectedValThreshold = -1;
        selectedValContainerId = -1;
    }

    private static boolean selectedSlotValuable(
            int slotIndex,
            ItemStack item,
            dev.sanctuaryorbs.itemlist.MarketPrices prices,
            long threshold,
            int containerId) {
        if (threshold <= 0 || item.isEmpty() || !prices.hasData()) return false;
        long priceRev = dev.sanctuaryorbs.itemlist.MarketPriceService.revision();
        if (priceRev != selectedValPriceRev
                || threshold != selectedValThreshold
                || containerId != selectedValContainerId) {
            Arrays.fill(selectedValStacks, null);
            Arrays.fill(selectedValData, null);
            selectedValPriceRev = priceRev;
            selectedValThreshold = threshold;
            selectedValContainerId = containerId;
        }
        CustomData cd = item.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        int count = item.getCount();
        if (slotIndex >= 0
                && slotIndex < MAX_SELECTED_SLOTS
                && selectedValStacks[slotIndex] == item
                && selectedValData[slotIndex] == cd
                && selectedValCounts[slotIndex] == count) {
            return selectedValFlags[slotIndex];
        }
        boolean val =
                StorageValuation.exceedsThreshold(
                        dev.sanctuaryorbs.itemlist.ItemIdentity.priceId(item, prices),
                        count,
                        threshold,
                        prices);
        if (slotIndex >= 0 && slotIndex < MAX_SELECTED_SLOTS) {
            selectedValStacks[slotIndex] = item;
            selectedValData[slotIndex] = cd;
            selectedValCounts[slotIndex] = count;
            selectedValFlags[slotIndex] = val;
        }
        return val;
    }

    private static void ensureValuationCache(
            dev.sanctuaryorbs.itemlist.MarketPrices prices, long threshold) {
        if (!prices.hasData()) {
            cachedSummary = StorageValuation.Summary.EMPTY;
            cachedValuablePages = Map.of();
            return;
        }
        long priceRev = dev.sanctuaryorbs.itemlist.MarketPriceService.revision();
        if (cachedValEpoch == contentEpoch
                && cachedValPriceRev == priceRev
                && cachedValThreshold == threshold
                && Objects.equals(cachedValContext, context)) return;
        Map<Integer, List<StorageValuation.ItemEntry>> entries = new HashMap<>(pages.size() * 2);
        Map<Integer, BitSet> valuable = new HashMap<>(pages.size() * 2);
        for (var e : pages.entrySet()) {
            var items = e.getValue().items;
            var list = new ArrayList<StorageValuation.ItemEntry>(items.size());
            BitSet bits = null;
            for (int i = 0, n = items.size(); i < n; i++) {
                var stack = items.get(i);
                if (stack == null || stack.isEmpty()) continue;
                String pid = dev.sanctuaryorbs.itemlist.ItemIdentity.priceId(stack, prices);
                boolean sb = dev.sanctuaryorbs.itemlist.ItemIdentity.isSoulbound(stack);
                list.add(new StorageValuation.ItemEntry(pid, stack.getCount(), sb));
                if (threshold > 0
                        && StorageValuation.exceedsThreshold(
                                pid, stack.getCount(), threshold, prices)) {
                    if (bits == null) bits = new BitSet(n);
                    bits.set(i);
                }
            }
            entries.put(e.getKey(), list);
            if (bits != null) valuable.put(e.getKey(), bits);
        }
        cachedSummary = StorageValuation.summarize(entries, prices);
        cachedValuablePages = valuable;
        cachedValEpoch = contentEpoch;
        cachedValPriceRev = priceRev;
        cachedValThreshold = threshold;
        cachedValContext = context;
    }

    private static StorageValuation.Summary valuation(AbstractContainerScreen<?> screen) {
        var prices = dev.sanctuaryorbs.itemlist.ItemListFeature.prices();
        if (!prices.hasData()) return StorageValuation.Summary.EMPTY;
        ensureValuationCache(prices, OrbHudClient.config.storage.valueHighlightThreshold);
        return cachedSummary;
    }

    /** Snapshot of item counts across player inventory (0..35) and cached storage pages. */
    public static Map<String, Integer> ownedCounts() {
        var mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return Map.of();
        var inv = new ArrayList<StorageValuation.ItemEntry>(36);
        var playerInv = mc.player.getInventory();
        for (int i = 0; i < 36; i++) {
            var stack = playerInv.getItem(i);
            if (stack == null || stack.isEmpty()) continue;
            String id = dev.sanctuaryorbs.itemlist.ItemIdentity.neuId(stack);
            if (!id.isEmpty()) inv.add(new StorageValuation.ItemEntry(id, stack.getCount()));
        }
        if (cachedOwnedEpoch != contentEpoch || !Objects.equals(cachedOwnedContext, context)) {
            Map<Integer, List<StorageValuation.ItemEntry>> storagePages =
                    new HashMap<>(pages.size() * 2);
            for (var e : pages.entrySet()) {
                var list = new ArrayList<StorageValuation.ItemEntry>(e.getValue().items.size());
                for (var stack : e.getValue().items) {
                    if (stack == null || stack.isEmpty()) continue;
                    String id = dev.sanctuaryorbs.itemlist.ItemIdentity.neuId(stack);
                    if (!id.isEmpty())
                        list.add(new StorageValuation.ItemEntry(id, stack.getCount()));
                }
                storagePages.put(e.getKey(), list);
            }
            cachedStorageEntries = storagePages;
            cachedOwnedEpoch = contentEpoch;
            cachedOwnedContext = context;
        }
        return StorageValuation.mergeOwnedCounts(inv, cachedStorageEntries);
    }

    public static void render(
            AbstractContainerScreen<?> screen,
            GuiGraphicsExtractor g,
            int mx,
            int my,
            float delta) {
        geometry(screen);
        UiTheme.apply();
        RarityBackgroundBridge.beginFrame();
        var mc = Minecraft.getInstance();
        drawing = true;
        var prices = dev.sanctuaryorbs.itemlist.ItemListFeature.prices();
        var storageCfg = OrbHudClient.config.storage;
        if ((storageCfg.showValueSummary || storageCfg.highlightValuable) && prices.hasData()) {
            ensureValuationCache(
                    prices, storageCfg.highlightValuable ? storageCfg.valueHighlightThreshold : 0L);
        }
        try {
            g.fill(0, 0, screen.width, screen.height, 0xb0101218);
            g.text(mc.font, UiText.of("storage.title"), (int) panel.x(), 7, UiTheme.TEXT, false);
            StorageValuation.Summary valSummary = null;
            int valX = 0, valW = 0;
            if (storageCfg.showValueSummary && prices.hasData()) {
                var summary = valuation(screen);
                if (summary.totalCoins() > 0) {
                    valSummary = summary;
                    String totalStr =
                            dev.sanctuaryorbs.itemlist.MarketPrices.formatShort(
                                    summary.totalCoins());
                    String unsoulStr =
                            dev.sanctuaryorbs.itemlist.MarketPrices.formatShort(
                                    summary.unsoulboundCoins());
                    String text =
                            current != null
                                    ? UiText.of(
                                                    "storage.value_page_total",
                                                    dev.sanctuaryorbs.itemlist.MarketPrices
                                                            .formatShort(
                                                                    summary.pageTotal(
                                                                            current.index())),
                                                    totalStr,
                                                    unsoulStr)
                                            .getString()
                                    : UiText.of("storage.value_total", totalStr, unsoulStr)
                                            .getString();
                    valW = mc.font.width(text);
                    valX = (int) Math.max(panel.x() + 120, panel.right() - valW);
                    g.text(mc.font, text, valX, 7, 0xffffd54f, false);
                }
            }
            g.enableScissor(
                    (int) panel.x() - 2,
                    (int) panel.y(),
                    (int) panel.right() + 2,
                    (int) panel.bottom());
            for (var entry : tiles.entrySet()) {
                int index = entry.getKey();
                var tile = entry.getValue();
                if (!tile.intersects(panel)) continue;
                boolean selected = current != null && current.index() == index;
                NativeUi.rounded(
                        g,
                        (int) tile.x(),
                        (int) tile.y(),
                        (int) tile.width(),
                        (int) tile.height(),
                        5,
                        UiTheme.CARD,
                        false);
                NativeUi.rounded(
                        g,
                        (int) tile.x(),
                        (int) tile.y(),
                        (int) tile.width(),
                        (int) tile.height(),
                        5,
                        selected ? UiTheme.ACCENT : UiTheme.BORDER,
                        true);
                g.pose().pushMatrix();
                g.pose().translate((float) tile.x(), (float) tile.y());
                g.pose().scale((float) pageScale, (float) pageScale);
                g.text(
                        mc.font,
                        StoragePage.label(index) + (pendingPage == index ? " …" : ""),
                        5,
                        5,
                        selected ? UiTheme.ACCENT : UiTheme.TEXT,
                        false);
                g.pose().popMatrix();
                var page = pages.get(index);
                var valBits = storageCfg.highlightValuable ? cachedValuablePages.get(index) : null;
                if (selected) {
                    int containerId = screen.getMenu().containerId;
                    for (int i = 0; i < current.rows() * 9; i++) {
                        var item = screen.getMenu().getSlot(i + 9).getItem();
                        boolean val =
                                storageCfg.highlightValuable
                                        && selectedSlotValuable(
                                                i,
                                                item,
                                                prices,
                                                storageCfg.valueHighlightThreshold,
                                                containerId);
                        draw(g, item, tile, i, val);
                    }
                } else if (page != null) {
                    for (int i = 0; i < page.items.size(); i++)
                        draw(g, page.items.get(i), tile, i, valBits != null && valBits.get(i));
                } else {
                    g.pose().pushMatrix();
                    g.pose().translate((float) tile.x(), (float) tile.y());
                    g.pose().scale((float) pageScale, (float) pageScale);
                    g.text(mc.font, UiText.of("storage.unknown"), 5, 24, UiTheme.MUTED, false);
                    g.pose().popMatrix();
                }
            }
            g.disableScissor();
            // Hide the game's HUD extraction while this overlay draws its single interactive copy.
            if (hudInteraction(hudLayout)) InventoryHudRenderer.render(g, false);
            for (var slot : screen.getMenu().slots)
                if (slot.container == mc.player.getInventory() && slots.containsKey(slot.index)) {
                    boolean inHud = slot.getContainerSlot() < 9 ? hudHotbar : hudInventory;
                    if (inHud) continue;
                    var r = slots.get(slot.index);
                    NativeUi.rounded(
                            g,
                            (int) r.x() - 1,
                            (int) r.y() - 1,
                            (int) r.width() + 2,
                            (int) r.height() + 2,
                            2,
                            UiTheme.CARD,
                            false);
                    InventoryHudRenderer.screenItem(
                            g,
                            slot.getItem(),
                            r.x(),
                            r.y(),
                            (float) (r.width() / 16),
                            slot.getContainerSlot() < 9);
                }
            var hover = hovered(screen, mx, my);
            if (hover != null) {
                var r = slots.get(hover.index);
                g.fill((int) r.x(), (int) r.y(), (int) r.right(), (int) r.bottom(), 0x33ffffff);
                ((dev.sanctuaryorbs.mixin.AbstractContainerScreenAccessor) screen).lus$tooltip(g, mx, my);
            } else if (screen.getMenu().getCarried().isEmpty())
                ItemTooltipBridge.queue(g, previewItem(screen, mx, my), mx, my);
            if (equipmentAt(mx, my)) InventoryHudRenderer.renderTooltip(g, mx, my);
            else if (valSummary != null
                    && current != null
                    && my >= 4
                    && my <= 18
                    && mx >= valX
                    && mx <= valX + valW) {
                String tip =
                        UiText.of(
                                        "storage.value_page_unsoulbound",
                                        dev.sanctuaryorbs.itemlist.MarketPrices.formatShort(
                                                valSummary.unsoulboundPageTotal(current.index())))
                                .getString();
                g.setTooltipForNextFrame(
                        mc.font, net.minecraft.network.chat.Component.literal(tip), mx, my);
            }
            InventorySearch.render(g, mx, my, delta);
            screen.extractCarriedItem(g, mx, my);
        } finally {
            drawing = false;
        }
    }

    private static HudLayout.Rect cell(HudLayout.Rect tile, int index) {
        return new HudLayout.Rect(
                tile.x() + (3 + index % 9 * 20) * pageScale,
                tile.y() + (20 + index / 9 * 20) * pageScale,
                16 * pageScale,
                16 * pageScale);
    }

    private static void draw(
            GuiGraphicsExtractor g,
            ItemStack item,
            HudLayout.Rect tile,
            int index,
            boolean valuable) {
        double rx = tile.x() + (3 + index % 9 * 20) * pageScale,
                ry = tile.y() + (20 + index / 9 * 20) * pageScale,
                size = 16 * pageScale;
        if (rx + size <= panel.x()
                || rx >= panel.right()
                || ry + size <= panel.y()
                || ry >= panel.bottom())
            return; // Scissor alone does not avoid item/model extraction.
        g.fill(
                (int) rx - 1,
                (int) ry - 1,
                (int) (rx + size) + 1,
                (int) (ry + size) + 1,
                valuable ? 0xffffd54f : UiTheme.BG);
        if (valuable) g.fill((int) rx, (int) ry, (int) (rx + size), (int) (ry + size), UiTheme.BG);
        InventoryHudRenderer.screenItem(g, item, rx, ry, (float) pageScale, false);
    }
}
