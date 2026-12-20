package dev.sanctuaryorbs;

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

/**
 * Dual-channel Hoppity Egg ESP:
 * - Scans ArmorStand player heads and loaded SkullBlockEntity blocks (vanilla player_head).
 * - Matches known/custom skin texture hashes AND proximity to the 228 built-in island coordinates.
 * - Cheat edition: through-walls waypoints, tracers, and optional island preset navigation.
 * - Legit edition: unobstructed line-of-sight live egg highlights only (no presets, no tracers).
 */
public final class HoppityEggs {
    private static final double PRESET_MATCH_RADIUS = 1.1;
    private static final double FOUND_CLEAR_RADIUS = 8.0;
    private static final int SKULL_CHUNK_RADIUS = 3;

    private static Map<String, List<HoppityEggIdentity.Preset>> presets;
    private static final Map<String, ObservedEgg> observed = new LinkedHashMap<>();
    private static final Set<String> foundPresets = new HashSet<>();
    private static int ticks;
    private static boolean active;

    private record ObservedEgg(String key, String label, Vec3 pos, boolean visible) {}

    private HoppityEggs() {}

    static Map<String, List<HoppityEggIdentity.Preset>> presets() {
        if (presets == null) {
            try (InputStream in = HoppityEggs.class.getResourceAsStream("/assets/sanctuary_orbs/hoppity_eggs.json")) {
                if (in != null) {
                    presets = HoppityEggIdentity.loadPresets(new String(in.readAllBytes(), StandardCharsets.UTF_8));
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
        foundPresets.clear();
        ticks = 0;
        active = false;
    }

    public static void clearFound(Minecraft mc) {
        foundPresets.clear();
        if (mc != null && mc.player != null) {
            mc.player.sendSystemMessage(UiText.of("hoppity.cleared"));
        }
    }

    public static void addCustomHash(Minecraft mc, String rawHash) {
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
            observed.entrySet().removeIf(e -> e.getValue().pos().distanceTo(p) <= FOUND_CLEAR_RADIUS);
            String island = HoppityEggIdentity.islandKey(AdventureLocation.mode());
            var islandPresets = presets().getOrDefault(island, List.of());
            var nearest = HoppityEggIdentity.nearestPreset(islandPresets, p.x, p.y, p.z, FOUND_CLEAR_RADIUS);
            if (nearest != null) {
                foundPresets.add(island + ":" + nearest.id());
            }
        }
    }

    public static void tick(Minecraft mc) {
        var cfg = OrbHudClient.config.hoppity;
        if (!cfg.enabled || mc.level == null || mc.player == null || !AdventureLocation.skyblock()) {
            if (active) reset();
            return;
        }
        active = true;
        if (++ticks % 5 != 0) return;

        String island = HoppityEggIdentity.islandKey(AdventureLocation.mode());
        var islandPresets = presets().getOrDefault(island, List.of());
        var next = new LinkedHashMap<String, ObservedEgg>();

        // Channel 1: ArmorStand wearing textured PLAYER_HEAD
        for (var entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof ArmorStand stand)) continue;
            ItemStack head = stand.getItemBySlot(EquipmentSlot.HEAD);
            if (!head.is(Items.PLAYER_HEAD)) continue;
            String hash = extractProfileHash(head.get(DataComponents.PROFILE));
            if (hash.isEmpty()) continue;
            Vec3 pos = stand.position();
            boolean hashMatch = HoppityEggIdentity.isEggHash(hash, cfg.customHashes);
            var near = HoppityEggIdentity.nearestPreset(islandPresets, pos.x, pos.y, pos.z, PRESET_MATCH_RADIUS);
            if (!hashMatch && (near == null || foundPresets.contains(island + ":" + near.id()))) continue;
            boolean vis = BuildEdition.CHEAT || TargetVisibility.visible(mc, stand);
            if (!vis) continue;
            String key = near != null ? "preset:" + island + ":" + near.id() : "as:" + stand.getUUID();
            String label = near != null ? HoppityEggIdentity.prettyPresetName(near.id()) : UiText.of("hoppity.egg").getString();
            putCloser(next, key, label, pos, near);
        }

        // Channel 2: Textured PLAYER_HEAD / PLAYER_WALL_HEAD SkullBlockEntity only (ignores skeleton/zombie/wither skulls)
        int pcx = mc.player.blockPosition().getX() >> 4;
        int pcz = mc.player.blockPosition().getZ() >> 4;
        for (int dx = -SKULL_CHUNK_RADIUS; dx <= SKULL_CHUNK_RADIUS; dx++) {
            for (int dz = -SKULL_CHUNK_RADIUS; dz <= SKULL_CHUNK_RADIUS; dz++) {
                if (!mc.level.hasChunk(pcx + dx, pcz + dz)) continue;
                var chunk = mc.level.getChunk(pcx + dx, pcz + dz);
                for (var be : chunk.getBlockEntities().values()) {
                    if (!(be instanceof SkullBlockEntity skull)) continue;
                    var state = skull.getBlockState();
                    if (!state.is(Blocks.PLAYER_HEAD) && !state.is(Blocks.PLAYER_WALL_HEAD)) continue;
                    String hash = extractProfileHash(skull.getOwnerProfile());
                    if (hash.isEmpty()) continue;
                    BlockPos bp = skull.getBlockPos();
                    Vec3 pos = new Vec3(bp.getX() + 0.5, bp.getY(), bp.getZ() + 0.5);
                    boolean hashMatch = HoppityEggIdentity.isEggHash(hash, cfg.customHashes);
                    var near = HoppityEggIdentity.nearestPreset(islandPresets, pos.x, pos.y, pos.z, PRESET_MATCH_RADIUS);
                    if (!hashMatch && (near == null || foundPresets.contains(island + ":" + near.id()))) continue;
                    boolean vis = BuildEdition.CHEAT || TargetVisibility.visiblePos(mc, pos.add(0, 0.35, 0));
                    if (!vis) continue;
                    String key = near != null ? "preset:" + island + ":" + near.id() : "sk:" + bp.getX() + ":" + bp.getY() + ":" + bp.getZ();
                    String label = near != null ? HoppityEggIdentity.prettyPresetName(near.id()) : UiText.of("hoppity.egg").getString();
                    putCloser(next, key, label, pos, near);
                }
            }
        }

        observed.clear();
        observed.putAll(next);
    }

