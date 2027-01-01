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
import dev.sanctuaryorbs.adventure.AdventureFeatures;
import dev.sanctuaryorbs.adventure.HoppityEggs;
import dev.sanctuaryorbs.chat.ChatHistory;
import dev.sanctuaryorbs.core.AdventureLocation;
import dev.sanctuaryorbs.core.CaxtonChromaCompat;
import dev.sanctuaryorbs.core.DiscoveryChat;
import dev.sanctuaryorbs.core.DiscoveryMessages;
import dev.sanctuaryorbs.core.ItemListHudBridge;
import dev.sanctuaryorbs.core.LocalWrites;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.core.SeleneTelemetry;
import dev.sanctuaryorbs.core.SkyblockContext;
import dev.sanctuaryorbs.core.UpdateChecker;
import dev.sanctuaryorbs.damage.DamageNumberRenderer;
import dev.sanctuaryorbs.damage.DamageNumberTracker;
import dev.sanctuaryorbs.esp.CustomEsp;
import dev.sanctuaryorbs.esp.EspLocation;
import dev.sanctuaryorbs.esp.EspRenderer;
import dev.sanctuaryorbs.esp.EspShortcut;
import dev.sanctuaryorbs.greenhouse.GreenhouseProjection;
import dev.sanctuaryorbs.greenhouse.GreenhouseScreen;
import dev.sanctuaryorbs.hud.ActionBarParser;
import dev.sanctuaryorbs.hud.EquipmentPetCache;
import dev.sanctuaryorbs.hud.HudEditorScreen;
import dev.sanctuaryorbs.hud.InventoryHudRenderer;
import dev.sanctuaryorbs.hud.NotificationHud;
import dev.sanctuaryorbs.hud.OrbRenderer;
import dev.sanctuaryorbs.hud.numeric.NumericScreen;
import dev.sanctuaryorbs.hud.OrbState;
import dev.sanctuaryorbs.hud.ResourceMath;
import dev.sanctuaryorbs.input.BetterInput;
import dev.sanctuaryorbs.mining.MineshaftCorpses;
import dev.sanctuaryorbs.slayer.WolfSlayerRenderer;
import dev.sanctuaryorbs.storage.ContainerFeatures;
import dev.sanctuaryorbs.storage.StorageOverlay;
import dev.sanctuaryorbs.ui.FontSizing;
import dev.sanctuaryorbs.ui.LusScreen;
import dev.sanctuaryorbs.ui.MotionBlur;
import dev.sanctuaryorbs.ui.NvgUiRenderer;
import dev.sanctuaryorbs.ui.OrbSettingsScreen;
import dev.sanctuaryorbs.ui.ScreenTweaks;
import dev.sanctuaryorbs.ui.UiText;
// #if CHEAT
import dev.sanctuaryorbs.automation.AutoExperiments;
import dev.sanctuaryorbs.dungeon.AutoCloseChest;
import dev.sanctuaryorbs.dungeon.ManualLeap;
import dev.sanctuaryorbs.mining.HollowsScanner;
import dev.sanctuaryorbs.mining.GlaciteVeinFeature;
import dev.sanctuaryorbs.mining.GlaciteVeinRenderer;
import dev.sanctuaryorbs.mining.HollowsSummaryHud;
import dev.sanctuaryorbs.mining.MiningAbilityHud;
import dev.sanctuaryorbs.mining.PickaxeAbilityFeature;

// #endif

public final class OrbHudClient implements ClientModInitializer {
    public static final OrbState STATE = new OrbState();
    public static OrbConfig config;
    public static boolean preview;

    public static void openPage(String page) {
        openPage = page;
    }

