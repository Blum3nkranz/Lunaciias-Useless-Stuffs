// Helmet recognition adapted from SkyDiao MineshaftHelperListener, MIT.
package dev.sanctuaryorbs.mining;

import java.util.*;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.adventure.AdventureConfig;
import dev.sanctuaryorbs.adventure.AdventureFeatures;
import dev.sanctuaryorbs.adventure.LocalWaypoint;
import dev.sanctuaryorbs.adventure.TargetVisibility;
import dev.sanctuaryorbs.core.AdventureLocation;
import dev.sanctuaryorbs.core.BuildEdition;
import dev.sanctuaryorbs.core.DiscoveryChat;
import dev.sanctuaryorbs.core.DiscoveryMessages;
import dev.sanctuaryorbs.core.SkyblockContext;
import dev.sanctuaryorbs.ui.UiText;

/** Entity UUIDs, observed coordinates, and chat-confirmed claim states. */
public final class MineshaftCorpses {
    public static final int UNOPENED_BACKGROUND = 0xD919C73D;
    public static final int OPENED_BACKGROUND = LocalWaypoint.DEFAULT_BACKGROUND;
    private static final Pattern CORPSE_LOOT_PATTERN =
            Pattern.compile(
                    "\\b(LAPIS|UMBER|TUNGSTEN|VANGUARD)\\s+CORPSE\\s+LOOT!",
                    Pattern.CASE_INSENSITIVE);
    private static final Pattern ALREADY_LOOTED_PATTERN =
            Pattern.compile(
                    "(?i)(?:you've|you have|the corpse"
                        + " has)\\s+already\\s+(?:been\\s+)?looted(?:\\s+this\\s+corpse)?!");
    private static final CorpseObservations corpses = new CorpseObservations();
    private static int ticks;
    private static boolean active;
    // #if CHEAT
    private static int routeRevision, cachedRouteRevision = -1, cachedRouteMask = -1;
    private static Vec3 cachedRoutePos;
    private static List<MineshaftRoute.Stop> cachedRoute = List.of();

    // #endif
    public static void reset() {
        corpses.clear();
        ticks = 0;
        active = false;
        // #if CHEAT
        routeRevision++;
        cachedRoute = List.of();
        cachedRoutePos = null;
        // #endif
    }

    public static void tick() {
        var mc = Minecraft.getInstance();
        var config = OrbHudClient.config.corpses;
        if (!config.enabled
                || mc.level == null
                || mc.player == null
                || !AdventureLocation.is("mineshaft")) {
            if (active) reset();
            return;
        }
        active = true;
        if (++ticks % 5 != 0) return;
        corpses.begin(mc.level);
        for (var entity : mc.level.entitiesForRendering())
            if (entity instanceof ArmorStand stand) {
                var type =
                        CorpseIdentity.identify(
                                AdventureFeatures.itemId(stand.getItemBySlot(EquipmentSlot.HEAD)));
                if (type != null) {
                    if (!BuildEdition.CHEAT && !TargetVisibility.visible(stand)) continue;
                    boolean first =
                            corpses.observe(
                                    stand.getUUID(),
                                    type.helmet,
                                    stand.getX(),
                                    stand.getY(),
                                    stand.getZ());
                    // #if CHEAT
                    if (first) routeRevision++;
                    // #endif
                    var target = config.types.get(type.name());
                    if (first && target.enabled)
                        AdventureFeatures.message(
                                "corpses.found", UiText.of(type.key()).getString());
                    var discovery = target.effectiveDiscovery(config.discovery);
                    if (target.enabled && (discovery.sendCoordinates || discovery.localCoordinates))
                        DiscoveryChat.found(
                                new DiscoveryMessages.Key(target, stand.getUUID()),
                                () -> target.effectiveDiscovery(config.discovery),
                                UiText.of(type.key()).getString(),
                                stand.getBlockX(),
                                stand.getBlockY(),
                                stand.getBlockZ(),
                                () ->
                                        OrbHudClient.config.corpses == config
                                                && config.enabled
                                                && target.enabled
                                                && active
                                                && AdventureLocation.is("mineshaft")
                                                && stand.isAlive()
                                                && mc.level != null
                                                && mc.level.getEntity(stand.getId()) == stand
                                                && CorpseIdentity.identify(
                                                                AdventureFeatures.itemId(
                                                                        stand.getItemBySlot(
                                                                                EquipmentSlot
                                                                                        .HEAD)))
                                                        == type
                                                && (BuildEdition.CHEAT
                                                        || TargetVisibility.visible(stand)));
                }
            }
        int beforeCount = corpses.values().size();
        corpses.finish(mc.level::hasChunk);
        // #if CHEAT
        if (corpses.values().size() != beforeCount) routeRevision++;
        // #endif
    }

