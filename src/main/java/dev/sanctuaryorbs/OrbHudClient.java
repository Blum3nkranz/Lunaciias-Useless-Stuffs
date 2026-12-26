package dev.sanctuaryorbs;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.network.chat.Component;
import org.slf4j.LoggerFactory;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

public final class OrbHudClient implements ClientModInitializer {
    public static final OrbState STATE = new OrbState();
    public static OrbConfig config;
    public static boolean preview;
    public static void openPage(String page) { openPage = page; }
    private static String openPage;
    private static Object cachedSidebarLevel,cachedSidebarObjective;
    private static Component cachedSidebarDisplay;
    private static boolean cachedHasServer,cachedOnSkyblock;
    private static long cachedLocationGeneration=-1L;
    private static net.minecraft.client.multiplayer.ClientLevel lastTickLevel;
    private static String cachedSidebarTitle;
    public static Identifier id(String path) { return Identifier.fromNamespaceAndPath("sanctuary_orbs", path); }

    @Override public void onInitializeClient() {
        config = OrbConfig.load();
        UpdateChecker.startAsyncCheck();
        dev.sanctuaryorbs.invbuttons.InvButtonsConfig.load();
        dev.sanctuaryorbs.customize.ItemCustomize.init();
        ChatHistory.init();
        BetterInput.init();
        dev.sanctuaryorbs.itemlist.HypixelItemModels.registerReloadListener();
        dev.sanctuaryorbs.itemlist.ItemListFeature.init(OrbHudClient::onSkyblock);
        ItemListHudBridge.init();
// #if CHEAT
        ManualLeap.init();
// #endif
        EspRenderer.init();WolfSlayerRenderer.init();GreenhouseProjection.init();
        NvgUiRenderer.init();
        MotionBlur.init();
        CaxtonChromaCompat.init();
        var category=KeyMapping.Category.register(id("settings"));
        var openKey=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sanctuary_orbs.settings",
            InputConstants.KEY_RSHIFT,category));
        var greenhouseKey=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sanctuary_orbs.greenhouse",com.mojang.blaze3d.platform.InputConstants.UNKNOWN.getValue(),category));
        dev.sanctuaryorbs.lite.LiteProjection.init(category);
        EspShortcut.init(category);
        AdventureFeatures.init(category);ContainerFeatures.init(category);
        dev.sanctuaryorbs.itemlist.ItemListFeature.initKeys(category);
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(client->{WolfSlayerCapture.stop("shutdown");EquipmentPetCache.flush();StorageOverlay.screenClosed();dev.sanctuaryorbs.itemlist.ItemListOverlay.shutdown();ChatHistory.shutdown();LocalWrites.await();});
        ScreenEvents.AFTER_INIT.register((client,screen,width,height)->
            ScreenEvents.afterExtract(screen).register((s,graphics,mx,my,delta)->{if(!(s instanceof HudEditorScreen))NotificationHud.render(graphics);}));
        // Observe the original message before other mods can remove its stats.
        var phase = id("observe_original_actionbar");
        ClientReceiveMessageEvents.ALLOW_GAME.addPhaseOrdering(phase, Event.DEFAULT_PHASE);
        ClientReceiveMessageEvents.ALLOW_GAME.register(phase, (message, overlay) -> {
            String raw = message.getString();
            if(!overlay)ContainerFeatures.message(raw);
            if(!overlay)EspLocation.onMessage(raw);
            if(!overlay)HoppityEggs.onMessage(raw);
            if(!overlay)MineshaftCorpses.onMessage(raw);
// #if CHEAT
            if(!overlay)AutoExperiments.onMessage(raw);
            if(!overlay)AutoCloseChest.onMessage(raw);
// #endif
            if(!overlay&&config.enabled&&(config.inventoryHud.equipment||(config.inventoryHud.petProgress&&config.inventoryHud.enabled)))EquipmentPetCache.onMessage(raw);
// #if CHEAT
            if (!overlay) ManualLeap.chat(raw);
// #endif
            return true;
        });
        // DISCONNECT can originate on Netty (observed in the user's log). State and GL texture
        // cleanup must both run on the client/render thread, including during quick reconnects.
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> client.execute(()->{if(client.getConnection()!=handler)return;reset(false);UpdateChecker.onJoin();}));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(()->{if(client.getConnection()!=null&&client.getConnection()!=handler)return;reset(true);}));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            dev.sanctuaryorbs.itemlist.ItemListFeature.tick();
            DiscoveryChat.begin(client);
            CustomEsp.tick(client);
// #if CHEAT
            ManualLeap.tick(client);
