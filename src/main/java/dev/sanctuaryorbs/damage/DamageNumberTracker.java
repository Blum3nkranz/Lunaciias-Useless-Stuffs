package dev.sanctuaryorbs.damage;

import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.damage.DamageMergeLogic.MergedDamageEntry;
import dev.sanctuaryorbs.damage.DamageMergeLogic.TargetCandidate;
import dev.sanctuaryorbs.damage.DamageNumberParser.ParsedDamage;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;

/**
 * Client-side tracker that intercepts Hypixel SkyBlock damage ArmorStands, deduplicates hits,
 * maintains per-target merged entries (with detached floating fadeout), and caches standalone
 * compact nametag components.
 */
public final class DamageNumberTracker {
    private static final int MAX_ACTIVE_ENTRIES = 128;
    private static final int MAX_FLOATING_ENTRIES = 128;
    private static final double QUERY_HALF_EXTENT = 4.5;

    private record CachedCompact(String raw, int decimalPlaces, Component component) {}

    private static final IntOpenHashSet consumedArmorStandIds = new IntOpenHashSet();
    private static final IntOpenHashSet hiddenDamageStandIds = new IntOpenHashSet();
    private static final Int2ObjectOpenHashMap<CachedCompact> compactCache =
            new Int2ObjectOpenHashMap<>();
    private static final LinkedHashMap<String, MergedDamageEntry> activeEntries =
            new LinkedHashMap<>();
    private static final List<MergedDamageEntry> floatingEntries = new ArrayList<>();
    private static ClientLevel lastLevel;

    private DamageNumberTracker() {}

    public static void clear() {
        consumedArmorStandIds.clear();
        hiddenDamageStandIds.clear();
        compactCache.clear();
        activeEntries.clear();
        floatingEntries.clear();
    }

    public static boolean isDamageCandidateStand(ArmorStand stand) {
        return stand != null
                && stand.isInvisible()
                && stand.hasCustomName()
                && stand.isCustomNameVisible();
    }

    private static DamageNumberConfig config() {
        return OrbHudClient.config == null ? null : OrbHudClient.config.damageNumber;
    }

    public static void onArmorStandMetadata(ArmorStand stand) {
        DamageNumberConfig cfg = config();
        if (cfg == null || !cfg.enabled) return;
        if (!isDamageCandidateStand(stand)) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) return;
        if (mc.level != lastLevel) {
            clear();
            lastLevel = mc.level;
        }
        Component customName = stand.getCustomName();
        if (customName == null) return;

        int id = stand.getId();
        if (hiddenDamageStandIds.contains(id)
                && (!cfg.isMergeActive() || consumedArmorStandIds.contains(id))) {
            return;
        }

        ParsedDamage parsed = DamageNumberParser.parse(customName);
        if (parsed == null) return;

        hiddenDamageStandIds.add(id);
        if (!cfg.isMergeActive()) return;
        if (!consumedArmorStandIds.add(id)) return;

