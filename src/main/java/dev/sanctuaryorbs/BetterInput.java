package dev.sanctuaryorbs;

import dev.sanctuaryorbs.itemlist.ItemIdentity;
import dev.sanctuaryorbs.itemlist.MarketPriceService;
import java.util.EnumMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;

/**
 * Coordinates Better Input: tracks container context for Auction House / Bazaar signs
 * and intercepts {@code LocalPlayer.openTextEdit} before {@code AbstractSignEditScreen}
 * is created so closing the vanilla sign never sends an empty update packet.
 */
public final class BetterInput {
    private static String lastContainerTitle = "";
    private static ItemStack lastAuctionItem = ItemStack.EMPTY;
    private static final Map<BetterInputLogic.InputKind, String> lastTexts = new EnumMap<>(BetterInputLogic.InputKind.class);
    private static BetterInputLogic.InputMode lastAuctionMode;

    private BetterInput() {}

    public static void init() {
        ScreenEvents.AFTER_INIT.register(BetterInput::onAfterInit);
    }

    public static void reset() {
        lastContainerTitle = "";
        lastAuctionItem = ItemStack.EMPTY;
    }

    public static void onContainerSlotClick(Screen screen, int slotId) {
        if (!(screen instanceof AbstractContainerScreen<?> container)) return;
        String title = BetterInputLogic.stripFormatting(container.getTitle().getString());
        if (!title.isEmpty()) {
            lastContainerTitle = title;
        }
        if (BetterInputLogic.isAuctionCreateTitle(title) && slotId == 31) {
            var menu = container.getMenu();
            if (menu.slots.size() > 13) {
                ItemStack stack = menu.getSlot(13).getItem();
                if (!stack.isEmpty()) {
                    lastAuctionItem = stack.copy();
                    return;
                }
            }
            lastAuctionItem = ItemStack.EMPTY;
        }
    }

    /**
     * Intercepts {@code LocalPlayer.openTextEdit} at HEAD. Returns true when Better Input
     * opened {@link BetterInputScreen} and the caller should cancel opening the vanilla sign.
     */
    public static boolean tryOpen(SignBlockEntity sign, SignTextSlot slot) {
        if (sign == null) return false;
        var config = config();
        if (config == null || !config.enabled) return false;

        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() instanceof AbstractContainerScreen<?> container) {
            String title = BetterInputLogic.stripFormatting(container.getTitle().getString());
            if (!title.isEmpty()) {
                lastContainerTitle = title;
                if (BetterInputLogic.isAuctionCreateTitle(title)
                    && lastAuctionItem.isEmpty()
                    && container.getMenu().slots.size() > 13) {
                    ItemStack stack = container.getMenu().getSlot(13).getItem();
                    if (!stack.isEmpty()) {
                        lastAuctionItem = stack.copy();
                    }
                }
            }
        }

        SignTextSlot effectiveSlot = slot == null ? SignTextSlot.FRONT : slot;
        var messages = sign.getText(effectiveSlot).getMessages(mc.isTextFilteringEnabled());
        String[] lines = new String[4];
        for (int i = 0; i < 4; i++) {
            Component c = i < messages.size() ? messages.get(i) : null;
            lines[i] = c == null ? "" : c.getString();
        }

        BetterInputLogic.Classification cls = BetterInputLogic.classifyDetailed(lines, lastContainerTitle);
        if (cls == null) return false;

        ItemStack previewItem = cls.kind() == BetterInputLogic.InputKind.AUCTION_PRICE
            ? lastAuctionItem.copy()
            : ItemStack.EMPTY;
        long lowestBin = previewItem.isEmpty() ? -1L : lookupLowestBin(previewItem);
        long purseCoins = cls.kind() == BetterInputLogic.InputKind.BANK_DEPOSIT ? readPurseCoins(mc) : -1L;

        mc.gui.setScreen(new BetterInputScreen(cls.kind(), cls.twoLineSearch(), sign, lines, effectiveSlot, previewItem, lowestBin, purseCoins));
        return true;
    }

    private static void onAfterInit(Minecraft mc, Screen screen, int width, int height) {
        if (screen instanceof AbstractContainerScreen<?> container) {
            String title = BetterInputLogic.stripFormatting(container.getTitle().getString());
            if (!title.isEmpty()) {
                lastContainerTitle = title;
            }
        }
    }

    static BetterInputConfig config() {
        return OrbHudClient.config == null ? null : OrbHudClient.config.betterInput;
    }

    static String initialText(BetterInputLogic.InputKind kind) {
        var config = config();
        if (config == null || !config.rememberLastText) return "";
        return lastTexts.getOrDefault(kind, "");
    }

    static void rememberText(BetterInputLogic.InputKind kind, String text) {
        if (kind != null && text != null) lastTexts.put(kind, text);
    }

    static BetterInputLogic.InputMode initialMode(BetterInputLogic.InputKind kind) {
        var config = config();
        if (config == null || !kind.supportsUndercut) return BetterInputLogic.InputMode.NORMAL;
        if (config.rememberLastMode && lastAuctionMode != null) return lastAuctionMode;
        return config.defaultAuctionPriceMode == null ? BetterInputLogic.InputMode.NORMAL : config.defaultAuctionPriceMode;
    }

    static void rememberMode(BetterInputLogic.InputMode mode) {
        lastAuctionMode = mode;
    }

    static long lookupLowestBin(ItemStack stack) {
        try {
            String neuId = ItemIdentity.neuId(stack);
            if (neuId == null || neuId.isEmpty()) return -1L;
            return MarketPriceService.snapshot().lowestBin(neuId);
        } catch (Throwable ignored) {
            return -1L;
        }
    }

    static long readPurseCoins(Minecraft mc) {
        try {
            var sidebar = OrbHudClient.sidebarObjective(mc);
            if (sidebar == null) return -1L;
            var board = sidebar.getScoreboard();
            var lines = new java.util.ArrayList<String>();
            for (var entry : board.listPlayerScores(sidebar)) {
                if (entry.isHidden()) continue;
                var formatted = net.minecraft.world.scores.PlayerTeam.formatNameForTeam(
                    board.getPlayersTeam(entry.owner()),
                    entry.ownerName()
                );
                lines.add(formatted.getString());
            }
            return BetterInputLogic.parsePurseFromScoreboardLines(lines);
        } catch (Throwable ignored) {
            return -1L;
        }
    }
}
