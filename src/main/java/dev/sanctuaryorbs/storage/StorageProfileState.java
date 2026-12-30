package dev.sanctuaryorbs.storage;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.sanctuaryorbs.hud.EquipmentPetData;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Pure profile and cache-context state for Storage Overlay so profile-mode suffixes and island
 * warps never split or roll back a player's cached storage pages.
 */
public final class StorageProfileState {
    public record Transition(
            boolean contextChanged,
            boolean upgradeFromProvisional,
            boolean aliasChanged,
            String previousContext,
            String nextContext) {}

    private final Map<String, String> nameToId = new HashMap<>();
    private String account = "";
    private String profile = "";
    private String profileName = "";
    private String realm = "normal";
    private long session;

    public String account() {
        return account;
    }

    public String profile() {
        return profile;
    }

    public String profileName() {
        return profileName;
    }

    public String realm() {
        return realm;
    }

    public long session() {
        return session;
    }

    public String contextKey() {
        if (account.isBlank()) return "";
        return account + "/" + (profile.isBlank() ? "session:" + session : profile) + "/" + realm;
    }

    public String legacyNameContextKey() {
        if (account.isBlank() || !profile.startsWith("id:") || profileName.isBlank()) return "";
        return account + "/name:" + profileName + "/" + realm;
    }

    public void setRealm(String mode) {
        if (mode != null && !mode.isBlank()) {
            realm = EquipmentPetData.realm(mode);
        }
    }

    public void onReset() {
        profile = "";
        profileName = "";
        session++;
    }

    public void onConnectionChanged(String nextAccount) {
        account = nextAccount == null ? "" : nextAccount;
        profile = "";
        profileName = "";
        session++;
    }

    public void onWorldChanged() {
        // Keep confirmed profile/profileName across island warps because Hypixel does not re-send
        // "Profile ID:" on every warp.
        if (profile.isBlank()) {
            session++;
        }
    }

    public Transition onMessage(String rawText) {
        String prevCtx = contextKey();
        String prevProfile = profile;
        String prevName = profileName;
        String id = EquipmentPetData.profileId(rawText);
        String name = EquipmentPetData.profileName(rawText);
        boolean aliasChanged = false;

        if (!id.isBlank()) {
            String nextProfile = "id:" + id;
            if (!profileName.isBlank()) {
                aliasChanged = putAlias(profileName, nextProfile);
            }
            profile = nextProfile;
            String nextCtx = contextKey();
            boolean changed = !nextCtx.equals(prevCtx);
            boolean upgrade =
                    changed
                            && (prevProfile.isBlank()
                                    || (prevProfile.startsWith("name:")
                                            && prevName.equalsIgnoreCase(profileName)));
            return new Transition(changed, upgrade, aliasChanged, prevCtx, nextCtx);
        }

        if (!name.isBlank()) {
            boolean same = profileName.isBlank() || profileName.equalsIgnoreCase(name);
            profileName = name;
            if (same && profile.startsWith("id:")) {
                aliasChanged = putAlias(name, profile);
                return new Transition(false, false, aliasChanged, prevCtx, prevCtx);
            }
            String mapped = account.isBlank() ? null : nameToId.get(aliasKey(name));
            profile = mapped != null ? mapped : "name:" + name;
            String nextCtx = contextKey();
            boolean changed = !nextCtx.equals(prevCtx);
            boolean upgrade = changed && prevProfile.isBlank();
            return new Transition(changed, upgrade, aliasChanged, prevCtx, nextCtx);
        }

        return new Transition(false, false, false, prevCtx, prevCtx);
    }

    public JsonObject encodeAliases() {
        var json = new JsonObject();
        for (var e : nameToId.entrySet()) {
            json.addProperty(e.getKey(), e.getValue());
        }
        return json;
    }

    public void restoreAliases(JsonObject json) {
        if (json == null) return;
        for (var e : json.entrySet()) {
            JsonElement el = e.getValue();
            if (el != null && el.isJsonPrimitive() && el.getAsJsonPrimitive().isString()) {
                String val = el.getAsString();
                if (val.startsWith("id:") && val.length() > 3) {
                    nameToId.put(e.getKey(), val);
                }
            }
        }
    }

    private boolean putAlias(String normalizedName, String idProfile) {
        if (account.isBlank() || normalizedName.isBlank() || !idProfile.startsWith("id:")) {
            return false;
        }
        String key = aliasKey(normalizedName);
        String prev = nameToId.put(key, idProfile);
        return !idProfile.equals(prev);
    }

    private String aliasKey(String normalizedName) {
        return account + "/" + normalizedName.toLowerCase(Locale.ROOT);
    }
}
