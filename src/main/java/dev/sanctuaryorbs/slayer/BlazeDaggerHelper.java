package dev.sanctuaryorbs.slayer;

import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.core.AdventureLocation;
import dev.sanctuaryorbs.itemlist.ItemIdentity;
import dev.sanctuaryorbs.mixin.MinecraftAccessor;
import dev.sanctuaryorbs.slayer.BlazeDaggerConfig.Mode;
import dev.sanctuaryorbs.slayer.BlazeDaggerLogic.DaggerFamily;
import dev.sanctuaryorbs.slayer.BlazeDaggerLogic.Decision;
import dev.sanctuaryorbs.slayer.BlazeDaggerLogic.HellionShield;
import dev.sanctuaryorbs.slayer.BlazeDaggerLogic.HotbarSnapshot;
import dev.sanctuaryorbs.slayer.BlazeDaggerLogic.ShieldCandidate;
import dev.sanctuaryorbs.slayer.BlazeDaggerLogic.ShieldReading;
import dev.sanctuaryorbs.ui.UiText;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Runtime coordinator for Blaze Slayer Dagger Helper. Fixes NoammAddons' infinite click lock,
 * double-call activeShield reversal, missing lore sync, unsorted armor stand picking, and
 * unnecessary swap/RTT stalling. Adds 1-hit prediction, Demonsplit/reform pre-attuning, post-kill
 * reset, Semi-Manual (Right-Click) mode, and lightweight HUD snapshots.
 */
public final class BlazeDaggerHelper {
    public enum HudMode {
        COMBAT,
        PREDICT,
        PREP,
        RESET
    }

    public record HudSnapshot(
            HellionShield currentShield,
            int hitsLeft,
            HellionShield nextShield,
            HudMode hudMode,
            boolean matched,
            long updatedAtMs) {}

    private record StandPos(double x, double y, double z) {
        double distSq(double ox, double oy, double oz) {
            double dx = x - ox;
            double dy = y - oy;
            double dz = z - oz;
            return dx * dx + dy * dy + dz * dz;
        }
    }

    private record SceneScan(
            List<ShieldCandidate> candidates,
            boolean mainBossPresent,
            HellionShield mainBossShield,
            boolean demonPresent) {
        static final SceneScan EMPTY = new SceneScan(List.of(), false, null, false);
    }

    private static final BlazeDaggerLogic.Tracker tracker = new BlazeDaggerLogic.Tracker();
    private static ClientLevel lastLevel;
    private static boolean syntheticUse;
    private static ShieldCandidate lastLockedCandidate;
    private static long lastLockedAtMs;
    private static volatile HudSnapshot hudSnapshot;

    private BlazeDaggerHelper() {}

    public static void reset() {
        tracker.reset();
        lastLevel = null;
        syntheticUse = false;
        lastLockedCandidate = null;
        lastLockedAtMs = 0L;
        hudSnapshot = null;
    }

    public static HudSnapshot hudSnapshot() {
        return hudSnapshot;
    }

    private static boolean isContextActive(Minecraft mc, BlazeDaggerConfig cfg) {
        if (cfg == null || !cfg.enabled) return false;
        if (mc == null || mc.player == null || mc.level == null || mc.gameMode == null) {
            return false;
        }
        if (mc.gui.screen() != null) return false;
        return !cfg.crimsonIsleOnly || AdventureLocation.is("crimson_isle");
    }

    private static HotbarSnapshot snapshotHotbar(LocalPlayer player) {
        var inv = player.getInventory();
        int selected = inv.getSelectedSlot();
        int twilightSlot = -1;
        HellionShield twilightLore = null;
        int firedustSlot = -1;
        HellionShield firedustLore = null;
        DaggerFamily heldFamily = null;

        for (int i = 0; i < 9; i++) {
            ItemStack stack = inv.getItem(i);
            if (stack == null || stack.isEmpty()) continue;
            DaggerFamily family = DaggerFamily.fromSkyblockId(ItemIdentity.skyblockId(stack));
            if (family == null) continue;
            if (i == selected) heldFamily = family;
            if (family == DaggerFamily.TWILIGHT && twilightSlot < 0) {
                twilightSlot = i;
                twilightLore = readAttunement(stack, family);
            } else if (family == DaggerFamily.FIREDUST && firedustSlot < 0) {
                firedustSlot = i;
                firedustLore = readAttunement(stack, family);
            }
        }
        return new HotbarSnapshot(
                selected, heldFamily, twilightSlot, twilightLore, firedustSlot, firedustLore);
    }

