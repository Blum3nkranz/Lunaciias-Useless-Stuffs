// Adapted from SkyDiao AutoFish / LotusAtollHelper
// and E2AMappingListener, Copyright (c) 2026 Super_Shadiao, MIT.
package dev.sanctuaryorbs.fishing;

import java.util.*;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.Vec3;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import com.mojang.blaze3d.platform.InputConstants;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.adventure.AdventureFeatures;
import dev.sanctuaryorbs.core.AdventureLocation;
import dev.sanctuaryorbs.ui.UiText;

public final class AutoFishing {
    private static final FishingCycle cycle = new FishingCycle();
    private static final Map<LivingEntity, ArmorStand> names = new IdentityHashMap<>();
    private static final double[] LIQUID_OFFSETS = {0, -.3};
    private static final Random random = new Random();
    private static final Pattern TIMER = Pattern.compile("\\d+:\\d+"),
            MYTH_BAR = Pattern.compile("\\[\\|+\\]");
    private static final Set<KeyMapping> pressed = new HashSet<>();

    private record Action(long time, Runnable run) {}

    private static final List<Action> optionalActions = new ArrayList<>();
    private static boolean active, operating, paused = true, left, packetReady;
    private static String rodKey = "";
    private static ItemStack cachedRodStack;
    private static CustomData cachedRodData;
    private static Component cachedRodName;
    private static boolean cachedRodValid;
    private static String cachedRodKey = "";
    private static int slot = -1,
            ticks,
            groundTicks,
            groundFailures,
            carrierTicks,
            catches,
            recast = 350,
            mythCount,
            mythInterval = 10;
    private static UUID trackedHook, hotspot, mythHook;
    private static Vec3 hotspotPosition;
    private static long mythTitleUntil, mythNext, mythStarted, lastUse;

    public static void reset() {
        release();
        cycle.reset();
        names.clear();
        optionalActions.clear();
        active = operating = false;
        paused = true;
        rodKey = "";
        cachedRodStack = null;
        cachedRodData = null;
        cachedRodName = null;
        cachedRodValid = false;
        cachedRodKey = "";
        slot = -1;
        ticks = groundTicks = groundFailures = carrierTicks = catches = 0;
        trackedHook = hotspot = mythHook = null;
        hotspotPosition = null;
        packetReady = false;
        mythTitleUntil = mythNext = lastUse = 0;
    }

    public static void pause() {
        var h = ownHook();
        cycle.pause(h == null ? null : h.getUUID());
        release();
        optionalActions.clear();
        paused = true;
        mythHook = null;
        mythTitleUntil = 0;
        packetReady = false;
    }

    private static void release() {
        for (var key : List.copyOf(pressed)) release(key);
    }

    private static void release(KeyMapping key) {
        var mc = Minecraft.getInstance();
        if (mc != null && mc.getWindow() != null) {
            var bound = KeyMappingHelper.getBoundKeyOf(key);
            boolean physical =
                    bound.getType() == InputConstants.Type.KEYBOARD
                                    && bound.getValue() >= 0
                                    && InputConstants.isKeyDown(bound.getValue())
                            || bound.getType() == InputConstants.Type.MOUSE
                                    && bound.getValue() >= 1
                                    && bound.getValue() <= 31
                                    && (org.lwjgl.sdl.SDLMouse.SDL_GetMouseState(null, null)
                                                    & (1 << (bound.getValue() - 1)))
                                            != 0;
            key.setDown(physical);
        }
        pressed.remove(key);
    }

    private static void press(KeyMapping key) {
        key.setDown(true);
        pressed.add(key);
    }

