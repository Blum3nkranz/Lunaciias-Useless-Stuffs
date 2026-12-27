package dev.sanctuaryorbs.ui;

import java.util.*;
import java.util.function.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.adventure.AdventureConfig;
import dev.sanctuaryorbs.adventure.AdventureFeatures;
import dev.sanctuaryorbs.adventure.HoppityEggs;
import dev.sanctuaryorbs.chat.ChatHistoryScreen;
import dev.sanctuaryorbs.core.BuildEdition;
import dev.sanctuaryorbs.core.ConfigShareCodec;
import dev.sanctuaryorbs.core.DiscoveryConfig;
import dev.sanctuaryorbs.core.UpdateChecker;
import dev.sanctuaryorbs.esp.ConditionModules;
import dev.sanctuaryorbs.esp.CustomEsp;
import dev.sanctuaryorbs.esp.EspCondition;
import dev.sanctuaryorbs.esp.EspConfig;
import dev.sanctuaryorbs.esp.EspLocation;
import dev.sanctuaryorbs.esp.EspMobTypes;
import dev.sanctuaryorbs.esp.EspPresets;
import dev.sanctuaryorbs.esp.EspShortcut;
import dev.sanctuaryorbs.esp.EspSkyblockMobTypes;
import dev.sanctuaryorbs.fishing.FishingHelper;
import dev.sanctuaryorbs.greenhouse.GreenhouseScreen;
import dev.sanctuaryorbs.hud.HudComponent;
import dev.sanctuaryorbs.hud.HudEditorScreen;
import dev.sanctuaryorbs.hud.HudSettingsLayout;
import dev.sanctuaryorbs.hud.HudTextSettings;
import dev.sanctuaryorbs.hud.InventoryHudConfig;
import dev.sanctuaryorbs.hud.NotificationConfig;
import dev.sanctuaryorbs.hud.NotificationHud;
import dev.sanctuaryorbs.hud.OrbRenderer;
import dev.sanctuaryorbs.hud.ScoreboardConfig;
import dev.sanctuaryorbs.input.BetterInput;
import dev.sanctuaryorbs.input.BetterInputConfig;
import dev.sanctuaryorbs.input.BetterInputLogic;
import dev.sanctuaryorbs.mining.CorpseIdentity;
import dev.sanctuaryorbs.mining.MineshaftCorpses;
import dev.sanctuaryorbs.slayer.WolfSlayerConfig;
import dev.sanctuaryorbs.slayer.WolfSlayerHelper;
import dev.sanctuaryorbs.storage.ContainerFeatures;
import dev.sanctuaryorbs.storage.InventorySearch;
import dev.sanctuaryorbs.storage.InventorySearchConfig;
import dev.sanctuaryorbs.storage.StorageConfig;
// #if CHEAT
import dev.sanctuaryorbs.automation.AutoClicker;
import dev.sanctuaryorbs.automation.AutoClickerConfig;
import dev.sanctuaryorbs.automation.AutoExperiments;
import dev.sanctuaryorbs.automation.ExperimentConfig;
import dev.sanctuaryorbs.automation.ExperimentSettingsLayout;
import dev.sanctuaryorbs.automation.RareRewardScreen;
import dev.sanctuaryorbs.dungeon.CloseChestConfig;
import dev.sanctuaryorbs.dungeon.LeapConfig;
import dev.sanctuaryorbs.dungeon.ManualLeap;
import dev.sanctuaryorbs.fishing.AutoFishing;
import dev.sanctuaryorbs.fishing.ReelPlanScreen;
import dev.sanctuaryorbs.mining.HollowsPatterns;
import dev.sanctuaryorbs.mining.HollowsScanner;

// #endif

/** A shared sidebar shell, global search, and Scratch-style condition workspace. */
public class LusScreen extends Screen {
    private final String section;
    private final EspConfig.Rule rule;
    private final boolean blocks;
    private final String focusKey;
    private Rows rows;
    private EditBox search;
    private int left, top, panelWidth, panelHeight, side, contentX, contentWidth, navHeight = 22;
    private double savedScroll;
    private static final List<String> CATEGORY_KEYS =
            List.of(
                    "dropdown.general",
                    "dropdown.automation",
                    "dropdown.dungeon",
                    "dropdown.inventory",
                    "dropdown.visual",
                    "dropdown.client");
    private static final List<List<String>> CATEGORY_FEATURES =
            List.of(
                            List.of(
                                    "wolfslayer",
                                    "fishing",
                                    "hollows",
                                    "corpses",
                                    "hoppity",
                                    "greenhouse",
                                    "blueprint",
                                    "betterinput"),
                            List.of("experiments", "leftclicker", "rightclicker"),
                            List.of("leap", "closechest"),
                            List.of("itemlist", "storage", "search", "invbuttons"),
                            List.of("hud", "esp", "scoreboard", "motionblur", "itemcustomize"),
                            List.of("screens", "chathistory", "clickgui"))
                    .stream()
                    .map(ids -> ids.stream().filter(BuildEdition::feature).toList())
                    .toList();
    private final List<SidebarGroup> sidebarGroups = new ArrayList<>();
    private final Set<GuiEventListener> sidebarButtons =
            Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<String> foldedSidebar = new HashSet<>();
    private double sidebarScroll;
    private boolean dropdownLayout, dropdownHome, dropdownInitialized;
    private UiMotion motion;
    private final List<CategoryPanel> categories = new ArrayList<>();
    private final List<FloatingWindow> windows = new ArrayList<>();
    private FloatingWindow movingWindow;
    private CategoryPanel movingCategory;
    private boolean resizingWindow;
    private double dragOffsetX, dragOffsetY;
    private UiTheme.FlatButton dropdownDone;
    private UiTheme.FlatButton hudEditorButton;
    private String restoredSearch = "";
    private String confirmResetSection = "";
    private boolean focusRevealed;
    private final SectionViewState viewState = new SectionViewState();
    private FloatingWindow buildingWindow;
    private net.minecraft.client.KeyMapping captureKey;
    private UiTheme.FlatButton captureButton;
    private final Set<EspCondition> collapsed = Collections.newSetFromMap(new IdentityHashMap<>());
    private EspCondition selectedGroup;
    private EspCondition dragged, dragParent;
    private EspCondition.Type draggedType;
    private double pressX, pressY;
    private boolean moved;
    private String dragMessage = "";
    private final List<PaletteHit> paletteHits = new ArrayList<>();
    private final List<NodeHit> nodeHits = new ArrayList<>();

    private record PaletteHit(int x, int y, int w, int h, EspCondition.Type type) {}

    private record NodeHit(
            int x, int y, int w, int h, EspCondition node, EspCondition parent, boolean slot) {}

    public LusScreen() {
        this("hud", null, false, "");
        dropdownHome = true;
    }

    public LusScreen(String section, EspConfig.Rule rule, boolean blocks, String focusKey) {
        super(Component.literal("Lunaciia's Useless Stuffs · " + BuildEdition.NAME));
        this.section =
                !BuildEdition.feature(section)
                        ? "hud"
                        : section.equals("general") ? "clickgui" : section;
        this.rule = rule;
        this.blocks = blocks && rule != null && !rule.simpleMode;
        this.focusKey = focusKey;
    }

    @Override
    protected void init() {
        if (motion == null) motion = new UiMotion(System.nanoTime());
        finishBinding(null);
        UiTheme.apply();
        dropdownLayout =
                rule == null && OrbHudClient.config.clickGui.style == ClickGuiConfig.Style.DROPDOWN;
        if (dropdownLayout) {
            initDropdown();
            return;
        }
        panelWidth = Math.min(780, width - 16);
        panelHeight = Math.min(480, height - 16);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        side = panelWidth < 440 ? 88 : 116;
        contentX = left + side + 12;
        contentWidth = panelWidth - side - 24;
        navHeight = FontSizing.height(20);
        initSidebar();
        int searchY = top + 32 + FontSizing.extraHeight() / 2;
        initEditorButton(contentX, searchY, FontSizing.height(20));
        search =
                new UiTheme.RoundedEditBox(
                        font,
                        contentX + 28,
                        searchY,
                        contentWidth - 28,
                        FontSizing.height(20),
                        UiText.of("ui.search"));
        search.setMaxLength(120);
        search.setHint(UiText.of("ui.search"));
        search.setValue(restoredSearch);
        addRenderableWidget(search);
        int extra = blocks ? 80 : 0;
        rows =
                addRenderableWidget(
                        new Rows(
                                contentX,
                                top + 60 + FontSizing.extraHeight() * 2 + extra,
                                contentWidth,
                                panelHeight - 72 - FontSizing.extraHeight() * 2 - extra));
        search.setResponder(s -> {
            cancelDrag();
            populate();
        });
        if (blocks) {
            ConditionModules.root(rule);
            selectedGroup = rule.condition;
        }
        if (!focusRevealed && !focusKey.isEmpty()) viewState.applyFocus(section, focusKey);
        populate();
        rows.setScrollAmount(savedScroll);
        if (!focusRevealed && !focusKey.isEmpty())
            rows.reveal(SectionViewState.revealKey(section, focusKey));
        focusRevealed = true;
    }

    private final class SidebarGroup {
        final String key;
        final List<UiTheme.FlatButton> items = new ArrayList<>();
        UiTheme.FlatButton header;
        double from, target;
        long started;
        int bodyTop, bodyBottom;

        SidebarGroup(String key) {
            this.key = key;
            from = target = foldedSidebar.contains(key) ? 0 : 1;
        }

        double amount(long now) {
            double t = Math.clamp((now - started) / 160_000_000d, 0, 1);
            return from + (target - from) * (1 - Math.pow(1 - t, 3));
        }

        void toggle() {
            long now = System.nanoTime();
            from = amount(now);
            target = target == 0 ? 1 : 0;
            started = now;
            if (target == 0) foldedSidebar.add(key);
            else foldedSidebar.remove(key);
            layoutSidebar(now);
        }
    }

    private void initSidebar() {
        sidebarGroups.clear();
        sidebarButtons.clear();
        for (int i = 0; i < CATEGORY_KEYS.size(); i++) {
            if (CATEGORY_FEATURES.get(i).isEmpty()) continue;
            var group = new SidebarGroup(CATEGORY_KEYS.get(i));
            group.header = flat(group.key, group::toggle);
            group.header.hierarchyHeader = true;
            sidebarButtons.add(group.header);
            addRenderableWidget(group.header);
            for (String id : CATEGORY_FEATURES.get(i)) {
                var button = flat(sectionKey(id), () -> navigateFeature(id, null, ""));
                button.selected = section.equals(id);
                button.setTooltip(Tooltip.create(UiText.of(sectionKey(id))));
                group.items.add(button);
                sidebarButtons.add(button);
                addRenderableWidget(button);
            }
            sidebarGroups.add(group);
        }
        layoutSidebar(System.nanoTime());
    }

    private int sidebarTop() {
        return top + Math.max(53, 34 + FontSizing.height(14));
    }

    private int sidebarBottom() {
        return top + panelHeight - 12;
    }

    private double sidebarHeight(long now) {
        double h = 0;
        for (var group : sidebarGroups)
            h += navHeight + 4 + group.items.size() * (navHeight + 2) * group.amount(now);
        return h;
    }

    private void sidebarButton(
            UiTheme.FlatButton b,
            int x,
            int y,
            int w,
            int clipTop,
            int clipBottom,
            boolean interactive) {
        b.setRectangle(w, navHeight, x, y);
        b.visible = y + navHeight > clipTop && y < clipBottom;
        b.active = b.visible && y >= clipTop && y + navHeight <= clipBottom && interactive;
    }

    private void layoutSidebar(long now) {
        int first = sidebarTop(), last = sidebarBottom();
        sidebarScroll =
                Math.clamp(sidebarScroll, 0, Math.max(0, sidebarHeight(now) - (last - first)));
        double y = first - sidebarScroll;
        for (var group : sidebarGroups) {
            sidebarButton(
                    group.header, left + 8, (int) Math.round(y), side - 16, first, last, true);
            y += navHeight + 2;
            group.bodyTop = Math.max(first, (int) Math.round(y));
            double amount = group.amount(now),
                    bodyHeight = group.items.size() * (navHeight + 2) * amount;
            group.bodyBottom = Math.min(last, (int) Math.round(y + bodyHeight));
            for (int i = 0; i < group.items.size(); i++)
                sidebarButton(
                        group.items.get(i),
                        left + 16,
                        (int) Math.round(y + i * (navHeight + 2)),
                        side - 24,
                        group.bodyTop,
                        group.bodyBottom,
                        amount > .999);
            y += bodyHeight + 2;
        }
    }

    private void renderSidebar(GuiGraphicsExtractor g, int mx, int my, float delta) {
        long now = System.nanoTime();
        layoutSidebar(now);
        g.enableScissor(left + 6, sidebarTop(), left + side - 4, sidebarBottom());
        for (var group : sidebarGroups) {
            group.header.extractRenderState(g, mx, my, delta);
            if (group.header.visible)
                g.text(
                        font,
                        group.target == 0 ? "+" : "−",
                        left + side - 17,
                        FontSizing.centeredY(group.header.getY(), navHeight),
                        UiTheme.MUTED,
                        false);
            if (group.bodyBottom > group.bodyTop) {
                g.enableScissor(left + 6, group.bodyTop, left + side - 4, group.bodyBottom);
                double previous = UiOpacity.multiply(group.amount(now));
                try {
                    for (var button : group.items) button.extractRenderState(g, mx, my, delta);
                } finally {
                    UiOpacity.restore(previous);
                    g.disableScissor();
                }
            }
        }
        g.disableScissor();
        double total = sidebarHeight(now), available = sidebarBottom() - sidebarTop();
        if (total > available && available > 0) {
            int h = Math.max(12, (int) (available * available / total));
            int y = sidebarTop() + (int) (sidebarScroll / (total - available) * (available - h));
            NvgUi.rect(g, left + side - 4, y, left + side - 2, y + h, UiTheme.MUTED);
        }
    }

    private void navigate(Screen screen) {
        restoredSearch = search.getValue();
        savedScroll = rows.scrollAmount();
        OrbHudClient.config.save();
        if (!dropdownLayout
                && OrbHudClient.config.clickGui.style == ClickGuiConfig.Style.SIDEBAR
                && screen instanceof LusScreen next) {
            next.motion = new UiMotion(System.nanoTime() - UiMotion.OPEN);
            next.foldedSidebar.addAll(foldedSidebar);
            next.sidebarScroll = sidebarScroll;
            for (int i = 0; i < CATEGORY_KEYS.size(); i++)
                if (CATEGORY_FEATURES.get(i).contains(next.section))
                    next.foldedSidebar.remove(CATEGORY_KEYS.get(i));
        }
        minecraft.gui.setScreen(screen);
    }

    private static UiTheme.FlatButton flat(String key, Runnable action) {
        return new UiTheme.FlatButton(UiText.of(key), action);
    }

    private void initEditorButton(int x, int y, int height) {
        hudEditorButton = new UiTheme.FlatButton(Component.literal("↔"), this::openHudEditor);
        hudEditorButton.setRectangle(22, height, x, y);
        hudEditorButton.setTooltip(Tooltip.create(UiText.of("hud.editor")));
        addRenderableWidget(hudEditorButton);
    }

    private void openHudEditor() {
        restoredSearch = search.getValue();
        savedScroll = rows.scrollAmount();
        rememberWindows();
        OrbHudClient.config.save();
        minecraft.gui.setScreen(new HudEditorScreen(this));
    }

    private boolean openDirectFeature(String id) {
        if (!id.equals("chathistory") && !id.equals("greenhouse") && !id.equals("blueprint"))
            return false;
        restoredSearch = search.getValue();
        savedScroll = rows.scrollAmount();
        rememberWindows();
        OrbHudClient.config.save();
        minecraft.gui.setScreen(
                switch (id) {
                    case "blueprint" -> new dev.sanctuaryorbs.lite.LiteScreen(this);
                    case "greenhouse" -> new GreenhouseScreen(this);
                    default -> new ChatHistoryScreen(this);
                });
        return true;
    }

    private void navigateFeature(String id, EspConfig.Rule targetRule, String key) {
        if (!openDirectFeature(id))
            navigate(new LusScreen(id, targetRule, key.equals("esp.edit_conditions"), key));
    }

    private static Component state(boolean on) {
        return UiText.of(on ? "lus.on" : "lus.off");
    }

    private void changed() {
        CustomEsp.invalidate();
    }

    private void refresh() {
        savedScroll = rows.scrollAmount();
        rememberWindows();
        populate();
        rows.setScrollAmount(savedScroll);
    }

    private void populate() {
        rows.clear();
        paletteHits.clear();
        nodeHits.clear();
        if (dropdownLayout && populateDropdown()) return;
        boolean showBlocks = blocks && search.getValue().isBlank();
        if (!dropdownLayout) {
            rows.setY(top + 60 + FontSizing.extraHeight() * 2 + (showBlocks ? 80 : 0));
            rows.setHeight(panelHeight - 72 - FontSizing.extraHeight() * 2 - (showBlocks ? 80 : 0));
        }
        if (!search.getValue().isBlank()) {
            for (var entry : SettingsSearch.find(OrbHudClient.config, search.getValue())) {
                String label = UiText.of(entry.key()).getString();
                if (entry.rule() != null) label = entry.rule().name + " / " + label;
                var result =
                        new UiTheme.FlatButton(
                                Component.literal(label),
                                () -> navigateFeature(entry.section(), entry.rule(), entry.key()));
                result.searchTerms = search.getValue();
                result.setTooltip(Tooltip.create(UiText.of(sectionKey(entry.section()))));
                rows.add("", null, List.of(result));
            }
            if (rows.children().isEmpty()) rows.note("ui.no_results");
            return;
        }
        if (blocks) {
            rows.add(
                    "",
                    null,
                    List.of(
                            flat(
                                    "ui.back_rule",
                                    () -> navigate(new LusScreen("esp", rule, false, "")))));
            if (rule.condition == null) {
                var empty = new Row("", UiText.of("ui.root_empty"), List.of());
                empty.rootSlot = true;
                rows.addBlock(empty, 44);
            } else {
                buildBlocks(rule.condition, null, 0);
                if ((rule.condition.type == EspCondition.Type.AND
                                || rule.condition.type == EspCondition.Type.OR)
                        && rule.condition.children.size() == 1)
                    rows.add(
                            "",
                            null,
                            List.of(
                                    flat(
                                            "ui.unwrap",
                                            () -> {
                                                rule.condition = rule.condition.children.getFirst();
                                                selectedGroup = rule.condition;
                                                changed();
                                                refresh();
                                            })));
            }
            rows.note("ui.blocks.hint");
            return;
        }
        buildSection(section);
        appendResetRow(section);
    }

    private void appendResetRow(String id) {
        if (rule != null
                || blocks
                || !Set.of(
                                "hud",
                                "esp",
                                "scoreboard",
                                "motionblur",
                                "screens",
                                "clickgui",
                                "fishing",
                                "hollows",
                                "corpses",
                                "hoppity",
                                "wolfslayer",
                                "storage",
                                "search",
                                "itemlist",
                                "invbuttons",
                                "leap",
                                "closechest",
                                "leftclicker",
                                "rightclicker",
                                "experiments")
                        .contains(id)) return;
        boolean armed = id.equals(confirmResetSection);
        var btn =
                new UiTheme.FlatButton(
                        UiText.of(armed ? "ui.reset_section.confirm" : "ui.reset_section"),
                        () -> {
                            if (!id.equals(confirmResetSection)) {
                                confirmResetSection = id;
                                refresh();
                                return;
                            }
                            confirmResetSection = "";
                            resetSection(id);
                            refresh();
                        });
        rows.add("ui.reset_section", null, List.of(btn));
    }

