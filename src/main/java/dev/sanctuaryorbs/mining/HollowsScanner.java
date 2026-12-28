package dev.sanctuaryorbs.mining;

import java.util.*;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import static dev.sanctuaryorbs.mining.HollowsPatterns.*;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.adventure.AdventureFeatures;
import dev.sanctuaryorbs.adventure.LocalWaypoint;
import dev.sanctuaryorbs.core.AdventureLocation;
import dev.sanctuaryorbs.core.DiscoveryChat;
import dev.sanctuaryorbs.core.DiscoveryMessages;
import dev.sanctuaryorbs.ui.UiText;

public final class HollowsScanner {
    private static final HollowsScan scan = new HollowsScan();
    private static final GrottoPaneCounter grotto = new GrottoPaneCounter();
    private static final Set<Type> reported = EnumSet.noneOf(Type.class);
    private static final Map<String, Long> visited = new LinkedHashMap<>();
    private static final Predicate<BlockState> MAGENTA_PREDICATE =
            s -> s.is(Blocks.STAINED_GLASS_PANE.magenta()) || s.is(Blocks.STAINED_GLASS.magenta());
    private static final EnumMap<Type, Predicate<BlockState>> ANCHOR_PREDICATES =
            new EnumMap<>(Type.class);

    static {
        for (var t : Type.values()) {
            final Type type = t;
            ANCHOR_PREDICATES.put(type, s -> anchor(type, s.getBlock()));
        }
    }

    private static boolean active;
    private static long visitGeneration = -1;
    private static int npcScanTicks;

    public static void init() {
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents.CHUNK_LOAD.register(
                (level, chunk) -> changed(chunk.getPos().x(), chunk.getPos().z()));
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents.CHUNK_UNLOAD.register(
                (level, chunk) -> changed(chunk.getPos().x(), chunk.getPos().z()));
    }

    public static void changed(int x, int z) {
        if (active) scan.chunkChanged(x, z);
    }

    public static void reset() {
        scan.clear();
        grotto.clear();
        reported.clear();
        active = false;
        npcScanTicks = 0;
    }

