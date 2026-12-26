package dev.sanctuaryorbs.esp;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import dev.sanctuaryorbs.OrbHudClient;

/** Pure entity-type catalog and normalization helpers for Custom ESP mobtype matching. */
public final class EspMobTypes {
    public static final String ANY = "";
    private static final Pattern VALID_ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    public record Option(String id, String zh, String en) {}

    public static final List<Option> COMMON =
            List.of(
                    new Option(ANY, "不限类型", "Any mob type"),
                    new Option("minecraft:zombie", "僵尸", "Zombie"),
                    new Option("minecraft:skeleton", "骷髅", "Skeleton"),
                    new Option("minecraft:wither_skeleton", "凋灵骷髅", "Wither Skeleton"),
                    new Option("minecraft:wolf", "狼", "Wolf"),
                    new Option("minecraft:enderman", "末影人", "Enderman"),
                    new Option("minecraft:blaze", "烈焰人", "Blaze"),
                    new Option("minecraft:spider", "蜘蛛", "Spider"),
                    new Option("minecraft:cave_spider", "洞穴蜘蛛", "Cave Spider"),
                    new Option("minecraft:bat", "蝙蝠", "Bat"),
                    new Option("minecraft:silverfish", "蠹虫", "Silverfish"),
                    new Option("minecraft:slime", "史莱姆", "Slime"),
                    new Option("minecraft:magma_cube", "岩浆怪", "Magma Cube"),
                    new Option("minecraft:iron_golem", "铁傀儡", "Iron Golem"),
                    new Option("minecraft:witch", "女巫", "Witch"),
                    new Option("minecraft:guardian", "守卫者", "Guardian"),
                    new Option("minecraft:elder_guardian", "远古守卫者", "Elder Guardian"),
                    new Option("minecraft:squid", "鱿鱼", "Squid"),
                    new Option("minecraft:glow_squid", "发光鱿鱼", "Glow Squid"),
                    new Option("minecraft:creeper", "苦力怕", "Creeper"),
                    new Option("minecraft:ghast", "恶魂", "Ghast"),
                    new Option("minecraft:piglin", "猪灵", "Piglin"),
                    new Option("minecraft:piglin_brute", "猪灵蛮兵", "Piglin Brute"),
                    new Option("minecraft:zombified_piglin", "僵尸猪灵", "Zombified Piglin"),
                    new Option("minecraft:hoglin", "疣猪兽", "Hoglin"),
                    new Option("minecraft:wither", "凋灵", "Wither"),
                    new Option("minecraft:ender_dragon", "末影龙", "Ender Dragon"),
                    new Option("minecraft:player", "玩家 / NPC", "Player / NPC"),
                    new Option("minecraft:armor_stand", "盔甲架", "Armor Stand"),
                    new Option("minecraft:villager", "村民", "Villager"),
                    new Option("minecraft:cow", "牛", "Cow"),
                    new Option("minecraft:mooshroom", "哞菇", "Mooshroom"),
                    new Option("minecraft:sheep", "羊", "Sheep"),
                    new Option("minecraft:pig", "猪", "Pig"),
                    new Option("minecraft:chicken", "鸡", "Chicken"),
                    new Option("minecraft:rabbit", "兔子", "Rabbit"));

    private EspMobTypes() {}

    public static String normalize(String raw) {
        if (raw == null) return ANY;
        String s = raw.trim().toLowerCase(Locale.ROOT);
        if (s.isEmpty()) return ANY;
        if (s.indexOf(':') < 0) s = "minecraft:" + s;
        return VALID_ID.matcher(s).matches() ? s : ANY;
    }

    public static boolean isValid(String raw) {
        return !normalize(raw).isEmpty();
    }

    public static boolean matches(String configuredType, String subjectMobType) {
        String cfg = normalize(configuredType);
        if (cfg.isEmpty()) return false;
        return cfg.equals(normalize(subjectMobType));
    }

    public static String label(String raw) {
        String id = normalize(raw);
        boolean zh = isZh();
        for (var opt : COMMON) {
            if (opt.id.equals(id)) {
                if (id.isEmpty()) return zh ? opt.zh : opt.en;
                return (zh ? opt.zh : opt.en) + " (" + opt.id + ")";
            }
        }
        return id.isEmpty() ? (zh ? "不限类型" : "Any mob type") : id;
    }

    private static boolean isZh() {
        try {
            var cfg = OrbHudClient.config;
            var mc = net.minecraft.client.Minecraft.getInstance();
            return cfg != null
                    && mc != null
                    && cfg.language.resolve(mc.options.languageCode).equals("zh_cn");
        } catch (Throwable ignored) {
            return false;
        }
    }
}
