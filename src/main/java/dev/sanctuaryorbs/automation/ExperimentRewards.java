package dev.sanctuaryorbs.automation;

import java.util.*;
import java.util.regex.Pattern;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.*;
import dev.sanctuaryorbs.adventure.AdventureFeatures;

/** Identity is independent of rarity and excludes changing click instructions. */
public final class ExperimentRewards {
    private static final Pattern XP =
            Pattern.compile(
                    "(?i)([\\d,.]+)\\s*([kmb]?)\\s*(?:enchanting\\s*)?(?:xp|exp|experience)\\b(?!\\s*bottle)");
    private static final Pattern QUANTITY = Pattern.compile("(?i)^(\\d+)[x×]\\s+|[x×](\\d+)\\s*$");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern BOTTLE_QTY = Pattern.compile("(?i)\\d+x?\\s*|\\s*x\\d+");

    public static List<String> lore(ItemStack stack) {
        return stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines().stream()
                .map(c -> AdventureFeatures.clean(c.getString()))
                .toList();
    }

    public static String name(ItemStack stack) {
        return AdventureFeatures.clean(stack.getHoverName().getString()).strip();
    }

    public static boolean back(ItemStack stack) {
        String n = name(stack).toLowerCase(Locale.ROOT);
        return n.equals("click any button!")
                || n.equals("click any button")
                || n.equals("click a second button!")
                || n.equals("click a second button")
                || instantBack(stack)
                || n.startsWith("click to reveal")
                || n.equals("?");
    }

    public static boolean instantBack(ItemStack stack) {
        return name(stack).equalsIgnoreCase("Next button is instantly rewarded!");
    }

    public static SuperpairsHandler.Turn turn(ItemStack stack) {
        return switch (name(stack).toLowerCase(Locale.ROOT)) {
            case "click any button!", "click any button" -> SuperpairsHandler.Turn.FIRST;
            case "click a second button!", "click a second button" -> SuperpairsHandler.Turn.SECOND;
            case "?" -> SuperpairsHandler.Turn.RESOLVING;
            case "next button is instantly rewarded!" -> SuperpairsHandler.Turn.INSTANT;
            default -> SuperpairsHandler.Turn.UNKNOWN;
        };
    }