    public static void tick() {
        var mc = Minecraft.getInstance();
        var c = OrbHudClient.config.hollows;
        if (!c.enabled
                || mc.level == null
                || mc.player == null
                || !AdventureLocation.is("crystal_hollows")) {
            if (active) reset();
            return;
        }
        if (!active) {
            active = true;
            if (visitGeneration != AdventureLocation.generation()) {
                visitGeneration = AdventureLocation.generation();
                String server = AdventureLocation.server();
                Long previous = visited.put(server, System.currentTimeMillis());
                if (previous != null && c.repeatLobby)
                    AdventureFeatures.message(
                            "hollows.revisited",
                            server,
                            (System.currentTimeMillis() - previous) / 60000);
                if (visited.size() > 128) visited.remove(visited.keySet().iterator().next());
            }
        }
        var enabled = EnumSet.noneOf(Type.class);
        for (var type : Type.values()) if (c.targets.get(type.name()).enabled) enabled.add(type);
        reported.retainAll(enabled);
        scan.update(
                enabled,
                new Pos(mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ()));
        if (enabled.contains(Type.XALX) && !scan.results().containsKey(Type.XALX)) {
            if (npcScanTicks-- <= 0) {
                npcScanTicks = 9;
                for (var entity : mc.level.entitiesForRendering()) {
                    if (entity instanceof ArmorStand
                            && entity.isAlive()
                            && entity.hasCustomName()
                            && isXalxNameplate(entity.getCustomName().getString())
                            && scan.observeXalx(
                                    entity.getCustomName().getString(),
                                    new Pos(
                                            entity.getBlockX(),
                                            entity.getBlockY(),
                                            entity.getBlockZ()))) break;
                }
            }
        } else npcScanTicks = 0;
        var world = mc.level;
        var pos = new BlockPos.MutableBlockPos();
        final int[] lastCoord = {Integer.MIN_VALUE, Integer.MIN_VALUE};
        final LevelChunk[] lastChunk = {null};
        scan.tick(
                new HollowsScan.World() {
                    private LevelChunk chunk(int cx, int cz) {
                        if (cx == lastCoord[0] && cz == lastCoord[1]) return lastChunk[0];
                        lastCoord[0] = cx;
                        lastCoord[1] = cz;
                        LevelChunk c = world.hasChunk(cx, cz) ? world.getChunk(cx, cz) : null;
                        lastChunk[0] = c;
                        return c;
                    }

                    public boolean loaded(int x, int z) {
                        return chunk(x, z) != null;
                    }

                    public boolean mayContain(Type type, Pos p) {
                        LevelChunk c = chunk(p.x() >> 4, p.z() >> 4);
                        return c != null
                                && c.getSection(world.getSectionIndex(p.y()))
                                        .maybeHas(ANCHOR_PREDICATES.get(type));
                    }

                    public Block at(Pos p) {
                        LevelChunk c = chunk(p.x() >> 4, p.z() >> 4);
                        if (c == null) return null;
                        var b = c.getBlockState(pos.set(p.x(), p.y(), p.z())).getBlock();
                        if (b == Blocks.BARRIER) return Block.BARRIER;
                        if (b == Blocks.LAVA) return Block.LAVA;
                        if (b == Blocks.STAINED_GLASS.magenta()
                                || b == Blocks.STAINED_GLASS_PANE.magenta()) return Block.MAGENTA;
                        if (b == Blocks.WOOL.red()) return Block.RED_WOOL;
                        if (b == Blocks.STONE_BRICKS) return Block.STONE_BRICKS;
                        if (b == Blocks.OAK_PLANKS) return Block.OAK_PLANKS;
                        if (b == Blocks.FIRE) return Block.FIRE;
                        if (b == Blocks.COBBLESTONE_WALL) return Block.COBBLESTONE_WALL;
                        if (b == Blocks.DYED_TERRACOTTA.red()) return Block.RED_TERRACOTTA;
                        if (b == Blocks.SMOOTH_SANDSTONE) return Block.SMOOTH_SANDSTONE;
                        if (b == Blocks.DYED_TERRACOTTA.cyan()) return Block.CYAN_TERRACOTTA;
                        return Block.OTHER;
                    }
                },
                4096,
                2_000_000);
        for (var type : scan.results().keySet())
            if (reported.add(type))
                AdventureFeatures.message("hollows.found", UiText.of(type.key()).getString());
        scan.results()
                .forEach((type, p) -> {
                    var target = c.targets.get(type.name());
                    var discovery = target.effectiveDiscovery(c.discovery);
                    if (!discovery.sendCoordinates && !discovery.localCoordinates) return;
                    DiscoveryChat.found(
                            new DiscoveryMessages.Key(target, p),
                            () -> target.effectiveDiscovery(c.discovery),
                            UiText.of(type.key()).getString(),
                            p.x(),
                            p.y(),
                            p.z(),
                            () ->
                                    OrbHudClient.config.hollows == c
                                            && c.enabled
                                            && target.enabled
                                            && active
                                            && p.equals(scan.results().get(type)));
                });
        grotto.start(scan.results().get(Type.FAIRY_GROTTO));
        lastCoord[0] = Integer.MIN_VALUE;
        lastCoord[1] = Integer.MIN_VALUE;
        lastChunk[0] = null;
        grotto.tick(
                new GrottoPaneCounter.World() {
                    private LevelChunk chunk(int cx, int cz) {
                        if (cx == lastCoord[0] && cz == lastCoord[1]) return lastChunk[0];
                        lastCoord[0] = cx;
                        lastCoord[1] = cz;
                        LevelChunk ch = world.hasChunk(cx, cz) ? world.getChunk(cx, cz) : null;
                        lastChunk[0] = ch;
                        return ch;
                    }

                    public boolean loaded(int x, int z) {
                        return chunk(x, z) != null;
                    }

                    public boolean hasPanes(int x, int y, int z) {
                        if (y < world.getMinSectionY() || y >= world.getMaxSectionY()) return false;
                        LevelChunk ch = chunk(x, z);
                        return ch != null
                                && ch.getSection(world.getSectionIndexFromSectionY(y))
                                        .maybeHas(MAGENTA_PREDICATE);
                    }

                    public boolean pane(Pos p) {
                        LevelChunk ch = chunk(p.x() >> 4, p.z() >> 4);
                        if (ch == null) return false;
                        return MAGENTA_PREDICATE.test(
                                ch.getBlockState(pos.set(p.x(), p.y(), p.z())));
                    }
                },
                4096,
                1_000_000);
    }