    public static void onMessage(String raw) {
        if (!active || raw == null || raw.isBlank()) return;
        var mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return;
        String clean = SkyblockContext.stripFormatting(raw).trim();
        var looted = parseLootedType(clean);
        if (looted != null) {
            corpses.markClaimed(looted, mc.player.getX(), mc.player.getY(), mc.player.getZ(), 12.0);
            // #if CHEAT
            routeRevision++;
            // #endif
            return;
        }
        if (isAlreadyLootedMessage(clean)) {
            corpses.markClaimed(null, mc.player.getX(), mc.player.getY(), mc.player.getZ(), 8.0);
            // #if CHEAT
            routeRevision++;
            // #endif
        }
    }

    public static CorpseIdentity parseLootedType(String cleanMessage) {
        if (cleanMessage == null || cleanMessage.isEmpty()) return null;
        var m = CORPSE_LOOT_PATTERN.matcher(cleanMessage);
        if (!m.find()) return null;
        return CorpseIdentity.valueOf(m.group(1).toUpperCase(Locale.ROOT));
    }

    public static boolean isAlreadyLootedMessage(String cleanMessage) {
        return cleanMessage != null
                && !cleanMessage.isEmpty()
                && ALREADY_LOOTED_PATTERN.matcher(cleanMessage).find();
    }

    public static String labelFor(String corpseName, boolean opened, String openedText) {
        return opened ? corpseName + " · " + openedText : corpseName;
    }

    public static int backgroundFor(boolean opened) {
        return opened ? OPENED_BACKGROUND : UNOPENED_BACKGROUND;
    }

    public static String status() {
        if (!OrbHudClient.config.corpses.enabled)
            return UiText.of("adventure.disabled").getString();
        if (!active) return UiText.of("adventure.wrong_area").getString();
        if (corpses.values().isEmpty()) return UiText.of("corpses.not_found").getString();
        return UiText.of("corpses.count", corpses.claimedCount(), corpses.values().size())
                .getString();
    }

    public static List<LocalWaypoint> waypoints() {
        var config = OrbHudClient.config.corpses;
        if (!config.enabled || !active) return List.of();
        var mc = Minecraft.getInstance();
        Map<UUID, Integer> order = Map.of();
        // #if CHEAT
        if (config.routeLine && mc != null && mc.player != null) {
            var planned = planRoute(mc.player.position(), config);
            if (!planned.isEmpty()) {
                order = new HashMap<>(planned.size() * 2);
                for (int i = 0; i < planned.size(); i++) order.put(planned.get(i).id(), i + 1);
            }
        }
        // #endif
        var result = new ArrayList<LocalWaypoint>();
        for (var seen : corpses.values()) {
            var style = config.types.get(seen.type().name());
            if (!style.enabled) continue;
            boolean opened = corpses.isClaimed(seen.uuid());
            Integer rank = order.get(seen.uuid());
            String baseName = UiText.of(seen.type().key()).getString();
            String text =
                    (rank != null && !opened ? "#" + rank + " " : "")
                            + labelFor(baseName, opened, UiText.of("corpses.opened").getString());
            result.add(
                    new LocalWaypoint(
                            new Vec3(seen.x(), seen.y(), seen.z()),
                            text,
                            style.color | 0xff000000,
                            config.tracers,
                            config.distance,
                            false,
                            backgroundFor(opened)));
        }
        return result;
    }

    // #if CHEAT
    private static List<MineshaftRoute.Stop> planRoute(
            Vec3 playerPos, AdventureConfig.Corpses config) {
        int mask = 0;
        for (var t : CorpseIdentity.values()) {
            var style = config.types.get(t.name());
            if (style != null && style.enabled) mask |= 1 << t.ordinal();
        }
        if (cachedRouteRevision == routeRevision
                && cachedRouteMask == mask
                && cachedRoutePos != null
                && playerPos.distanceToSqr(cachedRoutePos) <= 1.0) {
            return cachedRoute;
        }
        var stops = new ArrayList<MineshaftRoute.Stop>();
        for (var seen : corpses.values()) {
            var style = config.types.get(seen.type().name());
            if (style == null || !style.enabled || corpses.isClaimed(seen.uuid())) continue;
            stops.add(new MineshaftRoute.Stop(seen.uuid(), seen.x(), seen.y(), seen.z()));
        }
        cachedRoute = MineshaftRoute.plan(playerPos.x, playerPos.y, playerPos.z, stops);
        cachedRouteRevision = routeRevision;
        cachedRouteMask = mask;
        cachedRoutePos = playerPos;
        return cachedRoute;
    }

    public static List<Vec3> routePolyline(Vec3 playerPos) {
        var config = OrbHudClient.config.corpses;
        if (!config.enabled || !active || !config.routeLine || playerPos == null) return List.of();
        var planned = planRoute(playerPos, config);
        if (planned.isEmpty()) return List.of();
        var line = new ArrayList<Vec3>(planned.size() + 1);
        line.add(playerPos.add(0, 0.4, 0));
        for (var s : planned) line.add(new Vec3(s.x(), s.y() + 0.5, s.z()));
        return line;
    }
    // #endif
}
