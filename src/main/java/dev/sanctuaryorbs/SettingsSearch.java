package dev.sanctuaryorbs;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.Locale;

public final class SettingsSearch {
    public record Entry(String section,String key,EspConfig.Rule rule,String extra) {}
    public static List<Entry> entries(OrbConfig config) {
        var entries=new ArrayList<Entry>();
        entries.add(new Entry("chathistory","chathistory.title",null,"聊天 历史 记录 日期 内容 复制 收藏 导出 日志 Chat History log bookmark export"));
        for(String key:List.of("itemlist.title","itemlist.enabled","itemlist.collapse"))entries.add(new Entry("itemlist",key,null,"物品 百科 导入 折叠 条目 配方 合成 用途 collapse entries Item list import REI recipe usage Crafting Forge NPC Kat"));
        for(String key:List.of("title","enabled","binding","hud_interaction","columns","scale"))entries.add(new Entry("storage","storage."+key,null,"仓库 背包 列数 缩放 Storage Overlay Ender Chest Backpack"));
        for(String key:List.of("title","enabled","binding","lore","ignore_case","color","position"))entries.add(new Entry("search","search."+key,null,"物品 搜索 计算 移动 inventory search calculator && ||"));
        for(String key:List.of("title","enabled","binding","tooltips","hide_creative","grid_snap","open_editor","open_folder","profiles"))entries.add(new Entry("invbuttons","invbuttons."+key,null,"背包按钮 快捷按钮 按钮 编辑器 配置 方案 导出 导入 Inventory Buttons shortcut editor profile"));
// #if CHEAT
        for(String id:List.of("leftclicker","rightclicker")){
            for(String key:List.of("title","enabled","binding"))entries.add(new Entry(id,id+"."+key,null,"连点器 自动点击 持续 按住 AutoClicker"));
            for(String key:List.of("toggle_mode","gui","min_cps","max_cps","whitelist","whitelist.add","whitelist.clear"))entries.add(new Entry(id,"clicker."+key,null,"连点器 自动点击 持续 按住 AutoClicker"+(key.startsWith("whitelist")?" 物品 白名单 主手 添加 删除 清空 UUID SkyBlock ID item whitelist main hand":"")));
        }
        for(String key:List.of("term","term_cps","disable_rend"))entries.add(new Entry("leftclicker","clicker."+key,null,"Terminator Salvation 自动点击"));
        for(String key:List.of("title","enabled","binding","chronomatron","ultrasequencer","superpairs","delay","variety","auto_close","serum","max_xp","superpairs_delay","pair_xp","min_xp","rare_list","foreground","full_auto","tier.chronomatron","tier.ultrasequencer","tier.superpairs","refill_xp","buy_bazaar","grand_bottle_max","menu_delay","max_renewals"))entries.add(new Entry("experiments","experiments."+key,null,"自动附魔桌 自动实验 自动翻牌 配对 极稀有 稀有 经验瓶 附魔经验 经验阈值 最低经验 不配对经验 配对附魔经验 全自动 循环 刷新 难度 自动补经验 bazaar 集市 购买 买瓶子 grand titanic 泰坦 经验瓶 阈值 瓶数 AutoExperiments Superpairs full auto renew refill xp bottle tier 白名单 添加 自定义 whitelist enchanting xp threshold skip xp disable xp pair xp"));
        for(String key:List.of("auto","auto_status","reel_delay","recast_delay","jump","move","rotate","lotus_jump"))entries.add(new Entry("fishing","fishing."+key,null,"自动钓鱼 AutoFish"));
// #endif
        for(String key:List.of("title","enabled","hide_date","hide_server_id","replace_ip","server_ip","replace_title","custom_title"))entries.add(new Entry("scoreboard","scoreboard."+key,null,"计分板 标题 第一行 日期 服务器 IP scoreboard title SKYBLOCK date server id"));
        for(String key:List.of("title","enabled","strength"))entries.add(new Entry("motionblur","motionblur."+key,null,"动态模糊 运动模糊 motion blur strength"));
        entries.add(new Entry("clickgui","notifications.duration.clickgui",null,"通知 时长 全局 notification duration seconds global"));
        entries.add(new Entry("clickgui","notifications.limit",null,"通知 数量 上限 notification maximum limit"));
        for(String key:List.of("title","enabled","binding","status","hotspots","hotspot_color"))entries.add(new Entry("fishing","fishing."+key,null,"钓鱼 热点 Fishing HOTSPOT"));
// #if CHEAT
        for(String key:List.of("title","enabled","binding","tracers","distance","coordinates","repeat_lobby","rescan","send_coords","coords_channel","local_coords"))entries.add(new Entry("hollows","hollows."+key,null,"水晶洞窟 Crystal Hollows"));
        for(var type:HollowsPatterns.Type.values()){
            for(String suffix:List.of("",".enabled",".color",".status",".discovery_override"))entries.add(new Entry("hollows",type.key()+suffix,null,"水晶洞窟 Crystal Hollows "+type.name()+(suffix.equals(".discovery_override")?" 自动发送坐标 聊天框 发送频道 local coordinates channel":"")));
            if(config.hollows.targets.get(type.name()).discoveryOverride)for(String suffix:List.of(".send_coords",".coords_channel",".local_coords"))entries.add(new Entry("hollows",type.key()+suffix,null,"水晶洞窟 Crystal Hollows "+type.name()));
        }

// #endif
        for(String key:List.of("title","enabled","binding","status","tracers","distance","send_coords","coords_channel","local_coords"))entries.add(new Entry("corpses","corpses."+key,null,"矿井 尸体 Mineshaft Frozen Corpse"));
        for(String key:List.of("title","enabled","binding","status","color","distance","alerts","clear","scan"))entries.add(new Entry("hoppity","hoppity."+key,null,"Hoppity Egg 彩蛋 巧克力蛋 复活节 头颅 skull esp"));
// #if CHEAT
        for(String key:List.of("tracers","presets"))entries.add(new Entry("hoppity","hoppity."+key,null,"Hoppity Egg 彩蛋 巧克力蛋 射线 预设 坐标 tracer waypoint"));
// #endif
        for(var type:CorpseIdentity.values()){
            for(String suffix:List.of("",".enabled",".color",".discovery_override"))entries.add(new Entry("corpses",type.key()+suffix,null,"矿井 尸体 Mineshaft Frozen Corpse "+type.name()+(suffix.equals(".discovery_override")?" 自动发送坐标 聊天框 发送频道 local coordinates channel":"")));
            if(config.corpses.types.get(type.name()).discoveryOverride)for(String suffix:List.of(".send_coords",".coords_channel",".local_coords"))entries.add(new Entry("corpses",type.key()+suffix,null,"矿井 尸体 Mineshaft Frozen Corpse "+type.name()));
        }
        for(String key:List.of("hud.opacity","hud.border_width","hud.color.border","hud.border_theme","hud.editor"))entries.add(new Entry("hud",key,null,"资源球 透明度 调整组件位置 移动 HUD opacity position editor"));
        for(String key:List.of("enabled","color","theme","opacity","overall_opacity","size","equipment"))entries.add(new Entry("hud","hud.inventory."+key,null,"背包 盔甲 饰品 宠物 Inventory HUD Armor Pet Equipment"));
        for(String key:List.of("pet_progress","pet_level"))entries.add(new Entry("hud","hud.inventory."+key,null,"宠物 经验 成长 满级 等级 pet experience xp level growth"));
        for(String key:List.of("enabled","color","theme","opacity","size"))entries.add(new Entry("hud","hud.hotbar."+key,null,"快捷栏 物品栏 替代 Hotbar replacement"));
        for(String key:List.of("lus.feature","orbhud.enabled","lus.style","orbhud.numbers","orbhud.animate","orbhud.vanilla","lus.size","orbhud.preview","hud.life_enabled","hud.mana_enabled","hud.overflow","hud.vitality","hud.color.life","hud.color.shield","hud.color.mana","hud.color.overflow","hud.color.vitality","hud.experience","hud.color.experience"))entries.add(new Entry("hud",key,null,""));
        for(String key:List.of("hud.defense","hud.reduction","hud.text.defense","hud.text.reduction","hud.text.life","hud.text.life_max",
            "hud.text.shield","hud.text.mana","hud.text.mana_max","hud.text.overflow","hud.text.vitality","hud.text.vitality_max","hud.text.level"))
            entries.add(new Entry("hud",key,null,key.startsWith("hud.text.")?"字体大小 字号 font size text size":""));
        for(String key:List.of("esp.title","esp.enabled","esp.binding","esp.through_walls","esp.add_rule","esp.send_coords","esp.coords_channel","esp.local_coords"))entries.add(new Entry("esp",key,null,key.equals("esp.binding")?"快捷键 按键 keybind hotkey shortcut":""));
// #if CHEAT
        for(String key:List.of("leap.title","leap.enabled","leap.menu_only","leap.binding","leap.mode","leap.blood","leap.melody","leap.preset"))entries.add(new Entry("leap",key,null,"Spirit Leap InfiniLeap 手动 传送 快捷键 更合法"));
        for(var context:LeapConfig.Context.values())entries.add(new Entry("leap",context.key(),null,config.leap.targets.get(context).name+" "+context.name()));
        for(String key:List.of("title","enabled","dungeon_only","skip_boss"))entries.add(new Entry("closechest","closechest."+key,null,"自动关箱 自动关闭箱子 地牢 秘密 箱子 Secret Auto Close Chest"));

// #endif
        for(String key:List.of("screens.title","screens.protect","screens.cursor","screens.cursor_time","screens.server_button","screens.server_scroll","screens.server_preview"))entries.add(new Entry("screens",key,null,""));
        entries.add(new Entry("clickgui","lus.language",null,"language 中文 English 通用设置 General settings"));
        entries.add(new Entry("clickgui","updates.check",null,"更新 检查 更新推送 新版本 GitHub Release update check version"));
        entries.add(new Entry("clickgui","updates.check_now",null,"立即检查更新 手动更新 check update now github release"));
        for(String key:List.of("clickgui.title","clickgui.binding","clickgui.style","clickgui.accent","clickgui.background","clickgui.panel","clickgui.text","clickgui.opacity","clickgui.rounding","clickgui.reset"))
            entries.add(new Entry("clickgui",key,null,"ClickGUI 下拉 侧栏 dropdown sidebar 颜色 color 样式 style"+(key.equals("clickgui.binding")?" 快捷键 按键 hotkey keybind":"")));
        for(var rule:config.esp.rules) {
            for(String key:List.of("esp.rule_name","esp.rule_enabled","esp.color","esp.width","esp.tracer","esp.edit_conditions","esp.simple","esp.discovery_override"))
                entries.add(new Entry("esp",key,rule,rule.name+(key.equals("esp.discovery_override")?" 自动发送坐标 聊天框 发送频道 local coordinates channel":"")));
            if(rule.discoveryOverride)for(String key:List.of("esp.send_coords","esp.coords_channel","esp.local_coords"))entries.add(new Entry("esp",key,rule,rule.name));
            if(rule.simpleMode){entries.add(new Entry("esp","esp.name_contains",rule,rule.name+" "+rule.nameContains));entries.add(new Entry("esp","esp.max_distance",rule,rule.name+" 距离 范围 distance range"));}
            else conditions(entries,rule,rule.condition,0);
        }
        entries.add(new Entry("greenhouse","greenhouse.title",null,"温室 模拟 突变 投影 预设 greenhouse simulator mutation projection preset"));
        entries.add(new Entry("greenhouse","greenhouse.binding",null,"温室 快捷键 按键 greenhouse keybind hotkey shortcut"));
        entries.removeIf(e->!BuildEdition.feature(e.section())||!BuildEdition.CHEAT&&e.key().equals("esp.through_walls"));
        return entries;
    }
    private static void conditions(List<Entry> entries,EspConfig.Rule rule,EspCondition node,int depth) {
        if(node==null||node.type==null||depth>32)return;
        entries.add(new Entry("esp","esp.edit_conditions",rule,rule.name+" "+node.text+" "+node.type.name()+" "+
            UiStrings.text(UiLanguage.ZH_CN,"zh_cn","esp.type."+node.type.name().toLowerCase(Locale.ROOT))+" "+
            UiStrings.text(UiLanguage.EN_US,"en_us","esp.type."+node.type.name().toLowerCase(Locale.ROOT))));
        if(node.children!=null)for(var child:node.children)conditions(entries,rule,child,depth+1);
    }
    public static List<Entry> find(OrbConfig config,String query) {
        String normalized=query.strip().toLowerCase(Locale.ROOT);
        if(normalized.isEmpty())return List.of();
        String[] terms=normalized.split("\\s+");var result=new ArrayList<Entry>();
        for(var entry:entries(config)) {
            String owner=entry.section.equals("hud")?"lus.feature":entry.section.equals("esp")?"esp.title":entry.section.equals("leap")?"leap.title":entry.section.equals("screens")?"screens.title":entry.section.equals("clickgui")?"clickgui.title":entry.section+".title";
            String haystack=(entry.extra+" "+(entry.section.equals("hud")?"资源球 血条 Resource Orb HUD Better Health Bar ":"")+hudAliases(entry.key)+" "+entry.key+" "+UiStrings.text(UiLanguage.EN_US,"en_us",entry.key)+" "+
                UiStrings.text(UiLanguage.ZH_CN,"zh_cn",entry.key)+" "+UiStrings.text(UiLanguage.EN_US,"en_us",owner)+" "+
                UiStrings.text(UiLanguage.ZH_CN,"zh_cn",owner)).toLowerCase(Locale.ROOT);
            boolean all=true;for(String term:terms)if(!haystack.contains(term)){all=false;break;}
            if(all&&result.stream().noneMatch(e->e.rule==entry.rule&&e.key.equals(entry.key)&&e.section.equals(entry.section)))result.add(entry);
        }
        return result;
    }
    private static String hudAliases(String key){
        if(!key.startsWith("hud."))return "";
        if(key.contains("overflow"))return "溢出魔力 溢出法力 Overflow Mana";
        if(key.contains("mana"))return "魔力 法力 Mana";
        if(key.contains("life"))return "生命 血量 Health Life";
        if(key.contains("shield"))return "护盾 Shield";
        if(key.contains("defense"))return "防御 DEF Defense";
        if(key.contains("reduction"))return "折算减伤 减伤率 Damage Reduction";
        if(key.contains("vitality"))return "Vitality";
        if(key.contains("experience"))return "经验 经验条 等级 等级条 Experience Level";
        if(key.contains("level"))return "等级 Level";
        return "";
    }
}
