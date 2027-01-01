package dev.sanctuaryorbs.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.core.ConfigShareCodec;
import dev.sanctuaryorbs.esp.ConditionModules;
import dev.sanctuaryorbs.esp.EspCondition;
import dev.sanctuaryorbs.esp.EspConfig;
import dev.sanctuaryorbs.esp.EspLocation;
import dev.sanctuaryorbs.esp.EspMobTypes;
import dev.sanctuaryorbs.esp.EspPresets;
import dev.sanctuaryorbs.esp.EspShortcut;
import dev.sanctuaryorbs.esp.EspSkyblockMobTypes;
import dev.sanctuaryorbs.hud.NotificationHud;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Custom ESP overview page, rule editor page, and Scratch-style condition block workspace. */
final class LusEspWorkspace implements LusSettingsList.BlockHost {
    private record PaletteHit(int x, int y, int w, int h, EspCondition.Type type) {}

    private record NodeHit(
            int x, int y, int w, int h, EspCondition node, EspCondition parent, boolean slot) {}

    final EspConfig.Rule rule;
    final boolean blocks;
    private final Set<EspCondition> collapsed = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Set<String> collapsedGroups = new HashSet<>();
    EspCondition selectedGroup;
    private EspCondition dragged, dragParent;
    private EspCondition.Type draggedType;
    private double pressX, pressY;
    private boolean moved;
    private String dragMessage = "";
    private final List<PaletteHit> paletteHits = new ArrayList<>();
    private final List<NodeHit> nodeHits = new ArrayList<>();

    LusEspWorkspace(EspConfig.Rule rule, boolean blocks) {
        this.rule = rule;
        this.blocks = blocks && rule != null && !rule.simpleMode;
    }

    void initBlocks() {
        if (blocks) {
            ConditionModules.root(rule);
            selectedGroup = rule.condition;
        }
    }

    void clearHits() {
        paletteHits.clear();
        nodeHits.clear();
    }

    @Override
    public boolean isSelected(EspCondition block) {
        return selectedGroup == block;
    }

    @Override
    public boolean isMoving() {
        return moved;
    }

    @Override
    public void recordNodeHit(
            int x, int y, int w, int h, EspCondition node, EspCondition parent, boolean slot) {
        nodeHits.add(new NodeHit(x, y, w, h, node, parent, slot));
    }

    void populateBlocks(LusSectionContext ctx, int contentWidth) {
        var rows = ctx.rows();
        rows.add(
                "",
                null,
                List.of(
                        LusSectionContext.flat(
                                "ui.back_rule",
                                () -> ctx.navigate(new LusScreen("esp", rule, false, "")))));
        if (rule.condition == null) {
            var empty = ctx.newRow("", UiText.of("ui.root_empty"), List.of());
            empty.rootSlot = true;
            rows.addBlock(empty, 44);
        } else {
            buildBlocks(ctx, rule.condition, null, 0, contentWidth);
            if ((rule.condition.type == EspCondition.Type.AND
                            || rule.condition.type == EspCondition.Type.OR)
                    && rule.condition.children.size() == 1)
                rows.add(
                        "",
                        null,
                        List.of(
                                LusSectionContext.flat(
                                        "ui.unwrap",
                                        () -> {
                                            rule.condition = rule.condition.children.getFirst();
                                            selectedGroup = rule.condition;
                                            ctx.changed();
                                            ctx.refresh();
                                        })));
        }
        rows.note("ui.blocks.hint");
    }

    void buildPage(LusSectionContext ctx) {
        if (rule == null) espOverview(ctx);
        else rulePage(ctx);
    }

