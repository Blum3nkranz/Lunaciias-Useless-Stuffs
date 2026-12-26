package dev.sanctuaryorbs.esp;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import dev.sanctuaryorbs.core.SkyblockContext;

/** Persisted expression tree. Invalid/incomplete trees never match, even under NOT. */
public final class EspCondition {
    public enum Type {
        NAME_CONTAINS,
        SKYBLOCK_MOB_TYPE,
        MOB_TYPE,
        DISTANCE_GT,
        DISTANCE_LT,
        IN_LOCATION,
        AND,
        OR,
        NOT
    }

    public Type type = Type.NAME_CONTAINS;
    public String text = "";
    public String skyblockMobType = "";
    public String mobType = "";
    public String location = "";
    public double distance = 30;
    public List<EspCondition> children = new ArrayList<>();

    public record Subject(
            List<String> names,
            double distance,
            boolean skyblock,
            String location,
            String dungeonPhase,
            String mobType) {
        public Subject(List<String> names, double distance) {
            this(names, distance, true, "", "", "");
        }

        public Subject(
                List<String> names,
                double distance,
                boolean skyblock,
                String location,
                String dungeonPhase) {
            this(names, distance, skyblock, location, dungeonPhase, "");
        }
    }

    public static String normalizeName(String text) {
        return SkyblockContext.stripFormatting(text).toLowerCase(Locale.ROOT);
    }

    public boolean valid() {
        return valid(0);
    }

    private boolean valid(int depth) {
        if (type == null || depth > 32) return false;
        return switch (type) {
            case NAME_CONTAINS -> text != null && !normalizeName(text).isBlank();
            case SKYBLOCK_MOB_TYPE -> EspSkyblockMobTypes.isValid(skyblockMobType);
            case MOB_TYPE -> EspMobTypes.isValid(mobType);
            case DISTANCE_GT, DISTANCE_LT -> Double.isFinite(distance) && distance >= 0;
            case IN_LOCATION -> EspLocation.isValid(location);
            case AND, OR ->
                    children != null
                            && !children.isEmpty()
                            && children.stream().allMatch(c -> c != null && c.valid(depth + 1));
            case NOT ->
                    children != null
                            && children.size() == 1
                            && children.getFirst() != null
                            && children.getFirst().valid(depth + 1);
        };
    }

    public Predicate<Subject> compile() {
        return valid() ? compileValid() : s -> false;
    }

    /** A conservative upper bound only. NOT/unbounded OR must never lose distant matches. */
    public double upperDistance() {
        if (!valid()) return Double.POSITIVE_INFINITY;
        return switch (type) {
            case DISTANCE_LT -> distance;
            case AND ->
                    children.stream()
                            .mapToDouble(EspCondition::upperDistance)
                            .min()
                            .orElse(Double.POSITIVE_INFINITY);
            case OR ->
                    children.stream()
                            .mapToDouble(EspCondition::upperDistance)
                            .max()
                            .orElse(Double.POSITIVE_INFINITY);
            default -> Double.POSITIVE_INFINITY;
        };
    }

    private Predicate<Subject> compileValid() {
        return switch (type) {
            case NAME_CONTAINS -> {
                String term = normalizeName(text);
                yield s -> s.names.stream().anyMatch(n -> n.contains(term));
            }
            case SKYBLOCK_MOB_TYPE -> {
                String target = EspSkyblockMobTypes.normalize(skyblockMobType);
                yield s -> EspSkyblockMobTypes.matches(target, s.names);
            }
            case MOB_TYPE -> {
                String target = EspMobTypes.normalize(mobType);
                yield s -> target.equals(EspMobTypes.normalize(s.mobType));
            }
            case DISTANCE_GT -> {
                double threshold = distance;
                yield s -> s.distance > threshold;
            }
            case DISTANCE_LT -> {
                double threshold = distance;
                yield s -> s.distance < threshold;
            }
            case IN_LOCATION -> {
                String target = location;
                yield s -> EspLocation.matches(target, s.skyblock, s.location, s.dungeonPhase);
            }
            case AND -> {
                var tests = children.stream().map(EspCondition::compileValid).toList();
                yield s -> tests.stream().allMatch(p -> p.test(s));
            }
            case OR -> {
                var tests = children.stream().map(EspCondition::compileValid).toList();
                yield s -> tests.stream().anyMatch(p -> p.test(s));
            }
            case NOT -> compileChild().negate();
        };
    }

    private Predicate<Subject> compileChild() {
        return children.getFirst().compileValid();
    }

    public void changeType(Type next) {
        type = next;
        if (children == null) children = new ArrayList<>();
        if (next == Type.NOT) {
            if (children.size() > 1) {
                var group = new EspCondition();
                group.type = Type.AND;
                group.children = new ArrayList<>(children);
                children.clear();
                children.add(group);
            } else if (children.isEmpty()) children.add(new EspCondition());
        }
    }
}