// #endif
            AdventureFeatures.tick(client);ContainerFeatures.tick(client);
            if(config.enabled&&(config.inventoryHud.equipment||config.inventoryHud.petProgress&&config.inventoryHud.enabled))EquipmentPetCache.tick(client);
            EquipmentPetCache.savePending();
            DiscoveryChat.tick(client);
            UpdateChecker.tick(client);
            if(client.level!=lastTickLevel){lastTickLevel=client.level;STATE.resolvedHealth=null;cachedSidebarLevel=null;}
            if(client.level==null||client.getConnection()==null||client.getCurrentServer()==null)STATE.clear();
            while(openKey.consumeClick())if(client.gui.screen()==null)openPage="settings";
            while(greenhouseKey.consumeClick())if(client.gui.screen()==null&&client.player!=null&&client.isWindowActive())openPage="greenhouse";
            if(openPage!=null){String page=openPage;openPage=null;client.gui.setScreen(switch(page){case "esp"->new LusScreen("esp",null,false,"");case "wolfslayer"->new LusScreen("wolfslayer",null,false,"");case "greenhouse"->new GreenhouseScreen(null);case "invbuttons"->new LusScreen("invbuttons",null,false,"");case "invbuttons_edit"->new dev.sanctuaryorbs.invbuttons.InvButtonEditorScreen(null);case "itemlist"->new LusScreen("itemlist",null,false,"");case "itemcustomize"->new dev.sanctuaryorbs.customize.ItemCustomizeScreen(null,false);case "itemcustomize_list"->new dev.sanctuaryorbs.customize.ItemCustomizeScreen(null,true);case "itemcustomize_settings"->new LusScreen("itemcustomize",null,false,"");default->new OrbSettingsScreen();});}
        });
        for (var element : new Identifier[]{VanillaHudElements.HEALTH_BAR, VanillaHudElements.ARMOR_BAR,
                VanillaHudElements.MOUNT_HEALTH, VanillaHudElements.FOOD_BAR, VanillaHudElements.EXPERIENCE_LEVEL, VanillaHudElements.INFO_BAR}) {
            HudElementRegistry.replaceElement(element, original -> (graphics, delta) -> {
                if (shouldRenderVanillaHud(StorageOverlay.active(), active(), config.hideVanillaBars)) original.extractRenderState(graphics, delta);
            });
        }
        for (var element : new Identifier[]{VanillaHudElements.AIR_BAR, VanillaHudElements.INFO_BAR_FOREGROUND, VanillaHudElements.HELD_ITEM_TOOLTIP}) {
            HudElementRegistry.replaceElement(element, original -> (graphics, delta) -> {
                if (!StorageOverlay.active()) original.extractRenderState(graphics, delta);
            });
        }
        HudElementRegistry.replaceElement(VanillaHudElements.OVERLAY_MESSAGE, original -> (graphics, delta) -> {
            if (shouldRenderVanillaHud(StorageOverlay.active(), active(), config.hideActionbar)) original.extractRenderState(graphics, delta);
        });
        HudElementRegistry.replaceElement(VanillaHudElements.HOTBAR, original -> (graphics, delta) -> {
            if (shouldRenderVanillaHud(StorageOverlay.active(), active(), config.inventoryHud.replaceHotbar)) original.extractRenderState(graphics, delta);
        });
        HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, id("orbs"), (graphics, delta) -> {
            if (active()&&!(Minecraft.getInstance().gui.screen() instanceof HudEditorScreen)) {
                OrbRenderer.render(graphics, preview);if(!StorageOverlay.active())InventoryHudRenderer.render(graphics,preview);
            }
        });
        HudElementRegistry.addLast(id("notifications"),(graphics,delta)->{
            if(Minecraft.getInstance().gui.screen()==null)NotificationHud.render(graphics);
        });
        HudElementRegistry.addLast(id("wolf_radar"),(graphics,delta)->WolfSlayerRenderer.renderHud(graphics,false));
// #if CHEAT
        HudElementRegistry.addLast(id("hollows_summary"),(graphics,delta)->HollowsSummaryHud.render(graphics,false));
