package dev.sanctuaryorbs.hud;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import dev.sanctuaryorbs.core.BuildEdition;

public final class NotificationConfig {
    public static final List<String> MODULES =
            List.of(
                            "hud",
                            "esp",
                            "scoreboard",
                            "motionblur",
                            "leap",
                            "fishing",
                            "hollows",
                            "corpses",
                            "hoppity",
                            "wolfslayer",
                            "screens",
                            "fonts",
                            "clickgui")
                    .stream()
                    .filter(BuildEdition::feature)
                    .toList();
    public int maxVisible = 3;
    public Map<String, Integer> seconds = new LinkedHashMap<>();

    public NotificationConfig() {
        normalize();
    }

    public void normalize() {
        maxVisible = Math.clamp(maxVisible, 1, 7);
        if (seconds == null) seconds = new LinkedHashMap<>();
        for (String id : MODULES) {
            Integer value = seconds.get(id);
            seconds.put(id, value == null ? 10 : Math.clamp(value, 1, 60));
        }
    }

    // Retain the old map for config compatibility; ClickGUI now owns the shared duration.
    public int duration(String module) {
        Integer value = seconds.get("clickgui");
        return value == null ? 10 : Math.clamp(value, 1, 60);
    }
}