    private static boolean anchor(Type type, net.minecraft.world.level.block.Block block) {
        return switch (type) {
            case BLUE, PURPLE, YELLOW, ORANGE, GREEN -> block == Blocks.BARRIER;
            case GOBLIN_KING -> block == Blocks.STONE_BRICKS || block == Blocks.WOOL.red();
            case DRAGON_LAIR ->
                    block == Blocks.SMOOTH_SANDSTONE || block == Blocks.DYED_TERRACOTTA.red();
            case WORM_FISH_SPOT -> block == Blocks.LAVA;
            case CORLEONE -> block == Blocks.DYED_TERRACOTTA.cyan();
            case FAIRY_GROTTO ->
                    block == Blocks.STAINED_GLASS.magenta()
                            || block == Blocks.STAINED_GLASS_PANE.magenta();
            case BEAR3 -> block == Blocks.OAK_PLANKS;
            case XALX -> false;
        };
    }

    public static String status(Type type) {
        var c = OrbHudClient.config.hollows;
        String key =
                !c.enabled
                        ? "hollows.master_off"
                        : !c.targets.get(type.name()).enabled
                                ? "hollows.target_off"
                                : !active
                                        ? "adventure.wrong_area"
                                        : "scan."
                                                + scan.status(type).name().toLowerCase(Locale.ROOT);
        if (type == Type.XALX
                && c.enabled
                && c.targets.get(type.name()).enabled
                && active
                && !scan.results().containsKey(type)) key = "hollows.xalx_waiting";
        String text = UiText.of(key).getString();
        return type == Type.FAIRY_GROTTO
                        && c.enabled
                        && active
                        && c.targets.get(type.name()).enabled
                        && scan.results().containsKey(type)
                ? text + " · " + grottoLabel()
                : text;
    }

    private static String grottoLabel() {
        return UiText.of(
                        "hollows.grotto_count",
                        grotto.count(),
                        UiText.of(
                                        "hollows.count."
                                                + grotto.status().name().toLowerCase(Locale.ROOT))
                                .getString())
                .getString();
    }

    public static Map<Type, Pos> discovered() {
        return scan.results().isEmpty() ? Map.of() : Map.copyOf(scan.results());
    }

    public static String grottoSummary() {
        return scan.results().containsKey(Type.FAIRY_GROTTO) ? grottoLabel() : "";
    }

    public static void shareSummary() {
        var mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return;
        String summary = HollowsSummaryHud.formatShareSummary(scan.results(), grottoSummary());
        if (summary.isEmpty()) {
            mc.player.sendSystemMessage(UiText.of("hollows.share_empty"));
            return;
        }
        String text = "Crystal Hollows: " + summary;
        var discovery = OrbHudClient.config.hollows.discovery;
        if (discovery.sendCoordinates && mc.getConnection() != null) {
            String cmd =
                    switch (discovery.channel) {
                        case PARTY -> "pc ";
                        case GUILD -> "gc ";
                        case COOP -> "cc ";
                        default -> "";
                    };
            if (cmd.isEmpty()) mc.getConnection().sendChat(text);
            else mc.getConnection().sendCommand(cmd + text);
        } else {
            mc.player.sendSystemMessage(
                    net.minecraft.network.chat.Component.literal("[Selene] " + text));
        }
    }

    public static List<LocalWaypoint> waypoints() {
        var c = OrbHudClient.config.hollows;
        if (!c.enabled || !active) return List.of();
        var result = new ArrayList<LocalWaypoint>();
        scan.results()
                .forEach((type, p) -> {
                    var style = c.targets.get(type.name());
                    if (style.enabled)
                        result.add(
                                new LocalWaypoint(
                                        new Vec3(p.x() + .5, p.y(), p.z() + .5),
                                        UiText.of(type.key()).getString()
                                                + (type == Type.FAIRY_GROTTO
                                                        ? " · " + grottoLabel()
                                                        : ""),
                                        style.color | 0xff000000,
                                        c.tracers,
                                        c.distance,
                                        c.coordinates));
                });
        return result;
    }
}
