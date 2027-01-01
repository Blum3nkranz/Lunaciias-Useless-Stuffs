package dev.sanctuaryorbs.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import dev.sanctuaryorbs.adventure.AdventureConfig;
import dev.sanctuaryorbs.damage.DamageNumberConfig;
import dev.sanctuaryorbs.hud.numeric.NumericConfig;
import dev.sanctuaryorbs.esp.EspConfig;
import dev.sanctuaryorbs.hud.HudPlacementConfig;
import dev.sanctuaryorbs.hud.HudStyle;
import dev.sanctuaryorbs.hud.HudTextSettings;
import dev.sanctuaryorbs.hud.InventoryHudConfig;
import dev.sanctuaryorbs.hud.NotificationConfig;
import dev.sanctuaryorbs.hud.ScoreboardConfig;
import dev.sanctuaryorbs.input.BetterInputConfig;
import dev.sanctuaryorbs.mining.GlaciteVeinConfig;
import dev.sanctuaryorbs.mining.PickaxeAbilityConfig;
import dev.sanctuaryorbs.safari.SafariConfig;
import dev.sanctuaryorbs.slayer.BlazeDaggerConfig;
import dev.sanctuaryorbs.slayer.WolfSlayerConfig;
import dev.sanctuaryorbs.storage.InventorySearchConfig;
import dev.sanctuaryorbs.storage.StorageConfig;
import dev.sanctuaryorbs.ui.ClickGuiConfig;
import dev.sanctuaryorbs.ui.MotionBlurConfig;
import dev.sanctuaryorbs.ui.NametagTweaksConfig;
import dev.sanctuaryorbs.ui.ScreenTweaksConfig;
import dev.sanctuaryorbs.ui.UiLanguage;
// #if CHEAT
import dev.sanctuaryorbs.automation.AutoClickerConfig;
import dev.sanctuaryorbs.automation.ExperimentConfig;
import dev.sanctuaryorbs.dungeon.CloseChestConfig;
import dev.sanctuaryorbs.dungeon.LeapConfig;

// #endif

