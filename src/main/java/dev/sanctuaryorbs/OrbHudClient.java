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
    private static String openPage;
    private static Object cachedSidebarLevel,cachedSidebarObjective;
    private static Component cachedSidebarDisplay;
    private static boolean cachedHasServer,cachedOnSkyblock;
    private static String cachedSidebarTitle;
    public static Identifier id(String path) { return Identifier.fromNamespaceAndPath("sanctuary_orbs", path); }

    @Override public void onInitializeClient() {
        config = OrbConfig.load();
        dev.sanctuaryorbs.invbuttons.InvButtonsConfig.load();
        ChatHistory.init();
        dev.sanctuaryorbs.itemlist.ItemListFeature.init(OrbHudClient::onSkyblock);
        ItemListHudBridge.init();
// #if CHEAT
        ManualLeap.init();
// #endif
        EspRenderer.init();GreenhouseProjection.init();
        NvgUiRenderer.init();
        MotionBlur.init();
        CaxtonChromaCompat.init();
        var category=KeyMapping.Category.register(id("settings"));
        var openKey=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sanctuary_orbs.settings",
            InputConstants.KEY_RSHIFT,category));
        var greenhouseKey=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sanctuary_orbs.greenhouse",com.mojang.blaze3d.platform.InputConstants.UNKNOWN.getValue(),category));
        EspShortcut.init(category);
        AdventureFeatures.init(category);ContainerFeatures.init(category);ExperimentSimulator.init();
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(client->{EquipmentPetCache.flush();StorageOverlay.screenClosed();ChatHistory.shutdown();LocalWrites.await();});
        ScreenEvents.AFTER_INIT.register((client,screen,width,height)->
            ScreenEvents.afterExtract(screen).register((s,graphics,mx,my,delta)->{if(!(s instanceof HudEditorScreen))NotificationHud.render(graphics);}));
        // Observe the original message before other mods can remove its stats.
        var phase = id("observe_original_actionbar");
        ClientReceiveMessageEvents.ALLOW_GAME.addPhaseOrdering(phase, Event.DEFAULT_PHASE);
        ClientReceiveMessageEvents.ALLOW_GAME.register(phase, (message, overlay) -> {
            if(!overlay)ContainerFeatures.message(message.getString());
            if(!overlay&&config.enabled&&config.inventoryHud.equipment)EquipmentPetCache.onMessage(message.getString());
// #if CHEAT
            if (!overlay) ManualLeap.chat(message.getString());
// #endif
            if (overlay && onSkyblock()) {
                var update = ActionBarParser.parse(message.getString());
                STATE.update(update, System.currentTimeMillis());
                var player = Minecraft.getInstance().player;
                if (update.health() != null && player != null)
                    STATE.resolvedHealth = ResourceMath.health(update.health(), player.getHealth(), player.getMaxHealth());
            }
            return true;
        });
        // DISCONNECT can originate on Netty (observed in the user's log). State and GL texture
        // cleanup must both run on the client/render thread, including during quick reconnects.
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> client.execute(()->reset(false)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(()->reset(true)));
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
            if (client.level == null || !onSkyblock()) STATE.clear();
            while(openKey.consumeClick())if(client.gui.screen()==null)openPage="settings";
            while(greenhouseKey.consumeClick())if(client.gui.screen()==null&&client.player!=null&&client.isWindowActive())openPage="greenhouse";
            if(openPage!=null){String page=openPage;openPage=null;client.gui.setScreen(switch(page){case "esp"->new LusScreen("esp",null,false,"");case "greenhouse"->new GreenhouseScreen(null);case "invbuttons"->new LusScreen("invbuttons",null,false,"");case "invbuttons_edit"->new dev.sanctuaryorbs.invbuttons.InvButtonEditorScreen(null);default->new OrbSettingsScreen();});}
        });
        for (var element : new Identifier[]{VanillaHudElements.HEALTH_BAR, VanillaHudElements.ARMOR_BAR,
                VanillaHudElements.MOUNT_HEALTH, VanillaHudElements.FOOD_BAR, VanillaHudElements.EXPERIENCE_LEVEL, VanillaHudElements.INFO_BAR}) {
            HudElementRegistry.replaceElement(element, original -> (graphics, delta) -> {
                if (!active() || !config.hideVanillaBars) original.extractRenderState(graphics, delta);
            });
        }
        HudElementRegistry.replaceElement(VanillaHudElements.HOTBAR, original -> (graphics, delta) -> {
            if(!active()||!config.inventoryHud.replaceHotbar)original.extractRenderState(graphics,delta);
        });
        HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, id("orbs"), (graphics, delta) -> {
            if (active()&&!(Minecraft.getInstance().gui.screen() instanceof HudEditorScreen)) {
                OrbRenderer.render(graphics, preview);if(!StorageOverlay.active())InventoryHudRenderer.render(graphics,preview);
            }
        });
        HudElementRegistry.addLast(id("notifications"),(graphics,delta)->{
            if(Minecraft.getInstance().gui.screen()==null)NotificationHud.render(graphics);
        });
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
            var command=dispatcher.register(literal("lus")
            .executes(ctx -> { openPage = "settings"; return 1; })
            .then(literal("esp").executes(ctx->{openPage="esp";return 1;}))
            .then(literal("greenhouse").executes(ctx->{openPage="greenhouse";return 1;}))
            .then(literal("gh").executes(ctx->{openPage="greenhouse";return 1;}))
            .then(literal("invbuttons").executes(ctx->{openPage="invbuttons";return 1;})
                .then(literal("edit").executes(ctx->{openPage="invbuttons_edit";return 1;}))
                .then(literal("profile").then(net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument("name", com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                    .suggests(profileSuggest).executes(loadProfileCmd))))
            .then(literal("ib").executes(ctx->{openPage="invbuttons";return 1;})
                .then(literal("edit").executes(ctx->{openPage="invbuttons_edit";return 1;}))
                .then(literal("profile").then(net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument("name", com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                    .suggests(profileSuggest).executes(loadProfileCmd))))
            .then(literal("expsim").executes(ctx->{ExperimentSimulator.openFromClient(Minecraft.getInstance());return 1;})
                .then(literal("on").executes(ctx->{ExperimentSimulator.setHookFromClient(Minecraft.getInstance(),true);return 1;}))
                .then(literal("off").executes(ctx->{ExperimentSimulator.setHookFromClient(Minecraft.getInstance(),false);return 1;}))
                .then(literal("reset").executes(ctx->{ExperimentSimulator.resetFromClient(Minecraft.getInstance());return 1;}))
                .then(literal("status").executes(ctx->{ExperimentSimulator.statusFromClient(Minecraft.getInstance());return 1;}))
                .then(literal("xp").then(net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument("level",com.mojang.brigadier.arguments.IntegerArgumentType.integer(0,10000))
                    .executes(ctx->{ExperimentSimulator.setXpFromClient(Minecraft.getInstance(),com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx,"level"));return 1;})))
                .then(literal("bits").then(net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument("amount",com.mojang.brigadier.arguments.IntegerArgumentType.integer(0,1000000))
                    .executes(ctx->{ExperimentSimulator.setBitsFromClient(Minecraft.getInstance(),com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx,"amount"));return 1;})))
                .then(literal("renew").then(net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument("used",com.mojang.brigadier.arguments.IntegerArgumentType.integer(0,3))
                    .executes(ctx->{ExperimentSimulator.setRenewalsFromClient(Minecraft.getInstance(),com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx,"used"));return 1;})))
                .then(literal("bottles")
                    .then(net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument("normal",com.mojang.brigadier.arguments.IntegerArgumentType.integer(0,10000))
                    .then(net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument("grand",com.mojang.brigadier.arguments.IntegerArgumentType.integer(0,10000))
                    .then(net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument("titanic",com.mojang.brigadier.arguments.IntegerArgumentType.integer(0,10000))
                    .then(net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument("colossal",com.mojang.brigadier.arguments.IntegerArgumentType.integer(0,10000))
                        .executes(ctx->{ExperimentSimulator.setBottlesFromClient(Minecraft.getInstance(),
                            com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx,"normal"),
                            com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx,"grand"),
                            com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx,"titanic"),
                            com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx,"colossal"));return 1;})))))))
            .then(literal("reload").executes(ctx -> { 
// #if CHEAT
ManualLeap.cancel();
// #endif
AdventureFeatures.cancel(); ContainerFeatures.reset(); config = OrbConfig.load(); dev.sanctuaryorbs.invbuttons.InvButtonsConfig.load(); MotionBlur.reset(); OrbRenderer.reset(); CustomEsp.invalidate(); FontSizing.invalidate();return 1; }))
            .then(literal("status").executes(ctx -> {
                var status=UiText.of("lus.status",config.enabled,preview,onSkyblock(),STATE.fresh(System.currentTimeMillis()),active());
                ctx.getSource().sendFeedback(status);
                LoggerFactory.getLogger("sanctuary_orbs").info(status.getString());
                return 1;
            })));
            dispatcher.register(literal("orbhud").executes(ctx->{openPage="settings";return 1;}).redirect(command));
            dispatcher.register(literal("expsim").executes(ctx->{ExperimentSimulator.openFromClient(Minecraft.getInstance());return 1;})
                .then(literal("on").executes(ctx->{ExperimentSimulator.setHookFromClient(Minecraft.getInstance(),true);return 1;}))
                .then(literal("off").executes(ctx->{ExperimentSimulator.setHookFromClient(Minecraft.getInstance(),false);return 1;}))
                .then(literal("reset").executes(ctx->{ExperimentSimulator.resetFromClient(Minecraft.getInstance());return 1;}))
                .then(literal("status").executes(ctx->{ExperimentSimulator.statusFromClient(Minecraft.getInstance());return 1;}))
                .then(literal("xp").then(net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument("level",com.mojang.brigadier.arguments.IntegerArgumentType.integer(0,10000))
                    .executes(ctx->{ExperimentSimulator.setXpFromClient(Minecraft.getInstance(),com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx,"level"));return 1;})))
                .then(literal("bits").then(net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument("amount",com.mojang.brigadier.arguments.IntegerArgumentType.integer(0,1000000))
                    .executes(ctx->{ExperimentSimulator.setBitsFromClient(Minecraft.getInstance(),com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx,"amount"));return 1;})))
                .then(literal("renew").then(net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument("used",com.mojang.brigadier.arguments.IntegerArgumentType.integer(0,3))
                    .executes(ctx->{ExperimentSimulator.setRenewalsFromClient(Minecraft.getInstance(),com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx,"used"));return 1;})))
                .then(literal("bottles")
                    .then(net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument("normal",com.mojang.brigadier.arguments.IntegerArgumentType.integer(0,10000))
                    .then(net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument("grand",com.mojang.brigadier.arguments.IntegerArgumentType.integer(0,10000))
                    .then(net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument("titanic",com.mojang.brigadier.arguments.IntegerArgumentType.integer(0,10000))
                    .then(net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument("colossal",com.mojang.brigadier.arguments.IntegerArgumentType.integer(0,10000))
                        .executes(ctx->{ExperimentSimulator.setBottlesFromClient(Minecraft.getInstance(),
                            com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx,"normal"),
                            com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx,"grand"),
                            com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx,"titanic"),
                            com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx,"colossal"));return 1;})))))));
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
    private static void reset(boolean disconnected) { ContainerFeatures.reset(); MotionBlur.reset(); DiscoveryChat.reset();AdventureFeatures.disconnect();
// #if CHEAT
ManualLeap.reset();
// #endif
if(disconnected){EquipmentPetCache.disconnected();ExperimentSimulator.onClientDisconnect();}else EquipmentPetCache.joined(Minecraft.getInstance());
NotificationHud.clear();ScreenTweaks.CURSOR.clear();STATE.clear(); preview = false; cachedSidebarLevel = null; cachedSidebarObjective = null; cachedSidebarDisplay = null; cachedSidebarTitle = null; cachedOnSkyblock = false; OrbRenderer.reset(); CustomEsp.reset(); }
    public static boolean active() {
        var mc = Minecraft.getInstance();
        refreshSidebarCache(mc);
        return config != null && SkyblockContext.canShow(config.enabled,preview,mc.player!=null,
            mc.player!=null&&mc.player.isSpectator(),cachedHasServer,cachedSidebarTitle,STATE.fresh(System.currentTimeMillis()));
    }
    static boolean onSkyblock() {
        refreshSidebarCache(Minecraft.getInstance());
        return cachedOnSkyblock;
    }
    private static void refreshSidebarCache(Minecraft mc){
        boolean hasServer=mc.getCurrentServer()!=null;
        var level=mc.level;
        var sidebar=level==null?null:level.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR);
        var display=sidebar==null?null:sidebar.getDisplayName();
        if(level==cachedSidebarLevel&&hasServer==cachedHasServer&&sidebar==cachedSidebarObjective
            &&java.util.Objects.equals(display,cachedSidebarDisplay))return;
        cachedSidebarLevel=level;cachedHasServer=hasServer;cachedSidebarObjective=sidebar;
        cachedSidebarDisplay=display==null?null:display.copy();
        cachedSidebarTitle=display==null?null:display.getString();
        cachedOnSkyblock=SkyblockContext.hasSkyblockSidebar(hasServer,cachedSidebarTitle);
    }
}

