package dev.sanctuaryorbs.hud;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import dev.sanctuaryorbs.core.SkyblockContext;

/** Passive menu rules adapted from Skyblocker 6.10.4 (LGPL-3.0); no menu actions or API queries. */
public final class EquipmentPetData<T> {
    private static final Pattern EQUIPMENT =
            Pattern.compile("^(?:Stats & Equipment|(?:\\(\\d+/\\d+\\) )?Loadouts)$");
    private static final Pattern SETS = Pattern.compile("^(?:\\(\\d+/\\d+\\) )?Equipment Sets$");
    private static final Pattern PET_NAME = Pattern.compile("^\\[Lvl \\d+] (.+?)(?: ✦)?$");
    private static final Pattern AUTO_PET =
            Pattern.compile("^Autopet equipped your \\[Lvl \\d+] (.+?)(?: ✦)?! VIEW RULE$");
    private static final Pattern PROFILE_ID =
            Pattern.compile(
                    "^Profile ID:"
                        + " ([0-9a-fA-F]{32}|[0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12})$");
    private static final Pattern PROFILE_MODE_SUFFIX =
            Pattern.compile("(?i)\\s*\\((?:co-op|coop|ironman|stranded|bingo)\\)\\s*$");
    private static final Pattern PROFILE_ICON_SUFFIX = Pattern.compile("[\\s\u2672\u2600\u24b7\ud83c\udfb2\u2726]+$");

    public record Slot(int index, String name, boolean absent, boolean filler, boolean selected) {}

    public record Pet(String name, String type, String uuid, String skin, String tier) {
        String key() {
            return !uuid.isBlank() ? uuid : type + ":" + tier + ":" + skin + ":" + clean(name);
        }
    }

    public record PetSignal(String name, boolean empty) {}

    private record Identity(String account, String profile, String realm, long epoch) {}

    private record CachedPet<T>(Pet pet, T item) {}

    private static final class Snapshot<T> {
        final List<T> equipment = new ArrayList<>(java.util.Collections.nCopies(4, null));
        final boolean[] known = new boolean[4];
        final LinkedHashMap<String, CachedPet<T>> pets = new LinkedHashMap<>();
        T pet;
        String petName = "";
        boolean petKnown;
        boolean petConfirmedByMenu;
    }

    private final Map<Identity, Snapshot<T>> confirmed = new HashMap<>();
    private Identity identity;
    private long epoch;
    private Snapshot<T> current = new Snapshot<>();
    private final java.util.function.BiPredicate<T, T> sameItem;
    private long revision;

    public EquipmentPetData() {
        this(Objects::equals);
    }

    public EquipmentPetData(java.util.function.BiPredicate<T, T> sameItem) {
        this.sameItem = sameItem;
    }

    public long revision() {
        return revision;
    }

    private boolean equalItem(T a, T b) {
        return a == b || a != null && b != null && sameItem.test(a, b);
    }

    /**
     * Full snapshots, including unknown/empty distinction and all observed pet UUIDs. No eviction.
     */
    public com.google.gson.JsonArray encode(
            java.util.function.Function<T, com.google.gson.JsonElement> encode) {
        var entries = new com.google.gson.JsonArray();
        var gson = new com.google.gson.Gson();
        for (var entry : confirmed.entrySet()) {
            var json = new com.google.gson.JsonObject();
            var s = entry.getValue();
            json.add("identity", gson.toJsonTree(entry.getKey()));
            var equipment = new com.google.gson.JsonArray();
            for (int i = 0; i < 4; i++)
                equipment.add(
                        s.known[i]
                                ? encode.apply(s.equipment.get(i))
                                : com.google.gson.JsonNull.INSTANCE);
            json.add("equipment", equipment);
            var pets = new com.google.gson.JsonArray();
            for (var p : s.pets.values()) {
                var value = new com.google.gson.JsonObject();
                value.add("pet", gson.toJsonTree(p.pet));
                value.add("item", encode.apply(p.item));
                pets.add(value);
            }
            json.add("pets", pets);
            json.addProperty("petName", s.petName);
            json.addProperty("petKnown", s.petKnown);
            json.addProperty("petConfirmedByMenu", s.petConfirmedByMenu);
            if (s.pet != null) json.add("activePet", encode.apply(s.pet));
            entries.add(json);
        }
        return entries;
    }