    private static void ensureRodMeta(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            cachedRodStack = null;
            cachedRodData = null;
            cachedRodName = null;
            cachedRodValid = false;
            cachedRodKey = "";
            return;
        }
        var cd = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        var customName = stack.get(DataComponents.CUSTOM_NAME);
        if (stack == cachedRodStack && cd == cachedRodData && customName == cachedRodName) return;
        cachedRodStack = stack;
        cachedRodData = cd;
        cachedRodName = customName;
        var described = FishingHotbar.describe(stack);
        cachedRodKey = described == null ? "" : described.key();
        String id = AdventureFeatures.itemId(stack);
        cachedRodValid =
                stack.is(Items.FISHING_ROD)
                        && !id.equals("SOUL_WHIP")
                        && !id.equals("FLAMING_FLAY")
                        && !stack.getHoverName().getString().contains("Carnival");
    }

    private static boolean rod() {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return false;
        ensureRodMeta(mc.player.getMainHandItem());
        return cachedRodValid;
    }

    private static FishingHook ownHook() {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return null;
        var h = mc.player.fishing;
        return h != null
                        && !h.isRemoved()
                        && h.level() == mc.level
                        && h.getPlayerOwner() == mc.player
                ? h
                : null;
    }

    private static long now() {
        return System.nanoTime() / 1_000_000;
    }

    private static boolean canOperate() {
        return contextReady() && rod();
    }

    private static String currentRodKey(ItemStack stack) {
        ensureRodMeta(stack);
        return cachedRodKey;
    }

    public static boolean allowsScreen(net.minecraft.client.gui.screens.Screen screen) {
        return allowsScreen(
                OrbHudClient.config != null && OrbHudClient.config.fishing.allowBackground,
                screen == null,
                screen instanceof net.minecraft.client.gui.screens.ChatScreen);
    }

    static boolean allowsScreen(boolean allowBackground, boolean noScreen, boolean chatScreen) {
        return noScreen || (allowBackground && chatScreen);
    }

    static boolean focusAllowed(boolean allowBackground, boolean windowActive) {
        return allowBackground || windowActive;
    }

    private static boolean contextReady() {
        var mc = Minecraft.getInstance();
        var c = OrbHudClient.config.fishing;
        return active
                && c.autoFish
                && focusAllowed(c.allowBackground, mc.isWindowActive())
                && allowsScreen(mc.gui.screen())
                && mc.gui.overlay() == null
                && mc.player != null
                && mc.player.isAlive()
                && !mc.player.isSpectator()
                && !AdventureLocation.is("kuudra");
    }

    public static void tick() {
        var mc = Minecraft.getInstance();
        var c = OrbHudClient.config.fishing;
        if (!c.enabled
                || !c.autoFish
                || mc.level == null
                || mc.player == null
                || !OrbHudClient.onSkyblock()) {
            if (active) reset();
            return;
        }
        active = true;
        ticks++;
        if (cycle.runningPlan()) {
            tickPlan(c.afterReel);
            return;
        }
        if (ticks % 5 == 0) observe();
        if (!canOperate()) {
            pause();
            operating = false;
            return;
        }
        var h = ownHook();
        UUID id = h == null ? null : h.getUUID();
        long time = now();
        int currentSlot = mc.player.getInventory().getSelectedSlot();
        String nextRodKey = currentRodKey(mc.player.getMainHandItem());
        if (slot != -1 && (slot != currentSlot || !Objects.equals(rodKey, nextRodKey))) {
            pause();
            rodKey = nextRodKey;
            slot = currentSlot;
            return;
        }
        slot = currentSlot;
        rodKey = nextRodKey;
        // Pause invalidates the existing cast; a new manual cast arms the scheduler again.
        paused = false;
        operating = true;
        if (!Objects.equals(trackedHook, id)) {
            if (h != null && cycle.phase() == FishingCycle.Phase.STOPPED) groundFailures = 0;
            trackedHook = id;
            groundTicks = carrierTicks = 0;
            packetReady = false;
        }
        if (mythical(h, time)) return;
        var action = cycle.tick(id, time, recast + c.recastDelayMs);
        if (action == FishingCycle.Action.REEL) {
            if (c.afterReel.enabled && cycle.catchReel()) {
                release();
                optionalActions.clear();
                if (!use(time) || !cycle.arm(c.afterReel, new FishingHotbar())) {
                    emergency(id, "fishing.plan.cancelled");
                }
                return;
            }
            use(time);
            recast = 200 + random.nextInt(280);
            scheduleOptional(time);
        } else if (action == FishingCycle.Action.CAST) use(time);
        else if (action == FishingCycle.Action.TIMEOUT) {
            release();
            optionalActions.clear();
            AdventureFeatures.message("fishing.timeout");
        }
        if (!optionalActions.isEmpty()) {
            List<Action> due = null;
            var it = optionalActions.iterator();
            while (it.hasNext()) {
                var a = it.next();
                if (a.time <= time) {
                    if (due == null) due = new ArrayList<>(4);
                    due.add(a);
                    it.remove();
                }
            }
            if (due != null) {
                for (var a : due)
                    if (time - a.time < 500 && canOperate()) a.run.run();
                    else release();
            }
        }
        if (c.lotusKeepJump
                && AdventureLocation.is("lotus_atoll")
                && cycle.phase() != FishingCycle.Phase.STOPPED) press(mc.options.keyJump);
        else if (optionalActions.isEmpty() && !pressed.isEmpty()) release();
        if (h == null || !cycle.acceptsSignals(id)) return;
        var liveSignals = new HashSet<UUID>();
        for (var e : mc.level.getEntitiesOfClass(ArmorStand.class, h.getBoundingBox().inflate(2))) {
            if (!e.getName().getString().contains("!!!")) continue;
            liveSignals.add(e.getUUID());
            if (!FishingSignals.ownBite(h.distanceTo(e), otherHookDistance(h, e))) continue;
            if (cycle.signal(
                    e.getUUID(), id, time, c.reelDelayMs, sampleReelRandomDelay(c))) {
                groundTicks = groundFailures = 0;
            }
        }
        // Keep signal IDs through reel/recast; discard only after the corresponding entity
        // disappears.
        if (ticks % 20 == 0 && cycle.hasSignals()) {
            var present = new HashSet<UUID>();
            for (var e : mc.level.entitiesForRendering())
                if (e instanceof ArmorStand) present.add(e.getUUID());
            cycle.retainSignals(present);
        }
        var hooked = h.getHookedIn();
        boolean sea =
                hooked instanceof LivingEntity living
                        && (living.getMaxHealth() >= 500_000_000
                                || names.containsKey(living)
                                        && names.get(living).getName().getString().contains("❤"));
        if (hooked instanceof ArmorStand stand) {
            var mapped =
                    names.entrySet().stream()
                            .filter(e -> e.getValue() == stand)
                            .map(Map.Entry::getKey)
                            .findFirst()
                            .orElse(null);
            sea |= mapped != null && stand.getName().getString().contains("❤");
        }
        if (sea)
            cycle.signal(
                    hooked.getUUID(),
                    id,
                    time,
                    c.reelDelayMs,
                    sampleReelRandomDelay(c));
        if (h.onGround()) {
            if (++groundTicks > 60) {
                groundTicks = 0;
                if (++groundFailures > 3) {
                    emergency(id, "fishing.ground_stop");
                    return;
                }
                cycle.groundRecovery(id, time, c.reelDelayMs);
            }
        } else groundTicks = 0;
        // Stop on an unresolved carrier outside liquid. Do not clone/tick a fake world entity.
        if (hooked instanceof ArmorStand && !sea && !liquid(h)) {
            if (++carrierTicks > 60) {
                emergency(id, "fishing.carrier_stop");
                return;
            }
        } else carrierTicks = 0;
    }

    private static double otherHookDistance(FishingHook own, Entity signal) {
        var mc = Minecraft.getInstance();
        double nearest = Double.POSITIVE_INFINITY;
        for (var e :
                mc.level.getEntitiesOfClass(FishingHook.class, signal.getBoundingBox().inflate(2)))
            if (e != own) nearest = Math.min(nearest, e.distanceTo(signal));
        return nearest;
    }

    private static boolean liquid(FishingHook hook) {
        var mc = Minecraft.getInstance();
        for (double dy : LIQUID_OFFSETS) {
            var f = mc.level.getFluidState(BlockPos.containing(hook.position().add(0, dy, 0)));
            if (f.is(FluidTags.WATER) || f.is(FluidTags.LAVA)) return true;
        }
        return false;
    }

    private static void emergency(UUID hook, String key) {
        cycle.stop(hook);
        release();
        optionalActions.clear();
        AdventureFeatures.message(key);
    }

    /** Only a prepared sequence may temporarily hold a non-rod item. */
    private static void tickPlan(ReelPlan plan) {
        if (!plan.enabled || !contextReady()) {
            pause();
            operating = false;
            return;
        }
        var hook = ownHook();
        UUID id = hook == null ? null : hook.getUUID();
        long time = now();
        var action = cycle.tick(id, time, 0);
        if (action == FishingCycle.Action.CANCELLED) {
            emergency(id, "fishing.plan.cancelled");
        } else if (action == FishingCycle.Action.TIMEOUT) {
            emergency(id, "fishing.timeout");
        } else if (action == FishingCycle.Action.CAST) {
            if (!use(time, true)) emergency(id, "fishing.plan.cancelled");
        } else if (!cycle.runningPlan()
                && cycle.phase() == FishingCycle.Phase.OBSERVING
                && !cycle.requiresFreshCast()
                && rod()) {
            // The original rod may have gained durability/lore updates during the catch.
            rodKey = currentRodKey(Minecraft.getInstance().player.getMainHandItem());
            scheduleOptional(time);
        }
    }

    /** Called for physical inputs before vanilla handles them. Never consume the player's click. */
    public static void manualInput(java.util.function.Predicate<KeyMapping> matches) {
        if (!active
                || !OrbHudClient.config.fishing.afterReel.enabled
                || !(cycle.runningPlan() || cycle.phase() == FishingCycle.Phase.REEL_PENDING))
            return;
        if (Minecraft.getInstance().gui.screen()
                instanceof net.minecraft.client.gui.screens.ChatScreen) return;
        var keys = Minecraft.getInstance().options;
        if (matches.test(keys.keyUse)
                || matches.test(keys.keyAttack)
                || matches.test(keys.keySwapOffhand)
                || matches.test(keys.keyDrop)
                || matches.test(keys.keyPickItem)
                || Arrays.stream(keys.keyHotbarSlots).anyMatch(matches)) pause();
    }

    private static boolean use(long time) {
        return use(time, false);
    }

    private static int sampleReelRandomDelay(
            dev.sanctuaryorbs.adventure.AdventureConfig.Fishing c) {
        int max = Math.clamp(c.reelRandomDelayMs, 0, 1000);
        return max <= 0 ? 0 : random.nextInt(max + 1);
    }

    private static boolean use(long time, boolean ignoreDebounce) {
        var mc = Minecraft.getInstance();
        if (!canOperate() || mc.gameMode == null || (!ignoreDebounce && time - lastUse < 50))
            return false;
        lastUse = time;
        return FishingHotbar.useMainHand(mc).consumesAction();
    }

    public static void moved(ClientboundMoveEntityPacket packet) {
        var mc = Minecraft.getInstance();
        if (!operating || !canOperate() || AdventureLocation.skyblock() || mc.level == null) return;
        var hook = ownHook();
        if (hook == null || packet.getEntity(mc.level) != hook || !hook.isInLiquid()) return;
        double dy =
                packet.getPositionDelta()
                        .decode(new net.minecraft.network.protocol.game.VecDeltaCodec())
                        .endPosition()
                        .y;
        if (dy > 0) packetReady = true;
        else if (packetReady && dy < -300d / 4096d) {
            packetReady = false;
            cycle.signal(
                    UUID.randomUUID(),
                    hook.getUUID(),
                    now(),
                    OrbHudClient.config.fishing.reelDelayMs,
                    sampleReelRandomDelay(OrbHudClient.config.fishing));
            groundTicks = groundFailures = 0;
        }
    }

    public static void title(Component title) {
        if (!operating || !canOperate()) return;
        String s = AdventureFeatures.clean(title.getString()).toLowerCase(Locale.ROOT);
        if (s.contains("mythical fish") || s.contains("神话鱼")) mythTitleUntil = now() + 2000;
    }

    public static void serverPosition() {
        if (operating) {
            pause();
            AdventureFeatures.message("fishing.position_pause");
        }
    }

    private static boolean mythical(FishingHook h, long time) {
        var mc = Minecraft.getInstance();
        if (AdventureLocation.skyblock())
            return false; // This branch is explicitly non-SkyBlock in the reference.
        if (mythHook == null && h != null && time < mythTitleUntil) {
            mythHook = h.getUUID();
            mythTitleUntil = 0;
            mythCount = 0;
            mythNext = mythStarted = time;
        }
        if (mythHook == null) return false;
        if (time - mythStarted > 30000) {
            UUID stopped = mythHook;
            mythHook = null;
            emergency(stopped, "fishing.timeout");
            return true;
        }
        if (h == null || !mythHook.equals(h.getUUID())) {
            mythHook = null;
            cycle.recoverAfterMythical(time);
            return true;
        }
        if (time < mythNext) return true;
        mythNext = time + 100;
        mythCount++;
        var stands = mc.level.getEntitiesOfClass(ArmorStand.class, h.getBoundingBox().inflate(1.1));
        stands.sort(Comparator.comparingDouble(e -> e.distanceTo(h)));
        boolean click = false;
        for (var stand : stands)
            if (MYTH_BAR.matcher(AdventureFeatures.clean(stand.getName().getString())).matches()) {
                for (var part : stand.getName().getSiblings()) {
                    var color = part.getStyle().getColor();
                    String name = color == null ? "" : color.toString();
                    if (name.equals("red")) {
                        if (mythCount != 0 && mythCount % mythInterval == 0) {
                            mythInterval = 7 + random.nextInt(6);
                            mythCount = 0;
                            click = true;
                        } else {
                            click = false;
                            break;
                        }
                    }
                    if (name.equals("green")) click = true;
                }
            }
        if (click) use(time);
        return true;
    }

    private static void scheduleOptional(long time) {
        var mc = Minecraft.getInstance();
        var c = OrbHudClient.config.fishing;
        long start = time + 4000 + random.nextInt(3500) + random.nextInt(500);
        if (random.nextInt(3) == 1) {
            if (c.jump) {
                optionalActions.add(
                        new Action(
                                start + 1000,
                                () -> {
                                    if (c.jump) press(mc.options.keyJump);
                                }));
                optionalActions.add(new Action(start + 1500, () -> release(mc.options.keyJump)));
            }
        } else if (random.nextInt(10) == 5 && c.move) {
            var direction = (left = !left) ? mc.options.keyLeft : mc.options.keyRight;
            optionalActions.add(
                    new Action(
                            start,
                            () -> {
                                if (c.move) press(mc.options.keyShift);
                            }));
            optionalActions.add(
                    new Action(
                            start + 500,
                            () -> {
                                if (c.move) press(direction);
                            }));
            optionalActions.add(new Action(start + 2000, () -> release(direction)));
            optionalActions.add(new Action(start + 3000, () -> release(mc.options.keyShift)));
        }
        if (c.rotate && catches++ % (2 + random.nextInt(2)) == 0) {
            float[] base = new float[2];
            float dp = 1.3453f * random.nextInt(3) * (random.nextBoolean() ? 1 : -1),
                    dy = 1.3453f * random.nextInt(3) * (random.nextBoolean() ? 1 : -1);
            optionalActions.add(
                    new Action(
                            start + 1000,
                            () -> {
                                if (c.rotate) {
                                    base[0] = mc.player.getXRot();
                                    base[1] = mc.player.getYRot();
                                    mc.player.setXRot(Math.clamp(base[0] + dp, -90, 90));
                                    mc.player.setYRot(base[1] + dy);
                                }
                            }));
            optionalActions.add(
                    new Action(
                            start + 3000 + random.nextInt(3000),
                            () -> {
                                if (c.rotate
                                        && Math.abs(mc.player.getXRot() - base[0] - dp) < 15
                                        && Math.abs(
                                                        net.minecraft.util.Mth.wrapDegrees(
                                                                mc.player.getYRot() - base[1] - dy))
                                                < 15) {
                                    mc.player.setXRot(base[0]);
                                    mc.player.setYRot(base[1]);
                                }
                            }));
        }
        if (optionalActions.size() > 24) {
            optionalActions.clear();
            release();
        }
    }

    private static void observe() {
        var mc = Minecraft.getInstance();
        names.entrySet()
                .removeIf(e ->
                        e.getKey().isRemoved()
                                || e.getValue().isRemoved()
                                || e.getKey().level() != mc.level
                                || e.getValue().level() != mc.level
                                || mc.level.getEntity(e.getKey().getId()) != e.getKey()
                                || mc.level.getEntity(e.getValue().getId()) != e.getValue());
        var hook = ownHook();
        if (hook == null) return;
        var stands =
                mc.level.getEntitiesOfClass(ArmorStand.class, hook.getBoundingBox().inflate(8));
        for (var entity :
                mc.level.getEntitiesOfClass(LivingEntity.class, hook.getBoundingBox().inflate(8))) {
            if (entity == mc.player || entity instanceof ArmorStand) continue;
            ArmorStand best = null;
            double distance = 1;
            for (var stand : stands) {
                if (!stand.hasCustomName() || !stand.getName().getString().contains("❤")) continue;
                double d = Math.hypot(entity.getX() - stand.getX(), entity.getZ() - stand.getZ());
                if (d < distance && stand.getY() + 2 >= entity.getY()) {
                    distance = d;
                    best = stand;
                }
            }
            if (best != null) names.put(entity, best);
        }
    }

    public static boolean operating() {
        return operating
                && cycle.phase() != FishingCycle.Phase.STOPPED
                && !cycle.requiresFreshCast();
    }

    public static String status() {
        return UiText.of(
                        paused || cycle.requiresFreshCast()
                                ? "fishing.paused"
                                : "fishing.phase." + cycle.phase().name().toLowerCase(Locale.ROOT))
                .getString();
    }
}
