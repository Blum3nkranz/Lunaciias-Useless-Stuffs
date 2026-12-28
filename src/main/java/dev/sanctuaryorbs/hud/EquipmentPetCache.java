package dev.sanctuaryorbs.hud;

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
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.core.AdventureLocation;
import dev.sanctuaryorbs.core.LocalWrites;

/**
 * Persistent, client-thread snapshots of server-observed equipment and pets. Menu rules: Skyblocker
 * contributors, LGPL-3.0, commit 64fd061b9eee19cdd2392d3baf96ef780acc6435. Keeps original item
 * components for head skins, resource packs and rarity renderers. Never sends commands, opens
 * menus, clicks slots or downloads an item repository.
 */
public final class EquipmentPetCache {
    private static EquipmentPetData<ItemStack> DATA = new EquipmentPetData<>(ItemStack::matches);
    private static boolean loaded, loadFailed, contextDirty;
    private static long savedRevision = -1, nextSave;
    private static com.mojang.serialization.DynamicOps<com.google.gson.JsonElement> itemOps;
    private static net.minecraft.core.RegistryAccess itemRegistry;
    private static final java.nio.file.Path FILE =
            net.fabricmc.loader.api.FabricLoader.getInstance()
                    .getConfigDir()
                    .resolve("lus-equipment-pets.json");
    private static net.minecraft.client.multiplayer.ClientPacketListener connection;
    private static String account = "", profile = "", profileName = "", realm = "normal";
    private static java.util.UUID lastUserUuid;
    private static String lastUserAccount = "";
    private static long epoch;
    private static int ticks;
    private static String lastTabPet = "";
    private static final com.google.gson.Gson GSON = new com.google.gson.Gson();

    private record TabRow(
            int order,
            GameType mode,
            String team,
            String name,
            net.minecraft.network.chat.Component display) {}

    private static final java.util.Map<PlayerInfo, TabRow> tabRows =
            new java.util.IdentityHashMap<>();
    private static net.minecraft.client.multiplayer.ClientPacketListener tabConnection;
    private static net.minecraft.client.multiplayer.ClientLevel tabWorld;
    private static net.minecraft.world.inventory.AbstractContainerMenu observedMenu;
    private static String tabContext = "";
    private static String observedContext = "", observedTitle = "";
    private static List<ItemStack> menuSnapshot = List.of();

    private record PetXpObservation(
            CustomData itemData,
            Object connection,
            Object world,
            String account,
            String profile,
            String realm,
            long epoch,
            PetProgress progress,
            PetProgress.ObservedLevel level) {}

    private static PetXpObservation petXp;
    private static CustomData cachedActivePetData;
    private static String cachedActivePetUuid = "";
    static long tabParses, menuParses;
    private static final Comparator<PlayerInfo> TAB_ORDER =
            Comparator.comparingInt(PlayerInfo::getTabListOrder)
                    .reversed()
                    .thenComparing(info -> info.getGameMode() == GameType.SPECTATOR)
                    .thenComparing(info -> info.getTeam() == null ? "" : info.getTeam().getName())
                    .thenComparing(info -> info.getProfile().name(), String.CASE_INSENSITIVE_ORDER);

    private EquipmentPetCache() {}

    public static void disconnected() {
        flush();
        connection = null;
        tabWorld = null;
        ticks = 0;
        lastTabPet = "";
        cachedActivePetData = null;
        cachedActivePetUuid = "";
    }

    private record Context(String profile, String name, String realm, long epoch) {}

    private static final java.util.Map<String, Context> accounts = new java.util.HashMap<>();
    private static final java.util.Map<String, Long> profileEpochs = new java.util.HashMap<>();
    private static long nextEpoch;

    /** Reconnects and account changes select retained snapshots; they never evict observations. */
    public static void joined() {
        var client = Minecraft.getInstance();
        load();
        var uuid = client.getUser().getProfileId();
        if (!uuid.equals(lastUserUuid)) {
            lastUserUuid = uuid;
            lastUserAccount = uuid.toString();
        }
        String nextAccount = lastUserAccount;
        if (!account.equals(nextAccount)) {
            if (!account.isEmpty())
                accounts.put(account, new Context(profile, profileName, realm, epoch));
            var saved = accounts.get(nextAccount);
            profile = saved == null ? "" : saved.profile;
            profileName = saved == null ? "" : saved.name;
            realm = saved == null ? "normal" : saved.realm;
            epoch = saved == null ? ++nextEpoch : saved.epoch;
            lastTabPet = "";
        }
        account = nextAccount;
        connection = client.getConnection();
        tabWorld = null;
        DATA.activate(account, profile, realm, epoch);
        if (DATA.petKnown()) lastTabPet = DATA.petName().isEmpty() ? "<empty>" : DATA.petName();
        rememberContext();
    }