    private void resetSection(String id) {
        var c = OrbHudClient.config;
        switch (id) {
            case "hud" -> {
                c.enabled = true;
                c.hideVanillaBars = true;
                c.hideActionbar = false;
                c.showNumbers = true;
                c.animate = true;
                c.lifeOrb = c.manaOrb = c.showOverflow = c.showVitality = c.experienceBar = true;
                c.orbScale = 1;
                c.orbOpacity = 1;
                c.orbBorderWidth = 3;
                c.orbBorderColor = 0;
                c.experienceColor = 0;
                c.inventoryHud = new InventoryHudConfig();
                c.hudText = new HudTextSettings();
            }
            case "esp" -> {
                c.esp = new EspConfig();
                changed();
            }
            case "scoreboard" -> c.scoreboard = new ScoreboardConfig();
            case "motionblur" -> {
                c.motionBlur = new MotionBlurConfig();
                MotionBlur.reset();
            }
            case "itemcustomize" -> {
                dev.sanctuaryorbs.customize.ItemCustomize.setEnabled(true);
            }
            case "screens" -> {
                c.screens = new ScreenTweaksConfig();
                ScreenTweaks.CURSOR.clear();
            }
            case "betterinput" -> {
                c.betterInput = new BetterInputConfig();
                BetterInput.reset();
            }
            case "clickgui" -> c.clickGui = new ClickGuiConfig();
            case "fishing" -> {
                c.fishing = new AdventureConfig.Fishing();
                FishingHelper.reset();
            }
            // #if CHEAT
            case "hollows" -> {
                c.hollows = new AdventureConfig.Hollows();
                HollowsScanner.reset();
            }
            case "leap" -> {
                c.leap = new LeapConfig();
                ManualLeap.cancel();
            }
            case "closechest" -> c.closeChest = new CloseChestConfig();
            case "leftclicker" -> {
                c.leftClicker = new AutoClickerConfig();
                AutoClicker.reset(0);
            }
            case "rightclicker" -> {
                c.rightClicker = new AutoClickerConfig();
                AutoClicker.reset(1);
            }
            case "experiments" -> {
                c.experiments = new ExperimentConfig();
                AutoExperiments.fullReset();
            }
            // #endif
            case "corpses" -> {
                c.corpses = new AdventureConfig.Corpses();
                MineshaftCorpses.reset();
            }
            case "hoppity" -> {
                c.hoppity = new AdventureConfig.Hoppity();
                HoppityEggs.reset();
            }
            case "wolfslayer" -> {
                c.wolfSlayer = new WolfSlayerConfig();
                WolfSlayerHelper.reset();
            }
            case "storage" -> c.storage = new StorageConfig();
            case "search" -> {
                c.inventorySearch = new InventorySearchConfig();
                InventorySearch.reset();
            }
            case "itemlist" -> {
                dev.sanctuaryorbs.itemlist.ItemListFeature.config =
                        new dev.sanctuaryorbs.itemlist.ItemListConfig();
                dev.sanctuaryorbs.itemlist.ItemListFeature.config.save();
                dev.sanctuaryorbs.itemlist.ItemListFeature.bumpCatalog();
            }
            case "invbuttons" -> {
                var fresh = new dev.sanctuaryorbs.invbuttons.InvButtonsConfig();
                fresh.buttons = dev.sanctuaryorbs.invbuttons.InvButtonsConfig.get().buttons;
                dev.sanctuaryorbs.invbuttons.InvButtonsConfig.set(fresh);
                dev.sanctuaryorbs.invbuttons.InvButtonsConfig.save();
            }
            default -> {
                return;
            }
        }
        c.save();
        NotificationHud.showNamed(
                UiText.of(sectionKey(id)).getString()
                        + " · "
                        + UiText.of("ui.reset_section.done").getString(),
                true);
    }

    static String sectionKey(String section) {
        return switch (section) {
            case "hud" -> "lus.feature";
            case "esp" -> "esp.title";
            case "leap" -> "leap.title";
            case "closechest",
                    "fishing",
                    "hollows",
                    "corpses",
                    "hoppity",
                    "wolfslayer",
                    "scoreboard",
                    "motionblur",
                    "itemcustomize",
                    "storage",
                    "search",
                    "invbuttons",
                    "leftclicker",
                    "rightclicker",
                    "experiments",
                    "chathistory",
                    "itemlist",
                    "greenhouse",
                    "blueprint",
                    "betterinput" ->
                    section + ".title";
            case "screens" -> "screens.title";
            case "clickgui" -> "clickgui.title";
            default -> "clickgui.title";
        };
    }

    private void buildSection(String id) {
        switch (id) {
            case "esp" -> {
                if (rule == null) espOverview();
                else rulePage();
            }
            case "fishing" -> fishing();
            // #if CHEAT
            case "hollows" -> hollows();
            // #endif
            case "corpses" -> corpses();
            case "hoppity" -> hoppity();
            case "wolfslayer" -> wolfSlayer();
            // #if CHEAT
            case "leap" -> leap();
            case "closechest" -> closeChest();
            // #endif
            case "itemlist" -> itemList();
            case "storage" -> storage();
            case "search" -> inventorySearch();
            case "invbuttons" -> invButtons();
            // #if CHEAT
            case "leftclicker" -> clicker(false);
            case "rightclicker" -> clicker(true);
            case "experiments" -> experiments();
            // #endif
            case "scoreboard" -> scoreboard();
            case "motionblur" -> motionBlur();
            case "itemcustomize" -> itemCustomize();
            case "screens" -> screens();
            case "betterinput" -> betterInput();
            case "clickgui" -> clickGui();
            case "general" -> clickGui();
            default -> hud();
        }
    }

    private void itemList() {
        var c = dev.sanctuaryorbs.itemlist.ItemListFeature.config;
        toggle(
                "itemlist.enabled",
                () -> c.enabled,
                () -> dev.sanctuaryorbs.itemlist.ItemListFeature.setEnabled(!c.enabled));
        liveStatus("itemlist.status", dev.sanctuaryorbs.itemlist.ItemListFeature::liveStatusText);
        rows.add(
                "itemlist.refresh",
                null,
                List.of(
                        flat(
                                "itemlist.refresh",
                                dev.sanctuaryorbs.itemlist.ItemListFeature::refresh)));

        rows.heading("itemlist.section.display");
        toggle(
                "itemlist.tab_open",
                () -> c.tabOpen,
                () -> {
                    c.tabOpen = !c.tabOpen;
                    c.save();
                });
        toggle(
                "itemlist.keep_open",
                () -> c.keepOpen,
                () -> {
                    c.keepOpen = !c.keepOpen;
                    c.save();
                });
        toggle(
                "itemlist.open_when_searching",
                () -> c.openWhenSearching,
                () -> {
                    c.openWhenSearching = !c.openWhenSearching;
                    c.save();
                });
        toggle(
                "itemlist.auto_turnoff_search",
                () -> c.autoTurnOffSearchMode,
                () -> {
                    c.autoTurnOffSearchMode = !c.autoTurnOffSearchMode;
                    c.save();
                });
        toggle(
                "itemlist.round_slots",
                () -> c.roundSlotStyle,
                () -> {
                    c.roundSlotStyle = !c.roundSlotStyle;
                    c.save();
                });
        var colsSlider =
                new Slider(
                        0,
                        20,
                        () -> c.gridColumns,
                        v -> {
                            c.gridColumns = (int) Math.round(v);
                            c.save();
                        },
                        v -> {
                            int n = (int) Math.round(v);
                            return n == 0
                                    ? UiText.of("itemlist.grid_auto").getString()
                                    : String.valueOf(n);
                        });
        colsSlider.keyboardStep = 1;
        rows.add("itemlist.grid_columns", UiText.of("itemlist.grid_columns"), List.of(colsSlider));
        var rowsSlider =
                new Slider(
                        0,
                        20,
                        () -> c.gridRows,
                        v -> {
                            c.gridRows = (int) Math.round(v);
                            c.save();
                        },
                        v -> {
                            int n = (int) Math.round(v);
                            return n == 0
                                    ? UiText.of("itemlist.grid_auto").getString()
                                    : String.valueOf(n);
                        });
        rowsSlider.keyboardStep = 1;
        rows.add("itemlist.grid_rows", UiText.of("itemlist.grid_rows"), List.of(rowsSlider));
        var widthSlider =
                new Slider(
                        0.6,
                        1.5,
                        () -> c.paneWidthMult,
                        v -> {
                            c.paneWidthMult = (float) v;
                            c.save();
                        },
                        v -> String.format(java.util.Locale.ROOT, "%.1fx", v));
        widthSlider.keyboardStep = 0.1;
        rows.add("itemlist.pane_width", UiText.of("itemlist.pane_width"), List.of(widthSlider));
        var padSlider =
                new Slider(
                        0,
                        20,
                        () -> c.panePadding,
                        v -> {
                            c.panePadding = (int) Math.round(v);
                            c.save();
                        },
                        v -> Math.round(v) + " px");
        padSlider.keyboardStep = 1;
        rows.add("itemlist.pane_padding", UiText.of("itemlist.pane_padding"), List.of(padSlider));
        var spacingSlider =
                new Slider(
                        0,
                        12,
                        () -> c.itemSpacing,
                        v -> {
                            c.itemSpacing = (int) Math.round(v);
                            c.save();
                        },
                        v -> Math.round(v) + " px");
        spacingSlider.keyboardStep = 1;
        rows.add(
                "itemlist.item_spacing",
                UiText.of("itemlist.item_spacing"),
                List.of(spacingSlider));
        var bgAlphaSlider =
                new Slider(
                        0,
                        100,
                        () -> c.backgroundOpacity * 100.0,
                        v -> {
                            c.backgroundOpacity = (float) (v / 100.0);
                            c.save();
                        },
                        v -> Math.round(v) + "%");
        bgAlphaSlider.keyboardStep = 5;
        rows.add("itemlist.bg_opacity", UiText.of("itemlist.bg_opacity"), List.of(bgAlphaSlider));
        var slotAlphaSlider =
                new Slider(
                        0,
                        100,
                        () -> c.slotOpacity * 100.0,
                        v -> {
                            c.slotOpacity = (float) (v / 100.0);
                            c.save();
                        },
                        v -> Math.round(v) + "%");
        slotAlphaSlider.keyboardStep = 5;
        rows.add(
                "itemlist.slot_opacity",
                UiText.of("itemlist.slot_opacity"),
                List.of(slotAlphaSlider));
        colorSetting(
                "itemlist.bg_color",
                c.backgroundColor & 0xffffff,
                v -> {
                    c.backgroundColor = (c.backgroundColor & 0xff000000) | (v & 0xffffff);
                    c.save();
                });
        colorSetting(
                "itemlist.slot_color",
                c.slotColor & 0xffffff,
                v -> {
                    c.slotColor = (c.slotColor & 0xff000000) | (v & 0xffffff);
                    c.save();
                });
        colorSetting(
                "itemlist.fav_color",
                c.favouriteColor & 0xffffff,
                v -> {
                    c.favouriteColor = (c.favouriteColor & 0xff000000) | (v & 0xffffff);
                    c.save();
                });

        rows.heading("itemlist.section.catalog");
        toggle(
                "itemlist.collapse",
                () -> c.collapseVariants,
                () ->
                        dev.sanctuaryorbs.itemlist.ItemListFeature.setCollapseVariants(
                                !c.collapseVariants));
        toggle(
                "itemlist.official_textures",
                () -> c.officialTextures,
                () ->
                        dev.sanctuaryorbs.itemlist.ItemListFeature.setOfficialTextures(
                                !c.officialTextures));
        toggle(
                "itemlist.show_vanilla",
                () -> c.showVanillaItems,
                () ->
                        dev.sanctuaryorbs.itemlist.ItemListFeature.setShowVanillaItems(
                                !c.showVanillaItems));
        toggle(
                "itemlist.always_monsters",
                () -> c.alwaysShowMonsters,
                () ->
                        dev.sanctuaryorbs.itemlist.ItemListFeature.setAlwaysShowMonsters(
                                !c.alwaysShowMonsters));
        toggle(
                "itemlist.right_click_wiki",
                () -> c.rightClickWiki,
                () ->
                        dev.sanctuaryorbs.itemlist.ItemListFeature.setRightClickWiki(
                                !c.rightClickWiki));
        toggle(
                "itemlist.fetch_prices",
                () -> c.fetchPrices,
                () -> dev.sanctuaryorbs.itemlist.ItemListFeature.setFetchPrices(!c.fetchPrices));
        toggle(
                "itemlist.tooltip_prices",
                () -> c.tooltipPrices,
                () ->
                        dev.sanctuaryorbs.itemlist.ItemListFeature.setTooltipPrices(
                                !c.tooltipPrices));
        toggle(
                "itemlist.compact_prices",
                () -> c.compactTooltipPrices,
                () ->
                        dev.sanctuaryorbs.itemlist.ItemListFeature.setCompactTooltipPrices(
                                !c.compactTooltipPrices));
        toggle(
                "itemlist.tooltip_hints",
                () -> c.tooltipHints,
                () -> {
                    c.tooltipHints = !c.tooltipHints;
                    c.save();
                });
        toggle(
                "itemlist.supercraft_calc",
                () -> c.supercraftCalculator,
                () -> {
                    c.supercraftCalculator = !c.supercraftCalculator;
                    c.save();
                });
        var crocSlider =
                new Slider(
                        0,
                        10,
                        () -> c.shardCrocodileLevel,
                        v -> {
                            c.shardCrocodileLevel = (int) Math.round(v);
                            c.save();
                        },
                        v -> "Lv." + (int) Math.round(v));
        crocSlider.keyboardStep = 1;
        rows.add(
                "itemlist.shard_crocodile",
                UiText.of("itemlist.shard_crocodile"),
                List.of(crocSlider));
        toggle(
                "itemlist.shard_buy_order",
                () -> c.shardBuyOrder,
                () -> {
                    c.shardBuyOrder = !c.shardBuyOrder;
                    c.save();
                });

        rows.heading("itemlist.section.keybinds");
        bindingSetting("itemlist.key.recipe", "key.sanctuary_orbs.itemlist.recipe");
        bindingSetting("itemlist.key.usage", "key.sanctuary_orbs.itemlist.usage");
        bindingSetting("itemlist.key.favourite", "key.sanctuary_orbs.itemlist.favourite");
        bindingSetting("itemlist.key.prev_recipe", "key.sanctuary_orbs.itemlist.prev_recipe");
        bindingSetting("itemlist.key.next_recipe", "key.sanctuary_orbs.itemlist.next_recipe");
        bindingSetting("itemlist.key.toggle", "key.sanctuary_orbs.itemlist.toggle");
        bindingSetting("itemlist.key.close", "key.sanctuary_orbs.itemlist.close");
        bindingSetting("itemlist.key.ah_bz", "key.sanctuary_orbs.itemlist.ah_bz");
        bindingSetting("itemlist.key.give", "key.sanctuary_orbs.itemlist.give");
    }

    private void notificationDuration(String id) {
        if (!NotificationConfig.MODULES.contains(id)) return;
        var c = OrbHudClient.config.notifications;
        var slider =
                new Slider(
                        1,
                        60,
                        () -> c.duration(id),
                        v -> c.seconds.put(id, (int) Math.round(v)),
                        v -> Math.round(v) + " s");
        slider.keyboardStep = 1;
        slider.setTooltip(Tooltip.create(UiText.of("notifications.duration_hint")));
        rows.add(
                "notifications.duration." + id,
                UiText.of("notifications.duration." + id),
                List.of(slider));
    }

    private void milliseconds(String key, IntSupplier get, IntConsumer set) {
        var slider =
                new Slider(
                        0,
                        5000,
                        () -> get.getAsInt(),
                        v -> set.accept((int) Math.round(v)),
                        v -> Math.round(v) + " ms");
        slider.keyboardStep = 50;
        rows.add(key, UiText.of(key), List.of(slider));
    }

    private void liveStatus(String key, Supplier<String> get) {
        var row = new Row(key, null, List.of());
        row.liveLabel = get;
        rows.addBlock(row, 30);
    }

    private void fishing() {
        var c = OrbHudClient.config.fishing;
        toggle(
                "fishing.enabled",
                () -> c.enabled,
                () -> {
                    c.enabled = !c.enabled;
                    FishingHelper.reset();
                });
        bindingSetting("fishing.binding", "key.sanctuary_orbs.fishing");
        liveStatus("fishing.status", FishingHelper::status);
        toggle(
                "fishing.hotspots",
                () -> c.hotspots,
                () -> {
                    c.hotspots = !c.hotspots;
                    FishingHelper.reset();
                });
        colorSetting("fishing.hotspot_color", c.hotspotColor, v -> c.hotspotColor = v);
        // #if CHEAT
        rows.heading("fishing.auto");
        toggle(
                "fishing.auto",
                () -> c.autoFish,
                () -> {
                    c.autoFish = !c.autoFish;
                    AutoFishing.reset();
                });
        liveStatus("fishing.auto_status", AutoFishing::status);
        milliseconds("fishing.reel_delay", () -> c.reelDelayMs, v -> c.reelDelayMs = v);
        milliseconds("fishing.recast_delay", () -> c.recastDelayMs, v -> c.recastDelayMs = v);
        toggle(
                "fishing.plan",
                () -> c.afterReel.enabled,
                () -> {
                    c.afterReel.enabled = !c.afterReel.enabled;
                    AutoFishing.pause();
                });
        rows.add(
                "fishing.plan.edit",
                null,
                List.of(flat("fishing.plan.edit", () -> openSubScreen(new ReelPlanScreen(this)))));
        toggle("fishing.jump", () -> c.jump, () -> c.jump = !c.jump);
        toggle("fishing.move", () -> c.move, () -> c.move = !c.move);
        toggle("fishing.rotate", () -> c.rotate, () -> c.rotate = !c.rotate);
        toggle(
                "fishing.lotus_jump",
                () -> c.lotusKeepJump,
                () -> c.lotusKeepJump = !c.lotusKeepJump);
        // #endif
    }

    // #if CHEAT
    private void hollows() {
        var c = OrbHudClient.config.hollows;
        toggle(
                "hollows.enabled",
                () -> c.enabled,
                () -> {
                    c.enabled = !c.enabled;
                    HollowsScanner.reset();
                });
        bindingSetting("hollows.binding", "key.sanctuary_orbs.hollows");
        toggle("hollows.tracers", () -> c.tracers, () -> c.tracers = !c.tracers);
        toggle("hollows.distance", () -> c.distance, () -> c.distance = !c.distance);
        toggle("hollows.coordinates", () -> c.coordinates, () -> c.coordinates = !c.coordinates);
        toggle("hollows.repeat_lobby", () -> c.repeatLobby, () -> c.repeatLobby = !c.repeatLobby);
        toggle("hollows.summary_hud", () -> c.summaryHud, () -> c.summaryHud = !c.summaryHud);
        rows.add("hollows.summary_edit", null, List.of(flat("hud.editor", this::openHudEditor)));
        rows.add(
                "hollows.share",
                null,
                List.of(flat("hollows.share", HollowsScanner::shareSummary)));
        discoverySettings("hollows", c.discovery);
        rows.add("hollows.rescan", null, List.of(flat("hollows.rescan", HollowsScanner::reset)));
        for (var type : HollowsPatterns.Type.values()) {
            var target = c.targets.get(type.name());
            rows.heading(type.key());
            toggle(
                    type.key() + ".enabled",
                    () -> target.enabled,
                    () -> target.enabled = !target.enabled);
            colorSetting(type.key() + ".color", target.color, v -> target.color = v);
            discoveryOverride(
                    type.key(),
                    () -> target.discoveryOverride,
                    () -> target.discoveryOverride = !target.discoveryOverride);
            if (target.discoveryOverride) discoverySettings(type.key(), target.discovery);
            liveStatus(type.key() + ".status", () -> HollowsScanner.status(type));
        }
    }

    // #endif
    private void corpses() {
        var c = OrbHudClient.config.corpses;
        toggle(
                "corpses.enabled",
                () -> c.enabled,
                () -> {
                    c.enabled = !c.enabled;
                    MineshaftCorpses.reset();
                });
        bindingSetting("corpses.binding", "key.sanctuary_orbs.corpses");
        liveStatus("corpses.status", MineshaftCorpses::status);
        toggle("corpses.tracers", () -> c.tracers, () -> c.tracers = !c.tracers);
        toggle("corpses.distance", () -> c.distance, () -> c.distance = !c.distance);
        // #if CHEAT
        toggle("corpses.route_line", () -> c.routeLine, () -> c.routeLine = !c.routeLine);
        colorSetting("corpses.route_color", c.routeColor, v -> c.routeColor = v);
        // #endif
        discoverySettings("corpses", c.discovery);
        for (var type : CorpseIdentity.values()) {
            var target = c.types.get(type.name());
            rows.heading(type.key());
            toggle(
                    type.key() + ".enabled",
                    () -> target.enabled,
                    () -> target.enabled = !target.enabled);
            colorSetting(type.key() + ".color", target.color, v -> target.color = v);
            discoveryOverride(
                    type.key(),
                    () -> target.discoveryOverride,
                    () -> target.discoveryOverride = !target.discoveryOverride);
            if (target.discoveryOverride) discoverySettings(type.key(), target.discovery);
        }
    }

