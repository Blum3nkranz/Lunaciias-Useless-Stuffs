package dev.sanctuaryorbs.hud;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.component.CustomData;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.ui.FontSizing;
import dev.sanctuaryorbs.ui.NativeUi;
import dev.sanctuaryorbs.ui.UiText;
import dev.sanctuaryorbs.ui.UiTheme;

/** Read-only Pet XP display. Full petInfo stays in the existing persistent item cache. */
public final class PetGrowthHud {
    private static CustomData previousData;
    private static Component previousName;
    private static PetProgress progress = PetProgress.unknown();
    private static PetProgress.ObservedLevel itemLevel = PetProgress.unknownLevel();
    private static final DecimalFormat NUMBER =
            new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.ROOT));
    private static final DecimalFormat PERCENT =
            new DecimalFormat("0.##%", DecimalFormatSymbols.getInstance(Locale.ROOT));

    private PetGrowthHud() {}

    static PetProgress state() {
        var item = EquipmentPetCache.pet();
        var data = item.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        var name = item.getHoverName();
        // Item component values are immutable. No JSON/NBT parsing on unchanged render frames.
        if (data != previousData || name != previousName) {
            String info = data.copyTag().getString("petInfo").orElse("");
            if (data != previousData) progress = PetProgress.parse(info);
            itemLevel = PetProgress.itemLevel(info, name.getString());
            previousData = data;
            previousName = name;
        }
        var observed = EquipmentPetCache.observedPetProgress(data);
        return observed.known() ? observed : progress;
    }

    static boolean fromTab() {
        return EquipmentPetCache.observedPetProgress(
                        EquipmentPetCache.pet()
                                .getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY))
                .known();
    }

    static boolean noPet() {
        return EquipmentPetCache.petKnown() && EquipmentPetCache.pet().isEmpty();
    }

    static boolean maxed() {
        var p = state();
        var observed = EquipmentPetCache.observedPetLevel(previousData);
        if (observed.known()) return observed.maxed();
        return p.known() ? p.maxed() : EquipmentPetCache.petKnown() && itemLevel.maxed();
    }

    static void render(
            GuiGraphicsExtractor g, HudLayout layout, InventoryHudConfig c, boolean demo) {
        var rect = layout.petProgressBounds();
        if (rect == null) return;
        var p = state();
        if (maxed()) return;
        boolean preview = demo && Minecraft.getInstance().player == null;
        float scale = (float) (rect.width() / 12);
        int height = Math.max(8, (int) Math.round(rect.height() / scale));
        int accent = InventoryHudRenderer.color(c.inventoryColor);
        int base =
                InventoryHudRenderer.alpha(
                        UiTheme.mix(UiTheme.BG | 0xff000000, accent, .12f), c.inventoryOpacity);
        g.pose().pushMatrix();
        g.pose().translate((float) rect.x(), (float) rect.y());
        g.pose().scale(scale, scale);
        NativeUi.rounded(g, 0, 0, 12, height, 3, base, false);
        NativeUi.rounded(
                g,
                0,
                0,
                12,
                height,
                3,
                InventoryHudRenderer.alpha(accent, c.inventoryOpacity),
                true);
        int track = InventoryHudRenderer.alpha(UiTheme.CARD | 0xff000000, c.inventoryOpacity);
        g.fill(2, 3, 5, height - 3, track);
        g.fill(7, 3, 10, height - 3, track);
        if (p.known() || preview) {
            bar(g, 2, height, preview ? .64 : p.levelFraction(), accent);
            bar(
                    g,
                    7,
                    height,
                    preview ? .38 : p.totalFraction(),
                    UiTheme.mix(accent, 0xffffffff, .42f));
        } else if (!noPet()) {
            // A small neutral mark distinguishes an unobserved Pet from confirmed empty.
            g.fill(2, height / 2, 5, height / 2 + 1, UiTheme.MUTED);
            g.fill(7, height / 2, 10, height / 2 + 1, UiTheme.MUTED);
        }
        g.pose().popMatrix();
    }

    private static void bar(GuiGraphicsExtractor g, int x, int height, double fraction, int color) {
        int filled = Math.clamp((int) Math.round((height - 6) * fraction), 0, height - 6);
        if (filled > 0) g.fill(x, height - 3 - filled, x + 3, height - 3, color | 0xff000000);
    }

    static void level(GuiGraphicsExtractor g, HudLayout.Rect rect, int column, boolean demo) {
        var p = state();
        boolean preview = demo && Minecraft.getInstance().player == null;
        if (maxed() || !p.known() && !preview) return;
        var font = Minecraft.getInstance().font;
        String label = Integer.toString(preview ? 75 : p.level());
        float textScale =
                Math.min(
                        .8f,
                        Math.min(15f / Math.max(1, font.width(label)), 8f / FontSizing.height(8)));
        float slotScale = (float) (rect.width() / InventoryHudRenderer.WIDTH);
        float right = (float) (rect.x() + (3 + column * 20 + 16) * slotScale),
                bottom = (float) (rect.y() + 19 * slotScale);
        g.pose().pushMatrix();
        g.pose().translate(right, bottom);
        g.pose().scale(slotScale * textScale, slotScale * textScale);
        g.text(font, label, -font.width(label), -FontSizing.height(8), 0xffffffff, true);
        g.pose().popMatrix();
    }

    static boolean tooltip(GuiGraphicsExtractor g, int x, int y) {
        var c = OrbHudClient.config;
        if (c == null || c.inventoryHud.inventoryOverallOpacity <= 0) return false;
        var rect = InventoryHudRenderer.layout(c, g.guiWidth(), g.guiHeight()).petProgressBounds();
        if (rect == null || !rect.contains(x, y)) return false;
        var p = state();
        Component text;
        if (noPet()) text = UiText.of("pet.hud.none");
        else if (!p.known()) text = UiText.of("pet.hud.unknown");
        else {
            boolean current = x < rect.x() + rect.width() / 2;
            String name = EquipmentPetCache.petName();
            var result =
                    Component.literal(name.isBlank() ? p.type() : name)
                            .append("\n")
                            .append(UiText.of("pet.hud.level"))
                            .append(": " + p.level() + " / " + p.maxLevel())
                            .append("\n");
            if (current) {
                result.append(UiText.of("pet.hud.current")).append(": ");
                if (p.maxed()) result.append(UiText.of("pet.hud.maxed"));
                else
                    result.append(
                            NUMBER.format(p.levelXp())
                                    + " / "
                                    + NUMBER.format(p.levelRequiredXp())
                                    + " XP ("
                                    + PERCENT.format(p.levelFraction())
                                    + ")");
            } else {
                result.append(UiText.of("pet.hud.total"))
                        .append(
                                ": "
                                        + NUMBER.format(p.totalXp())
                                        + " / "
                                        + NUMBER.format(p.maxXp())
                                        + " XP ("
                                        + PERCENT.format(p.totalFraction())
                                        + ")")
                        .append("\n")
                        .append(UiText.of("pet.hud.remaining"))
                        .append(": " + NUMBER.format(p.remainingXp()) + " XP");
            }
            text =
                    result.append("\n")
                            .append(UiText.of(fromTab() ? "pet.hud.tab" : "pet.hud.cached"));
        }
        var font = Minecraft.getInstance().font;
        g.setTooltipForNextFrame(
                font, font.split(text, Math.max(40, Math.min(260, g.guiWidth() - 16))), x, y);
        return true;
    }
}
