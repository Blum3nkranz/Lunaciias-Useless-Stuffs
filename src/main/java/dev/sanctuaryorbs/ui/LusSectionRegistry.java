package dev.sanctuaryorbs.ui;

import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.adventure.AdventureConfig;
import dev.sanctuaryorbs.adventure.AdventureFeatures;
import dev.sanctuaryorbs.adventure.HoppityEggs;
import dev.sanctuaryorbs.core.BuildEdition;
import dev.sanctuaryorbs.customize.ItemCustomize;
import dev.sanctuaryorbs.damage.DamageNumberConfig;
import dev.sanctuaryorbs.damage.DamageNumberTracker;
import dev.sanctuaryorbs.esp.EspConfig;
import dev.sanctuaryorbs.esp.EspShortcut;
import dev.sanctuaryorbs.fishing.FishingHelper;
import dev.sanctuaryorbs.hud.HudTextSettings;
import dev.sanctuaryorbs.hud.InventoryHudConfig;
import dev.sanctuaryorbs.hud.NotificationHud;
import dev.sanctuaryorbs.hud.ScoreboardConfig;
import dev.sanctuaryorbs.input.BetterInput;
import dev.sanctuaryorbs.input.BetterInputConfig;
import dev.sanctuaryorbs.invbuttons.InvButtonsConfig;
import dev.sanctuaryorbs.itemlist.ItemListConfig;
import dev.sanctuaryorbs.itemlist.ItemListFeature;
import dev.sanctuaryorbs.mining.MineshaftCorpses;
import dev.sanctuaryorbs.safari.SafariConfig;
import dev.sanctuaryorbs.safari.SafariEsp;
import dev.sanctuaryorbs.slayer.BlazeDaggerConfig;
import dev.sanctuaryorbs.slayer.BlazeDaggerHelper;
import dev.sanctuaryorbs.slayer.WolfSlayerConfig;
import dev.sanctuaryorbs.slayer.WolfSlayerHelper;
import dev.sanctuaryorbs.storage.ContainerFeatures;
import dev.sanctuaryorbs.storage.InventorySearch;
import dev.sanctuaryorbs.storage.InventorySearchConfig;
import dev.sanctuaryorbs.storage.StorageConfig;
import java.util.List;
import java.util.Set;
// #if CHEAT
import dev.sanctuaryorbs.automation.AutoClicker;
import dev.sanctuaryorbs.automation.AutoClickerConfig;
import dev.sanctuaryorbs.automation.AutoExperiments;
import dev.sanctuaryorbs.automation.ExperimentConfig;
import dev.sanctuaryorbs.dungeon.CloseChestConfig;
import dev.sanctuaryorbs.dungeon.LeapConfig;
import dev.sanctuaryorbs.dungeon.ManualLeap;
import dev.sanctuaryorbs.mining.GlaciteVeinConfig;
import dev.sanctuaryorbs.mining.GlaciteVeinFeature;
import dev.sanctuaryorbs.mining.HollowsScanner;
import dev.sanctuaryorbs.mining.PickaxeAbilityConfig;
import dev.sanctuaryorbs.mining.PickaxeAbilityFeature;

// #endif

/** Single source of truth for LUS settings categories, keys, toggles, resets, and dispatch. */
final class LusSectionRegistry {
    static final List<String> CATEGORY_KEYS =
            List.of(
                    "dropdown.general",
                    "dropdown.automation",
                    "dropdown.dungeon",
                    "dropdown.inventory",
                    "dropdown.visual",
                    "dropdown.client");

    static final List<List<String>> CATEGORY_FEATURES =
            List.of(
                            List.of(
                                    "wolfslayer",
                                    "blazedagger",
                                    "pickaxeability",
                                    "glacitevein",
                                    "hollows",
                                    "corpses",
                                    "hoppity",
                                    "safari",
                                    "greenhouse",
                                    "blueprint",
                                    "betterinput"),
                            List.of("fishing", "experiments", "leftclicker", "rightclicker"),
                            List.of("leap", "closechest"),
                            List.of("itemlist", "storage", "search", "invbuttons"),
                            List.of(
                                    "hud",
                                    "esp",
                                    "scoreboard",
                                    "nametagtweaks",
                                    "damagenumber",
                                    "motionblur",
                                    "itemcustomize"),
                            List.of("screens", "chathistory", "clickgui"))
                    .stream()
                    .map(ids -> ids.stream().filter(BuildEdition::feature).toList())
                    .toList();

    private static final Set<String> TOGGLEABLE_IDS =
            Set.of(
                    "hud",
                    "esp",
                    "leap",
                    "closechest",
                    "fishing",
                    "hollows",
                    "corpses",
                    "hoppity",
                    "safari",
                    "wolfslayer",
                    "blazedagger",
                    "scoreboard",
                    "nametagtweaks",
                    "damagenumber",
                    "motionblur",
                    "storage",
                    "search",
                    "invbuttons",
                    "leftclicker",
                    "rightclicker",
                    "experiments",
                    "pickaxeability",
                    "glacitevein",
                    "itemlist",
                    "betterinput");

