package dev.sanctuaryorbs.hud;

import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.core.ItemTooltipBridge;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.core.RarityBackgroundBridge;
import dev.sanctuaryorbs.storage.InventorySearch;
import dev.sanctuaryorbs.storage.StorageOverlay;
import dev.sanctuaryorbs.ui.FontSizing;
import dev.sanctuaryorbs.ui.NativeUi;
import dev.sanctuaryorbs.ui.UiOpacity;
import dev.sanctuaryorbs.ui.UiText;
import dev.sanctuaryorbs.ui.UiTheme;

/**
 * Native item extraction keeps resource-pack models and the vanilla stack/durability/cooldown
 * overlays.
 */
public final class InventoryHudRenderer {
    static final int WIDTH = 182, INVENTORY_HEIGHT = 62, ROW_HEIGHT = 22, SLOT_PITCH = 20;
    private static final EquipmentSlot[] ARMOR = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final HudComponent[] HOVER_ORDER = {
        HudComponent.HOTBAR, HudComponent.EQUIPMENT, HudComponent.INVENTORY
    };
    private static ItemStack[] previewInventory, previewGear;
    private static final ArmorMetadataCache<ItemStack> ARMOR_CACHE =
            new ArmorMetadataCache<>(
                    ItemStack.EMPTY,
                    ItemStack::isEmpty,
                    InventoryHudRenderer::hasLore,
                    (a, b) -> a.is(b.getItem()),
                    ItemStack::copy);
    private static Player lastArmorPlayer;

    private static boolean hasLore(ItemStack stack) {
        ItemLore lore = stack.get(DataComponents.LORE);
        return lore != null && !lore.lines().isEmpty();
    }

    private static ItemStack armorMeta(Player player, int index, ItemStack live) {
        if (player == null) return ItemStack.EMPTY;
        if (player != lastArmorPlayer) {
            ARMOR_CACHE.clear();
            lastArmorPlayer = player;
        }
        return ARMOR_CACHE.resolve(index, live);
    }

    public static void snapshotPlayerArmor() {
        var mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return;
        if (mc.player != lastArmorPlayer) {
            ARMOR_CACHE.clear();
            lastArmorPlayer = mc.player;
        }
        for (int i = 0; i < ARMOR.length; i++) {
            ARMOR_CACHE.observe(i, mc.player.getItemBySlot(ARMOR[i]));
        }
    }

    public static void resetArmorCache() {
        ARMOR_CACHE.clear();
        lastArmorPlayer = null;
    }

    private InventoryHudRenderer() {}

    /** Shared runtime visibility for rendering, editor bounds, tooltips and Storage protection. */
    public static HudLayout layout(OrbConfig config, int width, int height) {
        var mc = Minecraft.getInstance();
        return HudLayout.resolve(
                config,
                width,
                height,
                nativeInventoryScreen(mc == null ? null : mc.gui.screen()),
                config.inventoryHud.petProgress && PetGrowthHud.maxed());
    }

    static boolean nativeInventoryScreen(Screen screen) {
        return screen instanceof AbstractContainerScreen<?> && !StorageOverlay.owns(screen);
    }

    public static void render(GuiGraphicsExtractor g, boolean demo) {
        var mc = Minecraft.getInstance();
        var config = OrbHudClient.config;
        if (config == null || (!demo && (mc.player == null || mc.player.isSpectator()))) return;
        UiTheme.apply();
        RarityBackgroundBridge.beginFrame();
        var layout = layout(config, g.guiWidth(), g.guiHeight());
        var settings = config.inventoryHud;
        if (settings.inventoryOverallOpacity > 0) {
            double previous = UiOpacity.multiply(settings.inventoryOverallOpacity);
            try {
                if (layout.enabled(HudComponent.INVENTORY))
                    inventory(g, layout.bounds(HudComponent.INVENTORY), settings, demo);
                if (layout.enabled(HudComponent.EQUIPMENT))
                    equipment(g, layout.bounds(HudComponent.EQUIPMENT), settings, demo);
                PetGrowthHud.render(g, layout, settings, demo);
            } finally {
                UiOpacity.restore(previous);
            }
        }
        if (layout.enabled(HudComponent.HOTBAR))
            hotbar(g, layout, layout.bounds(HudComponent.HOTBAR), settings, demo);
    }

