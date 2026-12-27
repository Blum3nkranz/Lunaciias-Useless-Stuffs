package dev.sanctuaryorbs.ui;

import dev.sanctuaryorbs.esp.EspMobTypes;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.function.Consumer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

/** Searchable scrollable picker for Custom ESP mobtype matching. */
public final class MobTypePickerScreen extends SearchablePickerScreen {
    private final boolean includeAny;

    public MobTypePickerScreen(
            Screen parent, boolean includeAny, String selectedId, Consumer<String> onPick) {
        super(
                UiText.of("esp.mob_type.picker"),
                parent,
                EspMobTypes.normalize(selectedId).isEmpty()
                        ? (includeAny ? EspMobTypes.ANY : "minecraft:zombie")
                        : EspMobTypes.normalize(selectedId),
                onPick);
        this.includeAny = includeAny;
    }

    @Override
    protected List<Entry> buildEntries(String query) {
        var commonList = new ArrayList<Entry>();
        var commonIds = new HashSet<String>();
        for (var opt : EspMobTypes.COMMON) {
            if (!includeAny && opt.id().isEmpty()) continue;
            commonIds.add(opt.id());
            String label = EspMobTypes.label(opt.id());
            if (!query.isEmpty()
                    && !label.toLowerCase(Locale.ROOT).contains(query)
                    && !opt.id().contains(query)) continue;
            commonList.add(Entry.item(opt.id(), label, 0xff2b5946));
        }

        var allOthers = new ArrayList<Entry>();
        var regKeys = new TreeSet<String>();
        for (Identifier key : BuiltInRegistries.ENTITY_TYPE.keySet()) {
            regKeys.add(key.toString());
        }
        for (String id : regKeys) {
            if (commonIds.contains(id)) continue;
            if (!query.isEmpty() && !id.toLowerCase(Locale.ROOT).contains(query)) continue;
            allOthers.add(Entry.item(id, id, 0xff2d4e66));
        }

        var out = new ArrayList<Entry>();
        if (!commonList.isEmpty()) {
            out.add(Entry.header(UiText.of("esp.mob_type.group.common").getString()));
            out.addAll(commonList);
        }
        if (!allOthers.isEmpty()) {
            out.add(Entry.header(UiText.of("esp.mob_type.group.all").getString()));
            out.addAll(allOthers);
        }
        return out;
    }
}
