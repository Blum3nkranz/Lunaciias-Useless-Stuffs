package dev.sanctuaryorbs.core;

import java.util.*;
import java.util.function.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;

/** World-scoped discovery deduplication and a shared, paced outbound queue. */
public final class DiscoveryMessages {
    public static final long SEND_INTERVAL = 2_000_000_000L,
            GROUP_WINDOW = 2_000_000_000L,
            GROUP_SILENCE = 15_000_000_000L;
    public static final int MAX_HISTORY = 64;

    public record Key(Object source, Object target) {}

    public record SentEntry(String channelCommand, String text, long sentAtNanos) {}

    public record ResendSpec(boolean bySeconds, int value) {}

    private static final class Seen {
        boolean local, sent, queued;
    }

    private interface Delivery {}

    private record ResendDelivery(String channelCommand, String text) implements Delivery {}

    private record Pending(
            Key key,
            Seen seen,
            Supplier<DiscoveryConfig> settings,
            String text,
            BooleanSupplier valid)
            implements Delivery {}

    private record Member(
            Key key,
            Seen seen,
            String name,
            int x,
            int y,
            int z,
            double distance,
            BooleanSupplier valid) {}

    private static final class Group implements Delivery {
        final Object source;
        final Supplier<DiscoveryConfig> settings;
        final Consumer<String> local;
        final BiFunction<String, Integer, String> label;
        final Map<Key, Member> members = new LinkedHashMap<>();
        long due, localDue;
        boolean queued;

        Group(
                Object source,
                Supplier<DiscoveryConfig> settings,
                Consumer<String> local,
                BiFunction<String, Integer, String> label,
                long now) {
            this.source = source;
            this.settings = settings;
            this.local = local;
            this.label = label;
            due = localDue = now + GROUP_WINDOW;
        }

        List<Member> eligible(boolean local) {
            return members.values().stream()
                    .filter(m -> local ? !m.seen.local : !m.seen.sent)
                    .toList();
        }

        String text(List<Member> selected) {
            var nearest =
                    selected.stream()
                            .min(Comparator.comparingDouble(Member::distance))
                            .orElseThrow();
            return DiscoveryMessages.text(
                    label.apply(nearest.name, selected.size()), nearest.x, nearest.y, nearest.z);
        }
    }

    private final Map<Key, Seen> seen = new HashMap<>();
    private final ArrayDeque<Delivery> pending = new ArrayDeque<>();
    private final ArrayDeque<SentEntry> sentHistory = new ArrayDeque<>();
    private final Map<Object, Group> groups = new LinkedHashMap<>();
    private final Map<Object, Long> quietUntil = new HashMap<>();
    private long nextSend;
    private static final Pattern CONTROL_CHARS = Pattern.compile("[\\p{Cntrl}\\u2028\\u2029]");

