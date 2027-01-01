package dev.sanctuaryorbs.ui;

import com.mojang.blaze3d.Blaze3D;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.customize.ItemCustomize;
import dev.sanctuaryorbs.customize.ItemCustomizeScreen;
import dev.sanctuaryorbs.hud.HudEditorScreen;
import dev.sanctuaryorbs.hud.NotificationHud;
import dev.sanctuaryorbs.input.BetterInputLogic;
import dev.sanctuaryorbs.invbuttons.InvButtonEditorScreen;
import dev.sanctuaryorbs.invbuttons.InvButtonLayout;
import dev.sanctuaryorbs.invbuttons.InvButtonsConfig;
import dev.sanctuaryorbs.itemlist.ItemListFeature;
import dev.sanctuaryorbs.itemlist.MarketPrices;
import dev.sanctuaryorbs.storage.InventorySearch;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;

/** Item list, storage overlay, inventory search, inv buttons, item customize, and better input. */
final class LusInventorySections {
    private LusInventorySections() {}

    static void itemList(LusSectionContext ctx) {
        var c = ItemListFeature.config;
        var rows = ctx.rows();
        ctx.toggle("itemlist.enabled", () -> c.enabled, () -> ItemListFeature.setEnabled(!c.enabled));
        ctx.liveStatus("itemlist.status", ItemListFeature::liveStatusText);
        rows.add(
                "itemlist.refresh",
                null,
                List.of(LusSectionContext.flat("itemlist.refresh", ItemListFeature::refresh)));

        rows.heading("itemlist.section.display");
        ctx.toggle(
                "itemlist.tab_open",
                () -> c.tabOpen,
                () -> {
                    c.tabOpen = !c.tabOpen;
                    c.save();
                });
        ctx.toggle(
                "itemlist.keep_open",
                () -> c.keepOpen,
                () -> {
                    c.keepOpen = !c.keepOpen;
                    c.save();
                });
        ctx.toggle(
                "itemlist.open_when_searching",
                () -> c.openWhenSearching,
                () -> {
                    c.openWhenSearching = !c.openWhenSearching;
                    c.save();
                });
        ctx.toggle(
                "itemlist.auto_turnoff_search",
                () -> c.autoTurnOffSearchMode,
                () -> {
                    c.autoTurnOffSearchMode = !c.autoTurnOffSearchMode;
                    c.save();
                });
        ctx.toggle(
                "itemlist.round_slots",
                () -> c.roundSlotStyle,
                () -> {
                    c.roundSlotStyle = !c.roundSlotStyle;
                    c.save();
                });
        var colsSlider =
                ctx.slider(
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
                ctx.slider(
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
                ctx.slider(
                        0.6,
                        1.5,
                        () -> c.paneWidthMult,
                        v -> {
                            c.paneWidthMult = (float) v;
                            c.save();
                        },
                        v -> String.format(Locale.ROOT, "%.1fx", v));
        widthSlider.keyboardStep = 0.1;
        rows.add("itemlist.pane_width", UiText.of("itemlist.pane_width"), List.of(widthSlider));
        var padSlider =
                ctx.slider(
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
                ctx.slider(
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
                ctx.slider(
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
                ctx.slider(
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
        ctx.colorSetting(
                "itemlist.bg_color",
                c.backgroundColor & 0xffffff,
                v -> {
                    c.backgroundColor = (c.backgroundColor & 0xff000000) | (v & 0xffffff);
                    c.save();
                });
        ctx.colorSetting(
                "itemlist.slot_color",
                c.slotColor & 0xffffff,
                v -> {
                    c.slotColor = (c.slotColor & 0xff000000) | (v & 0xffffff);
                    c.save();
                });
        ctx.colorSetting(
                "itemlist.fav_color",
                c.favouriteColor & 0xffffff,
                v -> {
                    c.favouriteColor = (c.favouriteColor & 0xff000000) | (v & 0xffffff);
                    c.save();
                });

        rows.heading("itemlist.section.catalog");
        ctx.toggle(
                "itemlist.collapse",
                () -> c.collapseVariants,
                () -> ItemListFeature.setCollapseVariants(!c.collapseVariants));
        ctx.toggle(
                "itemlist.official_textures",
                () -> c.officialTextures,
                () -> ItemListFeature.setOfficialTextures(!c.officialTextures));
        ctx.toggle(
                "itemlist.show_vanilla",
                () -> c.showVanillaItems,
                () -> ItemListFeature.setShowVanillaItems(!c.showVanillaItems));
        ctx.toggle(
                "itemlist.always_monsters",
                () -> c.alwaysShowMonsters,
                () -> ItemListFeature.setAlwaysShowMonsters(!c.alwaysShowMonsters));
        ctx.toggle(
                "itemlist.right_click_wiki",
                () -> c.rightClickWiki,
                () -> ItemListFeature.setRightClickWiki(!c.rightClickWiki));
        ctx.toggle(
                "itemlist.fetch_prices",
                () -> c.fetchPrices,
                () -> ItemListFeature.setFetchPrices(!c.fetchPrices));
        ctx.toggle(
                "itemlist.tooltip_prices",
                () -> c.tooltipPrices,
                () -> ItemListFeature.setTooltipPrices(!c.tooltipPrices));
        ctx.toggle(
                "itemlist.compact_prices",
                () -> c.compactTooltipPrices,
                () -> ItemListFeature.setCompactTooltipPrices(!c.compactTooltipPrices));
        ctx.toggle(
                "itemlist.tooltip_hints",
                () -> c.tooltipHints,
                () -> {
                    c.tooltipHints = !c.tooltipHints;
                    c.save();
                });
        ctx.toggle(
                "itemlist.shift_price_trend",
                () -> c.shiftClickPriceTrend,
                () -> {
                    c.shiftClickPriceTrend = !c.shiftClickPriceTrend;
                    c.save();
                });
        ctx.toggle(
                "itemlist.supercraft_calc",
                () -> c.supercraftCalculator,
                () -> {
                    c.supercraftCalculator = !c.supercraftCalculator;
                    c.save();
                });
        var crocSlider =
                ctx.slider(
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
        ctx.toggle(
                "itemlist.shard_buy_order",
                () -> c.shardBuyOrder,
                () -> {
                    c.shardBuyOrder = !c.shardBuyOrder;
                    c.save();
                });

        rows.heading("itemlist.section.keybinds");
        ctx.bindingSetting("itemlist.key.recipe", "key.sanctuary_orbs.itemlist.recipe");
        ctx.bindingSetting("itemlist.key.usage", "key.sanctuary_orbs.itemlist.usage");
        ctx.bindingSetting("itemlist.key.favourite", "key.sanctuary_orbs.itemlist.favourite");
        ctx.bindingSetting("itemlist.key.prev_recipe", "key.sanctuary_orbs.itemlist.prev_recipe");
        ctx.bindingSetting("itemlist.key.next_recipe", "key.sanctuary_orbs.itemlist.next_recipe");
        ctx.bindingSetting("itemlist.key.toggle", "key.sanctuary_orbs.itemlist.toggle");
        ctx.bindingSetting("itemlist.key.close", "key.sanctuary_orbs.itemlist.close");
        ctx.bindingSetting("itemlist.key.ah_bz", "key.sanctuary_orbs.itemlist.ah_bz");
        ctx.bindingSetting("itemlist.key.give", "key.sanctuary_orbs.itemlist.give");
    }

    static void storage(LusSectionContext ctx) {
        var c = OrbHudClient.config.storage;
        var rows = ctx.rows();
        ctx.toggle("storage.enabled", () -> c.enabled, () -> c.enabled = !c.enabled);
        ctx.bindingSetting("storage.binding", "key.sanctuary_orbs.storage");
        ctx.toggle(
                "storage.hud_interaction",
                () -> c.hudInteraction,
                () -> c.hudInteraction = !c.hudInteraction);
        ctx.integerSetting("storage.columns", 1, 6, () -> c.columns, v -> c.columns = v, "");
        var scale =
                ctx.slider(.5, 2, () -> c.scale, v -> c.scale = v, v -> Math.round(v * 100) + "%");
        scale.keyboardStep = .01;
        rows.add("storage.scale", UiText.of("storage.scale"), List.of(scale));
        ctx.toggle(
                "storage.show_value",
                () -> c.showValueSummary,
                () -> c.showValueSummary = !c.showValueSummary);
        ctx.toggle(
                "storage.highlight_valuable",
                () -> c.highlightValuable,
                () -> c.highlightValuable = !c.highlightValuable);
        var valThresh =
                ctx.slider(
                        10_000,
                        50_000_000,
                        () -> c.valueHighlightThreshold,
                        v -> c.valueHighlightThreshold = Math.round(v / 50_000.0) * 50_000L,
                        v -> MarketPrices.formatShort(Math.round(v / 50_000.0) * 50_000L));
        valThresh.keyboardStep = 50_000;
        rows.add(
                "storage.value_threshold",
                UiText.of("storage.value_threshold"),
                List.of(valThresh));
    }

    static void inventorySearch(LusSectionContext ctx) {
        var c = OrbHudClient.config.inventorySearch;
        ctx.toggle(
                "search.enabled",
                () -> c.enabled,
                () -> {
                    c.enabled = !c.enabled;
                    InventorySearch.reset();
                });
        ctx.bindingSetting("search.binding", "key.sanctuary_orbs.search");
        ctx.toggle("search.lore", () -> c.lore, () -> c.lore = !c.lore);
        ctx.toggle("search.ignore_case", () -> c.ignoreCase, () -> c.ignoreCase = !c.ignoreCase);
        ctx.colorSetting("search.color", c.color, v -> c.color = v);
        ctx.add(
                "search.position",
                null,
                List.of(
                        LusSectionContext.flat(
                                "hud.editor",
                                () -> ctx.minecraft.gui.setScreen(new HudEditorScreen(ctx.screen)))));
    }

    static void invButtons(LusSectionContext ctx) {
        var c = InvButtonsConfig.get();
        var rows = ctx.rows();
        ctx.toggle(
                "invbuttons.enabled",
                () -> c.enabled,
                () -> {
                    c.enabled = !c.enabled;
                    InvButtonsConfig.save();
                });
        ctx.bindingSetting("invbuttons.binding", "key.sanctuary_orbs.invbuttons");
        ctx.toggle(
                "invbuttons.tooltips",
                () -> c.showTooltips,
                () -> {
                    c.showTooltips = !c.showTooltips;
                    InvButtonsConfig.save();
                });
        ctx.toggle(
                "invbuttons.hide_creative",
                () -> c.hideInCreative,
                () -> {
                    c.hideInCreative = !c.hideInCreative;
                    InvButtonsConfig.save();
                });
        ctx.toggle(
                "invbuttons.grid_snap",
                () -> c.gridSnap,
                () -> {
                    c.gridSnap = !c.gridSnap;
                    InvButtonsConfig.save();
                });
        ctx.toggle(
                "invbuttons.hover_expand",
                () -> c.hoverExpandFolders,
                () -> {
                    c.hoverExpandFolders = !c.hoverExpandFolders;
                    InvButtonsConfig.save();
                });
        ctx.toggle(
                "invbuttons.close_on_click",
                () -> c.closeFolderOnClick,
                () -> {
                    c.closeFolderOnClick = !c.closeFolderOnClick;
                    InvButtonsConfig.save();
                });
        rows.add(
                "invbuttons.open_editor",
                null,
                List.of(
                        LusSectionContext.flat(
                                "invbuttons.open_editor",
                                () -> {
                                    InvButtonsConfig.save();
                                    ctx.navigate(new InvButtonEditorScreen(ctx.screen));
                                })));
        rows.add(
                "invbuttons.export_code",
                null,
                List.of(
                        LusSectionContext.flat(
                                "invbuttons.export_code",
                                () -> {
                                    try {
                                        ctx.minecraft.keyboardHandler.setClipboard(
                                                InvButtonLayout.exportShareCode(c.buttons));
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
                        LusSectionContext.flat(
                                "invbuttons.import_code",
                                () -> {
                                    try {
                                        var imported =
                                                InvButtonLayout.importButtons(
                                                        ctx.minecraft.keyboardHandler
                                                                .getClipboard());
                                        c.buttons = new ArrayList<>(imported);
                                        InvButtonsConfig.save();
                                        NotificationHud.showNamed(
                                                UiText.of(
                                                                "invbuttons.editor.status.imported",
                                                                imported.size())
                                                        .getString(),
                                                true);
                                        ctx.refresh();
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
                        LusSectionContext.flat(
                                "invbuttons.open_folder",
                                () -> {
                                    try {
                                        var dir = InvButtonsConfig.configDir();
                                        Files.createDirectories(dir);
                                        Blaze3D.openPath(dir);
                                    } catch (Exception ignored) {
                                    }
                                })));
        rows.heading("invbuttons.profiles");
        var profiles = InvButtonsConfig.getProfileNames();
        if (profiles.isEmpty()) rows.note("invbuttons.profiles.empty");
        for (String name : profiles) {
            var load =
                    LusSectionContext.flat(
                            "invbuttons.profile.load",
                            () -> {
                                if (InvButtonsConfig.loadProfile(name))
                                    NotificationHud.showNamed(name, true);
                            });
            var del =
                    new UiTheme.FlatButton(
                            Component.literal("×"),
                            () -> {
                                InvButtonsConfig.deleteProfile(name);
                                ctx.refresh();
                            });
            rows.add("invbuttons.profiles", Component.literal(name), List.of(load, del));
        }
    }

    static void itemCustomize(LusSectionContext ctx) {
        var cfg = ItemCustomize.config();
        var rows = ctx.rows();
        ctx.toggle(
                "itemcustomize.enabled",
                () -> cfg.enabled,
                () -> ItemCustomize.setEnabled(!cfg.enabled));
        ctx.liveStatus(
                "itemcustomize.status",
                () ->
                        UiText.of("itemcustomize.status", ItemCustomize.config().totalRules())
                                .getString());
        rows.add(
                "itemcustomize.open",
                null,
                List.of(
                        LusSectionContext.flat(
                                "itemcustomize.open",
                                () ->
                                        ctx.minecraft.gui.setScreen(
                                                new ItemCustomizeScreen(ctx.screen, false)))));
        rows.add(
                "itemcustomize.manage",
                null,
                List.of(
                        LusSectionContext.flat(
                                "itemcustomize.manage",
                                () ->
                                        ctx.minecraft.gui.setScreen(
                                                new ItemCustomizeScreen(ctx.screen, true)))));
        rows.note("itemcustomize.hint");
    }

    static void betterInput(LusSectionContext ctx) {
        var c = OrbHudClient.config.betterInput;
        var rows = ctx.rows();
        rows.heading("ui.group.behavior");
        ctx.toggle("betterinput.enabled", () -> c.enabled, () -> c.enabled = !c.enabled);
        rows.note("betterinput.hint");
        rows.add(
                "betterinput.default_mode",
                UiText.of("betterinput.default_mode"),
                List.of(
                        LusSectionContext.flat(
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
                                    ctx.screen.populate();
                                })));
        ctx.toggle(
                "betterinput.remember_text",
                () -> c.rememberLastText,
                () -> c.rememberLastText = !c.rememberLastText);
        ctx.toggle(
                "betterinput.remember_mode",
                () -> c.rememberLastMode,
                () -> c.rememberLastMode = !c.rememberLastMode);
        rows.heading("betterinput.history");
        rows.add(
                "betterinput.clear_history",
                UiText.of("betterinput.clear_history"),
                List.of(
                        LusSectionContext.flat(
                                "betterinput.clear_history.button",
                                () -> {
                                    c.clearAllHistory();
                                    OrbHudClient.config.save();
                                    NotificationHud.showNamed(
                                            UiText.of("betterinput.clear_history.done").getString(),
                                            true);
                                    ctx.screen.populate();
                                })));
        rows.note("betterinput.history.legend");
    }
}
