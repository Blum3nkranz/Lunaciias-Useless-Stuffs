package dev.sanctuaryorbs.invbuttons;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Pure geometry, grid snapping, legacy alias normalization, and clipboard import/export logic. */
public final class InvButtonLayout {
    public record Pos(int x, int y) {}

    public static final int STANDARD_INV_WIDTH = 176;
    public static final int STANDARD_INV_HEIGHT = 166;
    public static final int BUTTON_SIZE = 18;
    public static final int OUTER_PADDING = 2;
    public static final int OUTER_GRID_SIZE = 20;
    public static final int TOP_BOTTOM_START_X = 8;
    public static final int BACKGROUND_COUNT = 5;

    public static final List<Pos> INVENTORY_FIXED_SLOTS = List.of(
        new Pos(25, 8), new Pos(57, 8), new Pos(25, 60), new Pos(57, 60),
        new Pos(97, 17), new Pos(115, 17), new Pos(97, 35), new Pos(115, 35),
        new Pos(153, 27), new Pos(98, 61), new Pos(116, 61), new Pos(134, 61), new Pos(152, 61)
    );

    private static final Map<String, String> LEGACY_ITEM_ALIASES = Map.ofEntries(
        Map.entry("gold_barding", "minecraft:golden_horse_armor"),
        Map.entry("iron_barding", "minecraft:iron_horse_armor"),
        Map.entry("diamond_barding", "minecraft:diamond_horse_armor"),
        Map.entry("wood_button", "minecraft:oak_button"),
        Map.entry("wood_door", "minecraft:oak_door"),
        Map.entry("sign", "minecraft:oak_sign"),
        Map.entry("sign_item", "minecraft:oak_sign"),
        Map.entry("skull", "minecraft:player_head"),
        Map.entry("skull_item", "minecraft:player_head"),
        Map.entry("redstone_torch_on", "minecraft:redstone_torch"),
        Map.entry("redstone_torch_off", "minecraft:redstone_torch"),
        Map.entry("sulphur", "minecraft:gunpowder"),
        Map.entry("sugar_cane", "minecraft:sugar_cane"),
        Map.entry("pork", "minecraft:porkchop"),
        Map.entry("grilled_pork", "minecraft:cooked_porkchop"),
        Map.entry("empty_map", "minecraft:map"),
        Map.entry("map", "minecraft:filled_map"),
        Map.entry("raw_fish", "minecraft:cod"),
        Map.entry("cooked_fish", "minecraft:cooked_cod"),
        Map.entry("clownfish", "minecraft:tropical_fish"),
        Map.entry("speckled_melon", "minecraft:glistering_melon_slice"),
        Map.entry("carrot_item", "minecraft:carrot"),
        Map.entry("potato_item", "minecraft:potato"),
        Map.entry("fireball", "minecraft:fire_charge"),
        Map.entry("exp_bottle", "minecraft:experience_bottle"),
        Map.entry("netherbrick", "minecraft:nether_brick"),
        Map.entry("mycel", "minecraft:mycelium"),
        Map.entry("water_lily", "minecraft:lily_pad"),
        Map.entry("cauldron_item", "minecraft:cauldron"),
        Map.entry("brewing_stand_item", "minecraft:brewing_stand"),
        Map.entry("flower_pot_item", "minecraft:flower_pot"),
        Map.entry("log", "minecraft:oak_log"),
        Map.entry("log_2", "minecraft:acacia_log"),
        Map.entry("wood", "minecraft:oak_planks"),
        Map.entry("stained_glass", "minecraft:white_stained_glass"),
        Map.entry("stained_glass_pane", "minecraft:white_stained_glass_pane"),
        Map.entry("sapling", "minecraft:oak_sapling"),
        Map.entry("leaves", "minecraft:oak_leaves"),
        Map.entry("wool", "minecraft:white_wool"),
        Map.entry("carpet", "minecraft:white_carpet")
    );

    private static final Gson GSON = new Gson();

    private InvButtonLayout() {}

    /**
     * Resolves a button's screen position on an inventory or container screen, or returns null
     * if the button occupies the upper non-player section of a chest/container screen and should be hidden.
     */
    public static Pos resolvePosition(InvButtonData btn, int guiLeft, int guiTop, int imageWidth, int imageHeight, boolean isPlayerInventory) {
        if (btn == null) return null;
        int containerOffset = imageHeight - STANDARD_INV_HEIGHT;
        int renderOffsetY = 0;
        if (!isPlayerInventory && !btn.anchorBottom) {
            if (btn.y < 80) {
                boolean isInsideX = btn.x >= 0 && btn.x < STANDARD_INV_WIDTH;
                boolean isInsideY = btn.y >= 0;
                if (!btn.anchorRight && isInsideX && isInsideY) return null;
            } else {
                renderOffsetY = containerOffset;
            }
        }
        int btnX = guiLeft + btn.x + (btn.anchorRight ? imageWidth : 0);
        int btnY = guiTop + btn.y + renderOffsetY + (btn.anchorBottom ? imageHeight : 0);
        return new Pos(btnX, btnY);
    }