    private void hoppity() {
        var c = OrbHudClient.config.hoppity;
        toggle(
                "hoppity.enabled",
                () -> c.enabled,
                () -> {
                    c.enabled = !c.enabled;
                    HoppityEggs.reset();
                });
        bindingSetting("hoppity.binding", "key.sanctuary_orbs.hoppity");
        liveStatus("hoppity.status", HoppityEggs::status);
        colorSetting("hoppity.color", c.color, v -> c.color = v);
        toggle("hoppity.distance", () -> c.distance, () -> c.distance = !c.distance);
        toggle("hoppity.alerts", () -> c.alerts, () -> c.alerts = !c.alerts);
        // #if CHEAT
        toggle("hoppity.tracers", () -> c.tracers, () -> c.tracers = !c.tracers);
        toggle("hoppity.presets", () -> c.showPresets, () -> c.showPresets = !c.showPresets);
        // #endif
        rows.add("hoppity.clear", null, List.of(flat("hoppity.clear", HoppityEggs::clearFound)));
        rows.add(
                "hoppity.scan",
                null,
                List.of(
                        flat(
                                "hoppity.scan",
                                () -> {
                                    minecraft.gui.setScreen(null);
                                    HoppityEggs.scanNearby();
                                })));
    }

    private void wolfSlayer() {
        var c = OrbHudClient.config.wolfSlayer;
        toggle(
                "wolfslayer.enabled",
                () -> c.enabled,
                () -> {
                    c.enabled = !c.enabled;
                    WolfSlayerHelper.reset();
                });
        bindingSetting("wolfslayer.binding", "key.sanctuary_orbs.wolfslayer");
        liveStatus("wolfslayer.status", WolfSlayerHelper::status);
        rows.heading("wolfslayer.group.summons");
        toggle(
                "wolfslayer.hide_summons",
                () -> c.hideSummons,
                () -> c.hideSummons = !c.hideSummons);
        rows.note("wolfslayer.hide_summons.hint");
        toggle(
                "wolfslayer.instant_tp_lock",
                () -> c.instantTeleportLock,
                () -> c.instantTeleportLock = !c.instantTeleportLock);
        rows.note("wolfslayer.instant_tp_lock.hint");
        toggle(
                "wolfslayer.glide_prediction",
                () -> c.glideLandingPrediction,
                () -> c.glideLandingPrediction = !c.glideLandingPrediction);
        rows.note("wolfslayer.glide_prediction.hint");
        toggle(
                "wolfslayer.reveal_invisible_boss",
                () -> c.revealInvisibleBoss,
                () -> c.revealInvisibleBoss = !c.revealInvisibleBoss);
        rows.note("wolfslayer.reveal_invisible_boss.hint");
        rows.heading("wolfslayer.group.highlight");
        toggle(
                "wolfslayer.hitbox_enabled",
                () -> c.hitboxEnabled,
                () -> c.hitboxEnabled = !c.hitboxEnabled);
        toggle(
                "wolfslayer.ground_ring_enabled",
                () -> c.groundRingEnabled,
                () -> c.groundRingEnabled = !c.groundRingEnabled);
        var ringRadius =
                new Slider(
                        0.4,
                        4.0,
                        () -> c.ringRadius,
                        v -> c.ringRadius = v,
                        v -> String.format(java.util.Locale.ROOT, "%.2fm", v));
        ringRadius.keyboardStep = 0.1;
        rows.add(
                "wolfslayer.ring_radius", UiText.of("wolfslayer.ring_radius"), List.of(ringRadius));
        var boxWidth =
                new Slider(
                        1.0,
                        6.0,
                        () -> c.boxLineWidth,
                        v -> c.boxLineWidth = v,
                        v -> String.format(java.util.Locale.ROOT, "%.1f", v));
        boxWidth.keyboardStep = 0.5;
        rows.add(
                "wolfslayer.box_line_width",
                UiText.of("wolfslayer.box_line_width"),
                List.of(boxWidth));
        colorSetting("wolfslayer.boss_color", c.bossColor, v -> c.bossColor = v);
        colorSetting("wolfslayer.possessed_color", c.possessedColor, v -> c.possessedColor = v);
        toggle(
                "wolfslayer.tracer_enabled",
                () -> c.tracerEnabled,
                () -> c.tracerEnabled = !c.tracerEnabled);
        toggle(
                "wolfslayer.tracer_offscreen_only",
                () -> c.tracerOffscreenOnly,
                () -> c.tracerOffscreenOnly = !c.tracerOffscreenOnly);
        var tracerAngle =
                new Slider(
                        0.0,
                        90.0,
                        () -> c.tracerMinAngle,
                        v -> c.tracerMinAngle = Math.round(v),
                        v -> Math.round(v) + "°");
        tracerAngle.keyboardStep = 2.0;
        rows.add(
                "wolfslayer.tracer_min_angle",
                UiText.of("wolfslayer.tracer_min_angle"),
                List.of(tracerAngle));
        var tracerWidth =
                new Slider(
                        1.0,
                        6.0,
                        () -> c.tracerLineWidth,
                        v -> c.tracerLineWidth = v,
                        v -> String.format(java.util.Locale.ROOT, "%.1f", v));
        tracerWidth.keyboardStep = 0.5;
        rows.add(
                "wolfslayer.tracer_line_width",
                UiText.of("wolfslayer.tracer_line_width"),
                List.of(tracerWidth));
        rows.heading("wolfslayer.group.offscreen");
        toggle(
                "wolfslayer.offscreen_enabled",
                () -> c.offscreenIndicatorEnabled,
                () -> c.offscreenIndicatorEnabled = !c.offscreenIndicatorEnabled);
        integerSetting(
                "wolfslayer.offscreen_margin",
                16,
                120,
                () -> c.offscreenMargin,
                v -> c.offscreenMargin = v,
                " px");
        integerSetting(
                "wolfslayer.offscreen_arrow_size",
                8,
                28,
                () -> c.offscreenArrowSize,
                v -> c.offscreenArrowSize = v,
                " px");
        rows.heading("wolfslayer.group.marker");
        toggle(
                "wolfslayer.marker_enabled",
                () -> c.markerEnabled,
                () -> c.markerEnabled = !c.markerEnabled);
        toggle(
                "wolfslayer.marker_own_only",
                () -> c.markerOwnOnly,
                () -> c.markerOwnOnly = !c.markerOwnOnly);
        var markerScale =
                new Slider(
                        0.5,
                        3.0,
                        () -> c.markerScale,
                        v -> c.markerScale = v,
                        v -> String.format(java.util.Locale.ROOT, "%.2f", v));
        markerScale.keyboardStep = 0.05;
        rows.add(
                "wolfslayer.marker_scale",
                UiText.of("wolfslayer.marker_scale"),
                List.of(markerScale));
        var markerHeight =
                new Slider(
                        -0.5,
                        2.0,
                        () -> c.markerHeightOffset,
                        v -> c.markerHeightOffset = v,
                        v -> String.format(java.util.Locale.ROOT, "%.2f", v));
        markerHeight.keyboardStep = 0.05;
        rows.add(
                "wolfslayer.marker_height",
                UiText.of("wolfslayer.marker_height"),
                List.of(markerHeight));
        var markerBob =
                new Slider(
                        0.0,
                        0.5,
                        () -> c.markerBob,
                        v -> c.markerBob = v,
                        v -> String.format(java.util.Locale.ROOT, "%.2f", v));
        markerBob.keyboardStep = 0.02;
        rows.add("wolfslayer.marker_bob", UiText.of("wolfslayer.marker_bob"), List.of(markerBob));
        colorSetting("wolfslayer.marker_color", c.markerColor, v -> c.markerColor = v);
        rows.heading("wolfslayer.group.radar");
        toggle(
                "wolfslayer.radar_enabled",
                () -> c.radarEnabled,
                () -> c.radarEnabled = !c.radarEnabled);
        rows.add(
                "wolfslayer.radar_edit",
                null,
                List.of(flat("wolfslayer.radar_edit", this::openHudEditor)));
        rows.add(
                "wolfslayer.radar_reset_pos",
                null,
                List.of(
                        flat(
                                "wolfslayer.radar_reset_pos",
                                () -> {
                                    OrbHudClient.config.hudPositions.reset(HudComponent.WOLF_RADAR);
                                    OrbHudClient.config.save();
                                })));
        var radarRadius =
                new Slider(
                        24.0,
                        200.0,
                        () -> c.radarRadius,
                        v -> c.radarRadius = Math.round(v),
                        v -> Math.round(v) + " px");
        radarRadius.keyboardStep = 2;
        rows.add(
                "wolfslayer.radar_radius",
                UiText.of("wolfslayer.radar_radius"),
                List.of(radarRadius));
        var radarScale =
                new Slider(
                        0.5,
                        2.5,
                        () -> c.radarScale,
                        v -> c.radarScale = v,
                        v -> String.format(java.util.Locale.ROOT, "%.2f", v));
        radarScale.keyboardStep = 0.05;
        rows.add(
                "wolfslayer.radar_scale", UiText.of("wolfslayer.radar_scale"), List.of(radarScale));
        var radarArcWidth =
                new Slider(
                        1.0,
                        8.0,
                        () -> c.radarArcWidth,
                        v -> c.radarArcWidth = v,
                        v -> String.format(java.util.Locale.ROOT, "%.1f", v));
        radarArcWidth.keyboardStep = 0.5;
        rows.add(
                "wolfslayer.radar_arc_width",
                UiText.of("wolfslayer.radar_arc_width"),
                List.of(radarArcWidth));
        var radarTri =
                new Slider(
                        6.0,
                        24.0,
                        () -> c.radarTriangleSize,
                        v -> c.radarTriangleSize = Math.round(v),
                        v -> Math.round(v) + " px");
        radarTri.keyboardStep = 1;
        rows.add(
                "wolfslayer.radar_triangle_size",
                UiText.of("wolfslayer.radar_triangle_size"),
                List.of(radarTri));
        integerSetting(
                "wolfslayer.radar_head_size",
                8,
                32,
                () -> c.radarHeadSize,
                v -> c.radarHeadSize = v,
                " px");
        var radarNear =
                new Slider(
                        0.5,
                        32.0,
                        () -> c.radarNearDistance,
                        v -> {
                            c.radarNearDistance = v;
                            c.normalize();
                        },
                        v -> String.format(java.util.Locale.ROOT, "%.1fm", v));
        radarNear.keyboardStep = 0.5;
        rows.add(
                "wolfslayer.radar_near_distance",
                UiText.of("wolfslayer.radar_near_distance"),
                List.of(radarNear));
        var radarMid =
                new Slider(
                        1.0,
                        64.0,
                        () -> c.radarMidDistance,
                        v -> {
                            c.radarMidDistance = v;
                            c.normalize();
                        },
                        v -> String.format(java.util.Locale.ROOT, "%.1fm", v));
        radarMid.keyboardStep = 0.5;
        rows.add(
                "wolfslayer.radar_mid_distance",
                UiText.of("wolfslayer.radar_mid_distance"),
                List.of(radarMid));
        var radarFar =
                new Slider(
                        2.0,
                        128.0,
                        () -> c.radarFarDistance,
                        v -> {
                            c.radarFarDistance = v;
                            c.normalize();
                        },
                        v -> String.format(java.util.Locale.ROOT, "%.1fm", v));
        radarFar.keyboardStep = 1.0;
        rows.add(
                "wolfslayer.radar_far_distance",
                UiText.of("wolfslayer.radar_far_distance"),
                List.of(radarFar));
        colorSetting("wolfslayer.radar_near_color", c.radarNearColor, v -> c.radarNearColor = v);
        colorSetting("wolfslayer.radar_mid_color", c.radarMidColor, v -> c.radarMidColor = v);
        colorSetting("wolfslayer.radar_far_color", c.radarFarColor, v -> c.radarFarColor = v);
    }

    private void clickGui() {
        var c = OrbHudClient.config.clickGui;
        languageSetting();
        toggle(
                "updates.check",
                () -> OrbHudClient.config.checkUpdates,
                () -> OrbHudClient.config.checkUpdates = !OrbHudClient.config.checkUpdates);
        rows.add(
                "updates.check_now",
                null,
                List.of(
                        flat(
                                "updates.check_now",
                                () -> {
                                    minecraft.gui.setScreen(null);
                                    UpdateChecker.checkNow();
                                })));
        var limit =
                new Slider(
                        1,
                        7,
                        () -> OrbHudClient.config.notifications.maxVisible,
                        v -> OrbHudClient.config.notifications.maxVisible = (int) Math.round(v),
                        v -> "" + Math.round(v));
        limit.keyboardStep = 1;
        limit.setTooltip(Tooltip.create(UiText.of("notifications.limit_hint")));
        rows.add("notifications.limit", UiText.of("notifications.limit"), List.of(limit));
        notificationDuration("clickgui");
        rows.heading("clickgui.title");
        bindingSetting("clickgui.binding", "key.sanctuary_orbs.settings");
        rows.add(
                "clickgui.style",
                UiText.of("clickgui.style"),
                List.of(
                        flat(
                                c.style.key(),
                                () -> {
                                    c.style = c.style.next();
                                    navigate(new LusScreen("clickgui", null, false, ""));
                                })));
        colorSetting("clickgui.accent", c.accent, v -> c.accent = v);
        colorSetting("clickgui.background", c.background, v -> c.background = v);
        colorSetting("clickgui.panel", c.panel, v -> c.panel = v);
        colorSetting("clickgui.text", c.text, v -> c.text = v);
        rows.add(
                "clickgui.opacity",
                UiText.of("clickgui.opacity"),
                List.of(
                        new Slider(
                                .35,
                                1,
                                () -> c.opacity,
                                v -> c.opacity = v,
                                v -> Math.round(v * 100) + "%")));
        rows.add(
                "clickgui.rounding",
                UiText.of("clickgui.rounding"),
                List.of(
                        new Slider(
                                0,
                                10,
                                () -> c.rounding,
                                v -> c.rounding = Math.round(v),
                                v -> Math.round(v) + " px")));
        rows.add(
                "clickgui.reset",
                null,
                List.of(
                        flat(
                                "clickgui.reset",
                                () -> {
                                    OrbHudClient.config.clickGui = new ClickGuiConfig();
                                    navigate(new LusScreen("clickgui", null, false, ""));
                                })));
        rows.heading("share.config.title");
        rows.add(
                "share.config.export",
                null,
                List.of(
                        flat(
                                "share.config.export",
                                () -> {
                                    try {
                                        minecraft.keyboardHandler.setClipboard(
                                                ConfigShareCodec.exportConfig(OrbHudClient.config));
                                        NotificationHud.showNamed(
                                                UiText.of("share.exported").getString(), true);
                                    } catch (Exception ex) {
                                        NotificationHud.showNamed(
                                                UiText.of("share.failed").getString(), false);
                                    }
                                })));
        rows.add(
                "share.config.import",
                null,
                List.of(
                        flat(
                                "share.config.import",
                                () -> {
                                    try {
                                        var imported =
                                                ConfigShareCodec.importConfig(
                                                        minecraft.keyboardHandler.getClipboard());
                                        OrbHudClient.config = imported;
                                        OrbHudClient.config.save();
                                        CustomEsp.invalidate();
                                        MotionBlur.reset();
                                        OrbRenderer.reset();
                                        NotificationHud.showNamed(
                                                UiText.of("share.imported").getString(), true);
                                        navigate(new LusScreen("clickgui", null, false, ""));
                                    } catch (Exception ex) {
                                        NotificationHud.showNamed(
                                                UiText.of("share.failed").getString(), false);
                                    }
                                })));
    }

    private void openSubScreen(Screen screen) {
        restoredSearch = search.getValue();
        savedScroll = rows.scrollAmount();
        rememberWindows();
        OrbHudClient.config.save();
        minecraft.gui.setScreen(screen);
    }

    private void hud() {
        var c = OrbHudClient.config;
        final SectionViewState state =
                buildingWindow != null ? buildingWindow.viewState : viewState;
        final HudSettingsLayout.Tab activeTab = state.hudTab;
        final EnumSet<HudSettingsLayout.Group> expanded = state.expandedHudGroups;
        toggle("orbhud.enabled", () -> c.enabled, () -> c.enabled = !c.enabled);
        var preview =
                flat(
                        OrbHudClient.preview ? "lus.preview.stop" : "lus.preview.start",
                        () -> {
                            OrbHudClient.preview = !OrbHudClient.preview;
                            if (OrbHudClient.preview) c.enabled = true;
                            onClose();
                        });
        preview.active = minecraft.player != null;
        rows.actionPair(
                "hud.editor", flat("hud.editor", this::openHudEditor), "orbhud.preview", preview);
        var tabs = new ArrayList<UiTheme.FlatButton>(HudSettingsLayout.Tab.values().length);
        for (var tab : HudSettingsLayout.Tab.values()) {
            var btn =
                    flat(
                            tab.labelKey,
                            () -> {
                                state.hudTab = tab;
                                refresh();
                            });
            btn.selected = activeTab == tab;
            tabs.add(btn);
        }
        rows.tabBar(tabs);
        switch (activeTab) {
            case GENERAL -> {
                rows.heading("ui.group.general");
                var style =
                        new UiTheme.FlatButton(
                                UiText.of(c.style.key()),
                                () -> {
                                    c.style = c.style.next();
                                    refresh();
                                });
                rows.add("lus.style", UiText.of("lus.style"), List.of(style));
                toggle("orbhud.numbers", () -> c.showNumbers, () -> c.showNumbers = !c.showNumbers);
                toggle("orbhud.animate", () -> c.animate, () -> c.animate = !c.animate);
                toggle(
                        "orbhud.vanilla",
                        () -> c.hideVanillaBars,
                        () -> c.hideVanillaBars = !c.hideVanillaBars);
                toggle(
                        "orbhud.hide_actionbar",
                        () -> c.hideActionbar,
                        () -> c.hideActionbar = !c.hideActionbar);
                rows.add(
                        "lus.size",
                        UiText.of("lus.size"),
                        List.of(
                                new Slider(
                                        .65,
                                        1.25,
                                        () -> c.orbScale,
                                        v -> c.orbScale = Math.round(v * 100) / 100d,
                                        v -> Math.round(v * 100) + "%")));
                percentSetting("hud.opacity", 0, 1, () -> c.orbOpacity, v -> c.orbOpacity = v);
                pixelSetting(
                        "hud.border_width", 8, () -> c.orbBorderWidth, v -> c.orbBorderWidth = v);
                colorSettingWithThemeReset(
                        "hud.color.border",
                        "hud.border_theme",
                        c.orbBorderColor == 0 ? c.clickGui.accent : c.orbBorderColor,
                        v -> c.orbBorderColor = v,
                        () -> {
                            c.orbBorderColor = 0;
                            refresh();
                        });
            }
            case ORBS -> {
                boolean showDisplay = expanded.contains(HudSettingsLayout.Group.DISPLAY);
                rows.collapsibleHeading(
                        "ui.group.display",
                        showDisplay,
                        () -> {
                            if (!expanded.remove(HudSettingsLayout.Group.DISPLAY))
                                expanded.add(HudSettingsLayout.Group.DISPLAY);
                            refresh();
                        });
                if (showDisplay) {
                    toggle("hud.life_enabled", () -> c.lifeOrb, () -> c.lifeOrb = !c.lifeOrb);
                    toggle("hud.mana_enabled", () -> c.manaOrb, () -> c.manaOrb = !c.manaOrb);
                    toggle(
                            "hud.overflow",
                            () -> c.showOverflow,
                            () -> c.showOverflow = !c.showOverflow);
                    toggle(
                            "hud.vitality",
                            () -> c.showVitality,
                            () -> c.showVitality = !c.showVitality);
                    toggle(
                            "hud.experience",
                            () -> c.experienceBar,
                            () -> c.experienceBar = !c.experienceBar);
                    toggle(
                            "hud.defense",
                            () -> c.hudText.showDefense,
                            () -> c.hudText.showDefense = !c.hudText.showDefense);
                    toggle(
                            "hud.reduction",
                            () -> c.hudText.showReduction,
                            () -> c.hudText.showReduction = !c.hudText.showReduction);
                }
                boolean showColors = expanded.contains(HudSettingsLayout.Group.COLORS);
                rows.collapsibleHeading(
                        "ui.group.colors",
                        showColors,
                        () -> {
                            if (!expanded.remove(HudSettingsLayout.Group.COLORS))
                                expanded.add(HudSettingsLayout.Group.COLORS);
                            refresh();
                        });
                if (showColors) {
                    colorSetting(
                            "hud.color.experience",
                            c.experienceColor == 0 ? c.clickGui.accent : c.experienceColor,
                            v -> c.experienceColor = v);
                    colorSetting("hud.color.life", c.lifeColor, v -> c.lifeColor = v);
                    colorSetting("hud.color.shield", c.shieldColor, v -> c.shieldColor = v);
                    colorSetting("hud.color.mana", c.manaColor, v -> c.manaColor = v);
                    colorSetting("hud.color.overflow", c.overflowColor, v -> c.overflowColor = v);
                    colorSetting("hud.color.vitality", c.vitalityColor, v -> c.vitalityColor = v);
                }
                boolean showText = expanded.contains(HudSettingsLayout.Group.TEXT_SIZES);
                rows.collapsibleHeading(
                        "ui.group.hud_text",
                        showText,
                        () -> {
                            if (!expanded.remove(HudSettingsLayout.Group.TEXT_SIZES))
                                expanded.add(HudSettingsLayout.Group.TEXT_SIZES);
                            refresh();
                        });
                if (showText) {
                    rows.note("hud.text.hint");
                    textSize(
                            "hud.text.defense",
                            () -> c.hudText.defense,
                            v -> c.hudText.defense = v);
                    textSize(
                            "hud.text.reduction",
                            () -> c.hudText.reduction,
                            v -> c.hudText.reduction = v);
                    textSize("hud.text.life", () -> c.hudText.life, v -> c.hudText.life = v);
                    textSize(
                            "hud.text.life_max",
                            () -> c.hudText.lifeMax,
                            v -> c.hudText.lifeMax = v);
                    textSize("hud.text.shield", () -> c.hudText.shield, v -> c.hudText.shield = v);
                    textSize("hud.text.mana", () -> c.hudText.mana, v -> c.hudText.mana = v);
                    textSize(
                            "hud.text.mana_max",
                            () -> c.hudText.manaMax,
                            v -> c.hudText.manaMax = v);
                    textSize(
                            "hud.text.overflow",
                            () -> c.hudText.overflow,
                            v -> c.hudText.overflow = v);
                    textSize(
                            "hud.text.vitality",
                            () -> c.hudText.vitality,
                            v -> c.hudText.vitality = v);
                    textSize(
                            "hud.text.vitality_max",
                            () -> c.hudText.vitalityMax,
                            v -> c.hudText.vitalityMax = v);
                    textSize("hud.text.level", () -> c.hudText.level, v -> c.hudText.level = v);
                }
            }
            case INVENTORY -> inventoryPanelSettings();
            case HOTBAR -> hotbarPanelSettings();
        }
    }

