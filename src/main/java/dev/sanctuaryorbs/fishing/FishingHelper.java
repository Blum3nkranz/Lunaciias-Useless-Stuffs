// HOTSPOT observation adapted from SkyDiao FishingHotSpotListener,
// Copyright (c) 2026 Super_Shadiao, MIT.
package dev.sanctuaryorbs.fishing;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.adventure.AdventureFeatures;
import dev.sanctuaryorbs.adventure.LocalWaypoint;
import dev.sanctuaryorbs.ui.UiText;

/** Passive HOTSPOT markers only. No input simulation or creature/name association. */
public final class FishingHelper {
    private static List<LocalWaypoint> marks = List.of();
    private static UUID hotspot;
    private static Vec3 hotspotPosition;
    private static int ticks;

    public static void reset() {
        marks = List.of();
        hotspot = null;
        hotspotPosition = null;
        ticks = 0;
    }

    public static void tick() {
        var mc = Minecraft.getInstance();
        var c = OrbHudClient.config.fishing;
        if (!c.enabled || !c.hotspots || mc.level == null || mc.player == null) {
            reset();
            return;
        }
        if (ticks++ % 5 != 0) return;
        var next = new ArrayList<LocalWaypoint>();
        var hook = mc.player.fishing;
        if (hook != null
                && (hook.isRemoved()
                        || hook.level() != mc.level
                        || hook.getPlayerOwner() != mc.player)) hook = null;
        boolean hotAlive = false;
        double nearest = 8;
        for (var e : mc.level.entitiesForRendering()) {
            if (!(e instanceof ArmorStand stand)
                    || stand.isRemoved()
                    || !stand.hasCustomName()
                    || !AdventureFeatures.clean(stand.getName().getString()).equals("HOTSPOT"))
                continue;
            next.add(
                    new LocalWaypoint(
                            stand.position(),
                            "HOTSPOT",
                            c.hotspotColor | 0xff000000,
                            true,
                            true,
                            false));
            if (hook != null && stand.distanceTo(hook) < nearest) {
                nearest = stand.distanceTo(hook);
                hotspot = stand.getUUID();
                hotspotPosition = stand.position();
            }
            if (stand.getUUID().equals(hotspot)) hotAlive = true;
        }
        if (hotspot != null && !hotAlive) {
            if (hotspotPosition != null && mc.player.distanceToSqr(hotspotPosition) < 400)
                AdventureFeatures.message("fishing.hotspot_moved");
            hotspot = null;
            hotspotPosition = null;
        }
        marks = List.copyOf(next);
    }

    public static List<LocalWaypoint> waypoints() {
        return OrbHudClient.config.fishing.enabled && OrbHudClient.config.fishing.hotspots
                ? marks
                : List.of();
    }

    public static String status() {
        return UiText.of(
                        OrbHudClient.config.fishing.enabled && OrbHudClient.config.fishing.hotspots
                                ? "fishing.visual_only"
                                : "adventure.disabled")
                .getString();
    }
}
