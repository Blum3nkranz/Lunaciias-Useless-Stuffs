// Adapted from Super_Shadiao/SkyDiao, MIT, fixed commit documented in REFERENCES.md.
// Region boxes: Copyright (C) 2022 NotEnoughUpdates contributors, LGPL-3.0-or-later.
// Distributed in this combined GPL-3.0-only work under LGPL 2(b). See notices.
package dev.sanctuaryorbs.mining;

import java.util.List;
import dev.sanctuaryorbs.core.SkyblockContext;

/** Pure pattern predicates; null blocks mean unavailable, never air. No Minecraft access here. */
public final class HollowsPatterns {
    public record Pos(int x, int y, int z) {
        public Pos add(int dx, int dy, int dz) {
            return new Pos(x + dx, y + dy, z + dz);
        }
    }

    public record Region(int x0, int y0, int z0, int x1, int y1, int z1) {
        public boolean contains(Pos p) {
            return p.x >= x0 && p.x <= x1 && p.y >= y0 && p.y <= y1 && p.z >= z0 && p.z <= z1;
        }

        Region expand(int n) {
            return new Region(x0 - n, y0 - n, z0 - n, x1 + n, y1 + n, z1 + n);
        }
    }

    public static final Region NUCLEUS = new Region(462, 63, 461, 564, 181, 565),
            ALL = new Region(201, 30, 201, 824, 189, 824);
    private static final Region PRECURSOR = new Region(512, 64, 512, 824, 189, 824),
            MITHRIL = new Region(512, 64, 201, 824, 189, 513),
            GOBLIN = new Region(201, 64, 512, 513, 189, 824),
            JUNGLE = new Region(201, 64, 201, 513, 189, 513),
            MAGMA = new Region(201, 30, 201, 824, 63, 824);

    public enum Type {
        BLUE(121, 130, 0xff55ffff),
        PURPLE(72, 81, 0xffaa55ff),
        YELLOW(0, 63, 0xffffff55),
        ORANGE(125, 140, 0xffffaa00),
        GREEN(97, 102, 0xff55ff55),
        GOBLIN_KING(82, 168, 0xffffaa00),
        DRAGON_LAIR(64, 189, 0xffff5555),
        WORM_FISH_SPOT(64, 189, 0xffff8855),
        CORLEONE(64, 189, 0xff55ff55),
        FAIRY_GROTTO(64, 189, 0xffff55ff),
        BEAR3(64, 189, 0xffffff55),
        XALX(0, 255, 0xff55ffff);
        public final int minY, maxY, color;

        Type(int min, int max, int color) {
            minY = min;
            maxY = max;
            this.color = color;
        }

        public String key() {
            return "hollows.target." + name().toLowerCase(java.util.Locale.ROOT);
        }

        public int stepXZ() {
            return this == FAIRY_GROTTO ? 1 : 2;
        }

        public int stepY() {
            return this == BEAR3
                            || this == CORLEONE
                            || this == FAIRY_GROTTO
                            || this == WORM_FISH_SPOT
                    ? 1
                    : 2;
        }

        public List<Region> regions() {
            return switch (this) {
                case XALX -> List.of(); // Entity observation; no verified block template.
                case BLUE -> List.of(PRECURSOR.expand(-48).expand(32));
                case PURPLE -> List.of(JUNGLE.expand(32));
                case YELLOW -> List.of(MAGMA.expand(32));
                case ORANGE, GOBLIN_KING, BEAR3 -> List.of(GOBLIN.expand(32));
                case GREEN, DRAGON_LAIR, CORLEONE -> List.of(MITHRIL.expand(32));
                case WORM_FISH_SPOT -> List.of(PRECURSOR);
                case FAIRY_GROTTO ->
                        List.of(
                                MITHRIL.expand(32),
                                JUNGLE.expand(32),
                                PRECURSOR.expand(32),
                                GOBLIN.expand(32));
            };
        }

        public boolean candidate(Region r, Pos p) {
            return ALL.contains(p)
                    && !NUCLEUS.contains(p)
                    && r.contains(p)
                    && p.y >= minY
                    && p.y <= maxY
                    && Math.floorMod(p.x - r.x0, stepXZ()) == 0
                    && Math.floorMod(p.z - r.z0, stepXZ()) == 0
                    && Math.floorMod(p.y - r.y0, stepY()) == 0
                    && (this != FAIRY_GROTTO || Math.abs(p.x + p.z) % 5 == 0);
        }
    }