    private void inventoryPanelSettings() {
        var c = OrbHudClient.config.inventoryHud;
        rows.heading("hud.inventory.title");
        toggle("hud.inventory.enabled", () -> c.enabled, () -> c.enabled = !c.enabled);
        colorSettingWithThemeReset(
                "hud.inventory.color",
                "hud.inventory.theme",
                c.inventoryColor == 0 ? OrbHudClient.config.clickGui.accent : c.inventoryColor,
                v -> c.inventoryColor = v,
                () -> {
                    c.inventoryColor = 0;
                    refresh();
                });
        percentSetting(
                "hud.inventory.opacity",
                0,
                1,
                () -> c.inventoryOpacity,
                v -> c.inventoryOpacity = v);
        percentSetting(
                "hud.inventory.overall_opacity",
                0,
                1,
                () -> c.inventoryOverallOpacity,
                v -> c.inventoryOverallOpacity = v);
        percentSetting(
                "hud.inventory.size", .5, 2, () -> c.inventoryScale, v -> c.inventoryScale = v);
        rows.heading("hud.equipment.title");
        toggle(
                "hud.inventory.equipment",
                () -> c.equipment,
                () -> {
                    c.equipment = !c.equipment;
                    refresh();
                });
        toggle(
                        "hud.inventory.pet_progress",
                        () -> c.petProgress,
                        () -> {
                            c.petProgress = !c.petProgress;
                            refresh();
                        })
                .setTooltip(Tooltip.create(UiText.of("hud.inventory.pet_progress.hint")));
        var petLevel =
                toggle("hud.inventory.pet_level", () -> c.petLevel, () -> c.petLevel = !c.petLevel);
        petLevel.active = c.petProgress && c.equipment;
        petLevel.setTooltip(Tooltip.create(UiText.of("hud.inventory.pet_level.hint")));
    }

    private void hotbarPanelSettings() {
        var c = OrbHudClient.config.inventoryHud;
        rows.heading("hud.hotbar.title");
        toggle(
                "hud.hotbar.enabled",
                () -> c.replaceHotbar,
                () -> c.replaceHotbar = !c.replaceHotbar);
        colorSettingWithThemeReset(
                "hud.hotbar.color",
                "hud.hotbar.theme",
                c.hotbarColor == 0 ? OrbHudClient.config.clickGui.accent : c.hotbarColor,
                v -> c.hotbarColor = v,
                () -> {
                    c.hotbarColor = 0;
                    refresh();
                });
        percentSetting("hud.hotbar.opacity", 0, 1, () -> c.hotbarOpacity, v -> c.hotbarOpacity = v);
        percentSetting("hud.hotbar.size", .5, 2, () -> c.hotbarScale, v -> c.hotbarScale = v);
    }

    private void percentSetting(
            String key, double min, double max, DoubleSupplier getter, DoubleConsumer setter) {
        var slider =
                new Slider(
                        min,
                        max,
                        getter,
                        v -> setter.accept(Math.round(v * 100) / 100d),
                        v -> Math.round(v * 100) + "%");
        slider.keyboardStep = .01;
        rows.add(key, UiText.of(key), List.of(slider));
    }

    private void pixelSetting(
            String key, double max, DoubleSupplier getter, DoubleConsumer setter) {
        var slider =
                new Slider(
                        0,
                        max,
                        getter,
                        v -> setter.accept(Math.round(v)),
                        v -> Math.round(v) + " px");
        slider.keyboardStep = 1;
        rows.add(key, UiText.of(key), List.of(slider));
    }

    private void textSize(String key, DoubleSupplier getter, DoubleConsumer setter) {
        rows.add(
                key,
                UiText.of(key),
                List.of(
                        new Slider(
                                HudTextSettings.MIN_SCALE,
                                HudTextSettings.MAX_SCALE,
                                getter,
                                v -> setter.accept(Math.round(v * 100) / 100d),
                                v -> Math.round(v * 100) + "%")));
    }

    private void colorSetting(String key, int color, java.util.function.IntConsumer accept) {
        var button =
                new UiTheme.FlatButton(
                        Component.literal(EspConfig.color(color)),
                        () -> navigate(new ColorPickerScreen(this, color, accept)));
        button.swatch = color;
        rows.add(key, UiText.of(key), List.of(button));
    }

    private void colorSettingWithThemeReset(
            String key,
            String themeKey,
            int color,
            java.util.function.IntConsumer accept,
            Runnable resetToTheme) {
        var button =
                new UiTheme.FlatButton(
                        Component.literal(EspConfig.color(color)),
                        () -> navigate(new ColorPickerScreen(this, color, accept)));
        button.swatch = color;
        var reset = new UiTheme.FlatButton(Component.literal("↺"), resetToTheme);
        reset.setTooltip(Tooltip.create(UiText.of(themeKey)));
        var row = rows.add(key, UiText.of(key), List.of(button, reset));
        row.secondaryKey = themeKey;
    }

    // #if CHEAT
    private void leap() {
        var c = OrbHudClient.config.leap;
        rows.heading("leap.group.trigger");
        toggle(
                "leap.enabled",
                () -> c.enabled,
                () -> {
                    c.enabled = !c.enabled;
                    ManualLeap.cancel();
                });
        toggle(
                "leap.menu_only",
                () -> c.menuOnly,
                () -> {
                    c.menuOnly = !c.menuOnly;
                    ManualLeap.cancel();
                });
        rows.note("leap.trigger.hint");
        bindingSetting("leap.binding", "key.sanctuary_orbs.leap");
        rows.note("leap.binding.hint");
        rows.heading("leap.group.targets");
        rows.add(
                "leap.preset",
                UiText.of("leap.preset"),
                List.of(
                        flat(
                                c.presetKey(),
                                () -> {
                                    c.selectPreset(c.preset.next());
                                    ManualLeap.cancel();
                                    refresh();
                                })));
        rows.add(
                "leap.mode",
                UiText.of("leap.mode"),
                List.of(
                        flat(
                                c.mode.key(),
                                () -> {
                                    c.mode =
                                            c.mode == LeapConfig.Mode.NAME
                                                    ? LeapConfig.Mode.CLASS
                                                    : LeapConfig.Mode.NAME;
                                    ManualLeap.cancel();
                                    refresh();
                                })));
        toggle(
                "leap.blood",
                () -> c.disableAfterBloodOpen,
                () -> c.disableAfterBloodOpen = !c.disableAfterBloodOpen);
        toggle("leap.melody", () -> c.melodyTarget, () -> c.melodyTarget = !c.melodyTarget);
        rows.note("leap.targets.hint");
        for (var context : LeapConfig.Context.values()) {
            var target = c.targets.get(context);
            toggle(
                    context.key(),
                    () -> target.enabled,
                    () -> {
                        target.enabled = !target.enabled;
                        ManualLeap.cancel();
                    });
            if (context == LeapConfig.Context.DOOR) {
                rows.note("leap.door.hint");
                continue;
            }
            AbstractWidget widget =
                    c.mode == LeapConfig.Mode.NAME
                            ? input(
                                    target.name,
                                    16,
                                    s -> s.matches("[A-Za-z0-9_]*"),
                                    s -> {
                                        target.name = s;
                                        ManualLeap.cancel();
                                    },
                                    "leap.target")
                            : flat(
                                    target.playerClass.key(),
                                    () -> {
                                        target.playerClass = target.playerClass.next();
                                        ManualLeap.cancel();
                                        refresh();
                                    });
            rows.add(context.key() + ".target", UiText.of("leap.target"), List.of(widget));
        }
    }

    private void closeChest() {
        var c = OrbHudClient.config.closeChest;
        toggle("closechest.enabled", () -> c.enabled, () -> c.enabled = !c.enabled);
        toggle(
                "closechest.dungeon_only",
                () -> c.dungeonOnly,
                () -> c.dungeonOnly = !c.dungeonOnly);
        toggle("closechest.skip_boss", () -> c.skipBoss, () -> c.skipBoss = !c.skipBoss);
        toggle("closechest.rare_alert", () -> c.rareAlert, () -> c.rareAlert = !c.rareAlert);
        var thresh =
                new Slider(
                        0,
                        10_000_000,
                        () -> c.rareValueThreshold,
                        v -> c.rareValueThreshold = Math.round(v / 50_000.0) * 50_000L,
                        v -> {
                            long n = Math.round(v / 50_000.0) * 50_000L;
                            return n <= 0
                                    ? UiText.of("closechest.rare_threshold.off").getString()
                                    : dev.sanctuaryorbs.itemlist.MarketPrices.formatShort(n);
                        });
        thresh.keyboardStep = 50_000;
        rows.add(
                "closechest.rare_threshold",
                UiText.of("closechest.rare_threshold"),
                List.of(thresh));
        rows.note("closechest.hint");
    }

    // #endif
    private void storage() {
        var c = OrbHudClient.config.storage;
        toggle("storage.enabled", () -> c.enabled, () -> c.enabled = !c.enabled);
        bindingSetting("storage.binding", "key.sanctuary_orbs.storage");
        toggle(
                "storage.hud_interaction",
                () -> c.hudInteraction,
                () -> c.hudInteraction = !c.hudInteraction);
        integerSetting("storage.columns", 1, 6, () -> c.columns, v -> c.columns = v, "");
        var scale =
                new Slider(.5, 2, () -> c.scale, v -> c.scale = v, v -> Math.round(v * 100) + "%");
        scale.keyboardStep = .01;
        rows.add("storage.scale", UiText.of("storage.scale"), List.of(scale));
        toggle(
                "storage.show_value",
                () -> c.showValueSummary,
                () -> c.showValueSummary = !c.showValueSummary);
        toggle(
                "storage.highlight_valuable",
                () -> c.highlightValuable,
                () -> c.highlightValuable = !c.highlightValuable);
        var valThresh =
                new Slider(
                        10_000,
                        50_000_000,
                        () -> c.valueHighlightThreshold,
                        v -> c.valueHighlightThreshold = Math.round(v / 50_000.0) * 50_000L,
                        v ->
                                dev.sanctuaryorbs.itemlist.MarketPrices.formatShort(
                                        Math.round(v / 50_000.0) * 50_000L));
        valThresh.keyboardStep = 50_000;
        rows.add(
                "storage.value_threshold",
                UiText.of("storage.value_threshold"),
                List.of(valThresh));
    }

    private void inventorySearch() {
        var c = OrbHudClient.config.inventorySearch;
        toggle(
                "search.enabled",
                () -> c.enabled,
                () -> {
                    c.enabled = !c.enabled;
                    InventorySearch.reset();
                });
        bindingSetting("search.binding", "key.sanctuary_orbs.search");
        toggle("search.lore", () -> c.lore, () -> c.lore = !c.lore);
        toggle("search.ignore_case", () -> c.ignoreCase, () -> c.ignoreCase = !c.ignoreCase);
        colorSetting("search.color", c.color, v -> c.color = v);
        rows.add(
                "search.position",
                null,
                List.of(
                        flat(
                                "hud.editor",
                                () -> minecraft.gui.setScreen(new HudEditorScreen(this)))));
    }

    private void invButtons() {
        var c = dev.sanctuaryorbs.invbuttons.InvButtonsConfig.get();
        toggle(
                "invbuttons.enabled",
                () -> c.enabled,
                () -> {
                    c.enabled = !c.enabled;
                    dev.sanctuaryorbs.invbuttons.InvButtonsConfig.save();
                });
        bindingSetting("invbuttons.binding", "key.sanctuary_orbs.invbuttons");
        toggle(
                "invbuttons.tooltips",
                () -> c.showTooltips,
                () -> {
                    c.showTooltips = !c.showTooltips;
                    dev.sanctuaryorbs.invbuttons.InvButtonsConfig.save();
                });
        toggle(
                "invbuttons.hide_creative",
                () -> c.hideInCreative,
                () -> {
                    c.hideInCreative = !c.hideInCreative;
                    dev.sanctuaryorbs.invbuttons.InvButtonsConfig.save();
                });
        toggle(
                "invbuttons.grid_snap",
                () -> c.gridSnap,
                () -> {
                    c.gridSnap = !c.gridSnap;
                    dev.sanctuaryorbs.invbuttons.InvButtonsConfig.save();
                });
        toggle(
                "invbuttons.hover_expand",
                () -> c.hoverExpandFolders,
                () -> {
                    c.hoverExpandFolders = !c.hoverExpandFolders;
                    dev.sanctuaryorbs.invbuttons.InvButtonsConfig.save();
                });
        toggle(
                "invbuttons.close_on_click",
                () -> c.closeFolderOnClick,
                () -> {
                    c.closeFolderOnClick = !c.closeFolderOnClick;
                    dev.sanctuaryorbs.invbuttons.InvButtonsConfig.save();
                });
        rows.add(
                "invbuttons.open_editor",
                null,
                List.of(
                        flat(
                                "invbuttons.open_editor",
                                () -> {
                                    dev.sanctuaryorbs.invbuttons.InvButtonsConfig.save();
                                    navigate(
                                            new dev.sanctuaryorbs.invbuttons.InvButtonEditorScreen(
                                                    this));
                                })));
        rows.add(
                "invbuttons.export_code",
                null,
                List.of(
                        flat(
                                "invbuttons.export_code",
                                () -> {
                                    try {
                                        minecraft.keyboardHandler.setClipboard(
                                                dev.sanctuaryorbs.invbuttons.InvButtonLayout
                                                        .exportShareCode(c.buttons));
                                        NotificationHud.showNamed(
                                                UiText.of("invbuttons.editor.status.exported")
                                                        .getString(),
                                                true);
                                    } catch (Exception ex) {
                                        NotificationHud.showNamed(
                                                UiText.of("invbuttons.editor.status.export_failed")
                                                        .getString(),
                                                false);
                                    }
                                })));
        rows.add(
                "invbuttons.import_code",
                null,
                List.of(
                        flat(
                                "invbuttons.import_code",
                                () -> {
                                    try {
                                        var imported =
                                                dev.sanctuaryorbs.invbuttons.InvButtonLayout
                                                        .importButtons(
                                                                minecraft.keyboardHandler
                                                                        .getClipboard());
                                        c.buttons = new ArrayList<>(imported);
                                        dev.sanctuaryorbs.invbuttons.InvButtonsConfig.save();
                                        NotificationHud.showNamed(
                                                UiText.of(
                                                                "invbuttons.editor.status.imported",
                                                                imported.size())
                                                        .getString(),
                                                true);
                                        refresh();
                                    } catch (Exception ex) {
                                        NotificationHud.showNamed(
                                                UiText.of("invbuttons.editor.status.import_failed")
                                                        .getString(),
                                                false);
                                    }
                                })));
        rows.add(
                "invbuttons.open_folder",
                null,
                List.of(
                        flat(
                                "invbuttons.open_folder",
                                () -> {
                                    try {
                                        var dir =
                                                dev.sanctuaryorbs.invbuttons.InvButtonsConfig
                                                        .configDir();
                                        java.nio.file.Files.createDirectories(dir);
                                        com.mojang.blaze3d.Blaze3D.openPath(dir);
                                    } catch (Exception ignored) {
                                    }
                                })));
        rows.heading("invbuttons.profiles");
        var profiles = dev.sanctuaryorbs.invbuttons.InvButtonsConfig.getProfileNames();
        if (profiles.isEmpty()) rows.note("invbuttons.profiles.empty");
        for (String name : profiles) {
            var load =
                    flat(
                            "invbuttons.profile.load",
                            () -> {
                                if (dev.sanctuaryorbs.invbuttons.InvButtonsConfig.loadProfile(name))
                                    NotificationHud.showNamed(name, true);
                            });
            var del =
                    new UiTheme.FlatButton(
                            Component.literal("×"),
                            () -> {
                                dev.sanctuaryorbs.invbuttons.InvButtonsConfig.deleteProfile(name);
                                refresh();
                            });
            rows.add("invbuttons.profiles", Component.literal(name), List.of(load, del));
        }
    }

    private void integerSetting(
            String key, int min, int max, IntSupplier get, IntConsumer set, String suffix) {
        var slider =
                new Slider(
                        min,
                        max,
                        () -> get.getAsInt(),
                        v -> set.accept((int) Math.round(v)),
                        v -> Math.round(v) + suffix);
        slider.keyboardStep = 1;
        rows.add(key, UiText.of(key), List.of(slider));
    }

    // #if CHEAT
    private void clicker(boolean right) {
        var c = right ? OrbHudClient.config.rightClicker : OrbHudClient.config.leftClicker;
        String id = right ? "rightclicker" : "leftclicker";
        toggle(
                id + ".enabled",
                () -> c.enabled,
                () -> {
                    c.enabled = !c.enabled;
                    AutoClicker.reset(right ? 1 : 0);
                });
        bindingSetting(id + ".binding", "key.sanctuary_orbs." + id);
        rows.add(
                "clicker.toggle_mode",
                UiText.of("clicker.toggle_mode"),
                List.of(
                        flat(
                                c.modeKey(),
                                () -> {
                                    c.toggleMode = !c.toggleMode;
                                    AutoClicker.reset(right ? 1 : 0);
                                    refresh();
                                })));
        toggle("clicker.gui", () -> c.gui, () -> c.gui = !c.gui);
        integerSetting(
                "clicker.min_cps",
                1,
                20,
                () -> c.minCps,
                v -> {
                    c.minCps = v;
                    c.maxCps = Math.max(v, c.maxCps);
                },
                " CPS");
        integerSetting(
                "clicker.max_cps",
                1,
                20,
                () -> c.maxCps,
                v -> {
                    c.maxCps = v;
                    c.minCps = Math.min(v, c.minCps);
                },
                " CPS");
        if (!right) {
            toggle("clicker.term", () -> c.term, () -> c.term = !c.term);
            integerSetting("clicker.term_cps", 5, 10, () -> c.termCps, v -> c.termCps = v, " CPS");
            toggle(
                    "clicker.disable_rend",
                    () -> c.disableRend,
                    () -> c.disableRend = !c.disableRend);
        }
        toggle(
                "clicker.whitelist",
                () -> c.whitelistEnabled,
                () -> {
                    c.whitelistEnabled = !c.whitelistEnabled;
                    AutoClicker.reset(right ? 1 : 0);
                });
        rows.note("clicker.whitelist.identity");
        var add =
                flat(
                        "clicker.whitelist.add",
                        () -> {
                            if (minecraft.player != null)
                                c.addItem(AutoClicker.heldItem(minecraft.player.getMainHandItem()));
                            OrbHudClient.config.save();
                            AutoClicker.reset(right ? 1 : 0);
                            refresh();
                        });
        add.active = minecraft.player != null && !minecraft.player.getMainHandItem().isEmpty();
        var clear =
                flat(
                        "clicker.whitelist.clear",
                        () -> {
                            c.whitelist.clear();
                            OrbHudClient.config.save();
                            AutoClicker.reset(right ? 1 : 0);
                            refresh();
                        });
        clear.active = !c.whitelist.isEmpty();
        rows.add("clicker.whitelist.add", null, List.of(add));
        rows.add("clicker.whitelist.clear", null, List.of(clear));
        if (c.whitelist.isEmpty()) rows.note("clicker.whitelist.empty");
        for (var item : List.copyOf(c.whitelist)) {
            var remove =
                    flat(
                            "clicker.whitelist.remove",
                            () -> {
                                c.whitelist.remove(item);
                                OrbHudClient.config.save();
                                AutoClicker.reset(right ? 1 : 0);
                                refresh();
                            });
            rows.add("clicker.whitelist.entry", Component.literal(item.label()), List.of(remove));
            remove.setTooltip(
                    Tooltip.create(
                            Component.literal(
                                    item.kind().toUpperCase(java.util.Locale.ROOT)
                                            + ": "
                                            + item.value())));
        }
    }