    private static void inventory(
            GuiGraphicsExtractor g, HudLayout.Rect rect, InventoryHudConfig c, boolean demo) {
        panel(g, rect, c.inventoryColor, c.inventoryOpacity, 3);
        var player = Minecraft.getInstance().player;
        for (int row = 0; row < 3; row++)
            for (int column = 0; column < 9; column++) {
                int index = row * 9 + column;
                ItemStack item =
                        player == null ? ItemStack.EMPTY : player.getInventory().getItem(9 + index);
                if (demo && player == null && item.isEmpty()) item = previewInventory(index);
                item(g, rect, column, row, item, false);
            }
    }

    private static void equipment(
            GuiGraphicsExtractor g, HudLayout.Rect rect, InventoryHudConfig c, boolean demo) {
        panel(g, rect, c.inventoryColor, c.inventoryOpacity, 1);
        var player = Minecraft.getInstance().player;
        for (int index = 0; index < 9; index++) {
            ItemStack item;
            ItemStack metaItem;
            boolean known = true;
            if (index < 4) {
                item = player == null ? ItemStack.EMPTY : player.getItemBySlot(ARMOR[index]);
                metaItem = armorMeta(player, index, item);
            } else if (index == petColumn(c)) {
                item = EquipmentPetCache.pet();
                metaItem = item;
                known = EquipmentPetCache.petKnown();
            } else {
                int slot = equipmentIndex(index, c);
                item = EquipmentPetCache.equipment(slot);
                metaItem = item;
                known = EquipmentPetCache.equipmentKnown(slot);
            }
            if (demo && player == null && item.isEmpty()) {
                item =
                        previewGear(
                                index < 4
                                        ? index
                                        : index == petColumn(c) ? 4 : equipmentIndex(index, c) + 5);
                metaItem = item;
                known = true;
            }
            if (!known) unknown(g, rect, index);
            item(g, rect, index, 0, item, metaItem, false);
        }
        // The Pet retains its heavier frame when Growth HUD moves it to the ninth slot.
        g.pose().pushMatrix();
        g.pose().translate((float) rect.x(), (float) rect.y());
        float scale = (float) (rect.width() / WIDTH);
        g.pose().scale(scale, scale);
        int color = alpha(color(c.inventoryColor), c.inventoryOpacity);
        int petX = petColumn(c) * SLOT_PITCH;
        NativeUi.rounded(g, petX + 1, 1, 20, 20, 3, color, true);
        NativeUi.rounded(g, petX + 2, 2, 18, 18, 2, color, true);
        g.pose().popMatrix();
        if (c.petProgress && c.petLevel) PetGrowthHud.level(g, rect, petColumn(c), demo);
    }

    static int petColumn(InventoryHudConfig c) {
        return c.petProgress ? 8 : 4;
    }

    static int equipmentIndex(int column, InventoryHudConfig c) {
        return column - (c.petProgress ? 4 : 5);
    }

