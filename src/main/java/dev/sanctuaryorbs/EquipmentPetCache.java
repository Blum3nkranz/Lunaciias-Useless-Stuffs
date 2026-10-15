package dev.sanctuaryorbs;

import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.GameType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Process-lifetime, client-thread snapshots of server-observed equipment and pets.
 * Menu rules: Skyblocker contributors, LGPL-3.0, commit 64fd061b9eee19cdd2392d3baf96ef780acc6435.
 * Keeps original item components for head skins, resource packs and rarity renderers.
 * Never sends commands, opens menus, clicks slots or downloads an item repository.
 */
public final class EquipmentPetCache {
    private static final EquipmentPetData<ItemStack> DATA = new EquipmentPetData<>();
    private static Object connection;
    private static String account = "", profile = "", profileName = "", realm = "normal";
    private static long epoch;
    private static int ticks;
    private static String lastTabPet = "";
    private static final Comparator<PlayerInfo> TAB_ORDER = Comparator.comparingInt(PlayerInfo::getTabListOrder).reversed()
        .thenComparing(info -> info.getGameMode() == GameType.SPECTATOR)
        .thenComparing(info -> info.getTeam() == null ? "" : info.getTeam().getName())
        .thenComparing(info -> info.getProfile().name(), String.CASE_INSENSITIVE_ORDER);

    private EquipmentPetCache() {}