    private void experiments() {
        var c = OrbHudClient.config.experiments;
        final SectionViewState state =
                buildingWindow != null ? buildingWindow.viewState : viewState;
        final ExperimentSettingsLayout.Tab activeTab = state.experimentsTab;
        final EnumSet<ExperimentSettingsLayout.Group> expanded = state.expandedExperimentGroups;
        toggle(
                "experiments.enabled",
                () -> c.enabled,
                () -> {
                    c.enabled = !c.enabled;
                    AutoExperiments.reset();
                });
        rows.note("experiments.foreground");
        var tabs = new ArrayList<UiTheme.FlatButton>(ExperimentSettingsLayout.Tab.values().length);
        for (var tab : ExperimentSettingsLayout.Tab.values()) {
            var btn =
                    flat(
                            tab.labelKey,
                            () -> {
                                state.experimentsTab = tab;
                                refresh();
                            });
            btn.selected = activeTab == tab;
            tabs.add(btn);
        }
        rows.tabBar(tabs);
        switch (activeTab) {
            case GENERAL -> {
                rows.heading("ui.group.general");
                bindingSetting("experiments.binding", "key.sanctuary_orbs.experiments");
                integerSetting(
                        "experiments.delay",
                        100,
                        1000,
                        () -> c.clickDelay,
                        v -> c.clickDelay = v,
                        " ms");
                integerSetting(
                        "experiments.variety",
                        0,
                        1000,
                        () -> c.delayVariety,
                        v -> c.delayVariety = v,
                        " ms");
                rows.heading("experiments.group.addons");
                toggle(
                        "experiments.chronomatron",
                        () -> c.chronomatron,
                        () -> c.chronomatron = !c.chronomatron);
                toggle(
                        "experiments.ultrasequencer",
                        () -> c.ultrasequencer,
                        () -> c.ultrasequencer = !c.ultrasequencer);
                toggle(
                        "experiments.auto_close",
                        () -> c.autoClose,
                        () -> c.autoClose = !c.autoClose);
                integerSetting(
                        "experiments.serum", 0, 3, () -> c.serumCount, v -> c.serumCount = v, "");
                toggle("experiments.max_xp", () -> c.maxXp, () -> c.maxXp = !c.maxXp);
            }
            case SUPERPAIRS -> {
                toggle(
                        "experiments.superpairs",
                        () -> c.superpairs,
                        () -> c.superpairs = !c.superpairs);
                integerSetting(
                        "experiments.superpairs_delay",
                        100,
                        2000,
                        () -> c.superpairsDelay,
                        v -> c.superpairsDelay = v,
                        " ms");
                rows.add(
                        "experiments.rare_list",
                        null,
                        List.of(
                                flat(
                                        "experiments.rare_list",
                                        () -> openSubScreen(new RareRewardScreen(this)))));
                boolean showStrategy = expanded.contains(ExperimentSettingsLayout.Group.STRATEGY);
                rows.collapsibleHeading(
                        "experiments.group.strategy",
                        showStrategy,
                        () -> {
                            if (!expanded.remove(ExperimentSettingsLayout.Group.STRATEGY))
                                expanded.add(ExperimentSettingsLayout.Group.STRATEGY);
                            refresh();
                        });
                if (showStrategy) {
                    toggle(
                            "experiments.hunt_ultra",
                            () -> c.huntUltraRare,
                            () -> c.huntUltraRare = !c.huntUltraRare);
                    toggle(
                            "experiments.explore_first",
                            () -> c.exploreFirst,
                            () -> {
                                c.exploreFirst = !c.exploreFirst;
                                refresh();
                            });
                    var harvest =
                            new Slider(
                                    0,
                                    20,
                                    () -> c.harvestClicks,
                                    v -> c.harvestClicks = (int) Math.round(v),
                                    v -> {
                                        int n = (int) Math.round(v);
                                        return n <= 0
                                                ? UiText.of("experiments.harvest_clicks.full")
                                                        .getString()
                                                : UiText.of("experiments.harvest_clicks.value", n)
                                                        .getString();
                                    });
                    harvest.keyboardStep = 1;
                    harvest.active = c.exploreFirst;
                    rows.add(
                            "experiments.harvest_clicks",
                            UiText.of("experiments.harvest_clicks"),
                            List.of(harvest));
                    rows.add(
                            "experiments.instant_mode",
                            UiText.of("experiments.instant_mode"),
                            List.of(
                                    flat(
                                            c.instantFindMode.key(),
                                            () -> {
                                                c.instantFindMode = c.instantFindMode.next();
                                                OrbHudClient.config.save();
                                                refresh();
                                            })));
                }
                boolean showRewards = expanded.contains(ExperimentSettingsLayout.Group.REWARDS);
                rows.collapsibleHeading(
                        "experiments.group.rewards",
                        showRewards,
                        () -> {
                            if (!expanded.remove(ExperimentSettingsLayout.Group.REWARDS))
                                expanded.add(ExperimentSettingsLayout.Group.REWARDS);
                            refresh();
                        });
                if (showRewards) {
                    toggle(
                            "experiments.pair_titanic",
                            () -> c.pairTitanicBottle,
                            () -> c.pairTitanicBottle = !c.pairTitanicBottle);
                    toggle(
                            "experiments.pair_grand",
                            () -> c.pairGrandBottle,
                            () -> c.pairGrandBottle = !c.pairGrandBottle);
                    toggle(
                            "experiments.pair_normal_bottle",
                            () -> c.pairNormalBottle,
                            () -> c.pairNormalBottle = !c.pairNormalBottle);
                    toggle(
                            "experiments.pair_xp",
                            () -> c.pairXp,
                            () -> {
                                c.pairXp = !c.pairXp;
                                refresh();
                            });
                    var minXp =
                            new Slider(
                                    0,
                                    150_000,
                                    () -> c.minXp,
                                    v -> c.minXp = (int) (Math.round(v / 1000.0) * 1000),
                                    v -> {
                                        int n = (int) (Math.round(v / 1000.0) * 1000);
                                        return n <= 0
                                                ? UiText.of("experiments.min_xp.all").getString()
                                                : (n / 1000) + "k+ XP";
                                    });
                    minXp.keyboardStep = 1000;
                    minXp.active = c.pairXp;
                    rows.add("experiments.min_xp", UiText.of("experiments.min_xp"), List.of(minXp));
                }
                boolean showAlerts = expanded.contains(ExperimentSettingsLayout.Group.ALERTS);
                rows.collapsibleHeading(
                        "experiments.group.alerts",
                        showAlerts,
                        () -> {
                            if (!expanded.remove(ExperimentSettingsLayout.Group.ALERTS))
                                expanded.add(ExperimentSettingsLayout.Group.ALERTS);
                            refresh();
                        });
                if (showAlerts) {
                    toggle(
                            "experiments.alert_ultra",
                            () -> c.alertOnUltraRare,
                            () -> c.alertOnUltraRare = !c.alertOnUltraRare);
                    toggle(
                            "experiments.pause_ultra",
                            () -> c.pauseOnUltraRare,
                            () -> c.pauseOnUltraRare = !c.pauseOnUltraRare);
                }
            }
            case FULL_AUTO -> {
                toggle(
                        "experiments.full_auto",
                        () -> c.fullAuto,
                        () -> {
                            c.fullAuto = !c.fullAuto;
                            if (!c.fullAuto) AutoExperiments.stopFullAuto();
                        });
                integerSetting(
                        "experiments.menu_delay",
                        150,
                        2000,
                        () -> c.menuDelay,
                        v -> c.menuDelay = v,
                        " ms");
                var maxRenew =
                        new Slider(
                                0,
                                3,
                                () -> c.maxRenewals,
                                v -> c.maxRenewals = (int) Math.round(v),
                                v -> {
                                    int n = (int) Math.round(v);
                                    return n <= 0
                                            ? UiText.of("experiments.max_renewals.unlimited")
                                                    .getString()
                                            : n + "";
                                });
                maxRenew.keyboardStep = 1;
                rows.add(
                        "experiments.max_renewals",
                        UiText.of("experiments.max_renewals"),
                        List.of(maxRenew));
                boolean showTiers = expanded.contains(ExperimentSettingsLayout.Group.TIERS);
                rows.collapsibleHeading(
                        "experiments.group.tiers",
                        showTiers,
                        () -> {
                            if (!expanded.remove(ExperimentSettingsLayout.Group.TIERS))
                                expanded.add(ExperimentSettingsLayout.Group.TIERS);
                            refresh();
                        });
                if (showTiers) {
                    rows.add(
                            "experiments.tier.chronomatron",
                            UiText.of("experiments.tier.chronomatron"),
                            List.of(
                                    flat(
                                            c.chronomatronTier.key(),
                                            () -> {
                                                c.chronomatronTier = c.chronomatronTier.next();
                                                refresh();
                                            })));
                    rows.add(
                            "experiments.tier.ultrasequencer",
                            UiText.of("experiments.tier.ultrasequencer"),
                            List.of(
                                    flat(
                                            c.ultrasequencerTier.key(),
                                            () -> {
                                                c.ultrasequencerTier = c.ultrasequencerTier.next();
                                                refresh();
                                            })));
                    rows.add(
                            "experiments.tier.superpairs",
                            UiText.of("experiments.tier.superpairs"),
                            List.of(
                                    flat(
                                            c.superpairsTier.key(),
                                            () -> {
                                                c.superpairsTier = c.superpairsTier.next();
                                                refresh();
                                            })));
                }
                boolean showRefill = expanded.contains(ExperimentSettingsLayout.Group.XP_REFILL);
                rows.collapsibleHeading(
                        "experiments.group.xp_refill",
                        showRefill,
                        () -> {
                            if (!expanded.remove(ExperimentSettingsLayout.Group.XP_REFILL))
                                expanded.add(ExperimentSettingsLayout.Group.XP_REFILL);
                            refresh();
                        });
                if (showRefill) {
                    toggle(
                            "experiments.refill_xp",
                            () -> c.refillXp,
                            () -> {
                                c.refillXp = !c.refillXp;
                                refresh();
                            });
                    toggle(
                            "experiments.buy_bazaar",
                            () -> c.buyFromBazaar,
                            () -> c.buyFromBazaar = !c.buyFromBazaar);
                    var grandMax =
                            new Slider(
                                    0,
                                    20,
                                    () -> c.grandBottleMax,
                                    v -> c.grandBottleMax = (int) Math.round(v),
                                    v -> {
                                        int n = (int) Math.round(v);
                                        return n <= 0
                                                ? UiText.of("experiments.grand_bottle_max.titanic")
                                                        .getString()
                                                : UiText.of("experiments.grand_bottle_max.value", n)
                                                        .getString();
                                    });
                    grandMax.keyboardStep = 1;
                    grandMax.active = c.refillXp;
                    rows.add(
                            "experiments.grand_bottle_max",
                            UiText.of("experiments.grand_bottle_max"),
                            List.of(grandMax));
                }
            }
        }
    }

    // #endif
    private void scoreboard() {
        var c = OrbHudClient.config.scoreboard;
        toggle("scoreboard.enabled", () -> c.enabled, () -> c.enabled = !c.enabled);
        toggle(
                "scoreboard.replace_title",
                () -> c.replaceTitle,
                () -> c.replaceTitle = !c.replaceTitle);
        rows.add(
                "scoreboard.custom_title",
                UiText.of("scoreboard.custom_title"),
                List.of(
                        scoreboardInput(
                                c.customTitle, s -> c.customTitle = s, "scoreboard.custom_title")));
        toggle("scoreboard.hide_date", () -> c.hideDate, () -> c.hideDate = !c.hideDate);
        toggle(
                "scoreboard.hide_server_id",
                () -> c.hideServerId,
                () -> c.hideServerId = !c.hideServerId);
        toggle("scoreboard.replace_ip", () -> c.replaceIp, () -> c.replaceIp = !c.replaceIp);
        rows.add(
                "scoreboard.server_ip",
                UiText.of("scoreboard.server_ip"),
                List.of(scoreboardInput(c.serverIp, s -> c.serverIp = s, "scoreboard.server_ip")));
    }

    private EditBox scoreboardInput(String value, Consumer<String> setter, String key) {
        var box = input(value, ScoreboardConfig.MAX_TEXT_LENGTH, s -> true, setter, key);
        box.setTooltip(Tooltip.create(UiText.of("scoreboard.format_hint")));
        return box;
    }

    private void motionBlur() {
        var c = OrbHudClient.config.motionBlur;
        toggle(
                "motionblur.enabled",
                () -> c.enabled,
                () -> {
                    c.enabled = !c.enabled;
                    MotionBlur.reset();
                });
        var slider =
                new Slider(
                        0,
                        99,
                        () -> c.strength,
                        v -> c.strength = (int) Math.round(v),
                        v -> Math.round(v) + "%");
        slider.keyboardStep = 1;
        rows.add("motionblur.strength", UiText.of("motionblur.strength"), List.of(slider));
    }

    private void itemCustomize() {
        var cfg = dev.sanctuaryorbs.customize.ItemCustomize.config();
        toggle(
                "itemcustomize.enabled",
                () -> cfg.enabled,
                () -> dev.sanctuaryorbs.customize.ItemCustomize.setEnabled(!cfg.enabled));
        liveStatus(
                "itemcustomize.status",
                () ->
                        UiText.of(
                                        "itemcustomize.status",
                                        dev.sanctuaryorbs.customize.ItemCustomize.config()
                                                .totalRules())
                                .getString());
        rows.add(
                "itemcustomize.open",
                null,
                List.of(
                        flat(
                                "itemcustomize.open",
                                () ->
                                        minecraft.gui.setScreen(
                                                new dev.sanctuaryorbs.customize.ItemCustomizeScreen(
                                                        this, false)))));
        rows.add(
                "itemcustomize.manage",
                null,
                List.of(
                        flat(
                                "itemcustomize.manage",
                                () ->
                                        minecraft.gui.setScreen(
                                                new dev.sanctuaryorbs.customize.ItemCustomizeScreen(
                                                        this, true)))));
        rows.note("itemcustomize.hint");
    }

    private void betterInput() {
        var c = OrbHudClient.config.betterInput;
        rows.heading("ui.group.behavior");
        toggle("betterinput.enabled", () -> c.enabled, () -> c.enabled = !c.enabled);
        rows.note("betterinput.hint");
        rows.add(
                "betterinput.default_mode",
                UiText.of("betterinput.default_mode"),
                List.of(
                        flat(
                                c.defaultAuctionPriceMode == BetterInputLogic.InputMode.UNDERCUT
                                        ? "betterinput.mode.undercut"
                                        : "betterinput.mode.normal",
                                () -> {
                                    c.defaultAuctionPriceMode =
                                            c.defaultAuctionPriceMode
                                                            == BetterInputLogic.InputMode.NORMAL
                                                    ? BetterInputLogic.InputMode.UNDERCUT
                                                    : BetterInputLogic.InputMode.NORMAL;
                                    OrbHudClient.config.save();
                                    populate();
                                })));
        toggle(
                "betterinput.remember_text",
                () -> c.rememberLastText,
                () -> c.rememberLastText = !c.rememberLastText);
        toggle(
                "betterinput.remember_mode",
                () -> c.rememberLastMode,
                () -> c.rememberLastMode = !c.rememberLastMode);
        rows.heading("betterinput.history");
        rows.add(
                "betterinput.clear_history",
                UiText.of("betterinput.clear_history"),
                List.of(
                        flat(
                                "betterinput.clear_history.button",
                                () -> {
                                    c.clearAllHistory();
                                    OrbHudClient.config.save();
                                    NotificationHud.showNamed(
                                            UiText.of("betterinput.clear_history.done").getString(),
                                            true);
                                    populate();
                                })));
        rows.note("betterinput.history.legend");
    }

    private void screens() {
        var c = OrbHudClient.config.screens;
        rows.heading("ui.group.behavior");
        toggle(
                "screens.protect",
                () -> c.preventClosingScreens,
                () -> c.preventClosingScreens = !c.preventClosingScreens);
        rows.note("screens.protect.hint");
        toggle(
                "screens.cursor",
                () -> c.dontResetCursor,
                () -> {
                    c.dontResetCursor = !c.dontResetCursor;
                    ScreenTweaks.CURSOR.clear();
                });
        rows.add(
                "screens.cursor_time",
                UiText.of("screens.cursor_time"),
                List.of(
                        new Slider(
                                0,
                                5000,
                                () -> c.cursorResetMillis,
                                v -> c.cursorResetMillis = (int) Math.round(v),
                                v ->
                                        v < .5
                                                ? UiText.of("screens.never").getString()
                                                : Math.round(v) + " ms")));
        rows.note("screens.cursor.hint");
        rows.heading("ui.group.servers");
        toggle(
                "screens.server_button",
                () -> c.serverListButton,
                () -> c.serverListButton = !c.serverListButton);
        toggle(
                "screens.server_scroll",
                () -> c.keepServerScroll,
                () -> c.keepServerScroll = !c.keepServerScroll);
        toggle(
                "screens.server_preview",
                () -> c.serverPreview,
                () -> c.serverPreview = !c.serverPreview);
        rows.note("screens.preview.hint");
    }

    private void languageSetting() {
        var c = OrbHudClient.config;
        var button =
                new UiTheme.FlatButton(
                        Component.literal(
                                switch (c.language) {
                                    case AUTO -> UiText.of("lus.language.auto").getString();
                                    case ZH_CN -> "简体中文";
                                    case EN_US -> "English";
                                }),
                        () -> {
                            c.language = c.language.next();
                            c.save();
                            rebuildWidgets();
                        });
        rows.heading("ui.group.language");
        rows.add("lus.language", UiText.of("lus.language"), List.of(button));
        rows.note("ui.language.hint");
    }

    private void espOverview() {
        var c = OrbHudClient.config.esp;
        rows.heading("ui.group.general");
        toggle("esp.enabled", () -> c.enabled, EspShortcut::toggle);
        bindingSetting("esp.binding", "key.sanctuary_orbs.esp");
        rows.note("esp.binding.hint");
        // #if CHEAT
        toggle("esp.through_walls", () -> !c.depthCheck, () -> c.depthCheck = !c.depthCheck);
        // #endif
        rows.note("esp.priority.hint");
        discoverySettings("esp", c.discovery);
        rows.heading("ui.group.filters");
        rows.add(
                "esp.add_rule",
                null,
                List.of(
                        flat(
                                "esp.add_rule",
                                () -> {
                                    var next = new EspConfig.Rule();
                                    next.name =
                                            UiText.of("esp.new_rule", c.rules.size() + 1)
                                                    .getString();
                                    c.rules.add(next);
                                    changed();
                                    navigate(new LusScreen("esp", next, false, ""));
                                })));
        rows.add(
                "esp.export_all",
                null,
                List.of(
                        flat(
                                "esp.export_all",
                                () -> {
                                    try {
                                        minecraft.keyboardHandler.setClipboard(
                                                ConfigShareCodec.exportEspRules(c.rules));
                                        NotificationHud.showNamed(
                                                UiText.of("share.exported").getString(), true);
                                    } catch (Exception ex) {
                                        NotificationHud.showNamed(
                                                UiText.of("share.failed").getString(), false);
                                    }
                                })));
        rows.add(
                "esp.import_rules",
                null,
                List.of(
                        flat(
                                "esp.import_rules",
                                () -> {
                                    try {
                                        var imported =
                                                ConfigShareCodec.importEspRules(
                                                        minecraft.keyboardHandler.getClipboard());
                                        c.rules.addAll(imported);
                                        changed();
                                        OrbHudClient.config.save();
                                        NotificationHud.showNamed(
                                                UiText.of("share.esp.imported", imported.size())
                                                        .getString(),
                                                true);
                                        refresh();
                                    } catch (Exception ex) {
                                        NotificationHud.showNamed(
                                                UiText.of("share.failed").getString(), false);
                                    }
                                })));
        for (var entry : c.rules) {
            int index = c.rules.indexOf(entry);
            var open =
                    new UiTheme.FlatButton(
                            Component.literal(
                                    (index + 1)
                                            + "  "
                                            + (entry.name.isBlank()
                                                    ? UiText.of("esp.unnamed").getString()
                                                    : entry.name)),
                            () -> navigate(new LusScreen("esp", entry, false, "")));
            open.swatch = entry.argb();
            var enabled =
                    new UiTheme.ToggleButton(
                            () -> entry.enabled,
                            () -> {
                                entry.enabled = !entry.enabled;
                                changed();
                                OrbHudClient.config.save();
                                NotificationHud.showNamed(entry.name, entry.enabled);
                            });
            var up =
                    new UiTheme.FlatButton(
                            Component.literal("↑"),
                            () -> {
                                ConditionModules.move(c, entry, -1);
                                changed();
                                refresh();
                            });
            up.active = index > 0;
            up.setTooltip(Tooltip.create(UiText.of("esp.up")));
            var down =
                    new UiTheme.FlatButton(
                            Component.literal("↓"),
                            () -> {
                                ConditionModules.move(c, entry, 1);
                                changed();
                                refresh();
                            });
            down.active = index < c.rules.size() - 1;
            down.setTooltip(Tooltip.create(UiText.of("esp.down")));
            rows.add("", null, List.of(open, enabled, up, down));
        }
        if (c.rules.isEmpty()) rows.note("esp.empty");
        rows.heading("esp.presets");
        for (var preset : EspPresets.ALL) {
            var addPreset =
                    flat(
                            "esp.preset.add",
                            () -> {
                                var r = preset.factory().get();
                                c.rules.add(r);
                                changed();
                                OrbHudClient.config.save();
                                NotificationHud.showNamed(r.name, true);
                                refresh();
                            });
            rows.add(preset.key(), UiText.of(preset.key()), List.of(addPreset));
        }
    }

