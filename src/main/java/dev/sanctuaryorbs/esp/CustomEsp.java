package dev.sanctuaryorbs.esp;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.core.AdventureLocation;
import dev.sanctuaryorbs.core.DiscoveryChat;
import dev.sanctuaryorbs.core.DiscoveryMessages;
import dev.sanctuaryorbs.hud.NotificationHud;
import dev.sanctuaryorbs.ui.UiText;

/** Loaded-entity scanning on the client tick; rendering never runs condition/name searches. */
public final class CustomEsp {
    public record Target(Entity entity, EspMatcher.Style style) {}

    private static List<Target> targets = List.of();
    private static EspMatcher matcher;
    private static ClientLevel world;
    private static int ticks;
    private static final java.util.IdentityHashMap<Entity, NameEntry> namesCache =
            new java.util.IdentityHashMap<>();
    private static final java.util.IdentityHashMap<Entity, Link> links =
            new java.util.IdentityHashMap<>();
    private static final HashMap<Long, Long> cellRevisions = new HashMap<>();
    private static final ArrayList<Entity> scratchEntities = new ArrayList<>();
    private static final ArrayList<ArmorStand> scratchLabels = new ArrayList<>();
    private static final HashMap<Entity, List<String>> scratchNames = new HashMap<>();
    private static final HashSet<Entity> scratchLinked = new HashSet<>();
    private static final ArrayList<Target> scratchNext = new ArrayList<>();
    private static final ArrayList<String> scratchSummary = new ArrayList<>();
    private static long scan;
    static long nameBuilds, labelQueries;
    private static final Pattern PLAYER_PET =
            Pattern.compile("^\\s*\\[lvl?\\s*\\d+]\\s+[a-z0-9_]{1,16}(?:['’]s|s['’])\\s+\\S.*");
    private static final Pattern LEVEL_LABEL = Pattern.compile("^\\s*\\[lvl?\\s*\\d+]\\s+\\S.*");
    private static final Pattern HEALTH_RATIO =
            Pattern.compile("\\d+(?:\\.\\d+)?[kmb]?\\s*/\\s*\\d+");

    public static boolean isPlayerPetLabel(String normalizedName) {
        return normalizedName != null && PLAYER_PET.matcher(normalizedName).matches();
    }

    public static boolean isPetLikeLevelLabel(String normalizedName) {
        return normalizedName != null
                && LEVEL_LABEL.matcher(normalizedName).matches()
                && normalizedName.indexOf('❤') < 0
                && normalizedName.indexOf('♥') < 0
                && !HEALTH_RATIO.matcher(normalizedName).find();
    }

    private static final class NameEntry {
        String raw = "", normalized = "", mobType;
        long seen;
        AABB box;
        Vec3 position;
        boolean living;
        int minCX, maxCX, minCZ, maxCZ;
        double distSq;

        String name(Entity e) {
            String value = e.getName().getString();
            if (!value.equals(raw)) {
                raw = value;
                normalized = EspCondition.normalizeName(value);
                nameBuilds++;
            }
            return normalized;
        }

        String mobType(Entity e) {
            if (mobType == null) {
                var key =
                        net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(
                                e.getType());
                mobType = key == null ? "" : EspMobTypes.normalize(key.toString());
            }
            return mobType;
        }
    }

    private record Link(long revision, AABB box, Vec3 position, Entity mob) {}

    private static java.util.Set<DiscoveryMessages.Key> observed = java.util.Set.of();

    public static List<Target> targets() {
        return targets;
    }

    public static void invalidate() {
        matcher = null;
        ticks = 0;
        targets = List.of();
        observed = java.util.Set.of();
    }

    public static void reset() {
        invalidate();
        world = null;
        namesCache.clear();
        links.clear();
        cellRevisions.clear();
        scratchEntities.clear();
        scratchLabels.clear();
        scratchNames.clear();
        scratchLinked.clear();
        scratchNext.clear();
        scratchSummary.clear();
        NotificationHud.esp("", false);
    }

    private static long cellKey(int cx, int cz) {
        return ((long) cx << 32) | (cz & 0xffffffffL);
    }

    private static int cellCoord(double v) {
        return ((int) Math.floor(v)) >> 2;
    }

