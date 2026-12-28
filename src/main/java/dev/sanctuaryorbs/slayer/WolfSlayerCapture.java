package dev.sanctuaryorbs.slayer;

import dev.sanctuaryorbs.mixin.WolfVariantAccessor;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.animal.wolf.WolfVariant;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.slf4j.LoggerFactory;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import dev.sanctuaryorbs.core.SkyblockContext;

/**
 * Opt-in local JSONL capture for Wolf Slayer fights (especially T5 Packmaster Soul teleports,
 * pre-teleport particles, sounds, newly spawned helper entities, and nametag state changes).
 */
public final class WolfSlayerCapture {
    private static final int MAX_TICKS = 12_000; // 10 minutes
    private static final long MAX_BYTES = 32L * 1024L * 1024L; // 32 MiB
    private static final int MAX_PARTICLES_PER_TICK = 200;
    private static final double RANGE_SQ = 24.0 * 24.0;
    private static final double WOLF_SCAN_RANGE = 28.0;
    private static final double LABEL_SCAN_RANGE = 24.0;
    private static final double JUMP_THRESHOLD = 2.5;
    private static final double TP_OTHER_THRESHOLD = 2.0;
    private static final DateTimeFormatter FILE_TS = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private static volatile WolfSlayerCapture active;

    private final Path file;
    private final BufferedWriter writer;
    private final long startedMs;
    private long tick;
    private long events;
    private long bytes;
    private int particlesThisTick;
    private int droppedParticlesThisTick;

    private Vec3 lastPlayerPos;
    private final Map<Integer, WolfSnap> wolves = new HashMap<>();
    private final Map<Integer, String> labels = new HashMap<>();
    private final Map<Integer, Vec3> specialEntities = new HashMap<>();

    private record WolfSnap(
            double x, double y, double z, float hp, boolean invisible, String variant) {}

