package dev.sanctuaryorbs.lite;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

import com.mojang.blaze3d.Blaze3D;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import dev.sanctuaryorbs.OrbHudClient;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Local, session-only placement. Does not send commands or write to the world. */
public final class LiteProjection {
    private static final ExecutorService IO =
            Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "LUS schematic reader");
                t.setDaemon(true);
                return t;
            });
    private static LiteScene scene;
    private static ClientLevel world;
    private static BlockPos origin = BlockPos.ZERO;
    private static int generation, rotation, layer, opacity = 50, delay;
    private static boolean visible, busy, requested;
    private static String message = "", summary = "";
    private static KeyMapping menuKey, toggleKey, upKey, downKey;
    private static final String SAMPLE = "@Cabin";

    private LiteProjection() {}

    public static void init(KeyMapping.Category cat) {
        menuKey = bind("blueprint", cat);
        toggleKey = bind("blueprint_toggle", cat);
        upKey = bind("blueprint_up", cat);
        downKey = bind("blueprint_down", cat);
        LiteRender.init();
        ClientTickEvents.END_CLIENT_TICK.register(LiteProjection::tick);
    }

    private static KeyMapping bind(String id, KeyMapping.Category cat) {
        return KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.sanctuary_orbs." + id, InputConstants.UNKNOWN.getValue(), cat));
    }

    static String tr(String zh, String en) {
        return OrbHudClient.config
                        .language
                        .resolve(Minecraft.getInstance().options.languageCode)
                        .equals("zh_cn")
                ? zh
                : en;
    }

    static boolean busy() {
        return busy;
    }

    static boolean active() {
        return scene != null;
    }

    static boolean visible() {
        return scene != null && visible;
    }

    static String name() {
        return scene == null ? "" : scene.name;
    }

    static int layer() {
        return layer;
    }

    static int height() {
        return scene == null ? 0 : scene.plan.height();
    }

    static int angle() {
        return rotation * 90;
    }

    static int opacity() {
        return opacity;
    }

    static String position() {
        return scene == null ? "—" : origin.getX() + "  " + origin.getY() + "  " + origin.getZ();
    }

    static String dimensions() {
        return scene == null
                ? ""
                : scene.width(rotation)
                        + "×"
                        + height()
                        + "×"
                        + scene.length(rotation)
                        + " · "
                        + scene.plan.size();
    }

    static String status() {
        if (!message.isEmpty()) return message;
        if (scene == null) return tr("选择左边的蓝图开始投影", "Choose a schematic on the left");
        if (!visible) return tr("投影已隐藏", "Preview hidden");
        return summary;
    }

    private static void tell(String text) {
        var mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.sendSystemMessage(Component.literal("§b[LUS] §r" + text));
    }

    private static Path folder() throws IOException {
        var path = FabricLoader.getInstance().getGameDir().resolve("schematics");
        Files.createDirectories(path);
        if (!Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS))
            throw new IOException("请使用本地 schematics 目录");
        return path.toRealPath();
    }

    static List<String> files() {
        var files = new ArrayList<String>();
        files.add(SAMPLE);
        try {
            var root = folder();
            try (var paths = Files.walk(root, 8)) {
                paths.limit(20000)
                        .filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
                        .map(p -> root.relativize(p).toString().replace('\\', '/'))
                        .filter(n -> n.toLowerCase(Locale.ROOT).endsWith(".litematic"))
                        .sorted(String.CASE_INSENSITIVE_ORDER)
                        .forEach(files::add);
            }
        } catch (Exception e) {
            message = tr("无法列出 schematics 目录", "Cannot read schematics directory");
        }
        return files;
    }

    static void openFolder() {
        try {
            Path dir = folder();
            var mc = Minecraft.getInstance();
            CompletableFuture.runAsync(() -> Blaze3D.openPath(dir))
                    .exceptionally(err -> {
                        mc.execute(() ->
                                message =
                                        tr(
                                                "请手动打开游戏目录中的 schematics",
                                                "Open schematics in the game directory"));
                        return null;
                    });
        } catch (Exception e) {
            message = tr("请手动打开游戏目录中的 schematics", "Open schematics in the game directory");
        }
    }

    private static LitePlan read(String filename) throws IOException {
        if (SAMPLE.equals(filename))
            return LitePlan.read(
                    LiteProjection.class.getResourceAsStream(
                            "/assets/sanctuary_orbs/blueprints/cabin.litematic"));
        return LitePlan.read(localFile(folder(), filename));
    }

    /**
     * Reject rooted paths (including network shares), parent references and links before opening.
     */
    static Path localFile(Path root, String name) throws IOException {
        String normalized = name.replace('\\', '/');
        if (normalized.isBlank()
                || normalized.startsWith("/")
                || normalized.contains(":")
                || normalized.chars().anyMatch(Character::isISOControl))
            throw new IOException("请使用相对路径");
        if (!normalized.toLowerCase(Locale.ROOT).endsWith(".litematic")) normalized += ".litematic";
        Path file = root;
        for (String part : normalized.split("/")) {
            if (part.equals("..") || part.equals(".") || part.isBlank())
                throw new IOException("蓝图路径无效");
            file = file.resolve(part);
            if (Files.isSymbolicLink(file)) throw new IOException("不支持符号链接");
        }
        if (!file.toRealPath().startsWith(root.toRealPath()))
            throw new IOException("请选择 schematics 目录内的蓝图");
        return file;
    }

    static void load(String filename) {
        var mc = Minecraft.getInstance();
        if (busy || mc.level == null || mc.player == null) {
            message = busy ? tr("正在读取，请稍等", "Loading…") : tr("请先进入世界", "Join a world first");
            return;
        }
        final var level = mc.level;
        final var start = mc.player.blockPosition().immutable();
        final int ticket = ++generation;
        world = level;
        busy = true;
        message = tr("读取蓝图中…", "Loading schematic…");
        CompletableFuture.supplyAsync(() -> parse(filename), IO)
                .whenComplete((loaded, failure) ->
                        mc.execute(() -> {
                            if (ticket != generation) return;
                            busy = false;
                            if (mc.level != level || mc.player == null) {
                                stop();
                                return;
                            }
                            if (failure != null) {
                                loadFailed(failure);
                                return;
                            }
                            try {
                                activate(loaded, start);
                            } catch (RuntimeException ex) {
                                loadFailed(ex);
                            }
                        }));
    }

    private static LiteScene parse(String filename) {
        try {
            var plan = read(filename);
            if (plan.size() == 0) throw new IOException("蓝图没有可投影的方块");
            return new LiteScene(filename, plan);
        } catch (IOException e) {
            throw new CompletionException(e);
        }
    }

    private static void activate(LiteScene loaded, BlockPos start) {
        loaded.resolve();
        if (loaded.unknown >= loaded.plan.palette().size())
            throw new IllegalArgumentException("未识别出可用的方块类型");
        scene = loaded;
        rotation = layer = 0;
        origin = start;
        visible = true;
        refresh();
        String name = SAMPLE.equals(loaded.name) ? tr("小屋", "Cabin") : loaded.name;
        String info = name + " · " + dimensions() + " · " + position();
        if (loaded.unknown + loaded.inexact > 0) {
            info +=
                    tr("  跳过未知状态 ", "  Unknown states skipped ")
                            + loaded.unknown
                            + tr("，近似 ", " · Approximate ")
                            + loaded.inexact;
        }
        tell(info);
    }

    private static void loadFailed(Throwable error) {
        Throwable cause =
                error instanceof CompletionException && error.getCause() != null
                        ? error.getCause()
                        : error;
        String detail = cause instanceof NoSuchFileException ? "未找到文件" : cause.getMessage();
        if (detail == null || detail.length() > 65) detail = "格式或方块状态无效";
        message = tr("加载失败 · " + detail, "Load failed. Check the file format and name.");
        tell(message);
    }

    static void stop() {
        generation++;
        scene = null;
        world = null;
        busy = visible = false;
        layer = rotation = 0;
        summary = message = "";
        LiteRender.show(null, List.of(), opacity);
    }

    private static void refresh() {
        delay = 0;
        message = summary = "";
        if (!visible) LiteRender.show(null, List.of(), opacity);
    }

    private static void at(BlockPos pos) {
        if (scene == null || world == null) return;
        if (!world.isInWorldBounds(pos)) {
            message = tr("坐标超出世界范围", "Outside world bounds");
            return;
        }
        origin = pos.immutable();
        refresh();
    }

    static void here() {
        var player = Minecraft.getInstance().player;
        if (player != null) at(player.blockPosition());
    }

    static void aim() {
        if (Minecraft.getInstance().hitResult instanceof BlockHitResult hit
                && hit.getType() == HitResult.Type.BLOCK)
            at(hit.getBlockPos().relative(hit.getDirection()));
        else message = tr("请先看向一个方块表面", "Look at a block face first");
    }

    static void move(int dx, int dy, int dz) {
        at(origin.offset(dx, dy, dz));
    }

    static void rotate() {
        if (active()) {
            rotation = (rotation + 1) & 3;
            refresh();
        }
    }

    static void layerStep(int delta) {
        if (!active()) return;
        setLayer(layer == 0 ? (delta < 0 ? height() : 1) : Math.clamp(layer + delta, 1, height()));
    }

    static void all() {
        setLayer(0);
    }

    static void setLayer(int n) {
        if (n < 0 || n > height()) {
            message = tr("有效层数为 1 至 ", "Layer range 1–") + height();
            return;
        }
        layer = n;
        refresh();
    }

    static void opacityStep(int delta) {
        opacity = Math.clamp(opacity + 10 * delta, 10, 90);
        refresh();
    }

    static void toggle() {
        if (active()) {
            visible = !visible;
            refresh();
        }
    }

    private static void tick(Minecraft mc) {
        if (world != null && (mc.level != world || mc.player == null)) stop();
        boolean free = mc.gui.screen() == null && mc.isWindowActive() && mc.player != null;
        while (menuKey.consumeClick()) if (free) requested = true;
        if (requested) {
            requested = false;
            if (mc.player != null && mc.level != null) mc.gui.setScreen(new LiteScreen(null));
        }
        while (toggleKey.consumeClick()) if (free) toggle();
        while (upKey.consumeClick()) if (free) layerStep(1);
        while (downKey.consumeClick()) if (free) layerStep(-1);
        if (!visible() || mc.player == null || world == null || delay-- > 0) return;
        delay = 5;
        try {
            var view =
                    scene.compare(
                            origin,
                            mc.player.blockPosition(),
                            rotation,
                            layer,
                            pos ->
                                    world.isInWorldBounds(pos) && world.hasChunkAt(pos)
                                            ? world.getBlockState(pos)
                                            : null);
            LiteRender.show(world, view.cells(), opacity);
            if (view.clipped())
                summary = tr("仅显示附近部分方块，建议分层", "Preview capped · try a single layer");
            else if (view.missing() + view.wrong() + view.correct() == 0)
                summary = tr("附近 64 格内暂无可见方块", "No visible blocks within 64 blocks");
            else
                summary =
                        tr("附近 · 缺 ", "Nearby · missing ")
                                + view.missing()
                                + tr("  错 ", "  wrong ")
                                + view.wrong()
                                + tr("  已建 ", "  built ")
                                + view.correct();
        } catch (RuntimeException e) {
            visible = false;
            refresh();
            message = tr("渲染异常，已暂停投影", "Preview suspended after render error");
            org.slf4j.LoggerFactory.getLogger("LUS projection")
                    .warn("Failed to prepare preview", e);
            tell(message);
        }
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> action(
            String name, Runnable fn) {
        return literal(name).executes(ctx -> run(fn));
    }

    private static int run(Runnable fn) {
        if (scene == null) {
            tell(tr("请先用 /lus bp 选择蓝图", "Choose a schematic with /lus bp first"));
            return 0;
        }
        message = "";
        fn.run();
        if (!message.isEmpty()) tell(message);
        return 1;
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> coords(
            String name, boolean relative) {
        var xArgument = argument("x", IntegerArgumentType.integer(-30000000, 30000000));
        var yArgument = argument("y", IntegerArgumentType.integer(-4096, 4096));
        var zArgument = argument("z", IntegerArgumentType.integer(-30000000, 30000000));
        zArgument.executes(c -> {
            int x = IntegerArgumentType.getInteger(c, "x");
            int y = IntegerArgumentType.getInteger(c, "y");
            int z = IntegerArgumentType.getInteger(c, "z");
            return relative ? run(() -> move(x, y, z)) : run(() -> at(new BlockPos(x, y, z)));
        });
        return literal(name).then(xArgument.then(yArgument.then(zArgument)));
    }

    public static LiteralArgumentBuilder<FabricClientCommandSource> commands() {
        var file = argument("file", StringArgumentType.greedyString());
        file.executes(c -> {
            load(StringArgumentType.getString(c, "file"));
            return 1;
        });
        var number = argument("n", IntegerArgumentType.integer(1));
        number.executes(c -> run(() -> setLayer(IntegerArgumentType.getInteger(c, "n"))));
        return literal("bp")
                .executes(c -> {
                    requested = true;
                    return 1;
                })
                .then(
                        literal("demo")
                                .executes(c -> {
                                    load(SAMPLE);
                                    return 1;
                                }))
                .then(literal("load").then(file))
                .then(coords("at", false))
                .then(coords("move", true))
                .then(action("here", LiteProjection::here))
                .then(action("aim", LiteProjection::aim))
                .then(action("rotate", LiteProjection::rotate))
                .then(action("all", LiteProjection::all))
                .then(action("toggle", LiteProjection::toggle))
                .then(
                        literal("stop")
                                .executes(c -> {
                                    stop();
                                    return 1;
                                }))
                .then(literal("layer").then(number));
    }
}
