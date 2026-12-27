package dev.sanctuaryorbs.ui;

import dev.sanctuaryorbs.esp.EspLocation;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.gui.screens.Screen;

/** Searchable scrollable picker for Skyblocker-aligned worlds and Odin-aligned Dungeon phases. */
public final class LocationPickerScreen extends SearchablePickerScreen {
    private final boolean includeAny;

    public LocationPickerScreen(
            Screen parent, boolean includeAny, String selectedId, Consumer<String> onPick) {
        super(
                UiText.of("esp.location.picker"),
                parent,
                (selectedId == null || selectedId.isBlank())
                        ? (includeAny ? EspLocation.ANY : "hub")
                        : selectedId,
                onPick);
        this.includeAny = includeAny;
    }

    @Override
    protected List<Entry> buildEntries(String query) {
        var worlds = new ArrayList<Entry>();
        var phases = new ArrayList<Entry>();
        for (var opt : EspLocation.OPTIONS) {
            if (!includeAny && EspLocation.ANY.equals(opt.id())) continue;
            String label = EspLocation.label(opt.id());
            if (!query.isEmpty()
                    && !label.toLowerCase(Locale.ROOT).contains(query)
                    && !opt.id().toLowerCase(Locale.ROOT).contains(query)) continue;
            var entry =
                    Entry.item(opt.id(), label, opt.dungeonPhase() ? 0xff2b5946 : 0xff2d4e66);
            if (opt.dungeonPhase()) phases.add(entry);
            else worlds.add(entry);
        }
        var out = new ArrayList<Entry>();
        if (!worlds.isEmpty()) {
            out.add(Entry.header(UiText.of("esp.location.group.worlds").getString()));
            out.addAll(worlds);
        }
        if (!phases.isEmpty()) {
            out.add(Entry.header(UiText.of("esp.location.group.dungeon").getString()));
            out.addAll(phases);
        }
        return out;
    }
}
