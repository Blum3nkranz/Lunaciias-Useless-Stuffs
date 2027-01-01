package dev.sanctuaryorbs.esp;

import dev.sanctuaryorbs.core.BuildEdition;
import java.util.List;
import java.util.function.Predicate;

/** Compiles once after edits. Earlier rules win if several rules match one entity. */
public final class EspMatcher {
    public record Style(int color, float width, boolean tracer, boolean throughWalls) {
        public Style(int color, float width, boolean tracer) {
            this(color, width, tracer, false);
        }
    }

    private record Compiled(
            Predicate<EspCondition.Subject> condition,
            Style style,
            String name,
            EspConfig.Rule source,
            double maxDistance) {}

    private final List<Compiled> rules;

    public double maxDistance() {
        return rules.stream().mapToDouble(Compiled::maxDistance).max().orElse(0);
    }

    public EspMatcher(EspConfig config) {
        rules =
                config.rules.stream()
                        .filter(r -> r.enabled)
                        .map(r -> {
                            Predicate<EspCondition.Subject> predicate;
                            double max;
                            if (r.simpleMode) {
                                String nameTerm = EspCondition.normalizeName(r.nameContains);
                                String sbMobType = EspSkyblockMobTypes.normalize(r.skyblockMobType);
                                String mobType = EspMobTypes.normalize(r.mobType);
                                if (nameTerm.isBlank() && sbMobType.isEmpty() && mobType.isEmpty())
                                    return null;
                                double radius =
                                        Double.isFinite(r.maxDistance)
                                                ? Math.clamp(r.maxDistance, 1, 256)
                                                : 40;
                                String loc = EspLocation.normalize(r.location);
                                predicate =
                                        s -> {
                                            if (s.distance() > radius) return false;
                                            if (!loc.isEmpty()
                                                    && !EspLocation.matches(
                                                            loc,
                                                            s.skyblock(),
                                                            s.location(),
                                                            s.dungeonPhase())) return false;
                                            if (!sbMobType.isEmpty()
                                                    && !EspSkyblockMobTypes.matches(
                                                            sbMobType, s.names())) return false;
                                            if (!mobType.isEmpty()
                                                    && !mobType.equals(
                                                            EspMobTypes.normalize(s.mobType())))
                                                return false;
                                            return nameTerm.isBlank()
                                                    || s.names().stream()
                                                            .anyMatch(n -> n.contains(nameTerm));
                                        };
                                max = radius;
                            } else {
                                var condition = r.condition;
                                if (condition == null || !condition.valid()) return null;
                                predicate = condition.compile();
                                max = condition.upperDistance();
                            }
                            return new Compiled(
                                    predicate,
                                    new Style(
                                            r.argb(),
                                            r.width,
                                            r.tracer,
                                            !BuildEdition.espDepth(!r.throughWalls)),
                                    r.name,
                                    r,
                                    max);
                        })
                        .filter(java.util.Objects::nonNull)
                        .toList();
    }

    public boolean empty() {
        return rules.isEmpty();
    }

    public int size() {
        return rules.size();
    }

    public String name(int index) {
        return rules.get(index).name;
    }

    public EspConfig.Rule source(int index) {
        return rules.get(index).source;
    }

    /** Counts each entity once per matching filter; first match still owns render style. */
    public Style matchAndCount(EspCondition.Subject subject, int[] counts) {
        return matchAndCount(subject, counts, null);
    }

    public Style matchAndCount(
            EspCondition.Subject subject, int[] counts, java.util.function.IntConsumer matched) {
        Style first = null;
        for (int i = 0; i < rules.size(); i++)
            if (rules.get(i).condition.test(subject)) {
                counts[i]++;
                if (first == null) first = rules.get(i).style;
                if (matched != null) matched.accept(i);
            }
        return first;
    }

    public Style match(EspCondition.Subject subject) {
        for (var rule : rules) if (rule.condition.test(subject)) return rule.style;
        return null;
    }
}
