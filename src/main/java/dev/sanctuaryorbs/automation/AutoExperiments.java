// Chronomatron/Ultrasequencer observation adapted from OdinClient 0.3.6-r2 (BSD-3-Clause).
package dev.sanctuaryorbs.automation;

import java.util.*;
import java.util.regex.Pattern;
import java.nio.file.*;
import com.google.gson.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import dev.sanctuaryorbs.mixin.AbstractContainerScreenAccessor;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.adventure.AdventureFeatures;
import dev.sanctuaryorbs.core.LocalWrites;
import dev.sanctuaryorbs.hud.HudLayout;
import dev.sanctuaryorbs.ui.NativeUi;
import dev.sanctuaryorbs.ui.UiText;
import dev.sanctuaryorbs.ui.UiTheme;

public final class AutoExperiments {
    private static final SuperpairsHandler pairs = new SuperpairsHandler();
    private static final ExperimentFullAuto fullAuto = new ExperimentFullAuto();
    private static SequenceExperiment sequence;
    private static AbstractContainerMenu menu;
    private static ItemStack[] serverItems;
    private static final Gson RECORD_GSON = new Gson();
    private static final ItemStack[] recordedItems = new ItemStack[54];
    private static final JsonObject[] recordedSlots = new JsonObject[54];
    private static String type = "";
    private static final TreeSet<Integer> board = new TreeSet<>();
    private static final Map<String, String> discoveredRare = new TreeMap<>();
    private static boolean sending, dirty, manualPause, autoStarted, focusPaused, recordingFailed;
    private static long lastUpdate, recordNumber;
    private static final Pattern NUMBER = Pattern.compile("[\\d,]+");
    private static final Pattern TRAILING_COLON_DIGITS = Pattern.compile(":\\d+$");
    private static final Pattern TRAILING_QTY = Pattern.compile("(?i)\\s*[x×]\\s*\\d+$");
    private static HudLayout.Rect button, fullAutoButton;

    public static boolean recognized() {
        var mc = Minecraft.getInstance();
        return mc.gui.screen() instanceof AbstractContainerScreen<?> s
                && type(s.getTitle().getString()) != null;
    }

    public static boolean fullAutoRunning() {
        return fullAuto.running();
    }

    public static void stopFullAuto() {
        fullAuto.stop("experiments.manual_pause", false);
    }

    public static void fullReset() {
        fullAuto.reset();
        reset();
    }

    public static void escapePressed() {
        if (fullAuto.running()) fullAuto.stop("experiments.manual_pause", true);
    }

    public static void onMessage(String raw) {
        fullAuto.onMessage(raw);
    }

    private static String type(String title) {
        for (String prefix : List.of("Superpairs", "Chronomatron", "Ultrasequencer"))
            if (AdventureFeatures.clean(title).startsWith(prefix + " (")) return prefix;
        return null;
    }

    private static boolean selected(String name) {
        var c = OrbHudClient.config.experiments;
        return c.enabled
                && switch (name) {
                    case "Superpairs" -> c.superpairs;
                    case "Chronomatron" -> c.chronomatron;
                    case "Ultrasequencer" -> c.ultrasequencer;
                    default -> false;
                };
    }

    public static Map<String, String> rareRewards() {
        return Map.copyOf(discoveredRare);
    }

    public static void reset() {
        if (!discoveredRare.isEmpty() && OrbHudClient.config != null) {
            OrbHudClient.config.experiments.rareCatalog.putAll(discoveredRare);
            OrbHudClient.config.save();
        }
        pairs.reset();
        fullAuto.newBoard();
        sequence = null;
        menu = null;
        serverItems = null;
        type = "";
        board.clear();
        button = null;
        fullAutoButton = null;
        manualPause = false;
        autoStarted = false;
        focusPaused = false;
        dirty = false;
        recordNumber = 0;
        discoveredRare.clear();
    }

