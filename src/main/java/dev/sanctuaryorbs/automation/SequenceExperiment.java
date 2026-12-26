// Sequence recognition adapted from OdinClient 0.3.6-r2, Copyright (c) 2026 Starred, BSD-3-Clause.
package dev.sanctuaryorbs.automation;

import java.util.*;

/** One server-acknowledged operation at a time; no speculative progress on duplicate updates. */
public final class SequenceExperiment {
    public enum Type {
        CHRONOMATRON,
        ULTRASEQUENCER
    }

    public enum Phase {
        SHOW,
        INPUT,
        END,
        UNKNOWN
    }

    public record Frame(
            Phase phase,
            Map<Integer, Integer> numbers,
            Set<Integer> glint,
            Map<Integer, String> cells,
            int round) {}

    private final Type type;
    private final List<Integer> order = new ArrayList<>();
    private Frame last;
    private int cursor, pending = -1, completed, round;
    private boolean captureNote, numberSequenceReady, uncertainProgress, waitingForData;
    private long submitted, nextAt;
    private boolean running = true, complete;
    private String reason = "experiments.observing";

    public SequenceExperiment(Type type) {
        this.type = type;
    }

    public String reason() {
        return reason;
    }

    public boolean running() {
        return running;
    }

    public int completed() {
        return completed;
    }

    // Odin checks order.size > 11 - serum after Chronomatron's completed round.
    // Our completed counter is inclusive: 12/11/10/9 notes for Serum 0/1/2/3.
    public boolean readyToClose(int serum, boolean maxXp) {
        return running
                && completed
                        >= (maxXp
                                ? (type == Type.CHRONOMATRON ? 15 : 20)
                                : (type == Type.CHRONOMATRON ? 12 : 9) - serum);
    }

    public void pause(String reason) {
        running = false;
        if (pending >= 0 || reason.equals("experiments.manual_pause")) uncertainProgress = true;
        pending = -1;
        this.reason = reason;
    }

    public void resume() {
        if (uncertainProgress) {
            reason = "experiments.wait_round";
            return;
        }
        running = true;
        reason = "experiments.observing";
    }

    public void observe(Frame f, long now) {
        // A freshly opened chest starts with empty slots. Odin simply waits for its center item;
        // it must not turn that ordinary loading state into a latched manual pause.
        if (f.phase == Phase.UNKNOWN) {
            waitingForData = true;
            reason = "experiments.observing";
            return;
        }
        waitingForData = false;
        if (f.equals(last)) return;
        var before = last;
        last = f;
        if (f.phase == Phase.END) {
            if (pending < 0 && cursor >= order.size() && !order.isEmpty())
                completed = Math.max(completed, round);
            complete = true;
            pending = -1;
            reason = "experiments.complete";
            return;
        }
        if (pending >= 0
                && before != null
                && !Objects.equals(f.cells.get(pending), before.cells.get(pending))) {
            cursor++;
            pending = -1;
        }
        if (f.phase == Phase.SHOW) {
            // The server can advance straight to the next demonstration without changing
            // the final clicked cell (notably consecutive identical Chronomatron notes).
            // That transition acknowledges the last submitted note, not an extra round.
            if (running
                    && !uncertainProgress
                    && before != null
                    && before.phase == Phase.INPUT
                    && pending >= 0
                    && cursor == order.size() - 1
                    && pending == order.get(cursor)) cursor++;
            uncertainProgress = false;
            captureNote = true;
            if (before == null || before.phase != Phase.SHOW) numberSequenceReady = false;
            if (before != null
                    && before.phase == Phase.INPUT
                    && cursor >= order.size()
                    && !order.isEmpty()) completed = Math.max(completed, round);
            pending = -1;
            if (type == Type.ULTRASEQUENCER) {
                var sorted = new TreeMap<Integer, Integer>();
                boolean valid = true;
                for (var e : f.numbers.entrySet())
                    if (sorted.put(e.getValue(), e.getKey()) != null) valid = false;
                int expected = f.round > 0 ? f.round : sorted.size();
                if (valid
                        && sorted.size() == expected
                        && expected > 0
                        && sorted.firstKey() == 1
                        && sorted.lastKey() == expected) {
                    order.clear();
                    order.addAll(sorted.values());
                    round = expected;
                    cursor = 0;
                    numberSequenceReady = true;
                }
            }
            return;
        }
        if (type == Type.ULTRASEQUENCER && !numberSequenceReady) {
            reason = "experiments.sequence_missing";
            return;
        }
        if (before == null || before.phase != Phase.INPUT || captureNote) {
            if (type == Type.CHRONOMATRON) {
                // Odin's input transition carries the newest highlighted note. An incomplete
                // transition waits.
                // Hypixel lights both cells of a note (e.g. 15 and 24 in the user's capture).
                // Odin chooses the first highlighted slot, not exactly one highlighted item.
                if (f.glint.isEmpty()) {
                    reason = "experiments.observing";
                    return;
                }
                int expected = f.round > 0 ? f.round : order.size() + 1;
                if (expected != order.size() + 1) {
                    pause("experiments.sequence_missing");
                    return;
                }
                order.add(Collections.min(f.glint));
                round = order.size();
                cursor = 0;
                captureNote = false;
            }
        } else if (type == Type.CHRONOMATRON
                && order.isEmpty()
                && f.glint.size() == 1
                && f.round == 1) {
            order.add(f.glint.iterator().next());
            round = 1;
            cursor = 0;
        }
        if (order.isEmpty()) reason = "experiments.sequence_missing";
        else if (running) reason = "experiments.running";
    }

    public int next(long now) {
        if (pending >= 0 && now - submitted >= 2000) pause("experiments.timeout");
        if (!running
                || complete
                || waitingForData
                || last == null
                || last.phase != Phase.INPUT
                || pending >= 0
                || cursor >= order.size()
                || now < nextAt
                || type == Type.ULTRASEQUENCER && !numberSequenceReady
                || type == Type.CHRONOMATRON && captureNote) return -1;
        return order.get(cursor);
    }

    public void submitted(int slot, long now, int delay) {
        pending = slot;
        submitted = now;
        nextAt = now + delay;
    }
}
