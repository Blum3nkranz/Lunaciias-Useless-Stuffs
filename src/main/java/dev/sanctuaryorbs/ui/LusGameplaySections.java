package dev.sanctuaryorbs.ui;

import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.adventure.HoppityEggs;
import dev.sanctuaryorbs.fishing.FishingHelper;
import dev.sanctuaryorbs.hud.HudComponent;
import dev.sanctuaryorbs.mining.CorpseIdentity;
import dev.sanctuaryorbs.mining.GlaciteVeinFeature;
import dev.sanctuaryorbs.mining.MineshaftCorpses;
import dev.sanctuaryorbs.mining.PickaxeAbilityFeature;
import dev.sanctuaryorbs.safari.SafariCritterCatalog;
import dev.sanctuaryorbs.safari.SafariEsp;
import dev.sanctuaryorbs.safari.SafariTracker;
import dev.sanctuaryorbs.slayer.BlazeDaggerConfig;
import dev.sanctuaryorbs.slayer.BlazeDaggerHelper;
import dev.sanctuaryorbs.slayer.WolfSlayerHelper;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
// #if CHEAT
import dev.sanctuaryorbs.automation.AutoClicker;
import dev.sanctuaryorbs.automation.AutoExperiments;
import dev.sanctuaryorbs.automation.ExperimentSettingsLayout;
import dev.sanctuaryorbs.automation.RareRewardScreen;
import dev.sanctuaryorbs.dungeon.LeapConfig;
import dev.sanctuaryorbs.dungeon.ManualLeap;
import dev.sanctuaryorbs.fishing.AutoFishing;
import dev.sanctuaryorbs.fishing.ReelPlanScreen;
import dev.sanctuaryorbs.itemlist.MarketPrices;
import dev.sanctuaryorbs.mining.HollowsPatterns;
import dev.sanctuaryorbs.mining.HollowsScanner;

// #endif

/** Gameplay, adventure, dungeon, slayer, and automation settings pages. */
final class LusGameplaySections {
    private LusGameplaySections() {}

    static void fishing(LusSectionContext ctx) {
        var c = OrbHudClient.config.fishing;
        var rows = ctx.rows();
        ctx.toggle(
                "fishing.enabled",
                () -> c.enabled,
                () -> {
                    c.enabled = !c.enabled;
                    FishingHelper.reset();
                });
        ctx.bindingSetting("fishing.binding", "key.sanctuary_orbs.fishing");
        ctx.liveStatus("fishing.status", FishingHelper::status);
        ctx.toggle(
                "fishing.hotspots",
                () -> c.hotspots,
                () -> {
                    c.hotspots = !c.hotspots;
                    FishingHelper.reset();
                });
        ctx.colorSetting("fishing.hotspot_color", c.hotspotColor, v -> c.hotspotColor = v);
        // #if CHEAT
        rows.heading("fishing.auto");
        ctx.toggle(
                "fishing.auto",
                () -> c.autoFish,
                () -> {
                    c.autoFish = !c.autoFish;
                    AutoFishing.reset();
                });
        ctx.liveStatus("fishing.auto_status", AutoFishing::status);
        ctx.toggle(
                        "fishing.allow_background",
                        () -> c.allowBackground,
                        () -> c.allowBackground = !c.allowBackground)
                .setTooltip(Tooltip.create(UiText.of("fishing.allow_background.hint")));
        ctx.milliseconds("fishing.reel_delay", () -> c.reelDelayMs, v -> c.reelDelayMs = v);
        var reelRand =
                ctx.slider(
                        0,
                        1000,
                        () -> c.reelRandomDelayMs,
                        v -> c.reelRandomDelayMs = (int) Math.round(v),
                        v -> Math.round(v) + " ms");
        reelRand.keyboardStep = 10;
        rows.add(
                "fishing.reel_random_delay",
                UiText.of("fishing.reel_random_delay"),
                List.of(reelRand));
        ctx.milliseconds("fishing.recast_delay", () -> c.recastDelayMs, v -> c.recastDelayMs = v);
        ctx.toggle(
                "fishing.plan",
                () -> c.afterReel.enabled,
                () -> {
                    c.afterReel.enabled = !c.afterReel.enabled;
                    AutoFishing.pause();
                });
        rows.add(
                "fishing.plan.edit",
                null,
                List.of(
                        LusSectionContext.flat(
                                "fishing.plan.edit",
                                () -> ctx.openSubScreen(new ReelPlanScreen(ctx.screen)))));
        ctx.toggle("fishing.jump", () -> c.jump, () -> c.jump = !c.jump);
        ctx.toggle("fishing.move", () -> c.move, () -> c.move = !c.move);
        ctx.toggle("fishing.rotate", () -> c.rotate, () -> c.rotate = !c.rotate);
        ctx.toggle(
                "fishing.lotus_jump",
                () -> c.lotusKeepJump,
                () -> c.lotusKeepJump = !c.lotusKeepJump);
        // #endif
    }

    // #if CHEAT
    static void hollows(LusSectionContext ctx) {
        var c = OrbHudClient.config.hollows;
        var rows = ctx.rows();
        ctx.toggle(
                "hollows.enabled",
                () -> c.enabled,
                () -> {
                    c.enabled = !c.enabled;
                    HollowsScanner.reset();
                });
        ctx.bindingSetting("hollows.binding", "key.sanctuary_orbs.hollows");
        ctx.toggle("hollows.tracers", () -> c.tracers, () -> c.tracers = !c.tracers);
        ctx.toggle("hollows.distance", () -> c.distance, () -> c.distance = !c.distance);
        ctx.toggle("hollows.coordinates", () -> c.coordinates, () -> c.coordinates = !c.coordinates);
        ctx.toggle("hollows.repeat_lobby", () -> c.repeatLobby, () -> c.repeatLobby = !c.repeatLobby);
        ctx.toggle("hollows.summary_hud", () -> c.summaryHud, () -> c.summaryHud = !c.summaryHud);
        rows.add(
                "hollows.summary_edit",
                null,
                List.of(LusSectionContext.flat("hud.editor", ctx::openHudEditor)));
        rows.add(
                "hollows.share",
                null,
                List.of(LusSectionContext.flat("hollows.share", HollowsScanner::shareSummary)));
        ctx.discoverySettings("hollows", c.discovery);
        rows.add(
                "hollows.rescan",
                null,
                List.of(LusSectionContext.flat("hollows.rescan", HollowsScanner::reset)));
        for (var type : HollowsPatterns.Type.values()) {
            var target = c.targets.get(type.name());
            rows.heading(type.key());
            ctx.toggle(
                    type.key() + ".enabled",
                    () -> target.enabled,
                    () -> target.enabled = !target.enabled);
            ctx.colorSetting(type.key() + ".color", target.color, v -> target.color = v);
            ctx.discoveryOverride(
                    type.key(),
                    () -> target.discoveryOverride,
                    () -> target.discoveryOverride = !target.discoveryOverride);
            if (target.discoveryOverride) ctx.discoverySettings(type.key(), target.discovery);
            ctx.liveStatus(type.key() + ".status", () -> HollowsScanner.status(type));
        }
    }