    private static final Set<String> RESETTABLE_IDS =
            Set.of(
                    "hud",
                    "esp",
                    "scoreboard",
                    "nametagtweaks",
                    "damagenumber",
                    "motionblur",
                    "screens",
                    "clickgui",
                    "fishing",
                    "hollows",
                    "corpses",
                    "hoppity",
                    "safari",
                    "wolfslayer",
                    "blazedagger",
                    "storage",
                    "search",
                    "itemlist",
                    "invbuttons",
                    "leap",
                    "closechest",
                    "leftclicker",
                    "rightclicker",
                    "experiments",
                    "pickaxeability",
                    "glacitevein");

    private static final Set<String> ADVENTURE_IDS =
            Set.of("fishing", "hollows", "corpses", "hoppity", "wolfslayer");

    private LusSectionRegistry() {}

    static String normalizeSection(String section) {
        return !BuildEdition.feature(section)
                ? "hud"
                : section.equals("general") ? "clickgui" : section;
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
                    "safari",
                    "wolfslayer",
                    "blazedagger",
                    "scoreboard",
                    "nametagtweaks",
                    "damagenumber",
                    "motionblur",
                    "itemcustomize",
                    "storage",
                    "search",
                    "invbuttons",
                    "leftclicker",
                    "rightclicker",
                    "experiments",
                    "pickaxeability",
                    "glacitevein",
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

    static boolean toggleable(String id) {
        return TOGGLEABLE_IDS.contains(id);
    }

    static int featureReserve(String id) {
        return toggleable(id) ? 49 : 27;
    }

    static boolean canReset(String id) {
        return RESETTABLE_IDS.contains(id);
    }

    static boolean isFeatureOn(String id) {
        if (ContainerFeatures.owns(id)) return ContainerFeatures.enabled(id);
        return switch (id) {
            case "itemlist" -> ItemListFeature.config.enabled;
            case "itemcustomize" -> ItemCustomize.config().enabled;
            case "betterinput" -> OrbHudClient.config.betterInput.enabled;
            case "hud" -> OrbHudClient.config.enabled;
            case "pickaxeability" -> OrbHudClient.config.pickaxeAbility.enabled;
            case "glacitevein" -> OrbHudClient.config.glaciteVein.enabled;
            case "safari" -> OrbHudClient.config.safari.enabled;
            case "blazedagger" -> OrbHudClient.config.blazeDagger.enabled;
            case "scoreboard" -> OrbHudClient.config.scoreboard.enabled;
            case "nametagtweaks" -> OrbHudClient.config.nametagTweaks.enabled;
            case "damagenumber" -> OrbHudClient.config.damageNumber.enabled;
            case "motionblur" -> OrbHudClient.config.motionBlur.enabled;
            case "esp" -> OrbHudClient.config.esp.enabled;
            // #if CHEAT
            case "leap" -> OrbHudClient.config.leap.enabled;
            case "closechest" -> OrbHudClient.config.closeChest.enabled;
            // #endif
            default -> AdventureFeatures.enabled(id);
        };
    }

    /** Returns true if the feature was toggled; false if the caller should open its window. */
    static boolean toggleFeature(String id) {
        if (ContainerFeatures.owns(id)) {
            ContainerFeatures.toggle(id);
            return true;
        }
        if (ADVENTURE_IDS.contains(id)) {
            AdventureFeatures.toggle(id);
            return true;
        }
        switch (id) {
            case "itemlist" -> ItemListFeature.setEnabled(!ItemListFeature.config.enabled);
            case "itemcustomize" -> ItemCustomize.setEnabled(!ItemCustomize.config().enabled);
            case "betterinput" ->
                    OrbHudClient.config.betterInput.enabled =
                            !OrbHudClient.config.betterInput.enabled;
            case "scoreboard" ->
                    OrbHudClient.config.scoreboard.enabled =
                            !OrbHudClient.config.scoreboard.enabled;
            case "nametagtweaks" ->
                    OrbHudClient.config.nametagTweaks.enabled =
                            !OrbHudClient.config.nametagTweaks.enabled;
            case "damagenumber" -> {
                OrbHudClient.config.damageNumber.enabled =
                        !OrbHudClient.config.damageNumber.enabled;
                DamageNumberTracker.clear();
            }
            case "motionblur" -> {
                OrbHudClient.config.motionBlur.enabled = !OrbHudClient.config.motionBlur.enabled;
                MotionBlur.reset();
            }
            case "hud" -> OrbHudClient.config.enabled = !OrbHudClient.config.enabled;
            case "pickaxeability" -> {
                OrbHudClient.config.pickaxeAbility.enabled =
                        !OrbHudClient.config.pickaxeAbility.enabled;
                PickaxeAbilityFeature.reset(false);
            }
            case "glacitevein" -> {
                OrbHudClient.config.glaciteVein.enabled =
                        !OrbHudClient.config.glaciteVein.enabled;
                GlaciteVeinFeature.reset();
            }
            case "safari" -> {
                OrbHudClient.config.safari.enabled = !OrbHudClient.config.safari.enabled;
                SafariEsp.clearTargets();
            }
            case "blazedagger" -> {
                OrbHudClient.config.blazeDagger.enabled =
                        !OrbHudClient.config.blazeDagger.enabled;
                BlazeDaggerHelper.reset();
            }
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
                return false;
            }
        }
        if (!id.equals("esp")) NotificationHud.show(sectionKey(id), isFeatureOn(id));
        OrbHudClient.config.save();
        return true;
    }