    public enum Block {
        OTHER,
        BARRIER,
        LAVA,
        MAGENTA,
        RED_WOOL,
        STONE_BRICKS,
        OAK_PLANKS,
        FIRE,
        COBBLESTONE_WALL,
        RED_TERRACOTTA,
        SMOOTH_SANDSTONE,
        CYAN_TERRACOTTA
    }

    @FunctionalInterface
    public interface View {
        Block at(Pos p);
    }

    public enum State {
        MATCH,
        NO_MATCH,
        UNLOADED
    }

    public record Result(State state, Pos position) {}

    private static final class Missing extends RuntimeException {
        private Missing() {
            super(null, null, false, false);
        }
    }

    private static final Missing MISSING = new Missing();

    private static Block get(View view, Pos p) {
        Block b = view.at(p);
        if (b == null) throw MISSING;
        return b;
    }

    private static int count(View v, Pos p, int radius, int dy, Block b) {
        int count = 0;
        for (int x = -radius; x <= radius; x++)
            for (int z = -radius; z <= radius; z++) if (get(v, p.add(x, dy, z)) == b) count++;
        return count;
    }

    /** Exact NPC nameplate, never a substring in dialogue, an item name or a player name. */
    public static boolean isXalxNameplate(String name) {
        if (name == null) return false;
        String clean = SkyblockContext.stripFormatting(name).strip();
        return clean.equals("Xalx") || clean.equals("[NPC] Xalx");
    }

    public static Result match(Type type, View view, Pos input) {
        if (type == Type.XALX) return new Result(State.NO_MATCH, null);
        try {
            Pos p = input;
            Block b = get(view, p);
            boolean match = false;
            switch (type) {
                case BLUE, PURPLE, YELLOW, ORANGE, GREEN -> match = b == Block.BARRIER;
                case FAIRY_GROTTO -> match = b == Block.MAGENTA;
                case WORM_FISH_SPOT -> match = b == Block.LAVA;
                case GOBLIN_KING -> {
                    if (b == Block.RED_WOOL) {
                        p = p.add(0, -1, 0);
                        b = get(view, p);
                    }
                    match =
                            b == Block.STONE_BRICKS
                                    && count(view, p, 2, 0, Block.STONE_BRICKS) == 25
                                    && count(view, p, 2, 1, Block.RED_WOOL) == 6;
                }
                case DRAGON_LAIR -> {
                    if (b == Block.RED_TERRACOTTA) {
                        p = p.add(0, -1, 0);
                        b = get(view, p);
                    }
                    match =
                            b == Block.SMOOTH_SANDSTONE
                                    && count(view, p, 2, 0, Block.SMOOTH_SANDSTONE) >= 8
                                    && count(view, p, 2, 1, Block.RED_TERRACOTTA) >= 8;
                }
                case BEAR3 ->
                        match =
                                b == Block.OAK_PLANKS
                                        && count(view, p, 2, 0, Block.OAK_PLANKS) >= 15
                                        && count(view, p, 3, 1, Block.FIRE) == 2
                                        && count(view, p, 3, 1, Block.COBBLESTONE_WALL) == 2;
                case CORLEONE -> {
                    if (b == Block.CYAN_TERRACOTTA
                            && count(view, p, 2, 0, Block.CYAN_TERRACOTTA) >= 20) {
                        int x = 0, z = 0;
                        for (int i = 1; i <= 4; i++) {
                            if (get(view, p.add(0, 0, i)) == Block.STONE_BRICKS) z += 100;
                            if (get(view, p.add(0, 0, -i)) == Block.STONE_BRICKS) z--;
                            if (get(view, p.add(i, 0, 0)) == Block.STONE_BRICKS) x += 100;
                            if (get(view, p.add(-i, 0, 0)) == Block.STONE_BRICKS) x--;
                        }
                        match = x == 99 || z == 99;
                    }
                }
            }
            return new Result(match ? State.MATCH : State.NO_MATCH, match ? p : null);
        } catch (Missing ignored) {
            return new Result(State.UNLOADED, null);
        }
    }
}
