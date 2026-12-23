package dev.sanctuaryorbs;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;
import java.nio.file.Files;
import java.nio.file.Path;

public final class OrbConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    // Retain the existing config and mod ID so upgrades preserve all settings.
    private static Path path() { return FabricLoader.getInstance().getConfigDir().resolve(BuildEdition.CHEAT?"sanctuary-orbs.json":"lus-legit.json"); }
    public boolean enabled = true;
    public boolean hideVanillaBars = true;
    public boolean hideActionbar = false;
    public boolean showNumbers = true;
    public boolean animate = true;
    public boolean lifeOrb = true, manaOrb = true, showOverflow = true, showVitality = true;
    public boolean experienceBar=true;
    public int experienceColor=0; // Zero inherits the ClickGUI accent. Custom colors are opaque ARGB.
    public int lifeColor=0xffe92743, shieldColor=0xffebf4fa, manaColor=0xff347be7, overflowColor=0xff20ddd7, vitalityColor=0xff700f24;
    public double orbScale = 1;
    public double orbOpacity = 1;
    public InventoryHudConfig inventoryHud = new InventoryHudConfig();
    public HudPlacementConfig hudPositions = new HudPlacementConfig();
    public double orbGap=39,orbBorderWidth=3;
    public int orbBorderColor=0; // Zero follows ClickGUI; custom colors are opaque ARGB.
    public HudStyle style = HudStyle.GOTHIC;
    public UiLanguage language = UiLanguage.AUTO;
    public boolean checkUpdates = true;
    public EspConfig esp = new EspConfig();
    public AdventureConfig.Fishing fishing=new AdventureConfig.Fishing();
// #if CHEAT
    public AdventureConfig.Hollows hollows=new AdventureConfig.Hollows();
// #endif
    public AdventureConfig.Corpses corpses=new AdventureConfig.Corpses();
    public AdventureConfig.Hoppity hoppity=new AdventureConfig.Hoppity();
    public ScreenTweaksConfig screens=new ScreenTweaksConfig();
// #if CHEAT
    public LeapConfig leap=new LeapConfig();
    public CloseChestConfig closeChest=new CloseChestConfig();
// #endif
    public ClickGuiConfig clickGui=new ClickGuiConfig();
    public NotificationConfig notifications=new NotificationConfig();
    public ScoreboardConfig scoreboard=new ScoreboardConfig();
    public MotionBlurConfig motionBlur=new MotionBlurConfig();
    public HudTextSettings hudText=new HudTextSettings();
    public StorageConfig storage=new StorageConfig();
    public InventorySearchConfig inventorySearch=new InventorySearchConfig();
// #if CHEAT
    public AutoClickerConfig leftClicker=new AutoClickerConfig(),rightClicker=new AutoClickerConfig();
    public ExperimentConfig experiments=new ExperimentConfig();
// #endif
    public static OrbConfig load() {
        Path target=path();
        return load(!BuildEdition.CHEAT&&!Files.exists(target)?target.resolveSibling("sanctuary-orbs.json"):target);
    }
    static OrbConfig load(Path path) {
        try {
            if (Files.exists(path)) {
                var json=com.google.gson.JsonParser.parseString(Files.readString(path)).getAsJsonObject();
                EspConfig.migrate(json);
                var config = GSON.fromJson(json, OrbConfig.class);
                if (config != null) {
                    config.orbScale = Double.isFinite(config.orbScale) ? Math.clamp(config.orbScale, .65, 1.25) : 1;
                    config.orbOpacity=Double.isFinite(config.orbOpacity)?Math.clamp(config.orbOpacity,0,1):1;
                    if(config.inventoryHud==null)config.inventoryHud=new InventoryHudConfig();config.inventoryHud.normalize();
                    if(config.hudPositions==null)config.hudPositions=new HudPlacementConfig();config.hudPositions.normalize();
                    config.orbGap=Double.isFinite(config.orbGap)?Math.clamp(config.orbGap,0,80):39;
                    config.orbBorderWidth=Double.isFinite(config.orbBorderWidth)?Math.clamp(config.orbBorderWidth,0,8):3;
                    if(config.style==null)config.style=HudStyle.GOTHIC;
                    if(config.language==null)config.language=UiLanguage.AUTO;
                    if(config.esp==null)config.esp=new EspConfig();
                    config.esp.normalize();
                    if(config.fishing==null)config.fishing=new AdventureConfig.Fishing();config.fishing.normalize();
// #if CHEAT
                    if(config.hollows==null)config.hollows=new AdventureConfig.Hollows();config.hollows.normalize();
// #endif
                    if(config.corpses==null)config.corpses=new AdventureConfig.Corpses();config.corpses.normalize();
                    if(config.hoppity==null)config.hoppity=new AdventureConfig.Hoppity();config.hoppity.normalize();
                    if(config.screens==null)config.screens=new ScreenTweaksConfig();
                    config.screens.normalize();
// #if CHEAT
                    if(config.leap==null)config.leap=new LeapConfig();config.leap.normalize();
                    if(config.closeChest==null)config.closeChest=new CloseChestConfig();config.closeChest.normalize();
// #endif
                    if(config.clickGui==null)config.clickGui=new ClickGuiConfig();config.clickGui.normalize();
                    if(config.notifications==null)config.notifications=new NotificationConfig();config.notifications.normalize();
                    if(config.scoreboard==null)config.scoreboard=new ScoreboardConfig();config.scoreboard.normalize();
                    if(config.motionBlur==null)config.motionBlur=new MotionBlurConfig();config.motionBlur.normalize();
                    if(config.hudText==null)config.hudText=new HudTextSettings();config.hudText.normalize();
                    if(config.storage==null)config.storage=new StorageConfig();config.storage.normalize();
                    if(config.inventorySearch==null)config.inventorySearch=new InventorySearchConfig();
// #if CHEAT
                    if(config.leftClicker==null)config.leftClicker=new AutoClickerConfig();config.leftClicker.normalize();
                    if(config.rightClicker==null)config.rightClicker=new AutoClickerConfig();config.rightClicker.normalize();
                    if(config.experiments==null)config.experiments=new ExperimentConfig();config.experiments.normalize();
// #endif
                    return config;
                }
            }
        } catch (Exception e) { LoggerFactory.getLogger("sanctuary_orbs").warn("Cannot read orb config; using defaults", e); }
        return new OrbConfig();
    }
    public void save() {
        // Snapshot on the client thread; string encoding and disk IO are ordered off-thread.
        LocalWrites.replace(path(),GSON.toJsonTree(this));
    }
    void save(Path path) {
        try { Files.createDirectories(path.getParent()); Files.writeString(path, GSON.toJson(this)); }
        catch (Exception e) { LoggerFactory.getLogger("sanctuary_orbs").warn("Cannot save orb config", e); }
    }
}