// #endif
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> {
            com.mojang.brigadier.suggestion.SuggestionProvider<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource> profileSuggest = (ctx, builder) -> {
                for (String p : dev.sanctuaryorbs.invbuttons.InvButtonsConfig.getProfileNames()) builder.suggest(p);
                return builder.buildFuture();
            };
            com.mojang.brigadier.Command<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource> loadProfileCmd = ctx -> {
                String name = com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "name");
                String matched = dev.sanctuaryorbs.invbuttons.InvButtonsConfig.getProfileNames().stream()
                    .filter(p -> p.equalsIgnoreCase(name)).findFirst().orElse(null);
                if (matched != null && dev.sanctuaryorbs.invbuttons.InvButtonsConfig.loadProfile(matched)) {
                    ctx.getSource().sendFeedback(UiText.of("invbuttons.profile.loaded", matched).copy().withStyle(net.minecraft.ChatFormatting.GREEN));
                } else {
                    ctx.getSource().sendFeedback(UiText.of("invbuttons.profile.not_found", name).copy().withStyle(net.minecraft.ChatFormatting.RED));
                }
                return 1;
            };
            var lusRoot = literal("lus")
            .executes(ctx -> { openPage = "settings"; return 1; })
            .then(literal("esp").executes(ctx->{openPage="esp";return 1;}))
            .then(literal("wolf").executes(ctx->{openPage="wolfslayer";return 1;})
                .then(literal("capture").executes(ctx->{ctx.getSource().sendFeedback(Component.literal("[LUS] "+WolfSlayerCapture.command("toggle")));return 1;})
                    .then(literal("start").executes(ctx->{ctx.getSource().sendFeedback(Component.literal("[LUS] "+WolfSlayerCapture.command("start")));return 1;}))
                    .then(literal("stop").executes(ctx->{ctx.getSource().sendFeedback(Component.literal("[LUS] "+WolfSlayerCapture.command("stop")));return 1;}))
                    .then(literal("status").executes(ctx->{ctx.getSource().sendFeedback(Component.literal("[LUS] "+WolfSlayerCapture.command("status")));return 1;}))
                    .then(literal("mark").executes(ctx->{ctx.getSource().sendFeedback(Component.literal("[LUS] "+WolfSlayerCapture.command("mark")));return 1;}))))
            .then(dev.sanctuaryorbs.lite.LiteProjection.commands())
            .then(literal("greenhouse").executes(ctx->{openPage="greenhouse";return 1;}))
            .then(literal("gh").executes(ctx->{openPage="greenhouse";return 1;}))
// #if CHEAT
            .then(literal("hollows").then(literal("share").executes(ctx->{HollowsScanner.shareSummary(Minecraft.getInstance());return 1;})))
