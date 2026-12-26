package dev.sanctuaryorbs.itemlist;

import com.google.gson.*;
import com.mojang.serialization.Dynamic;
import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.*;
import net.azureaaron.legacyitemdfu.TypeReferences;

/**
 * Skyblocker ItemStackBuilder/LegacyItemStackFixer/StackOverlays adaptations, LGPL-3.0-or-later.
 * Source: 64fd061b9eee19cdd2392d3baf96ef780acc6435. Uses real ItemStack, LUS cache and independent
 * JSON model.
 */
public final class NeuItemBuilder {
    private NeuItemBuilder() {}

    public static ItemStack build(NeuData.Item item, NeuData data) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) throw new IllegalStateException("A world registry is required");
        return build(
                item, data, mc.level.registryAccess().createSerializationContext(NbtOps.INSTANCE));
    }

    static ItemStack build(
            NeuData.Item item, NeuData data, net.minecraft.resources.RegistryOps<Tag> ops) {
        return build(
                item,
                data,
                ops,
                HypixelItemModels.snapshot(),
                ItemListFeature.config.officialTextures);
    }

    /**
     * Only reads the captured frozen registries and immutable model snapshot; all constructed
     * stacks/NBT belong to this job.
     */
    static ItemStack build(
            NeuData.Item item,
            NeuData data,
            net.minecraft.resources.RegistryOps<Tag> ops,
            HypixelItemModels.Snapshot modelSnapshot,
            boolean officialTextures) {
        try {
            var old = new CompoundTag();
            old.put("tag", LegacyStringNbtReader.parse(item.nbtTag()));
            old.putString("id", item.itemId());
            old.putShort("Damage", (short) item.damage());
            old.putInt("Count", 1);
            var fixed =
                    net.azureaaron.legacyitemdfu.LegacyItemStackFixer.getFixer()
                            .update(
                                    TypeReferences.LEGACY_ITEM_STACK,
                                    new Dynamic<>(ops, old),
                                    net.azureaaron.legacyitemdfu.LegacyItemStackFixer
                                            .getFirstVersion(),
                                    net.azureaaron.legacyitemdfu.LegacyItemStackFixer
                                            .getLatestVersion());
            ItemStack stack = ItemStack.CODEC.parse(fixed).result().orElse(ItemStack.EMPTY);
            if (stack.isEmpty()) return error(item.id());
            var custom = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
            custom = custom.getCompound("ExtraAttributes").orElse(custom);
            custom.putString("lus_neu_id", item.id());
            if (!custom.contains("id")) custom.putString("id", item.id());
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(custom));
            String overlay = data.overlays.get(item.id());
            if (overlay != null)
                try {
                    var newer =
                            ItemStack.CODEC
                                    .parse(ops, TagParser.parseCompoundFully(overlay))
                                    .resultOrPartial(message ->
                                            ItemListFeature.LOG.debug(
                                                    "NEU overlay {}: {}", item.id(), message))
                                    .orElse(ItemStack.EMPTY);
                    if (!newer.isEmpty()) stack.applyComponents(newer.getComponentsPatch());
                } catch (Exception e) {
                    ItemListFeature.LOG.debug(
                            "NEU overlay {} unavailable; retaining its converted item",
                            item.id(),
                            e);
                }
            var replacement = petReplacements(item.id(), data.petNumbers);
            stack.set(DataComponents.CUSTOM_NAME, legacy(replace(item.displayName(), replacement)));
            var lore = new ArrayList<Component>(item.lore().size());
            for (String line : item.lore()) lore.add(legacy(replace(line, replacement)));
            stack.set(DataComponents.LORE, new ItemLore(lore));
            stack.set(
                    DataComponents.TOOLTIP_DISPLAY,
                    stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT)
                            .withHidden(DataComponents.ATTRIBUTE_MODIFIERS, true)
                            .withHidden(DataComponents.ENCHANTMENTS, true));
            // Modern overlays can replace custom_data; preserve the catalogue identity afterwards.
            var finalTag =
                    stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
            finalTag.putString("lus_neu_id", item.id());
            if (!finalTag.contains("id"))
                finalTag.putString("id", custom.getStringOr("id", item.id()));
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(finalTag));
            if (officialTextures
                    && modelSnapshot != null
                    && !modelSnapshot.loadedModels().isEmpty()) {
                var modelId =
                        HypixelItemModels.resolve(
                                finalTag.getStringOr("skin", ""),
                                finalTag.getStringOr("id", ""),
                                item.id(),
                                modelSnapshot);
                if (modelId != null) stack.set(DataComponents.ITEM_MODEL, modelId);
            }
            return stack;
        } catch (Exception e) {
            ItemListFeature.LOG.debug("Could not convert NEU item {}", item.id(), e);
            return error(item.id());
        }
    }

    private static String replace(String text, Map<String, String> vars) {
        for (var e : vars.entrySet()) text = text.replace("{" + e.getKey() + "}", e.getValue());
        return text;
    }

    static Map<String, String> petReplacements(String id, JsonObject pets) {
        var out = new HashMap<String, String>();
        int semi = id.lastIndexOf(';');
        if (semi < 0) return out;
        try {
            String type = id.substring(0, semi);
            int tier = Integer.parseInt(id.substring(semi + 1));
            var names = List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC");
            var values = pets.getAsJsonObject(type).getAsJsonObject(names.get(tier));
            var levels = values.keySet().stream().mapToInt(Integer::parseInt).sorted().toArray();
            if (levels.length == 0) return out;
            int low = levels[0], high = levels[levels.length - 1];
            out.put("LVL", low + " ➜ " + high);
            var a = values.getAsJsonObject("" + low);
            var b = values.getAsJsonObject("" + high);
            var stats = a.getAsJsonObject("statNums");
            if (stats != null)
                for (var e : stats.entrySet()) {
                    var last = b.getAsJsonObject("statNums").get(e.getKey());
                    out.put(
                            e.getKey(),
                            e.getValue().getAsString()
                                    + " ➜ "
                                    + (last == null ? e.getValue() : last).getAsString());
                }
            var others = a.getAsJsonArray("otherNums");
            var ends = b.getAsJsonArray("otherNums");
            if (others != null && ends != null)
                for (int i = 0; i < Math.min(others.size(), ends.size()); i++)
                    out.put(
                            "" + i,
                            others.get(i).getAsString() + " ➜ " + ends.get(i).getAsString());
        } catch (RuntimeException ignored) {
        }
        return out;
    }

    static ItemStack error(String id) {
        var item = new ItemStack(Items.BARRIER);
        item.set(DataComponents.CUSTOM_NAME, Component.literal(id));
        var tag = new CompoundTag();
        tag.putString("lus_neu_id", id);
        tag.putString("id", id);
        item.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return item;
    }

    public static Component legacy(String input) {
        var result = Component.empty();
        Style style = Style.EMPTY.withItalic(false);
        var part = new StringBuilder();
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c == '§' && i + 1 < input.length()) {
                if (!part.isEmpty()) {
                    result.append(Component.literal(part.toString()).setStyle(style));
                    part.setLength(0);
                }
                var f = ChatFormatting.getByCode(input.charAt(++i));
                if (f != null)
                    style =
                            f == ChatFormatting.RESET
                                    ? Style.EMPTY.withItalic(false)
                                    : f.ordinal() < 16
                                            ? Style.EMPTY.withItalic(false).withColor(f)
                                            : style.applyFormat(f);
            } else part.append(c);
        }
        if (!part.isEmpty()) result.append(Component.literal(part.toString()).setStyle(style));
        return result;
    }
}