    private static String openPage;
    private static net.minecraft.client.multiplayer.ClientLevel cachedSidebarLevel;
    private static net.minecraft.world.scores.Objective cachedSidebarObjective;
    private static Component cachedSidebarDisplay;
    private static boolean cachedHasServer, cachedOnSkyblock;
    private static long cachedLocationGeneration = -1L;
    private static net.minecraft.client.multiplayer.ClientLevel lastTickLevel;

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("sanctuary_orbs", path);
    }

    @Override
    public void onInitializeClient() {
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
        dev.sanctuaryorbs.hotkeys.CommandHotkeys.load();
        // #endif
        EspRenderer.init();
        DamageNumberRenderer.init();
        WolfSlayerRenderer.init();
        GlaciteVeinRenderer.init();
        GreenhouseProjection.init();
        NvgUiRenderer.init();
        MotionBlur.init();
        CaxtonChromaCompat.init();
        var category = KeyMapping.Category.register(id("settings"));
        var openKey =
                KeyMappingHelper.registerKeyMapping(
                        new KeyMapping(
                                "key.sanctuary_orbs.settings",
                                InputConstants.KEY_RSHIFT,
                                category));
        var greenhouseKey =
                KeyMappingHelper.registerKeyMapping(
                        new KeyMapping(
                                "key.sanctuary_orbs.greenhouse",
                                com.mojang.blaze3d.platform.InputConstants.UNKNOWN.getValue(),
                                category));
        dev.sanctuaryorbs.lite.LiteProjection.init(category);
        EspShortcut.init(category);
        AdventureFeatures.init(category);
        ContainerFeatures.init(category);
        dev.sanctuaryorbs.itemlist.ItemListFeature.initKeys(category);
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING
                .register(client -> {
                    EquipmentPetCache.flush();
                    StorageOverlay.screenClosed();
                    dev.sanctuaryorbs.itemlist.ItemListOverlay.shutdown();
                    dev.sanctuaryorbs.customize.ItemCustomize.shutdown();
                    ChatHistory.shutdown();
                    SeleneTelemetry.shutdown();
                    LocalWrites.await();
                });
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
                ScreenEvents.afterExtract(screen)
                        .register((s, graphics, mx, my, delta) -> {
                            if (!(s instanceof HudEditorScreen)) NotificationHud.render(graphics);
                        }));
        // Observe the original message before other mods can remove its stats.
        var phase = id("observe_original_actionbar");
        ClientReceiveMessageEvents.ALLOW_GAME.addPhaseOrdering(phase, Event.DEFAULT_PHASE);
        ClientReceiveMessageEvents.ALLOW_GAME.register(
                phase,
                (message, overlay) -> {
                    String raw = message.getString();
                    if (!overlay) ContainerFeatures.message(raw);
                    if (!overlay) EspLocation.onMessage(raw);
                    if (!overlay && AdventureLocation.is("safari"))
                        dev.sanctuaryorbs.safari.SafariTracker.onMessage(raw);
                    if (!overlay) HoppityEggs.onMessage(raw);
                    if (!overlay) MineshaftCorpses.onMessage(raw);
                    // #if CHEAT
                    if (!overlay) AutoExperiments.onMessage(raw);
                    if (!overlay) AutoCloseChest.onMessage(raw);
                    if (!overlay) PickaxeAbilityFeature.onChatMessage(raw);
                    // #endif
                    if (!overlay) dev.sanctuaryorbs.slayer.BlazeDaggerHelper.onChatMessage(raw);
                    if (!overlay && observePets()) EquipmentPetCache.onMessage(raw);
                    // #if CHEAT
                    if (!overlay) ManualLeap.chat(raw);
                    // #endif
                    return true;
                });
        // DISCONNECT can originate on Netty (observed in the user's log). State and GL texture
        // cleanup must both run on the client/render thread, including during quick reconnects.
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) ->
                client.execute(() -> {
                    if (client.getConnection() != handler) return;
                    reset(false);
                    UpdateChecker.onJoin();
                    SeleneTelemetry.onJoin();
                }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
                client.execute(() -> {
                    if (client.getConnection() != null && client.getConnection() != handler) return;
                    reset(true);
                }));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            dev.sanctuaryorbs.itemlist.ItemListFeature.tick();
            DiscoveryChat.begin();
            CustomEsp.tick();
            dev.sanctuaryorbs.safari.SafariEsp.tick();
            // #if CHEAT
            ManualLeap.tick();
            // #endif
            AdventureFeatures.tick();
            ContainerFeatures.tick();
            PickaxeAbilityFeature.tick();
            GlaciteVeinFeature.tick();
            DamageNumberTracker.tick(client);
            dev.sanctuaryorbs.slayer.BlazeDaggerHelper.tick();
            if (observePets()) EquipmentPetCache.tick();
            EquipmentPetCache.savePending();
            DiscoveryChat.tick();
            UpdateChecker.tick();
            SeleneTelemetry.tick(client);
            if (client.level != lastTickLevel) {
                lastTickLevel = client.level;
                STATE.resolvedHealth = null;
                cachedSidebarLevel = null;
            }
            if (client.level == null
                    || client.getConnection() == null
                    || client.getCurrentServer() == null) STATE.clear();
            while (openKey.consumeClick()) if (client.gui.screen() == null) openPage = "settings";
            while (greenhouseKey.consumeClick())
                if (client.gui.screen() == null && client.player != null && client.isWindowActive())
                    openPage = "greenhouse";
            if (openPage != null) {
                String page = openPage;
                openPage = null;
                client.gui.setScreen(
                        switch (page) {
                            // #if CHEAT
                            case "hotkeys" -> new dev.sanctuaryorbs.hotkeys.CommandHotkeyScreen(null);
                            case "pickaxeability" -> new LusScreen("pickaxeability", null, false, "");
                            case "glacitevein" -> new LusScreen("glacitevein", null, false, "");
                            // #endif
                            case "esp" -> new LusScreen("esp", null, false, "");
                            case "safari" -> new LusScreen("safari", null, false, "");
                            case "wolfslayer" -> new LusScreen("wolfslayer", null, false, "");
                            case "blazedagger" -> new LusScreen("blazedagger", null, false, "");
                            case "nametagtweaks" -> new LusScreen("nametagtweaks", null, false, "");
                            case "damagenumber" -> new LusScreen("damagenumber", null, false, "");
                            case "greenhouse" -> new GreenhouseScreen(null);
                            case "invbuttons" -> new LusScreen("invbuttons", null, false, "");
                            case "invbuttons_edit" ->
                                    new dev.sanctuaryorbs.invbuttons.InvButtonEditorScreen(null);
                            case "itemlist" -> new LusScreen("itemlist", null, false, "");
                            case "itemcustomize" ->
                                    new dev.sanctuaryorbs.customize.ItemCustomizeScreen(
                                            null, false);
                            case "itemcustomize_list" ->
                                    new dev.sanctuaryorbs.customize.ItemCustomizeScreen(null, true);
                            case "itemcustomize_settings" ->
                                    new LusScreen("itemcustomize", null, false, "");
                            default -> new OrbSettingsScreen();
                        });
            }
        });
        for (var element :
                new Identifier[] {
                    VanillaHudElements.HEALTH_BAR,
                    VanillaHudElements.ARMOR_BAR,
                    VanillaHudElements.MOUNT_HEALTH,
                    VanillaHudElements.FOOD_BAR,
                    VanillaHudElements.EXPERIENCE_LEVEL,
                    VanillaHudElements.INFO_BAR
                }) {
            HudElementRegistry.replaceElement(
                    element,
                    original ->
                            (graphics, delta) -> {
                                if (shouldRenderVanillaHud(
                                        StorageOverlay.active(), active(), config.hideVanillaBars))
                                    original.extractRenderState(graphics, delta);
                            });
        }
        for (var element :
                new Identifier[] {
                    VanillaHudElements.AIR_BAR,
                    VanillaHudElements.INFO_BAR_FOREGROUND,
                    VanillaHudElements.HELD_ITEM_TOOLTIP
                }) {
            HudElementRegistry.replaceElement(
                    element,
                    original ->
                            (graphics, delta) -> {
                                if (!StorageOverlay.active())
                                    original.extractRenderState(graphics, delta);
                            });
        }
        HudElementRegistry.replaceElement(
                VanillaHudElements.OVERLAY_MESSAGE,
                original ->
                        (graphics, delta) -> {
                            if (shouldRenderVanillaHud(
                                    StorageOverlay.active(), active(), config.hideActionbar))
                                original.extractRenderState(graphics, delta);
                        });
        HudElementRegistry.replaceElement(
                VanillaHudElements.HOTBAR,
                original ->
                        (graphics, delta) -> {
                            if (shouldRenderVanillaHud(
                                    StorageOverlay.active(),
                                    active(),
                                    config.inventoryHud.replaceHotbar))
                                original.extractRenderState(graphics, delta);
                        });
        HudElementRegistry.attachElementAfter(
                VanillaHudElements.HOTBAR,
                id("orbs"),
                (graphics, delta) -> {
                    if (active()
                            && !(Minecraft.getInstance().gui.screen() instanceof NumericScreen)
                            && !(Minecraft.getInstance().gui.screen() instanceof HudEditorScreen)) {
                        OrbRenderer.render(graphics, preview);
                        if (!StorageOverlay.active())
                            InventoryHudRenderer.render(graphics, preview);
                    }
                });
        HudElementRegistry.addLast(
                id("notifications"),
                (graphics, delta) -> {
                    if (Minecraft.getInstance().gui.screen() == null)
                        NotificationHud.render(graphics);
                });
        HudElementRegistry.addLast(
                id("wolf_radar"),
                (graphics, delta) -> WolfSlayerRenderer.renderHud(graphics, false));
        HudElementRegistry.addLast(
                id("blaze_dagger_hud"),
                (graphics, delta) -> dev.sanctuaryorbs.slayer.BlazeDaggerHud.render(graphics));
        // #if CHEAT
        HudElementRegistry.addLast(
                id("hollows_summary"),
                (graphics, delta) -> HollowsSummaryHud.render(graphics, false));
        HudElementRegistry.addLast(
                id("mining_ability_bar"),
                (graphics, delta) -> MiningAbilityHud.render(graphics, false));
        // #endif
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> {
            com.mojang.brigadier.suggestion.SuggestionProvider<
                            net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource>
                    profileSuggest =
                            (ctx, builder) -> {
                                for (String p :
                                        dev.sanctuaryorbs.invbuttons.InvButtonsConfig
                                                .getProfileNames()) builder.suggest(p);
                                return builder.buildFuture();
                            };
            com.mojang.brigadier.Command<
                            net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource>
                    loadProfileCmd =
                            ctx -> {
                                String name =
                                        com.mojang.brigadier.arguments.StringArgumentType.getString(
                                                ctx, "name");
                                String matched =
                                        dev
                                                .sanctuaryorbs
                                                .invbuttons
                                                .InvButtonsConfig
                                                .getProfileNames()
                                                .stream()
                                                .filter(p -> p.equalsIgnoreCase(name))
                                                .findFirst()
                                                .orElse(null);
                                if (matched != null
                                        && dev.sanctuaryorbs.invbuttons.InvButtonsConfig
                                                .loadProfile(matched)) {
                                    ctx.getSource()
                                            .sendFeedback(
                                                    UiText.of("invbuttons.profile.loaded", matched)
                                                            .copy()
                                                            .withStyle(
                                                                    net.minecraft.ChatFormatting
                                                                            .GREEN));
                                } else {
                                    ctx.getSource()
                                            .sendFeedback(
                                                    UiText.of("invbuttons.profile.not_found", name)
                                                            .copy()
                                                            .withStyle(
                                                                    net.minecraft.ChatFormatting
                                                                            .RED));
                                }
                                return 1;
                            };
            var lusRoot =
                    literal("selene")
                            .executes(ctx -> {
                                openPage = "settings";
                                return 1;
                            })
                            .then(
                                    literal("esp")
                                            .executes(ctx -> {
                                                openPage = "esp";
                                                return 1;
                                            }))
                            .then(
                                    literal("safari")
                                            .executes(ctx -> {
                                                openPage = "safari";
                                                return 1;
                                            }))
                            .then(
                                    literal("wolf")
                                            .executes(ctx -> {
                                                openPage = "wolfslayer";
                                                return 1;
                                            }))
                            .then(
                                    literal("nametag")
                                            .executes(ctx -> {
                                                openPage = "nametagtweaks";
                                                return 1;
                                            }))
                            .then(
                                    literal("nametagtweaks")
                                            .executes(ctx -> {
                                                openPage = "nametagtweaks";
                                                return 1;
                                            }))
                            .then(
                                    literal("damagenumber")
                                            .executes(ctx -> {
                                                openPage = "damagenumber";
                                                return 1;
                                            }))
                            .then(dev.sanctuaryorbs.lite.LiteProjection.commands())
                            .then(
                                    literal("greenhouse")
                                            .executes(ctx -> {
                                                openPage = "greenhouse";
                                                return 1;
                                            }))
                            .then(
                                    literal("gh")
                                            .executes(ctx -> {
                                                openPage = "greenhouse";
                                                return 1;
                                            }))
                            // #if CHEAT
                            .then(
                                    literal("hollows")
                                            .then(
                                                    literal("share")
                                                            .executes(ctx -> {
                                                                HollowsScanner.shareSummary();
                                                                return 1;
                                                            })))
                            // #endif
                            .then(
                                    literal("itemlist")
                                            .executes(ctx -> {
                                                openPage = "itemlist";
                                                return 1;
                                            })
                                            .then(
                                                    literal("refresh")
                                                            .executes(ctx -> {
                                                                dev.sanctuaryorbs.itemlist
                                                                        .ItemListFeature.refresh();
                                                                ctx.getSource()
                                                                        .sendFeedback(
                                                                                Component.literal(
                                                                                                "[Selene]"
                                                                                                    + " ")
                                                                                        .append(
                                                                                                dev
                                                                                                        .sanctuaryorbs
                                                                                                        .itemlist
                                                                                                        .ItemListFeature
                                                                                                        .label(
                                                                                                                "已开始刷新物品百科与行情数据",
                                                                                                                "Refreshing"
                                                                                                                    + " Item"
                                                                                                                    + " List"
                                                                                                                    + " & market"
                                                                                                                    + " prices")));
                                                                return 1;
                                                            })))
                            .then(
                                    literal("invbuttons")
                                            .executes(ctx -> {
                                                openPage = "invbuttons";
                                                return 1;
                                            })
                                            .then(
                                                    literal("edit")
                                                            .executes(ctx -> {
                                                                openPage = "invbuttons_edit";
                                                                return 1;
                                                            }))
                                            .then(
                                                    literal("profile")
                                                            .then(
                                                                    net.fabricmc.fabric.api.client
                                                                            .command.v2
                                                                            .ClientCommands
                                                                            .argument(
                                                                                    "name",
                                                                                    com.mojang
                                                                                            .brigadier
                                                                                            .arguments
                                                                                            .StringArgumentType
                                                                                            .greedyString())
                                                                            .suggests(
                                                                                    profileSuggest)
                                                                            .executes(
                                                                                    loadProfileCmd))))
                            .then(
                                    literal("ib")
                                            .executes(ctx -> {
                                                openPage = "invbuttons";
                                                return 1;
                                            })
                                            .then(
                                                    literal("edit")
                                                            .executes(ctx -> {
                                                                openPage = "invbuttons_edit";
                                                                return 1;
                                                            }))
                                            .then(
                                                    literal("profile")
                                                            .then(
                                                                    net.fabricmc.fabric.api.client
                                                                            .command.v2
                                                                            .ClientCommands
                                                                            .argument(
                                                                                    "name",
                                                                                    com.mojang
                                                                                            .brigadier
                                                                                            .arguments
                                                                                            .StringArgumentType
                                                                                            .greedyString())
                                                                            .suggests(
                                                                                    profileSuggest)
                                                                            .executes(
                                                                                    loadProfileCmd))))
                            .then(
                                    literal("update")
                                            .executes(ctx -> {
                                                UpdateChecker.checkNow();
                                                return 1;
                                            }))
                            .then(
                                    literal("hoppity")
                                            .then(
                                                    literal("scan")
                                                            .executes(ctx -> {
                                                                HoppityEggs.scanNearby();
                                                                return 1;
                                                            }))
                                            .then(
                                                    literal("clear")
                                                            .executes(ctx -> {
                                                                HoppityEggs.clearFound();
                                                                return 1;
                                                            }))
                                            .then(
                                                    literal("addhash")
                                                            .then(
                                                                    net.fabricmc.fabric.api.client
                                                                            .command.v2
                                                                            .ClientCommands
                                                                            .argument(
                                                                                    "hash",
                                                                                    com.mojang
                                                                                            .brigadier
                                                                                            .arguments
                                                                                            .StringArgumentType
                                                                                            .word())
                                                                            .executes(ctx -> {
                                                                                HoppityEggs
                                                                                        .addCustomHash(
                                                                                                com
                                                                                                        .mojang
                                                                                                        .brigadier
                                                                                                        .arguments
                                                                                                        .StringArgumentType
                                                                                                        .getString(
                                                                                                                ctx,
                                                                                                                "hash"));
                                                                                return 1;
                                                                            }))))
                            .then(
                                    literal("reload")
                                            .executes(ctx -> {
                                                // #if CHEAT
                                                ManualLeap.cancel();
                                                // #endif
                                                AdventureFeatures.cancel();
                                                ContainerFeatures.reset();
                                                config = OrbConfig.load();
                                                // #if CHEAT
                                                dev.sanctuaryorbs.hotkeys.CommandHotkeys.load();
                                                // #endif
                                                dev.sanctuaryorbs.itemlist.ItemListFeature
                                                        .reloadConfig();
                                                dev.sanctuaryorbs.invbuttons.InvButtonsConfig
                                                        .load();
                                                dev.sanctuaryorbs.customize.ItemCustomize.reload();
                                                MotionBlur.reset();
                                                OrbRenderer.reset();
                                                CustomEsp.invalidate();
                                                FontSizing.invalidate();
                                                return 1;
                                            }))
                            .then(
                                    literal("status")
                                            .executes(ctx -> {
                                                var status =
                                                        UiText.of(
                                                                "lus.status",
                                                                config.enabled,
                                                                preview,
                                                                onSkyblock(),
                                                                STATE.fresh(
                                                                        System.currentTimeMillis()),
                                                                active());
                                                ctx.getSource().sendFeedback(status);
                                                LoggerFactory.getLogger("sanctuary_orbs")
                                                        .info(status.getString());
                                                return 1;
                                            }));
            dev.sanctuaryorbs.customize.ItemCustomizeCommands.register(dispatcher, lusRoot);
            // #if CHEAT
            lusRoot.then(literal("hotkeys").executes(ctx -> {
                openPage = "hotkeys";
                return 1;
            }));
            lusRoot.then(literal("pickaxeability").executes(ctx -> {
                openPage = "pickaxeability";
                return 1;
            }));
            lusRoot.then(literal("umber").executes(ctx -> {
                openPage = "glacitevein";
                return 1;
            }));
            lusRoot.then(literal("glacitevein").executes(ctx -> {
                openPage = "glacitevein";
                return 1;
            }));
            lusRoot.then(literal("blazedagger").executes(ctx -> {
                openPage = "blazedagger";
                return 1;
            }));
            lusRoot.then(literal("blaze").executes(ctx -> {
                openPage = "blazedagger";
                return 1;
            }));
            lusRoot.then(
                    literal("resend")
                            .then(
                                    net.fabricmc.fabric.api.client.command.v2.ClientCommands
                                            .argument(
                                                    "spec",
                                                    com.mojang.brigadier.arguments
                                                            .StringArgumentType.word())
                                            .executes(ctx -> {
                                                String raw =
                                                        com.mojang.brigadier.arguments
                                                                .StringArgumentType.getString(
                                                                        ctx, "spec");
                                                var spec = DiscoveryMessages.parseResendArg(raw);
                                                if (spec == null) {
                                                    ctx.getSource()
                                                            .sendFeedback(
                                                                    UiText.of(
                                                                                    "discovery.resend.usage")
                                                                            .copy()
                                                                            .withStyle(
                                                                                    net.minecraft
                                                                                            .ChatFormatting
                                                                                            .RED));
                                                    return 0;
                                                }
                                                int queued = DiscoveryChat.resend(spec);
                                                if (queued <= 0) {
                                                    ctx.getSource()
                                                            .sendFeedback(
                                                                    UiText.of(
                                                                                    "discovery.resend.empty")
                                                                            .copy()
                                                                            .withStyle(
                                                                                    net.minecraft
                                                                                            .ChatFormatting
                                                                                            .YELLOW));
                                                    return 0;
                                                }
                                                ctx.getSource()
                                                        .sendFeedback(
                                                                UiText.of(
                                                                                "discovery.resend.queued",
                                                                                queued)
                                                                        .copy()
                                                                        .withStyle(
                                                                                net.minecraft
                                                                                        .ChatFormatting
                                                                                        .GREEN));
                                                return 1;
                                            })));
            // #endif
            var command = dispatcher.register(lusRoot);
            String shortAlias = resolveShortCommand(dispatcher.getRoot().getChild("sel") != null);
            if (dispatcher.getRoot().getChild(shortAlias) == null) {
                dispatcher.register(
                        literal(shortAlias)
                                .executes(ctx -> {
                                    openPage = "settings";
                                    return 1;
                                })
                                .redirect(command));
            }
            if (dispatcher.getRoot().getChild("sele") == null) {
                dispatcher.register(
                        literal("sele")
                                .executes(ctx -> {
                                    openPage = "settings";
                                    return 1;
                                })
                                .redirect(command));
            }
            if (!net.fabricmc.loader.api.FabricLoader.getInstance()
                    .isModLoaded("inventorybuttons")) {
                for (String alias : new String[] {"invbuttons", "inventorybuttons"}) {
                    String prefix = "/" + alias;
                    dispatcher.register(
                            literal(alias)
                                    .executes(ctx -> {
                                        openPage = "invbuttons";
                                        return 1;
                                    })
                                    .then(
                                            literal("edit")
                                                    .executes(ctx -> {
                                                        openPage = "invbuttons_edit";
                                                        return 1;
                                                    }))
                                    .then(
                                            literal("help")
                                                    .executes(ctx -> {
                                                        ctx.getSource()
                                                                .sendFeedback(
                                                                        UiText.of(
                                                                                        "invbuttons.help.title")
                                                                                .copy()
                                                                                .withStyle(
                                                                                        net
                                                                                                .minecraft
                                                                                                .ChatFormatting
                                                                                                .GOLD));
                                                        ctx.getSource()
                                                                .sendFeedback(
                                                                        UiText.of(
                                                                                        "invbuttons.help.open",
                                                                                        prefix)
                                                                                .copy()
                                                                                .withStyle(
                                                                                        net
                                                                                                .minecraft
                                                                                                .ChatFormatting
                                                                                                .YELLOW));
                                                        ctx.getSource()
                                                                .sendFeedback(
                                                                        UiText.of(
                                                                                        "invbuttons.help.edit",
                                                                                        prefix)
                                                                                .copy()
                                                                                .withStyle(
                                                                                        net
                                                                                                .minecraft
                                                                                                .ChatFormatting
                                                                                                .YELLOW));
                                                        ctx.getSource()
                                                                .sendFeedback(
                                                                        UiText.of(
                                                                                        "invbuttons.help.profile",
                                                                                        prefix)
                                                                                .copy()
                                                                                .withStyle(
                                                                                        net
                                                                                                .minecraft
                                                                                                .ChatFormatting
                                                                                                .YELLOW));
                                                        return 1;
                                                    }))
                                    .then(
                                            literal("profile")
                                                    .then(
                                                            net.fabricmc.fabric.api.client.command
                                                                    .v2.ClientCommands.argument(
                                                                            "name",
                                                                            com.mojang.brigadier
                                                                                    .arguments
                                                                                    .StringArgumentType
                                                                                    .greedyString())
                                                                    .suggests(profileSuggest)
                                                                    .executes(loadProfileCmd))));
                }
            }
        });
    }

    public static void observeActionBar(Component message) {
        if (message == null) return;
        var update = ActionBarParser.parse(message.getString());
        if (update.health() == null
                && update.mana() == null
                && update.vitality() == null
                && update.defense() == null
                && update.overflow() == null) return;
        STATE.update(update, System.currentTimeMillis());
        var player = Minecraft.getInstance().player;
        if (update.health() != null && player != null)
            STATE.resolvedHealth =
                    ResourceMath.health(update.health(), player.getHealth(), player.getMaxHealth());
    }

    private static boolean observePets() {
        // #if CHEAT
        if (dev.sanctuaryorbs.petalert.PetAlerts.enabled()) return true;
        // #endif
        var inventory = config.inventoryHud;
        return config.enabled && (inventory.equipment || inventory.petProgress && inventory.enabled);
    }

    private static void reset(boolean disconnected) {
        ContainerFeatures.reset();
        BetterInput.reset();
        MotionBlur.reset();
        DamageNumberTracker.clear();
        DiscoveryChat.reset();
        if (disconnected) AdventureFeatures.disconnect();
        else AdventureFeatures.cancel();
        // #if CHEAT
        dev.sanctuaryorbs.petalert.PetAlerts.reset();
        ManualLeap.reset();
        PickaxeAbilityFeature.reset(disconnected);
        GlaciteVeinFeature.reset();
        dev.sanctuaryorbs.slayer.BlazeDaggerHelper.reset();
        // #endif
        if (disconnected) EquipmentPetCache.disconnected();
        else EquipmentPetCache.joined();
        InventoryHudRenderer.resetArmorCache();
        NotificationHud.clear();
        ScreenTweaks.CURSOR.clear();
        STATE.clear();
        preview = false;
        cachedSidebarLevel = null;
        cachedSidebarObjective = null;
        cachedSidebarDisplay = null;
        cachedOnSkyblock = false;
        cachedLocationGeneration = -1L;
        lastTickLevel = null;
        EspLocation.reset();
        OrbRenderer.reset();
        CustomEsp.reset();
        dev.sanctuaryorbs.safari.SafariEsp.reset();
    }

    static String resolveShortCommand(boolean selTaken) {
        return selTaken ? "sele" : "sel";
    }

    static boolean shouldRenderVanillaHud(
            boolean storageActive, boolean orbHudActive, boolean hideWhenOrbHudActive) {
        return !storageActive && (!orbHudActive || !hideWhenOrbHudActive);
    }

    public static boolean active() {
        var mc = Minecraft.getInstance();
        return config != null
                && SkyblockContext.canShowHud(
                        config.enabled,
                        preview,
                        mc.player != null,
                        mc.player != null && mc.player.isSpectator(),
                        onSkyblock());
    }

    public static boolean onSkyblock() {
        refreshSidebarCache(Minecraft.getInstance());
        return cachedOnSkyblock;
    }

    public static java.util.List<String> sidebarLines() {
        var sidebar = sidebarObjective();
        if (sidebar == null) return java.util.List.of();
        var board = sidebar.getScoreboard();
        var lines = new java.util.ArrayList<String>();
        for (var entry : board.listPlayerScores(sidebar)) {
            if (entry.isHidden()) continue;
            var formatted =
                    net.minecraft.world.scores.PlayerTeam.formatNameForTeam(
                            board.getPlayersTeam(entry.owner()), entry.ownerName());
            lines.add(formatted.getString());
        }
        return lines;
    }

    public static net.minecraft.world.scores.Objective sidebarObjective() {
        var mc = Minecraft.getInstance();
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

    private static void refreshSidebarCache(Minecraft mc) {
        boolean hasServer = mc.getCurrentServer() != null;
        var level = mc.level;
        var sidebar = sidebarObjective();
        var display = sidebar == null ? null : sidebar.getDisplayName();
        long locGen = AdventureLocation.generation();
        if (level == cachedSidebarLevel
                && hasServer == cachedHasServer
                && sidebar == cachedSidebarObjective
                && locGen == cachedLocationGeneration
                && java.util.Objects.equals(display, cachedSidebarDisplay)) return;
        cachedSidebarLevel = level;
        cachedHasServer = hasServer;
        cachedSidebarObjective = sidebar;
        cachedLocationGeneration = locGen;
        cachedSidebarDisplay = display == null ? null : display.copy();
        String title = display == null ? null : display.getString();
        cachedOnSkyblock =
                SkyblockContext.isOnSkyblock(hasServer, title, AdventureLocation.skyblock());
    }
}
