package dev.sanctuaryorbs;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import dev.sanctuaryorbs.mixin.MinecraftClickAccess;

/**
 * Full-auto Experimentation Table loop controller (Cheat-only).
 * Decision methods are pure and client-independent for JUnit testing.
 */
public final class ExperimentFullAuto {
    public enum MenuKind {
        TABLE_MAIN,
        CHRONOMATRON_STAKES,
        ULTRASEQUENCER_STAKES,
        SUPERPAIRS_STAKES,
        EXPERIMENT_OVER,
        SUPERPAIRS_REWARDS,
        BOTTLES_OF_ENCHANTING,
        ACTIVE_GAME,
        OTHER
    }

    public enum Action { WAIT, CLICK, CLOSE, STOP }

    public record SlotInfo(int slot, String name, List<String> lore) {}
    public record Decision(Action action, int slot, String reason) {}

    private static final Pattern XP_LEVELS = Pattern.compile("(?i)(\\d[\\d,]*)\\s*xp\\s*levels?");
    private static final Pattern RENEWED = Pattern.compile("(?i)renewed\\s+(\\d+)\\s*/\\s*(\\d+)");
    private static final Pattern LEVEL_AFTER = Pattern.compile("(?i)level\\s+when\\s+applied\\s*:\\s*(\\d[\\d,]*)");

    private boolean active;
    private boolean waitingForReopen;
    private boolean waitingForClaim;
    private boolean pendingClick;
    private boolean pendingBottle;
    private int targetXpLevel;
    private int renewalsUsed;
    private int reopenAttempts;
    private int lastMenuId = -1;
    private int lastStateId = -1;
    private int lastSnapshotHash;
    private int lastXpLevel = -1;
    private long lastClickAt;
    private long screenEnteredAt;
    private long reopenReadyAt;
    private long superpairsZeroSince;
    private MenuKind lastMenuKind = MenuKind.OTHER;
    private Vec3 anchorPos;
    private String statusKey = "experiments.full_auto.idle";

    public boolean running() { return active; }
    public String statusKey() { return statusKey; }
    public int renewalsUsed() { return renewalsUsed; }
    public int targetXpLevel() { return targetXpLevel; }

    public static String clean(String text) {
        return text == null ? "" : text.replaceAll("(?i)§[0-9a-fk-orx]", "").strip();
    }

    public static MenuKind classifyTitle(String rawTitle) {
        String title = clean(rawTitle);
        String lower = title.toLowerCase(Locale.ROOT);
        if (lower.equals("experimentation table")) return MenuKind.TABLE_MAIN;
        if (lower.contains("chronomatron") && lower.contains("stakes")) return MenuKind.CHRONOMATRON_STAKES;
        if (lower.contains("ultrasequencer") && lower.contains("stakes")) return MenuKind.ULTRASEQUENCER_STAKES;
        if (lower.contains("superpairs") && lower.contains("stakes")) return MenuKind.SUPERPAIRS_STAKES;
        if (lower.equals("experiment over")) return MenuKind.EXPERIMENT_OVER;
        if (lower.equals("superpairs rewards")) return MenuKind.SUPERPAIRS_REWARDS;
        if (lower.equals("bottles of enchanting")) return MenuKind.BOTTLES_OF_ENCHANTING;
        if (lower.startsWith("chronomatron (") || lower.startsWith("ultrasequencer (") || lower.startsWith("superpairs (")) {
            return MenuKind.ACTIVE_GAME;
        }
        return MenuKind.OTHER;
    }

    public void start(Minecraft mc) {
        reset();
        if (mc.player == null || mc.level == null) return;
        active = true;
        anchorPos = mc.player.position();
        screenEnteredAt = nowMs();
        statusKey = "experiments.full_auto.running";
    }

    public void stop(String reasonKey, boolean notify) {
        boolean wasActive = active;
        active = false;
        waitingForReopen = false;
        waitingForClaim = false;
        pendingClick = false;
        pendingBottle = false;
        targetXpLevel = 0;
        reopenAttempts = 0;
        superpairsZeroSince = 0;
        lastMenuId = -1;
        lastStateId = -1;
        lastSnapshotHash = 0;
        lastMenuKind = MenuKind.OTHER;
        anchorPos = null;
        statusKey = reasonKey;
        if (wasActive && notify) {
            NotificationHud.message("clickgui", UiText.of(reasonKey).getString());
        }
    }

