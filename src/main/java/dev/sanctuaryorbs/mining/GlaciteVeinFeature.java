package dev.sanctuaryorbs.mining;

import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.core.AdventureLocation;
import dev.sanctuaryorbs.mining.GlaciteVeinLogic.Tier;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;

/** Low-overhead spherical scanner for exposed Glacite Umber & Tungsten vein blocks. */
public final class GlaciteVeinFeature {
    public record HighlightBlock(BlockPos pos, Tier tier, int exposedFaceMask) {}

    private static final Direction[] DIRECTIONS = Direction.values();
    private static List<HighlightBlock> cachedBlocks = List.of();
    private static ClientLevel lastLevel;
    private static BlockPos lastScanCenter;
    private static int lastConfigKey;
    private static boolean dirty = true;
    private static int ticks;

    private GlaciteVeinFeature() {}

    static Tier classifyBlock(Block block) {
        if (block == Blocks.RED_SANDSTONE
                || block == Blocks.SMOOTH_RED_SANDSTONE
                || block == Blocks.CUT_RED_SANDSTONE
                || block == Blocks.CHISELED_RED_SANDSTONE) {
            return Tier.UMBER_RED_SANDSTONE;
        }
        if (block == Blocks.DYED_TERRACOTTA.brown()) return Tier.UMBER_BROWN_TERRACOTTA;
        if (block == Blocks.TERRACOTTA) return Tier.UMBER_LIGHT_TERRACOTTA;
        if (block == Blocks.CLAY) return Tier.TUNGSTEN_CLAY;
        if (block == Blocks.COBBLESTONE) return Tier.TUNGSTEN_COBBLESTONE;
        return null;
    }

    public static boolean shouldScan(GlaciteVeinConfig cfg) {
        return !cfg.glaciteOnly
                || GlaciteVeinLogic.isGlaciteContext(
                        AdventureLocation.skyblock(), AdventureLocation.mode());
    }

    public static boolean inMineshaft(GlaciteVeinConfig cfg) {
        return AdventureLocation.is("mineshaft")
                || (!cfg.glaciteOnly && !AdventureLocation.skyblock());
    }

    public static List<HighlightBlock> blocks() {
        return cachedBlocks;
    }

    public static void onBlockChanged(BlockPos pos) {
        var mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || OrbHudClient.config == null) return;
        var cfg = OrbHudClient.config.glaciteVein;
        if (!cfg.enabled) return;
        int limit = cfg.radius + 2;
        if (pos.distSqr(mc.player.blockPosition()) <= (double) limit * limit) {
            dirty = true;
        }
    }

    public static void reset() {
        cachedBlocks = List.of();
        lastLevel = null;
        lastScanCenter = null;
        lastConfigKey = 0;
        dirty = true;
        ticks = 0;
    }

    public static void tick() {
        var mc = Minecraft.getInstance();
        if (mc == null || OrbHudClient.config == null) {
            if (!cachedBlocks.isEmpty()) reset();
            return;
        }
        var cfg = OrbHudClient.config.glaciteVein;
        if (mc.level != lastLevel) {
            reset();
            lastLevel = mc.level;
        }
        if (mc.level == null || mc.player == null || !cfg.enabled || !shouldScan(cfg)) {
            if (!cachedBlocks.isEmpty()) {
                cachedBlocks = List.of();
                lastScanCenter = null;
            }
            dirty = true;
            return;
        }

        boolean inShaft = inMineshaft(cfg);
        int configKey =
                cfg.radius
                        | (cfg.exposedFacesOnly ? 1 << 8 : 0)
                        | (cfg.umberEnabled ? 1 << 9 : 0)
                        | (cfg.tungstenEnabled ? 1 << 10 : 0)
                        | (cfg.tungstenCobbleInShaftMsb ? 1 << 11 : 0)
                        | (inShaft ? 1 << 12 : 0)
                        | (cfg.glaciteOnly ? 1 << 13 : 0);
        BlockPos center = mc.player.blockPosition();
        boolean moved = lastScanCenter == null || center.distSqr(lastScanCenter) >= 2.25;
        boolean periodic = (++ticks % 4) == 0;
        if (!dirty && !moved && !periodic && configKey == lastConfigKey) {
            return;
        }

        dirty = false;
        lastScanCenter = center.immutable();
        lastConfigKey = configKey;
        cachedBlocks = scan(mc.level, center, cfg, inShaft);
    }

    private static List<HighlightBlock> scan(
            ClientLevel level, BlockPos center, GlaciteVeinConfig cfg, boolean inShaft) {
        int r = Math.clamp(cfg.radius, 6, 32);
        int rSq = r * r;
        int minY = level.getMinY();
        int maxY = level.getMaxY() - 1;
        int cx0 = center.getX();
        int cy0 = center.getY();
        int cz0 = center.getZ();

        int yStart = Math.max(minY, cy0 - r);
        int yEnd = Math.min(maxY, cy0 + r);

        var result = new ArrayList<HighlightBlock>();
        var cursor = new BlockPos.MutableBlockPos();
        var neighbor = new BlockPos.MutableBlockPos();

        int cachedChunkX = Integer.MIN_VALUE;
        int cachedChunkZ = Integer.MIN_VALUE;
        LevelChunk cachedChunk = null;

        for (int x = cx0 - r; x <= cx0 + r; x++) {
            int dx = x - cx0;
            int dxSq = dx * dx;
            int chunkX = x >> 4;
            for (int z = cz0 - r; z <= cz0 + r; z++) {
                int dz = z - cz0;
                int xzSq = dxSq + dz * dz;
                if (xzSq > rSq) continue;
                int chunkZ = z >> 4;
                if (chunkX != cachedChunkX || chunkZ != cachedChunkZ) {
                    cachedChunkX = chunkX;
                    cachedChunkZ = chunkZ;
                    cachedChunk = level.hasChunk(chunkX, chunkZ) ? level.getChunk(chunkX, chunkZ) : null;
                }
                if (cachedChunk == null) continue;
                for (int y = yStart; y <= yEnd; y++) {
                    int dy = y - cy0;
                    if (xzSq + dy * dy > rSq) continue;
                    var state = cachedChunk.getBlockState(cursor.set(x, y, z));
                    if (state.isAir()) continue;
                    Tier tier = classifyBlock(state.getBlock());
                    if (tier == null) continue;
                    if (tier == Tier.UMBER_RED_SANDSTONE
                            || tier == Tier.UMBER_BROWN_TERRACOTTA
                            || tier == Tier.UMBER_LIGHT_TERRACOTTA) {
                        if (!cfg.umberEnabled) continue;
                    } else {
                        if (!cfg.tungstenEnabled) continue;
                        if (tier == Tier.TUNGSTEN_COBBLESTONE
                                && (!inShaft || !cfg.tungstenCobbleInShaftMsb)) {
                            continue;
                        }
                    }

                    int mask = 0;
                    for (var dir : DIRECTIONS) {
                        neighbor.setWithOffset(cursor, dir);
                        if (!level.getBlockState(neighbor).isSolidRender()) {
                            mask |= 1 << dir.ordinal();
                        }
                    }
                    if (cfg.exposedFacesOnly && mask == 0) continue;
                    result.add(new HighlightBlock(cursor.immutable(), tier, mask));
                }
            }
        }
        return result;
    }
}