    private void rulePage() {
        rows.add(
                "",
                null,
                List.of(
                        flat(
                                "ui.back_filters",
                                () -> navigate(new LusScreen("esp", null, false, "")))));
        rows.heading("ui.group.rule");
        rows.add(
                "esp.rule_name",
                UiText.of("esp.rule_name"),
                List.of(input(rule.name, 128, s -> true, s -> rule.name = s, "esp.rule_name")));
        toggle("esp.rule_enabled", () -> rule.enabled, () -> rule.enabled = !rule.enabled);
        var color =
                new UiTheme.FlatButton(
                        Component.literal(rule.color),
                        () -> navigate(new ColorPickerScreen(this, rule)));
        color.swatch = rule.argb();
        rows.add("esp.color", UiText.of("esp.color"), List.of(color));
        var thickness =
                new Slider(
                        1,
                        10,
                        () -> rule.width,
                        v -> rule.width = Math.round(v * 10) / 10f,
                        v -> String.format(Locale.ROOT, "%.1f px", v));
        thickness.onChange = this::changed;
        rows.add("esp.width", UiText.of("esp.width"), List.of(thickness));
        toggle("esp.tracer", () -> rule.tracer, () -> rule.tracer = !rule.tracer);
        discoveryOverride(
                "esp",
                () -> rule.discoveryOverride,
                () -> rule.discoveryOverride = !rule.discoveryOverride);
        if (rule.discoveryOverride) discoverySettings("esp", rule.discovery);
        toggle(
                "esp.simple",
                () -> rule.simpleMode,
                () -> {
                    rule.simpleMode = !rule.simpleMode;
                    refresh();
                });
        if (rule.simpleMode) {
            rows.add(
                    "esp.name_contains",
                    UiText.of("esp.name_contains"),
                    List.of(
                            input(
                                    rule.nameContains,
                                    128,
                                    s -> true,
                                    s -> rule.nameContains = s,
                                    "esp.name_contains")));
            var sbMobBtn =
                    new UiTheme.FlatButton(
                            Component.literal(EspSkyblockMobTypes.label(rule.skyblockMobType)),
                            () ->
                                    navigate(
                                            new SkyblockMobTypePickerScreen(
                                                    this,
                                                    true,
                                                    rule.skyblockMobType,
                                                    id -> {
                                                        rule.skyblockMobType =
                                                                EspSkyblockMobTypes.normalize(id);
                                                        changed();
                                                        OrbHudClient.config.save();
                                                    })));
            rows.add(
                    "esp.skyblock_mob_type", UiText.of("esp.skyblock_mob_type"), List.of(sbMobBtn));
            var range =
                    new Slider(
                            1,
                            256,
                            () -> rule.maxDistance,
                            v -> rule.maxDistance = Math.round(v),
                            v -> Math.round(v) + " m");
            range.keyboardStep = 1;
            range.onChange = this::changed;
            rows.add("esp.max_distance", UiText.of("esp.max_distance"), List.of(range));
            var locBtn =
                    new UiTheme.FlatButton(
                            Component.literal(EspLocation.label(rule.location)),
                            () ->
                                    navigate(
                                            new LocationPickerScreen(
                                                    this,
                                                    true,
                                                    rule.location,
                                                    id -> {
                                                        rule.location = EspLocation.normalize(id);
                                                        changed();
                                                        OrbHudClient.config.save();
                                                    })));
            rows.add("esp.location", UiText.of("esp.location"), List.of(locBtn));
        }
        var editBlocks =
                flat("ui.open_blocks", () -> navigate(new LusScreen("esp", rule, true, "")));
        editBlocks.active = !rule.simpleMode;
        rows.add("esp.edit_conditions", null, List.of(editBlocks));
        rows.add(
                "esp.export_rule",
                null,
                List.of(
                        flat(
                                "esp.export_rule",
                                () -> {
                                    try {
                                        minecraft.keyboardHandler.setClipboard(
                                                ConfigShareCodec.exportEspRules(List.of(rule)));
                                        NotificationHud.showNamed(
                                                UiText.of("share.exported").getString(), true);
                                    } catch (Exception ex) {
                                        NotificationHud.showNamed(
                                                UiText.of("share.failed").getString(), false);
                                    }
                                })));
        rows.note(
                rule.condition != null && rule.condition.valid()
                        ? "esp.condition.ready"
                        : "esp.condition.incomplete");
        rows.add(
                "",
                null,
                List.of(
                        flat(
                                "esp.delete_rule",
                                () -> {
                                    OrbHudClient.config.esp.rules.remove(rule);
                                    changed();
                                    navigate(new LusScreen("esp", null, false, ""));
                                })));
    }

    private void discoveryOverride(String prefix, BooleanSupplier value, Runnable change) {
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
        rows.add(prefix + ".discovery_override", UiText.of("discovery.override"), List.of(button));
    }

    private void discoverySettings(String prefix, DiscoveryConfig config) {
        if (prefix.equals("esp")) rows.warning("esp.coordinate_warning");
        var send =
                new UiTheme.ToggleButton(
                        () -> config.sendCoordinates,
                        () -> {
                            config.sendCoordinates = !config.sendCoordinates;
                            NotificationHud.show(prefix + ".send_coords", config.sendCoordinates);
                        });
        rows.add(prefix + ".send_coords", UiText.of("discovery.send"), List.of(send));
        var channel =
                new UiTheme.FlatButton(
                        UiText.of(config.channel.key()),
                        () -> {
                            config.channel = config.channel.next();
                            refresh();
                        });
        rows.add(prefix + ".coords_channel", UiText.of("discovery.channel"), List.of(channel));
        var local =
                new UiTheme.ToggleButton(
                        () -> config.localCoordinates,
                        () -> {
                            config.localCoordinates = !config.localCoordinates;
                            NotificationHud.show(prefix + ".local_coords", config.localCoordinates);
                        });
        rows.add(prefix + ".local_coords", UiText.of("discovery.local"), List.of(local));
    }

    private UiTheme.ToggleButton toggle(String key, BooleanSupplier value, Runnable action) {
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
        rows.add(key, UiText.of(key), List.of(b));
        return b;
    }

    private void bindingSetting(String label, String keyId) {
        var key = net.minecraft.client.KeyMapping.get(keyId);
        var button = new UiTheme.FlatButton[1];
        button[0] =
                new UiTheme.FlatButton(
                        key.getTranslatedKeyMessage(), () -> beginBinding(key, button[0]));
        button[0].setTooltip(Tooltip.create(UiText.of("ui.bind.hint")));
        rows.add(label, UiText.of(label), List.of(button[0]));
    }

    private void beginBinding(net.minecraft.client.KeyMapping key, UiTheme.FlatButton button) {
        finishBinding(null);
        captureKey = key;
        captureButton = button;
        setFocused(null);
        captureButton.setMessage(UiText.of("ui.bind.wait"));
        captureButton.selected = true;
    }

    private void finishBinding(com.mojang.blaze3d.platform.InputConstants.Key key) {
        if (captureKey == null) return;
        if (key != null) {
            captureKey.setKey(key);
            net.minecraft.client.KeyMapping.resetMapping();
            minecraft.options.save();
        }
        if (captureButton != null) {
            captureButton.setMessage(captureKey.getTranslatedKeyMessage());
            captureButton.selected = false;
        }
        captureKey = null;
        captureButton = null;
    }