    public void reset() {
        active = false;
        waitingForReopen = false;
        waitingForClaim = false;
        pendingClick = false;
        pendingBottle = false;
        targetXpLevel = 0;
        renewalsUsed = 0;
        reopenAttempts = 0;
        lastMenuId = -1;
        lastStateId = -1;
        lastSnapshotHash = 0;
        lastXpLevel = -1;
        lastClickAt = 0;
        screenEnteredAt = 0;
        reopenReadyAt = 0;
        superpairsZeroSince = 0;
        lastMenuKind = MenuKind.OTHER;
        anchorPos = null;
        statusKey = "experiments.full_auto.idle";
    }

    public void expectClaimScreen(long now, int menuDelay) {
        if (!active) return;
        waitingForClaim = true;
        waitingForReopen = false;
        pendingClick = false;
        pendingBottle = false;
        superpairsZeroSince = 0;
        reopenReadyAt = now + Math.max(1500, menuDelay);
        statusKey = "experiments.full_auto.claiming";
    }

    void resetForTest(long now) {
        reset();
        active = true;
        screenEnteredAt = now;
        statusKey = "experiments.full_auto.running";
    }

    /** Pure decision engine used both in-game and in JUnit tests. */
    public Decision decide(MenuKind kind, List<SlotInfo> slots, int playerXpLevel, ExperimentConfig cfg, long now) {
        if (!active) return new Decision(Action.WAIT, -1, statusKey);
        return switch (kind) {
            case TABLE_MAIN -> decideTableMain(slots, playerXpLevel, cfg, now);
            case CHRONOMATRON_STAKES -> decideStakes(slots, cfg.chronomatronTier.itemName, 0, playerXpLevel, cfg, now, false);
            case ULTRASEQUENCER_STAKES -> decideStakes(slots, cfg.ultrasequencerTier.itemName, 0, playerXpLevel, cfg, now, false);
            case SUPERPAIRS_STAKES -> decideStakes(slots, cfg.superpairsTier.itemName, cfg.superpairsTier.xpCost, playerXpLevel, cfg, now, true);
            case EXPERIMENT_OVER, SUPERPAIRS_REWARDS -> decideClaim(slots, now);
            case BOTTLES_OF_ENCHANTING -> decideBottles(slots, playerXpLevel, cfg, now);
            case ACTIVE_GAME -> new Decision(Action.WAIT, -1, "experiments.full_auto.playing");
            case OTHER -> new Decision(Action.STOP, -1, "experiments.full_auto.unexpected_menu");
        };
    }