    public static boolean contains(Pos pos, double mouseX, double mouseY) {
        return pos != null
            && mouseX >= pos.x() && mouseX <= pos.x() + BUTTON_SIZE
            && mouseY >= pos.y() && mouseY <= pos.y() + BUTTON_SIZE;
    }

    /** Snaps coordinates relative to the 176x166 editor inventory origin. */
    public static Pos snapPosition(int relX, int relY, boolean gridSnap) {
        int outX = relX;
        int outY = relY;
        if (gridSnap) {
            boolean outsideX = relX < 0 || relX > 158;
            boolean outsideY = relY < 0 || relY > 148;
            if (!outsideX && !outsideY) {
                Pos best = nearestFixedSlot(relX, relY);
                if (best != null) {
                    outX = best.x();
                    outY = best.y();
                }
            } else {
                if (relX < 0) {
                    outX = -OUTER_GRID_SIZE + ((relX + OUTER_PADDING) / OUTER_GRID_SIZE) * OUTER_GRID_SIZE;
                } else if (relX > 158) {
                    outX = STANDARD_INV_WIDTH + OUTER_PADDING + ((relX - STANDARD_INV_WIDTH + OUTER_PADDING) / OUTER_GRID_SIZE) * OUTER_GRID_SIZE;
                } else if (outsideY) {
                    outX = TOP_BOTTOM_START_X + Math.round((relX - TOP_BOTTOM_START_X) / (float) OUTER_GRID_SIZE) * OUTER_GRID_SIZE;
                }

                if (relY < 0) {
                    outY = -OUTER_GRID_SIZE + ((relY + OUTER_PADDING) / OUTER_GRID_SIZE) * OUTER_GRID_SIZE;
                } else if (relY > 148) {
                    outY = STANDARD_INV_HEIGHT + OUTER_PADDING + ((relY - STANDARD_INV_HEIGHT + OUTER_PADDING) / OUTER_GRID_SIZE) * OUTER_GRID_SIZE;
                } else if (outsideX) {
                    outY = OUTER_PADDING + Math.round((relY - OUTER_PADDING) / (float) OUTER_GRID_SIZE) * OUTER_GRID_SIZE;
                }
            }
        } else {
            boolean overLowerHalf = relX + BUTTON_SIZE > 0 && relX < STANDARD_INV_WIDTH && relY + BUTTON_SIZE > 83 && relY < STANDARD_INV_HEIGHT;
            boolean overUpperSlot = relX + BUTTON_SIZE > 0 && relX < 26 && relY + BUTTON_SIZE > 7 && relY < 83;
            if (overLowerHalf || overUpperSlot) {
                Pos best = nearestFixedSlot(relX, relY);
                if (best != null) {
                    outX = best.x();
                    outY = best.y();
                }
            }
        }
        return new Pos(outX, outY);
    }

    private static Pos nearestFixedSlot(int relX, int relY) {
        Pos best = null;
        double bestDist = Double.MAX_VALUE;
        for (Pos slot : INVENTORY_FIXED_SLOTS) {
            double d = Math.pow(relX - slot.x(), 2) + Math.pow(relY - slot.y(), 2);
            if (d < bestDist) {
                bestDist = d;
                best = slot;
            }
        }
        return best;
    }

    public static boolean isOverlapping(List<InvButtonData> buttons, InvButtonData editing, int candidateX, int candidateY) {
        int candAbsX = candidateX + (editing != null && editing.anchorRight ? STANDARD_INV_WIDTH : 0);
        int candAbsY = candidateY + (editing != null && editing.anchorBottom ? STANDARD_INV_HEIGHT : 0);
        for (var btn : buttons) {
            if (btn == null || btn == editing) continue;
            int otherX = btn.x + (btn.anchorRight ? STANDARD_INV_WIDTH : 0);
            int otherY = btn.y + (btn.anchorBottom ? STANDARD_INV_HEIGHT : 0);
            if (Math.abs(otherX - candAbsX) < BUTTON_SIZE && Math.abs(otherY - candAbsY) < BUTTON_SIZE) return true;
        }
        return false;
    }

    public static String exportButtons(List<InvButtonData> buttons) {
        String json = GSON.toJson(buttons == null ? List.of() : buttons);
        return Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }

