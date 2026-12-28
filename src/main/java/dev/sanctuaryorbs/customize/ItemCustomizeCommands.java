package dev.sanctuaryorbs.customize;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.itemlist.ItemListFeature;
import java.util.Locale;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Registers /luscustomize, /lusrename, and /lus customize / /lus rename subcommands. Never
 * registers /neurename or /neucustomize.
 */
public final class ItemCustomizeCommands {
    private ItemCustomizeCommands() {}

    private static final SuggestionProvider<FabricClientCommandSource> ITEM_SUGGESTIONS =
            (ctx, builder) -> {
                String rem = builder.getRemaining().toLowerCase(Locale.ROOT);
                int count = 0;
                for (String id : ItemListFeature.stacks().keySet()) {
                    if (id.toLowerCase(Locale.ROOT).startsWith(rem)) {
                        builder.suggest(id);
                        if (++count >= 60) return builder.buildFuture();
                    }
                }
                var snap = dev.sanctuaryorbs.itemlist.HypixelItemModels.snapshot();
                if (snap != null && !snap.loadedModels().isEmpty()) {
                    for (var modelId : snap.loadedModels()) {
                        if (!"hypixel_skyblock".equals(modelId.getNamespace())
                                || !modelId.getPath().startsWith("item/")) continue;
                        String s = modelId.toString();
                        if (s.startsWith(rem)
                                || modelId.getPath().substring("item/".length()).startsWith(rem)) {
                            builder.suggest(s);
                            if (++count >= 120) return builder.buildFuture();
                        }
                    }
                }
                for (var id : BuiltInRegistries.ITEM.keySet()) {
                    String s = id.toString();
                    if (s.startsWith(rem) || id.getPath().startsWith(rem)) {
                        builder.suggest(s);
                        if (++count >= 160) break;
                    }
                }
                return builder.buildFuture();
            };

    private static final SuggestionProvider<FabricClientCommandSource> DYE_SUGGESTIONS =
            (ctx, builder) -> {
                String rem = builder.getRemaining().toLowerCase(Locale.ROOT);
                for (String special : new String[] {"clear", "rainbow"}) {
                    if (special.startsWith(rem)) builder.suggest(special);
                }
                for (var p : ItemCustomizeFormat.DYE_PRESETS) {
                    if (p.id().startsWith(rem)) builder.suggest(p.id());
                }
                return builder.buildFuture();
            };

    private static final SuggestionProvider<FabricClientCommandSource> BBMODEL_SUGGESTIONS =
            (ctx, builder) -> {
                String rem = builder.getRemaining().toLowerCase(Locale.ROOT);
                for (String special : new String[] {"clear", "reload", "folder"}) {
                    if (special.startsWith(rem)) builder.suggest(special);
                }
                for (String f : BbmodelManager.listAvailable()) {
                    if (f.toLowerCase(Locale.ROOT).startsWith(rem)) builder.suggest(f);
                }
                return builder.buildFuture();
            };

    private static final SuggestionProvider<FabricClientCommandSource> BBANIM_SUGGESTIONS =
            (ctx, builder) -> {
                String rem = builder.getRemaining().toLowerCase(Locale.ROOT);
                for (String special : new String[] {"auto", "none"}) {
                    if (special.startsWith(rem)) builder.suggest(special);
                }
                var mc = Minecraft.getInstance();
                if (mc.player != null) {
                    var target = ItemCustomize.targetFor(mc.player.getMainHandItem());
                    var rule = target == null ? null : ItemCustomize.ruleForTarget(target);
                    if (rule != null && !rule.bbmodel.isBlank()) {
                        for (String a : BbmodelManager.listAnimations(rule.bbmodel)) {
                            if (a.toLowerCase(Locale.ROOT).startsWith(rem)) builder.suggest(a);
                        }
                    }
                }
                return builder.buildFuture();
            };

