package dev.sanctuaryorbs.esp;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/** Edits existing trees without changing their logical meaning during migration. */
public final class ConditionModules {
    public static EspCondition root(EspConfig.Rule rule) {
        return rule.condition;
    }

    /** Empty workspaces accept a single leaf or group; logic is only added explicitly. */
    public static boolean place(
            EspConfig.Rule rule, EspCondition node, EspCondition oldParent, EspCondition target) {
        if (node == null) return false;
        if (rule.condition == null) {
            if (oldParent != null || target != null) return false;
            rule.condition = node;
            return true;
        }
        if (target == rule.condition
                && oldParent == null
                && node != rule.condition
                && target.type != EspCondition.Type.AND
                && target.type != EspCondition.Type.OR
                && target.type != EspCondition.Type.NOT
                && (node.type == EspCondition.Type.AND
                        || node.type == EspCondition.Type.OR
                        || node.type == EspCondition.Type.NOT)) {
            node.children.add(rule.condition);
            rule.condition = node;
            return true;
        }
        return insert(rule.condition, node, oldParent, target);
    }

    public static EspCondition create(EspCondition.Type type) {
        var node = new EspCondition();
        node.type = type;
        if (type == EspCondition.Type.IN_LOCATION) node.location = "hub";
        if (type == EspCondition.Type.SKYBLOCK_MOB_TYPE) node.skyblockMobType = "undead";
        if (type == EspCondition.Type.MOB_TYPE) node.mobType = "minecraft:zombie";
        return node;
    }

    public static EspCondition toggleNot(EspCondition node) {
        if (node.type == EspCondition.Type.NOT
                && node.children != null
                && node.children.size() == 1) return node.children.getFirst();
        var not = create(EspCondition.Type.NOT);
        not.children.add(node);
        return not;
    }

    public static boolean move(EspConfig config, EspConfig.Rule rule, int delta) {
        int index = config.rules.indexOf(rule), to = index + delta;
        if (index < 0 || to < 0 || to >= config.rules.size()) return false;
        java.util.Collections.swap(config.rules, index, to);
        return true;
    }

    public static boolean moveWithinGroup(EspConfig config, EspConfig.Rule rule, int delta) {
        int index = config.rules.indexOf(rule);
        if (index < 0 || delta == 0) return false;
        String group = EspConfig.normalizeGroup(rule.group);
        int step = delta < 0 ? -1 : 1;
        for (int i = index + step; i >= 0 && i < config.rules.size(); i += step) {
            if (group.equals(EspConfig.normalizeGroup(config.rules.get(i).group))) {
                java.util.Collections.swap(config.rules, index, i);
                return true;
            }
        }
        return false;
    }

    public static int insertIndexForGroup(EspConfig config, String group) {
        String norm = EspConfig.normalizeGroup(group);
        int last = -1;
        for (int i = 0; i < config.rules.size(); i++) {
            if (norm.equals(EspConfig.normalizeGroup(config.rules.get(i).group))) last = i;
        }
        return last >= 0 ? last + 1 : config.rules.size();
    }

    public static List<String> groupNames(EspConfig config) {
        var names = new LinkedHashSet<String>();
        for (var rule : config.rules) {
            String g = EspConfig.normalizeGroup(rule.group);
            if (!g.isEmpty()) names.add(g);
        }
        return List.copyOf(names);
    }

    public static boolean insert(
            EspCondition root, EspCondition node, EspCondition oldParent, EspCondition target) {
        if (root == null
                || node == null
                || target == null
                || node == root
                || contains(node, target, 0)) return false;
        if (target.type != EspCondition.Type.AND
                && target.type != EspCondition.Type.OR
                && target.type != EspCondition.Type.NOT) return false;
        int targetDepth = depth(root, target, 0);
        if (targetDepth < 0 || targetDepth + 1 + height(node, 0) > 32) return false;
        if (target.children == null) target.children = new ArrayList<>();
        if (target.type == EspCondition.Type.NOT && !target.children.isEmpty()) return false;
        if (oldParent != null && (oldParent.children == null || !oldParent.children.contains(node)))
            return false;
        if (oldParent != null) oldParent.children.remove(node);
        target.children.add(node);
        return true;
    }

    private static boolean contains(EspCondition root, EspCondition target, int level) {
        if (root == target) return true;
        if (root == null || level > 32 || root.children == null) return false;
        for (var child : root.children) if (contains(child, target, level + 1)) return true;
        return false;
    }

    private static int depth(EspCondition root, EspCondition target, int level) {
        if (root == target) return level;
        if (root == null || level > 32 || root.children == null) return -1;
        for (var child : root.children) {
            int d = depth(child, target, level + 1);
            if (d >= 0) return d;
        }
        return -1;
    }

    private static int height(EspCondition node, int level) {
        if (node == null || level > 32) return 33;
        int h = 0;
        if (node.children != null)
            for (var child : node.children) h = Math.max(h, 1 + height(child, level + 1));
        return h;
    }
}