    private WolfSlayerCapture(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        this.file = file;
        this.writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8);
        this.startedMs = System.currentTimeMillis();
        writeRaw(
                "{\"type\":\"start\",\"ms\":"
                        + startedMs
                        + ",\"tick\":0,\"file\":\""
                        + jsonEscape(file.getFileName().toString())
                        + "\"}");
    }

    public static boolean active() {
        return active != null;
    }

    public static String command(String action) {
        String cmd = action == null ? "toggle" : action.toLowerCase(Locale.ROOT);
        return switch (cmd) {
            case "toggle" -> active() ? stop("manual") : start();
            case "start" -> active() ? status() : start();
            case "stop" -> stop("manual");
            case "status" -> status();
            case "mark" -> mark();
            default -> "Usage: /selene wolf capture [start|stop|status|mark]";
        };
    }

    static String start() {
        if (active != null) return status();
        try {
            Path dir = FabricLoader.getInstance().getGameDir().resolve("logs/lus");
            Path file =
                    dir.resolve("wolf-capture-" + LocalDateTime.now().format(FILE_TS) + ".jsonl");
            active = new WolfSlayerCapture(file);
            return "Wolf capture started -> " + file + " (/selene wolf capture stop to finish)";
        } catch (IOException e) {
            LoggerFactory.getLogger("lus-wolf").warn("Cannot start wolf capture", e);
            return "Cannot start wolf capture: " + e.getMessage();
        }
    }

    static WolfSlayerCapture startAt(Path file) throws IOException {
        WolfSlayerCapture cap = new WolfSlayerCapture(file);
        active = cap;
        return cap;
    }

    public static String stop(String reason) {
        WolfSlayerCapture cap = active;
        if (cap == null) return "Wolf capture is off.";
        active = null;
        return cap.finish(reason);
    }

    private static String status() {
        WolfSlayerCapture cap = active;
        if (cap == null) return "Wolf capture is off.";
        return "Recording tick="
                + cap.tick
                + " events="
                + cap.events
                + " size="
                + (cap.bytes / 1024)
                + " KiB -> "
                + cap.file;
    }

    private static String mark() {
        WolfSlayerCapture cap = active;
        if (cap == null) return "Wolf capture is off.";
        cap.writeEvent("mark", "\"note\":\"manual\"");
        return "Marked tick " + cap.tick;
    }

    public static void onParticle(
            String type,
            double x,
            double y,
            double z,
            int count,
            float dx,
            float dy,
            float dz,
            float maxSpeed,
            ParticleOptions options) {
        WolfSlayerCapture cap = active;
        if (cap == null || !cap.nearby(x, y, z)) return;
        if (cap.particlesThisTick >= MAX_PARTICLES_PER_TICK) {
            cap.droppedParticlesThisTick++;
            return;
        }
        cap.particlesThisTick++;
        StringBuilder extra = new StringBuilder(128);
        extra.append("\"particle\":\"")
                .append(jsonEscape(type))
                .append("\",\"x\":")
                .append(r(x))
                .append(",\"y\":")
                .append(r(y))
                .append(",\"z\":")
                .append(r(z))
                .append(",\"count\":")
                .append(count)
                .append(",\"dx\":")
                .append(r(dx))
                .append(",\"dy\":")
                .append(r(dy))
                .append(",\"dz\":")
                .append(r(dz))
                .append(",\"speed\":")
                .append(r(maxSpeed));
        if (options instanceof DustParticleOptions dust) {
            var rgb = dust.getColor();
            extra.append(",\"rgb\":[")
                    .append(r(rgb.x))
                    .append(',')
                    .append(r(rgb.y))
                    .append(',')
                    .append(r(rgb.z))
                    .append(']');
        } else if (options instanceof BlockParticleOption block) {
            extra.append(",\"block\":\"")
                    .append(jsonEscape(block.getState().toString()))
                    .append('"');
        }
        cap.writeEvent("particle", extra.toString());
    }

    public static void onSound(ClientboundSoundPacket packet) {
        WolfSlayerCapture cap = active;
        if (cap == null || packet == null) return;
        double x = packet.getX(), y = packet.getY(), z = packet.getZ();
        if (!cap.nearby(x, y, z)) return;
        String soundId = packet.getSound().getRegisteredName();
        cap.writeEvent(
                "sound",
                "\"sound\":\""
                        + jsonEscape(soundId)
                        + "\",\"x\":"
                        + r(x)
                        + ",\"y\":"
                        + r(y)
                        + ",\"z\":"
                        + r(z)
                        + ",\"vol\":"
                        + r(packet.getVolume())
                        + ",\"pitch\":"
                        + r(packet.getPitch()));
    }

    public static void onAddEntity(ClientboundAddEntityPacket packet) {
        WolfSlayerCapture cap = active;
        if (cap == null || packet == null) return;
        double x = packet.getX(), y = packet.getY(), z = packet.getZ();
        if (!cap.nearby(x, y, z)) return;
        String typeId = String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(packet.getType()));
        Vec3 movement = packet.getMovement();
        cap.writeEvent(
                "spawn",
                "\"id\":"
                        + packet.getId()
                        + ",\"entity\":\""
                        + jsonEscape(typeId)
                        + "\",\"x\":"
                        + r(x)
                        + ",\"y\":"
                        + r(y)
                        + ",\"z\":"
                        + r(z)
                        + ",\"vx\":"
                        + r(movement.x)
                        + ",\"vy\":"
                        + r(movement.y)
                        + ",\"vz\":"
                        + r(movement.z));
    }

    public static void onEntityTeleport(
            int entityId, double newX, double newY, double newZ, String source) {
        WolfSlayerCapture cap = active;
        if (cap == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) return;
        Entity entity = mc.level.getEntity(entityId);
        if (entity == null) return;
        double oldX = entity.getX(), oldY = entity.getY(), oldZ = entity.getZ();
        double dist = Math.sqrt(sq(newX - oldX) + sq(newY - oldY) + sq(newZ - oldZ));
        boolean isWolf = entity instanceof Wolf;
        if (!isWolf && (dist < TP_OTHER_THRESHOLD || !cap.nearby(newX, newY, newZ))) return;
        if (isWolf && !cap.nearby(oldX, oldY, oldZ) && !cap.nearby(newX, newY, newZ)) return;
        String typeId = String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()));
        cap.writeEvent(
                "entity_tp",
                "\"id\":"
                        + entityId
                        + ",\"entity\":\""
                        + jsonEscape(typeId)
                        + "\",\"source\":\""
                        + jsonEscape(source)
                        + "\",\"inv\":"
                        + entity.isInvisible()
                        + ",\"from\":["
                        + r(oldX)
                        + ","
                        + r(oldY)
                        + ","
                        + r(oldZ)
                        + "]"
                        + ",\"to\":["
                        + r(newX)
                        + ","
                        + r(newY)
                        + ","
                        + r(newZ)
                        + "]"
                        + ",\"dist\":"
                        + r(dist));
    }

    public static void onTitle(String kind, Component text) {
        WolfSlayerCapture cap = active;
        if (cap == null || text == null) return;
        String clean = SkyblockContext.stripFormatting(text.getString());
        if (clean.isEmpty()) return;
        cap.writeEvent(
                "title",
                "\"kind\":\"" + jsonEscape(kind) + "\",\"text\":\"" + jsonEscape(clean) + "\"");
    }

    public static void tick() {
        WolfSlayerCapture cap = active;
        if (cap == null) return;
        var mc = Minecraft.getInstance();
        if (mc == null || mc.level == null || mc.player == null) {
            stop("left_world");
            return;
        }
        if (cap.droppedParticlesThisTick > 0) {
            cap.writeEvent("particle_drop", "\"dropped\":" + cap.droppedParticlesThisTick);
            cap.droppedParticlesThisTick = 0;
        }
        cap.particlesThisTick = 0;
        cap.tick++;

        ClientLevel level = mc.level;
        Vec3 pPos = mc.player.position();
        if (cap.lastPlayerPos == null
                || pPos.distanceToSqr(cap.lastPlayerPos) >= 0.25
                || cap.tick % 5 == 0) {
            cap.lastPlayerPos = pPos;
            cap.writeEvent(
                    "player",
                    "\"x\":"
                            + r(pPos.x)
                            + ",\"y\":"
                            + r(pPos.y)
                            + ",\"z\":"
                            + r(pPos.z)
                            + ",\"yaw\":"
                            + r(mc.player.getYRot())
                            + ",\"pitch\":"
                            + r(mc.player.getXRot()));
        }

        // Track wolves around the player (coat, invisibility, HP, jumps).
        AABB wolfBox = mc.player.getBoundingBox().inflate(WOLF_SCAN_RANGE);
        Set<Integer> seenWolves = new HashSet<>();
        for (Wolf wolf : level.getEntitiesOfClass(Wolf.class, wolfBox)) {
            int id = wolf.getId();
            seenWolves.add(id);
            String variant = variantOf(level, wolf);
            WolfSnap now =
                    new WolfSnap(
                            wolf.getX(),
                            wolf.getY(),
                            wolf.getZ(),
                            wolf.getHealth(),
                            wolf.isInvisible(),
                            variant);
            WolfSnap prev = cap.wolves.put(id, now);
            if (prev == null) {
                cap.writeEvent(
                        "wolf_state",
                        "\"id\":"
                                + id
                                + ",\"variant\":\""
                                + jsonEscape(variant)
                                + "\",\"inv\":"
                                + now.invisible
                                + ",\"hp\":"
                                + r(now.hp)
                                + ",\"x\":"
                                + r(now.x)
                                + ",\"y\":"
                                + r(now.y)
                                + ",\"z\":"
                                + r(now.z)
                                + ",\"new\":true");
                continue;
            }
            double dist = Math.sqrt(sq(now.x - prev.x) + sq(now.y - prev.y) + sq(now.z - prev.z));
            if (shouldRecordJump(dist)) {
                cap.writeEvent(
                        "boss_jump",
                        "\"id\":"
                                + id
                                + ",\"variant\":\""
                                + jsonEscape(variant)
                                + "\",\"inv\":"
                                + now.invisible
                                + ",\"hp\":"
                                + r(now.hp)
                                + ",\"from\":["
                                + r(prev.x)
                                + ","
                                + r(prev.y)
                                + ","
                                + r(prev.z)
                                + "]"
                                + ",\"to\":["
                                + r(now.x)
                                + ","
                                + r(now.y)
                                + ","
                                + r(now.z)
                                + "]"
                                + ",\"dist\":"
                                + r(dist)
                                + ",\"player\":["
                                + r(pPos.x)
                                + ","
                                + r(pPos.y)
                                + ","
                                + r(pPos.z)
                                + "]");
            } else if (dist >= 0.5
                    || prev.invisible != now.invisible
                    || Math.abs(now.hp - prev.hp) >= 1.0
                    || !Objects.equals(prev.variant, now.variant)) {
                cap.writeEvent(
                        "wolf_state",
                        "\"id\":"
                                + id
                                + ",\"variant\":\""
                                + jsonEscape(variant)
                                + "\",\"inv\":"
                                + now.invisible
                                + ",\"hp\":"
                                + r(now.hp)
                                + ",\"x\":"
                                + r(now.x)
                                + ",\"y\":"
                                + r(now.y)
                                + ",\"z\":"
                                + r(now.z));
            }
        }
        cap.wolves
                .keySet()
                .removeIf(id -> {
                    if (!seenWolves.contains(id)) {
                        cap.writeEvent("wolf_gone", "\"id\":" + id);
                        return true;
                    }
                    return false;
                });

        // Track armor stand / text display label changes (phase, Vulnerable, telegraph text).
        AABB labelBox = mc.player.getBoundingBox().inflate(LABEL_SCAN_RANGE);
        Set<Integer> seenLabels = new HashSet<>();
        for (Entity entity :
                level.getEntities(
                        mc.player,
                        labelBox,
                        e -> e instanceof ArmorStand || e instanceof Display.TextDisplay)) {
            String text = WolfSlayerHelper.labelText(entity);
            if (text == null || text.isEmpty()) continue;
            int id = entity.getId();
            seenLabels.add(id);
            String prev = cap.labels.put(id, text);
            if (!text.equals(prev)) {
                cap.writeEvent(
                        "label",
                        "\"id\":"
                                + id
                                + ",\"text\":\""
                                + jsonEscape(text)
                                + "\",\"x\":"
                                + r(entity.getX())
                                + ",\"y\":"
                                + r(entity.getY())
                                + ",\"z\":"
                                + r(entity.getZ()));
            }
        }
        cap.labels.keySet().removeIf(id -> !seenLabels.contains(id));

        // Track special telegraph entities (Display, AreaEffectCloud, EvokerFangs, Marker).
        Set<Integer> seenSpecial = new HashSet<>();
        for (Entity entity :
                level.getEntities(mc.player, labelBox, WolfSlayerCapture::isSpecialEntity)) {
            int id = entity.getId();
            seenSpecial.add(id);
            Vec3 pos = entity.position();
            Vec3 prev = cap.specialEntities.put(id, pos);
            if (prev == null || pos.distanceToSqr(prev) >= 1.0) {
                String typeId =
                        String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()));
                cap.writeEvent(
                        "special",
                        "\"id\":"
                                + id
                                + ",\"entity\":\""
                                + jsonEscape(typeId)
                                + "\",\"x\":"
                                + r(pos.x)
                                + ",\"y\":"
                                + r(pos.y)
                                + ",\"z\":"
                                + r(pos.z)
                                + ",\"new\":"
                                + (prev == null));
            }
        }
        cap.specialEntities.keySet().removeIf(id -> !seenSpecial.contains(id));

        if (cap.tick % 40 == 0) {
            cap.flush();
        }
        if (cap.tick >= MAX_TICKS) {
            mc.player.sendSystemMessage(Component.literal("[Selene] " + stop("max_duration")));
        } else if (cap.bytes >= MAX_BYTES) {
            mc.player.sendSystemMessage(Component.literal("[Selene] " + stop("max_size")));
        }
    }

    private static boolean isSpecialEntity(Entity e) {
        return e instanceof Display.BlockDisplay
                || e instanceof Display.ItemDisplay
                || e instanceof AreaEffectCloud
                || e instanceof EvokerFangs
                || e instanceof Marker;
    }

    private boolean nearby(double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null && mc.player.distanceToSqr(x, y, z) <= RANGE_SQ) {
            return true;
        }
        for (Wolf boss : WolfSlayerHelper.markedBosses()) {
            if (boss.distanceToSqr(x, y, z) <= RANGE_SQ) return true;
        }
        return false;
    }

    private static String variantOf(ClientLevel level, Wolf wolf) {
        try {
            Holder<WolfVariant> holder = ((WolfVariantAccessor) wolf).lus$getVariant();
            if (holder == null || level == null) return "";
            Identifier key =
                    level.registryAccess()
                            .lookupOrThrow(Registries.WOLF_VARIANT)
                            .getKey(holder.value());
            return key == null ? "" : key.toString();
        } catch (Exception e) {
            return "";
        }
    }

    void writeEvent(String type, String body) {
        long ms = System.currentTimeMillis() - startedMs;
        String line =
                body == null || body.isEmpty()
                        ? "{\"type\":\""
                                + jsonEscape(type)
                                + "\",\"ms\":"
                                + ms
                                + ",\"tick\":"
                                + tick
                                + "}"
                        : "{\"type\":\""
                                + jsonEscape(type)
                                + "\",\"ms\":"
                                + ms
                                + ",\"tick\":"
                                + tick
                                + ","
                                + body
                                + "}";
        writeRaw(line);
    }

    private synchronized void writeRaw(String line) {
        try {
            writer.write(line);
            writer.newLine();
            events++;
            bytes += line.getBytes(StandardCharsets.UTF_8).length + 1L;
        } catch (IOException e) {
            LoggerFactory.getLogger("lus-wolf").warn("Failed writing wolf capture line", e);
        }
    }

    private synchronized void flush() {
        try {
            writer.flush();
        } catch (IOException e) {
            LoggerFactory.getLogger("lus-wolf").warn("Failed flushing wolf capture", e);
        }
    }

    synchronized String finish(String reason) {
        try {
            writeEvent("stop", "\"reason\":\"" + jsonEscape(reason) + "\",\"events\":" + events);
            writer.flush();
            writer.close();
        } catch (IOException e) {
            LoggerFactory.getLogger("lus-wolf").warn("Failed closing wolf capture", e);
        }
        return "Wolf capture stopped ("
                + reason
                + "): ticks="
                + tick
                + " events="
                + events
                + " size="
                + (bytes / 1024)
                + " KiB -> "
                + file;
    }

    static boolean shouldRecordJump(double dist) {
        return dist >= JUMP_THRESHOLD;
    }

    static String jsonEscape(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) sb.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        return sb.toString();
    }

    private static String r(double v) {
        if (!Double.isFinite(v)) return "0";
        return String.format(Locale.ROOT, "%.2f", v);
    }

    private static double sq(double d) {
        return d * d;
    }
}