    private static void putCloser(Map<String, ObservedEgg> next, String key, String label, Vec3 pos, HoppityEggIdentity.Preset near) {
        if (near != null) {
            var existing = next.get(key);
            if (existing != null && near.distanceTo(existing.pos().x, existing.pos().y, existing.pos().z) <= near.distanceTo(pos.x, pos.y, pos.z)) {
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
            result.add(new LocalWaypoint(egg.pos(), egg.label(), argb, useTracer, cfg.distance, false));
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
                result.add(new LocalWaypoint(pos, HoppityEggIdentity.prettyPresetName(p.id()), presetColor, false, cfg.distance, false));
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

    public static void scanNearby(Minecraft mc) {
        if (mc == null || mc.player == null || mc.level == null) return;
        Vec3 playerPos = mc.player.position();
        String island = HoppityEggIdentity.islandKey(AdventureLocation.mode());
        var islandPresets = presets().getOrDefault(island, List.of());
        var cfg = OrbHudClient.config.hoppity;
        int count = 0;

        for (var entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof ArmorStand stand)) continue;
            if (stand.position().distanceTo(playerPos) > 16.0) continue;
            ItemStack head = stand.getItemBySlot(EquipmentSlot.HEAD);
            if (!head.is(Items.PLAYER_HEAD)) continue;
            String hash = extractProfileHash(head.get(DataComponents.PROFILE));
            var near = HoppityEggIdentity.nearestPreset(islandPresets, stand.getX(), stand.getY(), stand.getZ(), PRESET_MATCH_RADIUS);
            boolean hashMatch = HoppityEggIdentity.isEggHash(hash, cfg.customHashes);
            count++;
            mc.player.sendSystemMessage(Component.literal(String.format(
                "§e[Hoppity] AS [%d,%d,%d] hash=%s preset=%s match=%s",
                stand.getBlockX(), stand.getBlockY(), stand.getBlockZ(),
                hash.isEmpty() ? "(none)" : hash,
                near != null ? near.id() : "-",
                hashMatch || near != null
            )));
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
                    if (!blockState.is(Blocks.PLAYER_HEAD) && !blockState.is(Blocks.PLAYER_WALL_HEAD)) continue;
                    BlockPos bp = skull.getBlockPos();
                    Vec3 pos = new Vec3(bp.getX() + 0.5, bp.getY(), bp.getZ() + 0.5);
                    if (pos.distanceTo(playerPos) > 16.0) continue;
                    String hash = extractProfileHash(skull.getOwnerProfile());
                    var near = HoppityEggIdentity.nearestPreset(islandPresets, pos.x, pos.y, pos.z, PRESET_MATCH_RADIUS);
                    boolean hashMatch = HoppityEggIdentity.isEggHash(hash, cfg.customHashes);
                    count++;
                    mc.player.sendSystemMessage(Component.literal(String.format(
                        "§b[Hoppity] SKULL [%d,%d,%d] hash=%s preset=%s match=%s",
                        bp.getX(), bp.getY(), bp.getZ(),
                        hash.isEmpty() ? "(none)" : hash,
                        near != null ? near.id() : "-",
                        hashMatch || near != null
                    )));
                }
            }
        }
        mc.player.sendSystemMessage(UiText.of("hoppity.scan_done", count, island.isEmpty() ? AdventureLocation.mode() : island));
    }

    private static String extractProfileHash(ResolvableProfile profile) {
        if (profile == null) return "";
        try {
            var props = profile.partialProfile().properties().get("textures");
            for (var prop : props) {
                String hash = HoppityEggIdentity.extractTextureHash(prop.value());
                if (!hash.isEmpty()) return hash;
            }
        } catch (Exception ignored) {}
        return "";
    }
}