    public static ResendSpec parseResendArg(String raw) {
        if (raw == null) return null;
        String s = raw.strip();
        if (s.isEmpty()) return null;
        boolean bySeconds = s.endsWith("s") || s.endsWith("S");
        String numPart = bySeconds ? s.substring(0, s.length() - 1) : s;
        if (numPart.isEmpty() || !numPart.chars().allMatch(c -> c >= '0' && c <= '9')) return null;
        try {
            int value = Integer.parseInt(numPart);
            int max = bySeconds ? 86_400 : MAX_HISTORY;
            if (value < 1 || value > max) return null;
            return new ResendSpec(bySeconds, value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void recordSent(String channelCommand, String text, long now) {
        sentHistory.addLast(new SentEntry(channelCommand, text, now));
        while (sentHistory.size() > MAX_HISTORY) sentHistory.removeFirst();
    }

    public int resend(ResendSpec spec, long nowNanos) {
        if (spec == null || sentHistory.isEmpty()) return 0;
        List<SentEntry> matched = new ArrayList<>();
        if (spec.bySeconds()) {
            long windowNanos = spec.value() * 1_000_000_000L;
            for (SentEntry entry : sentHistory) {
                long age = nowNanos - entry.sentAtNanos();
                if (age >= 0L && age <= windowNanos) matched.add(entry);
            }
        } else {
            int skip = Math.max(0, sentHistory.size() - spec.value());
            int idx = 0;
            for (SentEntry entry : sentHistory) {
                if (idx++ >= skip) matched.add(entry);
            }
        }
        for (SentEntry entry : matched) {
            pending.addLast(new ResendDelivery(entry.channelCommand(), entry.text()));
        }
        return matched.size();
    }

    public static String text(String name, int x, int y, int z) {
        String clean =
                CONTROL_CHARS
                        .matcher(SkyblockContext.stripFormatting(name))
                        .replaceAll(" ")
                        .strip();
        int end = Math.min(160, clean.length());
        if (end > 0 && Character.isHighSurrogate(clean.charAt(end - 1))) end--;
        return "x: " + x + ", y: " + y + ", z: " + z + " | (" + clean.substring(0, end) + ")";
    }

    private static String suffix() {
        var letters = new char[5];
        for (int i = 0; i < letters.length; i++)
            letters[i] = (char) ('a' + ThreadLocalRandom.current().nextInt(26));
        return " [" + new String(letters) + "]";
    }

    public void observe(
            Key key,
            DiscoveryConfig config,
            String text,
            BooleanSupplier valid,
            Consumer<String> local) {
        observe(key, () -> config, text, valid, local);
    }

    public void observe(
            Key key,
            Supplier<DiscoveryConfig> settings,
            String text,
            BooleanSupplier valid,
            Consumer<String> local) {
        var config = settings.get();
        if (!config.sendCoordinates && !config.localCoordinates) return;
        var entry = seen.computeIfAbsent(key, k -> new Seen());
        if (config.localCoordinates && !entry.local) {
            local.accept(text);
            entry.local = true;
        }
        if (config.sendCoordinates && !entry.sent && !entry.queued) {
            entry.queued = true;
            pending.addLast(new Pending(key, entry, settings, text, valid));
        }
    }

    /** ESP batches are per filter; keep refreshing positions and merge into an unsent batch. */
    public void observeGroup(
            Key key,
            Supplier<DiscoveryConfig> settings,
            String name,
            int x,
            int y,
            int z,
            double distance,
            BooleanSupplier valid,
            Consumer<String> local,
            BiFunction<String, Integer, String> label,
            long now) {
        var config = settings.get();
        if (!config.sendCoordinates && !config.localCoordinates) return;
        var entry = seen.computeIfAbsent(key, k -> new Seen());
        var group = groups.get(key.source);
        if (now < quietUntil.getOrDefault(key.source, 0L)
                && (group == null || !group.members.containsKey(key))) {
            entry.local = entry.sent = true;
            return;
        }
        if ((entry.local || !config.localCoordinates) && (entry.sent || !config.sendCoordinates))
            return;
        if (group == null) {
            group = new Group(key.source, settings, local, label, now);
            groups.put(key.source, group);
        }
        group.members.put(key, new Member(key, entry, name, x, y, z, distance, valid));
    }

    private void silence(Group group, int count, long now) {
        if (count >= 2) quietUntil.put(group.source, now + GROUP_SILENCE);
    }

    public void tick(long now, Consumer<String> command) {
        for (var iterator = groups.values().iterator(); iterator.hasNext(); ) {
            var group = iterator.next();
            var config = group.settings.get();
            group.members
                    .values()
                    .removeIf(m ->
                            !m.valid.getAsBoolean()
                                    || ((m.seen.local || !config.localCoordinates)
                                            && (m.seen.sent || !config.sendCoordinates)));
            if (group.members.isEmpty()) {
                iterator.remove();
                continue;
            }
            if (config.localCoordinates && now >= group.localDue) {
                var selected = group.eligible(true);
                if (!selected.isEmpty()) {
                    group.local.accept(group.text(selected));
                    selected.forEach(m -> m.seen.local = true);
                    silence(group, selected.size(), now);
                    group.localDue = now + GROUP_WINDOW;
                }
            }
            if (config.sendCoordinates
                    && now >= group.due
                    && !group.queued
                    && !group.eligible(false).isEmpty()) {
                group.queued = true;
                pending.addLast(group);
            }
        }
        pending.removeIf(delivery -> {
            if (delivery instanceof ResendDelivery) return false;
            if (delivery instanceof Pending p) {
                if (!p.settings.get().sendCoordinates || !p.valid.getAsBoolean()) {
                    p.seen.queued = false;
                    return true;
                }
                return false;
            }
            var group = (Group) delivery;
            if (groups.get(group.source) != group
                    || !group.settings.get().sendCoordinates
                    || group.eligible(false).isEmpty()) {
                group.queued = false;
                return true;
            }
            return false;
        });
        if (now < nextSend || pending.isEmpty()) return;
        var delivery = pending.removeFirst();
        if (delivery instanceof Pending p) {
            var config = p.settings.get();
            config.normalize();
            command.accept(config.channel.command + " " + p.text + suffix());
            recordSent(config.channel.command, p.text, now);
            p.seen.queued = false;
            p.seen.sent = true;
        } else if (delivery instanceof ResendDelivery r) {
            command.accept(r.channelCommand + " " + r.text + suffix());
        } else {
            var group = (Group) delivery;
            var config = group.settings.get();
            config.normalize();
            var selected = group.eligible(false);
            String body = group.text(selected);
            command.accept(config.channel.command + " " + body + suffix());
            recordSent(config.channel.command, body, now);
            selected.forEach(m -> m.seen.sent = true);
            silence(group, selected.size(), now);
            group.queued = false;
            group.due = now + GROUP_WINDOW;
        }
        nextSend = now + SEND_INTERVAL;
    }

    public void clear() {
        seen.clear();
        pending.clear();
        sentHistory.clear();
        groups.clear();
        quietUntil.clear();
        nextSend = 0;
    }
}