    // #endif

    static void corpses(LusSectionContext ctx) {
        var c = OrbHudClient.config.corpses;
        var rows = ctx.rows();
        ctx.toggle(
                "corpses.enabled",
                () -> c.enabled,
                () -> {
                    c.enabled = !c.enabled;
                    MineshaftCorpses.reset();
                });
        ctx.bindingSetting("corpses.binding", "key.sanctuary_orbs.corpses");
        ctx.liveStatus("corpses.status", MineshaftCorpses::status);
        ctx.toggle("corpses.tracers", () -> c.tracers, () -> c.tracers = !c.tracers);
        ctx.toggle("corpses.distance", () -> c.distance, () -> c.distance = !c.distance);
        // #if CHEAT
        ctx.toggle("corpses.route_line", () -> c.routeLine, () -> c.routeLine = !c.routeLine);
        ctx.colorSetting("corpses.route_color", c.routeColor, v -> c.routeColor = v);
        // #endif
        ctx.discoverySettings("corpses", c.discovery);
        for (var type : CorpseIdentity.values()) {
            var target = c.types.get(type.name());
            rows.heading(type.key());
            ctx.toggle(
                    type.key() + ".enabled",
                    () -> target.enabled,
                    () -> target.enabled = !target.enabled);
            ctx.colorSetting(type.key() + ".color", target.color, v -> target.color = v);
            ctx.discoveryOverride(
                    type.key(),
                    () -> target.discoveryOverride,
                    () -> target.discoveryOverride = !target.discoveryOverride);
            if (target.discoveryOverride) ctx.discoverySettings(type.key(), target.discovery);
        }
    }

    static void hoppity(LusSectionContext ctx) {
        var c = OrbHudClient.config.hoppity;
        var rows = ctx.rows();
        ctx.toggle(
                "hoppity.enabled",
                () -> c.enabled,
                () -> {
                    c.enabled = !c.enabled;
                    HoppityEggs.reset();
                });
        ctx.bindingSetting("hoppity.binding", "key.sanctuary_orbs.hoppity");
        ctx.liveStatus("hoppity.status", HoppityEggs::status);
        ctx.colorSetting("hoppity.color", c.color, v -> c.color = v);
        ctx.toggle("hoppity.distance", () -> c.distance, () -> c.distance = !c.distance);
        ctx.toggle("hoppity.alerts", () -> c.alerts, () -> c.alerts = !c.alerts);
        // #if CHEAT
        ctx.toggle("hoppity.tracers", () -> c.tracers, () -> c.tracers = !c.tracers);
        ctx.toggle("hoppity.presets", () -> c.showPresets, () -> c.showPresets = !c.showPresets);
        // #endif
        rows.add(
                "hoppity.clear",
                null,
                List.of(LusSectionContext.flat("hoppity.clear", HoppityEggs::clearFound)));
        rows.add(
                "hoppity.scan",
                null,
                List.of(
                        LusSectionContext.flat(
                                "hoppity.scan",
                                () -> {
                                    ctx.minecraft.gui.setScreen(null);
                                    HoppityEggs.scanNearby();
                                })));
    }