    public static List<InvButtonData> importButtons(String clipboard) {
        if (clipboard == null) throw new IllegalArgumentException("Empty clipboard");
        String trimmed = clipboard.trim();
        if (trimmed.isEmpty()) throw new IllegalArgumentException("Empty clipboard");
        String rawJson;
        try {
            rawJson = new String(Base64.getDecoder().decode(trimmed), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            rawJson = trimmed;
        }
        int brace = rawJson.indexOf('{');
        int bracket = rawJson.indexOf('[');
        int start = -1;
        if (brace != -1 && bracket != -1) start = Math.min(brace, bracket);
        else if (brace != -1) start = brace;
        else if (bracket != -1) start = bracket;
        if (start > 0) rawJson = rawJson.substring(start);

        JsonElement root;
        try {
            root = JsonParser.parseString(rawJson);
        } catch (com.google.gson.JsonParseException e) {
            throw new IllegalArgumentException("Invalid JSON", e);
        }
        JsonArray array = null;
        if (root.isJsonArray()) {
            array = root.getAsJsonArray();
        } else if (root.isJsonObject()) {
            JsonObject obj = root.getAsJsonObject();
            if (obj.has("buttons") && obj.get("buttons").isJsonArray()) array = obj.getAsJsonArray("buttons");
            else if (obj.has("layout") && obj.get("layout").isJsonArray()) array = obj.getAsJsonArray("layout");
        }
        if (array == null) throw new IllegalArgumentException("No buttons array found in JSON.");

        List<InvButtonData> parsed = new ArrayList<>();
        for (JsonElement el : array) {
            JsonObject btnObj = null;
            if (el.isJsonObject()) {
                btnObj = el.getAsJsonObject();
            } else if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isString()) {
                try {
                    JsonElement inner = JsonParser.parseString(el.getAsString());
                    if (inner.isJsonObject()) btnObj = inner.getAsJsonObject();
                } catch (Exception ignored) {}
            }
            if (btnObj == null) continue;
            int x = btnObj.has("x") ? btnObj.get("x").getAsInt() : 0;
            int y = btnObj.has("y") ? btnObj.get("y").getAsInt() : 0;
            String command = "/";
            if (btnObj.has("command")) command = btnObj.get("command").getAsString();
            else if (btnObj.has("cmd")) command = btnObj.get("cmd").getAsString();
            else if (btnObj.has("action")) command = btnObj.get("action").getAsString();

            String itemRaw = "";
            JsonElement itemEl = null;
            if (btnObj.has("itemId")) itemEl = btnObj.get("itemId");
            else if (btnObj.has("item")) itemEl = btnObj.get("item");
            else if (btnObj.has("icon")) itemEl = btnObj.get("icon");
            else if (btnObj.has("id")) itemEl = btnObj.get("id");

            if (itemEl != null) {
                if (itemEl.isJsonPrimitive()) {
                    itemRaw = itemEl.getAsString();
                } else if (itemEl.isJsonObject()) {
                    JsonObject itemObj = itemEl.getAsJsonObject();
                    if (itemObj.has("id")) itemRaw = itemObj.get("id").getAsString();
                    else if (itemObj.has("itemId")) itemRaw = itemObj.get("itemId").getAsString();
                }
            }
            InvButtonData data = new InvButtonData(x, y, command, normalizeItemId(itemRaw));
            if (btnObj.has("backgroundIndex")) data.backgroundIndex = btnObj.get("backgroundIndex").getAsInt();
            if (btnObj.has("anchorRight")) data.anchorRight = btnObj.get("anchorRight").getAsBoolean();
            if (btnObj.has("anchorBottom")) data.anchorBottom = btnObj.get("anchorBottom").getAsBoolean();
            data.normalize();
            parsed.add(data);
        }
        if (parsed.isEmpty()) throw new IllegalArgumentException("No valid buttons could be parsed.");
        return parsed;
    }

    public static String normalizeItemId(String raw) {
        if (raw == null || raw.isBlank()) return "";
        String trimmed = raw.trim();
        if (trimmed.startsWith("skull:")) return trimmed;
        if (trimmed.startsWith("inventorybuttons:") || trimmed.startsWith("sanctuary_orbs:")) return trimmed;
        String lower = trimmed.toLowerCase(Locale.ROOT);
        String withoutNs = lower.startsWith("minecraft:") ? lower.substring("minecraft:".length()) : lower;
        String mapped = LEGACY_ITEM_ALIASES.get(withoutNs);
        if (mapped != null) return mapped;
        return lower.contains(":") ? lower : "minecraft:" + lower;
    }
}