    private static HellionShield readAttunement(ItemStack stack, DaggerFamily family) {
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore == null || lore.lines().isEmpty()) return null;
        var lines = new ArrayList<String>(lore.lines().size());
        for (var line : lore.lines()) {
            lines.add(line.getString());
        }
        return BlazeDaggerLogic.parseAttunementFromLore(family, lines);
    }

    private static SceneScan scanScene(ClientLevel level) {
        var bossStands = new ArrayList<StandPos>(2);
        var demonStands = new ArrayList<StandPos>(4);
        var rawShields = new ArrayList<RawShield>(6);

        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof ArmorStand stand)) continue;
            Component display = stand.getDisplayName();
            if (display == null) continue;
            String raw = display.getString();
            if (raw.isEmpty()) continue;
            String upper = BlazeDaggerLogic.stripFormatting(raw).toUpperCase(Locale.ROOT);
            if (upper.contains("INFERNO DEMONLORD")) {
                bossStands.add(new StandPos(stand.getX(), stand.getY(), stand.getZ()));
            } else if (upper.contains("QUAZII") || upper.contains("TYPHOEUS")) {
                demonStands.add(new StandPos(stand.getX(), stand.getY(), stand.getZ()));
            }
            ShieldReading reading = BlazeDaggerLogic.parseShieldReading(raw);
            if (reading != null) {
                rawShields.add(new RawShield(reading, stand.getX(), stand.getY(), stand.getZ()));
            }
        }
        if (rawShields.isEmpty() && bossStands.isEmpty() && demonStands.isEmpty()) {
            return SceneScan.EMPTY;
        }

        var candidates = new ArrayList<ShieldCandidate>(rawShields.size());
        HellionShield mainBossShield = null;
        double bestBossDistSq = Double.POSITIVE_INFINITY;
        for (var rs : rawShields) {
            double nearBoss = nearestDistSq(bossStands, rs.x, rs.y, rs.z);
            double nearDemon = nearestDistSq(demonStands, rs.x, rs.y, rs.z);
            boolean isDemon =
                    !demonStands.isEmpty()
                            && nearDemon <= 15.25
                            && nearDemon < nearBoss;
            if (!isDemon && nearBoss < bestBossDistSq && nearBoss <= 20.0) {
                bestBossDistSq = nearBoss;
                mainBossShield = rs.reading.shield();
            }
            candidates.add(
                    new ShieldCandidate(
                            rs.reading.shield(),
                            rs.reading.hitsLeft(),
                            isDemon,
                            rs.x,
                            rs.y,
                            rs.z));
        }
        if (mainBossShield == null && !bossStands.isEmpty()) {
            for (var c : candidates) {
                if (!c.isDemonMinion()) {
                    mainBossShield = c.shield();
                    break;
                }
            }
        }
        return new SceneScan(
                candidates, !bossStands.isEmpty(), mainBossShield, !demonStands.isEmpty());
    }

    private record RawShield(ShieldReading reading, double x, double y, double z) {}

    private static double nearestDistSq(List<StandPos> stands, double x, double y, double z) {
        double best = Double.POSITIVE_INFINITY;
        for (var s : stands) {
            double d = s.distSq(x, y, z);
            if (d < best) best = d;
        }
        return best;
    }

    private static ShieldCandidate detectTargetCandidate(
            Minecraft mc, BlazeDaggerConfig cfg, SceneScan scan) {
        var player = mc.player;
        var level = mc.level;
        if (player == null || level == null || scan.candidates().isEmpty()) return null;

        double range = cfg.targetRange;
        Vec3 start = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 end = start.add(look.scale(range));

        var blockHit =
                level.clip(
                        new ClipContext(
                                start,
                                end,
                                ClipContext.Block.OUTLINE,
                                ClipContext.Fluid.NONE,
                                player));
        double clipDist = blockHit.getLocation().distanceTo(start);
        AABB searchBox = player.getBoundingBox().expandTowards(look.scale(range)).inflate(1.0);
        EntityHitResult entityHit =
                ProjectileUtil.getEntityHitResult(
                        player,
                        start,
                        end,
                        searchBox,
                        e ->
                                !e.isSpectator()
                                        && e.isPickable()
                                        && e != player
                                        && !(e instanceof ArmorStand),
                        clipDist * clipDist);
        if (entityHit != null) {
            Entity target = entityHit.getEntity();
            ShieldCandidate matched =
                    BlazeDaggerLogic.selectCandidateForEntity(
                            target.getX(), target.getY(), target.getZ(), scan.candidates());
            if (matched != null) return matched;
        }

        if (cfg.fallbackNearestInCone) {
            return BlazeDaggerLogic.selectFallbackCandidateInCone(
                    start.x, start.y, start.z, look.x, look.y, look.z, range, scan.candidates());
        }
        return null;
    }

    public static void tick() {
        var mc = Minecraft.getInstance();
        if (mc == null || OrbHudClient.config == null) return;
        var cfg = OrbHudClient.config.blazeDagger;
        if (mc.level != lastLevel) {
            tracker.reset();
            lastLockedCandidate = null;
            lastLockedAtMs = 0L;
            hudSnapshot = null;
            lastLevel = mc.level;
        }
        if (!isContextActive(mc, cfg)) {
            hudSnapshot = null;
            return;
        }

        HotbarSnapshot hotbar = snapshotHotbar(mc.player);
        long now = System.currentTimeMillis();
        tracker.reconcileHotbar(hotbar, now, cfg.attuneRetryTimeoutMs);

        SceneScan scan = scanScene(mc.level);
        tracker.observeScene(scan.mainBossPresent(), scan.mainBossShield(), scan.demonPresent(), now);

        ShieldCandidate candidate = detectTargetCandidate(mc, cfg, scan);
        if (candidate != null) {
            lastLockedCandidate = candidate;
            lastLockedAtMs = now;
            tracker.cancelPostKillReset();
        } else if (now - lastLockedAtMs > 250L) {
            lastLockedCandidate = null;
        }

        HellionShield effectiveTarget = tracker.resolveTargetShield(candidate, now);
        boolean predicting = tracker.isPredictionFiring(now);

        if (cfg.mode == Mode.AUTO) {
            if (effectiveTarget != null && hotbar.heldFamily() != null) {
                executeDecision(mc, tracker.decideAuto(hotbar, effectiveTarget, cfg, now), now);
                updateHud(
                        effectiveTarget,
                        candidate != null ? candidate.hitsLeft() : -1,
                        predicting ? null : nextDisplayShield(candidate, effectiveTarget),
                        predicting ? HudMode.PREDICT : HudMode.COMBAT,
                        isMatched(hotbar, effectiveTarget, cfg, now),
                        now);
                return;
            }
            if (cfg.preAttuneDowntime && hotbar.heldFamily() != null) {
                HellionShield preTarget = tracker.activeReformPreAttune(now);
                if (preTarget == null && !scan.mainBossPresent() && scan.demonPresent()) {
                    preTarget =
                            BlazeDaggerLogic.selectDowntimeDemonShield(
                                    mc.player.getX(),
                                    mc.player.getY(),
                                    mc.player.getZ(),
                                    scan.candidates(),
                                    16.0);
                }
                if (preTarget != null) {
                    executeDecision(mc, tracker.decidePreAttune(hotbar, preTarget, cfg, now), now);
                    updateHud(
                            preTarget,
                            -1,
                            null,
                            HudMode.PREP,
                            isMatched(hotbar, preTarget, cfg, now),
                            now);
                    return;
                }
            }
            if (cfg.postKillReset && tracker.isPostKillResetActive(now)) {
                executeDecision(mc, tracker.decidePostKillReset(hotbar, cfg, now), now);
                updateHud(HellionShield.ASHEN, -1, HellionShield.SPIRIT, HudMode.RESET, true, now);
                return;
            }
        } else {
            // Semi-Manual mode: never auto-swap or auto-click on tick; only update HUD hint
            if (effectiveTarget != null) {
                updateHud(
                        effectiveTarget,
                        candidate != null ? candidate.hitsLeft() : -1,
                        predicting ? null : nextDisplayShield(candidate, effectiveTarget),
                        predicting ? HudMode.PREDICT : HudMode.COMBAT,
                        isMatched(hotbar, effectiveTarget, cfg, now),
                        now);
                return;
            }
            if (cfg.preAttuneDowntime) {
                HellionShield preTarget = tracker.activeReformPreAttune(now);
                if (preTarget == null && !scan.mainBossPresent() && scan.demonPresent()) {
                    preTarget =
                            BlazeDaggerLogic.selectDowntimeDemonShield(
                                    mc.player.getX(),
                                    mc.player.getY(),
                                    mc.player.getZ(),
                                    scan.candidates(),
                                    16.0);
                }
                if (preTarget != null) {
                    updateHud(
                            preTarget,
                            -1,
                            null,
                            HudMode.PREP,
                            isMatched(hotbar, preTarget, cfg, now),
                            now);
                    return;
                }
            }
        }
        if (hudSnapshot != null && now - hudSnapshot.updatedAtMs() > 600L) {
            hudSnapshot = null;
        }
    }

    private static HellionShield nextDisplayShield(
            ShieldCandidate candidate, HellionShield effectiveTarget) {
        if (effectiveTarget == null) return null;
        if (candidate != null && !candidate.isDemonMinion()) {
            return effectiveTarget.nextInCycle();
        }
        if (candidate != null && candidate.isDemonMinion()) {
            return effectiveTarget.other();
        }
        return null;
    }

    private static boolean isMatched(
            HotbarSnapshot hotbar, HellionShield target, BlazeDaggerConfig cfg, long now) {
        if (hotbar == null || target == null) return false;
        DaggerFamily family = target.dagger();
        if (hotbar.heldFamily() != family) return false;
        return tracker.effectiveShield(family, hotbar.loreOf(family), now, cfg.attuneRetryTimeoutMs)
                == target;
    }

    private static void updateHud(
            HellionShield current,
            int hitsLeft,
            HellionShield next,
            HudMode mode,
            boolean matched,
            long now) {
        hudSnapshot = new HudSnapshot(current, hitsLeft, next, mode, matched, now);
    }

    private static void executeDecision(Minecraft mc, Decision decision, long now) {
        if (decision == null || mc.player == null) return;
        switch (decision.kind()) {
            case SWAP_SLOT_ONLY -> {
                mc.player.getInventory().setSelectedSlot(decision.targetSlot());
                tracker.markHotbarSwapped(now);
            }
            case ATTUNE_ONLY ->
                    triggerSyntheticUse(mc, decision.targetDagger(), decision.targetShield(), now);
            case SWAP_SLOT_AND_ATTUNE -> {
                mc.player.getInventory().setSelectedSlot(decision.targetSlot());
                tracker.markHotbarSwapped(now);
                triggerSyntheticUse(mc, decision.targetDagger(), decision.targetShield(), now);
            }
            default -> {}
        }
    }

    private static void triggerSyntheticUse(
            Minecraft mc, DaggerFamily family, HellionShield target, long now) {
        if (mc.player == null || mc.player.isHandsBusy()) return;
        tracker.markAttuneTriggered(family, target, now);
        syntheticUse = true;
        try {
            ((MinecraftAccessor) mc).lus$use();
        } finally {
            syntheticUse = false;
        }
    }

    public static void onAttack() {
        var mc = Minecraft.getInstance();
        if (mc == null || OrbHudClient.config == null) return;
        var cfg = OrbHudClient.config.blazeDagger;
        if (!cfg.predictLastHit || !isContextActive(mc, cfg)) return;
        long now = System.currentTimeMillis();
        ShieldCandidate candidate =
                (lastLockedCandidate != null && now - lastLockedAtMs <= 150L)
                        ? lastLockedCandidate
                        : detectTargetCandidate(mc, cfg, scanScene(mc.level));
        if (candidate == null) return;
        tracker.armLastHitPrediction(candidate, snapshotHotbar(mc.player), cfg, now);
    }

    /**
     * Intercepts vanilla {@code startUseItem()} in SEMI_MANUAL mode. Returns {@code true} to
     * cancel the vanilla right-click when only swapping hotbar slots.
     */
    public static boolean onStartUseItem() {
        if (syntheticUse) return false;
        var mc = Minecraft.getInstance();
        if (mc == null || OrbHudClient.config == null) return false;
        var cfg = OrbHudClient.config.blazeDagger;
        if (cfg == null || !cfg.enabled || cfg.mode != Mode.SEMI_MANUAL) return false;
        if (!isContextActive(mc, cfg)) return false;

        HotbarSnapshot hotbar = snapshotHotbar(mc.player);
        if (hotbar.heldFamily() == null) return false;

        long now = System.currentTimeMillis();
        SceneScan scan = scanScene(mc.level);
        ShieldCandidate candidate = detectTargetCandidate(mc, cfg, scan);
        HellionShield target = tracker.resolveTargetShield(candidate, now);
        if (target == null && cfg.preAttuneDowntime) {
            target = tracker.activeReformPreAttune(now);
            if (target == null && !scan.mainBossPresent() && scan.demonPresent()) {
                target =
                        BlazeDaggerLogic.selectDowntimeDemonShield(
                                mc.player.getX(),
                                mc.player.getY(),
                                mc.player.getZ(),
                                scan.candidates(),
                                16.0);
            }
        }
        if (target == null) return false;

        Decision decision = tracker.decideSemiManual(hotbar, target, cfg, now);
        return switch (decision.kind()) {
            case SWAP_SLOT_ONLY -> {
                mc.player.getInventory().setSelectedSlot(decision.targetSlot());
                tracker.markHotbarSwapped(now);
                yield true;
            }
            case SWAP_SLOT_AND_ATTUNE -> {
                mc.player.getInventory().setSelectedSlot(decision.targetSlot());
                tracker.markHotbarSwapped(now);
                tracker.markAttuneTriggered(decision.targetDagger(), decision.targetShield(), now);
                yield false;
            }
            case ATTUNE_ONLY -> {
                tracker.markAttuneTriggered(decision.targetDagger(), decision.targetShield(), now);
                yield false;
            }
            case NONE -> false;
        };
    }

    public static void onSubtitle(Component text) {
        if (text == null || OrbHudClient.config == null || !OrbHudClient.config.blazeDagger.enabled) {
            return;
        }
        HellionShield shield = HellionShield.parseText(text.getString());
        if (shield != null) {
            tracker.onSubtitleConfirmed(shield, System.currentTimeMillis());
        }
    }

    public static void onInventoryUpdated() {
        var mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || OrbHudClient.config == null) return;
        var cfg = OrbHudClient.config.blazeDagger;
        if (!cfg.enabled) return;
        HotbarSnapshot hotbar = snapshotHotbar(mc.player);
        tracker.reconcileHotbar(hotbar, System.currentTimeMillis(), cfg.attuneRetryTimeoutMs);
    }

    public static void onChatMessage(String raw) {
        if (raw == null || OrbHudClient.config == null) return;
        var cfg = OrbHudClient.config.blazeDagger;
        if (!cfg.enabled || !cfg.postKillReset) return;
        if (!BlazeDaggerLogic.isSlayerBossSlainMessage(raw)) return;
        var mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return;
        if (cfg.crimsonIsleOnly && !AdventureLocation.is("crimson_isle")) return;
        HotbarSnapshot hotbar = snapshotHotbar(mc.player);
        tracker.startPostKillReset(
                hotbar.selectedSlot(), hotbar.heldFamily() != null, System.currentTimeMillis());
    }

    public static String status() {
        var mc = Minecraft.getInstance();
        if (OrbHudClient.config == null) return "";
        var cfg = OrbHudClient.config.blazeDagger;
        boolean zh = UiText.isZh();
        if (!cfg.enabled) return zh ? "已关闭" : "Disabled";

        String modeText =
                cfg.mode == Mode.AUTO
                        ? (zh ? "全自动" : "Auto")
                        : (zh ? "半手动（右键）" : "Semi-Manual (RMB)");
        if (mc == null || mc.player == null) {
            return (zh ? "等待进服 | " : "Standby | ") + modeText;
        }
        boolean inArea = !cfg.crimsonIsleOnly || AdventureLocation.is("crimson_isle");
        HotbarSnapshot hotbar = snapshotHotbar(mc.player);
        long now = System.currentTimeMillis();
        String tw =
                hotbar.twilightSlot() >= 0
                        ? tracker.effectiveShield(
                                        DaggerFamily.TWILIGHT,
                                        hotbar.twilightLore(),
                                        now,
                                        cfg.attuneRetryTimeoutMs)
                                .displayName()
                        : (zh ? "未携带" : "Missing");
        String fd =
                hotbar.firedustSlot() >= 0
                        ? tracker.effectiveShield(
                                        DaggerFamily.FIREDUST,
                                        hotbar.firedustLore(),
                                        now,
                                        cfg.attuneRetryTimeoutMs)
                                .displayName()
                        : (zh ? "未携带" : "Missing");
        return (inArea ? (zh ? "生效中" : "Active") : (zh ? "不在绯红群岛" : "Waiting for Crimson Isle"))
                + " | "
                + modeText
                + " | Twilight: "
                + tw
                + " / Firedust: "
                + fd;
    }
}