        mergeDamageHit(mc, mc.level, stand, parsed, System.currentTimeMillis());
    }

    private static void mergeDamageHit(
            Minecraft mc,
            ClientLevel level,
            ArmorStand stand,
            ParsedDamage parsed,
            long nowMs) {
        double hitX = stand.getX();
        double hitY = stand.getY();
        double hitZ = stand.getZ();

        AABB query =
                new AABB(
                        hitX - QUERY_HALF_EXTENT,
                        hitY - QUERY_HALF_EXTENT,
                        hitZ - QUERY_HALF_EXTENT,
                        hitX + QUERY_HALF_EXTENT,
                        hitY + QUERY_HALF_EXTENT,
                        hitZ + QUERY_HALF_EXTENT);
        List<LivingEntity> nearby =
                level.getEntitiesOfClass(
                        LivingEntity.class,
                        query,
                        e ->
                                e.isAlive()
                                        && !e.isRemoved()
                                        && e != mc.player
                                        && !(e instanceof ArmorStand));

        ClientPacketListener conn = mc.getConnection();
        var candidates = new ArrayList<TargetCandidate>(nearby.size());
        for (LivingEntity living : nearby) {
            AABB bb = living.getBoundingBox();
            boolean realPlayer =
                    conn != null && conn.getPlayerInfo(living.getUUID()) != null;
            candidates.add(
                    new TargetCandidate(
                            living.getId(),
                            realPlayer,
                            living.hurtTime,
                            living.getX(),
                            living.getY(),
                            living.getZ(),
                            bb.minX,
                            bb.minY,
                            bb.minZ,
                            bb.maxX,
                            bb.maxY,
                            bb.maxZ));
        }

        TargetCandidate target = DamageMergeLogic.selectBestTarget(hitX, hitY, hitZ, candidates);
        if (target != null) {
            String key = DamageMergeLogic.entityKey(target.entityId());
            MergedDamageEntry existing = activeEntries.get(key);
            if (existing != null && !existing.floating) {
                existing.mergeHit(
                        parsed.value(),
                        parsed.crit(),
                        parsed.overload(),
                        parsed.primaryRgb(),
                        nowMs);
                return;
            }
            if (existing != null) {
                moveToFloating(existing);
            }
            putActiveEntry(
                    new MergedDamageEntry(
                            key,
                            target.entityId(),
                            parsed.value(),
                            parsed.crit(),
                            parsed.overload(),
                            parsed.primaryRgb(),
                            target.x(),
                            target.y(),
                            target.z(),
                            target.height(),
                            nowMs));
            return;
        }

        // Target vanished on the killing tick: merge into a nearby non-floating combo if present.
        MergedDamageEntry fallback =
                DamageMergeLogic.findNearbyFallbackEntry(hitX, hitY, hitZ, activeEntries.values());
        if (fallback != null) {
            fallback.mergeHit(
                    parsed.value(), parsed.crit(), parsed.overload(), parsed.primaryRgb(), nowMs);
            return;
        }

        String coordKey = DamageMergeLogic.coordinateKey(hitX, hitY, hitZ);
        MergedDamageEntry existingCoord = activeEntries.get(coordKey);
        if (existingCoord != null && !existingCoord.floating) {
            existingCoord.mergeHit(
                    parsed.value(), parsed.crit(), parsed.overload(), parsed.primaryRgb(), nowMs);
            return;
        }
        if (existingCoord != null) {
            moveToFloating(existingCoord);
        }
        putActiveEntry(
                new MergedDamageEntry(
                        coordKey,
                        -1,
                        parsed.value(),
                        parsed.crit(),
                        parsed.overload(),
                        parsed.primaryRgb(),
                        hitX,
                        hitY - 1.2,
                        hitZ,
                        1.4,
                        nowMs));
    }

    private static void putActiveEntry(MergedDamageEntry entry) {
        activeEntries.put(entry.key, entry);
        while (activeEntries.size() > MAX_ACTIVE_ENTRIES) {
            Iterator<String> it = activeEntries.keySet().iterator();
            if (!it.hasNext()) break;
            it.next();
            it.remove();
        }
    }

    private static void moveToFloating(MergedDamageEntry entry) {
        floatingEntries.add(entry);
        while (floatingEntries.size() > MAX_FLOATING_ENTRIES) {
            floatingEntries.removeFirst();
        }
    }

    public static void onEntitiesRemoved(IntList ids) {
        if (ids == null || ids.isEmpty()) return;
        for (int i = 0; i < ids.size(); i++) {
            int id = ids.getInt(i);
            consumedArmorStandIds.remove(id);
            hiddenDamageStandIds.remove(id);
            compactCache.remove(id);
            MergedDamageEntry entry = activeEntries.get(DamageMergeLogic.entityKey(id));
            if (entry != null && !entry.floating && !entry.targetDetached) {
                entry.targetDetached = true;
                entry.targetDetachedAtMs = System.currentTimeMillis();
            }
        }
    }

    public static boolean shouldSuppressNameTag(Entity entity) {
        DamageNumberConfig cfg = config();
        if (cfg == null || !cfg.isMergeActive()) return false;
        if (!(entity instanceof ArmorStand stand)) return false;
        return hiddenDamageStandIds.contains(stand.getId());
    }

    /**
     * Resolves a replacement nametag for an ArmorStand damage splash, or {@code null} to leave the
     * vanilla nametag untouched.
     */
    public static Component resolveNameTag(Entity entity) {
        DamageNumberConfig cfg = config();
        if (cfg == null || !cfg.enabled) return null;
        if (!(entity instanceof ArmorStand stand)) return null;
        if (!isDamageCandidateStand(stand)) return null;

        int id = stand.getId();
        if (cfg.isMergeActive()) {
            if (!hiddenDamageStandIds.contains(id) || !consumedArmorStandIds.contains(id)) {
                onArmorStandMetadata(stand);
            }
            if (hiddenDamageStandIds.contains(id)) {
                return Component.empty();
            }
            return null;
        }

        if (!cfg.isCompactActive()) return null;
        Component customName = stand.getCustomName();
        if (customName == null) return null;
        String raw = customName.getString();
        CachedCompact cached = compactCache.get(id);
        if (cached != null
                && cached.decimalPlaces == cfg.decimalPlaces
                && cached.raw.equals(raw)) {
            return cached.component;
        }
        ParsedDamage parsed = DamageNumberParser.parse(customName);
        if (parsed == null) return null;
        hiddenDamageStandIds.add(id);
        Component compacted = DamageNumberParser.buildCompactComponent(parsed, cfg.decimalPlaces);
        compactCache.put(id, new CachedCompact(raw, cfg.decimalPlaces, compacted));
        return compacted;
    }

    public static void tick(Minecraft mc) {
        DamageNumberConfig cfg = config();
        if (mc == null || mc.level == null || cfg == null || !cfg.enabled) {
            if (!activeEntries.isEmpty()
                    || !floatingEntries.isEmpty()
                    || !hiddenDamageStandIds.isEmpty()) {
                clear();
            }
            lastLevel = mc == null ? null : mc.level;
            return;
        }
        if (mc.level != lastLevel) {
            clear();
            lastLevel = mc.level;
        }

        if (!cfg.isMergeActive()) {
            if (!activeEntries.isEmpty() || !floatingEntries.isEmpty()) {
                activeEntries.clear();
                floatingEntries.clear();
                consumedArmorStandIds.clear();
            }
            return;
        }

        // Safety-net scan catches damage stands already present when toggling merge on.
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity instanceof ArmorStand stand
                    && isDamageCandidateStand(stand)
                    && !consumedArmorStandIds.contains(stand.getId())) {
                onArmorStandMetadata(stand);
            }
        }

        long nowMs = System.currentTimeMillis();
        long holdMs = cfg.mergeTimeoutMs();

        Iterator<Map.Entry<String, MergedDamageEntry>> it = activeEntries.entrySet().iterator();
        while (it.hasNext()) {
            MergedDamageEntry entry = it.next().getValue();
            boolean alive = false;
            double tx = entry.anchorX;
            double ty = entry.anchorY;
            double tz = entry.anchorZ;
            double th = entry.entityHeight;
            if (entry.boundEntityId >= 0) {
                Entity bound = mc.level.getEntity(entry.boundEntityId);
                if (bound instanceof LivingEntity living && living.isAlive() && !living.isRemoved()) {
                    alive = true;
                    tx = living.getX();
                    ty = living.getY();
                    tz = living.getZ();
                    th = living.getBbHeight();
                }
            }
            boolean expired = entry.updateLifecycle(nowMs, holdMs, alive, tx, ty, tz, th);
            if (expired) {
                it.remove();
            } else if (entry.floating) {
                it.remove();
                moveToFloating(entry);
            }
        }

        floatingEntries.removeIf(
                entry ->
                        entry.updateLifecycle(
                                nowMs,
                                holdMs,
                                false,
                                entry.anchorX,
                                entry.anchorY,
                                entry.anchorZ,
                                entry.entityHeight));
    }

    public static List<MergedDamageEntry> snapshotEntries() {
        int size = activeEntries.size() + floatingEntries.size();
        if (size == 0) return List.of();
        var list = new ArrayList<MergedDamageEntry>(size);
        list.addAll(activeEntries.values());
        list.addAll(floatingEntries);
        return list;
    }
}