    private Decision decideTableMain(List<SlotInfo> slots, int playerXpLevel, ExperimentConfig cfg, long now) {
        waitingForReopen = false;
        waitingForClaim = false;
        reopenAttempts = 0;

        SlotInfo bottles = findByName(slots, "Experience Bottles");
        if (targetXpLevel > 0) {
            if (playerXpLevel >= targetXpLevel) {
                targetXpLevel = 0;
            } else if (!cfg.refillXp) {
                return new Decision(Action.STOP, -1, "experiments.full_auto.low_xp");
            } else if (bottles != null) {
                return new Decision(Action.CLICK, bottles.slot, "experiments.full_auto.opening_bottles");
            } else if (now - screenEnteredAt < 1500) {
                return new Decision(Action.WAIT, -1, "experiments.observing");
            } else {
                return new Decision(Action.STOP, -1, "experiments.full_auto.no_bottles");
            }
        }

        SlotInfo chrono = findByName(slots, "Chronomatron");
        if (cfg.chronomatron && chrono != null && loreContains(chrono.lore, "click to play")) {
            return new Decision(Action.CLICK, chrono.slot, "experiments.full_auto.open_chrono");
        }

        SlotInfo ultra = findByName(slots, "Ultrasequencer");
        if (cfg.ultrasequencer && ultra != null && loreContains(ultra.lore, "click to play")) {
            return new Decision(Action.CLICK, ultra.slot, "experiments.full_auto.open_ultra");
        }

        SlotInfo superpairs = findByName(slots, "Superpairs");
        if (cfg.superpairs && superpairs != null && loreContains(superpairs.lore, "click to play")) {
            int needed = cfg.superpairsTier.xpCost;
            if (playerXpLevel < needed) {
                if (!cfg.refillXp) return new Decision(Action.STOP, -1, "experiments.full_auto.low_xp");
                targetXpLevel = needed;
                if (bottles != null) return new Decision(Action.CLICK, bottles.slot, "experiments.full_auto.opening_bottles");
                return new Decision(Action.STOP, -1, "experiments.full_auto.no_bottles");
            }
            return new Decision(Action.CLICK, superpairs.slot, "experiments.full_auto.open_superpairs");
        }

        SlotInfo renew = findByName(slots, "Renew Experiments");
        if (renew != null) {
            if (isDailyRenewalMaxed(renew.lore)) {
                return new Decision(Action.STOP, -1, "experiments.full_auto.renew_limit");
            }
            if (cfg.maxRenewals > 0 && renewalsUsed >= cfg.maxRenewals) {
                return new Decision(Action.STOP, -1, "experiments.full_auto.max_renewals");
            }
            if (loreContains(renew.lore, "not enough bits") || loreContains(renew.lore, "need more bits")) {
                return new Decision(Action.STOP, -1, "experiments.full_auto.no_bits");
            }
            int xpCost = parseXpLevels(renew.lore);
            boolean lowXp = (xpCost > 0 && playerXpLevel < xpCost)
                || loreContains(renew.lore, "not enough xp")
                || loreContains(renew.lore, "need more xp");
            if (lowXp) {
                if (!cfg.refillXp) return new Decision(Action.STOP, -1, "experiments.full_auto.low_xp");
                targetXpLevel = Math.max(xpCost, 1);
                if (bottles != null) return new Decision(Action.CLICK, bottles.slot, "experiments.full_auto.opening_bottles");
                return new Decision(Action.STOP, -1, "experiments.full_auto.no_bottles");
            }
            if (loreContains(renew.lore, "click to purchase")) {
                return new Decision(Action.CLICK, renew.slot, "experiments.full_auto.renewing");
            }
            return new Decision(Action.STOP, -1, "experiments.full_auto.cannot_renew");
        }

        int nonEmpty = 0;
        for (var s : slots) if (!s.name.isEmpty()) nonEmpty++;
        if (nonEmpty < 4 && now - screenEnteredAt < 1500) {
            return new Decision(Action.WAIT, -1, "experiments.observing");
        }
        return new Decision(Action.STOP, -1, "experiments.full_auto.cannot_renew");
    }

    private Decision decideStakes(List<SlotInfo> slots, String wantedName, int fallbackCost, int playerXpLevel, ExperimentConfig cfg, long now, boolean checkXp) {
        SlotInfo target = findByName(slots, wantedName);
        if (target == null) {
            if (now - screenEnteredAt < 1500) return new Decision(Action.WAIT, -1, "experiments.observing");
            return new Decision(Action.STOP, -1, "experiments.full_auto.tier_missing");
        }
        if (checkXp) {
            int xpCost = parseXpLevels(target.lore);
            int needed = Math.max(xpCost, fallbackCost);
            boolean lowXp = (needed > 0 && playerXpLevel < needed) || loreContains(target.lore, "not enough xp");
            if (lowXp) {
                if (!cfg.refillXp) return new Decision(Action.STOP, -1, "experiments.full_auto.low_xp");
                targetXpLevel = needed;
                SlotInfo back = findByName(slots, "Go Back");
                if (back != null) return new Decision(Action.CLICK, back.slot, "experiments.full_auto.refill_xp");
                return new Decision(Action.CLOSE, -1, "experiments.full_auto.refill_xp");
            }
        }
        if (loreContains(target.lore, "click to play")) {
            return new Decision(Action.CLICK, target.slot, "experiments.full_auto.select_tier");
        }
        return new Decision(Action.STOP, -1, "experiments.full_auto.tier_locked");
    }

