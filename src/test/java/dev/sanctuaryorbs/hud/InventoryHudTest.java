package dev.sanctuaryorbs.hud;

import com.google.gson.Gson;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.core.RarityBackgroundBridge;
import dev.sanctuaryorbs.ui.SettingsSearch;
import dev.sanctuaryorbs.ui.UiOpacity;

class InventoryHudTest {
    @Test
    void oldConfigDefaultsOffAndPresentationSettingsRoundTrip() {
        var gson = new Gson();
        var c = gson.fromJson("{}", InventoryHudConfig.class);
        assertFalse(c.enabled);
        assertFalse(c.equipment);
        assertFalse(c.replaceHotbar);
        assertEquals(1, c.inventoryScale);
        assertEquals(.6, c.inventoryOpacity);
        assertEquals(0, c.inventoryColor);
        assertEquals(1, c.inventoryOverallOpacity);
        c.enabled = c.equipment = c.replaceHotbar = true;
        c.inventoryColor = 0xff12ab34;
        c.hotbarColor = 0xff987654;
        c.inventoryOpacity = .35;
        c.hotbarOpacity = .9;
        c.inventoryScale = 1.4;
        c.hotbarScale = .7;
        c.inventoryOverallOpacity = .42;
        var loaded = gson.fromJson(gson.toJson(c), InventoryHudConfig.class);
        loaded.normalize();
        assertTrue(loaded.enabled && loaded.equipment && loaded.replaceHotbar);
        assertEquals(c.inventoryColor, loaded.inventoryColor);
        assertEquals(c.hotbarColor, loaded.hotbarColor);
        assertEquals(.35, loaded.inventoryOpacity);
        assertEquals(.9, loaded.hotbarOpacity);
        assertEquals(1.4, loaded.inventoryScale);
        assertEquals(.7, loaded.hotbarScale);
        assertEquals(.42, loaded.inventoryOverallOpacity);
    }

    @Test
    void malformedAndExtremePresentationValuesStayUsable() {
        var c = new InventoryHudConfig();
        c.inventoryOpacity = Double.NaN;
        c.hotbarOpacity = 2;
        c.inventoryScale = Double.NEGATIVE_INFINITY;
        c.hotbarScale = .01;
        c.inventoryColor = 0x123456;
        c.inventoryOverallOpacity = Double.NaN;
        c.normalize();
        assertEquals(.6, c.inventoryOpacity);
        assertEquals(1, c.hotbarOpacity);
        assertEquals(1, c.inventoryOverallOpacity);
        assertEquals(1, c.inventoryScale);
        assertEquals(.5, c.hotbarScale);
        assertEquals(0xff123456, c.inventoryColor);
        c.inventoryOpacity = -1;
        c.hotbarScale = 9;
        c.inventoryScale = 0;
        c.normalize();
        assertEquals(0, c.inventoryOpacity);
        assertEquals(2, c.hotbarScale);
        assertEquals(.5, c.inventoryScale);
        c.inventoryOverallOpacity = -1;
        c.normalize();
        assertEquals(0, c.inventoryOverallOpacity);
        c.inventoryOverallOpacity = 2;
        c.normalize();
        assertEquals(1, c.inventoryOverallOpacity);
    }

    @Test
    void overallOpacitySearchAndPremultipliedItemTint() {
        for (String query : new String[] {"背包 整体透明度", "Inventory overall opacity"})
            assertTrue(
                    SettingsSearch.find(new OrbConfig(), query).stream()
                            .anyMatch(e -> e.key().equals("hud.inventory.overall_opacity")));
        double old = UiOpacity.multiply(.5);
        try {
            assertEquals(0x80808080, UiOpacity.itemTint());
            assertEquals(0x40ffffff, UiOpacity.color(0x80ffffff));
        } finally {
            UiOpacity.restore(old);
        }
        assertEquals(0xffffffff, UiOpacity.itemTint());
    }

    @Test
    void oneProviderDrawsAndFallbackRespectsIndependentHotbarSetting() {
        var dev = new FakeProvider();
        var noamm = new FakeProvider();
        render(dev, noamm, false);
        assertEquals(1, dev.draws);
        assertEquals(0, noamm.draws);
        dev.enabled = false;
        render(dev, noamm, false);
        assertEquals(1, noamm.draws);
        dev.enabled = true;
        dev.hotbar = false;
        render(dev, noamm, true);
        assertEquals(2, noamm.draws);
        noamm.hotbar = false;
        render(dev, noamm, true);
        assertEquals(1, dev.draws);
        assertEquals(2, noamm.draws);
        // Disabling a provider's hotbar option does not remove its inventory/equipment backgrounds.
        render(dev, noamm, false);
        assertEquals(2, dev.draws);
        assertEquals(2, noamm.draws);
    }

    @Test
    void incompatibleProviderIsTriedOnceAndDoesNotBreakOtherProvider() {
        var dev = new FakeProvider();
        var noamm = new FakeProvider();
        dev.fail = true;
        render(dev, noamm, false);
        render(dev, noamm, false);
        assertEquals(1, dev.draws);
        assertEquals(2, noamm.draws);
        render(null, noamm, false);
        assertEquals(3, noamm.draws);
        render(null, null, false);
    }

    private static void render(FakeProvider a, FakeProvider b, boolean hotbar) {
        RarityBackgroundBridge.drawPreferred(a, b, null, null, 231, 117, hotbar);
    }

    private static final class FakeProvider extends RarityBackgroundBridge.Provider {
        boolean enabled = true, hotbar = true, fail;
        int draws;

        FakeProvider() {
            super("test fixture");
        }

        public boolean enabled(boolean onHotbar) {
            return enabled && (!onHotbar || hotbar);
        }

        public void render(GuiGraphicsExtractor g, ItemStack item, int x, int y) {
            assertEquals(231, x);
            assertEquals(117, y);
            draws++;
            if (fail) throw new IllegalStateException("unsupported optional provider");
        }
    }
}