    private static void rememberContext() {
        if (account.isEmpty()) return;
        var prev = accounts.get(account);
        if (prev != null
                && prev.epoch == epoch
                && prev.profile.equals(profile)
                && prev.name.equals(profileName)
                && prev.realm.equals(realm)) return;
        accounts.put(account, new Context(profile, profileName, realm, epoch));
        contextDirty = true;
    }

    private static void load() {
        var client = Minecraft.getInstance();
        if (client.level == null) return;
        if (itemRegistry != client.level.registryAccess()) {
            itemRegistry = client.level.registryAccess();
            itemOps =
                    itemRegistry.createSerializationContext(
                            com.mojang.serialization.JsonOps.INSTANCE);
        }
        if (loaded) return;
        loaded = true;
        if (!java.nio.file.Files.exists(FILE)) return;
        try {
            var json =
                    JsonParser.parseString(java.nio.file.Files.readString(FILE)).getAsJsonObject();
            var restored = new EquipmentPetData<ItemStack>(ItemStack::matches);
            restored.restore(
                    json.getAsJsonArray("snapshots"),
                    j -> ItemStack.OPTIONAL_CODEC.parse(itemOps, j).getOrThrow());
            for (var e : json.getAsJsonObject("accounts").entrySet())
                accounts.put(e.getKey(), GSON.fromJson(e.getValue(), Context.class));
            for (var e : json.getAsJsonObject("profileEpochs").entrySet())
                profileEpochs.put(e.getKey(), e.getValue().getAsLong());
            nextEpoch = json.get("nextEpoch").getAsLong();
            DATA = restored;
            savedRevision = DATA.revision();
            account = "";
        } catch (Exception e) {
            loadFailed = true;
            org.slf4j.LoggerFactory.getLogger("lus-equipment")
                    .warn("Cannot restore equipment/pet cache; existing file retained", e);
        }
    }

    public static void savePending() {
        if (System.nanoTime() / 1_000_000 >= nextSave) flush();
    }

    public static void flush() {
        rememberContext();
        if (!loaded
                || loadFailed
                || itemOps == null
                || !contextDirty && savedRevision == DATA.revision()) return;
        nextSave = System.nanoTime() / 1_000_000 + 2000;
        try {
            var json = new com.google.gson.JsonObject();
            json.addProperty("version", 1);
            json.addProperty("nextEpoch", nextEpoch);
            json.add("accounts", GSON.toJsonTree(accounts));
            json.add("profileEpochs", GSON.toJsonTree(profileEpochs));
            json.add(
                    "snapshots",
                    DATA.encode(item ->
                            ItemStack.OPTIONAL_CODEC
                                    .encodeStart(itemOps, item == null ? ItemStack.EMPTY : item)
                                    .getOrThrow()));
            LocalWrites.replace(FILE, json);
            savedRevision = DATA.revision();
            contextDirty = false;
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger("lus-equipment")
                    .warn("Cannot save equipment/pet cache", e);
        }
    }

    private static boolean context() {
        var client = Minecraft.getInstance();
        if (client.player == null
                || client.level == null
                || client.getConnection() == null
                || !OrbHudClient.onSkyblock()) {
            // A missing world/scoreboard is not evidence that observed equipment disappeared.
            return false;
        }
        load();
        var uuid = client.getUser().getProfileId();
        if (!uuid.equals(lastUserUuid)) {
            lastUserUuid = uuid;
            lastUserAccount = uuid.toString();
        }
        String nextAccount = lastUserAccount;
        if (connection != client.getConnection() || !account.equals(nextAccount)) joined();
        // A pending location packet must not temporarily switch Rift/Safari back to normal.
        if (AdventureLocation.skyblock() && !AdventureLocation.mode().isBlank()) {
            String nextRealm = EquipmentPetData.realm(AdventureLocation.mode());
            if (!realm.equals(nextRealm)) {
                realm = nextRealm;
                lastTabPet = "";
            }
        }
        DATA.activate(account, profile, realm, epoch);
        rememberContext();
        return true;
    }

