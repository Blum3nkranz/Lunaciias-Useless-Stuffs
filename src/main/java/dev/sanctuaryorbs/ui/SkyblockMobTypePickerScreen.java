package dev.sanctuaryorbs.ui;

import dev.sanctuaryorbs.esp.EspSkyblockMobTypes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.gui.screens.Screen;

/** Searchable scrollable picker for Hypixel SkyBlock Mob Types. */
public final class SkyblockMobTypePickerScreen extends SearchablePickerScreen {
    private final boolean includeAny;

    public SkyblockMobTypePickerScreen(
            Screen parent, boolean includeAny, String selectedId, Consumer<String> onPick) {
        super(
                UiText.of("esp.skyblock_mob_type.picker"),
                parent,
                normalizeInitial(includeAny, selectedId),
                onPick);
        this.includeAny = includeAny;
    }

    private static String normalizeInitial(boolean includeAny, String selectedId) {
        String norm = EspSkyblockMobTypes.normalize(selectedId);
        return norm.isEmpty() ? (includeAny ? EspSkyblockMobTypes.ANY : "undead") : norm;
    }

    @Override
    protected List<Entry> buildEntries(String query) {
        var out = new ArrayList<Entry>();
        for (var opt : EspSkyblockMobTypes.ALL) {
            if (!includeAny && opt.id().isEmpty()) continue;
            String label = EspSkyblockMobTypes.label(opt.id());
            if (!query.isEmpty()
                    && !label.toLowerCase(Locale.ROOT).contains(query)
                    && !opt.id().contains(query)
                    && !opt.zh().contains(query)
                    && !opt.en().toLowerCase(Locale.ROOT).contains(query)) continue;
            String display =
                    opt.puaSymbol() != '\0' ? (opt.puaSymbol() + " " + label) : label;
            out.add(Entry.item(opt.id(), display, 0xff4c3259));
        }
        return out;
    }
}