    private void espOverview(LusSectionContext ctx) {
        var c = OrbHudClient.config.esp;
        var rows = ctx.rows();
        rows.heading("ui.group.general");
        ctx.toggle("esp.enabled", () -> c.enabled, EspShortcut::toggle);
        ctx.bindingSetting("esp.binding", "key.sanctuary_orbs.esp");
        rows.note("esp.binding.hint");
        // #if CHEAT
        ctx.toggle("esp.through_walls", () -> !c.depthCheck, () -> c.depthCheck = !c.depthCheck);
        // #endif
        rows.note("esp.priority.hint");
        ctx.discoverySettings("esp", c.discovery);
        rows.heading("ui.group.filters");
        rows.add(
                "esp.add_rule",
                null,
                List.of(
                        LusSectionContext.flat(
                                "esp.add_rule",
                                () -> {
                                    var next = new EspConfig.Rule();
                                    next.name =
                                            UiText.of("esp.new_rule", c.rules.size() + 1)
                                                    .getString();
                                    c.rules.add(next);
                                    ctx.changed();
                                    ctx.navigate(new LusScreen("esp", next, false, ""));
                                })));
        rows.add(
                "esp.export_all",
                null,
                List.of(
                        LusSectionContext.flat(
                                "esp.export_all",
                                () -> {
                                    try {
                                        ctx.minecraft.keyboardHandler.setClipboard(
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
                        LusSectionContext.flat(
                                "esp.import_rules",
                                () -> {
                                    try {
                                        var imported =
                                                ConfigShareCodec.importEspRules(
                                                        ctx.minecraft.keyboardHandler
                                                                .getClipboard());
                                        c.rules.addAll(imported);
                                        ctx.changed();
                                        OrbHudClient.config.save();
                                        NotificationHud.showNamed(
                                                UiText.of("share.esp.imported", imported.size())
                                                        .getString(),
                                                true);
                                        ctx.refresh();
                                    } catch (Exception ex) {
                                        NotificationHud.showNamed(
                                                UiText.of("share.failed").getString(), false);
                                    }
                                })));
        var grouped = new LinkedHashMap<String, List<EspConfig.Rule>>();
        for (var entry : c.rules) {
            grouped.computeIfAbsent(EspConfig.normalizeGroup(entry.group), k -> new ArrayList<>())
                    .add(entry);
        }
        boolean showGroups = grouped.keySet().stream().anyMatch(k -> !k.isEmpty());
        if (!showGroups) {
            for (var entry : c.rules) {
                addOverviewRuleRow(ctx, c, entry, false);
            }
        } else {
            for (var groupEntry : grouped.entrySet()) {
                String groupKey = groupEntry.getKey();
                var groupRules = groupEntry.getValue();
                int enabledCount = 0;
                for (var r : groupRules) if (r.enabled) enabledCount++;
                boolean isCollapsed = collapsedGroups.contains(groupKey);
                String groupTitle =
                        groupKey.isEmpty()
                                ? UiText.of("esp.group.ungrouped").getString()
                                : groupKey;
                var headerBtn =
                        new UiTheme.FlatButton(
                                Component.literal(
                                        (isCollapsed ? "▸ " : "▾ ")
                                                + groupTitle
                                                + " ("
                                                + enabledCount
                                                + "/"
                                                + groupRules.size()
                                                + ")"),
                                () -> {
                                    if (!collapsedGroups.remove(groupKey))
                                        collapsedGroups.add(groupKey);
                                    ctx.refresh();
                                });
                final boolean nextEnabled = enabledCount == 0;
                final boolean anyEnabled = enabledCount > 0;
                var groupToggle =
                        new UiTheme.ToggleButton(
                                () -> anyEnabled,
                                () -> {
                                    for (var r : groupRules) r.enabled = nextEnabled;
                                    ctx.changed();
                                    OrbHudClient.config.save();
                                    NotificationHud.showNamed(groupTitle, nextEnabled);
                                    ctx.refresh();
                                });
                var addInGroup =
                        new UiTheme.FlatButton(
                                Component.literal("+"),
                                () -> {
                                    var next = new EspConfig.Rule();
                                    next.group = groupKey;
                                    next.name =
                                            UiText.of("esp.new_rule", c.rules.size() + 1)
                                                    .getString();
                                    c.rules.add(
                                            ConditionModules.insertIndexForGroup(c, groupKey),
                                            next);
                                    collapsedGroups.remove(groupKey);
                                    ctx.changed();
                                    ctx.navigate(new LusScreen("esp", next, false, ""));
                                });
                addInGroup.setTooltip(Tooltip.create(UiText.of("esp.group.add_rule")));
                var exportGroup =
                        new UiTheme.FlatButton(
                                Component.literal("⇪"),
                                () -> {
                                    try {
                                        ctx.minecraft.keyboardHandler.setClipboard(
                                                ConfigShareCodec.exportEspRules(groupRules));
                                        NotificationHud.showNamed(
                                                UiText.of("share.exported").getString(), true);
                                    } catch (Exception ex) {
                                        NotificationHud.showNamed(
                                                UiText.of("share.failed").getString(), false);
                                    }
                                });
                exportGroup.setTooltip(Tooltip.create(UiText.of("esp.group.export")));
                rows.add("", null, List.of(headerBtn, groupToggle, addInGroup, exportGroup));
                if (!isCollapsed) {
                    for (var entry : groupRules) {
                        addOverviewRuleRow(ctx, c, entry, true);
                    }
                }
            }
        }
        if (c.rules.isEmpty()) rows.note("esp.empty");
        rows.heading("esp.presets");
        for (var preset : EspPresets.ALL) {
            var addPreset =
                    LusSectionContext.flat(
                            "esp.preset.add",
                            () -> {
                                var r = preset.factory().get();
                                c.rules.add(r);
                                ctx.changed();
                                OrbHudClient.config.save();
                                NotificationHud.showNamed(r.name, true);
                                ctx.refresh();
                            });
            rows.add(preset.key(), UiText.of(preset.key()), List.of(addPreset));
        }
    }

    private void addOverviewRuleRow(
            LusSectionContext ctx, EspConfig c, EspConfig.Rule entry, boolean withinGroup) {
        int index = c.rules.indexOf(entry);
        String prefix = withinGroup ? "  " : "";
        var open =
                new UiTheme.FlatButton(
                        Component.literal(
                                prefix
                                        + (index + 1)
                                        + "  "
                                        + (entry.name.isBlank()
                                                ? UiText.of("esp.unnamed").getString()
                                                : entry.name)),
                        () -> ctx.navigate(new LusScreen("esp", entry, false, "")));
        open.swatch = entry.argb();
        var enabled =
                new UiTheme.ToggleButton(
                        () -> entry.enabled,
                        () -> {
                            entry.enabled = !entry.enabled;
                            ctx.changed();
                            OrbHudClient.config.save();
                            NotificationHud.showNamed(entry.name, entry.enabled);
                        });
        boolean canUp =
                withinGroup ? hasNeighborInGroup(c, entry, -1) : index > 0;
        boolean canDown =
                withinGroup ? hasNeighborInGroup(c, entry, 1) : index < c.rules.size() - 1;
        var up =
                new UiTheme.FlatButton(
                        Component.literal("↑"),
                        () -> {
                            if (withinGroup) ConditionModules.moveWithinGroup(c, entry, -1);
                            else ConditionModules.move(c, entry, -1);
                            ctx.changed();
                            ctx.refresh();
                        });
        up.active = canUp;
        up.setTooltip(Tooltip.create(UiText.of("esp.up")));
        var down =
                new UiTheme.FlatButton(
                        Component.literal("↓"),
                        () -> {
                            if (withinGroup) ConditionModules.moveWithinGroup(c, entry, 1);
                            else ConditionModules.move(c, entry, 1);
                            ctx.changed();
                            ctx.refresh();
                        });
        down.active = canDown;
        down.setTooltip(Tooltip.create(UiText.of("esp.down")));
        ctx.rows().add("", null, List.of(open, enabled, up, down));
    }

    private static boolean hasNeighborInGroup(EspConfig c, EspConfig.Rule rule, int step) {
        int index = c.rules.indexOf(rule);
        if (index < 0) return false;
        String group = EspConfig.normalizeGroup(rule.group);
        for (int i = index + step; i >= 0 && i < c.rules.size(); i += step) {
            if (group.equals(EspConfig.normalizeGroup(c.rules.get(i).group))) return true;
        }
        return false;
    }

    private void rulePage(LusSectionContext ctx) {
        var rows = ctx.rows();
        rows.add(
                "",
                null,
                List.of(
                        LusSectionContext.flat(
                                "ui.back_filters",
                                () -> ctx.navigate(new LusScreen("esp", null, false, "")))));
        rows.heading("ui.group.rule");
        rows.add(
                "esp.rule_name",
                UiText.of("esp.rule_name"),
                List.of(
                        ctx.input(
                                rule.name, 128, s -> true, s -> rule.name = s, "esp.rule_name")));
        var pickGroup =
                new UiTheme.FlatButton(
                        Component.literal("▾"),
                        () ->
                                ctx.navigate(
                                        new EspGroupPickerScreen(
                                                ctx.screen,
                                                rule.group,
                                                g -> {
                                                    rule.group = EspConfig.normalizeGroup(g);
                                                    ctx.changed();
                                                    OrbHudClient.config.save();
                                                })));
        pickGroup.setTooltip(Tooltip.create(UiText.of("esp.rule_group.picker")));
        rows.add(
                "esp.rule_group",
                UiText.of("esp.rule_group"),
                List.of(
                        ctx.input(
                                rule.group,
                                32,
                                s -> true,
                                s -> rule.group = EspConfig.normalizeGroup(s),
                                "esp.rule_group"),
                        pickGroup));
        ctx.toggle("esp.rule_enabled", () -> rule.enabled, () -> rule.enabled = !rule.enabled);
        var color =
                new UiTheme.FlatButton(
                        Component.literal(rule.color),
                        () -> ctx.navigate(new ColorPickerScreen(ctx.screen, rule)));
        color.swatch = rule.argb();
        rows.add("esp.color", UiText.of("esp.color"), List.of(color));
        var thickness =
                ctx.slider(
                        1,
                        10,
                        () -> rule.width,
                        v -> rule.width = Math.round(v * 10) / 10f,
                        v -> String.format(Locale.ROOT, "%.1f px", v));
        thickness.onChange = ctx::changed;
        rows.add("esp.width", UiText.of("esp.width"), List.of(thickness));
        ctx.toggle("esp.tracer", () -> rule.tracer, () -> rule.tracer = !rule.tracer);
        // #if CHEAT
        ctx.toggle(
                "esp.rule_through_walls",
                () -> rule.throughWalls,
                () -> rule.throughWalls = !rule.throughWalls);
        // #endif
        ctx.discoveryOverride(
                "esp",
                () -> rule.discoveryOverride,
                () -> rule.discoveryOverride = !rule.discoveryOverride);
        if (rule.discoveryOverride) ctx.discoverySettings("esp", rule.discovery);
        ctx.toggle(
                "esp.simple",
                () -> rule.simpleMode,
                () -> {
                    rule.simpleMode = !rule.simpleMode;
                    ctx.refresh();
                });
        if (rule.simpleMode) {
            rows.add(
                    "esp.name_contains",
                    UiText.of("esp.name_contains"),
                    List.of(
                            ctx.input(
                                    rule.nameContains,
                                    128,
                                    s -> true,
                                    s -> rule.nameContains = s,
                                    "esp.name_contains")));
            var sbMobBtn =
                    new UiTheme.FlatButton(
                            Component.literal(EspSkyblockMobTypes.label(rule.skyblockMobType)),
                            () ->
                                    ctx.navigate(
                                            new SkyblockMobTypePickerScreen(
                                                    ctx.screen,
                                                    true,
                                                    rule.skyblockMobType,
                                                    id -> {
                                                        rule.skyblockMobType =
                                                                EspSkyblockMobTypes.normalize(id);
                                                        ctx.changed();
                                                        OrbHudClient.config.save();
                                                    })));
            rows.add(
                    "esp.skyblock_mob_type", UiText.of("esp.skyblock_mob_type"), List.of(sbMobBtn));
            var range =
                    ctx.slider(
                            1,
                            256,
                            () -> rule.maxDistance,
                            v -> rule.maxDistance = Math.round(v),
                            v -> Math.round(v) + " m");
            range.keyboardStep = 1;
            range.onChange = ctx::changed;
            rows.add("esp.max_distance", UiText.of("esp.max_distance"), List.of(range));
            var locBtn =
                    new UiTheme.FlatButton(
                            Component.literal(EspLocation.label(rule.location)),
                            () ->
                                    ctx.navigate(
                                            new LocationPickerScreen(
                                                    ctx.screen,
                                                    true,
                                                    rule.location,
                                                    id -> {
                                                        rule.location = EspLocation.normalize(id);
                                                        ctx.changed();
                                                        OrbHudClient.config.save();
                                                    })));
            rows.add("esp.location", UiText.of("esp.location"), List.of(locBtn));
        }
        var editBlocks =
                LusSectionContext.flat(
                        "ui.open_blocks",
                        () -> ctx.navigate(new LusScreen("esp", rule, true, "")));
        editBlocks.active = !rule.simpleMode;
        rows.add("esp.edit_conditions", null, List.of(editBlocks));
        rows.add(
                "esp.export_rule",
                null,
                List.of(
                        LusSectionContext.flat(
                                "esp.export_rule",
                                () -> {
                                    try {
                                        ctx.minecraft.keyboardHandler.setClipboard(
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
                        LusSectionContext.flat(
                                "esp.delete_rule",
                                () -> {
                                    OrbHudClient.config.esp.rules.remove(rule);
                                    ctx.changed();
                                    ctx.navigate(new LusScreen("esp", null, false, ""));
                                })));
    }

    private void buildBlocks(
            LusSectionContext ctx,
            EspCondition original,
            EspCondition parent,
            int depth,
            int contentWidth) {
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
                                ctx.refresh();
                            });
            fold.setTooltip(
                    Tooltip.create(
                            UiText.of(collapsed.contains(node) ? "ui.expand" : "ui.collapse")));
            widgets.add(fold);
            if (node.children == null) node.children = new ArrayList<>();
            if (node.type != EspCondition.Type.NOT) {
                var and =
                        LusSectionContext.flat(
                                "ui.and",
                                () -> {
                                    node.type = EspCondition.Type.AND;
                                    ctx.changed();
                                    ctx.refresh();
                                });
                and.selected = node.type == EspCondition.Type.AND;
                var or =
                        LusSectionContext.flat(
                                "ui.or",
                                () -> {
                                    node.type = EspCondition.Type.OR;
                                    ctx.changed();
                                    ctx.refresh();
                                });
                or.selected = node.type == EspCondition.Type.OR;
                widgets.add(and);
                widgets.add(or);
            }
        } else if (node.type == EspCondition.Type.NAME_CONTAINS) {
            var box =
                    ctx.input(
                            node.text, 128, s -> true, s -> node.text = s, "esp.name_contains");
            box.setHint(UiText.of("ui.mob_name"));
            widgets.add(box);
        } else if (node.type == EspCondition.Type.SKYBLOCK_MOB_TYPE) {
            var sbMobBtn =
                    new UiTheme.FlatButton(
                            Component.literal(EspSkyblockMobTypes.label(node.skyblockMobType)),
                            () ->
                                    ctx.navigate(
                                            new SkyblockMobTypePickerScreen(
                                                    ctx.screen,
                                                    false,
                                                    node.skyblockMobType,
                                                    id -> {
                                                        node.skyblockMobType =
                                                                EspSkyblockMobTypes.normalize(id);
                                                        ctx.changed();
                                                        OrbHudClient.config.save();
                                                    })));
            widgets.add(sbMobBtn);
        } else if (node.type == EspCondition.Type.MOB_TYPE) {
            var mobBtn =
                    new UiTheme.FlatButton(
                            Component.literal(EspMobTypes.label(node.mobType)),
                            () ->
                                    ctx.navigate(
                                            new MobTypePickerScreen(
                                                    ctx.screen,
                                                    false,
                                                    node.mobType,
                                                    id -> {
                                                        node.mobType = EspMobTypes.normalize(id);
                                                        ctx.changed();
                                                        OrbHudClient.config.save();
                                                    })));
            widgets.add(mobBtn);
        } else if (node.type == EspCondition.Type.IN_LOCATION) {
            var locBtn =
                    new UiTheme.FlatButton(
                            Component.literal(EspLocation.label(node.location)),
                            () ->
                                    ctx.navigate(
                                            new LocationPickerScreen(
                                                    ctx.screen,
                                                    false,
                                                    node.location,
                                                    id -> {
                                                        node.location = id;
                                                        ctx.changed();
                                                        OrbHudClient.config.save();
                                                    })));
            widgets.add(locBtn);
        } else {
            widgets.add(
                    ctx.input(
                            Double.toString(node.distance),
                            12,
                            LusEspWorkspace::validDistance,
                            s -> node.distance = Double.parseDouble(s),
                            "esp.distance"));
        }
        var not =
                LusSectionContext.flat(
                        "ui.not",
                        () -> {
                            if (parent == null)
                                rule.condition = ConditionModules.toggleNot(original);
                            else
                                parent.children.set(
                                        parent.children.indexOf(original),
                                        ConditionModules.toggleNot(original));
                            selectedGroup = rule.condition;
                            ctx.changed();
                            ctx.refresh();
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
                            ctx.changed();
                            ctx.refresh();
                        }));
        var row = ctx.newRow("esp.edit_conditions", typeLabel(node.type), widgets);
        row.block = node;
        row.original = original;
        row.parent = parent;
        row.depth = depth;
        row.negated = negated;
        row.group = group;
        ctx.addBlock(row, group && contentWidth >= 380 ? 32 : 48);
        if (group && !collapsed.contains(node)) {
            for (var child : new ArrayList<>(node.children))
                buildBlocks(ctx, child, node, depth + 1, contentWidth);
            var slot = ctx.newRow("", UiText.of("ui.drop_here"), List.of());
            slot.block = node;
            slot.parent = parent;
            slot.depth = depth;
            slot.slot = true;
            ctx.addBlock(slot, 26);
            row.containerEnd = slot;
        }
    }

    boolean mouseClicked(MouseButtonEvent e, boolean searching, Runnable refresh) {
        if (!blocks || !searching || e.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        for (var p : paletteHits)
            if (NativeUi.hit(e.x(), e.y(), p.x, p.y, p.w, p.h)) {
                draggedType = p.type;
                pressX = e.x();
                pressY = e.y();
                moved = false;
                return true;
            }
        for (var n : nodeHits)
            if (NativeUi.hit(e.x(), e.y(), n.x, n.y, n.w, n.h)) {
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
                    refresh.run();
                    return true;
                }
            }
        return false;
    }

    boolean mouseDragged(MouseButtonEvent e, LusSettingsList rows) {
        if (draggedType == null && dragged == null) return false;
        moved |= Math.hypot(e.x() - pressX, e.y() - pressY) > 3;
        if (e.y() < rows.getY() + 18) rows.setScrollAmount(rows.scrollAmount() - 8);
        if (e.y() > rows.getBottom() - 18) rows.setScrollAmount(rows.scrollAmount() + 8);
        return true;
    }

    boolean mouseReleased(
            MouseButtonEvent e, LusSettingsList rows, Runnable changed, Runnable refresh) {
        if (draggedType == null && dragged == null) return false;
        EspCondition target = moved ? dropTarget(e.x(), e.y()) : selectedGroup;
        if (dragged != null && !moved) {
            cancelDrag();
            return true;
        }
        EspCondition node = draggedType != null ? ConditionModules.create(draggedType) : dragged;
        EspCondition previousRoot = rule.condition;
        boolean inWorkspace =
                !moved
                        || NativeUi.hit(
                                e.x(),
                                e.y(),
                                rows.getX(),
                                rows.getY(),
                                rows.getWidth(),
                                rows.getHeight());
        if (inWorkspace && ConditionModules.place(rule, node, dragParent, target)) {
            selectedGroup = rule.condition != previousRoot ? rule.condition : target;
            changed.run();
            dragMessage = "";
        } else dragMessage = UiText.of("ui.drop_invalid").getString();
        collapsed.remove(target);
        cancelDrag();
        refresh.run();
        return true;
    }

    void cancelDrag() {
        draggedType = null;
        dragged = null;
        dragParent = null;
        moved = false;
    }

    private EspCondition dropTarget(double x, double y) {
        for (int i = nodeHits.size() - 1; i >= 0; i--) {
            var n = nodeHits.get(i);
            if (NativeUi.hit(x, y, n.x, n.y, n.w, n.h)) {
                if (n.slot) return n.node;
                return n.node.type == EspCondition.Type.NOT && n.node.children.size() == 1
                        ? n.node.children.getFirst()
                        : n.node;
            }
        }
        return null;
    }

    void renderPalette(GuiGraphicsExtractor g, Font font, int contentX, int contentWidth, int top) {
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

    void renderDragOverlay(
            GuiGraphicsExtractor g,
            Font font,
            int mx,
            int my,
            int contentX,
            int contentWidth,
            int top,
            int panelHeight) {
        if (rule != null && blocks) {
            g.text(
                    font,
                    font.plainSubstrByWidth(dragMessage, contentWidth),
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
    }

    static boolean validDistance(String s) {
        try {
            double n = Double.parseDouble(s);
            return Double.isFinite(n) && n >= 0;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    static Component typeLabel(EspCondition.Type type) {
        return UiText.of(
                "esp.type."
                        + (type == null ? EspCondition.Type.NAME_CONTAINS : type)
                                .name()
                                .toLowerCase(Locale.ROOT));
    }

    static int blockColor(EspCondition.Type type) {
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
}