    private static void hotbar(
            GuiGraphicsExtractor g,
            HudLayout layout,
            HudLayout.Rect rect,
            InventoryHudConfig c,
            boolean demo) {
        panel(g, rect, c.hotbarColor, c.hotbarOpacity, 1);
        var mc = Minecraft.getInstance();
        var player = mc.player;
        int selected = player == null ? 0 : player.getInventory().getSelectedSlot();
        float scale = (float) (rect.width() / WIDTH);
        g.pose().pushMatrix();
        g.pose().translate((float) rect.x(), (float) rect.y());
        g.pose().scale(scale, scale);
        int accent = alpha(color(c.hotbarColor), c.hotbarOpacity);
        NativeUi.rounded(g, 1 + selected * SLOT_PITCH, 1, 20, 20, 3, accent, true);
        NativeUi.rounded(g, 2 + selected * SLOT_PITCH, 2, 18, 18, 2, accent, true);
        g.pose().popMatrix();
        for (int index = 0; index < 9; index++) {
            ItemStack item =
                    player == null ? ItemStack.EMPTY : player.getInventory().getItem(index);
            if (demo && player == null && item.isEmpty()) item = previewInventory(index);
            item(g, rect, index, 0, item, true);
        }
        if (player == null) return;
        boolean mainRight = player.getMainArm() == HumanoidArm.RIGHT;
        if (mc.options.attackIndicator().get() == AttackIndicatorStatus.HOTBAR) {
            float strength =
                    player.getAttackStrengthScale(
                            mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
            if (strength < 1) {
                double x = mainRight ? rect.x() + rect.width() + 4 * scale : rect.x() - 12 * scale;
                var petFrame = layout.petProgressBounds();
                if (petFrame != null
                        && petFrame.intersects(
                                new HudLayout.Rect(x, rect.y() + 3 * scale, 8 * scale, 16 * scale)))
                    x = rect.x() - 12 * scale;
                g.pose().pushMatrix();
                g.pose().translate((float) x, (float) (rect.y() + 3 * scale));
                g.pose().scale(scale, scale);
                NativeUi.rounded(g, 0, 0, 8, 16, 2, alpha(0xff171923, c.hotbarOpacity), false);
                int height = Math.clamp(Math.round(14 * strength), 0, 14);
                if (height > 0) g.fill(1, 15 - height, 7, 15, accent);
                g.pose().popMatrix();
            }
        }
    }

    private static void panel(
            GuiGraphicsExtractor g, HudLayout.Rect rect, int tint, double opacity, int rows) {
        float scale = (float) (rect.width() / WIDTH);
        g.pose().pushMatrix();
        g.pose().translate((float) rect.x(), (float) rect.y());
        g.pose().scale(scale, scale);
        backdrop(g, WIDTH, rows == 3 ? INVENTORY_HEIGHT : ROW_HEIGHT, tint, opacity);
        int color = color(tint);
        for (int row = 0; row < rows; row++)
            for (int column = 0; column < 9; column++)
                slot(g, 3 + column * SLOT_PITCH, 3 + row * SLOT_PITCH, color, opacity);
        g.pose().popMatrix();
    }

    private static void backdrop(
            GuiGraphicsExtractor g, int width, int height, int tint, double opacity) {
        int accent = color(tint), base = UiTheme.mix(UiTheme.BG | 0xff000000, accent, .12f);
        NativeUi.rounded(
                g, 0, 0, width, height, Math.min(5, UiTheme.rounding), alpha(base, opacity), false);
        NativeUi.rounded(
                g,
                0,
                0,
                width,
                height,
                Math.min(5, UiTheme.rounding),
                alpha(accent, opacity),
                true);
    }

    private static void slot(GuiGraphicsExtractor g, int x, int y, int accent, double opacity) {
        NativeUi.rounded(
                g,
                x,
                y,
                16,
                16,
                2,
                alpha(UiTheme.mix(UiTheme.CARD | 0xff000000, accent, .08f), opacity),
                false);
    }

    private static void item(
            GuiGraphicsExtractor g,
            HudLayout.Rect rect,
            int column,
            int row,
            ItemStack item,
            boolean hotbar) {
        item(g, rect, column, row, item, item, hotbar);
    }

    private static void item(
            GuiGraphicsExtractor g,
            HudLayout.Rect rect,
            int column,
            int row,
            ItemStack displayItem,
            ItemStack metaItem,
            boolean hotbar) {
        float scale = (float) (rect.width() / WIDTH);
        screenItem(
                g,
                displayItem,
                metaItem,
                rect.x() + (3 + column * SLOT_PITCH) * scale,
                rect.y() + (3 + row * SLOT_PITCH) * scale,
                scale,
                hotbar);
    }

    public static void screenItem(
            GuiGraphicsExtractor g,
            ItemStack item,
            double screenX,
            double screenY,
            float scale,
            boolean hotbar) {
        screenItem(g, item, item, screenX, screenY, scale, hotbar);
    }

    public static void screenItem(
            GuiGraphicsExtractor g,
            ItemStack displayItem,
            ItemStack metaItem,
            double screenX,
            double screenY,
            float scale,
            boolean hotbar) {
        if (displayItem.isEmpty()) return;
        // Pass actual screen coordinates to providers even while scaling their native 16px
        // geometry.
        int x = (int) Math.round(screenX), y = (int) Math.round(screenY);
        var font = Minecraft.getInstance().font;
        if (scale == 1f && Math.abs(screenX - x) <= 1e-4 && Math.abs(screenY - y) <= 1e-4) {
            RarityBackgroundBridge.draw(g, metaItem, x, y, hotbar);
            g.item(displayItem, x, y);
            g.itemDecorations(font, displayItem, x, y);
            InventorySearch.highlight(g, metaItem, x, y);
            return;
        }
        g.pose().pushMatrix();
        g.pose().translate((float) screenX, (float) screenY);
        g.pose().scale(scale, scale);
        g.pose().translate(-x, -y);
        RarityBackgroundBridge.draw(g, metaItem, x, y, hotbar);
        g.item(displayItem, x, y);
        g.itemDecorations(font, displayItem, x, y);
        InventorySearch.highlight(g, metaItem, x, y);
        g.pose().popMatrix();
    }

    private static void unknown(GuiGraphicsExtractor g, HudLayout.Rect rect, int column) {
        float scale = (float) (rect.width() / WIDTH);
        g.pose().pushMatrix();
        g.pose()
                .translate(
                        (float) (rect.x() + (3 + column * SLOT_PITCH) * scale),
                        (float) (rect.y() + 3 * scale));
        g.pose().scale(scale, scale);
        var font = Minecraft.getInstance().font;
        g.text(
                font,
                "?",
                (16 - font.width("?")) / 2,
                FontSizing.centeredY(0, 16),
                UiTheme.MUTED,
                false);
        g.pose().popMatrix();
    }

    public record Hover(ItemStack item, String unknown) {}

    public static Hover hovered(int width, int height, double mouseX, double mouseY) {
        var mc = Minecraft.getInstance();
        var c = OrbHudClient.config;
        if (c == null || mc.player == null || mc.player.isSpectator()) return null;
        var layout = layout(c, width, height);
        // Same front-to-back ordering and slot rectangles as render(). Equipment remains read-only.
        for (var component : HOVER_ORDER) {
            if (!layout.enabled(component)
                    || component != HudComponent.HOTBAR
                            && c.inventoryHud.inventoryOverallOpacity <= 0) continue;
            var r = layout.bounds(component);
            if (!r.contains(mouseX, mouseY)) continue;
            double scale = r.width() / WIDTH,
                    x = (mouseX - r.x()) / scale - 3,
                    y = (mouseY - r.y()) / scale - 3;
            if (x < 0 || y < 0 || x % 20 >= 16 || y % 20 >= 16) return null;
            int column = (int) (x / 20), row = (int) (y / 20);
            if (column >= 9 || row >= (component == HudComponent.INVENTORY ? 3 : 1)) return null;
            if (component == HudComponent.HOTBAR)
                return new Hover(mc.player.getInventory().getItem(column), "");
            if (component == HudComponent.INVENTORY)
                return new Hover(mc.player.getInventory().getItem(9 + row * 9 + column), "");
            if (column < 4) {
                ItemStack live = mc.player.getItemBySlot(ARMOR[column]);
                return new Hover(armorMeta(mc.player, column, live), "");
            }
            if (column == petColumn(c.inventoryHud))
                return new Hover(
                        EquipmentPetCache.pet(),
                        EquipmentPetCache.petKnown() ? "" : "lus.hud.pet.unknown");
            int slot = equipmentIndex(column, c.inventoryHud);
            return new Hover(
                    EquipmentPetCache.equipment(slot),
                    EquipmentPetCache.equipmentKnown(slot) ? "" : "lus.hud.equipment.unknown");
        }
        return null;
    }

    public static void renderTooltip(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (PetGrowthHud.tooltip(g, mouseX, mouseY)) return;
        var hover = hovered(g.guiWidth(), g.guiHeight(), mouseX, mouseY);
        if (hover == null) return;
        if (!hover.unknown.isEmpty())
            g.setTooltipForNextFrame(UiText.of(hover.unknown), mouseX, mouseY);
        else if (!hover.item.isEmpty()) ItemTooltipBridge.queue(g, hover.item, mouseX, mouseY);
    }

    public static void screenTooltip(
            net.minecraft.client.gui.screens.Screen screen, GuiGraphicsExtractor g, int x, int y) {
        if (!OrbHudClient.active() || StorageOverlay.active()) return;
        if (screen
                instanceof
                net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> container) {
            var a = (dev.sanctuaryorbs.mixin.AbstractContainerScreenAccessor) container;
            // Do not reveal HUD items hidden under the real container/recipe book.
            if (x >= a.lus$left()
                    && x < a.lus$left() + a.lus$imageWidth()
                    && y >= a.lus$top()
                    && y < a.lus$top() + a.lus$imageHeight()) return;
        } else if (!(screen instanceof net.minecraft.client.gui.screens.ChatScreen)) return;
        renderTooltip(g, x, y);
    }

    /** The editor can explain an unknown observed slot without adding text to normal gameplay. */
    public static void renderEditorTooltip(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        var config = OrbHudClient.config;
        if (config == null || Minecraft.getInstance().player == null) return;
        if (PetGrowthHud.tooltip(g, mouseX, mouseY)) return;
        var layout = layout(config, g.guiWidth(), g.guiHeight());
        if (!layout.enabled(HudComponent.EQUIPMENT)) return;
        var rect = layout.bounds(HudComponent.EQUIPMENT);
        double scale = rect.width() / WIDTH;
        for (int column = 4; column < 9; column++) {
            double x = rect.x() + (3 + column * SLOT_PITCH) * scale, y = rect.y() + 3 * scale;
            if (mouseX < x || mouseX >= x + 16 * scale || mouseY < y || mouseY >= y + 16 * scale)
                continue;
            if (column == petColumn(config.inventoryHud) && !EquipmentPetCache.petKnown()) {
                String name = EquipmentPetCache.petName();
                var text = UiText.of("lus.hud.pet.unknown");
                if (!name.isBlank())
                    text =
                            net.minecraft.network.chat.Component.literal(name)
                                    .append("\n")
                                    .append(text);
                g.setTooltipForNextFrame(text, mouseX, mouseY);
            } else if (column != petColumn(config.inventoryHud)
                    && !EquipmentPetCache.equipmentKnown(
                            equipmentIndex(column, config.inventoryHud))) {
                g.setTooltipForNextFrame(UiText.of("lus.hud.equipment.unknown"), mouseX, mouseY);
            }
            return;
        }
    }

    static int color(int configured) {
        return configured == 0 ? UiTheme.ACCENT : configured | 0xff000000;
    }

    static int alpha(int color, double opacity) {
        return (int) Math.round(Math.clamp(opacity, 0, 1) * 255) << 24 | color & 0xffffff;
    }

    private static ItemStack previewInventory(int slot) {
        if (previewInventory == null)
            previewInventory =
                    new ItemStack[] {
                        new ItemStack(Items.DIAMOND_SWORD),
                        new ItemStack(Items.BOW),
                        new ItemStack(Items.DIAMOND_PICKAXE),
                        new ItemStack(Items.ENCHANTED_BOOK),
                        new ItemStack(Items.ENDER_PEARL, 16),
                        new ItemStack(Items.GOLDEN_APPLE, 4),
                        new ItemStack(Items.DIAMOND, 32),
                        new ItemStack(Items.CHEST),
                        new ItemStack(Items.NETHER_STAR)
                    };
        return previewInventory[slot % previewInventory.length];
    }

    private static ItemStack previewGear(int slot) {
        if (previewGear == null)
            previewGear =
                    new ItemStack[] {
                        new ItemStack(Items.DIAMOND_HELMET),
                        new ItemStack(Items.DIAMOND_CHESTPLATE),
                        new ItemStack(Items.DIAMOND_LEGGINGS),
                        new ItemStack(Items.DIAMOND_BOOTS),
                        new ItemStack(Items.PLAYER_HEAD),
                        new ItemStack(Items.GOLD_NUGGET),
                        new ItemStack(Items.ELYTRA),
                        new ItemStack(Items.LEATHER),
                        new ItemStack(Items.LEAD)
                    };
        return previewGear[slot];
    }
}