public final class OrbConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    // Retain the existing config and mod ID so upgrades preserve all settings.
    private static Path path() {
        return FabricLoader.getInstance()
                .getConfigDir()
                .resolve(BuildEdition.CHEAT ? "sanctuary-orbs.json" : "lus-legit.json");
    }

    public boolean enabled = true;
    public boolean hideVanillaBars = true;
    public boolean hideActionbar = false;
    public boolean showNumbers = true;
    public boolean animate = true;
    public boolean lifeOrb = true, manaOrb = true, showOverflow = true, showVitality = true;
    public boolean experienceBar = true;
    public int experienceColor =
            0; // Zero inherits the ClickGUI accent. Custom colors are opaque ARGB.
    public int lifeColor = 0xffe92743,
            shieldColor = 0xffebf4fa,
            manaColor = 0xff347be7,
            overflowColor = 0xff20ddd7,
            vitalityColor = 0xff700f24;
    public double orbScale = 1;
    public double orbOpacity = 1;
    public InventoryHudConfig inventoryHud = new InventoryHudConfig();
    public HudPlacementConfig hudPositions = new HudPlacementConfig();
    public double orbGap = 39, orbBorderWidth = 3;
    public int orbBorderColor = 0; // Zero follows ClickGUI; custom colors are opaque ARGB.
    public NumericConfig numericHud = new NumericConfig();
    public HudStyle style = HudStyle.GOTHIC;
    public UiLanguage language = UiLanguage.AUTO;
    public boolean checkUpdates = true;
    public boolean telemetryEnabled = true;
    public boolean chatAutoFavoriteDrops = true;
    public long chatAutoFavoriteMinValue = 0L;
    public EspConfig esp = new EspConfig();
    public AdventureConfig.Fishing fishing = new AdventureConfig.Fishing();
    // #if CHEAT
    public AdventureConfig.Hollows hollows = new AdventureConfig.Hollows();
    // #endif
    public AdventureConfig.Corpses corpses = new AdventureConfig.Corpses();
    public AdventureConfig.Hoppity hoppity = new AdventureConfig.Hoppity();
    public SafariConfig safari = new SafariConfig();
    public WolfSlayerConfig wolfSlayer = new WolfSlayerConfig();
    public BlazeDaggerConfig blazeDagger = new BlazeDaggerConfig();
    public ScreenTweaksConfig screens = new ScreenTweaksConfig();
    public BetterInputConfig betterInput = new BetterInputConfig();
    // #if CHEAT
    public LeapConfig leap = new LeapConfig();
    public CloseChestConfig closeChest = new CloseChestConfig();
    // #endif
    public ClickGuiConfig clickGui = new ClickGuiConfig();
    public NotificationConfig notifications = new NotificationConfig();
    public ScoreboardConfig scoreboard = new ScoreboardConfig();
    public NametagTweaksConfig nametagTweaks = new NametagTweaksConfig();
    public DamageNumberConfig damageNumber = new DamageNumberConfig();
    public MotionBlurConfig motionBlur = new MotionBlurConfig();
    public HudTextSettings hudText = new HudTextSettings();
    public StorageConfig storage = new StorageConfig();
    public InventorySearchConfig inventorySearch = new InventorySearchConfig();
    public PickaxeAbilityConfig pickaxeAbility = new PickaxeAbilityConfig();
    public GlaciteVeinConfig glaciteVein = new GlaciteVeinConfig();
    // #if CHEAT
    public AutoClickerConfig leftClicker = new AutoClickerConfig(),
            rightClicker = new AutoClickerConfig();
    public ExperimentConfig experiments = new ExperimentConfig();

    // #endif
    public static OrbConfig load() {
        Path target = path();
        return load(
                !BuildEdition.CHEAT && !Files.exists(target)
                        ? target.resolveSibling("sanctuary-orbs.json")
                        : target);
    }

    public static OrbConfig load(Path path) {
        try {
            if (Files.exists(path)) {
                var json =
                        com.google.gson.JsonParser.parseString(Files.readString(path))
                                .getAsJsonObject();
                EspConfig.migrate(json);
                if (json.has("miningAssistant")
                        && json.get("miningAssistant").isJsonObject()
                        && !json.has("pickaxeAbility")) {
                    var old = json.getAsJsonObject("miningAssistant");
                    var migrated = new com.google.gson.JsonObject();
                    if (old.has("abilityBar") && old.get("abilityBar").isJsonPrimitive()) {
                        migrated.addProperty("enabled", old.get("abilityBar").getAsBoolean());
                    }
                    if (old.has("abilityBarColor")
                            && old.get("abilityBarColor").isJsonPrimitive()) {
                        migrated.addProperty("barColor", old.get("abilityBarColor").getAsInt());
                    }
                    json.add("pickaxeAbility", migrated);
                }
                var config = GSON.fromJson(json, OrbConfig.class);
                if (config != null) {
                    config.normalizeAll();
                    return config;
                }
            }
        } catch (Exception e) {
            LoggerFactory.getLogger("sanctuary_orbs")
                    .warn("Cannot read orb config; using defaults", e);
        }
        return new OrbConfig();
    }

    public void normalizeAll() {
        orbScale = Double.isFinite(orbScale) ? Math.clamp(orbScale, .65, 1.25) : 1;
        orbOpacity = Double.isFinite(orbOpacity) ? Math.clamp(orbOpacity, 0, 1) : 1;
        if (inventoryHud == null) inventoryHud = new InventoryHudConfig();
        inventoryHud.normalize();
        if (hudPositions == null) hudPositions = new HudPlacementConfig();
        hudPositions.normalize();
        orbGap = Double.isFinite(orbGap) ? Math.clamp(orbGap, 0, 80) : 39;
        orbBorderWidth = Double.isFinite(orbBorderWidth) ? Math.clamp(orbBorderWidth, 0, 8) : 3;
        if (numericHud == null) numericHud = new NumericConfig();
        numericHud.normalize();
        if (style == null) style = HudStyle.GOTHIC;
        if (language == null) language = UiLanguage.AUTO;
        chatAutoFavoriteMinValue = Math.clamp(chatAutoFavoriteMinValue, 0L, 1_000_000_000L);
        if (esp == null) esp = new EspConfig();
        esp.normalize();
        if (fishing == null) fishing = new AdventureConfig.Fishing();
        fishing.normalize();
        // #if CHEAT
        if (hollows == null) hollows = new AdventureConfig.Hollows();
        hollows.normalize();
        // #endif
        if (corpses == null) corpses = new AdventureConfig.Corpses();
        corpses.normalize();
        if (hoppity == null) hoppity = new AdventureConfig.Hoppity();
        hoppity.normalize();
        if (safari == null) safari = new SafariConfig();
        safari.normalize();
        if (wolfSlayer == null) wolfSlayer = new WolfSlayerConfig();
        wolfSlayer.normalize();
        if (blazeDagger == null) blazeDagger = new BlazeDaggerConfig();
        blazeDagger.normalize();
        if (screens == null) screens = new ScreenTweaksConfig();
        screens.normalize();
        if (betterInput == null) betterInput = new BetterInputConfig();
        betterInput.normalize();
        // #if CHEAT
        if (leap == null) leap = new LeapConfig();
        leap.normalize();
        if (closeChest == null) closeChest = new CloseChestConfig();
        closeChest.normalize();
        // #endif
        if (clickGui == null) clickGui = new ClickGuiConfig();
        clickGui.normalize();
        if (notifications == null) notifications = new NotificationConfig();
        notifications.normalize();
        if (scoreboard == null) scoreboard = new ScoreboardConfig();
        scoreboard.normalize();
        if (nametagTweaks == null) nametagTweaks = new NametagTweaksConfig();
        nametagTweaks.normalize();
        if (damageNumber == null) damageNumber = new DamageNumberConfig();
        damageNumber.normalize();
        if (motionBlur == null) motionBlur = new MotionBlurConfig();
        motionBlur.normalize();
        if (hudText == null) hudText = new HudTextSettings();
        hudText.normalize();
        if (storage == null) storage = new StorageConfig();
        storage.normalize();
        if (inventorySearch == null) inventorySearch = new InventorySearchConfig();
        if (pickaxeAbility == null) pickaxeAbility = new PickaxeAbilityConfig();
        pickaxeAbility.normalize();
        if (glaciteVein == null) glaciteVein = new GlaciteVeinConfig();
        glaciteVein.normalize();
        // #if CHEAT
        if (leftClicker == null) leftClicker = new AutoClickerConfig();
        leftClicker.normalize();
        if (rightClicker == null) rightClicker = new AutoClickerConfig();
        rightClicker.normalize();
        if (experiments == null) experiments = new ExperimentConfig();
        experiments.normalize();
        // #endif
    }

    public void save() {
        // Snapshot on the client thread; string encoding and disk IO are ordered off-thread.
        LocalWrites.replace(path(), GSON.toJsonTree(this));
    }

    public void save(Path path) {
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, GSON.toJson(this));
        } catch (Exception e) {
            LoggerFactory.getLogger("sanctuary_orbs").warn("Cannot save orb config", e);
        }
    }
}