    private Decision decideClaim(List<SlotInfo> slots, long now) {
        for (var s : slots) {
            if (s.name.equalsIgnoreCase("Decline")) continue;
            if (loreContains(s.lore, "click to claim")) {
                return new Decision(Action.CLICK, s.slot, "experiments.full_auto.claiming");
            }
        }
        if (now - screenEnteredAt < 1500) return new Decision(Action.WAIT, -1, "experiments.observing");
        return new Decision(Action.STOP, -1, "experiments.full_auto.claim_missing");
    }

    private Decision decideBottles(List<SlotInfo> slots, int playerXpLevel, ExperimentConfig cfg, long now) {
        if (!cfg.refillXp) return new Decision(Action.STOP, -1, "experiments.full_auto.low_xp");
        if (targetXpLevel <= 0 || playerXpLevel >= targetXpLevel) {
            targetXpLevel = 0;
            SlotInfo back = findByName(slots, "Go Back");
            if (back != null) return new Decision(Action.CLICK, back.slot, "experiments.full_auto.back_to_table");
            return new Decision(Action.CLOSE, -1, "experiments.full_auto.back_to_table");
        }
        int nonEmpty = 0;
        for (var s : slots) if (!s.name.isEmpty()) nonEmpty++;
        if (nonEmpty < 3 && now - screenEnteredAt < 1500) {
            return new Decision(Action.WAIT, -1, "experiments.observing");
        }
        int bottleSlot = selectBottle(slots, playerXpLevel, targetXpLevel);
        if (bottleSlot < 0) return new Decision(Action.STOP, -1, "experiments.full_auto.no_bottles");
        return new Decision(Action.CLICK, bottleSlot, "experiments.full_auto.consuming_xp");
    }

    /**
     * Picks the best owned experience bottle from Bottles of Enchanting.
     * - Small gap -> Grand (or Normal if Normal alone reaches the target).
     * - Large gap -> Titanic (falls back to Grand if no Titanic owned).
     * - NEVER selects Colossal Experience Bottle.
     * - NEVER selects Bazaar-buy ("missing some of the cost" / "✖" / "Click to buy").
     */
    public static int selectBottle(List<SlotInfo> slots, int currentXp, int neededXp) {
        SlotInfo normal = null, grand = null, titanic = null;
        for (var s : slots) {
            String lower = s.name.toLowerCase(Locale.ROOT);
            if (!lower.contains("experience bottle")) continue;
            if (lower.contains("colossal")) continue;
            if (!isBottleOwned(s)) continue;
            if (lower.contains("titanic")) titanic = s;
            else if (lower.contains("grand")) grand = s;
            else if (lower.equals("experience bottle")) normal = s;
        }
        if (normal == null && grand == null && titanic == null) return -1;

        int normalAfter = normal != null ? parseLevelAfter(normal.lore) : -1;
        if (normal != null && normalAfter >= neededXp) return normal.slot;

        int gap = Math.max(0, neededXp - currentXp);
        int grandAfter = grand != null ? parseLevelAfter(grand.lore) : -1;
        boolean smallGap;
        if (grand != null && grandAfter > currentXp) {
            int grandGain = grandAfter - currentXp;
            smallGap = grandAfter >= neededXp || gap <= grandGain * 2;
        } else {
            smallGap = gap <= 60;
        }

        if (smallGap) {
            if (grand != null) return grand.slot;
            if (titanic != null) return titanic.slot;
            return normal.slot;
        } else {
            if (titanic != null) return titanic.slot;
            if (grand != null) return grand.slot;
            return normal.slot;
        }
    }

    static boolean isBottleOwned(SlotInfo s) {
        for (String line : s.lore) {
            String lower = line.toLowerCase(Locale.ROOT);
            if (line.contains("✖") || lower.contains("missing some of the cost") || lower.contains("click to buy")) {
                return false;
            }
        }
        return true;
    }

