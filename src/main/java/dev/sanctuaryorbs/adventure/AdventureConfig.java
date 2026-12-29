package dev.sanctuaryorbs.adventure;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import dev.sanctuaryorbs.core.DiscoveryConfig;
import dev.sanctuaryorbs.mining.CorpseIdentity;
// #if CHEAT
import dev.sanctuaryorbs.fishing.ReelPlan;
import dev.sanctuaryorbs.mining.HollowsPatterns;

// #endif

/** Additive configuration: old LUS files retain their settings and all new masters are off. */
public final class AdventureConfig {
    public static final class Mark {
        public boolean enabled = true;
        public int color;
        public DiscoveryConfig discovery = new DiscoveryConfig();
        public boolean discoveryOverride = false;

        public DiscoveryConfig effectiveDiscovery(DiscoveryConfig defaults) {
            return discoveryOverride ? discovery : defaults;
        }

        public Mark(int color) {
            this.color = color;
        }
    }

    public static final class Fishing {
        public boolean enabled, hotspots = true;
        public int hotspotColor = 0xffff55ff;
        // #if CHEAT
        public boolean autoFish, allowBackground, jump, move, rotate, lotusKeepJump;
        public int reelDelayMs = 700, reelRandomDelayMs, recastDelayMs;
        public ReelPlan afterReel = new ReelPlan();

        // #endif
        public void normalize() {
            // #if CHEAT
            reelDelayMs = Math.clamp(reelDelayMs, 0, 5000);
            reelRandomDelayMs = Math.clamp(reelRandomDelayMs, 0, 1000);
            recastDelayMs = Math.clamp(recastDelayMs, 0, 5000);
            if (afterReel == null || !afterReel.valid()) afterReel = new ReelPlan();
            // #endif
        }
    }

    // #if CHEAT
    public static final class StructureMark {
        public boolean enabled = true;
        public int color;
        public DiscoveryConfig discovery = new DiscoveryConfig();
        public boolean discoveryOverride = false;

        public DiscoveryConfig effectiveDiscovery(DiscoveryConfig defaults) {
            return discoveryOverride ? discovery : defaults;
        }

        public StructureMark(int color) {
            this.color = color;
        }
    }

    public static final class Hollows {
        public boolean enabled, tracers, repeatLobby, summaryHud;
        public DiscoveryConfig discovery = new DiscoveryConfig();
        public boolean distance = true, coordinates = true;
        public Map<String, StructureMark> targets = new LinkedHashMap<>();

        public Hollows() {
            normalize();
        }

        public void normalize() {
            if (discovery == null) discovery = new DiscoveryConfig();
            discovery.normalize();
            if (targets == null) targets = new LinkedHashMap<>();
            for (var t : HollowsPatterns.Type.values()) {
                if (targets.get(t.name()) == null)
                    targets.put(t.name(), new StructureMark(t.color));
                var mark = targets.get(t.name());
                if (mark.discovery == null) mark.discovery = new DiscoveryConfig();
                mark.discovery.normalize();
            }
        }
    }

    // #endif
    public static final class Corpses {
        public boolean enabled, tracers, distance = true;
        // #if CHEAT
        public boolean routeLine = false;
        public int routeColor = 0xff38bdf8;
        // #endif
        public DiscoveryConfig discovery = new DiscoveryConfig();
        public Map<String, Mark> types = new LinkedHashMap<>();

        public Corpses() {
            normalize();
        }

        public void normalize() {
            if (discovery == null) discovery = new DiscoveryConfig();
            discovery.normalize();
            if (types == null) types = new LinkedHashMap<>();
            for (var t : CorpseIdentity.values()) {
                if (types.get(t.name()) == null) types.put(t.name(), new Mark(t.color));
                var mark = types.get(t.name());
                if (mark.discovery == null) mark.discovery = new DiscoveryConfig();
                mark.discovery.normalize();
            }
        }
    }

    public static final class Hoppity {
        public boolean enabled, tracers, distance = true, alerts = true;
        // #if CHEAT
        public boolean showPresets;
        // #endif
        public int color = 0xffffaa33;
        public List<String> customHashes = new ArrayList<>();

        public Hoppity() {
            normalize();
        }

        public void normalize() {
            if (customHashes == null) customHashes = new ArrayList<>();
            customHashes.removeIf(s -> s == null || s.isBlank());
        }
    }
}
