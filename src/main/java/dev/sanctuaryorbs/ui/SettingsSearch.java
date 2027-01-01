package dev.sanctuaryorbs.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.Locale;
import dev.sanctuaryorbs.core.BuildEdition;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.esp.EspCondition;
import dev.sanctuaryorbs.esp.EspConfig;
import dev.sanctuaryorbs.mining.CorpseIdentity;
// #if CHEAT
import dev.sanctuaryorbs.dungeon.LeapConfig;
import dev.sanctuaryorbs.mining.HollowsPatterns;

// #endif

public final class SettingsSearch {
    public record Entry(String section, String key, EspConfig.Rule rule, String extra) {}

    public static List<Entry> entries(OrbConfig config) {
        var entries = new ArrayList<Entry>();
        // #if CHEAT
        entries.add(new Entry("clickgui", "hotkeys.title", null,
                "自定义指令 快捷键 命令 按键绑定 commandhotkey command hotkeys keybind macro"));
        // #endif
        entries.add(
                new Entry(
                        "chathistory",
                        "chathistory.title",
                        null,
                        "聊天 历史 记录 日期 内容 复制 收藏 导出 日志 自动星标 稀有掉落 价格阈值 阈值 Chat History log bookmark"
                                + " export rare drop auto favorite min value threshold"));
        for (String key :
                List.of(
                        "nametagtweaks.title",
                        "nametagtweaks.enabled",
                        "nametagtweaks.bg_opacity",
                        "nametagtweaks.bg_color",
                        "nametagtweaks.scale",
                        "nametagtweaks.y_offset",
                        "nametagtweaks.text_shadow"))
            entries.add(
                    new Entry(
                            "nametagtweaks",
                            key,
                            null,
                            "名称标签 铭牌 头顶 名字 背景 透明度 颜色 大小 缩放 偏移 阴影 nametag tweaks"
                                    + " opacity alpha color scale size offset shadow"));
        for (String key :
                List.of(
                        "damagenumber.title",
                        "damagenumber.enabled",
                        "damagenumber.compact",
                        "damagenumber.decimals",
                        "damagenumber.merge",
                        "damagenumber.timeout",
                        "damagenumber.y_offset",
                        "damagenumber.side_offset",
                        "damagenumber.hide_bg",
                        "damagenumber.bg_opacity",
                        "damagenumber.texture",
                        "damagenumber.texture_style",
                        "damagenumber.letter_spacing",
                        "damagenumber.scale",
                        "damagenumber.opacity",
                        "damagenumber.see_through",
                        "damagenumber.punch",
                        "damagenumber.bounce_strength"))
            entries.add(
                    new Entry(
                            "damagenumber",
                            key,
                            null,
                            "伤害 数字 简略 缩写 合并 叠加 跟随 贴图 材质 风格 风格1 风格2 风格3 风格4 风格5 风格6"
                                    + " 间距 字距 取消背景阴影 背景 阴影 透明度 大小 缩放 偏移 透视 穿透 跳动 动画 弹性"
                                    + " better damage number compact merge follow texture sprite"
                                    + " style spacing hide background shadow opacity alpha scale"
                                    + " size offset see through bounce punch"));
        for (String key :
                List.of(
                        "blazedagger.title",
                        "blazedagger.enabled",
                        "blazedagger.mode",
                        "blazedagger.swap_delay",
                        "blazedagger.retry_timeout",
                        "blazedagger.target_range",
                        "blazedagger.fallback_cone",
                        "blazedagger.crimson_isle_only",
                        "blazedagger.predict_last_hit",
                        "blazedagger.predict_delay",
                        "blazedagger.predict_rollback",
                        "blazedagger.pre_attune_downtime",
                        "blazedagger.post_kill_reset",
                        "blazedagger.show_hud",
                        "blazedagger.hud_offset_y"))
            entries.add(
                    new Entry(
                            "blazedagger",
                            key,
                            null,
                            "烈焰 恶魔 匕首 切刀 切属性 自动 半手动 右键 护盾 预判 预切 提前 最后一刀 分身 重组 复位 开局 击杀"
                                    + " HUD 提示 blaze slayer dagger attunement hellion ashen auric"
                                    + " spirit crystal auto semi manual predict pre attune split"
                                    + " reform reset hud"));
        for (String key :
                List.of(
                        "itemlist.title",
                        "itemlist.enabled",
                        "itemlist.status",
                        "itemlist.refresh",
                        "itemlist.tab_open",
                        "itemlist.keep_open",
                        "itemlist.open_when_searching",
                        "itemlist.auto_turnoff_search",
                        "itemlist.round_slots",
                        "itemlist.grid_columns",
                        "itemlist.grid_rows",
                        "itemlist.pane_width",
                        "itemlist.pane_padding",
                        "itemlist.item_spacing",
                        "itemlist.bg_opacity",
                        "itemlist.slot_opacity",
                        "itemlist.bg_color",
                        "itemlist.slot_color",
                        "itemlist.fav_color",
                        "itemlist.collapse",
                        "itemlist.official_textures",
                        "itemlist.show_vanilla",
                        "itemlist.always_monsters",
                        "itemlist.right_click_wiki",
                        "itemlist.fetch_prices",
                        "itemlist.tooltip_prices",
                        "itemlist.compact_prices",
                        "itemlist.tooltip_hints",
                        "itemlist.shift_price_trend",
                        "itemlist.supercraft_calc",
                        "itemlist.shard_crocodile",
                        "itemlist.shard_buy_order",
                        "itemlist.key.recipe",
                        "itemlist.key.usage",
                        "itemlist.key.favourite",
                        "itemlist.key.prev_recipe",
                        "itemlist.key.next_recipe",
                        "itemlist.key.toggle",
                        "itemlist.key.close",
                        "itemlist.key.ah_bz",
                        "itemlist.key.give"))
            entries.add(
                    new Entry(
                            "itemlist",
                            key,
                            null,
                            "物品 百科 面板 行数 列数 每行 每列 间距 间隔 透明度 背景 槽位 收藏 折叠 变体 配方 合成 用途 价格 行情 精简 集市 拍卖"
                                + " 排序 筛选 官方 材质包 贴图 Wiki 右键 侧栏 精华 掉落 交易 NEU Item list panel rows"
                                + " columns spacing gap padding opacity alpha background slot"
                                + " favourite collapse recipe usage Crafting Forge NPC Kat Trade"
                                + " Mob Loot Essence Bazaar Lowest BIN price compact sort filter"
                                + " official textures PackDisabler wiki info pane supercraft 超级合成"
                                + " 全部制作 缺料 shard 碎片 融合 鳄鱼 crocodile reptile 买单 即买 buy order"
                                + " instant 价格趋势 走势 折线图 历史 图表 coflnet skysoft shift price trend history"
                                + " chart graph"));
        for (String key :
                List.of(
                        "title",
                        "enabled",
                        "binding",
                        "hud_interaction",
                        "columns",
                        "scale",
                        "show_value",
                        "highlight_valuable",
                        "value_threshold"))
            entries.add(
                    new Entry(
                            "storage",
                            "storage." + key,
                            null,
                            "仓库 背包 列数 缩放 估值 价值 高亮 阈值 Storage Overlay Ender Chest Backpack value"
                                    + " summary highlight threshold"));
        for (String key :
                List.of("title", "enabled", "binding", "lore", "ignore_case", "color", "position"))
            entries.add(
                    new Entry(
                            "search",
                            "search." + key,
                            null,
                            "物品 搜索 计算 移动 inventory search calculator && ||"));
        for (String key :
                List.of(
                        "title",
                        "enabled",
                        "binding",
                        "tooltips",
                        "hide_creative",
                        "grid_snap",
                        "hover_expand",
                        "close_on_click",
                        "export_code",
                        "import_code",
                        "open_editor",
                        "open_folder",
                        "profiles"))
            entries.add(
                    new Entry(
                            "invbuttons",
                            "invbuttons." + key,
                            null,
                            "背包按钮 快捷按钮 按钮 文件夹 悬停 展开 分享码 编辑器 配置 方案 导出 导入 Inventory Buttons folder"
                                    + " hover expand share code shortcut editor profile"));
        // #if CHEAT
        for (String id : List.of("leftclicker", "rightclicker")) {
            for (String key : List.of("title", "enabled", "binding"))
                entries.add(new Entry(id, id + "." + key, null, "连点器 自动点击 持续 按住 AutoClicker"));
            for (String key :
                    List.of(
                            "toggle_mode",
                            "gui",
                            "min_cps",
                            "max_cps",
                            "whitelist",
                            "whitelist.add",
                            "whitelist.clear"))
                entries.add(
                        new Entry(
                                id,
                                "clicker." + key,
                                null,
                                "连点器 自动点击 持续 按住 AutoClicker"
                                        + (key.startsWith("whitelist")
                                                ? " 物品 白名单 主手 添加 删除 清空 UUID SkyBlock ID item"
                                                        + " whitelist main hand"
                                                : "")));
        }
        for (String key : List.of("term", "term_cps", "disable_rend"))
            entries.add(
                    new Entry("leftclicker", "clicker." + key, null, "Terminator Salvation 自动点击"));
        for (String key :
                List.of(
                        "title",
                        "enabled",
                        "binding",
                        "chronomatron",
                        "ultrasequencer",
                        "superpairs",
                        "delay",
                        "variety",
                        "auto_close",
                        "serum",
                        "max_xp",
                        "superpairs_delay",
                        "hunt_ultra",
                        "explore_first",
                        "harvest_clicks",
                        "instant_mode",
                        "pair_titanic",
                        "pair_grand",
                        "pair_normal_bottle",
                        "alert_ultra",
                        "pause_ultra",
                        "pair_xp",
                        "min_xp",
                        "rare_list",
                        "foreground",
                        "full_auto",
                        "tier.chronomatron",
                        "tier.ultrasequencer",
                        "tier.superpairs",
                        "refill_xp",
                        "buy_bazaar",
                        "grand_bottle_max",
                        "menu_delay",
                        "max_renewals",
                        "allow_background"))
            entries.add(
                    new Entry(
                            "experiments",
                            "experiments." + key,
                            null,
                            "自动附魔桌 自动实验 自动翻牌 配对 极稀有 稀有 经验瓶 附魔经验 经验阈值 最低经验 不配对经验 配对附魔经验 全自动 循环 刷新 难度"
                                + " 自动补经验 bazaar 集市 购买 买瓶子 grand titanic 泰坦 经验瓶 阈值 瓶数 T7 ultra rare"
                                + " powerup instant find 探索 收割 提醒 暂停 后台 AutoExperiments Superpairs"
                                + " full auto renew refill xp bottle tier 白名单 添加 自定义 whitelist"
                                + " enchanting xp threshold skip xp disable xp pair xp background"));
        for (String key :
                List.of(
                        "auto",
                        "auto_status",
                        "allow_background",
                        "reel_delay",
                        "reel_random_delay",
                        "recast_delay",
                        "plan",
                        "jump",
                        "move",
                        "rotate",
                        "lotus_jump"))
            entries.add(
                    new Entry(
                            "fishing",
                            "fishing." + key,
                            null,
                            "自动钓鱼 后台 聊天栏 小窗 随机延迟 AutoFish background chat random delay"));
        entries.add(new Entry("fishing", "fishing.plan.edit", null,
                "自动钓鱼 收杆 收竿 动作 甩鞭 延迟 AutoFish Soul Whip Flaming Flay after reel"));
        for (String key : List.of("title", "enabled", "bg_opacity", "bar_color", "edit"))
            entries.add(
                    new Entry(
                            "pickaxeability",
                            "pickaxeability." + key,
                            null,
                            "山心 技能 进度条 冷却 透明度 背景 颜色 挖矿 镐子 pickaxe ability progress bar cooldown"
                                    + " opacity background color ready hotm"));
        for (String key :
                List.of(
                        "title",
                        "enabled",
                        "glacite_only",
                        "msb_dynamic",
                        "radius",
                        "style",
                        "fill_alpha",
                        "exposed_only",
                        "depth_check",
                        "umber_enabled",
                        "red_sandstone_color",
                        "brown_terracotta_color",
                        "light_outside_msb",
                        "light_during_msb",
                        "light_terracotta_color",
                        "tungsten_enabled",
                        "tungsten_cobble_msb",
                        "clay_color",
                        "cobblestone_color"))
            entries.add(
                    new Entry(
                            "glacitevein",
                            "glacitevein." + key,
                            null,
                            "冰川 矿脉 高亮 棕土 钨 红砂岩 棕陶瓦 浅陶瓦 粘土 圆石 原石 挖掘速度提升 glacite vein highlight"
                                    + " umber tungsten red sandstone brown terracotta light clay"
                                    + " cobblestone msb mineshaft"));
        // #endif
        for (String key :
                List.of(
                        "title",
                        "enabled",
                        "hide_date",
                        "hide_server_id",
                        "replace_ip",
                        "server_ip",
                        "replace_title",
                        "custom_title"))
            entries.add(
                    new Entry(
                            "scoreboard",
                            "scoreboard." + key,
                            null,
                            "计分板 标题 第一行 日期 服务器 IP scoreboard title SKYBLOCK date server id"));
        for (String key : List.of("title", "enabled", "strength"))
            entries.add(
                    new Entry(
                            "motionblur",
                            "motionblur." + key,
                            null,
                            "动态模糊 运动模糊 motion blur strength"));
        for (String key : List.of("title", "enabled", "open", "manage"))
            entries.add(
                    new Entry(
                            "itemcustomize",
                            "itemcustomize." + key,
                            null,
                            "物品外观 自定义 改名 染色 皮革 光效 附魔 模型 头颅 彩虹 渐变 分享码 bbmodel Blockbench 3D 武器"
                                + " selenerename selenecustomize selene item customize rename dye"
                                + " leather glint"
                                + " model skull rainbow gradient share code weapon"));
        entries.add(
                new Entry(
                        "clickgui",
                        "notifications.duration.clickgui",
                        null,
                        "通知 时长 全局 notification duration seconds global"));
        entries.add(
                new Entry(
                        "clickgui",
                        "notifications.limit",
                        null,
                        "通知 数量 上限 notification maximum limit"));
        for (String key :
                List.of("title", "enabled", "binding", "status", "hotspots", "hotspot_color"))
            entries.add(new Entry("fishing", "fishing." + key, null, "钓鱼 热点 Fishing HOTSPOT"));
        // #if CHEAT
        for (String key :
                List.of(
                        "title",
                        "enabled",
                        "binding",
                        "tracers",
                        "distance",
                        "coordinates",
                        "repeat_lobby",
                        "summary_hud",
                        "summary_edit",
                        "share",
                        "rescan",
                        "send_coords",
                        "coords_channel",
                        "local_coords"))
            entries.add(
                    new Entry(
                            "hollows",
                            "hollows." + key,
                            null,
                            "水晶洞窟 汇总 分享 Crystal Hollows summary share hud"));
        for (var type : HollowsPatterns.Type.values()) {
            for (String suffix :
                    List.of("", ".enabled", ".color", ".status", ".discovery_override"))
                entries.add(
                        new Entry(
                                "hollows",
                                type.key() + suffix,
                                null,
                                "水晶洞窟 Crystal Hollows "
                                        + type.name()
                                        + (suffix.equals(".discovery_override")
                                                ? " 自动发送坐标 聊天框 发送频道 local coordinates channel"
                                                : "")));
            if (config.hollows.targets.get(type.name()).discoveryOverride)
                for (String suffix : List.of(".send_coords", ".coords_channel", ".local_coords"))
                    entries.add(
                            new Entry(
                                    "hollows",
                                    type.key() + suffix,
                                    null,
                                    "水晶洞窟 Crystal Hollows " + type.name()));
        }

        // #endif
        for (String key :
                List.of(
                        "title",
                        "enabled",
                        "binding",
                        "status",
                        "tracers",
                        "distance",
                        "send_coords",
                        "coords_channel",
                        "local_coords"))
            entries.add(
                    new Entry("corpses", "corpses." + key, null, "矿井 尸体 Mineshaft Frozen Corpse"));
        // #if CHEAT
        for (String key : List.of("route_line", "route_color"))
            entries.add(
                    new Entry(
                            "corpses",
                            "corpses." + key,
                            null,
                            "矿井 尸体 最短 巡航 路线 连线 Mineshaft route path"));
        // #endif
        for (String key :
                List.of(
                        "title",
                        "enabled",
                        "binding",
                        "status",
                        "color",
                        "distance",
                        "alerts",
                        "clear",
                        "scan"))
            entries.add(
                    new Entry(
                            "hoppity",
                            "hoppity." + key,
                            null,
                            "Hoppity Egg 彩蛋 巧克力蛋 复活节 头颅 skull esp"));
        // #if CHEAT
        for (String key : List.of("tracers", "presets"))
            entries.add(
                    new Entry(
                            "hoppity",
                            "hoppity." + key,
                            null,
                            "Hoppity Egg 彩蛋 巧克力蛋 射线 预设 坐标 tracer waypoint"));
        // #endif
        for (String key :
                List.of(
                        "title",
                        "enabled",
                        "binding",
                        "status",
                        "hide_summons",
                        "instant_tp_lock",
                        "glide_prediction",
                        "reveal_invisible_boss",
                        "hitbox_enabled",
                        "ground_ring_enabled",
                        "ring_radius",
                        "box_line_width",
                        "boss_color",
                        "possessed_color",
                        "tracer_enabled",
                        "tracer_offscreen_only",
                        "tracer_min_angle",
                        "tracer_line_width",
                        "offscreen_enabled",
                        "offscreen_margin",
                        "offscreen_arrow_size",
                        "marker_enabled",
                        "marker_own_only",
                        "marker_scale",
                        "marker_height",
                        "marker_bob",
                        "marker_color",
                        "radar_enabled",
                        "radar_edit",
                        "radar_reset_pos",
                        "radar_radius",
                        "radar_scale",
                        "radar_arc_width",
                        "radar_triangle_size",
                        "radar_head_size",
                        "radar_near_distance",
                        "radar_mid_distance",
                        "radar_far_distance",
                        "radar_near_color",
                        "radar_mid_color",
                        "radar_far_color"))
            entries.add(
                    new Entry(
                            "wolfslayer",
                            "wolfslayer." + key,
                            null,
                            "狼 猎手 狼猎手 狼slayer Sven Packmaster Soul T5 召唤物 附身 瞬移 传送 零延迟 轨迹 显形 隐身 落点"
                                + " 预测 滑行 碰撞箱 高亮盒 光环 射线 tracer 离屏 指示器 距离 高低差 标记 箭头 雷达 wolf slayer"
                                + " radar summon boss box ring offscreen arrow teleport reveal"
                                + " glide predict"));
        for (var type : CorpseIdentity.values()) {
            for (String suffix : List.of("", ".enabled", ".color", ".discovery_override"))
                entries.add(
                        new Entry(
                                "corpses",
                                type.key() + suffix,
                                null,
                                "矿井 尸体 Mineshaft Frozen Corpse "
                                        + type.name()
                                        + (suffix.equals(".discovery_override")
                                                ? " 自动发送坐标 聊天框 发送频道 local coordinates channel"
                                                : "")));
            if (config.corpses.types.get(type.name()).discoveryOverride)
                for (String suffix : List.of(".send_coords", ".coords_channel", ".local_coords"))
                    entries.add(
                            new Entry(
                                    "corpses",
                                    type.key() + suffix,
                                    null,
                                    "矿井 尸体 Mineshaft Frozen Corpse " + type.name()));
        }
        for (String key :
                List.of(
                        "hud.opacity",
                        "hud.border_width",
                        "hud.color.border",
                        "hud.border_theme",
                        "hud.editor"))
            entries.add(
                    new Entry("hud", key, null, "资源球 透明度 调整组件位置 移动 HUD opacity position editor"));
        for (String key :
                List.of(
                        "enabled",
                        "color",
                        "theme",
                        "opacity",
                        "overall_opacity",
                        "size",
                        "equipment"))
            entries.add(
                    new Entry(
                            "hud",
                            "hud.inventory." + key,
                            null,
                            "背包 盔甲 饰品 宠物 Inventory HUD Armor Pet Equipment"));
        // #if CHEAT
        for (String key : List.of("pet_alert", "pet_sound"))
            entries.add(new Entry("hud", "hud.inventory." + key, null,
                    "宠物 满级 升级 提醒 音效 声音 提示音 pet max level title alert sound feesh"));
        // #endif
        for (String key : List.of("pet_progress", "pet_level"))
            entries.add(
                    new Entry(
                            "hud",
                            "hud.inventory." + key,
                            null,
                            "宠物 经验 成长 满级 等级 pet experience xp level growth"));
        for (String key : List.of("enabled", "color", "theme", "opacity", "size"))
            entries.add(
                    new Entry("hud", "hud.hotbar." + key, null, "快捷栏 物品栏 替代 Hotbar replacement"));
        for (String key :
                List.of(
                        "lus.feature",
                        "orbhud.enabled",
                        "num.mode",
                        "num.edit",
                        "lus.style",
                        "orbhud.numbers",
                        "orbhud.animate",
                        "orbhud.vanilla",
                        "orbhud.hide_actionbar",
                        "lus.size",
                        "orbhud.preview",
                        "hud.life_enabled",
                        "hud.mana_enabled",
                        "hud.overflow",
                        "hud.vitality",
                        "hud.color.life",
                        "hud.color.shield",
                        "hud.color.mana",
                        "hud.color.overflow",
                        "hud.color.vitality",
                        "hud.experience",
                        "hud.color.experience"))
            entries.add(
                    new Entry(
                            "hud",
                            key,
                            null,
                            key.equals("orbhud.hide_actionbar") ? "隐藏状态栏 隐藏动作栏 actionbar" : ""));
        for (String key :
                List.of(
                        "hud.defense",
                        "hud.reduction",
                        "hud.text.defense",
                        "hud.text.reduction",
                        "hud.text.life",
                        "hud.text.life_max",
                        "hud.text.shield",
                        "hud.text.mana",
                        "hud.text.mana_max",
                        "hud.text.overflow",
                        "hud.text.vitality",
                        "hud.text.vitality_max",
                        "hud.text.level"))
            entries.add(
                    new Entry(
                            "hud",
                            key,
                            null,
                            key.startsWith("hud.text.") ? "字体大小 字号 font size text size" : ""));
        for (String key :
                List.of(
                        "title",
                        "enabled",
                        "through_walls",
                        "uncaught_only",
                        "tracers",
                        "max_distance",
                        "line_width",
                        "reset_caught",
                        "show_hidden",
                        "hidden_color",
                        "show_sparkling",
                        "sparkling_color",
                        "show_legendary",
                        "legendary_color",
                        "show_epic",
                        "epic_color",
                        "show_rare",
                        "rare_color",
                        "show_uncommon",
                        "uncommon_color",
                        "show_common",
                        "common_color"))
            entries.add(
                    new Entry(
                            "safari",
                            "safari." + key,
                            null,
                            "safari critter 小生物 隐藏 穿墙 未抓 唯一 分级 闪光 传说 史诗 稀有 罕见 普通 rockmite"
                                    + " hideonfloor hideonwall duplico bloodbat hideyho sparkling"
                                    + " legendary epic rare uncommon common uncaught unique"
                                    + " hidden through walls"));
        for (String key :
                List.of(
                        "esp.title",
                        "esp.enabled",
                        "esp.binding",
                        "esp.through_walls",
                        "esp.add_rule",
                        "esp.export_all",
                        "esp.import_rules",
                        "esp.presets",
                        "esp.send_coords",
                        "esp.coords_channel",
                        "esp.local_coords"))
            entries.add(
                    new Entry(
                            "esp",
                            key,
                            null,
                            key.equals("esp.binding")
                                    ? "快捷键 按键 keybind hotkey shortcut"
                                    : "模板 预设 分享码 导入 导出 分组 mobtype preset share group"));
        // #if CHEAT
        for (String key :
                List.of(
                        "leap.title",
                        "leap.enabled",
                        "leap.menu_only",
                        "leap.binding",
                        "leap.mode",
                        "leap.blood",
                        "leap.melody",
                        "leap.preset"))
            entries.add(new Entry("leap", key, null, "Spirit Leap InfiniLeap 手动 传送 快捷键 更合法"));
        for (var context : LeapConfig.Context.values())
            entries.add(
                    new Entry(
                            "leap",
                            context.key(),
                            null,
                            config.leap.targets.get(context).name + " " + context.name()));
        for (String key :
                List.of(
                        "title",
                        "enabled",
                        "dungeon_only",
                        "skip_boss",
                        "rare_alert",
                        "rare_threshold"))
            entries.add(
                    new Entry(
                            "closechest",
                            "closechest." + key,
                            null,
                            "自动关箱 自动关闭箱子 地牢 秘密 箱子 稀有 提示 音效 Title Secret Auto Close Chest rare"
                                    + " alert"));

        // #endif
        for (String key :
                List.of(
                        "screens.title",
                        "screens.protect",
                        "screens.cursor",
                        "screens.cursor_time",
                        "screens.server_button",
                        "screens.server_scroll",
                        "screens.server_preview")) entries.add(new Entry("screens", key, null, ""));
        for (String key :
                List.of(
                        "title",
                        "enabled",
                        "default_mode",
                        "remember_text",
                        "remember_mode",
                        "clear_history"))
            entries.add(
                    new Entry(
                            "betterinput",
                            "betterinput." + key,
                            null,
                            "更好的输入 拍卖 集市 搜索 数量 价格 压价 历史记录 银行 存钱 取钱 keep 1b 全场景 木牌 Better Input"
                                + " Auction Price Input Bazaar Sign Search Amount Price Undercut"
                                + " History Bank Deposit Withdraw"));
        entries.add(
                new Entry(
                        "clickgui",
                        "lus.language",
                        null,
                        "language 中文 English 通用设置 General settings"));
        entries.add(
                new Entry(
                        "clickgui",
                        "updates.check",
                        null,
                        "更新 检查 更新推送 新版本 GitHub Release update check version"));
        entries.add(
                new Entry(
                        "clickgui",
                        "updates.check_now",
                        null,
                        "立即检查更新 手动更新 check update now github release"));
        entries.add(
                new Entry(
                        "clickgui",
                        "telemetry.enabled",
                        null,
                        "在线 统计 心跳 玩家ID 遥测 online stats telemetry heartbeat presence"));
        entries.add(
                new Entry(
                        "clickgui",
                        "share.config.export",
                        null,
                        "分享码 导出 配置快照 share code export config snapshot"));
        entries.add(
                new Entry(
                        "clickgui",
                        "share.config.import",
                        null,
                        "分享码 导入 配置快照 share code import config snapshot"));
        for (String key :
                List.of(
                        "clickgui.title",
                        "clickgui.binding",
                        "clickgui.style",
                        "clickgui.accent",
                        "clickgui.background",
                        "clickgui.panel",
                        "clickgui.text",
                        "clickgui.opacity",
                        "clickgui.rounding",
                        "clickgui.reset"))
            entries.add(
                    new Entry(
                            "clickgui",
                            key,
                            null,
                            "ClickGUI 下拉 侧栏 dropdown sidebar 颜色 color 样式 style"
                                    + (key.equals("clickgui.binding")
                                            ? " 快捷键 按键 hotkey keybind"
                                            : "")));
        for (var rule : config.esp.rules) {
            for (String key :
                    List.of(
                            "esp.rule_name",
                            "esp.rule_group",
                            "esp.rule_enabled",
                            "esp.color",
                            "esp.width",
                            "esp.tracer",
                            "esp.rule_through_walls",
                            "esp.edit_conditions",
                            "esp.simple",
                            "esp.discovery_override"))
                entries.add(
                        new Entry(
                                "esp",
                                key,
                                rule,
                                rule.name
                                        + (key.equals("esp.rule_group")
                                                ? " " + rule.group + " 分组 group"
                                                : "")
                                        + (key.equals("esp.rule_through_walls")
                                                ? " 穿墙 x-ray xray depth through walls"
                                                : "")
                                        + (key.equals("esp.discovery_override")
                                                ? " 自动发送坐标 聊天框 发送频道 local coordinates channel"
                                                : "")));
            if (rule.discoveryOverride)
                for (String key :
                        List.of("esp.send_coords", "esp.coords_channel", "esp.local_coords"))
                    entries.add(new Entry("esp", key, rule, rule.name));
            if (rule.simpleMode) {
                entries.add(
                        new Entry(
                                "esp",
                                "esp.name_contains",
                                rule,
                                rule.name + " " + rule.nameContains));
                entries.add(
                        new Entry(
                                "esp",
                                "esp.skyblock_mob_type",
                                rule,
                                rule.name
                                        + " "
                                        + rule.skyblockMobType
                                        + " mobtype skyblock 生物类型 undead skeletal arthropod"
                                        + " ender"));
                entries.add(
                        new Entry(
                                "esp",
                                "esp.max_distance",
                                rule,
                                rule.name + " 距离 范围 distance range"));
            } else conditions(entries, rule, rule.condition, 0);
        }
        entries.add(
                new Entry(
                        "blueprint",
                        "blueprint.title",
                        null,
                        "建筑 蓝图 投影 原理图 预览 分层 旋转 schematic litematic litematica blueprint"
                                + " projection"));
        entries.add(
                new Entry(
                        "greenhouse",
                        "greenhouse.title",
                        null,
                        "温室 模拟 突变 投影 预设 greenhouse simulator mutation projection preset"));
        entries.add(
                new Entry(
                        "greenhouse",
                        "greenhouse.binding",
                        null,
                        "温室 快捷键 按键 greenhouse keybind hotkey shortcut"));
        entries.removeIf(e ->
                !BuildEdition.feature(e.section())
                        || !BuildEdition.CHEAT
                                && (e.key().equals("esp.through_walls")
                                        || e.key().equals("esp.rule_through_walls")
                                        || e.key().equals("safari.through_walls")));
        return entries;
    }