    public static boolean glass(ItemStack stack) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM
                .getKey(stack.getItem())
                .getPath()
                .contains("stained_glass");
    }

    public static boolean powerup(ItemStack stack) {
        String n = name(stack).toLowerCase(Locale.ROOT);
        if (n.contains("instant find")
                || n.contains("insta-find")
                || n.contains("powerup")
                || n.matches(".*\\+\\d+\\s*clicks?.*")) return true;
        for (String line : lore(stack)) {
            String l = line.toLowerCase(Locale.ROOT);
            if (l.contains("instant powerup")
                    || l.contains("powerup for next click")
                    || l.contains("found a powerup")
                    || l.matches(".*\\+\\d+\\s*clicks?.*")) return true;
        }
        return false;
    }

    private static final Pattern ENCHANT_LINE =
            Pattern.compile("(?i)^([A-Za-z][A-Za-z '\\-]+?)\\s+([IVXLCDM]+|\\d+)$");
    private static final Set<String> LOWER_WORDS = Set.of("of", "the");
    private static final Set<String> ULTRA_RARE_IDS =
            Set.of(
                    "PESTHUNTING_GUIDE",
                    "CHAIN_END_TIMES",
                    "ENDSTONE_IDOL",
                    "ENSNARED_SNAIL",
                    "FATEFUL_STINGER",
                    "GOLD_BOTTLE_CAP",
                    "GOLDEN_BOUNTY",
                    "OCTOPUS_TENDRIL",
                    "SEVERED_HAND",
                    "SEVERED_PINCER",
                    "TROUBLED_BUBBLE",
                    "VIBRANT_CORAL",
                    "DYE_NADESHIKO");
    private static final Set<String> ULTRA_RARE_NAMES =
            Set.of(
                    "a beginner's guide to pesthunting",
                    "chain of the end times",
                    "end stone idol",
                    "ensnared snail",
                    "fateful stinger",
                    "gold bottle cap",
                    "golden bounty",
                    "octopus tendril",
                    "severed hand",
                    "severed pincer",
                    "troubled bubble",
                    "vibrant coral",
                    "nadeshiko dye");
    private static final Set<String> ULTRA_RARE_BOOKS =
            Set.of(
                    "cleave 6",
                    "cubism 6",
                    "execute 6",
                    "gravity 6",
                    "prosecute 6",
                    "chance 5",
                    "drain 5",
                    "syphon 5",
                    "first strike 5",
                    "life steal 5",
                    "looting 5",
                    "triple-strike 5",
                    "snipe 4");

    private static int parseEnchantLevel(String raw) {
        if (raw == null || raw.isBlank()) return 0;
        String s = raw.trim().toUpperCase(Locale.ROOT);
        if (s.chars().allMatch(Character::isDigit)) {
            try {
                return Integer.parseInt(s);
            } catch (NumberFormatException ignored) {
                return 0;
            }
        }
        return switch (s) {
            case "I" -> 1;
            case "II" -> 2;
            case "III" -> 3;
            case "IV" -> 4;
            case "V" -> 5;
            case "VI" -> 6;
            case "VII" -> 7;
            case "VIII" -> 8;
            case "IX" -> 9;
            case "X" -> 10;
            default -> 0;
        };
    }

    public static boolean isUltraRareItem(
            String itemId,
            String name,
            Map<String, Integer> enchants,
            Collection<String> enchantLines) {
        if (itemId != null && !itemId.isBlank()) {
            String upperId = itemId.trim().toUpperCase(Locale.ROOT);
            if (ULTRA_RARE_IDS.contains(upperId) || upperId.startsWith("DYE_")) return true;
        }
        if (name != null && !name.isBlank()) {
            String lowerName = AdventureFeatures.clean(name).trim().toLowerCase(Locale.ROOT);
            if (ULTRA_RARE_NAMES.contains(lowerName) || lowerName.endsWith(" dye")) return true;
        }
        if (enchants != null) {
            for (var e : enchants.entrySet()) {
                int lv = e.getValue() == null ? 0 : e.getValue();
                if (lv >= 7
                        || ULTRA_RARE_BOOKS.contains(
                                SuperpairsHandler.normalizeRareKey(e.getKey() + " " + lv))) {
                    return true;
                }
            }
        }
        if (enchantLines != null) {
            for (String line : enchantLines) {
                if (line == null) continue;
                String clean = AdventureFeatures.clean(line).strip();
                var m = ENCHANT_LINE.matcher(clean);
                if (m.matches() && parseEnchantLevel(m.group(2)) >= 7) return true;
                if (ULTRA_RARE_BOOKS.contains(SuperpairsHandler.normalizeRareKey(clean))) {
                    return true;
                }
            }
        }
        return false;
    }

    public static String toRoman(int level) {
        return switch (level) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            case 6 -> "VI";
            case 7 -> "VII";
            case 8 -> "VIII";
            case 9 -> "IX";
            case 10 -> "X";
            default -> Integer.toString(level);
        };
    }

    public static String formatEnchantment(String raw) {
        if (raw == null) return "";
        String cleaned =
                WHITESPACE
                        .matcher(AdventureFeatures.clean(raw).replace('_', ' '))
                        .replaceAll(" ")
                        .strip();
        if (cleaned.isEmpty()) return "";
        var m = ENCHANT_LINE.matcher(cleaned);
        String body = cleaned, levelText = "";
        if (m.matches()) {
            body = m.group(1).strip();
            String lv = m.group(2).strip();
            if (lv.chars().allMatch(Character::isDigit)) {
                try {
                    levelText = toRoman(Integer.parseInt(lv));
                } catch (NumberFormatException ignored) {
                    levelText = lv;
                }
            } else {
                levelText = lv.toUpperCase(Locale.ROOT);
            }
        }
        String[] words = body.split(" ");
        var sb = new StringBuilder(cleaned.length());
        for (int i = 0; i < words.length; i++) {
            if (words[i].isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            String lower = words[i].toLowerCase(Locale.ROOT);
            if (i > 0 && LOWER_WORDS.contains(lower)) {
                sb.append(lower);
                continue;
            }
            // Capitalize segments separated by hyphen (e.g., Triple-Strike, Counter-Strike)
            String[] parts = lower.split("-", -1);
            for (int p = 0; p < parts.length; p++) {
                if (p > 0) sb.append('-');
                String part = parts[p];
                if (!part.isEmpty())
                    sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
            }
        }
        if (!levelText.isEmpty()) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(levelText);
        }
        return sb.toString();
    }

    public static SuperpairsHandler.Reward reward(ItemStack stack) {
        if (stack.isEmpty() || glass(stack) || powerup(stack)) return null;
        var lore = lore(stack);
        String name = name(stack), id = AdventureFeatures.itemId(stack);
        var tier = SuperpairsHandler.tier(lore);
        var count = QUANTITY.matcher(name);
        boolean explicitQty = count.find();
        int quantity =
                explicitQty
                        ? Integer.parseInt(count.group(1) != null ? count.group(1) : count.group(2))
                        : stack.getCount();
        boolean bottle =
                Set.of(
                                        "EXP_BOTTLE",
                                        "GRAND_EXP_BOTTLE",
                                        "TITANIC_EXP_BOTTLE",
                                        "COLOSSAL_EXP_BOTTLE")
                                .contains(id)
                        || name.toLowerCase(Locale.ROOT)
                                .matches(
                                        "(?:\\d+x?\\s+)?(?:grand |titanic |colossal"
                                            + " )?(?:experience|exp) bottle(?:s)?(?:\\s+x\\d+)?");
        if (bottle)
            return new SuperpairsHandler.Reward(
                    "bottle:"
                            + (id.isBlank()
                                    ? BOTTLE_QTY
                                            .matcher(name)
                                            .replaceAll("")
                                            .toLowerCase(Locale.ROOT)
                                    : id)
                            + ":"
                            + quantity,
                    name,
                    tier,
                    SuperpairsHandler.RewardKind.BOTTLE,
                    quantity);
        var xp = XP.matcher(name);
        if (xp.find()) {
            double value = Double.parseDouble(xp.group(1).replace(",", ""));
            value *=
                    switch (xp.group(2).toLowerCase(Locale.ROOT)) {
                        case "k" -> 1e3;
                        case "m" -> 1e6;
                        case "b" -> 1e9;
                        default -> 1;
                    };
            String itemKey =
                    net.minecraft.core.registries.BuiltInRegistries.ITEM
                            .getKey(stack.getItem())
                            .toString();
            return new SuperpairsHandler.Reward(
                    "xp:" + itemKey + ":" + (long) value + ":" + quantity,
                    name,
                    tier,
                    SuperpairsHandler.RewardKind.EXPERIENCE,
                    (long) value);
        }
        var tag =
                stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                        .copyTag()
                        .getCompoundOrEmpty("enchantments");
        var enchants = new TreeMap<String, Integer>();
        for (String key : tag.keySet()) enchants.put(key, tag.getIntOr(key, 0));
        var enchantLines = new TreeSet<String>();
        String rawItemId = id;
        String rawName = name;
        if (stack.is(Items.ENCHANTED_BOOK) || name.equalsIgnoreCase("Enchanted Book")) {
            // Superpairs stores enchantment tier in ItemStack count (e.g. count=4 for Drain IV); a
            // matched book is 1 book unless explicitly quantified.
            if (!explicitQty) quantity = 1;
            if (!enchants.isEmpty()) {
                id = "book:" + enchants;
                name =
                        enchants.entrySet().stream()
                                .map(e -> formatEnchantment(e.getKey() + " " + e.getValue()))
                                .collect(java.util.stream.Collectors.joining(", "));
            } else {
                for (String line : lore)
                    if (line.matches("[A-Za-z][A-Za-z '\\-]+ (?:[IVXLCDM]+|\\d+)"))
                        enchantLines.add(line.toLowerCase(Locale.ROOT));
                if (name.matches("[A-Za-z][A-Za-z '\\-]+ (?:[IVXLCDM]+|\\d+)"))
                    enchantLines.add(name.toLowerCase(Locale.ROOT));
                if (enchantLines.isEmpty()) return null;
                id = "book:" + enchantLines;
                name =
                        enchantLines.stream()
                                .map(ExperimentRewards::formatEnchantment)
                                .collect(java.util.stream.Collectors.joining(", "));
            }
        }
        if (isUltraRareItem(rawItemId, rawName, enchants, enchantLines)) {
            tier = SuperpairsHandler.Tier.ULTRA_RARE;
        }
        if (id.isBlank())
            id =
                    "item:"
                            + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(
                                    stack.getItem())
                            + ":"
                            + name.toLowerCase(Locale.ROOT);
        return new SuperpairsHandler.Reward(
                id + ":" + quantity,
                name + (quantity > 1 ? " ×" + quantity : ""),
                tier,
                SuperpairsHandler.RewardKind.ITEM,
                quantity);
    }
}
