package dev.sanctuaryorbs.adventure;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.slf4j.LoggerFactory;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.core.AdventureLocation;
import dev.sanctuaryorbs.core.BuildEdition;
import dev.sanctuaryorbs.ui.UiText;

/**
 * Dual-channel Hoppity Egg ESP: - Scans ArmorStand player heads and loaded SkullBlockEntity blocks
 * (vanilla player_head). - Matches known/custom skin texture hashes AND proximity to the 228
 * built-in island coordinates. - Cheat edition: through-walls waypoints, tracers, and optional
 * island preset navigation. - Legit edition: unobstructed line-of-sight live egg highlights only
 * (no presets, no tracers).
 */
public final class HoppityEggs {
    private static final double PRESET_MATCH_RADIUS = 1.1;
    private static final double FOUND_CLEAR_RADIUS = 8.0;
    private static final int SKULL_CHUNK_RADIUS = 3;

    private static final Map<String, List<HoppityEggIdentity.Preset>> EMPTY_PRESETS = Map.of();
    private static Map<String, List<HoppityEggIdentity.Preset>> presets;
    private static final Map<String, String> TEXTURE_HASH_CACHE =
            new LinkedHashMap<>(256, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
                    return size() > 512;
                }
            };
    private static final Map<String, ObservedEgg> observed = new LinkedHashMap<>();
    private static final Map<UUID, Vec3> lastStandPos = new HashMap<>();
    private static final Set<String> foundPresets = new HashSet<>();
    private static final HoppityEggIdentity.CritTracker critTracker =
            new HoppityEggIdentity.CritTracker();
    private static int ticks;
    private static boolean active;

    private record ObservedEgg(String key, String label, Vec3 pos, boolean visible) {}

    private HoppityEggs() {}

    public static boolean isActive() {
        return active && OrbHudClient.config != null && OrbHudClient.config.hoppity.enabled;
    }

    static Map<String, List<HoppityEggIdentity.Preset>> presets() {
        if (presets == null) {
            try (InputStream in =
                    HoppityEggs.class.getResourceAsStream(
                            "/assets/sanctuary_orbs/hoppity_eggs.json")) {
                if (in != null) {
                    presets =
                            HoppityEggIdentity.loadPresets(
                                    new String(in.readAllBytes(), StandardCharsets.UTF_8));
                } else {
                    presets = Map.of();
                }
            } catch (Exception e) {
                LoggerFactory.getLogger("lus-hoppity").warn("Cannot load hoppity_eggs.json", e);
                presets = Map.of();
            }
        }
        return presets;
    }

    public static void reset() {
        observed.clear();
        lastStandPos.clear();
        foundPresets.clear();
        critTracker.clear();
        ticks = 0;
        active = false;
    }

    public static void clearFound() {
        var mc = Minecraft.getInstance();
        foundPresets.clear();
        critTracker.clear();
        if (mc != null && mc.player != null) {
            mc.player.sendSystemMessage(UiText.of("hoppity.cleared"));
        }
    }

    public static void addCustomHash(String rawHash) {
        var mc = Minecraft.getInstance();
        String h = rawHash == null ? "" : rawHash.strip().toLowerCase(Locale.ROOT);
        if (h.isEmpty()) return;
        var list = OrbHudClient.config.hoppity.customHashes;
        if (!list.contains(h)) {
            list.add(h);
            OrbHudClient.config.save();
        }
        if (mc != null && mc.player != null) {
            mc.player.sendSystemMessage(UiText.of("hoppity.hash_added", h));
        }
    }

    public static void onMessage(String raw) {
        var cfg = OrbHudClient.config.hoppity;
        if (!cfg.enabled) return;
        var kind = HoppityEggIdentity.parseChat(raw);
        if (kind == HoppityEggIdentity.ChatEventKind.NONE) return;
        String type = HoppityEggIdentity.extractEggType(raw);
        if (kind == HoppityEggIdentity.ChatEventKind.SPAWNED) {
            if (cfg.alerts) {
                AdventureFeatures.message("hoppity.spawned", type);
            }
            return;
        }
        if (kind == HoppityEggIdentity.ChatEventKind.FOUND) {
            var mc = Minecraft.getInstance();
            if (mc.player == null) return;
            Vec3 p = mc.player.position();
            var it = observed.entrySet().iterator();
            while (it.hasNext()) {
                var e = it.next();
                if (e.getValue().pos().distanceTo(p) <= FOUND_CLEAR_RADIUS) {
                    critTracker.markClaimed(e.getKey());
                    it.remove();
                }
            }
            String island = HoppityEggIdentity.islandKey(AdventureLocation.mode());
            var islandPresets = presets().getOrDefault(island, List.of());
            var nearest =
                    HoppityEggIdentity.nearestPreset(
                            islandPresets, p.x, p.y, p.z, FOUND_CLEAR_RADIUS);
            if (nearest != null) {
                foundPresets.add(island + ":" + nearest.id());
            }
        }
    }

    public static void onCritParticle(double x, double y, double z, int count) {
        if (!isActive() || observed.isEmpty()) return;
        long now = System.currentTimeMillis();
        var it = observed.entrySet().iterator();
        while (it.hasNext()) {
            ObservedEgg egg = it.next().getValue();
            if (!HoppityEggIdentity.isCritNearEgg(egg.pos().x, egg.pos().y, egg.pos().z, x, y, z))
                continue;
            if (critTracker.record(egg.key(), count, now)) {
                it.remove();
                if (egg.key().startsWith("preset:")) {
                    foundPresets.add(egg.key().substring("preset:".length()));
                }
            }
        }
    }

    public static void tick() {
        var mc = Minecraft.getInstance();
        var cfg = OrbHudClient.config.hoppity;
        if (!cfg.enabled
                || mc.level == null
                || mc.player == null
                || !AdventureLocation.skyblock()) {
            if (active) reset();
            return;
        }
        active = true;
        if (++ticks % 5 != 0) return;

        critTracker.prune(System.currentTimeMillis());
        String island = HoppityEggIdentity.islandKey(AdventureLocation.mode());
        var islandPresets = presets().getOrDefault(island, List.of());
        var next = new LinkedHashMap<String, ObservedEgg>();

        // Pre-collect excluded nameplate positions (Power Orbs, Flares, Player Pets, combat mobs)
        List<Vec3> excludedPlates = new ArrayList<>();
        Set<UUID> seenStands = new HashSet<>();
        for (var entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof ArmorStand stand) || !stand.hasCustomName()) continue;
            var name = stand.getCustomName();
            if (name != null && HoppityEggIdentity.isExcludedNameplate(name.getString())) {
                excludedPlates.add(stand.position());
            }
        }

        // Channel 1: Stationary invisible ArmorStand wearing textured PLAYER_HEAD (not Power Orb /
        // Pet / NPC)
        for (var entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof ArmorStand stand)) continue;
            ItemStack head = stand.getItemBySlot(EquipmentSlot.HEAD);
            if (!head.is(Items.PLAYER_HEAD)) continue;
            String hash = extractProfileHash(head.get(DataComponents.PROFILE));
            if (hash.isEmpty() || HoppityEggIdentity.isExcludedHash(hash)) continue;
            if (!stand.isInvisible() || hasOtherEquipment(stand)) continue;
            if (stand.hasCustomName()
                    && stand.getCustomName() != null
                    && HoppityEggIdentity.isExcludedNameplate(stand.getCustomName().getString()))
                continue;
            Vec3 feetPos = stand.position();
            UUID id = stand.getUUID();
            seenStands.add(id);
            Vec3 prev = lastStandPos.put(id, feetPos);
            if (movedHorizontally(stand, prev, feetPos)) continue;
            if (hasExcludedPlateAbove(excludedPlates, feetPos)) continue;
            Vec3 headPos = headPosition(stand);
            boolean hashMatch = HoppityEggIdentity.isEggHash(hash, cfg.customHashes);
            var near =
                    HoppityEggIdentity.nearestPreset(
                            islandPresets, headPos.x, headPos.y, headPos.z, PRESET_MATCH_RADIUS);
            if (!hashMatch && near == null) continue;
            if (near != null && foundPresets.contains(island + ":" + near.id())) continue;
            String key = near != null ? "preset:" + island + ":" + near.id() : "as:" + id;
            if (critTracker.isClaimed(key)) continue;
            boolean vis = BuildEdition.CHEAT || TargetVisibility.visiblePos(headPos);
            if (!vis) continue;
            Vec3 markPos = new Vec3(headPos.x, Math.floor(headPos.y), headPos.z);
            String label =
                    near != null
                            ? HoppityEggIdentity.prettyPresetName(near.id())
                            : UiText.of("hoppity.egg").getString();
            putCloser(next, key, label, markPos, near);
        }
        lastStandPos.keySet().retainAll(seenStands);

        // Channel 2: Textured PLAYER_HEAD / PLAYER_WALL_HEAD SkullBlockEntity only (ignores
        // skeleton/zombie/wither skulls)
        int pcx = mc.player.blockPosition().getX() >> 4;
        int pcz = mc.player.blockPosition().getZ() >> 4;
        for (int dx = -SKULL_CHUNK_RADIUS; dx <= SKULL_CHUNK_RADIUS; dx++) {
            for (int dz = -SKULL_CHUNK_RADIUS; dz <= SKULL_CHUNK_RADIUS; dz++) {
                if (!mc.level.hasChunk(pcx + dx, pcz + dz)) continue;
                var chunk = mc.level.getChunk(pcx + dx, pcz + dz);
                for (var be : chunk.getBlockEntities().values()) {
                    if (!(be instanceof SkullBlockEntity skull)) continue;
                    var state = skull.getBlockState();
                    if (!state.is(Blocks.PLAYER_HEAD) && !state.is(Blocks.PLAYER_WALL_HEAD))
                        continue;
                    String hash = extractProfileHash(skull.getOwnerProfile());
                    if (hash.isEmpty()) continue;
                    BlockPos bp = skull.getBlockPos();
                    Vec3 pos = new Vec3(bp.getX() + 0.5, bp.getY(), bp.getZ() + 0.5);
                    boolean hashMatch = HoppityEggIdentity.isEggHash(hash, cfg.customHashes);
                    var near =
                            HoppityEggIdentity.nearestPreset(
                                    islandPresets, pos.x, pos.y, pos.z, PRESET_MATCH_RADIUS);
                    if (!hashMatch && near == null) continue;
                    if (near != null && foundPresets.contains(island + ":" + near.id())) continue;
                    String key =
                            near != null
                                    ? "preset:" + island + ":" + near.id()
                                    : "sk:" + bp.getX() + ":" + bp.getY() + ":" + bp.getZ();
                    if (critTracker.isClaimed(key)) continue;
                    boolean vis =
                            BuildEdition.CHEAT || TargetVisibility.visiblePos(pos.add(0, 0.35, 0));
                    if (!vis) continue;
                    String label =
                            near != null
                                    ? HoppityEggIdentity.prettyPresetName(near.id())
                                    : UiText.of("hoppity.egg").getString();
                    putCloser(next, key, label, pos, near);
                }
            }
        }

        observed.clear();
        observed.putAll(next);
    }

    private static Vec3 headPosition(ArmorStand stand) {
        return new Vec3(
                stand.getX(),
                HoppityEggIdentity.armorStandHeadY(stand.getY(), stand.isSmall()),
                stand.getZ());
    }

    private static boolean hasOtherEquipment(ArmorStand stand) {
        return !stand.getItemBySlot(EquipmentSlot.CHEST).isEmpty()
                || !stand.getItemBySlot(EquipmentSlot.LEGS).isEmpty()
                || !stand.getItemBySlot(EquipmentSlot.FEET).isEmpty();
    }

    /**
     * Real Hoppity Chocolate Eggs bob vertically on Y; only reject horizontal movement (e.g. Pets).
     */
    private static boolean movedHorizontally(ArmorStand stand, Vec3 prev, Vec3 pos) {
        if (Math.abs(stand.getX() - stand.xOld) > 1e-3
                || Math.abs(stand.getZ() - stand.zOld) > 1e-3) {
            return true;
        }
        if (prev == null) return false;
        double dx = pos.x - prev.x;
        double dz = pos.z - prev.z;
        return dx * dx + dz * dz > 0.04;
    }

    private static boolean hasExcludedPlateAbove(List<Vec3> plates, Vec3 pos) {
        for (Vec3 p : plates) {
            double dx = p.x - pos.x;
            double dz = p.z - pos.z;
            double dy = p.y - pos.y;
            if (dx * dx + dz * dz <= 0.64 && dy >= -0.2 && dy <= 2.6) {
                return true;
            }
        }
        return false;
    }

    private static void putCloser(
            Map<String, ObservedEgg> next,
            String key,
            String label,
            Vec3 pos,
            HoppityEggIdentity.Preset near) {
        if (near != null) {
            var existing = next.get(key);
            if (existing != null
                    && near.distanceTo(existing.pos().x, existing.pos().y, existing.pos().z)
                            <= near.distanceTo(pos.x, pos.y, pos.z)) {
                return;
            }
        }
        next.put(key, new ObservedEgg(key, label, pos, true));
    }

    public static List<LocalWaypoint> waypoints() {
        var cfg = OrbHudClient.config.hoppity;
        if (!cfg.enabled || !active) return List.of();
        int argb = cfg.color | 0xff000000;
        var result = new ArrayList<LocalWaypoint>();
        boolean useTracer = BuildEdition.CHEAT && cfg.tracers;
        for (var egg : observed.values()) {
            result.add(
                    new LocalWaypoint(
                            egg.pos(), egg.label(), argb, useTracer, cfg.distance, false));
        }
        // #if CHEAT
        if (cfg.showPresets) {
            String island = HoppityEggIdentity.islandKey(AdventureLocation.mode());
            int presetColor = (cfg.color & 0x00ffffff) | 0x99000000;
            for (var p : presets().getOrDefault(island, List.of())) {
                if (foundPresets.contains(island + ":" + p.id())) continue;
                Vec3 pos = new Vec3(p.x() + 0.5, p.y(), p.z() + 0.5);
                boolean covered = false;
                for (var egg : observed.values()) {
                    if (egg.pos().distanceTo(pos) <= PRESET_MATCH_RADIUS) {
                        covered = true;
                        break;
                    }
                }
                if (covered) continue;
                result.add(
                        new LocalWaypoint(
                                pos,
                                HoppityEggIdentity.prettyPresetName(p.id()),
                                presetColor,
                                false,
                                cfg.distance,
                                false));
            }
        }
        // #endif
        return result;
    }

    public static String status() {
        var cfg = OrbHudClient.config.hoppity;
        if (!cfg.enabled) return UiText.of("adventure.disabled").getString();
        if (!active) return UiText.of("adventure.wrong_area").getString();
        String island = HoppityEggIdentity.islandKey(AdventureLocation.mode());
        int totalPresets = presets().getOrDefault(island, List.of()).size();
        return UiText.of("hoppity.status_value", observed.size(), totalPresets).getString();
    }

    public static void scanNearby() {
        var mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null) return;
        Vec3 playerPos = mc.player.position();
        String island = HoppityEggIdentity.islandKey(AdventureLocation.mode());
        var islandPresets = presets().getOrDefault(island, List.of());
        var cfg = OrbHudClient.config.hoppity;
        int count = 0;

        List<Vec3> excludedPlates = new ArrayList<>();
        for (var entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof ArmorStand stand) || !stand.hasCustomName()) continue;
            var name = stand.getCustomName();
            if (name != null && HoppityEggIdentity.isExcludedNameplate(name.getString())) {
                excludedPlates.add(stand.position());
            }
        }

        for (var entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof ArmorStand stand)) continue;
            if (stand.position().distanceTo(playerPos) > 16.0) continue;
            ItemStack head = stand.getItemBySlot(EquipmentSlot.HEAD);
            if (!head.is(Items.PLAYER_HEAD)) continue;
            String hash = extractProfileHash(head.get(DataComponents.PROFILE));
            Vec3 headPos = headPosition(stand);
            var near =
                    HoppityEggIdentity.nearestPreset(
                            islandPresets, headPos.x, headPos.y, headPos.z, PRESET_MATCH_RADIUS);
            boolean hashMatch = HoppityEggIdentity.isEggHash(hash, cfg.customHashes);
            boolean exclHash = HoppityEggIdentity.isExcludedHash(hash);
            boolean moving =
                    movedHorizontally(stand, lastStandPos.get(stand.getUUID()), stand.position());
            boolean plateAbove = hasExcludedPlateAbove(excludedPlates, stand.position());
            boolean exclEquip = !stand.isInvisible() || hasOtherEquipment(stand);
            String key =
                    near != null ? "preset:" + island + ":" + near.id() : "as:" + stand.getUUID();
            boolean claimed =
                    critTracker.isClaimed(key)
                            || (near != null && foundPresets.contains(island + ":" + near.id()));
            String reason =
                    exclHash
                            ? "excl=hash"
                            : plateAbove
                                    ? "excl=plate"
                                    : moving
                                            ? "excl=moving"
                                            : exclEquip
                                                    ? "excl=equip"
                                                    : claimed ? "excl=claimed" : "";
            count++;
            mc.player.sendSystemMessage(
                    Component.literal(
                            String.format(
                                    "§e[Hoppity] AS [%d,%d,%d] head=[%d,%d,%d] hash=%s preset=%s"
                                        + " match=%s%s",
                                    stand.getBlockX(),
                                    stand.getBlockY(),
                                    stand.getBlockZ(),
                                    (int) Math.floor(headPos.x),
                                    (int) Math.floor(headPos.y),
                                    (int) Math.floor(headPos.z),
                                    hash.isEmpty() ? "(none)" : hash,
                                    near != null ? near.id() : "-",
                                    reason.isEmpty() && (hashMatch || near != null),
                                    reason.isEmpty() ? "" : " " + reason)));
        }

        int pcx = mc.player.blockPosition().getX() >> 4;
        int pcz = mc.player.blockPosition().getZ() >> 4;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (!mc.level.hasChunk(pcx + dx, pcz + dz)) continue;
                var chunk = mc.level.getChunk(pcx + dx, pcz + dz);
                for (var be : chunk.getBlockEntities().values()) {
                    if (!(be instanceof SkullBlockEntity skull)) continue;
                    var blockState = skull.getBlockState();
                    if (!blockState.is(Blocks.PLAYER_HEAD)
                            && !blockState.is(Blocks.PLAYER_WALL_HEAD)) continue;
                    BlockPos bp = skull.getBlockPos();
                    Vec3 pos = new Vec3(bp.getX() + 0.5, bp.getY(), bp.getZ() + 0.5);
                    if (pos.distanceTo(playerPos) > 16.0) continue;
                    String hash = extractProfileHash(skull.getOwnerProfile());
                    var near =
                            HoppityEggIdentity.nearestPreset(
                                    islandPresets, pos.x, pos.y, pos.z, PRESET_MATCH_RADIUS);
                    boolean hashMatch = HoppityEggIdentity.isEggHash(hash, cfg.customHashes);
                    String key =
                            near != null
                                    ? "preset:" + island + ":" + near.id()
                                    : "sk:" + bp.getX() + ":" + bp.getY() + ":" + bp.getZ();
                    boolean claimed =
                            critTracker.isClaimed(key)
                                    || (near != null
                                            && foundPresets.contains(island + ":" + near.id()));
                    String reason = claimed ? "excl=claimed" : "";
                    count++;
                    mc.player.sendSystemMessage(
                            Component.literal(
                                    String.format(
                                            "§b[Hoppity] SKULL [%d,%d,%d] hash=%s preset=%s"
                                                + " match=%s%s",
                                            bp.getX(),
                                            bp.getY(),
                                            bp.getZ(),
                                            hash.isEmpty() ? "(none)" : hash,
                                            near != null ? near.id() : "-",
                                            reason.isEmpty() && (hashMatch || near != null),
                                            reason.isEmpty() ? "" : " " + reason)));
                }
            }
        }
        mc.player.sendSystemMessage(
                UiText.of(
                        "hoppity.scan_done",
                        count,
                        island.isEmpty() ? AdventureLocation.mode() : island));
    }

    private static String extractProfileHash(ResolvableProfile profile) {
        if (profile == null) return "";
        try {
            var props = profile.partialProfile().properties().get("textures");
            for (var prop : props) {
                String val = prop.value();
                if (val == null || val.isEmpty()) continue;
                String hash = TEXTURE_HASH_CACHE.get(val);
                if (hash == null) {
                    hash = HoppityEggIdentity.extractTextureHash(val);
                    TEXTURE_HASH_CACHE.put(val, hash);
                }
                if (!hash.isEmpty()) return hash;
            }
        } catch (Exception ignored) {
        }
        return "";
    }
}