    private static void conditions(
            List<Entry> entries, EspConfig.Rule rule, EspCondition node, int depth) {
        if (node == null || node.type == null || depth > 32) return;
        entries.add(
                new Entry(
                        "esp",
                        "esp.edit_conditions",
                        rule,
                        rule.name
                                + " "
                                + node.text
                                + " "
                                + node.type.name()
                                + " "
                                + UiStrings.text(
                                        UiLanguage.ZH_CN,
                                        "zh_cn",
                                        "esp.type." + node.type.name().toLowerCase(Locale.ROOT))
                                + " "
                                + UiStrings.text(
                                        UiLanguage.EN_US,
                                        "en_us",
                                        "esp.type." + node.type.name().toLowerCase(Locale.ROOT))));
        if (node.children != null)
            for (var child : node.children) conditions(entries, rule, child, depth + 1);
    }

    public static List<Entry> find(OrbConfig config, String query) {
        String normalized = query.strip().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty()) return List.of();
        String[] terms = normalized.split("\\s+");
        var result = new ArrayList<Entry>();
        for (var entry : entries(config)) {
            String owner =
                    entry.section.equals("hud")
                            ? "lus.feature"
                            : entry.section.equals("esp")
                                    ? "esp.title"
                                    : entry.section.equals("leap")
                                            ? "leap.title"
                                            : entry.section.equals("screens")
                                                    ? "screens.title"
                                                    : entry.section.equals("clickgui")
                                                            ? "clickgui.title"
                                                            : entry.section + ".title";
            String haystack =
                    (entry.extra
                                    + " "
                                    + (entry.section.equals("hud")
                                            ? "更好的快捷栏 Better Hotbar 快捷栏 资源球 血条 Resource Orb HUD"
                                                    + " Better Health Bar "
                                            : "")
                                    + hudAliases(entry.key)
                                    + " "
                                    + entry.key
                                    + " "
                                    + UiStrings.text(UiLanguage.EN_US, "en_us", entry.key)
                                    + " "
                                    + UiStrings.text(UiLanguage.ZH_CN, "zh_cn", entry.key)
                                    + " "
                                    + UiStrings.text(UiLanguage.EN_US, "en_us", owner)
                                    + " "
                                    + UiStrings.text(UiLanguage.ZH_CN, "zh_cn", owner))
                            .toLowerCase(Locale.ROOT);
            boolean all = true;
            for (String term : terms)
                if (!haystack.contains(term)) {
                    all = false;
                    break;
                }
            if (all
                    && result.stream()
                            .noneMatch(e ->
                                    e.rule == entry.rule
                                            && e.key.equals(entry.key)
                                            && e.section.equals(entry.section))) result.add(entry);
        }
        return result;
    }

    private static String hudAliases(String key) {
        if (!key.startsWith("hud.")) return "";
        if (key.contains("overflow")) return "溢出魔力 溢出法力 Overflow Mana";
        if (key.contains("mana")) return "魔力 法力 Mana";
        if (key.contains("life")) return "生命 血量 Health Life";
        if (key.contains("shield")) return "护盾 Shield";
        if (key.contains("defense")) return "防御 DEF Defense";
        if (key.contains("reduction")) return "折算减伤 减伤率 Damage Reduction";
        if (key.contains("vitality")) return "Vitality";
        if (key.contains("experience")) return "经验 经验条 等级 等级条 Experience Level";
        if (key.contains("level")) return "等级 Level";
        return "";
    }
}
