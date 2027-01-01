package dev.sanctuaryorbs.safari;

import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.core.AdventureLocation;
import dev.sanctuaryorbs.esp.CustomEsp;
import dev.sanctuaryorbs.esp.EspCondition;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;

/** Standalone Critter Safari scanner for tiered critters, hidden mechanics, and uncaught uniques. */
public final class SafariEsp {
    private static List<CustomEsp.Target> targets = List.of();
    private static ClientLevel lastLevel;
    private static int ticks;
    private static final HashMap<String, String> skullTextureHashCache = new HashMap<>();

    private SafariEsp() {}

    public static List<CustomEsp.Target> targets() {
        return targets;
    }

    public static void clearTargets() {
        targets = List.of();
        ticks = 0;
    }

    public static void reset() {
        clearTargets();
        lastLevel = null;
        skullTextureHashCache.clear();
        SafariTracker.reset();
    }

    public static void tick() {
        var mc = Minecraft.getInstance();
        if (mc == null || OrbHudClient.config == null) {
            if (!targets.isEmpty()) clearTargets();
            return;
        }
        if (mc.level != lastLevel) {
            reset();
            lastLevel = mc.level;
        }
        if (mc.level == null || mc.player == null || !AdventureLocation.is("safari")) {
            if (SafariTracker.caughtCount() > 0) SafariTracker.reset();
            if (!targets.isEmpty()) clearTargets();
            ticks = 0;
            return;
        }
        var cfg = OrbHudClient.config.safari;
        if (!cfg.enabled) {
            if (!targets.isEmpty()) clearTargets();
            ticks = 0;
            return;
        }
        if (ticks++ % 4 != 0) return;
        if (skullTextureHashCache.size() > 512) skullTextureHashCache.clear();

        double maxDist = Math.clamp(cfg.maxDistance, 16, 256);
        double maxDistSq = maxDist * maxDist;
        double labelDistSq = (maxDist + 4.0) * (maxDist + 4.0);

        var candidates = new ArrayList<Entity>();
        var labels = new ArrayList<ArmorStand>();
        var namesMap = new HashMap<Entity, List<String>>();

        for (var entity : mc.level.entitiesForRendering()) {
            if (entity == mc.player || !entity.isAlive()) continue;
            double distSq = entity.distanceToSqr(mc.player);
            if (entity instanceof ArmorStand stand) {
                if (stand.hasCustomName() && stand.isInvisible() && distSq <= labelDistSq) {
                    labels.add(stand);
                }
                continue;
            }
            if (entity instanceof Display.TextDisplay) continue;
            if (distSq <= maxDistSq) {
                candidates.add(entity);
                var list = new ArrayList<String>(2);
                list.add(EspCondition.normalizeName(entity.getName().getString()));
                namesMap.put(entity, list);
            }
        }

        for (var stand : labels) {
            String labelName = EspCondition.normalizeName(stand.getName().getString());
            if (CustomEsp.isPlayerPetLabel(labelName)) continue;
            var below = stand.getBoundingBox().move(0, -1, 0).inflate(.25, .5, .25);
            List<Entity> nearby =
                    mc.level.getEntities(
                            stand,
                            below,
                            e ->
                                    e instanceof LivingEntity
                                            && !(e instanceof ArmorStand)
                                            && e != mc.player
                                            && e.isAlive());
            Entity best = null;
            double bestDist = Double.POSITIVE_INFINITY;
            for (var mob : nearby) {
                double d = mob.distanceToSqr(stand);
                if (d < bestDist) {
                    bestDist = d;
                    best = mob;
                }
            }
            if (best != null) {
                var mobNames = namesMap.get(best);
                if (mobNames != null) mobNames.add(labelName);
            }
        }

        var next = new ArrayList<CustomEsp.Target>();
        for (var entity : candidates) {
            var names = namesMap.get(entity);
            if (names == null) continue;
            String biomeId =
                    mc.level.getBiome(entity.blockPosition())
                            .unwrapKey()
                            .map(k -> k.identifier().toString())
                            .orElse("");
            String hiddenKind = detectHidden(entity, biomeId, names);
            boolean sparkling = SafariCritterCatalog.isSparklingNames(names);
            SafariCritterCatalog.Critter critter =
                    !hiddenKind.isEmpty()
                            ? SafariCritterCatalog.critterForHidden(hiddenKind)
                            : (entity instanceof LivingEntity
                                    ? SafariCritterCatalog.findInNames(names)
                                    : null);
            boolean uncaught = critter != null && SafariTracker.isUncaught(critter.id());
            var style = cfg.resolveStyle(critter, hiddenKind, sparkling, uncaught);
            if (style != null) next.add(new CustomEsp.Target(entity, style));
        }
        targets = List.copyOf(next);
    }

    private static String detectHidden(Entity entity, String biomeId, List<String> names) {
        if (entity instanceof Display.ItemDisplay itemDisplay) {
            ItemStack stack = itemDisplay.getItemStack();
            int interp = itemDisplay.getPosRotInterpolationDuration();
            if (SafariCritterCatalog.BIOME_CAVERN.equals(biomeId)
                    && interp == 0
                    && stack.is(Items.PLAYER_HEAD)
                    && SafariCritterCatalog.isRockmiteMoundHash(extractSkullHash(stack))) {
                return "rockmite_mound";
            }
            if (SafariCritterCatalog.BIOME_FOREST.equals(biomeId)
                    && stack.is(Items.DYED_SHULKER_BOX.green())) {
                return "hideonfloor";
            }
            if (SafariCritterCatalog.BIOME_HAUNTED.equals(biomeId)
                    && stack.is(Items.DYED_SHULKER_BOX.purple())) {
                return "hideonwall";
            }
            if (SafariCritterCatalog.BIOME_HAUNTED.equals(biomeId)
                    && interp == 3
                    && !stack.isEmpty()
                    && !stack.is(Items.PLAYER_HEAD)
                    && !stack.is(Items.DYED_SHULKER_BOX.purple())) {
                return "duplico";
            }
        } else if (entity instanceof Shulker shulker) {
            if (SafariCritterCatalog.BIOME_FOREST.equals(biomeId)
                    && shulker.getColor() == DyeColor.GREEN) {
                return "hideonfloor";
            }
            if (SafariCritterCatalog.BIOME_HAUNTED.equals(biomeId)
                    && shulker.getColor() == DyeColor.PURPLE) {
                return "hideonwall";
            }
        } else if (entity instanceof Bat && SafariCritterCatalog.BIOME_HAUNTED.equals(biomeId)) {
            return "bloodbat";
        }
        if (SafariCritterCatalog.BIOME_HAUNTED.equals(biomeId)) {
            for (String name : names) {
                if (name != null && name.contains("hideyho")) return "hideyho";
            }
        }
        return "";
    }

    private static String extractSkullHash(ItemStack stack) {
        ResolvableProfile profile = stack.get(DataComponents.PROFILE);
        if (profile == null) return "";
        try {
            var props = profile.partialProfile().properties().get("textures");
            for (var prop : props) {
                String val = prop.value();
                if (val == null || val.isEmpty()) continue;
                String hash = skullTextureHashCache.get(val);
                if (hash == null) {
                    hash = SafariCritterCatalog.extractTextureHash(val);
                    skullTextureHashCache.put(val, hash);
                }
                if (!hash.isEmpty()) return hash;
            }
        } catch (Exception ignored) {
        }
        return "";
    }
}