    public static void register(
            CommandDispatcher<FabricClientCommandSource> dispatcher,
            LiteralArgumentBuilder<FabricClientCommandSource> lusRoot) {
        dispatcher.register(buildCustomize("selenecustomize"));
        dispatcher.register(buildRename("selenerename"));
        lusRoot.then(buildCustomize("customize"));
        lusRoot.then(buildRename("rename"));
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> buildCustomize(String name) {
        return ClientCommands.literal(name)
                .executes(ctx -> {
                    openGui(false);
                    return 1;
                })
                .then(
                        ClientCommands.literal("list")
                                .executes(ctx -> {
                                    openGui(true);
                                    return 1;
                                }))
                .then(
                        ClientCommands.literal("clear")
                                .executes(ctx -> clearAllOnHeld(ctx.getSource())))
                .then(
                        ClientCommands.literal("reset")
                                .executes(ctx -> clearAllOnHeld(ctx.getSource())))
                .then(ClientCommands.literal("export").executes(ctx -> exportHeld(ctx.getSource())))
                .then(
                        ClientCommands.literal("import")
                                .then(
                                        ClientCommands.argument(
                                                        "code", StringArgumentType.greedyString())
                                                .executes(ctx ->
                                                        importHeld(
                                                                ctx.getSource(),
                                                                StringArgumentType.getString(
                                                                        ctx, "code")))))
                .then(ClientCommands.literal("help").executes(ctx -> sendHelp(ctx.getSource())));
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> buildRename(String name) {
        return ClientCommands.literal(name)
                .executes(ctx -> {
                    openGui(false);
                    return 1;
                })
                .then(
                        ClientCommands.literal("gui")
                                .executes(ctx -> {
                                    openGui(false);
                                    return 1;
                                }))
                .then(
                        ClientCommands.literal("list")
                                .executes(ctx -> {
                                    openGui(true);
                                    return 1;
                                }))
                .then(
                        ClientCommands.literal("set")
                                .then(
                                        ClientCommands.argument(
                                                        "name", StringArgumentType.greedyString())
                                                .executes(ctx ->
                                                        setName(
                                                                ctx.getSource(),
                                                                StringArgumentType.getString(
                                                                        ctx, "name")))))
                .then(ClientCommands.literal("clear").executes(ctx -> clearName(ctx.getSource())))
                .then(ClientCommands.literal("reset").executes(ctx -> clearName(ctx.getSource())))
                .then(
                        ClientCommands.literal("resetall")
                                .executes(ctx -> clearAllOnHeld(ctx.getSource())))
                .then(
                        ClientCommands.literal("rainbow")
                                .executes(ctx -> toggleRainbow(ctx.getSource(), null))
                                .then(
                                        ClientCommands.literal("on")
                                                .executes(ctx ->
                                                        toggleRainbow(ctx.getSource(), true)))
                                .then(
                                        ClientCommands.literal("off")
                                                .executes(ctx ->
                                                        toggleRainbow(ctx.getSource(), false))))
                .then(
                        ClientCommands.literal("stars")
                                .executes(ctx -> toggleStars(ctx.getSource(), null))
                                .then(
                                        ClientCommands.literal("on")
                                                .executes(
                                                        ctx -> toggleStars(ctx.getSource(), true)))
                                .then(
                                        ClientCommands.literal("off")
                                                .executes(ctx ->
                                                        toggleStars(ctx.getSource(), false))))
                .then(
                        ClientCommands.literal("glint")
                                .then(
                                        ClientCommands.argument("mode", StringArgumentType.word())
                                                .suggests((ctx, b) -> {
                                                    b.suggest("default");
                                                    b.suggest("on");
                                                    b.suggest("off");
                                                    return b.buildFuture();
                                                })
                                                .executes(ctx ->
                                                        setGlint(
                                                                ctx.getSource(),
                                                                StringArgumentType.getString(
                                                                        ctx, "mode")))))
                .then(
                        ClientCommands.literal("color")
                                .then(
                                        ClientCommands.argument(
                                                        "value", StringArgumentType.greedyString())
                                                .suggests(DYE_SUGGESTIONS)
                                                .executes(ctx ->
                                                        setColor(
                                                                ctx.getSource(),
                                                                StringArgumentType.getString(
                                                                        ctx, "value")))))
                .then(
                        ClientCommands.literal("item")
                                .then(
                                        ClientCommands.argument(
                                                        "id", StringArgumentType.greedyString())
                                                .suggests(ITEM_SUGGESTIONS)
                                                .executes(ctx ->
                                                        setItem(
                                                                ctx.getSource(),
                                                                StringArgumentType.getString(
                                                                        ctx, "id")))))
                .then(
                        ClientCommands.literal("skull")
                                .then(
                                        ClientCommands.argument(
                                                        "value", StringArgumentType.greedyString())
                                                .executes(ctx ->
                                                        setSkull(
                                                                ctx.getSource(),
                                                                StringArgumentType.getString(
                                                                        ctx, "value")))))
                .then(
                        ClientCommands.literal("bbmodel")
                                .then(
                                        ClientCommands.argument(
                                                        "file", StringArgumentType.greedyString())
                                                .suggests(BBMODEL_SUGGESTIONS)
                                                .executes(ctx ->
                                                        setBbmodel(
                                                                ctx.getSource(),
                                                                StringArgumentType.getString(
                                                                        ctx, "file")))))
                .then(
                        ClientCommands.literal("bbscale")
                                .then(
                                        ClientCommands.argument(
                                                        "scale",
                                                        FloatArgumentType.floatArg(0.2f, 3.0f))
                                                .executes(ctx ->
                                                        setBbScale(
                                                                ctx.getSource(),
                                                                FloatArgumentType.getFloat(
                                                                        ctx, "scale")))))
                .then(
                        ClientCommands.literal("bbgui")
                                .executes(ctx -> toggleBbGui(ctx.getSource(), null))
                                .then(
                                        ClientCommands.literal("on")
                                                .executes(
                                                        ctx -> toggleBbGui(ctx.getSource(), true)))
                                .then(
                                        ClientCommands.literal("off")
                                                .executes(ctx ->
                                                        toggleBbGui(ctx.getSource(), false))))
                .then(
                        ClientCommands.literal("bbanim")
                                .then(
                                        ClientCommands.argument(
                                                        "name", StringArgumentType.greedyString())
                                                .suggests(BBANIM_SUGGESTIONS)
                                                .executes(ctx ->
                                                        setBbAnim(
                                                                ctx.getSource(),
                                                                StringArgumentType.getString(
                                                                        ctx, "name")))))
                .then(
                        ClientCommands.literal("bbanimspeed")
                                .then(
                                        ClientCommands.argument(
                                                        "speed",
                                                        FloatArgumentType.floatArg(0.1f, 3.0f))
                                                .executes(ctx ->
                                                        setBbAnimSpeed(
                                                                ctx.getSource(),
                                                                FloatArgumentType.getFloat(
                                                                        ctx, "speed")))))
                .then(ClientCommands.literal("copyuuid").executes(ctx -> copyUuid(ctx.getSource())))
                .then(ClientCommands.literal("help").executes(ctx -> sendHelp(ctx.getSource())));
    }

    private static void openGui(boolean manageAll) {
        OrbHudClient.openPage(manageAll ? "itemcustomize_list" : "itemcustomize");
    }

    private static ItemCustomize.Target requireTarget(FabricClientCommandSource src) {
        var mc = Minecraft.getInstance();
        ItemStack held = mc.player == null ? ItemStack.EMPTY : mc.player.getMainHandItem();
        if (held.isEmpty()) {
            src.sendFeedback(
                    msg(
                            ItemListFeature.text(
                                    "请先手持一件 SkyBlock 物品",
                                    "Hold a SkyBlock item in your main hand first"),
                            ChatFormatting.RED));
            return null;
        }
        var target = ItemCustomize.targetFor(held);
        if (target == null) {
            src.sendFeedback(
                    msg(
                            ItemListFeature.text(
                                    "该物品没有 SkyBlock UUID 或 ID，无法绑定自定义外观",
                                    "This item has no SkyBlock UUID or ID"),
                            ChatFormatting.RED));
            return null;
        }
        return target;
    }

    private static int setName(FabricClientCommandSource src, String value) {
        var target = requireTarget(src);
        if (target == null) return 0;
        ItemCustomize.updateRule(target, r -> r.customName = value);
        src.sendFeedback(
                msg(
                        ItemListFeature.text("已更新物品名称", "Updated custom item name"),
                        ChatFormatting.GREEN));
        return 1;
    }

    private static int clearName(FabricClientCommandSource src) {
        var target = requireTarget(src);
        if (target == null) return 0;
        ItemCustomize.updateRule(
                target,
                r -> {
                    r.customName = "";
                    r.animatedRainbowName = false;
                });
        src.sendFeedback(
                msg(
                        ItemListFeature.text("已清除自定义名称", "Cleared custom name"),
                        ChatFormatting.YELLOW));
        return 1;
    }

    private static int clearAllOnHeld(FabricClientCommandSource src) {
        var target = requireTarget(src);
        if (target == null) return 0;
        boolean removed = ItemCustomize.clearRule(target);
        src.sendFeedback(
                msg(
                        removed
                                ? ItemListFeature.text(
                                        "已清除该物品的全部自定义外观", "Cleared all customizations on held item")
                                : ItemListFeature.text(
                                        "该物品当前没有自定义外观", "Held item has no customizations"),
                        removed ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        return 1;
    }

    private static int toggleRainbow(FabricClientCommandSource src, Boolean explicit) {
        var target = requireTarget(src);
        if (target == null) return 0;
        final boolean[] nextVal = new boolean[1];
        ItemCustomize.updateRule(
                target,
                r -> {
                    r.animatedRainbowName = explicit != null ? explicit : !r.animatedRainbowName;
                    nextVal[0] = r.animatedRainbowName;
                });
        src.sendFeedback(
                msg(
                        ItemListFeature.text("动态彩虹名称: ", "Animated rainbow name: ")
                                + (nextVal[0] ? "ON" : "OFF"),
                        nextVal[0] ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        return 1;
    }

    private static int toggleStars(FabricClientCommandSource src, Boolean explicit) {
        var target = requireTarget(src);
        if (target == null) return 0;
        final boolean[] nextVal = new boolean[1];
        ItemCustomize.updateRule(
                target,
                r -> {
                    r.keepStars = explicit != null ? explicit : !r.keepStars;
                    nextVal[0] = r.keepStars;
                });
        src.sendFeedback(
                msg(
                        ItemListFeature.text("保留原星级后缀: ", "Keep original stars: ")
                                + (nextVal[0] ? "ON" : "OFF"),
                        nextVal[0] ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        return 1;
    }

    private static int setGlint(FabricClientCommandSource src, String raw) {
        var target = requireTarget(src);
        if (target == null) return 0;
        var mode = ItemCustomizeConfig.GlintMode.parse(raw);
        if (mode == null) {
            src.sendFeedback(
                    msg(
                            ItemListFeature.text(
                                    "无效光效模式，请使用 default / on / off",
                                    "Invalid glint mode. Use default / on / off"),
                            ChatFormatting.RED));
            return 0;
        }
        ItemCustomize.updateRule(target, r -> r.glint = mode);
        src.sendFeedback(
                msg(
                        ItemListFeature.text("附魔光效已设为: ", "Glint mode set to: ") + mode.name(),
                        ChatFormatting.GREEN));
        return 1;
    }

    private static int setColor(FabricClientCommandSource src, String raw) {
        var target = requireTarget(src);
        if (target == null) return 0;
        String s = raw.trim().toLowerCase(Locale.ROOT);
        if (s.equals("clear") || s.equals("default") || s.equals("reset")) {
            ItemCustomize.updateRule(target, r -> r.dyeMode = ItemCustomizeConfig.DyeMode.DEFAULT);
            src.sendFeedback(
                    msg(
                            ItemListFeature.text("已恢复默认皮革染色", "Reset leather dye color"),
                            ChatFormatting.YELLOW));
            return 1;
        }
        if (s.equals("rainbow")) {
            ItemCustomize.updateRule(target, r -> r.dyeMode = ItemCustomizeConfig.DyeMode.RAINBOW);
            src.sendFeedback(
                    msg(
                            ItemListFeature.text("已启用动态彩虹染色", "Enabled rainbow leather dye"),
                            ChatFormatting.GREEN));
            return 1;
        }
        int rgb = ItemCustomizeFormat.parseHexRgb(raw);
        if (rgb < 0) {
            var preset = ItemCustomizeFormat.findDyePreset(raw);
            if (preset != null) rgb = preset.rgb();
        }
        if (rgb < 0) {
            src.sendFeedback(
                    msg(
                            ItemListFeature.text(
                                    "无效颜色，请使用 #RRGGBB、rainbow、clear 或染料预设名",
                                    "Invalid color. Use #RRGGBB, rainbow, clear, or a dye preset"),
                            ChatFormatting.RED));
            return 0;
        }
        int finalRgb = rgb;
        ItemCustomize.updateRule(
                target,
                r -> {
                    r.dyeMode = ItemCustomizeConfig.DyeMode.SOLID;
                    r.dyeColor = finalRgb;
                });
        src.sendFeedback(
                msg(
                        ItemListFeature.text("皮革染色已设为 ", "Leather dye set to ")
                                + ItemCustomizeFormat.formatHexRgb(finalRgb),
                        ChatFormatting.GREEN));
        return 1;
    }

    private static int setItem(FabricClientCommandSource src, String raw) {
        var target = requireTarget(src);
        if (target == null) return 0;
        String s = raw.trim();
        if (s.equalsIgnoreCase("clear")
                || s.equalsIgnoreCase("reset")
                || s.equalsIgnoreCase("default")) {
            ItemCustomize.updateRule(target, r -> r.customItem = "");
            src.sendFeedback(
                    msg(
                            ItemListFeature.text("已清除自定义模型", "Cleared custom item model"),
                            ChatFormatting.YELLOW));
            return 1;
        }
        ItemCustomize.updateRule(
                target,
                r -> {
                    r.customItem = s;
                    r.customSkullTexture = "";
                    r.bbmodel = "";
                });
        src.sendFeedback(
                msg(
                        ItemListFeature.text("自定义模型已设为: ", "Custom item set to: ") + s,
                        ChatFormatting.GREEN));
        return 1;
    }

    private static int setSkull(FabricClientCommandSource src, String raw) {
        var target = requireTarget(src);
        if (target == null) return 0;
        String s = raw.trim();
        if (s.equalsIgnoreCase("clear")
                || s.equalsIgnoreCase("reset")
                || s.equalsIgnoreCase("default")) {
            ItemCustomize.updateRule(target, r -> r.customSkullTexture = "");
            src.sendFeedback(
                    msg(
                            ItemListFeature.text("已清除自定义头颅", "Cleared custom skull"),
                            ChatFormatting.YELLOW));
            return 1;
        }
        boolean valid =
                !ItemCustomizeFormat.normalizeSkullBase64(s).isEmpty()
                        || !ItemCustomizeFormat.extractPlayerName(s).isEmpty();
        if (!valid) {
            src.sendFeedback(
                    msg(
                            ItemListFeature.text(
                                    "无效头颅：请输入玩家名、64位纹理哈希或Base64纹理",
                                    "Invalid skull: use player name, 64-char hash, or Base64"
                                            + " texture"),
                            ChatFormatting.RED));
            return 0;
        }
        ItemCustomize.updateRule(
                target,
                r -> {
                    r.customSkullTexture = s;
                    r.customItem = "";
                    r.bbmodel = "";
                });
        src.sendFeedback(
                msg(
                        ItemListFeature.text("已应用自定义头颅外观", "Applied custom skull texture"),
                        ChatFormatting.GREEN));
        return 1;
    }

    private static int setBbmodel(FabricClientCommandSource src, String raw) {
        String s = raw.trim();
        if (s.equalsIgnoreCase("folder") || s.equalsIgnoreCase("dir")) {
            BbmodelManager.openModelsFolder();
            src.sendFeedback(
                    msg(
                            ItemListFeature.text(
                                    "已打开模型目录: config/lus-models/",
                                    "Opened models folder: config/lus-models/"),
                            ChatFormatting.GREEN));
            return 1;
        }
        if (s.equalsIgnoreCase("reload") || s.equalsIgnoreCase("refresh")) {
            BbmodelManager.reload();
            int count = BbmodelManager.listAvailable().size();
            src.sendFeedback(
                    msg(
                            ItemListFeature.text(
                                    "已刷新 .bbmodel 模型库，共 " + count + " 个模型",
                                    "Reloaded .bbmodel library: " + count + " models"),
                            ChatFormatting.GREEN));
            return 1;
        }
        var target = requireTarget(src);
        if (target == null) return 0;
        if (s.equalsIgnoreCase("clear")
                || s.equalsIgnoreCase("reset")
                || s.equalsIgnoreCase("default")) {
            ItemCustomize.updateRule(target, r -> r.bbmodel = "");
            src.sendFeedback(
                    msg(
                            ItemListFeature.text(
                                    "已清除 .bbmodel 武器模型", "Cleared .bbmodel weapon model"),
                            ChatFormatting.YELLOW));
            return 1;
        }
        String safe = ItemCustomizeConfig.sanitizeBbmodelPath(s);
        if (safe.isEmpty()) {
            src.sendFeedback(
                    msg(ItemListFeature.text("无效模型路径", "Invalid model path"), ChatFormatting.RED));
            return 0;
        }
        if (!safe.toLowerCase(Locale.ROOT).endsWith(".bbmodel")) safe = safe + ".bbmodel";
        String finalPath = safe;
        ItemCustomize.updateRule(
                target,
                r -> {
                    r.bbmodel = finalPath;
                    r.customItem = "";
                    r.customSkullTexture = "";
                });
        src.sendFeedback(
                msg(
                        ItemListFeature.text("已绑定 .bbmodel 模型: ", "Bound .bbmodel: ") + finalPath,
                        ChatFormatting.GREEN));
        return 1;
    }

    private static int setBbScale(FabricClientCommandSource src, float scale) {
        var target = requireTarget(src);
        if (target == null) return 0;
        float clamped = Math.clamp(scale, 0.2f, 3.0f);
        ItemCustomize.updateRule(target, r -> r.bbmodelScale = clamped);
        src.sendFeedback(
                msg(
                        ItemListFeature.text("BBModel 缩放已设为: ", "BBModel scale set to: ")
                                + String.format(Locale.ROOT, "%.1fx", clamped),
                        ChatFormatting.GREEN));
        return 1;
    }

    private static int toggleBbGui(FabricClientCommandSource src, Boolean explicit) {
        var target = requireTarget(src);
        if (target == null) return 0;
        final boolean[] next = new boolean[1];
        ItemCustomize.updateRule(
                target,
                r -> {
                    r.bbmodelGui3d = explicit != null ? explicit : !r.bbmodelGui3d;
                    next[0] = r.bbmodelGui3d;
                });
        src.sendFeedback(
                msg(
                        ItemListFeature.text("BBModel GUI 3D 预览: ", "BBModel GUI 3D preview: ")
                                + (next[0] ? "ON" : "OFF"),
                        next[0] ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        return 1;
    }

    private static int setBbAnim(FabricClientCommandSource src, String raw) {
        var target = requireTarget(src);
        if (target == null) return 0;
        String s = raw.trim();
        String saved = s.equalsIgnoreCase("auto") ? "" : s;
        ItemCustomize.updateRule(target, r -> r.bbmodelAnim = saved);
        src.sendFeedback(
                msg(
                        ItemListFeature.text("BBModel 动画已设为: ", "BBModel animation set to: ")
                                + (saved.isEmpty() ? "auto" : saved),
                        ChatFormatting.GREEN));
        return 1;
    }

    private static int setBbAnimSpeed(FabricClientCommandSource src, float speed) {
        var target = requireTarget(src);
        if (target == null) return 0;
        float clamped = Math.clamp(speed, 0.1f, 3.0f);
        ItemCustomize.updateRule(target, r -> r.bbmodelAnimSpeed = clamped);
        src.sendFeedback(
                msg(
                        ItemListFeature.text("BBModel 动画速度: ", "BBModel animation speed: ")
                                + String.format(Locale.ROOT, "%.1fx", clamped),
                        ChatFormatting.GREEN));
        return 1;
    }

    private static int exportHeld(FabricClientCommandSource src) {
        var target = requireTarget(src);
        if (target == null) return 0;
        var rule = ItemCustomize.ruleForTarget(target);
        if (rule == null || rule.isEmpty()) {
            src.sendFeedback(
                    msg(
                            ItemListFeature.text(
                                    "该物品没有可导出的自定义外观", "Held item has no customizations to export"),
                            ChatFormatting.GRAY));
            return 0;
        }
        String code = ItemCustomizeConfig.exportRule(rule);
        Minecraft.getInstance().keyboardHandler.setClipboard(code);
        src.sendFeedback(
                msg(
                        ItemListFeature.text(
                                "已复制分享码到剪贴板 (LUS-IC1:...)",
                                "Copied share code to clipboard (LUS-IC1:...)"),
                        ChatFormatting.GREEN));
        return 1;
    }

    private static int importHeld(FabricClientCommandSource src, String code) {
        var target = requireTarget(src);
        if (target == null) return 0;
        try {
            var imported = ItemCustomizeConfig.importRule(code);
            ItemCustomize.applyRule(target, imported);
            src.sendFeedback(
                    msg(
                            ItemListFeature.text("已导入并应用外观分享码", "Imported and applied share code"),
                            ChatFormatting.GREEN));
            return 1;
        } catch (IllegalArgumentException e) {
            src.sendFeedback(
                    msg(
                            ItemListFeature.text("分享码无效: ", "Invalid share code: ")
                                    + e.getMessage(),
                            ChatFormatting.RED));
            return 0;
        }
    }

    private static int copyUuid(FabricClientCommandSource src) {
        var target = requireTarget(src);
        if (target == null) return 0;
        Minecraft.getInstance().keyboardHandler.setClipboard(target.key());
        src.sendFeedback(
                msg((target.isUuid() ? "UUID: " : "ID: ") + target.key(), ChatFormatting.GREEN));
        return 1;
    }

    private static int sendHelp(FabricClientCommandSource src) {
        boolean zh = dev.sanctuaryorbs.ui.UiText.isZh();
        src.sendFeedback(
                msg(
                        zh ? "Selene 物品外观自定义指令：" : "Selene Item Customize commands:",
                        ChatFormatting.GOLD));
        src.sendFeedback(
                Component.literal(
                        "§e/selenecustomize §7- "
                                + (zh ? "打开可视化自定义器" : "Open visual customizer")));
        src.sendFeedback(
                Component.literal("§e/selenecustomize list | export | import <code> | clear"));
        src.sendFeedback(
                Component.literal(
                        "§e/selenerename set <name> §7- "
                                + (zh
                                        ? "支持 & 颜色、&#RRGGBB、<渐变>、&z 彩虹"
                                        : "Supports & codes, &#RRGGBB, gradients, &z rainbow")));
        src.sendFeedback(
                Component.literal(
                        "§e/selenerename rainbow [on|off] | stars [on|off] |"
                                + " glint <default|on|off>"));
        src.sendFeedback(
                Component.literal(
                        "§e/selenerename color <#RRGGBB|rainbow|clear|preset> | item <id|clear> |"
                                + " skull <val|clear>"));
        src.sendFeedback(
                Component.literal(
                        "§e/selenerename bbmodel <file|clear|reload|folder> | bbscale <0.2-3.0> |"
                                + " bbgui [on|off]"));
        src.sendFeedback(
                Component.literal(
                        "§e/selenerename bbanim <auto|none|clip> | bbanimspeed <0.1-3.0>"));
        return 1;
    }

    private static Component msg(String text, ChatFormatting color) {
        return Component.literal("[Selene] ")
                .withStyle(ChatFormatting.LIGHT_PURPLE)
                .append(Component.literal(text).withStyle(color));
    }
}