    private EditBox input(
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

    private void buildBlocks(EspCondition original, EspCondition parent, int depth) {
        if (original == null || depth > 32) return;
        boolean negated = false;
        EspCondition node = negated ? original.children.getFirst() : original;
        boolean group =
                node.type == EspCondition.Type.AND
                        || node.type == EspCondition.Type.OR
                        || node.type == EspCondition.Type.NOT;
        var widgets = new ArrayList<AbstractWidget>();
        if (group) {
            var fold =
                    new UiTheme.FlatButton(
                            Component.literal(collapsed.contains(node) ? "+" : "−"),
                            () -> {
                                if (!collapsed.remove(node)) collapsed.add(node);
                                cancelDrag();
                                refresh();
                            });
            fold.setTooltip(
                    Tooltip.create(
                            UiText.of(collapsed.contains(node) ? "ui.expand" : "ui.collapse")));
            widgets.add(fold);
            if (node.children == null) node.children = new ArrayList<>();
            if (node.type != EspCondition.Type.NOT) {
                var and =
                        flat(
                                "ui.and",
                                () -> {
                                    node.type = EspCondition.Type.AND;
                                    changed();
                                    refresh();
                                });
                and.selected = node.type == EspCondition.Type.AND;
                var or =
                        flat(
                                "ui.or",
                                () -> {
                                    node.type = EspCondition.Type.OR;
                                    changed();
                                    refresh();
                                });
                or.selected = node.type == EspCondition.Type.OR;
                widgets.add(and);
                widgets.add(or);
            }
        } else if (node.type == EspCondition.Type.NAME_CONTAINS) {
            var box = input(node.text, 128, s -> true, s -> node.text = s, "esp.name_contains");
            box.setHint(UiText.of("ui.mob_name"));
            widgets.add(box);
        } else if (node.type == EspCondition.Type.SKYBLOCK_MOB_TYPE) {
            var sbMobBtn =
                    new UiTheme.FlatButton(
                            Component.literal(EspSkyblockMobTypes.label(node.skyblockMobType)),
                            () ->
                                    navigate(
                                            new SkyblockMobTypePickerScreen(
                                                    this,
                                                    false,
                                                    node.skyblockMobType,
                                                    id -> {
                                                        node.skyblockMobType =
                                                                EspSkyblockMobTypes.normalize(id);
                                                        changed();
                                                        OrbHudClient.config.save();
                                                    })));
            widgets.add(sbMobBtn);
        } else if (node.type == EspCondition.Type.MOB_TYPE) {
            var mobBtn =
                    new UiTheme.FlatButton(
                            Component.literal(EspMobTypes.label(node.mobType)),
                            () ->
                                    navigate(
                                            new MobTypePickerScreen(
                                                    this,
                                                    false,
                                                    node.mobType,
                                                    id -> {
                                                        node.mobType = EspMobTypes.normalize(id);
                                                        changed();
                                                        OrbHudClient.config.save();
                                                    })));
            widgets.add(mobBtn);
        } else if (node.type == EspCondition.Type.IN_LOCATION) {
            var locBtn =
                    new UiTheme.FlatButton(
                            Component.literal(EspLocation.label(node.location)),
                            () ->
                                    navigate(
                                            new LocationPickerScreen(
                                                    this,
                                                    false,
                                                    node.location,
                                                    id -> {
                                                        node.location = id;
                                                        changed();
                                                        OrbHudClient.config.save();
                                                    })));
            widgets.add(locBtn);
        } else {
            widgets.add(
                    input(
                            Double.toString(node.distance),
                            12,
                            LusScreen::validDistance,
                            s -> node.distance = Double.parseDouble(s),
                            "esp.distance"));
        }
        var not =
                flat(
                        "ui.not",
                        () -> {
                            if (parent == null)
                                rule.condition = ConditionModules.toggleNot(original);
                            else
                                parent.children.set(
                                        parent.children.indexOf(original),
                                        ConditionModules.toggleNot(original));
                            selectedGroup = rule.condition;
                            changed();
                            refresh();
                        });
        not.selected = negated;
        widgets.add(not);
        widgets.add(
                new UiTheme.FlatButton(
                        Component.literal("×"),
                        () -> {
                            if (parent == null) rule.condition = null;
                            else parent.children.remove(original);
                            selectedGroup = rule.condition;
                            changed();
                            refresh();
                        }));
        var row = new Row("esp.edit_conditions", typeLabel(node.type), widgets);
        row.block = node;
        row.original = original;
        row.parent = parent;
        row.depth = depth;
        row.negated = negated;
        row.group = group;
        rows.addBlock(row, group && contentWidth >= 380 ? 32 : 48);
        if (group && !collapsed.contains(node)) {
            for (var child : new ArrayList<>(node.children)) buildBlocks(child, node, depth + 1);
            var slot = new Row("", UiText.of("ui.drop_here"), List.of());
            slot.block = node;
            slot.parent = parent;
            slot.depth = depth;
            slot.slot = true;
            rows.addBlock(slot, 26);
            row.containerEnd = slot;
        }
    }

    private static boolean validDistance(String s) {
        try {
            double n = Double.parseDouble(s);
            return Double.isFinite(n) && n >= 0;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static Component typeLabel(EspCondition.Type type) {
        return UiText.of(
                "esp.type."
                        + (type == null ? EspCondition.Type.NAME_CONTAINS : type)
                                .name()
                                .toLowerCase(Locale.ROOT));
    }

    private static int blockColor(EspCondition.Type type) {
        return switch (type) {
            case NAME_CONTAINS -> 0xff283e50;
            case SKYBLOCK_MOB_TYPE -> 0xff4c3259;
            case MOB_TYPE -> 0xff3f3554;
            case DISTANCE_GT, DISTANCE_LT -> 0xff26474a;
            case IN_LOCATION -> 0xff2e4d3b;
            case AND -> 0xff51432f;
            case OR -> 0xff443953;
            case NOT -> 0xff54333f;
        };
    }

    private boolean hit(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (!motion.interactive(System.nanoTime())) return true;
        if (captureKey != null) {
            finishBinding(
                    com.mojang.blaze3d.platform.InputConstants.Type.MOUSE.getOrCreate(e.button()));
            return true;
        }
        if (dropdownLayout) return dropdownClick(e, doubleClick);
        layoutSidebar(System.nanoTime());
        if (blocks
                && search.getValue().isBlank()
                && e.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) {
            for (var p : paletteHits)
                if (hit(e.x(), e.y(), p.x, p.y, p.w, p.h)) {
                    draggedType = p.type;
                    pressX = e.x();
                    pressY = e.y();
                    moved = false;
                    return true;
                }
            for (var n : nodeHits)
                if (hit(e.x(), e.y(), n.x, n.y, n.w, n.h)) {
                    EspCondition actual = n.node;
                    if (!n.slot
                            && actual != null
                            && actual.type == EspCondition.Type.NOT
                            && actual.children != null
                            && actual.children.size() == 1) actual = actual.children.getFirst();
                    selectedGroup = actual;
                    if (!n.slot && n.parent != null && e.x() < n.x + 18) {
                        dragged = n.node;
                        dragParent = n.parent;
                        pressX = e.x();
                        pressY = e.y();
                        moved = false;
                        return true;
                    }
                    if (n.slot) {
                        refresh();
                        return true;
                    }
                }
        }
        return super.mouseClicked(e, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (motion.closing()) return true;
        if (dropdownLayout && (movingWindow != null || movingCategory != null)) {
            if (movingCategory != null) {
                movingCategory.x = (int) (e.x() - dragOffsetX);
                movingCategory.y = (int) (e.y() - dragOffsetY);
                clampCategory(movingCategory);
            } else if (resizingWindow) {
                movingWindow.w =
                        Math.clamp(
                                (int) (e.x() - movingWindow.x),
                                Math.min(190, width - 16),
                                width - movingWindow.x - 4);
                movingWindow.h =
                        Math.clamp(
                                (int) (e.y() - movingWindow.y),
                                Math.min(110, height - 52),
                                height - movingWindow.y - 40);
                positionWindow(movingWindow);
            } else {
                movingWindow.x = (int) (e.x() - dragOffsetX);
                movingWindow.y = (int) (e.y() - dragOffsetY);
                clampWindow(movingWindow);
                positionWindow(movingWindow);
            }
            return true;
        }
        if (draggedType != null || dragged != null) {
            moved |= Math.hypot(e.x() - pressX, e.y() - pressY) > 3;
            if (e.y() < rows.getY() + 18) rows.setScrollAmount(rows.scrollAmount() - 8);
            if (e.y() > rows.getBottom() - 18) rows.setScrollAmount(rows.scrollAmount() + 8);
            return true;
        }
        return super.mouseDragged(e, dx, dy);
    }

    private EspCondition dropTarget(double x, double y) {
        for (int i = nodeHits.size() - 1; i >= 0; i--) {
            var n = nodeHits.get(i);
            if (hit(x, y, n.x, n.y, n.w, n.h)) {
                if (n.slot) return n.node;
                var actual =
                        n.node.type == EspCondition.Type.NOT && n.node.children.size() == 1
                                ? n.node.children.getFirst()
                                : n.node;
                return actual;
            }
        }
        return null;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        if (dropdownLayout && (movingWindow != null || movingCategory != null)) {
            if (resizingWindow) {
                rememberWindows();
                populate();
            }
            movingWindow = null;
            movingCategory = null;
            resizingWindow = false;
            return true;
        }
        if (draggedType != null || dragged != null) {
            EspCondition target = moved ? dropTarget(e.x(), e.y()) : selectedGroup;
            if (dragged != null && !moved) {
                cancelDrag();
                return true;
            }
            EspCondition node =
                    draggedType != null ? ConditionModules.create(draggedType) : dragged;
            EspCondition previousRoot = rule.condition;
            boolean inWorkspace =
                    !moved
                            || hit(
                                    e.x(),
                                    e.y(),
                                    rows.getX(),
                                    rows.getY(),
                                    rows.getWidth(),
                                    rows.getHeight());
            if (inWorkspace && ConditionModules.place(rule, node, dragParent, target)) {
                selectedGroup = rule.condition != previousRoot ? rule.condition : target;
                changed();
                dragMessage = "";
            } else dragMessage = UiText.of("ui.drop_invalid").getString();
            collapsed.remove(target);
            cancelDrag();
            refresh();
            return true;
        }
        return super.mouseReleased(e);
    }

    private void cancelDrag() {
        draggedType = null;
        dragged = null;
        dragParent = null;
        moved = false;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        var animation = motion.frame(System.nanoTime());
        if (animation.alpha() < .02) return;
        double alpha = UiOpacity.multiply(animation.alpha());
        g.pose().pushMatrix();
        paletteHits.clear();
        nodeHits.clear();
        NvgUi.begin(g);
        try {
            NvgUi.rounded(g, 0, 0, width, height, 0, 0xc0080a0f);
            g.pose().translate(0, (float) animation.y());
            my -= (int) Math.round(animation.y());
            if (dropdownLayout) {
                renderDropdown(g, mx, my, delta);
                return;
            }
            NvgUi.rect(g, left, top, left + panelWidth, top + panelHeight, UiTheme.BG);
            NvgUi.rect(g, left, top, left + side, top + panelHeight, UiTheme.SIDE);
            UiTheme.border(g, left, top, panelWidth, panelHeight, UiTheme.BORDER);
            g.text(
                    font,
                    font.plainSubstrByWidth("LUNACIIA", side - 24),
                    left + 12,
                    top + 16,
                    UiTheme.TEXT,
                    false);
            g.text(
                    font,
                    font.plainSubstrByWidth("Useless Stuffs", side - 24),
                    left + 12,
                    top + 16 + FontSizing.height(14),
                    UiTheme.MUTED,
                    false);
            String heading = UiText.of(sectionKey(section)).getString();
            if (rule != null) heading += " / " + rule.name;
            g.text(
                    font,
                    font.plainSubstrByWidth(heading, contentWidth),
                    contentX,
                    top + 14,
                    UiTheme.TEXT,
                    false);
            if (blocks && search.getValue().isBlank()) {
                int cols = 4;
                int cell = (contentWidth - (cols - 1) * 4) / cols;
                var types = EspCondition.Type.values();
                for (int i = 0; i < types.length; i++) {
                    int x = contentX + (i % cols) * (cell + 4),
                            y = top + 59 + FontSizing.extraHeight() * 2 + (i / cols) * 24;
                    var type = types[i];
                    NvgUi.rect(g, x, y, x + cell, y + 20, blockColor(type));
                    String label = typeLabel(type).getString();
                    if (font.width(label) > cell - 6)
                        label = font.plainSubstrByWidth(label, cell - 10) + "…";
                    g.centeredText(font, label, x + cell / 2, y + 6, UiTheme.TEXT);
                    paletteHits.add(new PaletteHit(x, y, cell, 20, type));
                }
            }
            // Avoid Screen's vanilla background; widgets retain native focus/input behavior.
            renderSidebar(g, mx, my, delta);
            for (var child : children())
                if (!sidebarButtons.contains(child)
                        && child
                                instanceof
                                net.minecraft.client.gui.components.Renderable renderable)
                    renderable.extractRenderState(g, mx, my, delta);
            if (rule != null && blocks && search.getValue().isBlank()) {
                String message = dragMessage;
                g.text(
                        font,
                        font.plainSubstrByWidth(message, contentWidth),
                        contentX,
                        top + panelHeight - 10,
                        UiTheme.MUTED,
                        false);
            }
            if (moved && (dragged != null || draggedType != null)) {
                var type = draggedType != null ? draggedType : dragged.type;
                int w = Math.min(140, contentWidth);
                g.nextStratum();
                g.fill(mx + 8, my + 8, mx + 8 + w, my + 30, blockColor(type));
                g.text(
                        font,
                        font.plainSubstrByWidth(typeLabel(type).getString(), w - 8),
                        mx + 12,
                        my + 15,
                        UiTheme.TEXT,
                        false);
            }
        } finally {
            NvgUi.end();
            g.pose().popMatrix();
            UiOpacity.restore(alpha);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        finishBinding(null);
        motion.close(System.nanoTime());
        OrbHudClient.config.save();
    }

    @Override
    public void tick() {
        long now = System.nanoTime();
        if (motion.frame(now).finished()) {
            minecraft.gui.setScreen(null);
            return;
        }
        if (windows.stream().anyMatch(w -> w.motion.frame(now).finished())) {
            rememberWindows();
            windows.removeIf(w -> w.motion.frame(now).finished());
            rebuildWidgets();
        }
    }

    @Override
    public void removed() {
        finishBinding(null);
        if (rows != null) savedScroll = rows.scrollAmount();
        rememberWindows();
        OrbHudClient.config.save();
    }

    private final class CategoryPanel {
        final String key;
        final List<String> features;
        int x, y, w = 132;
        boolean folded;

        CategoryPanel(String key, List<String> features, int x, int y) {
            this.key = key;
            this.features = features;
            this.x = x;
            this.y = y;
        }
    }

    private final class FloatingWindow {
        final UiMotion motion = new UiMotion(System.nanoTime());
        final String section;
        int x, y, w, h;
        Rows list;
        double scroll;
        final SectionViewState viewState = new SectionViewState();

        FloatingWindow(String section) {
            this.section =
                    !BuildEdition.feature(section)
                            ? "hud"
                            : section.equals("general") ? "clickgui" : section;
            w = Math.min(300, width - 16);
            h = Math.min(290, height - 56);
            x = (width - w) / 2 + windows.size() * 12;
            y = 40 + windows.size() * 12;
            clampWindow(this);
        }
    }

    private void initDropdown() {
        contentWidth = Math.min(420, width - 16);
        contentX = (width - contentWidth) / 2;
        int searchWidth = Math.min(250, width - 120);
        int searchX = (width - searchWidth - 92) / 2 + 28;
        initEditorButton(searchX - 28, height - 30, 22);
        search =
                new UiTheme.RoundedEditBox(
                        font, searchX, height - 30, searchWidth, 22, UiText.of("ui.search"));
        search.setHint(UiText.of("ui.search"));
        search.setMaxLength(120);
        search.setValue(restoredSearch);
        addRenderableWidget(search);
        dropdownDone = flat("lus.done", this::onClose);
        dropdownDone.setRectangle(58, 22, search.getRight() + 6, height - 30);
        addRenderableWidget(dropdownDone);
        rows = addRenderableWidget(new Rows(contentX, 16, contentWidth, height - 56));
        if (categories.isEmpty()) {
            for (int i = 0; i < CATEGORY_KEYS.size(); i++)
                if (!CATEGORY_FEATURES.get(i).isEmpty())
                    categories.add(
                            new CategoryPanel(
                                    CATEGORY_KEYS.get(i),
                                    CATEGORY_FEATURES.get(i),
                                    12 + categories.size() * 142,
                                    16));
        }
        int[] desired = new int[categories.size()];
        int total = 0;
        for (int i = 0; i < categories.size(); i++) {
            var c = categories.get(i);
            int preferred = Math.max(132, font.width(UiText.of(c.key)) + 34);
            for (String id : c.features)
                preferred =
                        Math.max(
                                preferred,
                                font.width(UiText.of(sectionKey(id))) + featureReserve(id));
            desired[i] = preferred;
            total += preferred;
        }
        int nextX = 12, nextY = 16, rowHeight = 0;
        for (int i = 0; i < categories.size(); i++) {
            var c = categories.get(i);
            c.w = Math.max(1, Math.min(desired[i], width - 24));
            if (!dropdownInitialized) {
                if (nextX > 12 && nextX + c.w > width - 12) {
                    nextX = 12;
                    nextY += rowHeight + 8;
                    rowHeight = 0;
                }
                c.x = nextX;
                c.y = nextY;
                nextX += c.w + 4;
                rowHeight = Math.max(rowHeight, 24 + c.features.size() * categoryRowHeight());
            }
            clampCategory(c);
        }
        if (!dropdownInitialized && !dropdownHome) windows.add(new FloatingWindow(section));
        dropdownInitialized = true;
        for (var w : windows) {
            clampWindow(w);
            w.list = addRenderableWidget(new Rows(w.x + 5, w.y + 27, w.w - 10, w.h - 33));
        }
        // Returning from a direct page while searching also rebuilds the hidden windows.
        // Empty replacement lists would clamp their scroll to zero and overwrite it later.
        if (!focusRevealed && !focusKey.isEmpty()) {
            for (var w : windows)
                if (w.section.equals(section)) w.viewState.applyFocus(section, focusKey);
        }
        if (!search.getValue().isBlank()) {
            var results = rows;
            for (var w : windows) {
                rows = w.list;
                buildingWindow = w;
                try {
                    buildSection(w.section);
                } finally {
                    buildingWindow = null;
                }
                rows.setScrollAmount(w.scroll);
            }
            rows = results;
        }
        search.setResponder(s -> {
            rememberWindows();
            populate();
        });
        populate();
        rows.setScrollAmount(savedScroll);
        if (!focusRevealed && !focusKey.isEmpty())
            for (var w : windows)
                if (w.section.equals(section))
                    w.list.reveal(SectionViewState.revealKey(section, focusKey));
        focusRevealed = true;
    }

    private int categoryRowHeight() {
        return FontSizing.height(23);
    }

    private static boolean toggleable(String id) {
        return Set.of(
                        "hud",
                        "esp",
                        "leap",
                        "closechest",
                        "fishing",
                        "hollows",
                        "corpses",
                        "hoppity",
                        "wolfslayer",
                        "scoreboard",
                        "motionblur",
                        "storage",
                        "search",
                        "invbuttons",
                        "leftclicker",
                        "rightclicker",
                        "experiments",
                        "itemlist",
                        "betterinput")
                .contains(id);
    }

    private static int featureReserve(String id) {
        return toggleable(id) ? 49 : 27;
    }

    private String fitLabel(String text, int width) {
        return font.width(text) <= width
                ? text
                : font.plainSubstrByWidth(text, Math.max(0, width - font.width("…"))) + "…";
    }

    private void clampCategory(CategoryPanel c) {
        c.x = Math.clamp(c.x, 4, Math.max(4, width - c.w - 4));
        c.y =
                Math.clamp(
                        c.y, 4, Math.max(4, height - 64 - c.features.size() * categoryRowHeight()));
    }

    private void clampWindow(FloatingWindow w) {
        w.w = Math.min(w.w, width - 16);
        w.h = Math.min(w.h, height - 56);
        w.x = Math.clamp(w.x, 4, Math.max(4, width - w.w - 4));
        w.y = Math.clamp(w.y, 4, Math.max(4, height - w.h - 40));
    }

    private void positionWindow(FloatingWindow w) {
        int oldX = w.list.getX(), oldY = w.list.getY();
        double scroll = w.list.scrollAmount();
        // Entry coordinates are cached by the native list; changing its bounds alone
        // only moves the viewport. Keep the current scroll instead of revealing focus.
        w.list.updateSizeAndPosition(w.w - 10, w.h - 33, w.x + 5, w.y + 27);
        w.list.setScrollAmount(scroll);
        int dx = w.list.getX() - oldX,
                dy = w.list.getY() - oldY + (int) scroll - (int) w.list.scrollAmount();
        // Keep input bounds in sync even if another mouse event arrives before rendering.
        for (var row : w.list.children())
            for (var widget : row.widgets) {
                widget.setX(widget.getX() + dx);
                widget.setY(widget.getY() + dy);
            }
    }

    private void rememberWindows() {
        for (var w : windows) if (w.list != null) w.scroll = w.list.scrollAmount();
    }

    private boolean populateDropdown() {
        boolean searching = !search.getValue().isBlank();
        rows.visible = searching;
        rows.active = searching;
        var results = rows;
        for (var w : windows) {
            w.list.visible = !searching;
            w.list.active = !searching;
            if (!searching) {
                rows = w.list;
                rows.clear();
                buildingWindow = w;
                try {
                    buildSection(w.section);
                } finally {
                    buildingWindow = null;
                }
                rows.setScrollAmount(w.scroll);
            }
        }
        rows = results;
        return !searching;
    }

    private void openWindow(String id) {
        if (openDirectFeature(id)) return;
        rememberWindows();
        var existing = windows.stream().filter(w -> w.section.equals(id)).findFirst().orElse(null);
        if (existing != null) {
            windows.remove(existing);
            windows.add(existing);
            return;
        }
        windows.add(new FloatingWindow(id));
        rebuildWidgets();
    }

    private boolean featureOn(String id) {
        if (ContainerFeatures.owns(id)) return ContainerFeatures.enabled(id);
        return switch (id) {
            case "itemlist" -> dev.sanctuaryorbs.itemlist.ItemListFeature.config.enabled;
            case "itemcustomize" -> dev.sanctuaryorbs.customize.ItemCustomize.config().enabled;
            case "betterinput" -> OrbHudClient.config.betterInput.enabled;
            case "hud" -> OrbHudClient.config.enabled;
            case "scoreboard" -> OrbHudClient.config.scoreboard.enabled;
            case "motionblur" -> OrbHudClient.config.motionBlur.enabled;
            case "esp" -> OrbHudClient.config.esp.enabled;
            // #if CHEAT
            case "leap" -> OrbHudClient.config.leap.enabled;
            case "closechest" -> OrbHudClient.config.closeChest.enabled;
            // #endif
            default -> AdventureFeatures.enabled(id);
        };
    }

    private void featureClick(String id) {
        if (ContainerFeatures.owns(id)) {
            ContainerFeatures.toggle(id);
            return;
        }
        if (Set.of("fishing", "hollows", "corpses", "hoppity", "wolfslayer").contains(id)) {
            AdventureFeatures.toggle(id);
            return;
        }
        switch (id) {
            case "itemlist" ->
                    dev.sanctuaryorbs.itemlist.ItemListFeature.setEnabled(
                            !dev.sanctuaryorbs.itemlist.ItemListFeature.config.enabled);
            case "itemcustomize" ->
                    dev.sanctuaryorbs.customize.ItemCustomize.setEnabled(
                            !dev.sanctuaryorbs.customize.ItemCustomize.config().enabled);
            case "betterinput" ->
                    OrbHudClient.config.betterInput.enabled =
                            !OrbHudClient.config.betterInput.enabled;
            case "scoreboard" ->
                    OrbHudClient.config.scoreboard.enabled =
                            !OrbHudClient.config.scoreboard.enabled;
            case "motionblur" -> {
                OrbHudClient.config.motionBlur.enabled = !OrbHudClient.config.motionBlur.enabled;
                MotionBlur.reset();
            }
            case "hud" -> OrbHudClient.config.enabled = !OrbHudClient.config.enabled;
            case "esp" -> EspShortcut.toggle();
            // #if CHEAT
            case "leap" -> {
                OrbHudClient.config.leap.enabled = !OrbHudClient.config.leap.enabled;
                ManualLeap.cancel();
            }
            case "closechest" ->
                    OrbHudClient.config.closeChest.enabled =
                            !OrbHudClient.config.closeChest.enabled;
            // #endif
            default -> {
                openWindow(id);
                return;
            }
        }
        if (!id.equals("esp")) NotificationHud.show(sectionKey(id), featureOn(id));
        OrbHudClient.config.save();
    }

    private boolean dropdownClick(MouseButtonEvent e, boolean doubleClick) {
        if (!search.getValue().isBlank()) return super.mouseClicked(e, doubleClick);
        if (search.isMouseOver(e.x(), e.y())) {
            setFocused(search);
            return search.mouseClicked(e, doubleClick);
        }
        if (dropdownDone.isMouseOver(e.x(), e.y()))
            return dropdownDone.mouseClicked(e, doubleClick);
        if (hudEditorButton.isMouseOver(e.x(), e.y()))
            return hudEditorButton.mouseClicked(e, doubleClick);
        for (int i = windows.size() - 1; i >= 0; i--) {
            var w = windows.get(i);
            if (!hit(e.x(), e.y(), w.x, w.y, w.w, w.h)) continue;
            if (!w.motion.interactive(System.nanoTime())) return true;
            windows.remove(w);
            windows.add(w);
            setFocused(w.list);
            if (e.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT
                    && hit(e.x(), e.y(), w.x + w.w - 22, w.y, 22, 24)) {
                w.motion.close(System.nanoTime());
                return true;
            }
            if (e.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT
                    && (e.y() < w.y + 24
                            || hit(e.x(), e.y(), w.x + w.w - 10, w.y + w.h - 10, 10, 10))) {
                movingWindow = w;
                resizingWindow = e.y() >= w.y + w.h - 10;
                dragOffsetX = e.x() - w.x;
                dragOffsetY = e.y() - w.y;
                return true;
            }
            if (w.list.mouseClicked(e, doubleClick)
                    && e.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT)
                setDragging(true);
            return true;
        }
        for (int i = categories.size() - 1; i >= 0; i--) {
            var c = categories.get(i);
            if (!hit(
                    e.x(),
                    e.y(),
                    c.x,
                    c.y,
                    c.w,
                    24 + (c.folded ? 0 : c.features.size() * categoryRowHeight()))) continue;
            if (e.y() < c.y + 24) {
                if (e.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT)
                    c.folded = !c.folded;
                else if (e.button()
                        == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) {
                    movingCategory = c;
                    dragOffsetX = e.x() - c.x;
                    dragOffsetY = e.y() - c.y;
                }
            } else {
                String id = c.features.get((int) (e.y() - c.y - 24) / categoryRowHeight());
                if (e.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT
                        || e.x() > c.x + c.w - 18) openWindow(id);
                else if (e.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT)
                    featureClick(id);
            }
            return true;
        }
        setFocused(null);
        return false;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (!motion.interactive(System.nanoTime())) return true;
        if (!dropdownLayout
                && hit(x, y, left, sidebarTop(), side, sidebarBottom() - sidebarTop())) {
            sidebarScroll -= vertical * (navHeight + 2) * 2;
            layoutSidebar(System.nanoTime());
            return true;
        }
        if (dropdownLayout && search.getValue().isBlank()) {
            for (int i = windows.size() - 1; i >= 0; i--) {
                var w = windows.get(i);
                if (hit(x, y, w.x, w.y, w.w, w.h))
                    return !w.motion.interactive(System.nanoTime())
                            || w.list.mouseScrolled(x, y, horizontal, vertical);
            }
            return false;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent key) {
        if (motion.closing()) return true;
        if (captureKey != null) {
            if (key.key() == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE)
                finishBinding(null);
            else
                finishBinding(
                        key.key() == com.mojang.blaze3d.platform.InputConstants.KEY_BACKSPACE
                                        || key.key()
                                                == com.mojang.blaze3d.platform.InputConstants
                                                        .KEY_DELETE
                                ? com.mojang.blaze3d.platform.InputConstants.UNKNOWN
                                : com.mojang.blaze3d.platform.InputConstants.getKey(key));
            return true;
        }
        if (dropdownLayout
                && key.hasControlDown()
                && key.key() == com.mojang.blaze3d.platform.InputConstants.KEY_F) {
            setFocused(search);
            return true;
        }
        if (dropdownLayout
                && key.key() == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE
                && !windows.isEmpty()
                && search.getValue().isBlank()) {
            windows.getLast().motion.close(System.nanoTime());
            return true;
        }
        return super.keyPressed(key);
    }

    @Override
    public boolean charTyped(net.minecraft.client.input.CharacterEvent event) {
        return motion.closing() || captureKey != null || super.charTyped(event);
    }

    private void renderDropdown(GuiGraphicsExtractor g, int mx, int my, float delta) {
        Component tooltip = null;
        // Each window stays in one native stratum, above every part of the preceding window.
        NvgUi.end();
        g.nextStratum();
        if (!search.getValue().isBlank()) {
            NativeUi.panel(
                    g,
                    rows.getX() - 4,
                    rows.getY() - 4,
                    rows.getWidth() + 8,
                    rows.getHeight() + 8,
                    false);
            rows.extractRenderState(g, mx, my, delta);
        } else {
            for (var c : categories) {
                int rh = categoryRowHeight();
                NativeUi.panel(
                        g,
                        c.x,
                        c.y,
                        c.w,
                        24 + (c.folded ? 0 : c.features.size() * rh),
                        movingCategory == c);
                NvgUi.rounded(g, c.x + 8, c.y + 9, 3, 6, 1, UiTheme.ACCENT);
                String heading = UiText.of(c.key).getString(),
                        shortHeading = fitLabel(heading, c.w - 34);
                NvgUi.rect(g, c.x + 6, c.y + 23, c.x + c.w - 6, c.y + 24, UiTheme.BORDER);
                g.text(
                        font,
                        Component.literal(shortHeading)
                                .withStyle(net.minecraft.ChatFormatting.BOLD),
                        c.x + 17,
                        FontSizing.centeredY(c.y, 24),
                        UiTheme.TEXT,
                        false);
                if (hit(mx, my, c.x, c.y, c.w, 24))
                    tooltip = heading.equals(shortHeading) ? null : Component.literal(heading);
                g.text(
                        font,
                        c.folded ? "+" : "−",
                        c.x + c.w - 14,
                        FontSizing.centeredY(c.y, 24),
                        UiTheme.MUTED,
                        false);
                if (c.folded) continue;
                for (int i = 0; i < c.features.size(); i++) {
                    String id = c.features.get(i);
                    int y = c.y + 24 + i * rh;
                    boolean on = featureOn(id),
                            hover = hit(mx, my, c.x, y, c.w, rh),
                            toggle = toggleable(id);
                    NvgUi.rounded(
                            g,
                            c.x + 4,
                            y + 2,
                            c.w - 8,
                            rh - 4,
                            UiTheme.rounding,
                            UiTheme.mix(
                                    UiTheme.CARD, UiTheme.ACCENT, hover ? .25f : on ? .18f : 0));
                    if (on) NvgUi.rect(g, c.x + 5, y + 5, c.x + 7, y + rh - 5, UiTheme.ACCENT);
                    String full = UiText.of(sectionKey(id)).getString(),
                            label = fitLabel(full, c.w - featureReserve(id));
                    if (hover) tooltip = full.equals(label) ? null : Component.literal(full);
                    g.text(font, label, c.x + 9, FontSizing.centeredY(y, rh), UiTheme.TEXT, false);
                    if (toggle) {
                        int tx = c.x + c.w - 37, ty = y + (rh - 10) / 2;
                        NvgUi.rounded(g, tx, ty, 18, 10, 5, on ? UiTheme.ACCENT : UiTheme.BORDER);
                        NvgUi.rounded(
                                g,
                                tx + (on ? 10 : 2),
                                ty + 2,
                                6,
                                6,
                                3,
                                on ? 0xff263344 : UiTheme.MUTED);
                    }
                    g.text(
                            font,
                            "›",
                            c.x + c.w - 12,
                            FontSizing.centeredY(y, rh),
                            UiTheme.ACCENT,
                            false);
                }
            }
            for (var w : windows) {
                var animation = w.motion.frame(System.nanoTime());
                if (!UiOpacity.visible(animation.alpha())) continue;
                double alpha = UiOpacity.multiply(animation.alpha());
                g.pose().pushMatrix();
                g.pose().translate(0, (float) animation.y());
                int localY = my - (int) Math.round(animation.y());
                if (hit(mx, localY, w.x, w.y, w.w, w.h)) tooltip = null;
                try {
                    g.nextStratum();
                    NativeUi.panel(g, w.x, w.y, w.w, w.h, w == windows.getLast());
                    String full = UiText.of(sectionKey(w.section)).getString(),
                            label = fitLabel(full, w.w - 40);
                    g.text(
                            font,
                            label,
                            w.x + 11,
                            FontSizing.centeredY(w.y, 24),
                            UiTheme.TEXT,
                            false);
                    if (w.motion.interactive(System.nanoTime())
                            && !full.equals(label)
                            && hit(mx, localY, w.x, w.y, w.w - 22, 24))
                        tooltip = Component.literal(full);
                    if (hit(mx, localY, w.x + w.w - 22, w.y, 22, 24))
                        NvgUi.rounded(g, w.x + w.w - 22, w.y + 3, 18, 18, 4, UiTheme.CARD);
                    g.text(
                            font,
                            "×",
                            w.x + w.w - 15,
                            FontSizing.centeredY(w.y, 24),
                            UiTheme.TEXT,
                            false);
                    w.list.extractRenderState(g, mx, localY, delta);
                    g.text(font, "◢", w.x + w.w - 9, w.y + w.h - 10, UiTheme.MUTED, false);
                } finally {
                    g.pose().popMatrix();
                    UiOpacity.restore(alpha);
                }
            }
        }
        g.nextStratum();
        hudEditorButton.extractRenderState(g, mx, my, delta);
        search.extractRenderState(g, mx, my, delta);
        dropdownDone.extractRenderState(g, mx, my, delta);
        if (tooltip != null && motion.interactive(System.nanoTime()))
            g.setTooltipForNextFrame(font, tooltip, mx, my);
    }

    private final class Rows extends ContainerObjectSelectionList<Row> {
        Rows(int x, int y, int w, int h) {
            super(LusScreen.this.minecraft, w, h, y, 32);
            setX(x);
            centerListVertically = false;
        }

        @Override
        public int getRowWidth() {
            return getWidth() - 10;
        }

        @Override
        protected int scrollBarX() {
            return getRight() - 6;
        }

        @Override
        protected void extractScrollbar(GuiGraphicsExtractor g, int mx, int my) {
            if (scrollable())
                NativeUi.scrollbar(
                        g,
                        scrollBarX(),
                        getY(),
                        getHeight(),
                        scrollBarY(),
                        scrollerHeight(),
                        isOverScrollbar(mx, my));
        }

        @Override
        protected void extractListBackground(GuiGraphicsExtractor g) {}

        @Override
        protected void extractListSeparators(GuiGraphicsExtractor g) {}

        @Override
        protected void extractListItems(GuiGraphicsExtractor g, int mx, int my, float delta) {
            var all = children();
            for (int i = 0; i < all.size(); i++) {
                var row = all.get(i);
                if (row.heading
                        && i + 1 < all.size()
                        && !all.get(i + 1).heading
                        && !all.get(i + 1).tabStrip) {
                    int end = i + 1;
                    while (end + 1 < all.size()
                            && !all.get(end + 1).heading
                            && !all.get(end + 1).tabStrip) end++;
                    int x = getRowLeft() + 3,
                            y = all.get(i + 1).getContentY(),
                            w = getRowWidth() - 6,
                            bottom = all.get(end).getY() + all.get(end).getHeight() - 3;
                    NvgUi.rounded(g, x, y, w, bottom - y, UiTheme.rounding, UiTheme.CARD);
                    NvgUi.border(g, x, y, w, bottom - y, UiTheme.BORDER);
                }
                if (row.containerEnd != null) {
                    int w = getRowWidth() - 6,
                            indent = Math.min(row.depth * 20, Math.max(0, w - 180));
                    int x = getRowLeft() + 3 + indent,
                            y = row.getContentY() + 2,
                            h = row.containerEnd.getY() + row.containerEnd.getHeight() - y - 2;
                    if (y + h > getY() && y < getBottom()) {
                        NvgUi.rounded(
                                g,
                                x - 4,
                                y - 2,
                                w - indent + 4,
                                h + 2,
                                6,
                                UiTheme.mix(UiTheme.BG, blockColor(row.block.type), .20f));
                        NvgUi.border(
                                g,
                                x - 4,
                                y - 2,
                                w - indent + 4,
                                h + 2,
                                UiTheme.mix(UiTheme.MUTED, blockColor(row.block.type), .55f));
                    }
                }
            }
            super.extractListItems(g, mx, my, delta);
        }

        void heading(String key) {
            var row = new Row(key, UiText.of(key), List.of());
            row.heading = true;
            addEntry(row, FontSizing.height(27));
        }

        void collapsibleHeading(String key, boolean expanded, Runnable onToggle) {
            var btn = new UiTheme.FlatButton(Component.literal(expanded ? "▾" : "▸"), onToggle);
            btn.setTooltip(Tooltip.create(UiText.of(expanded ? "ui.collapse" : "ui.expand")));
            var row = new Row(key, UiText.of(key), List.of(btn));
            row.heading = true;
            row.collapsibleHeading = true;
            row.expanded = expanded;
            addEntry(row, FontSizing.height(27));
        }

        void tabBar(List<UiTheme.FlatButton> tabs) {
            if (getRowWidth() >= 260 || tabs.size() <= 2) {
                var row = new Row("", null, new ArrayList<>(tabs));
                row.tabStrip = true;
                addEntry(row, FontSizing.height(26));
            } else {
                for (int i = 0; i < tabs.size(); i += 2) {
                    var row =
                            new Row(
                                    "",
                                    null,
                                    new ArrayList<>(tabs.subList(i, Math.min(i + 2, tabs.size()))));
                    row.tabStrip = true;
                    addEntry(row, FontSizing.height(25));
                }
            }
        }

        void actionPair(String keyA, UiTheme.FlatButton a, String keyB, UiTheme.FlatButton b) {
            var row = new Row(keyA, null, List.of(a, b));
            row.secondaryKey = keyB;
            row.actionPair = true;
            addEntry(row, FontSizing.height(28));
        }

        void clear() {
            clearEntries();
        }

        Row add(String key, Component label, List<AbstractWidget> widgets) {
            if (label != null && !widgets.isEmpty())
                widgets.getFirst().setTooltip(Tooltip.create(label));
            var row = new Row(key, label, widgets);
            row.alternate = children().size() % 2 == 0;
            row.stacked =
                    label != null
                            && !widgets.isEmpty()
                            && (getRowWidth() < 210
                                    || font.width(label)
                                            > getRowWidth()
                                                    - Math.min(160, getRowWidth() / 2)
                                                    - 22);
            row.labelHeight =
                    label == null
                            ? 0
                            : font.split(label, Math.max(40, getRowWidth() - 26)).size()
                                    * FontSizing.height(11);
            addEntry(
                    row,
                    row.stacked
                            ? row.labelHeight + FontSizing.height(22) + 16
                            : FontSizing.height(32));
            return row;
        }

        void addBlock(Row row, int height) {
            addEntry(row, height + FontSizing.extraHeight() * (height > 40 ? 2 : 1));
        }

        void warning(String key) {
            var label = UiText.of(key).copy().withStyle(net.minecraft.ChatFormatting.YELLOW);
            addEntry(
                    new Row(key, label, List.of()),
                    font.split(label, getRowWidth() - 26).size() * FontSizing.height(11) + 12);
        }

        void note(String key) {
            // Keep empty/error feedback; explanatory gray descriptions are deliberately omitted.
            if (key.endsWith(".hint")
                    || key.contains("_hint")
                    || key.equals("leap.trigger.hint")
                    || key.startsWith("esp.condition.")) return;
            var label = UiText.of(key);
            addEntry(
                    new Row("", label, List.of()),
                    font.split(label, getRowWidth() - 26).size() * FontSizing.height(11) + 12);
        }

        void reveal(String key) {
            for (var row : children())
                if (row.key.equals(key) || key.equals(row.secondaryKey)) {
                    scrollToEntry(row);
                    row.highlight = true;
                    return;
                }
        }
    }

    private final class Row extends ContainerObjectSelectionList.Entry<Row> {
        final Rows owner;
        final String key;
        String secondaryKey;
        final Component label;
        final List<AbstractWidget> widgets;
        EspCondition block, original, parent;
        int depth, labelHeight;
        boolean slot,
                group,
                negated,
                highlight,
                rootSlot,
                heading,
                collapsibleHeading,
                expanded,
                tabStrip,
                actionPair,
                stacked,
                alternate;
        Row containerEnd;
        Supplier<String> liveLabel;
        private int wrapWidth = -1;
        private long wrapRevision = -1;
        private List<net.minecraft.util.FormattedCharSequence> wrapped = List.of();

        private List<net.minecraft.util.FormattedCharSequence> wrapped(int width) {
            long revision = FontSizing.revision();
            if (wrapWidth != width || wrapRevision != revision) {
                wrapped = font.split(label, width);
                wrapWidth = width;
                wrapRevision = revision;
            }
            return wrapped;
        }

        Row(String key, Component label, List<AbstractWidget> widgets) {
            this.key = key;
            this.label = label;
            this.widgets = widgets;
            this.owner = rows;
        }

        @Override
        public void extractContent(
                GuiGraphicsExtractor g, int mx, int my, boolean hovered, float delta) {
            int x = getContentX() + 3,
                    y = getContentY() + 2,
                    w = getContentWidth() - 6,
                    h = getContentHeight() - 4;
            if (liveLabel != null) {
                String text = liveLabel.get();
                g.text(font, fitLabel(text, w - 8), x + 4, y + 4, UiTheme.TEXT, false);
                if (hovered) g.setTooltipForNextFrame(font, Component.literal(text), mx, my);
                return;
            }
            if (heading) {
                NvgUi.rect(g, x, y + 5, x + 3, y + h - 3, UiTheme.ACCENT);
                g.text(
                        font,
                        label.copy().withStyle(net.minecraft.ChatFormatting.BOLD),
                        x + 9,
                        y + 7,
                        UiTheme.TEXT,
                        false);
                if (collapsibleHeading && !widgets.isEmpty()) {
                    widgets.getFirst().setRectangle(22, Math.max(16, h - 4), x + w - 24, y + 2);
                    widgets.getFirst().extractRenderState(g, mx, my, delta);
                }
                return;
            } else if (tabStrip) {
                int n = widgets.size();
                if (n > 0) {
                    int gap = 4, each = (w - 6 - gap * (n - 1)) / n;
                    for (int i = 0; i < n; i++)
                        widgets.get(i)
                                .setRectangle(
                                        Math.max(20, each),
                                        FontSizing.height(21),
                                        x + 3 + i * (each + gap),
                                        y + 1);
                }
            } else if (actionPair) {
                int gap = 4, each = (w - 6 - gap) / 2;
                widgets.get(0)
                        .setRectangle(Math.max(20, each), FontSizing.height(22), x + 3, y + 2);
                widgets.get(1)
                        .setRectangle(
                                Math.max(20, w - 6 - gap - each),
                                FontSizing.height(22),
                                x + 3 + each + gap,
                                y + 2);
                if (highlight) NvgUi.rect(g, x + 2, y + 2, x + 5, y + h - 2, UiTheme.ACCENT);
            } else if (rootSlot) {
                NvgUi.rect(g, x, y, x + w, y + h, UiTheme.CARD);
                UiTheme.border(g, x, y, w, h, UiTheme.ACCENT);
                int yy = y + 6;
                for (var line : wrapped(w - 12)) {
                    g.text(font, line, x + 6, yy, UiTheme.TEXT, false);
                    yy += FontSizing.height(11);
                }
                if (y + h > owner.getY() && y < owner.getBottom())
                    nodeHits.add(
                            new NodeHit(
                                    x,
                                    Math.max(y, owner.getY()),
                                    w,
                                    Math.min(y + h, owner.getBottom()) - Math.max(y, owner.getY()),
                                    null,
                                    null,
                                    true));
                return;
            } else if (block != null) {
                int indent = Math.min(depth * 20, Math.max(0, w - 180));
                for (int offset = 0; offset < indent; offset += 20) {
                    NvgUi.rect(g, x + offset - 3, y - 2, x + offset - 1, y + h + 2, 0xff766888);
                }
                if (indent > 0)
                    NvgUi.rect(g, x + indent - 22, y + 11, x + indent - 4, y + 13, 0xff766888);
                x += indent;
                w -= indent;
                int color = blockColor(negated ? EspCondition.Type.NOT : block.type);
                NvgUi.rect(g, x, y, x + w, y + h, slot ? UiTheme.CARD : color);
                if (group || slot) UiTheme.border(g, x, y, w, h, 0xff766888);
                // Double-width indentation and visible connector rails expose containment.
                NvgUi.rect(g, x - 3, y, x - 1, y + h, color);
                NvgUi.rect(g, x + 10, y - 2, x + 20, y, color);
                if (selectedGroup == block || highlight)
                    UiTheme.border(g, x, y, w, h, UiTheme.ACCENT);
                if (moved && (slot || group) && hit(mx, my, x, y, w, h))
                    UiTheme.border(g, x, y, w, h, 0xff8ee8be);
                if (y + h > owner.getY() && y < owner.getBottom())
                    nodeHits.add(
                            new NodeHit(
                                    x,
                                    Math.max(y, owner.getY()),
                                    w,
                                    Math.min(y + h, owner.getBottom()) - Math.max(y, owner.getY()),
                                    slot ? block : original,
                                    parent,
                                    slot));
                if (slot && moved) {
                    NvgUi.rounded(g, x + 8, y + h - 4, w - 16, 2, 1, 0xff8ee8be);
                }
                if (slot) {
                    g.text(
                            font,
                            font.plainSubstrByWidth(label.getString(), w - 12),
                            x + 6,
                            y + 5,
                            UiTheme.MUTED,
                            false);
                    return;
                }
                g.text(font, parent == null ? "◆" : "≡", x + 4, y + 6, UiTheme.TEXT, false);
                String name =
                        (negated ? UiText.of("ui.not").getString() + " · " : "")
                                + label.getString();
                boolean inline = group && getHeight() < FontSizing.height(40);
                int controlWidth = group ? 170 : 142;
                g.text(
                        font,
                        font.plainSubstrByWidth(name, inline ? w - controlWidth - 24 : w - 24),
                        x + 18,
                        y + (inline ? 8 : 5),
                        UiTheme.TEXT,
                        false);
                int controlY = y + (inline ? 2 : FontSizing.height(20));
                int start = inline ? x + w - controlWidth - 4 : x + 6,
                        available = inline ? controlWidth : w - 12;
                if (!widgets.isEmpty()) {
                    int trailing = 54;
                    int primary = widgets.size() - 2;
                    if (primary > 0) {
                        int each = (available - trailing - (primary - 1) * 4) / primary;
                        for (int i = 0; i < primary; i++)
                            widgets.get(i)
                                    .setRectangle(
                                            Math.max(24, each),
                                            FontSizing.height(20),
                                            start + i * (each + 4),
                                            controlY);
                    }
                    widgets.get(widgets.size() - 2)
                            .setRectangle(28, FontSizing.height(20), x + w - 56, controlY);
                    widgets.getLast().setRectangle(22, FontSizing.height(20), x + w - 24, controlY);
                }
            } else if (widgets.isEmpty()) {
                int yy = y + 4;
                for (var line : wrapped(w - 8)) {
                    g.text(font, line, x + 4, yy, UiTheme.MUTED, false);
                    yy += FontSizing.height(11);
                }
                return;
            } else {
                int background = UiTheme.mix(UiTheme.CARD, UiTheme.TEXT, alternate ? .025f : .055f);
                if (hovered) background = UiTheme.mix(background, UiTheme.ACCENT, .16f);
                NvgUi.rounded(g, x + 2, y, w - 4, h, Math.min(3, UiTheme.rounding), background);
                NvgUi.rect(g, x + 6, y + h - 1, x + w - 6, y + h, UiTheme.BORDER);
                if (highlight) NvgUi.rect(g, x + 2, y + 2, x + 5, y + h - 2, UiTheme.ACCENT);
                if (label != null) {
                    int control = stacked ? w - 12 : Math.min(160, w / 2);
                    if (stacked) {
                        int yy = y + 5;
                        for (var line : wrapped(w - 12)) {
                            g.text(font, line, x + 6, yy, UiTheme.TEXT, false);
                            yy += FontSizing.height(11);
                        }
                    } else
                        g.text(
                                font,
                                label,
                                x + 6,
                                FontSizing.centeredY(y + 2, FontSizing.height(22)),
                                UiTheme.TEXT,
                                false);
                    int start = stacked ? x + 6 : x + w - control - 4,
                            cy = y + (stacked ? labelHeight + 9 : 2);
                    widgets.getFirst()
                            .setRectangle(
                                    control - (widgets.size() == 2 ? 28 : 0),
                                    FontSizing.height(22),
                                    start,
                                    cy);
                    if (widgets.size() == 2)
                        widgets.get(1)
                                .setRectangle(24, FontSizing.height(22), start + control - 24, cy);
                } else if (widgets.size() == 4) {
                    // Filter-level priority controls live exclusively in the ESP overview.
                    int toggle = 44, small = 22, first = w - toggle - small * 2 - 20;
                    widgets.get(0)
                            .setRectangle(Math.max(40, first), FontSizing.height(22), x + 3, y + 2);
                    widgets.get(1)
                            .setRectangle(toggle, FontSizing.height(22), x + first + 6, y + 2);
                    widgets.get(2).setRectangle(small, FontSizing.height(22), x + w - 50, y + 2);
                    widgets.get(3).setRectangle(small, FontSizing.height(22), x + w - 25, y + 2);
                } else widgets.getFirst().setRectangle(w - 6, FontSizing.height(22), x + 3, y + 2);
            }
            for (var widget : widgets) widget.extractRenderState(g, mx, my, delta);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return widgets;
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return widgets;
        }
    }

    private final class Slider extends AbstractSliderButton {
        final double min, max;
        final DoubleSupplier getter;
        final DoubleConsumer setter;
        final DoubleFunction<String> format;
        double keyboardStep;
        Runnable onChange = () -> {};

        Slider(
                double min,
                double max,
                DoubleSupplier getter,
                DoubleConsumer setter,
                DoubleFunction<String> format) {
            super(0, 0, 140, 22, Component.empty(), (getter.getAsDouble() - min) / (max - min));
            this.min = min;
            this.max = max;
            this.getter = getter;
            this.setter = setter;
            this.format = format;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            if (getter != null) setMessage(Component.literal(format.apply(getter.getAsDouble())));
        }

        @Override
        protected void applyValue() {
            setter.accept(min + value * (max - min));
            onChange.run();
        }

        @Override
        public boolean keyPressed(net.minecraft.client.input.KeyEvent key) {
            if (active
                    && keyboardStep > 0
                    && canChangeValue
                    && (key.key() == com.mojang.blaze3d.platform.InputConstants.KEY_LEFT
                            || key.key() == com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT)) {
                setValue(
                        (Math.clamp(
                                                getter.getAsDouble()
                                                        + (key.key()
                                                                        == com.mojang.blaze3d
                                                                                .platform
                                                                                .InputConstants
                                                                                .KEY_RIGHT
                                                                ? keyboardStep
                                                                : -keyboardStep),
                                                min,
                                                max)
                                        - min)
                                / (max - min));
                return true;
            }
            return super.keyPressed(key);
        }

        @Override
        public void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
            NvgUi.rect(g, getX(), getY(), getRight(), getBottom(), UiTheme.CARD);
            NvgUi.rect(
                    g,
                    getX(),
                    getBottom() - 2,
                    getX() + (int) (value * getWidth()),
                    getBottom(),
                    UiTheme.ACCENT);
            g.centeredText(
                    font,
                    getMessage(),
                    getX() + getWidth() / 2,
                    FontSizing.centeredY(getY(), getHeight()),
                    UiTheme.TEXT);
            if (isFocused())
                UiTheme.border(g, getX(), getY(), getWidth(), getHeight(), UiTheme.ACCENT);
        }
    }
}