// #endif
            .then(literal("itemlist").executes(ctx->{openPage="itemlist";return 1;})
                .then(literal("refresh").executes(ctx->{dev.sanctuaryorbs.itemlist.ItemListFeature.refresh();ctx.getSource().sendFeedback(Component.literal("[LUS] ").append(dev.sanctuaryorbs.itemlist.ItemListFeature.label("已开始刷新物品百科与行情数据","Refreshing Item List & market prices")));return 1;})))
            .then(literal("invbuttons").executes(ctx->{openPage="invbuttons";return 1;})
                .then(literal("edit").executes(ctx->{openPage="invbuttons_edit";return 1;}))
                .then(literal("profile").then(net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument("name", com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                    .suggests(profileSuggest).executes(loadProfileCmd))))
            .then(literal("ib").executes(ctx->{openPage="invbuttons";return 1;})
                .then(literal("edit").executes(ctx->{openPage="invbuttons_edit";return 1;}))
                .then(literal("profile").then(net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument("name", com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                    .suggests(profileSuggest).executes(loadProfileCmd))))
            .then(literal("update").executes(ctx -> { UpdateChecker.checkNow(Minecraft.getInstance()); return 1; }))
            .then(literal("hoppity")
                .then(literal("scan").executes(ctx -> { HoppityEggs.scanNearby(Minecraft.getInstance()); return 1; }))
                .then(literal("clear").executes(ctx -> { HoppityEggs.clearFound(Minecraft.getInstance()); return 1; }))
                .then(literal("addhash").then(net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument("hash", com.mojang.brigadier.arguments.StringArgumentType.word())
                    .executes(ctx -> { HoppityEggs.addCustomHash(Minecraft.getInstance(), com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "hash")); return 1; }))))
            .then(literal("reload").executes(ctx -> { 
// #if CHEAT
ManualLeap.cancel();
// #endif
AdventureFeatures.cancel(); ContainerFeatures.reset(); config = OrbConfig.load(); dev.sanctuaryorbs.itemlist.ItemListFeature.reloadConfig(); dev.sanctuaryorbs.invbuttons.InvButtonsConfig.load(); dev.sanctuaryorbs.customize.ItemCustomize.reload(); MotionBlur.reset(); OrbRenderer.reset(); CustomEsp.invalidate(); FontSizing.invalidate();return 1; }))
            .then(literal("status").executes(ctx -> {
                var status=UiText.of("lus.status",config.enabled,preview,onSkyblock(),STATE.fresh(System.currentTimeMillis()),active());
                ctx.getSource().sendFeedback(status);
                LoggerFactory.getLogger("sanctuary_orbs").info(status.getString());
                return 1;
            }));
            dev.sanctuaryorbs.customize.ItemCustomizeCommands.register(dispatcher, lusRoot);
            var command=dispatcher.register(lusRoot);
            dispatcher.register(literal("orbhud").executes(ctx->{openPage="settings";return 1;}).redirect(command));
            if (!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("inventorybuttons")) {
                for (String alias : new String[]{"invbuttons", "inventorybuttons"}) {
                    String prefix = "/" + alias;
                    dispatcher.register(literal(alias)
                        .executes(ctx -> { openPage = "invbuttons"; return 1; })
                        .then(literal("edit").executes(ctx -> { openPage = "invbuttons_edit"; return 1; }))
                        .then(literal("help").executes(ctx -> {
                            ctx.getSource().sendFeedback(UiText.of("invbuttons.help.title").copy().withStyle(net.minecraft.ChatFormatting.GOLD));
                            ctx.getSource().sendFeedback(UiText.of("invbuttons.help.open", prefix).copy().withStyle(net.minecraft.ChatFormatting.YELLOW));
                            ctx.getSource().sendFeedback(UiText.of("invbuttons.help.edit", prefix).copy().withStyle(net.minecraft.ChatFormatting.YELLOW));
                            ctx.getSource().sendFeedback(UiText.of("invbuttons.help.profile", prefix).copy().withStyle(net.minecraft.ChatFormatting.YELLOW));
                            return 1;
                        }))
                        .then(literal("profile").then(net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument("name", com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                            .suggests(profileSuggest).executes(loadProfileCmd))));
                }
            }
        });
    }
    public static void observeActionBar(Component message) {
        if (message == null) return;
        var update = ActionBarParser.parse(message.getString());
        if (update.health() == null && update.mana() == null && update.vitality() == null && update.defense() == null && update.overflow() == null) return;
        STATE.update(update, System.currentTimeMillis());
        var player = Minecraft.getInstance().player;
        if (update.health() != null && player != null)
            STATE.resolvedHealth = ResourceMath.health(update.health(), player.getHealth(), player.getMaxHealth());
    }
    private static void reset(boolean disconnected) { WolfSlayerCapture.stop(disconnected?"disconnect":"world_change"); ContainerFeatures.reset(); BetterInput.reset(); MotionBlur.reset(); DiscoveryChat.reset(); if(disconnected)AdventureFeatures.disconnect(); else AdventureFeatures.cancel();
// #if CHEAT
ManualLeap.reset();
// #endif
if(disconnected)EquipmentPetCache.disconnected();else EquipmentPetCache.joined(Minecraft.getInstance());
NotificationHud.clear();ScreenTweaks.CURSOR.clear();STATE.clear(); preview = false; cachedSidebarLevel = null; cachedSidebarObjective = null; cachedSidebarDisplay = null; cachedSidebarTitle = null; cachedOnSkyblock = false; cachedLocationGeneration = -1L; lastTickLevel = null; EspLocation.reset(); OrbRenderer.reset(); CustomEsp.reset(); }
    static boolean shouldRenderVanillaHud(boolean storageActive, boolean orbHudActive, boolean hideWhenOrbHudActive) {
        return !storageActive && (!orbHudActive || !hideWhenOrbHudActive);
    }
    public static boolean active() {
        var mc = Minecraft.getInstance();
        return config != null && SkyblockContext.canShowHud(config.enabled,preview,mc.player!=null,
            mc.player!=null&&mc.player.isSpectator(),onSkyblock());
    }
    static boolean onSkyblock() {
        refreshSidebarCache(Minecraft.getInstance());
        return cachedOnSkyblock;
    }
    static net.minecraft.world.scores.Objective sidebarObjective(Minecraft mc) {
        var level = mc.level;
        if (level == null) return null;
        var board = level.getScoreboard();
        if (mc.player != null) {
            var team = board.getPlayersTeam(mc.player.getScoreboardName());
            if (team != null) {
                var color = team.getColor();
                if (color.isPresent()) {
                    var teamSidebar = board.getDisplayObjective(color.get().displaySlot());
                    if (teamSidebar != null) return teamSidebar;
                }
            }
        }
        return board.getDisplayObjective(DisplaySlot.SIDEBAR);
    }
    private static void refreshSidebarCache(Minecraft mc){
        boolean hasServer=mc.getCurrentServer()!=null;
        var level=mc.level;
        var sidebar=sidebarObjective(mc);
        var display=sidebar==null?null:sidebar.getDisplayName();
        long locGen=AdventureLocation.generation();
        if(level==cachedSidebarLevel&&hasServer==cachedHasServer&&sidebar==cachedSidebarObjective
            &&locGen==cachedLocationGeneration&&java.util.Objects.equals(display,cachedSidebarDisplay))return;
        cachedSidebarLevel=level;cachedHasServer=hasServer;cachedSidebarObjective=sidebar;
        cachedLocationGeneration=locGen;
        cachedSidebarDisplay=display==null?null:display.copy();
        cachedSidebarTitle=display==null?null:display.getString();
        cachedOnSkyblock=SkyblockContext.isOnSkyblock(hasServer,cachedSidebarTitle,AdventureLocation.skyblock());
    }
}

