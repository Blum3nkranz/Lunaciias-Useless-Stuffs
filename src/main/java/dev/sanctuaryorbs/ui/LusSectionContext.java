package dev.sanctuaryorbs.ui;

import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.core.DiscoveryConfig;
import dev.sanctuaryorbs.esp.EspConfig;
import dev.sanctuaryorbs.hud.HudTextSettings;
import dev.sanctuaryorbs.hud.NotificationConfig;
import dev.sanctuaryorbs.hud.NotificationHud;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Shared DSL and host callbacks passed to every LUS settings section builder. */
final class LusSectionContext {
    final LusScreen screen;
    final Minecraft minecraft;
    final Font font;
    final EspConfig.Rule rule;
    private final Supplier<LusSettingsList> activeRows;
    private final Supplier<SectionViewState> activeViewState;
    private final Runnable onChanged;
    private final Runnable onRefresh;
    private final Consumer<Screen> onNavigate;
    private final Consumer<Screen> onOpenSubScreen;
    private final Runnable onOpenHudEditor;
    private final BiConsumer<KeyMapping, UiTheme.FlatButton> onBeginBinding;

    LusSectionContext(
            LusScreen screen,
            Minecraft minecraft,
            Font font,
            EspConfig.Rule rule,
            Supplier<LusSettingsList> activeRows,
            Supplier<SectionViewState> activeViewState,
            Runnable onChanged,
            Runnable onRefresh,
            Consumer<Screen> onNavigate,
            Consumer<Screen> onOpenSubScreen,
            Runnable onOpenHudEditor,
            BiConsumer<KeyMapping, UiTheme.FlatButton> onBeginBinding) {
        this.screen = screen;
        this.minecraft = minecraft;
        this.font = font;
        this.rule = rule;
        this.activeRows = activeRows;
        this.activeViewState = activeViewState;
        this.onChanged = onChanged;
        this.onRefresh = onRefresh;
        this.onNavigate = onNavigate;
        this.onOpenSubScreen = onOpenSubScreen;
        this.onOpenHudEditor = onOpenHudEditor;
        this.onBeginBinding = onBeginBinding;
    }

    LusSettingsList rows() {
        return activeRows.get();
    }

    SectionViewState viewState() {
        return activeViewState.get();
    }

    void changed() {
        onChanged.run();
    }

    void refresh() {
        onRefresh.run();
    }

    void navigate(Screen next) {
        onNavigate.accept(next);
    }

    void openSubScreen(Screen next) {
        onOpenSubScreen.accept(next);
    }

    void openHudEditor() {
        onOpenHudEditor.run();
    }

    static UiTheme.FlatButton flat(String key, Runnable action) {
        return new UiTheme.FlatButton(UiText.of(key), action);
    }

    static Component state(boolean on) {
        return UiText.of(on ? "lus.on" : "lus.off");
    }

    LusSettingsList.Slider slider(
            double min,
            double max,
            DoubleSupplier getter,
            DoubleConsumer setter,
            DoubleFunction<String> format) {
        return new LusSettingsList.Slider(font, min, max, getter, setter, format);
    }

    LusSettingsList.Row add(String key, Component label, List<AbstractWidget> widgets) {
        return rows().add(key, label, widgets);
    }

    void addBlock(LusSettingsList.Row row, int height) {
        rows().addBlock(row, height);
    }

    LusSettingsList.Row newRow(String key, Component label, List<AbstractWidget> widgets) {
        LusSettingsList list = rows();
        return list.new Row(list, key, label, widgets);
    }

    void heading(String key) {
        rows().heading(key);
    }

    void collapsibleHeading(String key, boolean expanded, Runnable onToggle) {
        rows().collapsibleHeading(key, expanded, onToggle);
    }

    void tabBar(List<UiTheme.FlatButton> tabs) {
        rows().tabBar(tabs);
    }

    void actionPair(String keyA, UiTheme.FlatButton a, String keyB, UiTheme.FlatButton b) {
        rows().actionPair(keyA, a, keyB, b);
    }

    void warning(String key) {
        rows().warning(key);
    }

    void note(String key) {
        rows().note(key);
    }

    UiTheme.ToggleButton toggle(String key, BooleanSupplier value, Runnable action) {
        var b =
                new UiTheme.ToggleButton(
                        value,
                        () -> {
                            action.run();
                            if (key.startsWith("esp.")) changed();
                            OrbHudClient.config.save();
                            if (!key.equals("esp.enabled")) {
                                String title =
                                        UiText.of(
                                                        key.equals("orbhud.enabled")
                                                                ? "lus.feature"
                                                                : key.equals("leap.enabled")
                                                                        ? "leap.title"
                                                                        : key)
                                                .getString();
                                if (rule != null) title = rule.name + " · " + title;
                                NotificationHud.showNamed(title, value.getAsBoolean());
                            }
                        });
        rows().add(key, UiText.of(key), List.of(b));
        return b;
    }

    void notificationDuration(String id) {
        if (!NotificationConfig.MODULES.contains(id)) return;
        var c = OrbHudClient.config.notifications;
        var s =
                slider(
                        1,
                        60,
                        () -> c.duration(id),
                        v -> c.seconds.put(id, (int) Math.round(v)),
                        v -> Math.round(v) + " s");
        s.keyboardStep = 1;
        s.setTooltip(Tooltip.create(UiText.of("notifications.duration_hint")));
        rows().add(
                "notifications.duration." + id,
                UiText.of("notifications.duration." + id),
                List.of(s));
    }