    public static void screenChanged() {
        button = null;
        fullAutoButton = null;
        var mc = Minecraft.getInstance();
        if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> s) || s.getMenu() != menu)
            reset();
        updated();
    }

    /** Called on the client thread before other mods can cancel or rewrite menu updates. */
    public static void receivedSlot(int container, int slot, ItemStack item) {
        if (slot < 0 || slot >= 54) return;
        updated();
        if (menu == null || menu.containerId != container) return;
        if (serverItems == null) serverItems = new ItemStack[54];
        serverItems[slot] = item.copy();
    }

    public static void receivedContent(int container, List<ItemStack> items) {
        updated();
        if (menu == null || menu.containerId != container || items.size() < 54) return;
        serverItems = new ItemStack[54];
        for (int i = 0; i < 54; i++) serverItems[i] = items.get(i).copy();
    }

    private static ItemStack item(int slot) {
        return serverItems == null ? menu.getSlot(slot).getItem() : serverItems[slot];
    }

    public static void updated() {
        var mc = Minecraft.getInstance();
        if (!OrbHudClient.config.experiments.enabled || !recognized() || !OrbHudClient.onSkyblock())
            return;
        var s = (AbstractContainerScreen<?>) mc.gui.screen();
        String t = type(s.getTitle().getString());
        if (!selected(t) || !(s.getMenu() instanceof ChestMenu chest) || chest.getRowCount() != 6)
            return;
        if (menu != s.getMenu()) {
            reset();
            menu = s.getMenu();
            type = t;
            if (!t.equals("Superpairs"))
                sequence =
                        new SequenceExperiment(
                                t.equals("Chronomatron")
                                        ? SequenceExperiment.Type.CHRONOMATRON
                                        : SequenceExperiment.Type.ULTRASEQUENCER);
        }
        // Measure from the first unprocessed packet. Resetting on every timer packet can starve
        // observation forever when packets arrive immediately before each client tick.
        if (!dirty) lastUpdate = System.nanoTime() / 1_000_000;
        dirty = true;
    }

    private static int number(ItemStack item, String field) {
        String text = ExperimentRewards.name(item);
        if (!text.toLowerCase(Locale.ROOT).contains(field)) return -1;
        var n = NUMBER.matcher(text);
        return n.find() ? Integer.parseInt(n.group().replace(",", "")) : -1;
    }

    private static void observe(long now) {
        if (menu == null
                || serverItems != null && Arrays.stream(serverItems).anyMatch(Objects::isNull))
            return;
        var c = OrbHudClient.config.experiments;
        if (type.equals("Superpairs")) {
            // Discover the actual board from server labels, rather than assuming every difficulty
            // is 7x4.
            if (board.isEmpty()) {
                var found = new TreeSet<Integer>();
                for (int i = 9; i < 45; i++) if (ExperimentRewards.back(item(i))) found.add(i);
                if (Set.of(14, 20, 28).contains(found.size())) board.addAll(found);
            }
            if (board.isEmpty()) return;
            int remaining = -1;
            boolean instant = false;
            for (int i : List.of(4, 49)) {
                var stack = item(i);
                int n = number(stack, "remaining clicks");
                if (n >= 0) remaining = n;
                for (String line : ExperimentRewards.lore(stack))
                    if (line.toLowerCase(Locale.ROOT)
                            .matches(".*(?:instant find|insta-find).*(?:active|ready|next).*"))
                        instant = true;
            }
            var observations = new ArrayList<SuperpairsHandler.Observation>();
            var turns = EnumSet.noneOf(SuperpairsHandler.Turn.class);
            for (int index : board) {
                var stack = item(index);
                String name = ExperimentRewards.name(stack);
                var reward = ExperimentRewards.reward(stack);
                if (ExperimentRewards.instantBack(stack)) instant = true;
                SuperpairsHandler.Kind kind;
                if (name.toLowerCase(Locale.ROOT).contains("matched")
                        && !name.toLowerCase(Locale.ROOT).contains("unmatched"))
                    kind = SuperpairsHandler.Kind.MATCHED;
                else if (ExperimentRewards.back(stack)) {
                    kind = SuperpairsHandler.Kind.BACK;
                    turns.add(ExperimentRewards.turn(stack));
                } else if (ExperimentRewards.powerup(stack)) kind = SuperpairsHandler.Kind.POWERUP;
                else if (reward != null) kind = SuperpairsHandler.Kind.REWARD;
                else kind = SuperpairsHandler.Kind.UNRECOGNIZED;
                if (reward != null && reward.tier() == SuperpairsHandler.Tier.RARE)
                    discoveredRare.put(reward.identity(), reward.name());
                observations.add(
                        new SuperpairsHandler.Observation(
                                index,
                                kind,
                                reward,
                                name
                                        + "|"
                                        + stack.getCount()
                                        + "|"
                                        + ExperimentRewards.lore(stack)));
            }
            pairs.whitelist(c.rareRewards);
            pairs.minExperience(c.effectiveMinXp());
            pairs.policy(c.superpairsPolicy());
            pairs.observe(
                    observations,
                    remaining,
                    instant,
                    turns.size() == 1 ? turns.iterator().next() : SuperpairsHandler.Turn.UNKNOWN,
                    now);
            var newUltras = pairs.drainNewUltraRares();
            if (!newUltras.isEmpty()) {
                var mc = Minecraft.getInstance();
                if (c.alertOnUltraRare) {
                    if (mc.player != null)
                        for (var card : newUltras)
                            mc.player.sendSystemMessage(
                                    UiText.of(
                                            "experiments.ultra_rare_found",
                                            card.reward().name(),
                                            card.slot()));
                    mc.getSoundManager()
                            .play(
                                    net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                                            net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP,
                                            1.2f,
                                            1.0f));
                }
                if (c.pauseOnUltraRare) {
                    pairs.pause("experiments.ultra_rare_paused");
                    manualPause = true;
                    if (fullAuto.running()) fullAuto.stop("experiments.ultra_rare_paused", false);
                }
            }
            if (fullAuto.running()) fullAuto.observeMatchedRewards(pairs.cards());
        } else {
            var center = item(49);
            boolean chrono = type.equals("Chronomatron");
            var phase =
                    center.is(Items.CLOCK)
                            ? SequenceExperiment.Phase.INPUT
                            : center.is(Items.GLOWSTONE)
                                    ? SequenceExperiment.Phase.SHOW
                                    : ExperimentRewards.name(center)
                                                    .toLowerCase(Locale.ROOT)
                                                    .contains("over")
                                            ? SequenceExperiment.Phase.END
                                            : SequenceExperiment.Phase.UNKNOWN;
            int round = number(item(4), "round");
            var numbers = new TreeMap<Integer, Integer>();
            var glint = new TreeSet<Integer>();
            var cells = new TreeMap<Integer, String>();
            for (int i = chrono ? 10 : 9; i < (chrono ? 44 : 45); i++) {
                var stack = item(i);
                String name = ExperimentRewards.name(stack);
                if (name.matches("\\d+")) numbers.put(i, stack.getCount());
                if (stack.hasFoil()) glint.add(i);
                cells.put(
                        i,
                        name
                                + "|"
                                + stack.getCount()
                                + "|"
                                + stack.hasFoil()
                                + "|"
                                + ExperimentRewards.lore(stack));
            }
            sequence.observe(
                    new SequenceExperiment.Frame(phase, numbers, glint, cells, round), now);
        }
        record("update");
    }

    public static void manual() {
        if (sending || menu == null && !fullAuto.running()) return;
        if (fullAuto.running()) fullAuto.stop("experiments.manual_pause", true);
        if (menu == null) return;
        manualPause = true;
        pairs.pause("experiments.manual_pause");
        if (sequence != null) sequence.pause("experiments.manual_pause");
        record("manual_click");
    }

    public static void manualSlot(int slot, int button, ContainerInput action) {
        if (sending || menu == null && !fullAuto.running()) return;
        manual();
        record("manual:" + slot + ":" + button + ":" + action);
    }

    private static void withSending(Runnable action) {
        sending = true;
        try {
            action.run();
        } finally {
            sending = false;
        }
    }

    public static void startOrPause() {
        if (menu == null) return;
        if (type.equals("Superpairs")) {
            autoStarted = true;
            if (pairs.running()) {
                pairs.pause("experiments.manual_pause");
                manualPause = true;
            } else {
                pairs.start();
                manualPause = false;
            }
        } else if (sequence != null) {
            if (!sequence.running()) sequence.resume();
            else sequence.pause("experiments.manual_pause");
        }
    }

    static boolean isFocusPaused(boolean allowBackground, boolean windowActive, boolean hasOverlay) {
        return (!allowBackground && !windowActive) || hasOverlay;
    }

    public static void tick() {
        var mc = Minecraft.getInstance();
        if (fullAuto.running()
                && fullAuto.tick(pairs, sequence, type, AutoExperiments::withSending)) return;
        if (menu == null) {
            updated();
            return;
        }
        if (!recognized()
                || !selected(type)
                || mc.player == null
                || mc.level == null
                || !mc.player.isAlive()
                || !(mc.gui.screen() instanceof AbstractContainerScreen<?> s)
                || s.getMenu() != menu) {
            reset();
            return;
        }
        focusPaused =
                isFocusPaused(
                        OrbHudClient.config.experiments.allowBackground,
                        mc.isWindowActive(),
                        mc.gui.overlay() != null);
        long now = System.nanoTime() / 1_000_000;
        // Coalesce a burst of individual slot packets before interpreting a phase/number sequence.
        if (dirty && now - lastUpdate >= 15) {
            dirty = false;
            observe(now);
        }
        if (focusPaused) return;
        var c = OrbHudClient.config.experiments;
        int slot = -1;
        if (type.equals("Superpairs")) {
            if (!autoStarted && !manualPause && !board.isEmpty()) {
                pairs.start();
                autoStarted = pairs.running();
            }
            slot = pairs.next(now, c.superpairsDelay);
        } else if (sequence != null) {
            if (c.autoClose && sequence.readyToClose(c.serumCount, c.maxXp)) {
                if (fullAuto.running()) fullAuto.expectClaimScreen(now, c.menuDelay);
                mc.player.closeContainer();
                reset();
                return;
            }
            slot = sequence.next(now);
        }
        if (slot < 0 || dirty || mc.gameMode == null) return;
        sending = true;
        try {
            if (type.equals("Superpairs")) pairs.submitted(slot, now);
            else
                sequence.submitted(
                        slot,
                        now,
                        c.clickDelay
                                + (c.delayVariety == 0
                                        ? 0
                                        : java.util.concurrent.ThreadLocalRandom.current()
                                                .nextInt(c.delayVariety + 1)));
            record("click:" + slot);
            // Odin uses a middle/CLONE click: no local pickup prediction can erase the board item.
            mc.gameMode.handleContainerInput(
                    menu.containerId, slot, 0, ContainerInput.CLONE, mc.player);
        } finally {
            sending = false;
        }
    }

    public static String status() {
        if (focusPaused) return UiText.of("experiments.foreground").getString();
        if (menu == null) return UiText.of("experiments.observing").getString();
        return UiText.of(
                        type.equals("Superpairs")
                                ? (board.isEmpty() ? "experiments.board_unknown" : pairs.reason())
                                : sequence.reason())
                .getString();
    }

    public static void render(
            AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mx, int my) {
        var c = OrbHudClient.config.experiments;
        var kind = ExperimentFullAuto.classifyTitle(screen.getTitle().getString());
        if (c.enabled && c.fullAuto && kind != ExperimentFullAuto.MenuKind.OTHER) {
            UiTheme.apply();
            var mc = Minecraft.getInstance();
            double by =
                    kind == ExperimentFullAuto.MenuKind.ACTIVE_GAME
                            ? Math.max(4, screen.height - 72)
                            : Math.max(4, screen.height - 48);
            fullAutoButton = new HudLayout.Rect(Math.max(4, screen.width / 2d - 90), by, 180, 20);
            String faKey =
                    fullAuto.running()
                            ? "experiments.full_auto.stop"
                            : "experiments.full_auto.start";
            NativeUi.rounded(
                    g,
                    (int) fullAutoButton.x(),
                    (int) fullAutoButton.y(),
                    180,
                    20,
                    5,
                    UiTheme.CARD,
                    false);
            g.text(
                    mc.font,
                    UiText.of(faKey),
                    (int) fullAutoButton.x() + 6,
                    (int) fullAutoButton.y() + 6,
                    fullAuto.running() ? 0xffff7777 : UiTheme.ACCENT,
                    false);
            if (kind != ExperimentFullAuto.MenuKind.ACTIVE_GAME) {
                String faStatus =
                        mc.font.plainSubstrByWidth(
                                UiText.of(fullAuto.statusKey()).getString(), screen.width - 8);
                g.text(mc.font, faStatus, 4, 4, UiTheme.TEXT, true);
            }
        } else fullAutoButton = null;
        if (menu == null || screen.getMenu() != menu || !selected(type)) return;
        UiTheme.apply();
        var mc = Minecraft.getInstance();
        var access = (AbstractContainerScreenAccessor) screen;
        button =
                new HudLayout.Rect(
                        Math.max(4, screen.width / 2d - 90),
                        Math.max(4, screen.height - 48),
                        180,
                        20);
        String buttonKey =
                (type.equals("Superpairs") ? pairs.running() : sequence.running())
                        ? "experiments.pause"
                        : "experiments.begin";
        NativeUi.rounded(g, (int) button.x(), (int) button.y(), 180, 20, 5, UiTheme.CARD, false);
        g.text(
                mc.font,
                UiText.of(buttonKey),
                (int) button.x() + 6,
                (int) button.y() + 6,
                UiTheme.ACCENT,
                false);
        String status = mc.font.plainSubstrByWidth(status(), screen.width - 8);
        g.text(mc.font, status, 4, 4, UiTheme.TEXT, true);
        if (type.equals("Superpairs")) {
            int recommended = pairs.recommendation();
            for (var card : pairs.cards()) {
                if (card.slot() >= menu.slots.size()) continue;
                var slot = menu.getSlot(card.slot());
                int x = access.lus$left() + slot.x, y = access.lus$top() + slot.y;
                if (card.reward() != null && card.state() != SuperpairsHandler.State.MATCHED) {
                    var expCfg = OrbHudClient.config.experiments;
                    int p =
                            card.reward()
                                    .priority(
                                            Set.copyOf(expCfg.rareRewards),
                                            expCfg.effectiveMinXp(),
                                            expCfg.superpairsPolicy());
                    int color =
                            p == 0
                                    ? 0xffee55ff
                                    : p == 1
                                            ? 0xff55ffff
                                            : p == 2
                                                    ? 0xff55ff55
                                                    : p == 3 ? 0xffffff55 : 0xff777777;
                    g.fill(x, y, x + 16, y + 2, color);
                    // Only override tooltip when the card is covered (HIDDEN_KNOWN). When REVEALED,
                    // let the real item's vanilla + price tooltip render untouched.
                    if (card.state() == SuperpairsHandler.State.HIDDEN_KNOWN
                            && mx >= x
                            && mx < x + 16
                            && my >= y
                            && my < y + 16) {
                        var tipLines = new ArrayList<net.minecraft.network.chat.Component>();
                        tipLines.add(
                                net.minecraft.network.chat.Component.literal(
                                        card.reward().name() + " · " + card.reward().tier()));
                        var itemCfg = dev.sanctuaryorbs.itemlist.ItemListFeature.config;
                        if (itemCfg.tooltipPrices && itemCfg.fetchPrices) {
                            var prices = dev.sanctuaryorbs.itemlist.ItemListFeature.prices();
                            String priceId = resolveRewardPriceId(card.reward(), prices);
                            if (!priceId.isEmpty()) {
                                for (String line :
                                        prices.formatTooltipLines(
                                                priceId,
                                                dev.sanctuaryorbs.itemlist.ItemListFeature.data(),
                                                1,
                                                false,
                                                false,
                                                itemCfg.compactTooltipPrices)) {
                                    tipLines.add(
                                            line.isEmpty()
                                                    ? net.minecraft.network.chat.Component.empty()
                                                    : dev.sanctuaryorbs.itemlist.NeuItemBuilder
                                                            .legacy(line));
                                }
                            }
                        }
                        g.setTooltipForNextFrame(mc.font, tipLines, Optional.empty(), mx, my, null);
                    }
                }
                if (card.slot() == recommended) {
                    g.fill(x, y + 15, x + 16, y + 16, UiTheme.ACCENT);
                    g.fill(x, y, x + 1, y + 16, UiTheme.ACCENT);
                    g.fill(x + 15, y, x + 16, y + 16, UiTheme.ACCENT);
                }
            }
        }
    }

    static String resolveRewardPriceId(
            SuperpairsHandler.Reward reward, dev.sanctuaryorbs.itemlist.MarketPrices prices) {
        if (reward == null || prices == null || !prices.hasData()) return "";
        String id = reward.identity();
        if (id.startsWith("book:")) {
            String first = reward.name().split(",")[0].strip();
            String neuId = dev.sanctuaryorbs.itemlist.ItemIdentity.enchantmentNeuId(first);
            return dev.sanctuaryorbs.itemlist.ItemIdentity.resolvePriceId(
                    neuId, "ENCHANTED_BOOK", false, 0, 0, 0, prices);
        }
        if (id.startsWith("bottle:")) {
            String[] parts = id.split(":");
            if (parts.length >= 2) {
                String raw = parts[1].toUpperCase(Locale.ROOT);
                if (prices.value(raw) > 0) return raw;
                if (raw.contains("TITANIC") && prices.value("TITANIC_EXP_BOTTLE") > 0)
                    return "TITANIC_EXP_BOTTLE";
                if (raw.contains("GRAND") && prices.value("GRAND_EXP_BOTTLE") > 0)
                    return "GRAND_EXP_BOTTLE";
                if (raw.contains("COLOSSAL") && prices.value("COLOSSAL_EXP_BOTTLE") > 0)
                    return "COLOSSAL_EXP_BOTTLE";
                if (prices.value("EXP_BOTTLE") > 0) return "EXP_BOTTLE";
            }
        }
        String base = TRAILING_COLON_DIGITS.matcher(id).replaceAll("");
        if (!base.contains(":") && prices.value(base) > 0) return base;
        String guess =
                TRAILING_QTY
                        .matcher(reward.name())
                        .replaceAll("")
                        .strip()
                        .toUpperCase(Locale.ROOT)
                        .replace(' ', '_');
        return prices.value(guess) > 0 ? guess : "";
    }

    static boolean allowsFullAutoButton(
            boolean enabled, boolean fullAutoEnabled, boolean storageActive, String title) {
        return enabled
                && fullAutoEnabled
                && !storageActive
                && ExperimentFullAuto.classifyTitle(title) != ExperimentFullAuto.MenuKind.OTHER;
    }

    public static boolean click(AbstractContainerScreen<?> screen, MouseButtonEvent event) {
        boolean storageActive = dev.sanctuaryorbs.storage.StorageOverlay.active();
        if (fullAutoButton != null
                && OrbHudClient.config != null
                && allowsFullAutoButton(
                        OrbHudClient.config.experiments.enabled,
                        OrbHudClient.config.experiments.fullAuto,
                        storageActive,
                        screen.getTitle().getString())
                && fullAutoButton.contains(event.x(), event.y())) {
            if (fullAuto.running()) fullAuto.stop("experiments.manual_pause", false);
            else fullAuto.start();
            return true;
        }
        if (!storageActive
                && recognized()
                && menu == screen.getMenu()
                && button != null
                && button.contains(event.x(), event.y())) {
            startOrPause();
            return true;
        }
        return false;
    }

    private static void record(String event) {
        if (menu == null || recordNumber >= 5000 || recordingFailed) return;
        try {
            var json = new JsonObject();
            json.addProperty("event", event);
            json.addProperty("sequence", ++recordNumber);
            json.addProperty("time", System.nanoTime() / 1_000_000);
            json.addProperty("experiment", type);
            json.addProperty("container", menu.containerId);
            json.addProperty("state", menu.getStateId());
            json.addProperty("observationSource", serverItems == null ? "menu" : "server-packets");
            json.addProperty(
                    "status", type.equals("Superpairs") ? pairs.reason() : sequence.reason());
            var slots = new JsonArray();
            for (int i = 0; i < 54; i++) {
                var stack = item(i);
                if (stack == null) stack = ItemStack.EMPTY;
                if (recordedItems[i] == null || !ItemStack.matches(recordedItems[i], stack)) {
                    var value = new JsonObject();
                    value.addProperty("slot", i);
                    value.addProperty("name", ExperimentRewards.name(stack));
                    value.addProperty("count", stack.getCount());
                    value.addProperty(
                            "item",
                            net.minecraft.core.registries.BuiltInRegistries.ITEM
                                    .getKey(stack.getItem())
                                    .toString());
                    value.addProperty("foil", stack.hasFoil());
                    value.add("lore", RECORD_GSON.toJsonTree(ExperimentRewards.lore(stack)));
                    var reward = ExperimentRewards.reward(stack);
                    if (reward != null) {
                        value.addProperty("rewardIdentity", reward.identity());
                        value.addProperty("tier", reward.tier().name());
                        value.addProperty("rewardKind", reward.kind().name());
                    }
                    recordedItems[i] = stack.copy();
                    recordedSlots[i] = value;
                }
                slots.add(recordedSlots[i]);
            }
            json.add("slots", slots);
            LocalWrites.append(
                    FabricLoader.getInstance()
                            .getGameDir()
                            .resolve("logs/lus-experiments/observations.jsonl"),
                    json);
        } catch (Exception e) {
            recordingFailed = true;
            org.slf4j.LoggerFactory.getLogger("lus-experiments").warn("Recording stopped", e);
        }
    }
}