    public void restore(
            com.google.gson.JsonArray entries,
            java.util.function.Function<com.google.gson.JsonElement, T> decode) {
        var gson = new com.google.gson.Gson();
        for (var element : entries) {
            var json = element.getAsJsonObject();
            var id = gson.fromJson(json.get("identity"), Identity.class);
            var s = new Snapshot<T>();
            var equipment = json.getAsJsonArray("equipment");
            for (int i = 0; i < 4; i++)
                if (!equipment.get(i).isJsonNull()) {
                    s.known[i] = true;
                    s.equipment.set(i, decode.apply(equipment.get(i)));
                }
            for (var value : json.getAsJsonArray("pets")) {
                var p = value.getAsJsonObject();
                var pet = gson.fromJson(p.get("pet"), Pet.class);
                s.pets.put(pet.key(), new CachedPet<>(pet, decode.apply(p.get("item"))));
            }
            s.petName = json.get("petName").getAsString();
            s.petKnown = json.get("petKnown").getAsBoolean();
            s.petConfirmedByMenu = json.get("petConfirmedByMenu").getAsBoolean();
            if (json.has("activePet")) s.pet = decode.apply(json.get("activePet"));
            confirmed.put(id, s);
        }
    }

    public static String clean(String value) {
        return SkyblockContext.stripFormatting(value).replace('\u00a0', ' ').strip();
    }

    public static String realm(String mode) {
        if ("rift".equals(mode)) return "rift";
        if ("safari".equals(mode)) return "safari";
        return "normal";
    }

    public static boolean equipmentMenu(String title) {
        return EQUIPMENT.matcher(clean(title)).matches() || SETS.matcher(clean(title)).matches();
    }

    public static boolean petsMenu(String title) {
        return clean(title).matches("^(?:\\(\\d+/\\d+\\) )?Pets(?: \\(\\d+/\\d+\\))?$");
    }

    public static boolean emptyEquipment(String name) {
        String value = clean(name).toLowerCase(Locale.ROOT);
        return value.startsWith("empty") || value.startsWith("slot ");
    }

    /** Returns four confirmed menu positions, or null while a menu is incomplete/unrecognised. */
    public static int[] equipmentSlots(String title, List<Slot> slots) {
        title = clean(title);
        int column = 1;
        if (SETS.matcher(title).matches()) {
            var selected =
                    slots.stream().filter(s -> s.index > 35 && s.index < 45 && s.selected).toList();
            if (selected.size() != 1) return null;
            column = selected.getFirst().index % 9;
        } else if (!EQUIPMENT.matcher(title).matches()) return null;
        int target = column;
        var columnSlots =
                slots.stream()
                        .filter(s -> s.index % 9 == target && !s.filler)
                        .sorted(java.util.Comparator.comparingInt(Slot::index))
                        .toList();
        if (columnSlots.size() < 4) return null;
        int[] result = new int[4];
        for (int i = 0; i < 4; i++) {
            Slot slot = columnSlots.get(i);
            // Air before the server has sent this menu is unknown, not an empty equipped slot.
            if (slot.absent) return null;
            result[i] = slot.index;
        }
        return result;
    }

    public static String petDisplayName(String display) {
        var matcher = PET_NAME.matcher(clean(display));
        return matcher.matches() ? matcher.group(1).strip() : "";
    }

    public static String profileId(String message) {
        var matcher = PROFILE_ID.matcher(clean(message));
        return matcher.matches() ? matcher.group(1).replace("-", "").toLowerCase(Locale.ROOT) : "";
    }

    public static String normalizeProfileName(String raw) {
        if (raw == null) return "";
        String value = clean(raw);
        while (!value.isEmpty()) {
            String next = PROFILE_MODE_SUFFIX.matcher(value).replaceAll("");
            next = PROFILE_ICON_SUFFIX.matcher(next).replaceAll("").strip();
            if (next.equals(value)) break;
            value = next;
        }
        return value;
    }

    public static String profileName(String message) {
        String text = clean(message);
        for (String prefix : List.of("Profile: ", "You are playing on profile: ")) {
            if (text.startsWith(prefix)) return normalizeProfileName(text.substring(prefix.length()));
        }
        return "";
    }

    public static PetSignal chatPet(String message) {
        String text = clean(message);
        var auto = AUTO_PET.matcher(text);
        if (auto.matches()) return new PetSignal(auto.group(1).strip(), false);
        if (text.startsWith("You summoned your ") && text.endsWith("!")) {
            return new PetSignal(
                    text.substring(18, text.length() - 1)
                            .replaceFirst("^\\[Lvl \\d+] ", "")
                            .replaceFirst(" ✦$", ""),
                    false);
        }
        if (text.startsWith("You despawned your ") && text.endsWith("!"))
            return new PetSignal("", true);
        return null;
    }