    static boolean isDailyRenewalMaxed(List<String> lore) {
        for (String line : lore) {
            String lower = line.toLowerCase(Locale.ROOT);
            Matcher m = RENEWED.matcher(lower);
            if (m.find()) {
                int used = Integer.parseInt(m.group(1));
                int max = Integer.parseInt(m.group(2));
                if (used >= max) return true;
            }
            if (lower.contains("cannot renew") || lower.contains("max renewals")
                || lower.contains("maximum renewals") || lower.contains("come back tomorrow")
                || lower.contains("no renewals left")) {
                return true;
            }
        }
        return false;
    }

    static int parseXpLevels(List<String> lore) {
        for (String line : lore) {
            Matcher m = XP_LEVELS.matcher(line);
            if (m.find()) {
                try { return Integer.parseInt(m.group(1).replace(",", "")); }
                catch (NumberFormatException ignored) {}
            }
        }
        return 0;
    }

    static int parseLevelAfter(List<String> lore) {
        for (String line : lore) {
            Matcher m = LEVEL_AFTER.matcher(line);
            if (m.find()) {
                try { return Integer.parseInt(m.group(1).replace(",", "")); }
                catch (NumberFormatException ignored) {}
            }
        }
        return -1;
    }

    private static SlotInfo findByName(List<SlotInfo> slots, String exactName) {
        for (var s : slots) if (s.name.equalsIgnoreCase(exactName)) return s;
        return null;
    }

    private static boolean loreContains(List<String> lore, String needleLower) {
        for (String line : lore) if (line.toLowerCase(Locale.ROOT).contains(needleLower)) return true;
        return false;
    }

    public boolean tick(Minecraft mc, SuperpairsHandler pairs, SequenceExperiment sequence, String activeType, java.util.function.Consumer<Runnable> withSending) {
        var c = OrbHudClient.config.experiments;
        if (!active) return false;
        if (!c.enabled || !c.fullAuto || mc.player == null || mc.level == null || !mc.player.isAlive() || !(OrbHudClient.onSkyblock() || ExperimentSimulator.isActiveClient(mc))) {
            stop("experiments.full_auto.stopped", false);
            return false;
        }
        long now = nowMs();
        boolean focused = mc.isWindowActive() && mc.gui.overlay() == null;

        if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            lastMenuKind = MenuKind.OTHER;
            lastMenuId = -1;
            pendingClick = false;
            pendingBottle = false;
            if (waitingForClaim && !waitingForReopen) {
                if (now >= reopenReadyAt) {
                    waitingForClaim = false;
                    waitingForReopen = true;
                    reopenReadyAt = now;
                }
                return false;
            }
            if (!waitingForReopen) {
                stop("experiments.manual_pause", true);
                return false;
            }
            if (anchorPos != null && mc.player.position().distanceTo(anchorPos) > 2.5) {
                stop("experiments.full_auto.moved", true);
                return false;
            }
            if (!focused) {
                statusKey = "experiments.foreground";
                return false;
            }
            statusKey = "experiments.full_auto.reopening";
            if (now < reopenReadyAt) return false;
            if (reopenAttempts >= 3) {
                stop("experiments.full_auto.reopen_failed", true);
                return false;
            }
            if (mc.hitResult == null || mc.hitResult.getType() == HitResult.Type.MISS) {
                stop("experiments.full_auto.no_table", true);
                return false;
            }
            reopenAttempts++;
            reopenReadyAt = now + 1500;
            ((MinecraftClickAccess) mc).lus$use();
            return false;
        }

        if (!(screen.getMenu() instanceof ChestMenu menu)) return false;
        MenuKind kind = classifyTitle(screen.getTitle().getString());
        if (kind == MenuKind.OTHER) {
            stop("experiments.full_auto.unexpected_menu", true);
            return false;
        }

        if (kind != lastMenuKind || menu.containerId != lastMenuId) {
            lastMenuKind = kind;
            lastMenuId = menu.containerId;
            screenEnteredAt = now;
            pendingClick = false;
            pendingBottle = false;
            lastStateId = menu.getStateId();
            superpairsZeroSince = 0;
            if (kind == MenuKind.TABLE_MAIN) {
                waitingForReopen = false;
                waitingForClaim = false;
                reopenAttempts = 0;
            } else if (kind == MenuKind.EXPERIMENT_OVER || kind == MenuKind.SUPERPAIRS_REWARDS) {
                waitingForClaim = false;
                waitingForReopen = false;
            }
        }

