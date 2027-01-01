package dev.sanctuaryorbs.ui;

import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.damage.DamageNumberConfig;
import dev.sanctuaryorbs.damage.DamageNumberTracker;
import dev.sanctuaryorbs.core.ConfigShareCodec;
import dev.sanctuaryorbs.core.UpdateChecker;
import dev.sanctuaryorbs.esp.CustomEsp;
import dev.sanctuaryorbs.hud.HudSettingsLayout;
import dev.sanctuaryorbs.hud.NotificationHud;
import dev.sanctuaryorbs.hud.OrbRenderer;
import dev.sanctuaryorbs.hud.ScoreboardConfig;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/** HUD, scoreboard, motion blur, screen tweaks, language, and ClickGUI settings pages. */
final class LusHudSections {
    private LusHudSections() {}

    static void clickGui(LusSectionContext ctx) {
        var c = OrbHudClient.config.clickGui;
        var rows = ctx.rows();
        languageSetting(ctx);
        ctx.toggle(
                "updates.check",
                () -> OrbHudClient.config.checkUpdates,
                () -> OrbHudClient.config.checkUpdates = !OrbHudClient.config.checkUpdates);
        rows.add(
                "updates.check_now",
                null,
                List.of(
                        LusSectionContext.flat(
                                "updates.check_now",
                                () -> {
                                    ctx.minecraft.gui.setScreen(null);
                                    UpdateChecker.checkNow();
                                })));
        ctx.toggle(
                        "telemetry.enabled",
                        () -> OrbHudClient.config.telemetryEnabled,
                        () ->
                                OrbHudClient.config.telemetryEnabled =
                                        !OrbHudClient.config.telemetryEnabled)
                .setTooltip(Tooltip.create(UiText.of("telemetry.enabled.hint")));
        var limit =
                ctx.slider(
                        1,
                        7,
                        () -> OrbHudClient.config.notifications.maxVisible,
                        v -> OrbHudClient.config.notifications.maxVisible = (int) Math.round(v),
                        v -> "" + Math.round(v));
        limit.keyboardStep = 1;
        limit.setTooltip(Tooltip.create(UiText.of("notifications.limit_hint")));
        rows.add("notifications.limit", UiText.of("notifications.limit"), List.of(limit));
        ctx.notificationDuration("clickgui");
        rows.heading("clickgui.title");
        ctx.bindingSetting("clickgui.binding", "key.sanctuary_orbs.settings");
        // #if CHEAT
        rows.add(
                "hotkeys.title",
                null,
                List.of(LusSectionContext.flat("hotkeys.title",
                        () -> ctx.openSubScreen(new dev.sanctuaryorbs.hotkeys.CommandHotkeyScreen(ctx.screen)))));
        // #endif
        rows.add(
                "clickgui.style",
                UiText.of("clickgui.style"),
                List.of(
                        LusSectionContext.flat(
                                c.style.key(),
                                () -> {
                                    c.style = c.style.next();
                                    ctx.navigate(new LusScreen("clickgui", null, false, ""));
                                })));
        ctx.colorSetting("clickgui.accent", c.accent, v -> c.accent = v);
        ctx.colorSetting("clickgui.background", c.background, v -> c.background = v);
        ctx.colorSetting("clickgui.panel", c.panel, v -> c.panel = v);
        ctx.colorSetting("clickgui.text", c.text, v -> c.text = v);
        rows.add(
                "clickgui.opacity",
                UiText.of("clickgui.opacity"),
                List.of(
                        ctx.slider(
                                .35,
                                1,
                                () -> c.opacity,
                                v -> c.opacity = v,
                                v -> Math.round(v * 100) + "%")));
        rows.add(
                "clickgui.rounding",
                UiText.of("clickgui.rounding"),
                List.of(
                        ctx.slider(
                                0,
                                10,
                                () -> c.rounding,
                                v -> c.rounding = Math.round(v),
                                v -> Math.round(v) + " px")));
        rows.add(
                "clickgui.reset",
                null,
                List.of(
                        LusSectionContext.flat(
                                "clickgui.reset",
                                () -> {
                                    OrbHudClient.config.clickGui = new ClickGuiConfig();
                                    ctx.navigate(new LusScreen("clickgui", null, false, ""));
                                })));
        rows.heading("share.config.title");
        rows.add(
                "share.config.export",
                null,
                List.of(
                        LusSectionContext.flat(
                                "share.config.export",
                                () -> {
                                    try {
                                        ctx.minecraft.keyboardHandler.setClipboard(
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
                        LusSectionContext.flat(
                                "share.config.import",
                                () -> {
                                    try {
                                        var imported =
                                                ConfigShareCodec.importConfig(
                                                        ctx.minecraft.keyboardHandler
                                                                .getClipboard());
                                        OrbHudClient.config = imported;
                                        OrbHudClient.config.save();
                                        CustomEsp.invalidate();
                                        MotionBlur.reset();
                                        OrbRenderer.reset();
                                        NotificationHud.showNamed(
                                                UiText.of("share.imported").getString(), true);
                                        ctx.navigate(new LusScreen("clickgui", null, false, ""));
                                    } catch (Exception ex) {
                                        NotificationHud.showNamed(
                                                UiText.of("share.failed").getString(), false);
                                    }
                                })));
    }

    static void hud(LusSectionContext ctx) {
        var c = OrbHudClient.config;
        var rows = ctx.rows();
        final SectionViewState state = ctx.viewState();
        final HudSettingsLayout.Tab activeTab = state.hudTab;
        final EnumSet<HudSettingsLayout.Group> expanded = state.expandedHudGroups;
        ctx.toggle("orbhud.enabled", () -> c.enabled, () -> c.enabled = !c.enabled);
        var preview =
                LusSectionContext.flat(
                        OrbHudClient.preview ? "lus.preview.stop" : "lus.preview.start",
                        () -> {
                            OrbHudClient.preview = !OrbHudClient.preview;
                            if (OrbHudClient.preview) c.enabled = true;
                            ctx.screen.onClose();
                        });
        preview.active = ctx.minecraft.player != null;
        rows.actionPair(
                "hud.editor",
                LusSectionContext.flat("hud.editor", ctx::openHudEditor),
                "orbhud.preview",
                preview);
        var tabs = new ArrayList<UiTheme.FlatButton>(HudSettingsLayout.Tab.values().length);
        for (var tab : HudSettingsLayout.Tab.values()) {
            var btn =
                    LusSectionContext.flat(
                            tab.labelKey,
                            () -> {
                                state.hudTab = tab;
                                ctx.refresh();
                            });
            btn.selected = activeTab == tab;
            tabs.add(btn);
        }
        rows.tabBar(tabs);
        switch (activeTab) {
            case GENERAL -> {
                rows.heading("ui.group.general");
                var mode = LusSectionContext.flat(c.numericHud.enabled ? "num.title" : "num.orbs", () -> {
                    c.numericHud.enabled = !c.numericHud.enabled;
                    OrbRenderer.reset();
                    ctx.refresh();
                });
                rows.add("num.mode", UiText.of("num.mode"), List.of(mode));
                rows.add("num.edit", null, List.of(LusSectionContext.flat("num.edit",
                        () -> ctx.openSubScreen(new dev.sanctuaryorbs.hud.numeric.NumericScreen(ctx.screen)))));
                var style =
                        new UiTheme.FlatButton(
                                UiText.of(c.style.key()),
                                () -> {
                                    c.style = c.style.next();
                                    ctx.refresh();
                                });
                rows.add("lus.style", UiText.of("lus.style"), List.of(style));
                ctx.toggle(
                        "orbhud.numbers", () -> c.showNumbers, () -> c.showNumbers = !c.showNumbers);
                ctx.toggle("orbhud.animate", () -> c.animate, () -> c.animate = !c.animate);
                ctx.toggle(
                        "orbhud.vanilla",
                        () -> c.hideVanillaBars,
                        () -> c.hideVanillaBars = !c.hideVanillaBars);
                ctx.toggle(
                        "orbhud.hide_actionbar",
                        () -> c.hideActionbar,
                        () -> c.hideActionbar = !c.hideActionbar);
                rows.add(
                        "lus.size",
                        UiText.of("lus.size"),
                        List.of(
                                ctx.slider(
                                        .65,
                                        1.25,
                                        () -> c.orbScale,
                                        v -> c.orbScale = Math.round(v * 100) / 100d,
                                        v -> Math.round(v * 100) + "%")));
                ctx.percentSetting("hud.opacity", 0, 1, () -> c.orbOpacity, v -> c.orbOpacity = v);
                ctx.pixelSetting(
                        "hud.border_width", 8, () -> c.orbBorderWidth, v -> c.orbBorderWidth = v);
                ctx.colorSettingWithThemeReset(
                        "hud.color.border",
                        "hud.border_theme",
                        c.orbBorderColor == 0 ? c.clickGui.accent : c.orbBorderColor,
                        v -> c.orbBorderColor = v,
                        () -> {
                            c.orbBorderColor = 0;
                            ctx.refresh();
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
                            ctx.refresh();
                        });
                if (showDisplay) {
                    ctx.toggle("hud.life_enabled", () -> c.lifeOrb, () -> c.lifeOrb = !c.lifeOrb);
                    ctx.toggle("hud.mana_enabled", () -> c.manaOrb, () -> c.manaOrb = !c.manaOrb);
                    ctx.toggle(
                            "hud.overflow",
                            () -> c.showOverflow,
                            () -> c.showOverflow = !c.showOverflow);
                    ctx.toggle(
                            "hud.vitality",
                            () -> c.showVitality,
                            () -> c.showVitality = !c.showVitality);
                    ctx.toggle(
                            "hud.experience",
                            () -> c.experienceBar,
                            () -> c.experienceBar = !c.experienceBar);
                    ctx.toggle(
                            "hud.defense",
                            () -> c.hudText.showDefense,
                            () -> c.hudText.showDefense = !c.hudText.showDefense);
                    ctx.toggle(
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
                            ctx.refresh();
                        });
                if (showColors) {
                    ctx.colorSetting(
                            "hud.color.experience",
                            c.experienceColor == 0 ? c.clickGui.accent : c.experienceColor,
                            v -> c.experienceColor = v);
                    ctx.colorSetting("hud.color.life", c.lifeColor, v -> c.lifeColor = v);
                    ctx.colorSetting("hud.color.shield", c.shieldColor, v -> c.shieldColor = v);
                    ctx.colorSetting("hud.color.mana", c.manaColor, v -> c.manaColor = v);
                    ctx.colorSetting(
                            "hud.color.overflow", c.overflowColor, v -> c.overflowColor = v);
                    ctx.colorSetting(
                            "hud.color.vitality", c.vitalityColor, v -> c.vitalityColor = v);
                }
                boolean showText = expanded.contains(HudSettingsLayout.Group.TEXT_SIZES);
                rows.collapsibleHeading(
                        "ui.group.hud_text",
                        showText,
                        () -> {
                            if (!expanded.remove(HudSettingsLayout.Group.TEXT_SIZES))
                                expanded.add(HudSettingsLayout.Group.TEXT_SIZES);
                            ctx.refresh();
                        });
                if (showText) {
                    rows.note("hud.text.hint");
                    ctx.textSize(
                            "hud.text.defense",
                            () -> c.hudText.defense,
                            v -> c.hudText.defense = v);
                    ctx.textSize(
                            "hud.text.reduction",
                            () -> c.hudText.reduction,
                            v -> c.hudText.reduction = v);
                    ctx.textSize("hud.text.life", () -> c.hudText.life, v -> c.hudText.life = v);
                    ctx.textSize(
                            "hud.text.life_max",
                            () -> c.hudText.lifeMax,
                            v -> c.hudText.lifeMax = v);
                    ctx.textSize(
                            "hud.text.shield", () -> c.hudText.shield, v -> c.hudText.shield = v);
                    ctx.textSize("hud.text.mana", () -> c.hudText.mana, v -> c.hudText.mana = v);
                    ctx.textSize(
                            "hud.text.mana_max",
                            () -> c.hudText.manaMax,
                            v -> c.hudText.manaMax = v);
                    ctx.textSize(
                            "hud.text.overflow",
                            () -> c.hudText.overflow,
                            v -> c.hudText.overflow = v);
                    ctx.textSize(
                            "hud.text.vitality",
                            () -> c.hudText.vitality,
                            v -> c.hudText.vitality = v);
                    ctx.textSize(
                            "hud.text.vitality_max",
                            () -> c.hudText.vitalityMax,
                            v -> c.hudText.vitalityMax = v);
                    ctx.textSize(
                            "hud.text.level", () -> c.hudText.level, v -> c.hudText.level = v);
                }
            }
            case INVENTORY -> inventoryPanelSettings(ctx);
            case HOTBAR -> hotbarPanelSettings(ctx);
        }
    }

    private static void inventoryPanelSettings(LusSectionContext ctx) {
        var c = OrbHudClient.config.inventoryHud;
        ctx.heading("hud.inventory.title");
        ctx.toggle("hud.inventory.enabled", () -> c.enabled, () -> c.enabled = !c.enabled);
        ctx.colorSettingWithThemeReset(
                "hud.inventory.color",
                "hud.inventory.theme",
                c.inventoryColor == 0 ? OrbHudClient.config.clickGui.accent : c.inventoryColor,
                v -> c.inventoryColor = v,
                () -> {
                    c.inventoryColor = 0;
                    ctx.refresh();
                });
        ctx.percentSetting(
                "hud.inventory.opacity",
                0,
                1,
                () -> c.inventoryOpacity,
                v -> c.inventoryOpacity = v);
        ctx.percentSetting(
                "hud.inventory.overall_opacity",
                0,
                1,
                () -> c.inventoryOverallOpacity,
                v -> c.inventoryOverallOpacity = v);
        ctx.percentSetting(
                "hud.inventory.size", .5, 2, () -> c.inventoryScale, v -> c.inventoryScale = v);
        ctx.heading("hud.equipment.title");
        ctx.toggle(
                "hud.inventory.equipment",
                () -> c.equipment,
                () -> {
                    c.equipment = !c.equipment;
                    ctx.refresh();
                });
        ctx.toggle(
                        "hud.inventory.pet_progress",
                        () -> c.petProgress,
                        () -> {
                            c.petProgress = !c.petProgress;
                            ctx.refresh();
                        })
                .setTooltip(Tooltip.create(UiText.of("hud.inventory.pet_progress.hint")));
        var petLevel =
                ctx.toggle(
                        "hud.inventory.pet_level", () -> c.petLevel, () -> c.petLevel = !c.petLevel);
        petLevel.active = c.petProgress && c.equipment;
        petLevel.setTooltip(Tooltip.create(UiText.of("hud.inventory.pet_level.hint")));
        // #if CHEAT
        ctx.toggle("hud.inventory.pet_alert", () -> c.petAlert.enabled, () -> {
            c.petAlert.enabled = !c.petAlert.enabled;
            dev.sanctuaryorbs.petalert.PetAlerts.reset();
        });
        ctx.add("hud.inventory.pet_sound", null,
                List.of(LusSectionContext.flat("hud.inventory.pet_sound",
                        () -> ctx.openSubScreen(new dev.sanctuaryorbs.petalert.PetAlertScreen(ctx.screen)))));
        // #endif
    }

    private static void hotbarPanelSettings(LusSectionContext ctx) {
        var c = OrbHudClient.config.inventoryHud;
        ctx.heading("hud.hotbar.title");
        ctx.toggle(
                "hud.hotbar.enabled",
                () -> c.replaceHotbar,
                () -> c.replaceHotbar = !c.replaceHotbar);
        ctx.colorSettingWithThemeReset(
                "hud.hotbar.color",
                "hud.hotbar.theme",
                c.hotbarColor == 0 ? OrbHudClient.config.clickGui.accent : c.hotbarColor,
                v -> c.hotbarColor = v,
                () -> {
                    c.hotbarColor = 0;
                    ctx.refresh();
                });
        ctx.percentSetting(
                "hud.hotbar.opacity", 0, 1, () -> c.hotbarOpacity, v -> c.hotbarOpacity = v);
        ctx.percentSetting(
                "hud.hotbar.size", .5, 2, () -> c.hotbarScale, v -> c.hotbarScale = v);
    }

    static void scoreboard(LusSectionContext ctx) {
        var c = OrbHudClient.config.scoreboard;
        var rows = ctx.rows();
        ctx.toggle("scoreboard.enabled", () -> c.enabled, () -> c.enabled = !c.enabled);
        ctx.toggle(
                "scoreboard.replace_title",
                () -> c.replaceTitle,
                () -> c.replaceTitle = !c.replaceTitle);
        rows.add(
                "scoreboard.custom_title",
                UiText.of("scoreboard.custom_title"),
                List.of(
                        scoreboardInput(
                                ctx,
                                c.customTitle,
                                s -> c.customTitle = s,
                                "scoreboard.custom_title")));
        ctx.toggle("scoreboard.hide_date", () -> c.hideDate, () -> c.hideDate = !c.hideDate);
        ctx.toggle(
                "scoreboard.hide_server_id",
                () -> c.hideServerId,
                () -> c.hideServerId = !c.hideServerId);
        ctx.toggle("scoreboard.replace_ip", () -> c.replaceIp, () -> c.replaceIp = !c.replaceIp);
        rows.add(
                "scoreboard.server_ip",
                UiText.of("scoreboard.server_ip"),
                List.of(
                        scoreboardInput(
                                ctx, c.serverIp, s -> c.serverIp = s, "scoreboard.server_ip")));
    }

    private static EditBox scoreboardInput(
            LusSectionContext ctx, String value, Consumer<String> setter, String key) {
        var box = ctx.input(value, ScoreboardConfig.MAX_TEXT_LENGTH, s -> true, setter, key);
        box.setTooltip(Tooltip.create(UiText.of("scoreboard.format_hint")));
        return box;
    }

    static void nametagTweaks(LusSectionContext ctx) {
        var c = OrbHudClient.config.nametagTweaks;
        ctx.toggle("nametagtweaks.enabled", () -> c.enabled, () -> c.enabled = !c.enabled);
        ctx.percentSetting(
                "nametagtweaks.bg_opacity",
                NametagTweaksConfig.MIN_OPACITY,
                NametagTweaksConfig.MAX_OPACITY,
                () -> c.backgroundOpacity,
                v -> c.backgroundOpacity = v);
        ctx.colorSetting(
                "nametagtweaks.bg_color",
                c.backgroundColor,
                v -> c.backgroundColor = 0xff000000 | (v & 0x00ffffff));
        var scale =
                ctx.slider(
                        NametagTweaksConfig.MIN_SCALE,
                        NametagTweaksConfig.MAX_SCALE,
                        () -> c.scale,
                        v -> c.scale = Math.round(v * 20.0) / 20.0,
                        v -> Math.round(v * 100) + "%");
        scale.keyboardStep = 0.05;
        ctx.add("nametagtweaks.scale", UiText.of("nametagtweaks.scale"), List.of(scale));
        ctx.integerSetting(
                "nametagtweaks.y_offset",
                NametagTweaksConfig.MIN_Y_OFFSET,
                NametagTweaksConfig.MAX_Y_OFFSET,
                () -> c.yOffset,
                v -> c.yOffset = v,
                " px");
        ctx.toggle(
                "nametagtweaks.text_shadow",
                () -> c.textShadow,
                () -> c.textShadow = !c.textShadow);
        ctx.note("nametagtweaks.hint");
    }

    static void damageNumber(LusSectionContext ctx) {
        var c = OrbHudClient.config.damageNumber;
        var rows = ctx.rows();
        ctx.toggle(
                "damagenumber.enabled",
                () -> c.enabled,
                () -> {
                    c.enabled = !c.enabled;
                    DamageNumberTracker.clear();
                });

        rows.heading("damagenumber.group.compact");
        ctx.toggle(
                "damagenumber.compact",
                () -> c.compactNumbers,
                () -> {
                    c.compactNumbers = !c.compactNumbers;
                    DamageNumberTracker.clear();
                });
        var decimalsBtn =
                new UiTheme.FlatButton(
                        UiText.of("damagenumber.decimals.value", c.decimalPlaces),
                        () -> {
                            c.decimalPlaces = (c.decimalPlaces + 1) % 3;
                            DamageNumberTracker.clear();
                            ctx.refresh();
                        });
        rows.add("damagenumber.decimals", UiText.of("damagenumber.decimals"), List.of(decimalsBtn));
        ctx.note("damagenumber.compact.hint");

        rows.heading("damagenumber.group.merge");
        ctx.toggle(
                "damagenumber.merge",
                () -> c.mergeDamage,
                () -> {
                    c.mergeDamage = !c.mergeDamage;
                    DamageNumberTracker.clear();
                    ctx.refresh();
                });
        var timeoutSlider =
                ctx.slider(
                        DamageNumberConfig.MIN_TIMEOUT_SECONDS,
                        DamageNumberConfig.MAX_TIMEOUT_SECONDS,
                        () -> c.mergeTimeoutSeconds,
                        v -> c.mergeTimeoutSeconds = Math.round(v * 10.0) / 10.0,
                        v -> String.format(java.util.Locale.ROOT, "%.1f s", v));
        timeoutSlider.keyboardStep = 0.1;
        rows.add("damagenumber.timeout", UiText.of("damagenumber.timeout"), List.of(timeoutSlider));
        var ySlider =
                ctx.slider(
                        DamageNumberConfig.MIN_Y_OFFSET,
                        DamageNumberConfig.MAX_Y_OFFSET,
                        () -> c.yOffset,
                        v -> c.yOffset = Math.round(v * 20.0) / 20.0,
                        v -> String.format(java.util.Locale.ROOT, "%.2f", v));
        ySlider.keyboardStep = 0.05;
        rows.add("damagenumber.y_offset", UiText.of("damagenumber.y_offset"), List.of(ySlider));
        var sideSlider =
                ctx.slider(
                        DamageNumberConfig.MIN_SIDE_OFFSET,
                        DamageNumberConfig.MAX_SIDE_OFFSET,
                        () -> c.sideOffset,
                        v -> c.sideOffset = Math.round(v * 20.0) / 20.0,
                        v -> String.format(java.util.Locale.ROOT, "%.2f", v));
        sideSlider.keyboardStep = 0.05;
        rows.add(
                "damagenumber.side_offset",
                UiText.of("damagenumber.side_offset"),
                List.of(sideSlider));
        var hideBgToggle =
                ctx.toggle(
                        "damagenumber.hide_bg",
                        () -> c.hideNametagBackground,
                        () -> {
                            c.hideNametagBackground = !c.hideNametagBackground;
                            ctx.refresh();
                        });
        hideBgToggle.active = !c.isTextureActive();
        var bgOpacitySlider =
                ctx.slider(
                        DamageNumberConfig.MIN_BG_OPACITY,
                        DamageNumberConfig.MAX_BG_OPACITY,
                        () -> c.nametagBackgroundOpacity,
                        v -> c.nametagBackgroundOpacity = Math.round(v * 100.0) / 100.0,
                        v -> Math.round(v * 100) + "%");
        bgOpacitySlider.active = !c.isTextureActive() && !c.hideNametagBackground;
        rows.add(
                "damagenumber.bg_opacity",
                UiText.of("damagenumber.bg_opacity"),
                List.of(bgOpacitySlider));
        ctx.note("damagenumber.merge.hint");

        rows.heading("damagenumber.group.texture");
        var textureToggle =
                ctx.toggle(
                        "damagenumber.texture",
                        () -> c.mergeDamage && c.useTexture,
                        () -> {
                            if (!c.mergeDamage) return;
                            c.useTexture = !c.useTexture;
                            ctx.refresh();
                        });
        textureToggle.active = c.mergeDamage;
        if (!c.mergeDamage) {
            textureToggle.setTooltip(
                    net.minecraft.client.gui.components.Tooltip.create(
                            UiText.of("damagenumber.texture.requires_merge")));
            ctx.warning("damagenumber.texture.requires_merge");
        }
        var styleBtn =
                new UiTheme.FlatButton(
                        UiText.of(c.textureStyle.langKey()),
                        () -> {
                            c.textureStyle = c.textureStyle.next();
                            ctx.refresh();
                        });
        styleBtn.active = c.mergeDamage && c.useTexture;
        rows.add(
                "damagenumber.texture_style",
                UiText.of("damagenumber.texture_style"),
                List.of(styleBtn));
        var spacingSlider =
                ctx.slider(
                        DamageNumberConfig.MIN_LETTER_SPACING,
                        DamageNumberConfig.MAX_LETTER_SPACING,
                        () -> c.letterSpacing,
                        v -> c.letterSpacing = Math.round(v * 20.0) / 20.0,
                        v -> Math.round(v * 100) + "%");
        spacingSlider.keyboardStep = 0.05;
        spacingSlider.active = c.mergeDamage && c.useTexture;
        rows.add(
                "damagenumber.letter_spacing",
                UiText.of("damagenumber.letter_spacing"),
                List.of(spacingSlider));

        rows.heading("damagenumber.group.appearance");
        var scaleSlider =
                ctx.slider(
                        DamageNumberConfig.MIN_SCALE,
                        DamageNumberConfig.MAX_SCALE,
                        () -> c.scale,
                        v -> c.scale = Math.round(v * 20.0) / 20.0,
                        v -> Math.round(v * 100) + "%");
        scaleSlider.keyboardStep = 0.05;
        rows.add("damagenumber.scale", UiText.of("damagenumber.scale"), List.of(scaleSlider));
        ctx.percentSetting(
                "damagenumber.opacity",
                DamageNumberConfig.MIN_OPACITY,
                DamageNumberConfig.MAX_OPACITY,
                () -> c.opacity,
                v -> c.opacity = v);
        ctx.toggle(
                "damagenumber.see_through",
                () -> c.seeThrough,
                () -> c.seeThrough = !c.seeThrough);
        ctx.toggle(
                "damagenumber.punch",
                () -> c.punchAnimation,
                () -> {
                    c.punchAnimation = !c.punchAnimation;
                    ctx.refresh();
                });
        var bounceSlider =
                ctx.slider(
                        DamageNumberConfig.MIN_BOUNCE_STRENGTH,
                        DamageNumberConfig.MAX_BOUNCE_STRENGTH,
                        () -> c.bounceStrength,
                        v -> c.bounceStrength = Math.round(v * 20.0) / 20.0,
                        v -> Math.round(v * 100) + "%");
        bounceSlider.keyboardStep = 0.05;
        bounceSlider.active = c.punchAnimation;
        rows.add(
                "damagenumber.bounce_strength",
                UiText.of("damagenumber.bounce_strength"),
                List.of(bounceSlider));
    }

    static void motionBlur(LusSectionContext ctx) {
        var c = OrbHudClient.config.motionBlur;
        ctx.toggle(
                "motionblur.enabled",
                () -> c.enabled,
                () -> {
                    c.enabled = !c.enabled;
                    MotionBlur.reset();
                });
        var s =
                ctx.slider(
                        0,
                        99,
                        () -> c.strength,
                        v -> c.strength = (int) Math.round(v),
                        v -> Math.round(v) + "%");
        s.keyboardStep = 1;
        ctx.add("motionblur.strength", UiText.of("motionblur.strength"), List.of(s));
    }

    static void screens(LusSectionContext ctx) {
        var c = OrbHudClient.config.screens;
        var rows = ctx.rows();
        rows.heading("ui.group.behavior");
        ctx.toggle(
                "screens.protect",
                () -> c.preventClosingScreens,
                () -> c.preventClosingScreens = !c.preventClosingScreens);
        rows.note("screens.protect.hint");
        ctx.toggle(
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
                        ctx.slider(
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
        ctx.toggle(
                "screens.server_button",
                () -> c.serverListButton,
                () -> c.serverListButton = !c.serverListButton);
        ctx.toggle(
                "screens.server_scroll",
                () -> c.keepServerScroll,
                () -> c.keepServerScroll = !c.keepServerScroll);
        ctx.toggle(
                "screens.server_preview",
                () -> c.serverPreview,
                () -> c.serverPreview = !c.serverPreview);
        rows.note("screens.preview.hint");
    }

    private static void languageSetting(LusSectionContext ctx) {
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
                            ctx.screen.rebuildAfterLanguageChange();
                        });
        ctx.heading("ui.group.language");
        ctx.add("lus.language", UiText.of("lus.language"), List.of(button));
        ctx.note("ui.language.hint");
    }
}