    /** Only inspect the Pet widget; arbitrary player names resembling pets are never consumed. */
    public static PetSignal tabPet(List<String> orderedLines) {
        boolean inPet = false;
        for (String raw : orderedLines) {
            String line = clean(raw);
            if (line.equals("Pet") || line.startsWith("Pet:")) {
                inPet = true;
                if (line.startsWith("Pet:")) line = line.substring(4).strip();
                else continue;
            } else if (inPet && (line.isEmpty() || line.contains(":"))) inPet = false;
            if (!inPet) continue;
            String name = petDisplayName(line);
            if (!name.isBlank()) return new PetSignal(name, false);
            if (List.of(
                            "No pet equipped",
                            "No pet equipped!",
                            "No Pet",
                            "None",
                            "No pet summoned",
                            "No pet summoned!")
                    .contains(line)) return new PetSignal("", true);
        }
        return null;
    }

    /** Unknown profiles have separate observation identities; every snapshot is retained. */
    public void activate(String account, String profile, String realm, long profileEpoch) {
        Identity next = new Identity(account, profile, realm, profile.isEmpty() ? profileEpoch : 0);
        if (Objects.equals(identity, next) && epoch == profileEpoch) return;
        boolean confirmCurrent =
                identity != null
                        && identity.profile.isEmpty()
                        && !profile.isEmpty()
                        && identity.account.equals(account)
                        && identity.realm.equals(realm)
                        && epoch == profileEpoch;
        Snapshot<T> previous = current;
        current = confirmed.computeIfAbsent(next, ignored -> new Snapshot<>());
        if (confirmCurrent) {
            for (int i = 0; i < 4; i++)
                if (previous.known[i]) {
                    current.known[i] = true;
                    current.equipment.set(i, previous.equipment.get(i));
                }
            current.pets.putAll(previous.pets);
            if (previous.petKnown || !previous.petName.isEmpty()) {
                current.pet = previous.pet;
                current.petName = previous.petName;
                current.petKnown = previous.petKnown;
                current.petConfirmedByMenu = previous.petConfirmedByMenu;
            }
            if (!current.petKnown && !current.petName.isEmpty()) selectPet(current.petName);
            confirmed.put(
                    identity,
                    current); // Keep the provisional profile as an alias, not a stale copy.
        }
        identity = next;
        epoch = profileEpoch;
        revision++;
    }

    public void equipment(int slot, T item) {
        if (!current.known[slot] || !equalItem(current.equipment.get(slot), item)) revision++;
        current.equipment.set(slot, item);
        current.known[slot] = true;
    }

    public T equipment(int slot) {
        return current.equipment.get(slot);
    }

    public boolean equipmentKnown(int slot) {
        return current.known[slot];
    }

    public void observePet(Pet pet, T item, boolean active) {
        var old = current.pets.get(pet.key());
        if (old == null || !old.pet.equals(pet) || !equalItem(old.item, item)) revision++;
        current.pets.put(pet.key(), new CachedPet<>(pet, item));
        if (active) {
            if (!current.petKnown || !current.petConfirmedByMenu || !equalItem(current.pet, item))
                revision++;
            current.pet = item;
            current.petName = pet.name;
            current.petKnown = true;
            current.petConfirmedByMenu = true;
        } else if (!current.petConfirmedByMenu && sameName(current.petName, pet.name))
            selectPet(current.petName);
    }

    private static boolean sameName(String one, String two) {
        return !one.isEmpty() && clean(one).equalsIgnoreCase(clean(two));
    }

    public void selectPet(String name) {
        if (!current.petName.equals(name) || current.petKnown || current.petConfirmedByMenu)
            revision++;
        current.pet = null;
        current.petKnown = false;
        current.petName = name;
        current.petConfirmedByMenu = false;
        var candidates =
                current.pets.values().stream().filter(p -> sameName(p.pet.name, name)).toList();
        // Different UUIDs/skins of the same pet cannot be disambiguated by an Autopet name alone.
        if (candidates.size() == 1) {
            current.pet = candidates.getFirst().item;
            current.petKnown = true;
        }
    }

    public void noPet() {
        if (current.pet != null || !current.petName.isEmpty() || !current.petKnown) revision++;
        current.pet = null;
        current.petName = "";
        current.petKnown = true;
        current.petConfirmedByMenu = false;
    }

    public T pet() {
        return current.pet;
    }

    public String petName() {
        return current.petName;
    }

    public boolean petKnown() {
        return current.petKnown;
    }
}