    /**
     * Caller enables this for the equipment row or Pet Growth HUD. Four observations per second.
     */
    public static void tick() {
        if (++ticks % 5 != 0) return;
        if (!context()) return;
        var client = Minecraft.getInstance();
        observeTab();
        if (client.gui.screen() instanceof AbstractContainerScreen<?> screen
                && screen.getMenu() instanceof ChestMenu menu) {
            String title = EquipmentPetData.clean(screen.getTitle().getString());
            int count = Math.min(menu.slots.size(), menu.getRowCount() * 9);
            if (EquipmentPetData.equipmentMenu(title) || EquipmentPetData.petsMenu(title)) {
                String selected = account + "/" + profile + "/" + realm + "/" + epoch;
                boolean changed =
                        observedMenu != menu
                                || !observedContext.equals(selected)
                                || !observedTitle.equals(title)
                                || menuSnapshot.size() != count;
                if (!changed)
                    for (int i = 0; i < count; i++)
                        if (!ItemStack.matches(menuSnapshot.get(i), menu.getSlot(i).getItem())) {
                            changed = true;
                            break;
                        }
                if (!changed) return;
                List<ItemStack> items = new ArrayList<>(count);
                for (int i = 0; i < count; i++) items.add(menu.getSlot(i).getItem().copy());
                observedMenu = menu;
                observedTitle = title;
                observedContext = selected;
                menuSnapshot = items;
                menuParses++;
                observeMenu(title, items);
            }
        }
    }

    public static void onMessage(String message) {
        if (!context()) return;
        String id = EquipmentPetData.profileId(message);
        if (!id.isEmpty()) {
            if (!profile.equals(id)) lastTabPet = "";
            profile = id;
            DATA.activate(account, profile, realm, epoch);
            return;
        }
        observeProfileName(EquipmentPetData.profileName(message));
        // #if CHEAT
        if (dev.sanctuaryorbs.petalert.PetAlerts.enabled())
            dev.sanctuaryorbs.petalert.PetAlerts.message(
                    account + "/" + profile + "/" + realm + "/" + epoch, message);
        // #endif
        var signal = EquipmentPetData.chatPet(message);
        // A chat confirmation can arrive before the corresponding tab update. Do not replay the
        // unchanged old tab selection over it; only a changed tab value is another observation.
        if (signal != null) applyPetSignal(signal);
    }

    private static void observeProfileName(String name) {
        if (name.isEmpty()) return;
        if (!profileName.isEmpty() && !profileName.equals(name)) {
            profile = "";
            epoch = profileEpochs.computeIfAbsent(account + ":" + name, ignored -> ++nextEpoch);
            lastTabPet = "";
            DATA.activate(account, profile, realm, epoch);
        }
        profileName = name;
        profileEpochs.putIfAbsent(account + ":" + name, epoch);
    }

    private static void observeTab() {
        var client = Minecraft.getInstance();
        var players = client.getConnection().getOnlinePlayers();
        String selected = account + "/" + profile + "/" + realm + "/" + epoch;
        boolean changed =
                tabConnection != client.getConnection()
                        || tabWorld != client.level
                        || players.size() != tabRows.size()
                        || !tabContext.equals(selected);
        tabContext = selected;
        if (tabConnection != client.getConnection()) {
            tabRows.clear();
            tabConnection = client.getConnection();
        }
        tabWorld = client.level;
        for (var info : players) {
            var old = tabRows.get(info);
            var display = info.getTabListDisplayName();
            String team = info.getTeam() == null ? "" : info.getTeam().getName(),
                    name = info.getProfile().name();
            if (old == null
                    || old.order != info.getTabListOrder()
                    || old.mode != info.getGameMode()
                    || !old.team.equals(team)
                    || !old.name.equals(name)
                    || !java.util.Objects.equals(old.display, display)) {
                tabRows.put(
                        info,
                        new TabRow(
                                info.getTabListOrder(),
                                info.getGameMode(),
                                team,
                                name,
                                display == null ? null : display.copy()));
                changed = true;
            }
        }
        if (changed) {
            var present = new java.util.HashSet<>(players);
            tabRows.keySet().removeIf(info -> !present.contains(info));
        }
        // #if CHEAT
        changed |= dev.sanctuaryorbs.petalert.PetAlerts.needsBaseline();
        // #endif
        if (!changed) return;
        tabParses++;
        var lines = new ArrayList<String>();
        for (var info :
                client.getConnection().getOnlinePlayers().stream().sorted(TAB_ORDER).toList()) {
            if (info.getTabListDisplayName() == null) continue;
            String line = info.getTabListDisplayName().getString();
            lines.add(line);
            observeProfileName(EquipmentPetData.profileName(line));
        }
        var signal = EquipmentPetData.tabPet(lines);
        if (signal != null) {
            String key = signal.empty() ? "<empty>" : signal.name();
            if (!key.equals(lastTabPet)) {
                // Reappearing tab text confirms a name, not a change of UUID/skin. Keep the exact
                // menu-confirmed selection restored for this profile; explicit chat changes still
                // apply.
                if (signal.empty()
                        || !DATA.petKnown()
                        || !signal.name().equalsIgnoreCase(DATA.petName())) applyPetSignal(signal);
                lastTabPet = key;
            }
        }
        // #if CHEAT
        if (dev.sanctuaryorbs.petalert.PetAlerts.enabled()) {
            dev.sanctuaryorbs.petalert.PetAlerts.tab(
                    account + "/" + profile + "/" + realm + "/" + epoch, lines, activePetUuid());
        }
        // #endif
        observePetProgress(lines);
    }

