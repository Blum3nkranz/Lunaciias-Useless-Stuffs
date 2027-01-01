package dev.sanctuaryorbs.ui;

import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.esp.ConditionModules;
import dev.sanctuaryorbs.esp.EspConfig;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.gui.screens.Screen;

/** Searchable picker listing existing Custom ESP rule groups plus ungrouped. */
public final class EspGroupPickerScreen extends SearchablePickerScreen {
    public EspGroupPickerScreen(Screen parent, String selectedGroup, Consumer<String> onPick) {
        super(
                UiText.of("esp.rule_group.picker"),
                parent,
                EspConfig.normalizeGroup(selectedGroup),
                onPick);
    }

    @Override
    protected List<Entry> buildEntries(String query) {
        var out = new ArrayList<Entry>();
        String ungrouped = UiText.of("esp.group.ungrouped").getString();
        if (query.isEmpty()
                || ungrouped.toLowerCase(Locale.ROOT).contains(query)
                || "ungrouped".contains(query)
                || "none".contains(query)) {
            out.add(Entry.item("", ungrouped, 0xff3b3b4a));
        }
        var names = new LinkedHashSet<>(ConditionModules.groupNames(OrbHudClient.config.esp));
        for (String name : names) {
            if (!query.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(query)) continue;
            out.add(Entry.item(name, name, 0xff2b4e5a));
        }
        return out;
    }
}
