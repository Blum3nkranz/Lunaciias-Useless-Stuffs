package dev.sanctuaryorbs.chat;

import dev.sanctuaryorbs.itemlist.MarketPrices;
import dev.sanctuaryorbs.itemlist.NeuData;
import java.util.*;
import dev.sanctuaryorbs.core.SkyblockContext;
import dev.sanctuaryorbs.storage.StorageValuation;

/**
 * Pure aggregation engine for the Chat History Drop Ledger & Session Profit Panel. Zero Minecraft
 * client dependencies.
 */
public final class DropLedger {
    public record Entry(
            long messageId,
            long time,
            int offset,
            String session,
            String itemName,
            String neuId,
            int count,
            double value,
            String rawText) {}

    public record SessionSummary(
            String session, long firstTime, long lastTime, int drops, double totalValue) {}

    public record Summary(
            List<Entry> entries,
            List<SessionSummary> sessions,
            int totalDrops,
            int pricedDrops,
            double totalValue) {
        public static final Summary EMPTY = new Summary(List.of(), List.of(), 0, 0, 0.0);
    }

    private DropLedger() {}

    public static Summary summarize(
            List<ChatHistoryStore.Message> messages, NeuData data, MarketPrices prices) {
        if (messages == null || messages.isEmpty()) return Summary.EMPTY;
        boolean hasPrices = prices != null && prices.hasData();
        List<Entry> entries = new ArrayList<>();
        Map<String, SessionAcc> sessionMap = new LinkedHashMap<>();
        int pricedDrops = 0;
        double totalValue = 0.0;

        for (var m : messages) {
            if (m == null || "PLAYER".equals(m.source())) continue;
            if (!ChatHistory.isRareDropMessage(m.text())) continue;
            String colored = ChatHistory.reconstructColoredText(m);
            var parsed = ChatHistory.parseDropItem(colored);
            String itemName =
                    parsed != null
                            ? parsed.itemName()
                            : SkyblockContext.stripFormatting(m.text()).strip();
            int count = parsed != null ? parsed.count() : 1;
            String neuId = parsed != null ? ChatHistory.resolveDropNeuId(colored, data) : "";
            double value =
                    (hasPrices && !neuId.isEmpty())
                            ? StorageValuation.itemValue(neuId, count, prices)
                            : -1.0;

            if (value > 0.0 && Double.isFinite(value)) {
                pricedDrops++;
                totalValue += value;
            } else {
                value = -1.0;
            }

            String runId = runIdOf(m.session());
            entries.add(
                    new Entry(
                            m.id(),
                            m.time(),
                            m.offset(),
                            runId,
                            itemName,
                            neuId,
                            count,
                            value,
                            m.text()));
            var acc = sessionMap.computeIfAbsent(runId, SessionAcc::new);
            acc.record(m.time(), value);
        }

        if (entries.isEmpty()) return Summary.EMPTY;
        entries.sort(
                Comparator.comparingLong(Entry::time)
                        .thenComparingLong(Entry::messageId)
                        .reversed());

        List<SessionSummary> sessions = new ArrayList<>(sessionMap.size());
        for (var acc : sessionMap.values()) {
            sessions.add(
                    new SessionSummary(
                            acc.session, acc.firstTime, acc.lastTime, acc.drops, acc.totalValue));
        }
        sessions.sort(Comparator.comparingLong(SessionSummary::lastTime).reversed());

        return new Summary(
                Collections.unmodifiableList(entries),
                Collections.unmodifiableList(sessions),
                entries.size(),
                pricedDrops,
                totalValue);
    }

    public static String runIdOf(String session) {
        if (session == null || session.isEmpty()) return "unknown";
        int slash = session.indexOf('/');
        return slash > 0 ? session.substring(0, slash) : session;
    }

    private static final class SessionAcc {
        final String session;
        long firstTime = Long.MAX_VALUE;
        long lastTime = Long.MIN_VALUE;
        int drops;
        double totalValue;

        SessionAcc(String session) {
            this.session = session;
        }

        void record(long time, double value) {
            if (time < firstTime) firstTime = time;
            if (time > lastTime) lastTime = time;
            drops++;
            if (value > 0.0) totalValue += value;
        }
    }
}