    void milliseconds(String key, IntSupplier get, IntConsumer set) {
        var s =
                slider(
                        0,
                        5000,
                        () -> get.getAsInt(),
                        v -> set.accept((int) Math.round(v)),
                        v -> Math.round(v) + " ms");
        s.keyboardStep = 50;
        rows().add(key, UiText.of(key), List.of(s));
    }

    void integerSetting(
            String key, int min, int max, IntSupplier get, IntConsumer set, String suffix) {
        var s =
                slider(
                        min,
                        max,
                        () -> get.getAsInt(),
                        v -> set.accept((int) Math.round(v)),
                        v -> Math.round(v) + suffix);
        s.keyboardStep = 1;
        rows().add(key, UiText.of(key), List.of(s));
    }

    void percentSetting(
            String key, double min, double max, DoubleSupplier getter, DoubleConsumer setter) {
        var s =
                slider(
                        min,
                        max,
                        getter,
                        v -> setter.accept(Math.round(v * 100) / 100d),
                        v -> Math.round(v * 100) + "%");
        s.keyboardStep = .01;
        rows().add(key, UiText.of(key), List.of(s));
    }

    void pixelSetting(String key, double max, DoubleSupplier getter, DoubleConsumer setter) {
        var s =
                slider(
                        0,
                        max,
                        getter,
                        v -> setter.accept(Math.round(v)),
                        v -> Math.round(v) + " px");
        s.keyboardStep = 1;
        rows().add(key, UiText.of(key), List.of(s));
    }

    void textSize(String key, DoubleSupplier getter, DoubleConsumer setter) {
        rows().add(
                key,
                UiText.of(key),
                List.of(
                        slider(
                                HudTextSettings.MIN_SCALE,
                                HudTextSettings.MAX_SCALE,
                                getter,
                                v -> setter.accept(Math.round(v * 100) / 100d),
                                v -> Math.round(v * 100) + "%")));
    }

    void colorSetting(String key, int color, IntConsumer accept) {
        var button =
                new UiTheme.FlatButton(
                        Component.literal(EspConfig.color(color)),
                        () -> navigate(new ColorPickerScreen(screen, color, accept)));
        button.swatch = color;
        rows().add(key, UiText.of(key), List.of(button));
    }

    void colorSettingWithThemeReset(
            String key, String themeKey, int color, IntConsumer accept, Runnable resetToTheme) {
        var button =
                new UiTheme.FlatButton(
                        Component.literal(EspConfig.color(color)),
                        () -> navigate(new ColorPickerScreen(screen, color, accept)));
        button.swatch = color;
        var reset = new UiTheme.FlatButton(Component.literal("↺"), resetToTheme);
        reset.setTooltip(Tooltip.create(UiText.of(themeKey)));
        var row = rows().add(key, UiText.of(key), List.of(button, reset));
        row.secondaryKey = themeKey;
    }

    void liveStatus(String key, Supplier<String> get) {
        var row = newRow(key, null, List.of());
        row.liveLabel = get;
        addBlock(row, 30);
    }

    void bindingSetting(String label, String keyId) {
        var key = KeyMapping.get(keyId);
        var button = new UiTheme.FlatButton[1];
        button[0] =
                new UiTheme.FlatButton(
                        key.getTranslatedKeyMessage(),
                        () -> onBeginBinding.accept(key, button[0]));
        button[0].setTooltip(Tooltip.create(UiText.of("ui.bind.hint")));
        rows().add(label, UiText.of(label), List.of(button[0]));
    }

    void discoveryOverride(String prefix, BooleanSupplier value, Runnable change) {
        var button =
                new UiTheme.ToggleButton(
                        value,
                        () -> {
                            change.run();
                            refresh();
                            OrbHudClient.config.save();
                            NotificationHud.show(
                                    prefix + ".discovery_override", value.getAsBoolean());
                        });
        rows().add(prefix + ".discovery_override", UiText.of("discovery.override"), List.of(button));
    }

    void discoverySettings(String prefix, DiscoveryConfig config) {
        if (prefix.equals("esp")) rows().warning("esp.coordinate_warning");
        var send =
                new UiTheme.ToggleButton(
                        () -> config.sendCoordinates,
                        () -> {
                            config.sendCoordinates = !config.sendCoordinates;
                            NotificationHud.show(prefix + ".send_coords", config.sendCoordinates);
                        });
        rows().add(prefix + ".send_coords", UiText.of("discovery.send"), List.of(send));
        var channel =
                new UiTheme.FlatButton(
                        UiText.of(config.channel.key()),
                        () -> {
                            config.channel = config.channel.next();
                            refresh();
                        });
        rows().add(prefix + ".coords_channel", UiText.of("discovery.channel"), List.of(channel));
        var local =
                new UiTheme.ToggleButton(
                        () -> config.localCoordinates,
                        () -> {
                            config.localCoordinates = !config.localCoordinates;
                            NotificationHud.show(prefix + ".local_coords", config.localCoordinates);
                        });
        rows().add(prefix + ".local_coords", UiText.of("discovery.local"), List.of(local));
    }

    EditBox input(
            String initial, int max, Predicate<String> valid, Consumer<String> setter, String key) {
        var box = new UiTheme.RoundedEditBox(font, 140, 20, UiText.of(key));
        box.setMaxLength(max);
        box.setValue(initial == null ? "" : initial);
        box.setResponder(s -> {
            boolean ok = valid.test(s);
            box.setTextColor(ok ? UiTheme.TEXT : 0xffff8888);
            box.setTooltip(ok ? null : Tooltip.create(UiText.of("ui.invalid_draft")));
            if (ok) {
                setter.accept(s);
                if (key.startsWith("esp.")) changed();
            }
        });
        return box;
    }
}