        if (kind == MenuKind.ACTIVE_GAME) {
            waitingForReopen = false;
            waitingForClaim = false;
            statusKey = "experiments.full_auto.playing";
            if (activeType.equals("Superpairs")) {
                if (pairs.remaining() == 0) {
                    if (superpairsZeroSince == 0) superpairsZeroSince = now;
                    if (now - superpairsZeroSince >= 1500) {
                        expectClaimScreen(now, c.menuDelay);
                        mc.player.closeContainer();
                        return true;
                    }
                } else {
                    superpairsZeroSince = 0;
                    if (!pairs.running() && "experiments.no_target".equals(pairs.reason())) {
                        expectClaimScreen(now, c.menuDelay);
                        mc.player.closeContainer();
                        return true;
                    }
                }
            } else if (sequence != null) {
                if ((c.autoClose && sequence.readyToClose(c.serumCount, c.maxXp)) || "experiments.complete".equals(sequence.reason())) {
                    expectClaimScreen(now, c.menuDelay);
                    mc.player.closeContainer();
                    return true;
                }
            }
            return false;
        }

        if (!focused) {
            statusKey = "experiments.foreground";
            return false;
        }

        var slots = snapshot(menu);
        int snapshotHash = slots.hashCode();
        int xpLevel = mc.player.experienceLevel;

        if (pendingClick) {
            boolean changed = menu.getStateId() != lastStateId || snapshotHash != lastSnapshotHash || xpLevel != lastXpLevel;
            if (changed && now - lastClickAt >= c.menuDelay) {
                pendingClick = false;
                pendingBottle = false;
            } else {
                long limit = pendingBottle ? 3000 : 5000;
                if (now - lastClickAt >= limit) {
                    stop("experiments.full_auto.timeout", true);
                }
                return true;
            }
        }

        if (now - lastClickAt < c.menuDelay) return true;

        Decision decision = decide(kind, slots, xpLevel, c, now);
        statusKey = decision.reason;

        switch (decision.action) {
            case WAIT -> { return true; }
            case STOP -> { stop(decision.reason, true); return true; }
            case CLOSE -> {
                if (kind == MenuKind.SUPERPAIRS_STAKES) {
                    waitingForReopen = true;
                    reopenReadyAt = now + c.menuDelay;
                }
                pendingClick = false;
                lastClickAt = now;
                mc.player.closeContainer();
                return true;
            }
            case CLICK -> {
                if (mc.gameMode == null || decision.slot < 0 || decision.slot >= menu.getRowCount() * 9) return true;
                if (decision.reason.equals("experiments.full_auto.renewing")) renewalsUsed++;
                if (decision.reason.equals("experiments.full_auto.claiming")) {
                    waitingForReopen = true;
                    reopenReadyAt = now + c.menuDelay;
                }
                pendingClick = true;
                pendingBottle = kind == MenuKind.BOTTLES_OF_ENCHANTING && decision.reason.equals("experiments.full_auto.consuming_xp");
                lastClickAt = now;
                lastStateId = menu.getStateId();
                lastSnapshotHash = snapshotHash;
                lastXpLevel = xpLevel;
                withSending.accept(() -> mc.gameMode.handleContainerInput(menu.containerId, decision.slot, 0, ContainerInput.PICKUP, mc.player));
                return true;
            }
        }
        return true;
    }

    private static List<SlotInfo> snapshot(ChestMenu menu) {
        int chestSize = menu.getRowCount() * 9;
        var list = new ArrayList<SlotInfo>(chestSize);
        for (int i = 0; i < chestSize; i++) {
            var stack = menu.getSlot(i).getItem();
            if (stack.isEmpty()) list.add(new SlotInfo(i, "", List.of()));
            else list.add(new SlotInfo(i, ExperimentRewards.name(stack), ExperimentRewards.lore(stack)));
        }
        return list;
    }

    private static long nowMs() { return System.nanoTime() / 1_000_000L; }
}