    static void resetSection(String id, Runnable onEspChanged) {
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
                c.numericHud = new dev.sanctuaryorbs.hud.numeric.NumericConfig();
            }
            case "esp" -> {
                c.esp = new EspConfig();
                onEspChanged.run();
            }
            case "scoreboard" -> c.scoreboard = new ScoreboardConfig();
            case "nametagtweaks" -> c.nametagTweaks = new NametagTweaksConfig();
            case "damagenumber" -> {
                c.damageNumber = new DamageNumberConfig();
                DamageNumberTracker.clear();
            }
            case "motionblur" -> {
                c.motionBlur = new MotionBlurConfig();
                MotionBlur.reset();
            }
            case "itemcustomize" -> ItemCustomize.setEnabled(true);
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
            case "pickaxeability" -> {
                c.pickaxeAbility = new PickaxeAbilityConfig();
                PickaxeAbilityFeature.reset(false);
            }
            case "glacitevein" -> {
                c.glaciteVein = new GlaciteVeinConfig();
                GlaciteVeinFeature.reset();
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
            case "safari" -> {
                c.safari = new SafariConfig();
                SafariEsp.clearTargets();
            }
            case "wolfslayer" -> {
                c.wolfSlayer = new WolfSlayerConfig();
                WolfSlayerHelper.reset();
            }
            case "blazedagger" -> {
                c.blazeDagger = new BlazeDaggerConfig();
                BlazeDaggerHelper.reset();
            }
            case "storage" -> c.storage = new StorageConfig();
            case "search" -> {
                c.inventorySearch = new InventorySearchConfig();
                InventorySearch.reset();
            }
            case "itemlist" -> {
                ItemListFeature.config = new ItemListConfig();
                ItemListFeature.config.save();
                ItemListFeature.bumpCatalog();
            }
            case "invbuttons" -> {
                var fresh = new InvButtonsConfig();
                fresh.buttons = InvButtonsConfig.get().buttons;
                InvButtonsConfig.set(fresh);
                InvButtonsConfig.save();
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

    static void buildSection(String id, LusSectionContext ctx, LusEspWorkspace esp) {
        switch (id) {
            case "esp" -> esp.buildPage(ctx);
            case "fishing" -> LusGameplaySections.fishing(ctx);
            // #if CHEAT
            case "hollows" -> LusGameplaySections.hollows(ctx);
            // #endif
            case "corpses" -> LusGameplaySections.corpses(ctx);
            case "hoppity" -> LusGameplaySections.hoppity(ctx);
            case "safari" -> LusGameplaySections.safari(ctx);
            case "wolfslayer" -> LusGameplaySections.wolfSlayer(ctx);
            case "blazedagger" -> LusGameplaySections.blazeDagger(ctx);
            // #if CHEAT
            case "leap" -> LusGameplaySections.leap(ctx);
            case "closechest" -> LusGameplaySections.closeChest(ctx);
            // #endif
            case "itemlist" -> LusInventorySections.itemList(ctx);
            case "storage" -> LusInventorySections.storage(ctx);
            case "search" -> LusInventorySections.inventorySearch(ctx);
            case "invbuttons" -> LusInventorySections.invButtons(ctx);
            // #if CHEAT
            case "leftclicker" -> LusGameplaySections.clicker(ctx, false);
            case "rightclicker" -> LusGameplaySections.clicker(ctx, true);
            case "experiments" -> LusGameplaySections.experiments(ctx);
            case "pickaxeability" -> LusGameplaySections.pickaxeAbility(ctx);
            case "glacitevein" -> LusGameplaySections.glaciteVein(ctx);
            // #endif
            case "scoreboard" -> LusHudSections.scoreboard(ctx);
            case "nametagtweaks" -> LusHudSections.nametagTweaks(ctx);
            case "damagenumber" -> LusHudSections.damageNumber(ctx);
            case "motionblur" -> LusHudSections.motionBlur(ctx);
            case "itemcustomize" -> LusInventorySections.itemCustomize(ctx);
            case "screens" -> LusHudSections.screens(ctx);
            case "betterinput" -> LusInventorySections.betterInput(ctx);
            case "clickgui", "general" -> LusHudSections.clickGui(ctx);
            default -> LusHudSections.hud(ctx);
        }
    }
}