    public static void disconnected() { connection=null; ticks=0; lastTabPet=""; }
    private record Context(String profile,String name,String realm,long epoch){}
    private static final java.util.Map<String,Context> accounts=new java.util.HashMap<>();
    private static final java.util.Map<String,Long> profileEpochs=new java.util.HashMap<>();
    private static long nextEpoch;
    /** Reconnects and account changes select retained snapshots; they never evict observations. */
    public static void joined(Minecraft client) {
        String nextAccount=client.getUser().getProfileId().toString();
        if(!account.equals(nextAccount)){
            if(!account.isEmpty())accounts.put(account,new Context(profile,profileName,realm,epoch));
            var saved=accounts.get(nextAccount);
            profile=saved==null?"":saved.profile;profileName=saved==null?"":saved.name;realm=saved==null?"normal":saved.realm;
            epoch=saved==null?++nextEpoch:saved.epoch;lastTabPet="";
        }
        account=nextAccount;connection=client.getConnection();
        DATA.activate(account,profile,realm,epoch);
    }
    private static boolean context(Minecraft client) {
        if (client.player == null || client.level == null || client.getConnection() == null || !OrbHudClient.onSkyblock()) {
            // A missing world/scoreboard is not evidence that observed equipment disappeared.
            return false;
        }
        String nextAccount = client.getUser().getProfileId().toString();
        if (connection != client.getConnection() || !account.equals(nextAccount))joined(client);
        // A pending location packet must not temporarily switch Rift/Safari back to normal.
        if(AdventureLocation.skyblock()&&!AdventureLocation.mode().isBlank()){
            String nextRealm=EquipmentPetData.realm(AdventureLocation.mode());
            if(!realm.equals(nextRealm)){realm=nextRealm;lastTabPet="";}
        }
        DATA.activate(account, profile, realm, epoch);
        return true;
    }
    /** Caller enables this only when the equipment row is in use. Four observations per second. */
    public static void tick(Minecraft client) {
        if (!context(client)) return;
        if (++ticks % 5 != 0) return;
        observeTab(client);
        if (client.screen instanceof AbstractContainerScreen<?> screen && screen.getMenu() instanceof ChestMenu menu) {
            String title = EquipmentPetData.clean(screen.getTitle().getString());
            int count = Math.min(menu.slots.size(), menu.getRowCount() * 9);
            if (EquipmentPetData.equipmentMenu(title) || EquipmentPetData.petsMenu(title)) {
                List<ItemStack> items = new ArrayList<>(count);
                for (int i = 0; i < count; i++) items.add(menu.getSlot(i).getItem());
                observeMenu(title, items);
            }
        }
    }
    public static void onMessage(String message) {
        if (!context(Minecraft.getInstance())) return;
        String id = EquipmentPetData.profileId(message);
        if (!id.isEmpty()) {
            if(!profile.equals(id))lastTabPet="";
            profile = id; DATA.activate(account, profile, realm, epoch);
            return;
        }
        observeProfileName(EquipmentPetData.profileName(message));
        var signal = EquipmentPetData.chatPet(message);
        // A chat confirmation can arrive before the corresponding tab update. Do not replay the
        // unchanged old tab selection over it; only a changed tab value is another observation.
        if (signal != null) applyPetSignal(signal);
    }
    private static void observeProfileName(String name) {
        if (name.isEmpty()) return;
        if (!profileName.isEmpty() && !profileName.equals(name)) {
            profile = ""; epoch=profileEpochs.computeIfAbsent(account+":"+name,ignored->++nextEpoch); lastTabPet = "";
            DATA.activate(account, profile, realm, epoch);
        }
        profileName = name;profileEpochs.putIfAbsent(account+":"+name,epoch);
    }
    private static void observeTab(Minecraft client) {
        var lines = new ArrayList<String>();
        for (var info : client.getConnection().getOnlinePlayers().stream().sorted(TAB_ORDER).toList()) {
            if (info.getTabListDisplayName() == null) continue;
            String line = info.getTabListDisplayName().getString();
            lines.add(line); observeProfileName(EquipmentPetData.profileName(line));
        }
        var signal = EquipmentPetData.tabPet(lines);
        if (signal != null) {
            String key = signal.empty() ? "<empty>" : signal.name();
            if (!key.equals(lastTabPet)) { applyPetSignal(signal); lastTabPet = key; }
        }
    }
    private static void applyPetSignal(EquipmentPetData.PetSignal signal) {
        if (signal.empty()) DATA.noPet(); else DATA.selectPet(signal.name());
    }
    /** Receives only server-container slots, never the appended 36 player-inventory slots. */
    static void observeMenu(String title, List<ItemStack> items) {
        if (EquipmentPetData.equipmentMenu(title)) observeEquipment(title, items);
        if (EquipmentPetData.petsMenu(title)) observePets(items);
    }
    private static void observeEquipment(String title, List<ItemStack> items) {
        List<EquipmentPetData.Slot> slots = new ArrayList<>(items.size());
        for (int i = 0; i < items.size(); i++) {
            ItemStack item = items.get(i);
            slots.add(new EquipmentPetData.Slot(i, item.getHoverName().getString(), item.isEmpty(),
                item.is(Items.BLACK_STAINED_GLASS_PANE), item.is(Items.LIME_DYE)));
        }
        int[] selected = EquipmentPetData.equipmentSlots(title, slots);
        if (selected == null) return;
        for (int i = 0; i < 4; i++) {
            ItemStack item = items.get(selected[i]);
            DATA.equipment(i, EquipmentPetData.emptyEquipment(item.getHoverName().getString()) ? ItemStack.EMPTY : item.copy());
        }
    }
    private static void observePets(List<ItemStack> items) {
        for (ItemStack item : items) {
            var pet = describePet(item);
            if (pet == null) continue;
            boolean active = item.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines().stream()
                .anyMatch(line -> EquipmentPetData.clean(line.getString()).equals("Click to despawn!"));
            DATA.observePet(pet, item.copy(), active);
        }
    }
    static EquipmentPetData.Pet describePet(ItemStack item) {
        if (item.isEmpty()) return null;
        var tag = item.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (!tag.getStringOr("id", "").equals("PET")) return null;
        String name = EquipmentPetData.petDisplayName(item.getHoverName().getString());
        if (name.isEmpty()) return null;
        try {
            var info = JsonParser.parseString(tag.getStringOr("petInfo", "")).getAsJsonObject();
            String type = info.has("type") ? info.get("type").getAsString() : "";
            if (type.isBlank()) return null;
            return new EquipmentPetData.Pet(name, type, value(info, "uuid"), value(info, "skin"), value(info, "tier"));
        } catch (RuntimeException ignored) { return null; }
    }
    private static String value(com.google.gson.JsonObject object, String key) {
        return object.has(key) && !object.get(key).isJsonNull() ? object.get(key).getAsString() : "";
    }
    /** Returned snapshots belong to this cache; renderers must not mutate them. */
    public static ItemStack equipment(int index) { var item = DATA.equipment(index); return item == null ? ItemStack.EMPTY : item; }
    public static ItemStack pet() { var item = DATA.pet(); return item == null ? ItemStack.EMPTY : item; }
    public static boolean equipmentKnown(int index) { return DATA.equipmentKnown(index); }
    public static boolean petKnown() { return DATA.petKnown(); }
    public static String petName() { return DATA.petName(); }
}