    static void wolfSlayer(LusSectionContext ctx) {
        var c = OrbHudClient.config.wolfSlayer;
        var rows = ctx.rows();
        ctx.toggle(
                "wolfslayer.enabled",
                () -> c.enabled,
                () -> {
                    c.enabled = !c.enabled;
                    WolfSlayerHelper.reset();
                });
        ctx.bindingSetting("wolfslayer.binding", "key.sanctuary_orbs.wolfslayer");
        ctx.liveStatus("wolfslayer.status", WolfSlayerHelper::status);
        rows.heading("wolfslayer.group.summons");
        ctx.toggle(
                "wolfslayer.hide_summons",
                () -> c.hideSummons,
                () -> c.hideSummons = !c.hideSummons);
        rows.note("wolfslayer.hide_summons.hint");
        ctx.toggle(
                "wolfslayer.instant_tp_lock",
                () -> c.instantTeleportLock,
                () -> c.instantTeleportLock = !c.instantTeleportLock);
        rows.note("wolfslayer.instant_tp_lock.hint");
        ctx.toggle(
                "wolfslayer.glide_prediction",
                () -> c.glideLandingPrediction,
                () -> c.glideLandingPrediction = !c.glideLandingPrediction);
        rows.note("wolfslayer.glide_prediction.hint");
        ctx.toggle(
                "wolfslayer.reveal_invisible_boss",
                () -> c.revealInvisibleBoss,
                () -> c.revealInvisibleBoss = !c.revealInvisibleBoss);
        rows.note("wolfslayer.reveal_invisible_boss.hint");
        rows.heading("wolfslayer.group.highlight");
        ctx.toggle(
                "wolfslayer.hitbox_enabled",
                () -> c.hitboxEnabled,
                () -> c.hitboxEnabled = !c.hitboxEnabled);
        ctx.toggle(
                "wolfslayer.ground_ring_enabled",
                () -> c.groundRingEnabled,
                () -> c.groundRingEnabled = !c.groundRingEnabled);
        var ringRadius =
                ctx.slider(
                        0.4,
                        4.0,
                        () -> c.ringRadius,
                        v -> c.ringRadius = v,
                        v -> String.format(Locale.ROOT, "%.2fm", v));
        ringRadius.keyboardStep = 0.1;
        rows.add(
                "wolfslayer.ring_radius", UiText.of("wolfslayer.ring_radius"), List.of(ringRadius));
        var boxWidth =
                ctx.slider(
                        1.0,
                        6.0,
                        () -> c.boxLineWidth,
                        v -> c.boxLineWidth = v,
                        v -> String.format(Locale.ROOT, "%.1f", v));
        boxWidth.keyboardStep = 0.5;
        rows.add(
                "wolfslayer.box_line_width",
                UiText.of("wolfslayer.box_line_width"),
                List.of(boxWidth));
        ctx.colorSetting("wolfslayer.boss_color", c.bossColor, v -> c.bossColor = v);
        ctx.colorSetting("wolfslayer.possessed_color", c.possessedColor, v -> c.possessedColor = v);
        ctx.toggle(
                "wolfslayer.tracer_enabled",
                () -> c.tracerEnabled,
                () -> c.tracerEnabled = !c.tracerEnabled);
        ctx.toggle(
                "wolfslayer.tracer_offscreen_only",
                () -> c.tracerOffscreenOnly,
                () -> c.tracerOffscreenOnly = !c.tracerOffscreenOnly);
        var tracerAngle =
                ctx.slider(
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
                ctx.slider(
                        1.0,
                        6.0,
                        () -> c.tracerLineWidth,
                        v -> c.tracerLineWidth = v,
                        v -> String.format(Locale.ROOT, "%.1f", v));
        tracerWidth.keyboardStep = 0.5;
        rows.add(
                "wolfslayer.tracer_line_width",
                UiText.of("wolfslayer.tracer_line_width"),
                List.of(tracerWidth));
        rows.heading("wolfslayer.group.offscreen");
        ctx.toggle(
                "wolfslayer.offscreen_enabled",
                () -> c.offscreenIndicatorEnabled,
                () -> c.offscreenIndicatorEnabled = !c.offscreenIndicatorEnabled);
        ctx.integerSetting(
                "wolfslayer.offscreen_margin",
                16,
                120,
                () -> c.offscreenMargin,
                v -> c.offscreenMargin = v,
                " px");
        ctx.integerSetting(
                "wolfslayer.offscreen_arrow_size",
                8,
                28,
                () -> c.offscreenArrowSize,
                v -> c.offscreenArrowSize = v,
                " px");
        rows.heading("wolfslayer.group.marker");
        ctx.toggle(
                "wolfslayer.marker_enabled",
                () -> c.markerEnabled,
                () -> c.markerEnabled = !c.markerEnabled);
        ctx.toggle(
                "wolfslayer.marker_own_only",
                () -> c.markerOwnOnly,
                () -> c.markerOwnOnly = !c.markerOwnOnly);
        var markerScale =
                ctx.slider(
                        0.5,
                        3.0,
                        () -> c.markerScale,
                        v -> c.markerScale = v,
                        v -> String.format(Locale.ROOT, "%.2f", v));
        markerScale.keyboardStep = 0.05;
        rows.add(
                "wolfslayer.marker_scale",
                UiText.of("wolfslayer.marker_scale"),
                List.of(markerScale));
        var markerHeight =
                ctx.slider(
                        -0.5,
                        2.0,
                        () -> c.markerHeightOffset,
                        v -> c.markerHeightOffset = v,
                        v -> String.format(Locale.ROOT, "%.2f", v));
        markerHeight.keyboardStep = 0.05;
        rows.add(
                "wolfslayer.marker_height",
                UiText.of("wolfslayer.marker_height"),
                List.of(markerHeight));
        var markerBob =
                ctx.slider(
                        0.0,
                        0.5,
                        () -> c.markerBob,
                        v -> c.markerBob = v,
                        v -> String.format(Locale.ROOT, "%.2f", v));
        markerBob.keyboardStep = 0.02;
        rows.add("wolfslayer.marker_bob", UiText.of("wolfslayer.marker_bob"), List.of(markerBob));
        ctx.colorSetting("wolfslayer.marker_color", c.markerColor, v -> c.markerColor = v);
        rows.heading("wolfslayer.group.radar");
        ctx.toggle(
                "wolfslayer.radar_enabled",
                () -> c.radarEnabled,
                () -> c.radarEnabled = !c.radarEnabled);
        rows.add(
                "wolfslayer.radar_edit",
                null,
                List.of(LusSectionContext.flat("wolfslayer.radar_edit", ctx::openHudEditor)));
        rows.add(
                "wolfslayer.radar_reset_pos",
                null,
                List.of(
                        LusSectionContext.flat(
                                "wolfslayer.radar_reset_pos",
                                () -> {
                                    OrbHudClient.config.hudPositions.reset(HudComponent.WOLF_RADAR);
                                    OrbHudClient.config.save();
                                })));
        var radarRadius =
                ctx.slider(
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
                ctx.slider(
                        0.5,
                        2.5,
                        () -> c.radarScale,
                        v -> c.radarScale = v,
                        v -> String.format(Locale.ROOT, "%.2f", v));
        radarScale.keyboardStep = 0.05;
        rows.add(
                "wolfslayer.radar_scale", UiText.of("wolfslayer.radar_scale"), List.of(radarScale));
        var radarArcWidth =
                ctx.slider(
                        1.0,
                        8.0,
                        () -> c.radarArcWidth,
                        v -> c.radarArcWidth = v,
                        v -> String.format(Locale.ROOT, "%.1f", v));
        radarArcWidth.keyboardStep = 0.5;
        rows.add(
                "wolfslayer.radar_arc_width",
                UiText.of("wolfslayer.radar_arc_width"),
                List.of(radarArcWidth));
        var radarTri =
                ctx.slider(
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
        ctx.integerSetting(
                "wolfslayer.radar_head_size",
                8,
                32,
                () -> c.radarHeadSize,
                v -> c.radarHeadSize = v,
                " px");
        var radarNear =
                ctx.slider(
                        0.5,
                        32.0,
                        () -> c.radarNearDistance,
                        v -> {
                            c.radarNearDistance = v;
                            c.normalize();
                        },
                        v -> String.format(Locale.ROOT, "%.1fm", v));
        radarNear.keyboardStep = 0.5;
        rows.add(
                "wolfslayer.radar_near_distance",
                UiText.of("wolfslayer.radar_near_distance"),
                List.of(radarNear));
        var radarMid =
                ctx.slider(
                        1.0,
                        64.0,
                        () -> c.radarMidDistance,
                        v -> {
                            c.radarMidDistance = v;
                            c.normalize();
                        },
                        v -> String.format(Locale.ROOT, "%.1fm", v));
        radarMid.keyboardStep = 0.5;
        rows.add(
                "wolfslayer.radar_mid_distance",
                UiText.of("wolfslayer.radar_mid_distance"),
                List.of(radarMid));
        var radarFar =
                ctx.slider(
                        2.0,
                        128.0,
                        () -> c.radarFarDistance,
                        v -> {
                            c.radarFarDistance = v;
                            c.normalize();
                        },
                        v -> String.format(Locale.ROOT, "%.1fm", v));
        radarFar.keyboardStep = 1.0;
        rows.add(
                "wolfslayer.radar_far_distance",
                UiText.of("wolfslayer.radar_far_distance"),
                List.of(radarFar));
        ctx.colorSetting("wolfslayer.radar_near_color", c.radarNearColor, v -> c.radarNearColor = v);
        ctx.colorSetting("wolfslayer.radar_mid_color", c.radarMidColor, v -> c.radarMidColor = v);
        ctx.colorSetting("wolfslayer.radar_far_color", c.radarFarColor, v -> c.radarFarColor = v);
    }

    // #if CHEAT
    static void leap(LusSectionContext ctx) {
        var c = OrbHudClient.config.leap;
        var rows = ctx.rows();
        rows.heading("leap.group.trigger");
        ctx.toggle(
                "leap.enabled",
                () -> c.enabled,
                () -> {
                    c.enabled = !c.enabled;
                    ManualLeap.cancel();
                });
        ctx.toggle(
                "leap.menu_only",
                () -> c.menuOnly,
                () -> {
                    c.menuOnly = !c.menuOnly;
                    ManualLeap.cancel();
                });
        rows.note("leap.trigger.hint");
        ctx.bindingSetting("leap.binding", "key.sanctuary_orbs.leap");
        rows.note("leap.binding.hint");
        rows.heading("leap.group.targets");
        rows.add(
                "leap.preset",
                UiText.of("leap.preset"),
                List.of(
                        LusSectionContext.flat(
                                c.presetKey(),
                                () -> {
                                    c.selectPreset(c.preset.next());
                                    ManualLeap.cancel();
                                    ctx.refresh();
                                })));
        rows.add(
                "leap.mode",
                UiText.of("leap.mode"),
                List.of(
                        LusSectionContext.flat(
                                c.mode.key(),
                                () -> {
                                    c.mode =
                                            c.mode == LeapConfig.Mode.NAME
                                                    ? LeapConfig.Mode.CLASS
                                                    : LeapConfig.Mode.NAME;
                                    ManualLeap.cancel();
                                    ctx.refresh();
                                })));
        ctx.toggle(
                "leap.blood",
                () -> c.disableAfterBloodOpen,
                () -> c.disableAfterBloodOpen = !c.disableAfterBloodOpen);
        ctx.toggle("leap.melody", () -> c.melodyTarget, () -> c.melodyTarget = !c.melodyTarget);
        rows.note("leap.targets.hint");
        for (var context : LeapConfig.Context.values()) {
            var target = c.targets.get(context);
            ctx.toggle(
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
                            ? ctx.input(
                                    target.name,
                                    16,
                                    s -> s.matches("[A-Za-z0-9_]*"),
                                    s -> {
                                        target.name = s;
                                        ManualLeap.cancel();
                                    },
                                    "leap.target")
                            : LusSectionContext.flat(
                                    target.playerClass.key(),
                                    () -> {
                                        target.playerClass = target.playerClass.next();
                                        ManualLeap.cancel();
                                        ctx.refresh();
                                    });
            rows.add(context.key() + ".target", UiText.of("leap.target"), List.of(widget));
        }
    }

    static void closeChest(LusSectionContext ctx) {
        var c = OrbHudClient.config.closeChest;
        var rows = ctx.rows();
        ctx.toggle("closechest.enabled", () -> c.enabled, () -> c.enabled = !c.enabled);
        ctx.toggle(
                "closechest.dungeon_only",
                () -> c.dungeonOnly,
                () -> c.dungeonOnly = !c.dungeonOnly);
        ctx.toggle("closechest.skip_boss", () -> c.skipBoss, () -> c.skipBoss = !c.skipBoss);
        ctx.toggle("closechest.rare_alert", () -> c.rareAlert, () -> c.rareAlert = !c.rareAlert);
        var thresh =
                ctx.slider(
                        0,
                        10_000_000,
                        () -> c.rareValueThreshold,
                        v -> c.rareValueThreshold = Math.round(v / 50_000.0) * 50_000L,
                        v -> {
                            long n = Math.round(v / 50_000.0) * 50_000L;
                            return n <= 0
                                    ? UiText.of("closechest.rare_threshold.off").getString()
                                    : MarketPrices.formatShort(n);
                        });
        thresh.keyboardStep = 50_000;
        rows.add(
                "closechest.rare_threshold",
                UiText.of("closechest.rare_threshold"),
                List.of(thresh));
        rows.note("closechest.hint");
    }

    static void clicker(LusSectionContext ctx, boolean right) {
        var c = right ? OrbHudClient.config.rightClicker : OrbHudClient.config.leftClicker;
        var rows = ctx.rows();
        String id = right ? "rightclicker" : "leftclicker";
        ctx.toggle(
                id + ".enabled",
                () -> c.enabled,
                () -> {
                    c.enabled = !c.enabled;
                    AutoClicker.reset(right ? 1 : 0);
                });
        ctx.bindingSetting(id + ".binding", "key.sanctuary_orbs." + id);
        rows.add(
                "clicker.toggle_mode",
                UiText.of("clicker.toggle_mode"),
                List.of(
                        LusSectionContext.flat(
                                c.modeKey(),
                                () -> {
                                    c.toggleMode = !c.toggleMode;
                                    AutoClicker.reset(right ? 1 : 0);
                                    ctx.refresh();
                                })));
        ctx.toggle("clicker.gui", () -> c.gui, () -> c.gui = !c.gui);
        ctx.integerSetting(
                "clicker.min_cps",
                1,
                20,
                () -> c.minCps,
                v -> {
                    c.minCps = v;
                    c.maxCps = Math.max(v, c.maxCps);
                },
                " CPS");
        ctx.integerSetting(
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
            ctx.toggle("clicker.term", () -> c.term, () -> c.term = !c.term);
            ctx.integerSetting(
                    "clicker.term_cps", 5, 10, () -> c.termCps, v -> c.termCps = v, " CPS");
            ctx.toggle(
                    "clicker.disable_rend",
                    () -> c.disableRend,
                    () -> c.disableRend = !c.disableRend);
        }
        ctx.toggle(
                "clicker.whitelist",
                () -> c.whitelistEnabled,
                () -> {
                    c.whitelistEnabled = !c.whitelistEnabled;
                    AutoClicker.reset(right ? 1 : 0);
                });
        rows.note("clicker.whitelist.identity");
        var add =
                LusSectionContext.flat(
                        "clicker.whitelist.add",
                        () -> {
                            if (ctx.minecraft.player != null)
                                c.addItem(
                                        AutoClicker.heldItem(
                                                ctx.minecraft.player.getMainHandItem()));
                            OrbHudClient.config.save();
                            AutoClicker.reset(right ? 1 : 0);
                            ctx.refresh();
                        });
        add.active =
                ctx.minecraft.player != null && !ctx.minecraft.player.getMainHandItem().isEmpty();
        var clear =
                LusSectionContext.flat(
                        "clicker.whitelist.clear",
                        () -> {
                            c.whitelist.clear();
                            OrbHudClient.config.save();
                            AutoClicker.reset(right ? 1 : 0);
                            ctx.refresh();
                        });
        clear.active = !c.whitelist.isEmpty();
        rows.add("clicker.whitelist.add", null, List.of(add));
        rows.add("clicker.whitelist.clear", null, List.of(clear));
        if (c.whitelist.isEmpty()) rows.note("clicker.whitelist.empty");
        for (var item : List.copyOf(c.whitelist)) {
            var remove =
                    LusSectionContext.flat(
                            "clicker.whitelist.remove",
                            () -> {
                                c.whitelist.remove(item);
                                OrbHudClient.config.save();
                                AutoClicker.reset(right ? 1 : 0);
                                ctx.refresh();
                            });
            rows.add("clicker.whitelist.entry", Component.literal(item.label()), List.of(remove));
            remove.setTooltip(
                    Tooltip.create(
                            Component.literal(
                                    item.kind().toUpperCase(Locale.ROOT) + ": " + item.value())));
        }
    }

    static void experiments(LusSectionContext ctx) {
        var c = OrbHudClient.config.experiments;
        var rows = ctx.rows();
        final SectionViewState state = ctx.viewState();
        final ExperimentSettingsLayout.Tab activeTab = state.experimentsTab;
        final EnumSet<ExperimentSettingsLayout.Group> expanded = state.expandedExperimentGroups;
        ctx.toggle(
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
                    LusSectionContext.flat(
                            tab.labelKey,
                            () -> {
                                state.experimentsTab = tab;
                                ctx.refresh();
                            });
            btn.selected = activeTab == tab;
            tabs.add(btn);
        }
        rows.tabBar(tabs);
        switch (activeTab) {
            case GENERAL -> {
                rows.heading("ui.group.general");
                ctx.bindingSetting("experiments.binding", "key.sanctuary_orbs.experiments");
                ctx.integerSetting(
                        "experiments.delay",
                        100,
                        1000,
                        () -> c.clickDelay,
                        v -> c.clickDelay = v,
                        " ms");
                ctx.integerSetting(
                        "experiments.variety",
                        0,
                        1000,
                        () -> c.delayVariety,
                        v -> c.delayVariety = v,
                        " ms");
                rows.heading("experiments.group.addons");
                ctx.toggle(
                        "experiments.chronomatron",
                        () -> c.chronomatron,
                        () -> c.chronomatron = !c.chronomatron);
                ctx.toggle(
                        "experiments.ultrasequencer",
                        () -> c.ultrasequencer,
                        () -> c.ultrasequencer = !c.ultrasequencer);
                ctx.toggle(
                        "experiments.auto_close",
                        () -> c.autoClose,
                        () -> c.autoClose = !c.autoClose);
                ctx.integerSetting(
                        "experiments.serum", 0, 3, () -> c.serumCount, v -> c.serumCount = v, "");
                ctx.toggle("experiments.max_xp", () -> c.maxXp, () -> c.maxXp = !c.maxXp);
                ctx.toggle(
                                "experiments.allow_background",
                                () -> c.allowBackground,
                                () -> c.allowBackground = !c.allowBackground)
                        .setTooltip(Tooltip.create(UiText.of("experiments.allow_background.hint")));
            }
            case SUPERPAIRS -> {
                ctx.toggle(
                        "experiments.superpairs",
                        () -> c.superpairs,
                        () -> c.superpairs = !c.superpairs);
                ctx.integerSetting(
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
                                LusSectionContext.flat(
                                        "experiments.rare_list",
                                        () ->
                                                ctx.openSubScreen(
                                                        new RareRewardScreen(ctx.screen)))));
                boolean showStrategy = expanded.contains(ExperimentSettingsLayout.Group.STRATEGY);
                rows.collapsibleHeading(
                        "experiments.group.strategy",
                        showStrategy,
                        () -> {
                            if (!expanded.remove(ExperimentSettingsLayout.Group.STRATEGY))
                                expanded.add(ExperimentSettingsLayout.Group.STRATEGY);
                            ctx.refresh();
                        });
                if (showStrategy) {
                    ctx.toggle(
                            "experiments.hunt_ultra",
                            () -> c.huntUltraRare,
                            () -> c.huntUltraRare = !c.huntUltraRare);
                    ctx.toggle(
                            "experiments.explore_first",
                            () -> c.exploreFirst,
                            () -> {
                                c.exploreFirst = !c.exploreFirst;
                                ctx.refresh();
                            });
                    var harvest =
                            ctx.slider(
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
                                    LusSectionContext.flat(
                                            c.instantFindMode.key(),
                                            () -> {
                                                c.instantFindMode = c.instantFindMode.next();
                                                OrbHudClient.config.save();
                                                ctx.refresh();
                                            })));
                }
                boolean showRewards = expanded.contains(ExperimentSettingsLayout.Group.REWARDS);
                rows.collapsibleHeading(
                        "experiments.group.rewards",
                        showRewards,
                        () -> {
                            if (!expanded.remove(ExperimentSettingsLayout.Group.REWARDS))
                                expanded.add(ExperimentSettingsLayout.Group.REWARDS);
                            ctx.refresh();
                        });
                if (showRewards) {
                    ctx.toggle(
                            "experiments.pair_titanic",
                            () -> c.pairTitanicBottle,
                            () -> c.pairTitanicBottle = !c.pairTitanicBottle);
                    ctx.toggle(
                            "experiments.pair_grand",
                            () -> c.pairGrandBottle,
                            () -> c.pairGrandBottle = !c.pairGrandBottle);
                    ctx.toggle(
                            "experiments.pair_normal_bottle",
                            () -> c.pairNormalBottle,
                            () -> c.pairNormalBottle = !c.pairNormalBottle);
                    ctx.toggle(
                            "experiments.pair_xp",
                            () -> c.pairXp,
                            () -> {
                                c.pairXp = !c.pairXp;
                                ctx.refresh();
                            });
                    var minXp =
                            ctx.slider(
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
                            ctx.refresh();
                        });
                if (showAlerts) {
                    ctx.toggle(
                            "experiments.alert_ultra",
                            () -> c.alertOnUltraRare,
                            () -> c.alertOnUltraRare = !c.alertOnUltraRare);
                    ctx.toggle(
                            "experiments.pause_ultra",
                            () -> c.pauseOnUltraRare,
                            () -> c.pauseOnUltraRare = !c.pauseOnUltraRare);
                }
            }
            case FULL_AUTO -> {
                ctx.toggle(
                        "experiments.full_auto",
                        () -> c.fullAuto,
                        () -> {
                            c.fullAuto = !c.fullAuto;
                            if (!c.fullAuto) AutoExperiments.stopFullAuto();
                        });
                ctx.integerSetting(
                        "experiments.menu_delay",
                        150,
                        2000,
                        () -> c.menuDelay,
                        v -> c.menuDelay = v,
                        " ms");
                var maxRenew =
                        ctx.slider(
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
                            ctx.refresh();
                        });
                if (showTiers) {
                    rows.add(
                            "experiments.tier.chronomatron",
                            UiText.of("experiments.tier.chronomatron"),
                            List.of(
                                    LusSectionContext.flat(
                                            c.chronomatronTier.key(),
                                            () -> {
                                                c.chronomatronTier = c.chronomatronTier.next();
                                                ctx.refresh();
                                            })));
                    rows.add(
                            "experiments.tier.ultrasequencer",
                            UiText.of("experiments.tier.ultrasequencer"),
                            List.of(
                                    LusSectionContext.flat(
                                            c.ultrasequencerTier.key(),
                                            () -> {
                                                c.ultrasequencerTier = c.ultrasequencerTier.next();
                                                ctx.refresh();
                                            })));
                    rows.add(
                            "experiments.tier.superpairs",
                            UiText.of("experiments.tier.superpairs"),
                            List.of(
                                    LusSectionContext.flat(
                                            c.superpairsTier.key(),
                                            () -> {
                                                c.superpairsTier = c.superpairsTier.next();
                                                ctx.refresh();
                                            })));
                }
                boolean showRefill = expanded.contains(ExperimentSettingsLayout.Group.XP_REFILL);
                rows.collapsibleHeading(
                        "experiments.group.xp_refill",
                        showRefill,
                        () -> {
                            if (!expanded.remove(ExperimentSettingsLayout.Group.XP_REFILL))
                                expanded.add(ExperimentSettingsLayout.Group.XP_REFILL);
                            ctx.refresh();
                        });
                if (showRefill) {
                    ctx.toggle(
                            "experiments.refill_xp",
                            () -> c.refillXp,
                            () -> {
                                c.refillXp = !c.refillXp;
                                ctx.refresh();
                            });
                    ctx.toggle(
                            "experiments.buy_bazaar",
                            () -> c.buyFromBazaar,
                            () -> c.buyFromBazaar = !c.buyFromBazaar);
                    var grandMax =
                            ctx.slider(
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

    static void pickaxeAbility(LusSectionContext ctx) {
        var c = OrbHudClient.config.pickaxeAbility;
        var rows = ctx.rows();
        ctx.toggle(
                "pickaxeability.enabled",
                () -> c.enabled,
                () -> {
                    c.enabled = !c.enabled;
                    PickaxeAbilityFeature.reset(false);
                });
        rows.note("pickaxeability.hint");
        ctx.percentSetting(
                "pickaxeability.bg_opacity",
                0.0,
                1.0,
                () -> c.bgOpacity,
                v -> c.bgOpacity = v);
        ctx.colorSettingWithThemeReset(
                "pickaxeability.bar_color",
                "pickaxeability.bar_color.theme",
                c.barColor == 0 ? UiTheme.ACCENT : c.barColor,
                v -> c.barColor = v,
                () -> {
                    c.barColor = 0;
                    OrbHudClient.config.save();
                    ctx.refresh();
                });
        rows.add(
                "pickaxeability.edit",
                null,
                List.of(LusSectionContext.flat("hud.editor", ctx::openHudEditor)));
    }

    static void glaciteVein(LusSectionContext ctx) {
        var c = OrbHudClient.config.glaciteVein;
        var rows = ctx.rows();
        ctx.toggle(
                "glacitevein.enabled",
                () -> c.enabled,
                () -> {
                    c.enabled = !c.enabled;
                    GlaciteVeinFeature.reset();
                });
        rows.note("glacitevein.hint");
        ctx.toggle(
                "glacitevein.glacite_only",
                () -> c.glaciteOnly,
                () -> {
                    c.glaciteOnly = !c.glaciteOnly;
                    GlaciteVeinFeature.reset();
                });
        ctx.toggle(
                "glacitevein.msb_dynamic",
                () -> c.msbDynamic,
                () -> c.msbDynamic = !c.msbDynamic);
        ctx.integerSetting(
                "glacitevein.radius",
                6,
                32,
                () -> c.radius,
                v -> {
                    c.radius = v;
                    GlaciteVeinFeature.reset();
                },
                "m");
        rows.add(
                "glacitevein.style",
                UiText.of("glacitevein.style"),
                List.of(
                        LusSectionContext.flat(
                                c.style.key(),
                                () -> {
                                    c.style = c.style.next();
                                    OrbHudClient.config.save();
                                    ctx.refresh();
                                })));
        ctx.percentSetting(
                "glacitevein.fill_alpha", 0.05, 0.85, () -> c.fillAlpha, v -> c.fillAlpha = v);
        ctx.toggle(
                "glacitevein.exposed_only",
                () -> c.exposedFacesOnly,
                () -> {
                    c.exposedFacesOnly = !c.exposedFacesOnly;
                    GlaciteVeinFeature.reset();
                });
        ctx.toggle(
                "glacitevein.depth_check",
                () -> c.depthCheck,
                () -> c.depthCheck = !c.depthCheck);

        rows.heading("glacitevein.group.umber");
        ctx.toggle(
                "glacitevein.umber_enabled",
                () -> c.umberEnabled,
                () -> {
                    c.umberEnabled = !c.umberEnabled;
                    GlaciteVeinFeature.reset();
                });
        ctx.colorSetting(
                "glacitevein.red_sandstone_color",
                c.redSandstoneColor,
                v -> c.redSandstoneColor = v);
        ctx.colorSetting(
                "glacitevein.brown_terracotta_color",
                c.brownTerracottaColor,
                v -> c.brownTerracottaColor = v);
        rows.add(
                "glacitevein.light_outside_msb",
                UiText.of("glacitevein.light_outside_msb"),
                List.of(
                        LusSectionContext.flat(
                                c.lightOutsideMsb.key(),
                                () -> {
                                    c.lightOutsideMsb = c.lightOutsideMsb.next();
                                    OrbHudClient.config.save();
                                    ctx.refresh();
                                })));
        rows.add(
                "glacitevein.light_during_msb",
                UiText.of("glacitevein.light_during_msb"),
                List.of(
                        LusSectionContext.flat(
                                c.lightDuringMsb.key(),
                                () -> {
                                    c.lightDuringMsb = c.lightDuringMsb.next();
                                    OrbHudClient.config.save();
                                    ctx.refresh();
                                })));
        ctx.colorSetting(
                "glacitevein.light_terracotta_color",
                c.lightTerracottaColor,
                v -> c.lightTerracottaColor = v);

        rows.heading("glacitevein.group.tungsten");
        ctx.toggle(
                "glacitevein.tungsten_enabled",
                () -> c.tungstenEnabled,
                () -> {
                    c.tungstenEnabled = !c.tungstenEnabled;
                    GlaciteVeinFeature.reset();
                });
        ctx.toggle(
                "glacitevein.tungsten_cobble_msb",
                () -> c.tungstenCobbleInShaftMsb,
                () -> {
                    c.tungstenCobbleInShaftMsb = !c.tungstenCobbleInShaftMsb;
                    GlaciteVeinFeature.reset();
                });
        ctx.colorSetting("glacitevein.clay_color", c.clayColor, v -> c.clayColor = v);
        ctx.colorSetting(
                "glacitevein.cobblestone_color",
                c.cobblestoneColor,
                v -> c.cobblestoneColor = v);
    }

    // #endif

    static void safari(LusSectionContext ctx) {
        var c = OrbHudClient.config.safari;
        var rows = ctx.rows();
        ctx.toggle(
                "safari.enabled",
                () -> c.enabled,
                () -> {
                    c.enabled = !c.enabled;
                    SafariEsp.clearTargets();
                });
        // #if CHEAT
        ctx.toggle(
                "safari.through_walls",
                () -> c.throughWalls,
                () -> c.throughWalls = !c.throughWalls);
        // #endif
        ctx.toggle(
                "safari.uncaught_only",
                () -> c.uncaughtOnly,
                () -> c.uncaughtOnly = !c.uncaughtOnly);
        ctx.toggle("safari.tracers", () -> c.tracers, () -> c.tracers = !c.tracers);
        ctx.integerSetting(
                "safari.max_distance", 16, 256, () -> c.maxDistance, v -> c.maxDistance = v, "m");
        var width =
                ctx.slider(
                        1,
                        6,
                        () -> c.lineWidth,
                        v -> c.lineWidth = Math.round(v * 10) / 10f,
                        v -> String.format(Locale.ROOT, "%.1f px", v));
        rows.add("safari.line_width", UiText.of("safari.line_width"), List.of(width));
        ctx.liveStatus(
                "safari.caught_status",
                () ->
                        UiText.of(
                                        "safari.caught_status",
                                        SafariTracker.caughtCount(),
                                        SafariCritterCatalog.CRITTERS.size())
                                .getString());
        rows.add(
                "safari.reset_caught",
                null,
                List.of(
                        LusSectionContext.flat(
                                "safari.reset_caught",
                                () -> {
                                    SafariTracker.reset();
                                    dev.sanctuaryorbs.hud.NotificationHud.showNamed(
                                            UiText.of("safari.reset_caught.done").getString(),
                                            true);
                                    ctx.refresh();
                                })));
        rows.heading("safari.group.targets");
        ctx.toggle("safari.show_hidden", () -> c.showHidden, () -> c.showHidden = !c.showHidden);
        ctx.colorSetting("safari.hidden_color", c.hiddenColor, v -> c.hiddenColor = v);
        ctx.toggle(
                "safari.show_sparkling",
                () -> c.showSparkling,
                () -> c.showSparkling = !c.showSparkling);
        ctx.colorSetting("safari.sparkling_color", c.sparklingColor, v -> c.sparklingColor = v);
        ctx.toggle(
                "safari.show_legendary",
                () -> c.showLegendary,
                () -> c.showLegendary = !c.showLegendary);
        ctx.colorSetting("safari.legendary_color", c.legendaryColor, v -> c.legendaryColor = v);
        ctx.toggle("safari.show_epic", () -> c.showEpic, () -> c.showEpic = !c.showEpic);
        ctx.colorSetting("safari.epic_color", c.epicColor, v -> c.epicColor = v);
        ctx.toggle("safari.show_rare", () -> c.showRare, () -> c.showRare = !c.showRare);
        ctx.colorSetting("safari.rare_color", c.rareColor, v -> c.rareColor = v);
        ctx.toggle(
                "safari.show_uncommon",
                () -> c.showUncommon,
                () -> c.showUncommon = !c.showUncommon);
        ctx.colorSetting("safari.uncommon_color", c.uncommonColor, v -> c.uncommonColor = v);
        ctx.toggle("safari.show_common", () -> c.showCommon, () -> c.showCommon = !c.showCommon);
        ctx.colorSetting("safari.common_color", c.commonColor, v -> c.commonColor = v);
    }

    static void blazeDagger(LusSectionContext ctx) {
        var c = OrbHudClient.config.blazeDagger;
        var rows = ctx.rows();
        ctx.toggle(
                "blazedagger.enabled",
                () -> c.enabled,
                () -> {
                    c.enabled = !c.enabled;
                    BlazeDaggerHelper.reset();
                });
        ctx.liveStatus("blazedagger.status", BlazeDaggerHelper::status);
        var modeBtn =
                LusSectionContext.flat(
                        c.mode == BlazeDaggerConfig.Mode.AUTO
                                ? "blazedagger.mode.auto"
                                : "blazedagger.mode.semi_manual",
                        () -> {
                            c.mode =
                                    c.mode == BlazeDaggerConfig.Mode.AUTO
                                            ? BlazeDaggerConfig.Mode.SEMI_MANUAL
                                            : BlazeDaggerConfig.Mode.AUTO;
                            BlazeDaggerHelper.reset();
                            ctx.changed();
                            ctx.refresh();
                        });
        rows.add("blazedagger.mode", UiText.of("blazedagger.mode"), List.of(modeBtn));
        rows.note("blazedagger.mode.hint");
        var delaySlider =
                ctx.slider(
                        0,
                        300,
                        () -> c.swapDelayMs,
                        v -> c.swapDelayMs = (int) Math.round(v),
                        v -> {
                            int n = (int) Math.round(v);
                            return n == 0
                                    ? UiText.of("blazedagger.swap_delay.instant").getString()
                                    : n + " ms";
                        });
        delaySlider.keyboardStep = 5;
        rows.add("blazedagger.swap_delay", UiText.of("blazedagger.swap_delay"), List.of(delaySlider));
        var retrySlider =
                ctx.slider(
                        200,
                        1000,
                        () -> c.attuneRetryTimeoutMs,
                        v -> c.attuneRetryTimeoutMs = (int) Math.round(v),
                        v -> Math.round(v) + " ms");
        retrySlider.keyboardStep = 20;
        rows.add(
                "blazedagger.retry_timeout",
                UiText.of("blazedagger.retry_timeout"),
                List.of(retrySlider));
        var rangeSlider =
                ctx.slider(
                        3.0,
                        12.0,
                        () -> c.targetRange,
                        v -> c.targetRange = Math.round(v * 2.0) / 2.0,
                        v -> String.format(Locale.ROOT, "%.1f m", v));
        rangeSlider.keyboardStep = 0.5;
        rows.add(
                "blazedagger.target_range",
                UiText.of("blazedagger.target_range"),
                List.of(rangeSlider));
        ctx.toggle(
                "blazedagger.fallback_cone",
                () -> c.fallbackNearestInCone,
                () -> c.fallbackNearestInCone = !c.fallbackNearestInCone);
        rows.note("blazedagger.fallback_cone.hint");
        ctx.toggle(
                "blazedagger.crimson_isle_only",
                () -> c.crimsonIsleOnly,
                () -> {
                    c.crimsonIsleOnly = !c.crimsonIsleOnly;
                    BlazeDaggerHelper.reset();
                });

        rows.heading("blazedagger.group.prediction");
        ctx.toggle(
                "blazedagger.predict_last_hit",
                () -> c.predictLastHit,
                () -> c.predictLastHit = !c.predictLastHit);
        rows.note("blazedagger.predict_last_hit.hint");
        var predDelay =
                ctx.slider(
                        0,
                        150,
                        () -> c.predictDelayMs,
                        v -> c.predictDelayMs = (int) Math.round(v),
                        v -> Math.round(v) + " ms");
        predDelay.keyboardStep = 10;
        rows.add(
                "blazedagger.predict_delay",
                UiText.of("blazedagger.predict_delay"),
                List.of(predDelay));
        var predRollback =
                ctx.slider(
                        200,
                        800,
                        () -> c.predictRollbackMs,
                        v -> c.predictRollbackMs = (int) Math.round(v),
                        v -> Math.round(v) + " ms");
        predRollback.keyboardStep = 20;
        rows.add(
                "blazedagger.predict_rollback",
                UiText.of("blazedagger.predict_rollback"),
                List.of(predRollback));
        ctx.toggle(
                "blazedagger.pre_attune_downtime",
                () -> c.preAttuneDowntime,
                () -> c.preAttuneDowntime = !c.preAttuneDowntime);
        rows.note("blazedagger.pre_attune_downtime.hint");
        ctx.toggle(
                "blazedagger.post_kill_reset",
                () -> c.postKillReset,
                () -> c.postKillReset = !c.postKillReset);
        rows.note("blazedagger.post_kill_reset.hint");

        rows.heading("blazedagger.group.hud");
        ctx.toggle("blazedagger.show_hud", () -> c.showHud, () -> c.showHud = !c.showHud);
        var hudY =
                ctx.slider(
                        -160,
                        120,
                        () -> c.hudOffsetY,
                        v -> c.hudOffsetY = (int) Math.round(v),
                        v -> Math.round(v) + " px");
        hudY.keyboardStep = 2;
        rows.add("blazedagger.hud_offset_y", UiText.of("blazedagger.hud_offset_y"), List.of(hudY));
    }
}