    private static String activePetUuid() {
        var item = pet();
        if (item.isEmpty()) {
            cachedActivePetData = null;
            cachedActivePetUuid = "";
            return "";
        }
        var data = item.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        if (data == cachedActivePetData) return cachedActivePetUuid;
        cachedActivePetData = data;
        var active = describePet(item);
        cachedActivePetUuid = active == null ? "" : active.uuid();
        return cachedActivePetUuid;
    }

    private static void observePetProgress(List<String> lines) {
        var client = Minecraft.getInstance();
        var item = pet();
        var data = item.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        String info = data.copyTag().getStringOr("petInfo", "");
        var cached = PetProgress.parse(info);
        var seen =
                DATA.petKnown()
                        ? PetTabProgress.parse(lines, DATA.petName(), cached)
                        : PetProgress.unknown();
        String type =
                cached.known()
                        ? cached.type()
                        : PetProgress.itemLevel(info, item.getHoverName().getString()).type();
        var level =
                DATA.petKnown()
                        ? PetTabProgress.level(lines, DATA.petName(), type)
                        : PetProgress.unknownLevel();
        // Presentation-only observation. Never modifies or deletes the persistent real ItemStack.
        petXp =
                new PetXpObservation(
                        data,
                        client.getConnection(),
                        client.level,
                        account,
                        profile,
                        realm,
                        epoch,
                        seen,
                        level);
    }

    static PetProgress observedPetProgress(CustomData data) {
        var observation = petObservation(data);
        return observation == null ? PetProgress.unknown() : observation.progress;
    }

    static PetProgress.ObservedLevel observedPetLevel(CustomData data) {
        var observation = petObservation(data);
        return observation == null ? PetProgress.unknownLevel() : observation.level;
    }

    private static PetXpObservation petObservation(CustomData data) {
        var observation = petXp;
        var client = Minecraft.getInstance();
        return observation != null
                        && observation.itemData == data
                        && observation.connection == client.getConnection()
                        && observation.world == client.level
                        && observation.epoch == epoch
                        && observation.account.equals(account)
                        && observation.profile.equals(profile)
                        && observation.realm.equals(realm)
                ? observation
                : null;
    }

    private static void applyPetSignal(EquipmentPetData.PetSignal signal) {
        if (signal.empty()) DATA.noPet();
        else DATA.selectPet(signal.name());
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
            slots.add(
                    new EquipmentPetData.Slot(
                            i,
                            item.getHoverName().getString(),
                            item.isEmpty(),
                            item.is(Items.STAINED_GLASS_PANE.black()),
                            item.is(Items.DYE.lime())));
        }
        int[] selected = EquipmentPetData.equipmentSlots(title, slots);
        if (selected == null) return;
        for (int i = 0; i < 4; i++) {
            ItemStack item = items.get(selected[i]);
            DATA.equipment(
                    i,
                    EquipmentPetData.emptyEquipment(item.getHoverName().getString())
                            ? ItemStack.EMPTY
                            : item.copy());
        }
    }

    private static void observePets(List<ItemStack> items) {
        for (ItemStack item : items) {
            var pet = describePet(item);
            if (pet == null) continue;
            boolean active =
                    item.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines().stream()
                            .anyMatch(line ->
                                    EquipmentPetData.clean(line.getString())
                                            .equals("Click to despawn!"));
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
            return new EquipmentPetData.Pet(
                    name, type, value(info, "uuid"), value(info, "skin"), value(info, "tier"));
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static String value(com.google.gson.JsonObject object, String key) {
        return object.has(key) && !object.get(key).isJsonNull()
                ? object.get(key).getAsString()
                : "";
    }

    /** Returned snapshots belong to this cache; renderers must not mutate them. */
    public static ItemStack equipment(int index) {
        var item = DATA.equipment(index);
        return item == null ? ItemStack.EMPTY : item;
    }

    public static ItemStack pet() {
        var item = DATA.pet();
        return item == null ? ItemStack.EMPTY : item;
    }

    public static boolean equipmentKnown(int index) {
        return DATA.equipmentKnown(index);
    }

    public static boolean petKnown() {
        return DATA.petKnown();
    }

    public static String petName() {
        return DATA.petName();
    }
}