    private static void bumpCells(int minCX, int maxCX, int minCZ, int maxCZ) {
        for (int cx = minCX; cx <= maxCX; cx++)
            for (int cz = minCZ; cz <= maxCZ; cz++)
                cellRevisions.merge(cellKey(cx, cz), 1L, Long::sum);
    }

    private static long sumCells(AABB box) {
        int minCX = cellCoord(box.minX),
                maxCX = cellCoord(box.maxX),
                minCZ = cellCoord(box.minZ),
                maxCZ = cellCoord(box.maxZ);
        long sum = 0;
        for (int cx = minCX; cx <= maxCX; cx++)
            for (int cz = minCZ; cz <= maxCZ; cz++)
                sum += cellRevisions.getOrDefault(cellKey(cx, cz), 0L);
        return sum;
    }

    public static void tick() {
        var mc = Minecraft.getInstance();
        if (mc.level != world) {
            reset();
            world = mc.level;
        }
        if (mc.level == null || mc.player == null || !OrbHudClient.config.esp.enabled) {
            targets = List.of();
            observed = java.util.Set.of();
            ticks = 0;
            namesCache.clear();
            links.clear();
            cellRevisions.clear();
            NotificationHud.esp("", false);
            return;
        }
        if (matcher == null) matcher = new EspMatcher(OrbHudClient.config.esp);
        if (matcher.empty()) {
            targets = List.of();
            observed = java.util.Set.of();
            NotificationHud.esp("", true);
            return;
        }
        EspLocation.syncLevel();
        if (ticks++ % 5 != 0)
            return; // 4 scans/second; moving boxes still interpolate at render FPS.
        if (cellRevisions.size() > 4096) {
            cellRevisions.clear();
            links.clear();
        }
        scratchEntities.clear();
        scratchLabels.clear();
        scratchNames.clear();
        scratchLinked.clear();
        scratchNext.clear();
        scratchSummary.clear();
        scan++;
        double radius = matcher.maxDistance(), radiusSquared = radius * radius;
        double labelRadiusSq =
                Double.isFinite(radius)
                        ? (radius + 4.0) * (radius + 4.0)
                        : Double.POSITIVE_INFINITY;
        for (var entity : mc.level.entitiesForRendering()) {
            if (entity == mc.player || !entity.isAlive()) continue;
            var cached = namesCache.get(entity);
            if (cached == null) {
                cached = new NameEntry();
                namesCache.put(entity, cached);
            }
            cached.seen = scan;
            if (entity instanceof ArmorStand stand
                    && stand.hasCustomName()
                    && isPlayerPetLabel(cached.name(stand))) continue;
            double distSq = entity.distanceToSqr(mc.player);
            cached.distSq = distSq;
            if (entity instanceof LivingEntity && !(entity instanceof ArmorStand)) {
                var box = entity.getBoundingBox();
                var position = entity.position();
                if (!box.equals(cached.box) || !position.equals(cached.position)) {
                    if (cached.box != null)
                        bumpCells(cached.minCX, cached.maxCX, cached.minCZ, cached.maxCZ);
                    int nMinCX = cellCoord(box.minX),
                            nMaxCX = cellCoord(box.maxX),
                            nMinCZ = cellCoord(box.minZ),
                            nMaxCZ = cellCoord(box.maxZ);
                    bumpCells(nMinCX, nMaxCX, nMinCZ, nMaxCZ);
                    cached.living = true;
                    cached.box = box;
                    cached.position = position;
                    cached.minCX = nMinCX;
                    cached.maxCX = nMaxCX;
                    cached.minCZ = nMinCZ;
                    cached.maxCZ = nMaxCZ;
                }
            }
            if (distSq <= radiusSquared) {
                scratchEntities.add(entity);
                var list = new ArrayList<String>(2);
                list.add(cached.name(entity));
                scratchNames.put(entity, list);
            }
            if (entity instanceof ArmorStand stand
                    && stand.hasCustomName()
                    && stand.isInvisible()
                    && distSq <= labelRadiusSq) {
                scratchLabels.add(stand);
            }
        }
        namesCache
                .entrySet()
                .removeIf(e -> {
                    var v = e.getValue();
                    if (v.seen == scan) return false;
                    if (v.living && v.box != null) bumpCells(v.minCX, v.maxCX, v.minCZ, v.maxCZ);
                    return true;
                });
        links.keySet().removeIf(e -> !namesCache.containsKey(e));
        // Like Noamm's StarMobESP, resolve SkyBlock's separate armor-stand name labels
        // onto the nearby living mob. A normal standalone armor stand remains selectable.
        for (var entity : scratchLabels) {
            var below = entity.getBoundingBox().move(0, -1, 0).inflate(.25, .5, .25);
            long localRev = sumCells(below);
            var cached = links.get(entity);
            Entity mob;
            if (cached != null
                    && cached.revision == localRev
                    && cached.box.equals(below)
                    && cached.position.equals(entity.position())
                    && (cached.mob == null
                            || (cached.mob.isAlive() && namesCache.containsKey(cached.mob)))) {
                mob = cached.mob;
            } else {
                List<Entity> candidates =
                        mc.level.getEntities(
                                entity,
                                below,
                                e ->
                                        e instanceof LivingEntity
                                                && !(e instanceof ArmorStand)
                                                && e != mc.player
                                                && e.isAlive());
                mob = null;
                double bestDist = Double.POSITIVE_INFINITY;
                for (int i = 0, n = candidates.size(); i < n; i++) {
                    Entity c = candidates.get(i);
                    double d = c.distanceToSqr(entity);
                    if (d < bestDist) {
                        bestDist = d;
                        mob = c;
                    }
                }
                links.put(entity, new Link(localRev, below, entity.position(), mob));
                labelQueries++;
            }
            if (mob != null && namesCache.containsKey(mob)) {
                var mobNames = scratchNames.get(mob);
                if (mobNames != null) mobNames.add(namesCache.get(entity).name(entity));
                scratchLinked.add(entity);
            }
        }
        var counts = new int[matcher.size()];
        var discoveries = new java.util.HashSet<DiscoveryMessages.Key>();
        boolean onSkyblock = AdventureLocation.skyblock();
        String currentMode = AdventureLocation.mode();
        String currentPhase = EspLocation.currentDungeonPhase();
        for (var entity : scratchEntities) {
            if (scratchLinked.contains(entity)) continue;
            if (entity instanceof ArmorStand stand
                    && stand.isInvisible()
                    && stand.hasCustomName()
                    && isPetLikeLevelLabel(namesCache.get(stand).name(stand))) continue;
            var entityNames = scratchNames.get(entity);
            if (entityNames == null) continue;
            double distSq = namesCache.get(entity).distSq;
            String mobType = namesCache.get(entity).mobType(entity);
            var style =
                    matcher.matchAndCount(
                            new EspCondition.Subject(
                                    entityNames,
                                    Math.sqrt(distSq),
                                    onSkyblock,
                                    currentMode,
                                    currentPhase,
                                    mobType),
                            counts,
                            index -> {
                                var source = matcher.source(index);
                                var discovery =
                                        source.effectiveDiscovery(
                                                OrbHudClient.config.esp.discovery);
                                if (!discovery.sendCoordinates && !discovery.localCoordinates)
                                    return;
                                var key = new DiscoveryMessages.Key(source, entity.getUUID());
                                discoveries.add(key);
                                String name =
                                        source.name.isBlank()
                                                ? UiText.of("esp.unnamed").getString()
                                                : source.name;
                                DiscoveryChat.foundGroup(
                                        key,
                                        () ->
                                                source.effectiveDiscovery(
                                                        OrbHudClient.config.esp.discovery),
                                        name,
                                        entity.getBlockX(),
                                        entity.getBlockY(),
                                        entity.getBlockZ(),
                                        distSq,
                                        () ->
                                                OrbHudClient.config.esp.enabled
                                                        && source.enabled
                                                        && OrbHudClient.config.esp.rules.contains(
                                                                source)
                                                        && observed.contains(key)
                                                        && entity.level() == mc.level
                                                        && entity.isAlive());
                            });
            if (style != null) scratchNext.add(new Target(entity, style));
        }
        targets = List.copyOf(scratchNext);
        observed = discoveries;
        for (int i = 0; i < counts.length; i++)
            if (counts[i] > 0) scratchSummary.add(matcher.name(i) + " × " + counts[i]);
        NotificationHud.esp(String.join("\n", scratchSummary), true);
    }
}
