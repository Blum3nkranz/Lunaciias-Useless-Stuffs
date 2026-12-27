package dev.sanctuaryorbs.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class UiReuseTest {
    @Test
    void nativeUiHitRespectsHalfOpenBoundsAndNonPositiveDimensions() {
        assertTrue(NativeUi.hit(10, 20, 10, 20, 30, 40));
        assertTrue(NativeUi.hit(39.99, 59.99, 10, 20, 30, 40));
        assertFalse(NativeUi.hit(40, 20, 10, 20, 30, 40));
        assertFalse(NativeUi.hit(10, 60, 10, 20, 30, 40));
        assertFalse(NativeUi.hit(9.99, 20, 10, 20, 30, 40));
        assertFalse(NativeUi.hit(10, 20, 10, 20, 0, 40));
        assertFalse(NativeUi.hit(10, 20, 10, 20, 30, -5));
    }

    @Test
    void uiTextFallsBackSafelyWithoutMinecraftClient() {
        assertFalse(UiText.isZh());
        assertEquals("English", UiText.pick("中文", "English"));
    }

    @Test
    void sectionRegistryCoversCategoriesAndTranslations() {
        Set<String> allFeatures = new HashSet<>();
        for (var group : LusSectionRegistry.CATEGORY_FEATURES) {
            for (String id : group) {
                assertTrue(allFeatures.add(id), "Duplicate feature id: " + id);
                String key = LusSectionRegistry.sectionKey(id);
                assertNotNull(key);
                assertFalse(key.isBlank());
                String en = UiStrings.text(UiLanguage.EN_US, "en_us", key);
                String zh = UiStrings.text(UiLanguage.ZH_CN, "zh_cn", key);
                assertNotEquals(key, en, "Missing EN translation for " + id + " -> " + key);
                assertNotEquals(key, zh, "Missing ZH translation for " + id + " -> " + key);
            }
        }
        assertFalse(allFeatures.isEmpty());
        for (String id : allFeatures) {
            int reserve = LusSectionRegistry.featureReserve(id);
            assertEquals(LusSectionRegistry.toggleable(id) ? 49 : 27, reserve, id);
        }
    }
}
