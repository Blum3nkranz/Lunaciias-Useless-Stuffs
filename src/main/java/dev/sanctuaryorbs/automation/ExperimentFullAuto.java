package dev.sanctuaryorbs.automation;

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
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.core.SkyblockContext;
import dev.sanctuaryorbs.hud.NotificationHud;
import dev.sanctuaryorbs.ui.UiText;

/**
 * Full-auto Experimentation Table loop controller (Cheat-only). Decision methods are pure and
 * client-independent for JUnit testing.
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
        BAZAAR_CONFIRM,
        ACTIVE_GAME,
        OTHER
    }

    public enum Action {
        WAIT,
        CLICK,
        CLOSE,
        STOP
    }

    public record SlotInfo(int slot, String name, List<String> lore) {}

    public record Decision(Action action, int slot, String reason) {}

    private static final Pattern XP_LEVELS = Pattern.compile("(?i)(\\d[\\d,]*)\\s*xp\\s*levels?");
    private static final Pattern RENEWED = Pattern.compile("(?i)renewed\\s+(\\d+)\\s*/\\s*(\\d+)");
    private static final Pattern LEVEL_AFTER =
            Pattern.compile("(?i)level\\s+when\\s+applied\\s*:\\s*(\\d[\\d,]*)");
    private static final Pattern BITS_COST = Pattern.compile("(?i)(\\d[\\d,]*)\\s*bits?");
    private static final Pattern CHAT_XP =
            Pattern.compile(
                    "(?i)\\+\\s*(\\d[\\d,]*(?:\\.\\d+)?)\\s*([kmb]?)\\s*enchanting\\s*(?:exp|xp)\\b");

    private boolean active;
    private boolean waitingForReopen;
    private boolean waitingForClaim;
    private boolean waitingForTransition;
    private boolean pendingClick;
    private boolean pendingBottle;
    private int targetXpLevel;
    private int renewalsUsed;
    private int reopenAttempts;
    private int bazaarAttempts;
    private long startedAtMs;
    private long stoppedAtMs;
    private int normalBottlesUsed;
    private int grandBottlesUsed;
    private int titanicBottlesUsed;
    private int bottlesBought;
    private long bitsSpent;
    private long chatXpGained;
    private long superpairsXpGained;
    private boolean sawSuperpairsChatXp;
    private String pendingBottleKind = "";
    private boolean pendingBottleBought;
    private final Set<Integer> countedMatchedSlots = new HashSet<>();
    private final Map<String, Long> itemRewards = new LinkedHashMap<>();
    private int lastMenuId = -1;
    private int lastStateId = -1;
    private int lastSnapshotHash;
    private int lastXpLevel = -1;
    private long lastClickAt;
    private long screenEnteredAt;
    private long reopenReadyAt;
    private long transitionUntil;
    private long superpairsZeroSince;
    private MenuKind lastMenuKind = MenuKind.OTHER;
    private Vec3 anchorPos;
    private String statusKey = "experiments.full_auto.idle";

    public boolean running() {
        return active;
    }

    public String statusKey() {
        return statusKey;
    }

    public int renewalsUsed() {
        return renewalsUsed;
    }

    public int targetXpLevel() {
        return targetXpLevel;
    }

    public static String clean(String text) {
        return SkyblockContext.stripFormatting(text).strip();
    }

    public static MenuKind classifyTitle(String rawTitle) {
        String title = clean(rawTitle);
        String lower = title.toLowerCase(Locale.ROOT);
        if (lower.equals("experimentation table")) return MenuKind.TABLE_MAIN;
        if (lower.contains("chronomatron") && lower.contains("stakes"))
            return MenuKind.CHRONOMATRON_STAKES;
        if (lower.contains("ultrasequencer") && lower.contains("stakes"))
            return MenuKind.ULTRASEQUENCER_STAKES;
        if (lower.contains("superpairs") && lower.contains("stakes"))
            return MenuKind.SUPERPAIRS_STAKES;
        if (lower.equals("experiment over")
                || lower.startsWith("experiment over")
                || (lower.endsWith(" over")
                        && (lower.contains("chronomatron")
                                || lower.contains("ultrasequencer")
                                || lower.contains("superpairs")))) {
            return MenuKind.EXPERIMENT_OVER;
        }
        if (lower.equals("superpairs rewards") || lower.startsWith("superpairs rewards"))
            return MenuKind.SUPERPAIRS_REWARDS;
        if (lower.equals("bottles of enchanting")) return MenuKind.BOTTLES_OF_ENCHANTING;
        if (lower.contains("instant buy")
                || lower.contains("buy missing")
                || lower.equals("confirm")
                || lower.startsWith("confirm ")) {
            return MenuKind.BAZAAR_CONFIRM;
        }
        if (lower.startsWith("chronomatron (")
                || lower.startsWith("ultrasequencer (")
                || lower.startsWith("superpairs (")) {
            return MenuKind.ACTIVE_GAME;
        }
        return MenuKind.OTHER;
    }

    public void start() {
        var mc = Minecraft.getInstance();
        reset();
        if (mc.player == null || mc.level == null) return;
        active = true;
        startedAtMs = nowMs();
        anchorPos = mc.player.position();
        screenEnteredAt = startedAtMs;
        statusKey = "experiments.full_auto.running";
    }

    public void stop(String reasonKey, boolean notify) {
        boolean wasActive = active;
        long now = nowMs();
        long savedStartedAt = startedAtMs;
        active = false;
        waitingForReopen = false;
        waitingForClaim = false;
        waitingForTransition = false;
        pendingClick = false;
        pendingBottle = false;
        targetXpLevel = 0;
        reopenAttempts = 0;
        bazaarAttempts = 0;
        transitionUntil = 0;
        superpairsZeroSince = 0;
        lastMenuId = -1;
        lastStateId = -1;
        lastSnapshotHash = 0;
        lastMenuKind = MenuKind.OTHER;
        anchorPos = null;
        statusKey = reasonKey;
        if (wasActive) {
            stoppedAtMs = now;
            if (notify) {
                NotificationHud.message("clickgui", UiText.of(reasonKey).getString());
            }
            if (savedStartedAt > 0) {
                sendSummary(reasonKey, now);
            }
        }
    }

    public void reset() {
        active = false;
        waitingForReopen = false;
        waitingForClaim = false;
        waitingForTransition = false;
        pendingClick = false;
        pendingBottle = false;
        targetXpLevel = 0;
        renewalsUsed = 0;
        reopenAttempts = 0;
        bazaarAttempts = 0;
        startedAtMs = 0;
        stoppedAtMs = 0;
        normalBottlesUsed = 0;
        grandBottlesUsed = 0;
        titanicBottlesUsed = 0;
        bottlesBought = 0;
        bitsSpent = 0;
        chatXpGained = 0;
        superpairsXpGained = 0;
        sawSuperpairsChatXp = false;
        pendingBottleKind = "";
        pendingBottleBought = false;
        countedMatchedSlots.clear();
        itemRewards.clear();
        lastMenuId = -1;
        lastStateId = -1;
        lastSnapshotHash = 0;
        lastXpLevel = -1;
        lastClickAt = 0;
        screenEnteredAt = 0;
        reopenReadyAt = 0;
        transitionUntil = 0;
        superpairsZeroSince = 0;
        lastMenuKind = MenuKind.OTHER;
        anchorPos = null;
        statusKey = "experiments.full_auto.idle";
    }

    public void newBoard() {
        countedMatchedSlots.clear();
    }

    public void onMessage(String raw) {
        if (!active && (stoppedAtMs <= 0 || nowMs() - stoppedAtMs > 2000)) return;
        long xp = parseChatXp(raw);
        if (xp > 0) {
            chatXpGained += xp;
            if (lastMenuKind == MenuKind.SUPERPAIRS_REWARDS
                    || lastMenuKind == MenuKind.ACTIVE_GAME) {
                sawSuperpairsChatXp = true;
            }
        }
    }

    public void observeMatchedRewards(Collection<SuperpairsHandler.Card> cards) {
        if (!active || cards == null || cards.isEmpty()) return;
        // Pair rewards appear on 2 slots; count each pair once by dividing matching rewards or
        // grouping per scan.
        var newlyMatched = new ArrayList<SuperpairsHandler.Card>();
        for (var card : cards) {
            if (card.state() == SuperpairsHandler.State.MATCHED
                    && card.reward() != null
                    && countedMatchedSlots.add(card.slot())) {
                newlyMatched.add(card);
            }
        }
        var seenPairs = new HashMap<String, Integer>();
        for (var card : newlyMatched) {
            seenPairs.merge(card.reward().identity(), 1, Integer::sum);
        }
        var seenObjects = new HashMap<String, SuperpairsHandler.Reward>();
        for (var card : newlyMatched)
            seenObjects.putIfAbsent(card.reward().identity(), card.reward());
        for (var e : seenPairs.entrySet()) {
            var reward = seenObjects.get(e.getKey());
            int pairCount = Math.max(1, (e.getValue() + 1) / 2);
            if (reward.kind() == SuperpairsHandler.RewardKind.EXPERIENCE) {
                superpairsXpGained += reward.amount() * pairCount;
            } else {
                String label = reward.name();
                itemRewards.merge(label, (long) pairCount, Long::sum);
            }
        }
    }

    void recordBottleUseForTest(String kind, boolean bought) {
        commitBottle(kind, bought);
    }

    void recordRenewBitsForTest(List<String> lore) {
        renewalsUsed++;
        bitsSpent += parseBits(lore);
    }

    private void commitBottle(String kind, boolean bought) {
        if (kind == null || kind.isEmpty()) return;
        switch (kind) {
            case "normal" -> normalBottlesUsed++;
            case "grand" -> grandBottlesUsed++;
            case "titanic" -> titanicBottlesUsed++;
        }
        if (bought) bottlesBought++;
    }

    static long parseBits(List<String> lore) {
        if (lore == null) return 0;
        for (String line : lore) {
            Matcher m = BITS_COST.matcher(clean(line));
            if (m.find()) {
                try {
                    return Long.parseLong(m.group(1).replace(",", ""));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return 0;
    }

    static long parseChatXp(String raw) {
        if (raw == null || raw.isBlank()) return 0;
        Matcher m = CHAT_XP.matcher(clean(raw));
        if (!m.find()) return 0;
        try {
            double val = Double.parseDouble(m.group(1).replace(",", ""));
            val *=
                    switch (m.group(2).toLowerCase(Locale.ROOT)) {
                        case "k" -> 1e3;
                        case "m" -> 1e6;
                        case "b" -> 1e9;
                        default -> 1;
                    };
            return (long) val;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    static String formatDuration(long ms) {
        long totalSec = Math.max(0, ms / 1000L);
        long h = totalSec / 3600L;
        long m = (totalSec % 3600L) / 60L;
        long s = totalSec % 60L;
        if (h > 0) return String.format(Locale.ROOT, "%dh %02dm %02ds", h, m, s);
        if (m > 0) return String.format(Locale.ROOT, "%dm %02ds", m, s);
        return s + "s";
    }

    static String formatNumber(long value) {
        return String.format(Locale.US, "%,d", value);
    }

    long totalXpForSummary() {
        return sawSuperpairsChatXp ? chatXpGained : (chatXpGained + superpairsXpGained);
    }

    List<String> summaryLines(String reasonKey, long now) {
        return summaryLines(reasonKey, now, (key, args) -> UiText.of(key, args).getString());
    }

    List<String> summaryLines(
            String reasonKey,
            long now,
            java.util.function.BiFunction<String, Object[], String> tr) {
        long elapsed = startedAtMs > 0 ? Math.max(0, now - startedAtMs) : 0;
        var lines = new ArrayList<String>();
        String divider = "§8§m----------------------------------------";
        lines.add(divider);
        lines.add(
                tr.apply(
                        "experiments.full_auto.summary.title",
                        new Object[] {tr.apply(reasonKey, new Object[0])}));
        lines.add(
                tr.apply(
                        "experiments.full_auto.summary.time_bits",
                        new Object[] {
                            formatDuration(elapsed), renewalsUsed, formatNumber(bitsSpent)
                        }));
        String boughtSuffix =
                bottlesBought > 0
                        ? tr.apply(
                                "experiments.full_auto.summary.bought",
                                new Object[] {bottlesBought})
                        : "";
        lines.add(
                tr.apply(
                        "experiments.full_auto.summary.bottles",
                        new Object[] {
                            normalBottlesUsed, grandBottlesUsed, titanicBottlesUsed, boughtSuffix
                        }));
        lines.add(
                tr.apply(
                        "experiments.full_auto.summary.xp",
                        new Object[] {formatNumber(totalXpForSummary())}));
        String itemsText;
        if (itemRewards.isEmpty()) {
            itemsText = tr.apply("experiments.full_auto.summary.none", new Object[0]);
        } else {
            var sb = new StringBuilder();
            for (var e : itemRewards.entrySet()) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(e.getKey());
                if (e.getValue() > 1) sb.append(" ×").append(e.getValue());
            }
            itemsText = sb.toString();
        }
        lines.add(tr.apply("experiments.full_auto.summary.items", new Object[] {itemsText}));
        lines.add(divider);
        return lines;
    }

    private void sendSummary(String reasonKey, long now) {
        var mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return;
        for (String line : summaryLines(reasonKey, now)) {
            mc.player.sendSystemMessage(net.minecraft.network.chat.Component.literal(line));
        }
    }

    public void expectClaimScreen(long now, int menuDelay) {
        if (!active) return;
        waitingForClaim = true;
        waitingForReopen = false;
        waitingForTransition = false;
        pendingClick = false;
        pendingBottle = false;
        transitionUntil = 0;
        superpairsZeroSince = 0;
        reopenReadyAt = now + Math.max(2500, menuDelay);
        statusKey = "experiments.full_auto.claiming";
    }

    void setLastMenuForTest(MenuKind kind, int menuId, long now) {
        lastMenuKind = kind;
        lastMenuId = menuId;
        screenEnteredAt = now;
    }

    boolean handleNoScreen(long now, int menuDelay) {
        if (lastMenuKind == MenuKind.ACTIVE_GAME && !waitingForClaim && !waitingForReopen) {
            expectClaimScreen(now, menuDelay);
        } else if (pendingClick && !waitingForClaim && !waitingForReopen) {
            waitingForTransition = true;
            transitionUntil = now + 2000;
        }
        lastMenuKind = MenuKind.OTHER;
        lastMenuId = -1;
        pendingClick = false;
        pendingBottle = false;
        if (waitingForTransition) {
            if (now >= transitionUntil) {
                stop("experiments.full_auto.timeout", true);
            }
            return false;
        }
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
        return true;
    }

    void resetForTest(long now) {
        reset();
        active = true;
        startedAtMs = now;
        screenEnteredAt = now;
        statusKey = "experiments.full_auto.running";
    }

    /** Pure decision engine used both in-game and in JUnit tests. */
    public Decision decide(
            MenuKind kind,
            List<SlotInfo> slots,
            int playerXpLevel,
            ExperimentConfig cfg,
            long now) {
        if (!active) return new Decision(Action.WAIT, -1, statusKey);
        return switch (kind) {
            case TABLE_MAIN -> decideTableMain(slots, playerXpLevel, cfg, now);
            case CHRONOMATRON_STAKES ->
                    decideStakes(
                            slots,
                            cfg.chronomatronTier.itemName,
                            0,
                            playerXpLevel,
                            cfg,
                            now,
                            false);
            case ULTRASEQUENCER_STAKES ->
                    decideStakes(
                            slots,
                            cfg.ultrasequencerTier.itemName,
                            0,
                            playerXpLevel,
                            cfg,
                            now,
                            false);
            case SUPERPAIRS_STAKES ->
                    decideStakes(
                            slots,
                            cfg.superpairsTier.itemName,
                            cfg.superpairsTier.xpCost,
                            playerXpLevel,
                            cfg,
                            now,
                            true);
            case EXPERIMENT_OVER, SUPERPAIRS_REWARDS -> decideClaim(slots, now);
            case BOTTLES_OF_ENCHANTING -> decideBottles(slots, playerXpLevel, cfg, now);
            case BAZAAR_CONFIRM -> decideBazaarConfirm(slots, cfg, now);
            case ACTIVE_GAME -> new Decision(Action.WAIT, -1, "experiments.full_auto.playing");
            case OTHER -> new Decision(Action.STOP, -1, "experiments.full_auto.unexpected_menu");
        };
    }

    private Decision decideTableMain(
            List<SlotInfo> slots, int playerXpLevel, ExperimentConfig cfg, long now) {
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
                return new Decision(
                        Action.CLICK, bottles.slot, "experiments.full_auto.opening_bottles");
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
        if (cfg.superpairs
                && superpairs != null
                && loreContains(superpairs.lore, "click to play")) {
            int needed = cfg.superpairsTier.xpCost;
            if (playerXpLevel < needed) {
                if (!cfg.refillXp)
                    return new Decision(Action.STOP, -1, "experiments.full_auto.low_xp");
                targetXpLevel = needed;
                if (bottles != null)
                    return new Decision(
                            Action.CLICK, bottles.slot, "experiments.full_auto.opening_bottles");
                if (now - screenEnteredAt < 1500)
                    return new Decision(Action.WAIT, -1, "experiments.observing");
                return new Decision(Action.STOP, -1, "experiments.full_auto.no_bottles");
            }
            return new Decision(
                    Action.CLICK, superpairs.slot, "experiments.full_auto.open_superpairs");
        }

        SlotInfo renew = findByName(slots, "Renew Experiments");
        if (renew != null) {
            if (isDailyRenewalMaxed(renew.lore)) {
                return new Decision(Action.STOP, -1, "experiments.full_auto.renew_limit");
            }
            if (cfg.maxRenewals > 0 && renewalsUsed >= cfg.maxRenewals) {
                return new Decision(Action.STOP, -1, "experiments.full_auto.max_renewals");
            }
            if (loreContains(renew.lore, "not enough bits")
                    || loreContains(renew.lore, "need more bits")) {
                return new Decision(Action.STOP, -1, "experiments.full_auto.no_bits");
            }
            int xpCost = parseXpLevels(renew.lore);
            boolean lowXp =
                    (xpCost > 0 && playerXpLevel < xpCost)
                            || loreContains(renew.lore, "not enough xp")
                            || loreContains(renew.lore, "need more xp");
            if (lowXp) {
                if (!cfg.refillXp)
                    return new Decision(Action.STOP, -1, "experiments.full_auto.low_xp");
                targetXpLevel = Math.max(xpCost, 1);
                if (bottles != null)
                    return new Decision(
                            Action.CLICK, bottles.slot, "experiments.full_auto.opening_bottles");
                if (now - screenEnteredAt < 1500)
                    return new Decision(Action.WAIT, -1, "experiments.observing");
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

    private Decision decideStakes(
            List<SlotInfo> slots,
            String wantedName,
            int fallbackCost,
            int playerXpLevel,
            ExperimentConfig cfg,
            long now,
            boolean checkXp) {
        SlotInfo target = findByName(slots, wantedName);
        if (target == null) {
            if (now - screenEnteredAt < 1500)
                return new Decision(Action.WAIT, -1, "experiments.observing");
            return new Decision(Action.STOP, -1, "experiments.full_auto.tier_missing");
        }
        if (checkXp) {
            int xpCost = parseXpLevels(target.lore);
            int needed = Math.max(xpCost, fallbackCost);
            boolean lowXp =
                    (needed > 0 && playerXpLevel < needed)
                            || loreContains(target.lore, "not enough xp");
            if (lowXp) {
                if (!cfg.refillXp)
                    return new Decision(Action.STOP, -1, "experiments.full_auto.low_xp");
                targetXpLevel = needed;
                SlotInfo back = findByName(slots, "Go Back");
                if (back != null)
                    return new Decision(Action.CLICK, back.slot, "experiments.full_auto.refill_xp");
                return new Decision(Action.CLOSE, -1, "experiments.full_auto.refill_xp");
            }
        }
        if (loreContains(target.lore, "click to play")) {
            return new Decision(Action.CLICK, target.slot, "experiments.full_auto.select_tier");
        }
        return new Decision(Action.STOP, -1, "experiments.full_auto.tier_locked");
    }

    private static boolean isExcludedClaimSlot(SlotInfo s) {
        if (s.name.isEmpty()) return true;
        String lower = s.name.toLowerCase(Locale.ROOT);
        return lower.equals("decline")
                || lower.startsWith("decline")
                || lower.equals("cancel")
                || lower.startsWith("cancel")
                || lower.equals("close")
                || lower.startsWith("close")
                || lower.equals("go back")
                || lower.startsWith("go back");
    }

    private Decision decideClaim(List<SlotInfo> slots, long now) {
        for (var s : slots) {
            if (isExcludedClaimSlot(s)) continue;
            if (loreContains(s.lore, "click to claim")
                    || loreContains(s.lore, "click to collect")) {
                return new Decision(Action.CLICK, s.slot, "experiments.full_auto.claiming");
            }
        }
        for (var s : slots) {
            if (isExcludedClaimSlot(s)) continue;
            if (s.name.toLowerCase(Locale.ROOT).contains("claim")
                    && loreContains(s.lore, "click")) {
                return new Decision(Action.CLICK, s.slot, "experiments.full_auto.claiming");
            }
        }
        if (now - screenEnteredAt >= 300) {
            for (var s : slots) {
                if (isExcludedClaimSlot(s)) continue;
                boolean rewardLore =
                        loreContains(s.lore, "rewards:")
                                || loreContains(s.lore, "enchanting exp")
                                || loreContains(s.lore, "superpairs clicks");
                if (rewardLore && loreContains(s.lore, "click")) {
                    return new Decision(Action.CLICK, s.slot, "experiments.full_auto.claiming");
                }
            }
        }
        if (now - screenEnteredAt < 1500)
            return new Decision(Action.WAIT, -1, "experiments.observing");
        return new Decision(Action.STOP, -1, "experiments.full_auto.claim_missing");
    }

    private Decision decideBottles(
            List<SlotInfo> slots, int playerXpLevel, ExperimentConfig cfg, long now) {
        if (!cfg.refillXp) return new Decision(Action.STOP, -1, "experiments.full_auto.low_xp");
        if (targetXpLevel <= 0 || playerXpLevel >= targetXpLevel) {
            targetXpLevel = 0;
            SlotInfo back = findByName(slots, "Go Back");
            if (back != null)
                return new Decision(Action.CLICK, back.slot, "experiments.full_auto.back_to_table");
            return new Decision(Action.CLOSE, -1, "experiments.full_auto.back_to_table");
        }
        int nonEmpty = 0;
        for (var s : slots) if (!s.name.isEmpty()) nonEmpty++;
        if (nonEmpty < 3 && now - screenEnteredAt < 1500) {
            return new Decision(Action.WAIT, -1, "experiments.observing");
        }
        int bottleSlot =
                selectBottle(
                        slots, playerXpLevel, targetXpLevel, cfg.buyFromBazaar, cfg.grandBottleMax);
        if (bottleSlot < 0) {
            if (now - screenEnteredAt < 1500)
                return new Decision(Action.WAIT, -1, "experiments.observing");
            return new Decision(Action.STOP, -1, "experiments.full_auto.no_bottles");
        }
        SlotInfo chosen = null;
        for (var s : slots)
            if (s.slot == bottleSlot) {
                chosen = s;
                break;
            }
        boolean buying = chosen != null && !isBottleOwned(chosen);
        if (buying && bazaarAttempts >= 10)
            return new Decision(Action.STOP, -1, "experiments.full_auto.no_coins");
        return new Decision(
                Action.CLICK,
                bottleSlot,
                buying ? "experiments.full_auto.buying_xp" : "experiments.full_auto.consuming_xp");
    }

    private Decision decideBazaarConfirm(List<SlotInfo> slots, ExperimentConfig cfg, long now) {
        if (!cfg.refillXp || !cfg.buyFromBazaar || targetXpLevel <= 0) {
            return new Decision(Action.STOP, -1, "experiments.full_auto.unexpected_menu");
        }
        if (bazaarAttempts >= 10)
            return new Decision(Action.STOP, -1, "experiments.full_auto.no_coins");
        for (var s : slots) {
            if (isExcludedClaimSlot(s)) continue;
            if (isBottleUnaffordable(s)) {
                return new Decision(Action.STOP, -1, "experiments.full_auto.no_coins");
            }
        }
        for (var s : slots) {
            if (isExcludedClaimSlot(s)) continue;
            String lower = s.name.toLowerCase(Locale.ROOT);
            if (lower.contains("colossal")) continue;
            if ((lower.contains("confirm")
                            || lower.contains("buy")
                            || lower.contains("instant buy"))
                    && loreContains(s.lore, "click")) {
                return new Decision(Action.CLICK, s.slot, "experiments.full_auto.buying_xp");
            }
        }
        if (now - screenEnteredAt < 1500)
            return new Decision(Action.WAIT, -1, "experiments.observing");
        return new Decision(Action.STOP, -1, "experiments.full_auto.no_bottles");
    }

    /**
     * Picks the best owned experience bottle from Bottles of Enchanting (never buys from Bazaar).
     */
    public static int selectBottle(List<SlotInfo> slots, int currentXp, int neededXp) {
        return selectBottle(slots, currentXp, neededXp, false, 2);
    }

    public static int selectBottle(
            List<SlotInfo> slots, int currentXp, int neededXp, boolean allowBazaar) {
        return selectBottle(slots, currentXp, neededXp, allowBazaar, 2);
    }

    /**
     * Picks the best experience bottle from Bottles of Enchanting. - Small gap (<= maxGrandBottles
     * Grands, or fallback <= maxGrandBottles * 30 levels) -> Grand (or owned Normal if Normal alone
     * reaches the target). - Large gap (or maxGrandBottles == 0) -> Titanic (falls back to Grand if
     * no Titanic available). - Owned bottles are preferred over Bazaar purchases at each tier. -
     * NEVER selects Colossal Experience Bottle. - Skips unaffordable/unavailable Bazaar entries.
     */
    public static int selectBottle(
            List<SlotInfo> slots,
            int currentXp,
            int neededXp,
            boolean allowBazaar,
            int maxGrandBottles) {
        SlotInfo ownedNormal = null, ownedGrand = null, ownedTitanic = null;
        SlotInfo bzNormal = null, bzGrand = null, bzTitanic = null;
        for (var s : slots) {
            String lower = s.name.toLowerCase(Locale.ROOT);
            if (!lower.contains("experience bottle")) continue;
            if (lower.contains("colossal")) continue;
            if (isBottleUnaffordable(s)) continue;
            boolean owned = isBottleOwned(s);
            if (!owned && !allowBazaar) continue;
            if (lower.contains("titanic")) {
                if (owned) ownedTitanic = s;
                else bzTitanic = s;
            } else if (lower.contains("grand")) {
                if (owned) ownedGrand = s;
                else bzGrand = s;
            } else if (lower.equals("experience bottle")) {
                if (owned) ownedNormal = s;
                else bzNormal = s;
            }
        }
        if (ownedNormal == null
                && ownedGrand == null
                && ownedTitanic == null
                && bzNormal == null
                && bzGrand == null
                && bzTitanic == null) {
            return -1;
        }

        int normalAfter = ownedNormal != null ? parseLevelAfter(ownedNormal.lore) : -1;
        if (ownedNormal != null && normalAfter >= neededXp) return ownedNormal.slot;

        int limit = Math.clamp(maxGrandBottles, 0, 20);
        int gap = Math.max(0, neededXp - currentXp);
        SlotInfo refGrand = ownedGrand != null ? ownedGrand : (allowBazaar ? bzGrand : null);
        int grandAfter = refGrand != null ? parseLevelAfter(refGrand.lore) : -1;
        boolean smallGap;
        if (limit == 0) {
            smallGap = false;
        } else if (refGrand != null && grandAfter > currentXp) {
            int grandGain = grandAfter - currentXp;
            smallGap = grandAfter >= neededXp || gap <= (long) grandGain * limit;
        } else {
            smallGap = gap <= limit * 30;
        }

        if (smallGap) {
            if (ownedGrand != null) return ownedGrand.slot;
            if (allowBazaar && bzGrand != null) return bzGrand.slot;
            if (ownedTitanic != null) return ownedTitanic.slot;
            if (allowBazaar && bzTitanic != null) return bzTitanic.slot;
            if (ownedNormal != null) return ownedNormal.slot;
            if (allowBazaar && bzNormal != null) return bzNormal.slot;
        } else {
            if (ownedTitanic != null) return ownedTitanic.slot;
            if (allowBazaar && bzTitanic != null) return bzTitanic.slot;
            if (ownedGrand != null) return ownedGrand.slot;
            if (allowBazaar && bzGrand != null) return bzGrand.slot;
            if (ownedNormal != null) return ownedNormal.slot;
            if (allowBazaar && bzNormal != null) return bzNormal.slot;
        }
        return -1;
    }

    static boolean isBottleUnaffordable(SlotInfo s) {
        for (String line : s.lore) {
            String lower = line.toLowerCase(Locale.ROOT);
            if (lower.contains("not enough coins")
                    || lower.contains("cannot afford")
                    || lower.contains("don't have enough coins")
                    || lower.contains("ironman")
                    || lower.contains("bazaar is currently disabled")
                    || lower.contains("no offers")
                    || lower.contains("no sellers")) {
                return true;
            }
        }
        return false;
    }

    static boolean isBottleOwned(SlotInfo s) {
        for (String line : s.lore) {
            String lower = line.toLowerCase(Locale.ROOT);
            if (line.contains("✖")
                    || lower.contains("missing some of the cost")
                    || lower.contains("click to buy")) {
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
            if (lower.contains("cannot renew")
                    || lower.contains("max renewals")
                    || lower.contains("maximum renewals")
                    || lower.contains("come back tomorrow")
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
                try {
                    return Integer.parseInt(m.group(1).replace(",", ""));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return 0;
    }

    static int parseLevelAfter(List<String> lore) {
        for (String line : lore) {
            Matcher m = LEVEL_AFTER.matcher(line);
            if (m.find()) {
                try {
                    return Integer.parseInt(m.group(1).replace(",", ""));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return -1;
    }

    private static SlotInfo findByName(List<SlotInfo> slots, String exactName) {
        for (var s : slots) if (s.name.equalsIgnoreCase(exactName)) return s;
        return null;
    }

    private static boolean loreContains(List<String> lore, String needleLower) {
        for (String line : lore)
            if (line.toLowerCase(Locale.ROOT).contains(needleLower)) return true;
        return false;
    }

    public boolean tick(
            SuperpairsHandler pairs,
            SequenceExperiment sequence,
            String activeType,
            java.util.function.Consumer<Runnable> withSending) {
        var mc = Minecraft.getInstance();
        var c = OrbHudClient.config.experiments;
        if (!active) return false;
        if (!c.enabled
                || !c.fullAuto
                || mc.player == null
                || mc.level == null
                || !mc.player.isAlive()
                || !OrbHudClient.onSkyblock()) {
            stop("experiments.full_auto.stopped", false);
            return false;
        }
        long now = nowMs();
        boolean focused = (c.allowBackground || mc.isWindowActive()) && mc.gui.overlay() == null;

        if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            if (!handleNoScreen(now, c.menuDelay)) return false;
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
            waitingForTransition = false;
            transitionUntil = 0;
            pendingClick = false;
            pendingBottle = false;
            lastStateId = menu.getStateId();
            superpairsZeroSince = 0;
            if (kind == MenuKind.TABLE_MAIN) {
                waitingForReopen = false;
                waitingForClaim = false;
                reopenAttempts = 0;
                bazaarAttempts = 0;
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
                if ((c.autoClose && sequence.readyToClose(c.serumCount, c.maxXp))
                        || "experiments.complete".equals(sequence.reason())) {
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
        if (lastXpLevel >= 0 && xpLevel > lastXpLevel) {
            bazaarAttempts = 0;
            if (!pendingBottleKind.isEmpty()) {
                commitBottle(pendingBottleKind, pendingBottleBought);
                pendingBottleKind = "";
                pendingBottleBought = false;
            }
        }

        if (pendingClick) {
            boolean changed =
                    menu.getStateId() != lastStateId
                            || snapshotHash != lastSnapshotHash
                            || xpLevel != lastXpLevel;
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
            case WAIT -> {
                return true;
            }
            case STOP -> {
                stop(decision.reason, true);
                return true;
            }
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
                if (mc.gameMode == null
                        || decision.slot < 0
                        || decision.slot >= menu.getRowCount() * 9) return true;
                if (decision.reason.equals("experiments.full_auto.renewing")) {
                    renewalsUsed++;
                    for (var s : slots) {
                        if (s.slot == decision.slot) {
                            bitsSpent += parseBits(s.lore);
                            break;
                        }
                    }
                }
                boolean buyingXp = decision.reason.equals("experiments.full_auto.buying_xp");
                if (buyingXp) {
                    bazaarAttempts++;
                    pendingBottleBought = true;
                }
                if (kind == MenuKind.BOTTLES_OF_ENCHANTING
                        && (buyingXp
                                || decision.reason.equals("experiments.full_auto.consuming_xp"))) {
                    for (var s : slots) {
                        if (s.slot == decision.slot) {
                            String lower = s.name.toLowerCase(Locale.ROOT);
                            if (lower.contains("titanic")) pendingBottleKind = "titanic";
                            else if (lower.contains("grand")) pendingBottleKind = "grand";
                            else if (lower.equals("experience bottle"))
                                pendingBottleKind = "normal";
                            if (!buyingXp) pendingBottleBought = false;
                            break;
                        }
                    }
                }
                if (decision.reason.equals("experiments.full_auto.claiming")) {
                    waitingForReopen = true;
                    reopenReadyAt = now + c.menuDelay;
                }
                pendingClick = true;
                pendingBottle =
                        buyingXp
                                || (kind == MenuKind.BOTTLES_OF_ENCHANTING
                                        && decision.reason.equals(
                                                "experiments.full_auto.consuming_xp"));
                lastClickAt = now;
                lastStateId = menu.getStateId();
                lastSnapshotHash = snapshotHash;
                lastXpLevel = xpLevel;
                withSending.accept(() ->
                        mc.gameMode.handleContainerInput(
                                menu.containerId,
                                decision.slot,
                                0,
                                ContainerInput.PICKUP,
                                mc.player));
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
            else
                list.add(
                        new SlotInfo(
                                i, ExperimentRewards.name(stack), ExperimentRewards.lore(stack)));
        }
        return list;
    }

    private static long nowMs() {
        return System.nanoTime() / 1_000_000L;
    }
}
