package dev.sanctuaryorbs.invbuttons;

import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Multimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import dev.sanctuaryorbs.OrbHudClient;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import org.slf4j.LoggerFactory;

/** Serializable configuration entry for a single inventory shortcut button or expandable folder. */
public final class InvButtonData {
    public static final Map<String, Identifier> CUSTOM_TEXTURES = new LinkedHashMap<>();
    private static final Map<String, Identifier> CUSTOM_BY_ID = new HashMap<>();

    public static final Identifier FOLDER_CLOSED_TEX =
            OrbHudClient.id("textures/invbuttons/custom/folder_closed.png");
    public static final Identifier FOLDER_OPEN_TEX =
            OrbHudClient.id("textures/invbuttons/custom/folder_open.png");
    public static final List<String> EXPAND_DIRECTIONS =
            List.of("AUTO", "RIGHT", "LEFT", "DOWN", "UP");

    static {
        registerCustom("folder closed", "folder_closed");
        registerCustom("folder open", "folder_open");
        registerCustom("baubles ring", "baubles");
        registerCustom("baubles gold ring", "baubles_gold");
        registerCustom("cross x", "cross");
        registerCustom("green check mark", "green_check");
        registerCustom("white check mark", "white_check");
        registerCustom("question mark help", "question");
        registerCustom("settings cog config", "settings");
        registerCustom("accessory ring", "accessory");
        registerCustom("accessory ring gold", "accessory_gold");
        registerCustom("armor chestplate", "armor");
        registerCustom("armor gold chestplate", "armor_gold");
        registerCustom("pet cat", "pet");
        registerCustom("pet cat gold", "pet_gold");
        registerCustom("skyblock menu", "skyblock_menu");
        registerCustom("recipe book", "recipe");
        registerCustom("search glass", "search");
    }

    public int x;
    public int y;
    public String command = "/";
    public String itemId = "";
    public int backgroundIndex = 0;
    public boolean anchorRight = false;
    public boolean anchorBottom = false;

    // Folder button fields (backward-compatible defaults when absent in older JSON)
    public boolean folder = false;
    public String folderName = "";
    public String expandDirection = "AUTO";
    public List<InvButtonData> children = new ArrayList<>();

    private transient String cachedItemId, cachedTexId;
    private transient ItemStack cachedStack;
    private transient Identifier cachedCustomTex;

    public InvButtonData() {}

    public InvButtonData(int x, int y, String command, String itemId) {
        this.x = x;
        this.y = y;
        this.command = command == null ? "/" : command;
        this.itemId = itemId == null ? "" : itemId;
    }

    private static void registerCustom(String searchName, String fileName) {
        Identifier id = OrbHudClient.id("textures/invbuttons/custom/" + fileName + ".png");
        CUSTOM_TEXTURES.put(searchName, id);
        CUSTOM_BY_ID.put(id.toString(), id);
        CUSTOM_BY_ID.put("inventorybuttons:textures/icons/custom/" + fileName + ".png", id);
    }

    public static Identifier resolveCustomTexture(String id) {
        if (id == null || id.isEmpty()) return null;
        return CUSTOM_BY_ID.get(id);
    }

    public void normalize() {
        if (command == null) command = "/";
        if (itemId == null) itemId = "";
        if (folderName == null) folderName = "";
        backgroundIndex = Math.clamp(backgroundIndex, 0, InvButtonLayout.BACKGROUND_COUNT - 1);
        if (expandDirection == null
                || !EXPAND_DIRECTIONS.contains(expandDirection.toUpperCase(Locale.ROOT))) {
            expandDirection = "AUTO";
        } else {
            expandDirection = expandDirection.toUpperCase(Locale.ROOT);
        }
        if (children == null) {
            children = new ArrayList<>();
        } else {
            children.removeIf(Objects::isNull);
            for (var child : children) {
                child.folder = false;
                child.children = new ArrayList<>();
                child.normalize();
            }
        }
    }

    public void invalidateCache() {
        cachedItemId = null;
        cachedStack = null;
        cachedTexId = null;
        cachedCustomTex = null;
    }

    public boolean usesDefaultFolderIcon() {
        if (!folder) return false;
        if (itemId == null || itemId.isEmpty()) return true;
        Identifier custom = getCustomTexture();
        return FOLDER_CLOSED_TEX.equals(custom) || FOLDER_OPEN_TEX.equals(custom);
    }

    public Identifier getCustomTexture() {
        if (itemId == null || itemId.isEmpty()) return null;
        if (!itemId.equals(cachedTexId)) {
            cachedTexId = itemId;
            cachedCustomTex = resolveCustomTexture(itemId);
        }
        return cachedCustomTex;
    }

    public ItemStack getItemStack() {
        if (itemId == null || itemId.isEmpty()) return ItemStack.EMPTY;
        if (cachedStack != null && itemId.equals(cachedItemId)) return cachedStack;
        ItemStack resolved;
        if (itemId.startsWith("skull:")) {
            resolved = getSkullStack(itemId);
        } else {
            try {
                String key =
                        itemId.contains(":")
                                ? itemId
                                : "minecraft:" + itemId.toLowerCase(Locale.ROOT);
                resolved = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(key)));
            } catch (Exception e) {
                resolved = ItemStack.EMPTY;
            }
        }
        cachedItemId = itemId;
        cachedStack = resolved;
        return resolved;
    }

    public static ItemStack getSkullStack(String skullId) {
        try {
            String textureHash =
                    skullId.startsWith("skull:") ? skullId.substring("skull:".length()) : skullId;
            ItemStack head = new ItemStack(Items.PLAYER_HEAD);
            String textureUrl = "http://textures.minecraft.net/texture/" + textureHash;
            String json = "{\"textures\":{\"SKIN\":{\"url\":\"" + textureUrl + "\"}}}";
            String base64 =
                    Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
            UUID uuid = UUID.nameUUIDFromBytes(textureHash.getBytes(StandardCharsets.UTF_8));
            Multimap<String, Property> multimap = ArrayListMultimap.create();
            multimap.put("textures", new Property("textures", base64));
            GameProfile profile = new GameProfile(uuid, "Skull", new PropertyMap(multimap));
            head.set(DataComponents.PROFILE, ResolvableProfile.createResolved(profile));
            return head;
        } catch (Exception e) {
            LoggerFactory.getLogger("sanctuary_orbs")
                    .error("Failed to create skull stack for {}", skullId, e);
            return new ItemStack(Items.PLAYER_HEAD);
        }
    }
}
