package dev.sanctuaryorbs.core;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Optional calls into the installed providers, preserving their own rarity styles and settings. */
public final class RarityBackgroundBridge {
    private static final Logger LOGGER = LoggerFactory.getLogger("sanctuary_orbs");
    private static Provider devonian, noamm;
    private static boolean initialized;
    private static long frameEpoch;

    private RarityBackgroundBridge() {}

    public static void beginFrame() {
        frameEpoch++;
    }

    /** Coordinates must be absolute GUI coordinates: Noamm deduplicates slots by x/y each frame. */
    public static void draw(
            GuiGraphicsExtractor graphics, ItemStack item, int x, int y, boolean hotbar) {
        if (item.isEmpty()) return;
        initialize();
        if (devonian == null && noamm == null) return;
        drawPreferred(devonian, noamm, graphics, item, x, y, hotbar);
    }

    public static void drawPreferred(
            Provider first,
            Provider second,
            GuiGraphicsExtractor graphics,
            ItemStack item,
            int x,
            int y,
            boolean hotbar) {
        if (first != null && first.drawIfEnabled(graphics, item, x, y, hotbar)) return;
        if (second != null) second.drawIfEnabled(graphics, item, x, y, hotbar);
    }

    private static void initialize() {
        if (initialized) return;
        initialized = true;
        if (FabricLoader.getInstance().isModLoaded("devonian")) {
            try {
                devonian = devonian();
            } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                warn("Devonian", e);
            }
        }
        if (FabricLoader.getInstance().isModLoaded("noammaddons")) {
            try {
                noamm = noamm();
            } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                warn("NoammAddons", e);
            }
        }
    }

    private static Provider devonian() throws ReflectiveOperationException {
        Class<?> type =
                Class.forName(
                        "com.github.synnerz.devonian.features.misc.inventory.ItemRarityBackground");
        Object instance = type.getField("INSTANCE").get(null);
        MethodHandle enabled =
                MethodHandles.publicLookup()
                        .unreflect(type.getMethod("isEnabled"))
                        .bindTo(instance);
        Field setting = type.getDeclaredField("SETTING_RENDER_HOTBAR");
        if (!setting.trySetAccessible())
            throw new IllegalAccessException("Devonian hotbar setting");
        MethodHandle hotbar = settingGetter(setting.get(null));
        Method render =
                type.getDeclaredMethod(
                        "render",
                        int.class,
                        int.class,
                        ItemStack.class,
                        GuiGraphicsExtractor.class);
        if (!render.trySetAccessible())
            throw new IllegalAccessException("Devonian rarity renderer");
        MethodHandle draw = MethodHandles.lookup().unreflect(render).bindTo(instance);
        return new Provider("Devonian") {
            public boolean enabled(boolean onHotbar) throws Throwable {
                return (boolean) enabled.invoke()
                        && (!onHotbar || (boolean) (Boolean) hotbar.invoke());
            }

            public void render(GuiGraphicsExtractor g, ItemStack item, int x, int y)
                    throws Throwable {
                draw.invoke(x, y, item, g);
            }
        };
    }

    private static Provider noamm() throws ReflectiveOperationException {
        Class<?> type = null;
        for (String name :
                new String[] {
                    "com.github.noamm9.features.impl.general.ItemRarityFeature",
                    "com.github.noamm9.features.impl.general.FEAT_ItemRarity"
                }) {
            try {
                type = Class.forName(name);
                break;
            } catch (ClassNotFoundException ignored) {
            }
        }
        if (type == null)
            throw new ClassNotFoundException(
                    "com.github.noamm9.features.impl.general.ItemRarityFeature");
        Object instance = type.getField("INSTANCE").get(null);
        MethodHandle enabled =
                MethodHandles.publicLookup()
                        .unreflectGetter(type.getField("enabled"))
                        .bindTo(instance);
        Object setting = type.getMethod("getDrawOnHotbar").invoke(null);
        MethodHandle hotbar = settingGetter(setting);
        MethodHandle draw =
                MethodHandles.publicLookup()
                        .unreflect(
                                type.getMethod(
                                        "onSlotDraw",
                                        GuiGraphicsExtractor.class,
                                        ItemStack.class,
                                        int.class,
                                        int.class));
        return new Provider("NoammAddons") {
            public boolean enabled(boolean onHotbar) throws Throwable {
                return (boolean) enabled.invoke()
                        && (!onHotbar || (boolean) (Boolean) hotbar.invoke());
            }

            public void render(GuiGraphicsExtractor g, ItemStack item, int x, int y)
                    throws Throwable {
                draw.invoke(g, item, x, y);
            }
        };
    }

    private static MethodHandle settingGetter(Object setting) throws ReflectiveOperationException {
        try {
            return MethodHandles.publicLookup()
                    .unreflect(setting.getClass().getMethod("getValue"))
                    .bindTo(setting);
        } catch (NoSuchMethodException e) {
            return MethodHandles.publicLookup()
                    .unreflect(setting.getClass().getMethod("get"))
                    .bindTo(setting);
        }
    }

    private static void warn(String provider, Throwable failure) {
        LOGGER.warn(
                "{} rarity background bridge unavailable; normal item rendering remains active: {}",
                provider,
                failure.toString());
    }

    public abstract static class Provider {
        private final String name;
        private boolean failed;
        private long checkedEpoch;
        private boolean cachedNormal, cachedHotbar;

        public Provider(String name) {
            this.name = name;
        }

        public abstract boolean enabled(boolean hotbar) throws Throwable;

        public abstract void render(GuiGraphicsExtractor graphics, ItemStack item, int x, int y)
                throws Throwable;

        final boolean drawIfEnabled(
                GuiGraphicsExtractor graphics, ItemStack item, int x, int y, boolean hotbar) {
            if (failed) return false;
            try {
                boolean active;
                long epoch = frameEpoch;
                if (epoch > 0) {
                    if (checkedEpoch != epoch) {
                        cachedNormal = enabled(false);
                        cachedHotbar = enabled(true);
                        checkedEpoch = epoch;
                    }
                    active = hotbar ? cachedHotbar : cachedNormal;
                } else {
                    active = enabled(hotbar);
                }
                if (!active) return false;
                render(graphics, item, x, y);
                return true;
            } catch (Throwable error) {
                if (error instanceof VirtualMachineError fatal) throw fatal;
                if (error instanceof ThreadDeath fatal) throw fatal;
                failed = true;
                warn(name, error);
                return false;
            }
        }
    }
}
