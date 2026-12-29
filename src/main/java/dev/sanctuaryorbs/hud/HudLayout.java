package dev.sanctuaryorbs.hud;

import java.util.EnumMap;
import java.util.EnumSet;
import dev.sanctuaryorbs.core.OrbConfig;
// #if CHEAT
import dev.sanctuaryorbs.mining.HollowsSummaryHud;
import dev.sanctuaryorbs.mining.MiningAbilityHud;

// #endif

/** One layout result drives rendering, input and editor outlines in GUI coordinates. */
public final class HudLayout {
    private static final HudComponent[] COMPONENTS = HudComponent.values();
    private static final LayoutCache CACHE = new LayoutCache();
    static long builds;

    /** Compare values, not config identity/hash: editor placements can be mutated in place. */
    private static final class LayoutCache {
        HudLayout layout;
        int width, height, flags, textExtra;
        double scale, pad, inventory, hotbar, wolfRadarSide;
        final double[] x = new double[COMPONENTS.length], y = new double[COMPONENTS.length];

        boolean positions(OrbConfig c, boolean store) {
            boolean same = true;
            for (var component : COMPONENTS) {
                var p = c.hudPositions.positions.get(component);
                int i = component.ordinal();
                double px = p == null ? Double.NaN : p.x, py = p == null ? Double.NaN : p.y;
                same &=
                        Double.doubleToLongBits(x[i]) == Double.doubleToLongBits(px)
                                && Double.doubleToLongBits(y[i]) == Double.doubleToLongBits(py);
                if (store) {
                    x[i] = px;
                    y[i] = py;
                }
            }
            return same;
        }
    }

    public record Rect(double x, double y, double width, double height) {
        public double right() {
            return x + width;
        }

        public double bottom() {
            return y + height;
        }

        public boolean contains(double px, double py) {
            return px >= x && px <= right() && py >= y && py <= bottom();
        }

        public boolean intersects(Rect b) {
            return right() >= b.x && b.right() >= x && bottom() >= b.y && b.bottom() >= y;
        }

        public Rect move(double dx, double dy) {
            return new Rect(x + dx, y + dy, width, height);
        }

        public static Rect between(double x1, double y1, double x2, double y2) {
            return new Rect(
                    Math.min(x1, x2), Math.min(y1, y2), Math.abs(x2 - x1), Math.abs(y2 - y1));
        }

        public Rect union(Rect b) {
            double xx = Math.min(x, b.x), yy = Math.min(y, b.y);
            return new Rect(
                    xx, yy, Math.max(right(), b.right()) - xx, Math.max(bottom(), b.bottom()) - yy);
        }
    }

    private final EnumMap<HudComponent, Rect> bounds = new EnumMap<>(HudComponent.class);
    private final EnumSet<HudComponent> enabled = EnumSet.noneOf(HudComponent.class);
    private final int width, height;
    private final double orbScale, defensePadding, hotbarMargin;
    private final boolean reservePetWidth;
    private Rect automaticInventory, petProgress;

    private HudLayout(
            int width,
            int height,
            double orbScale,
            double defensePadding,
            double hotbarMargin,
            boolean reservePetWidth) {
        this.width = width;
        this.height = height;
        this.orbScale = orbScale;
        this.defensePadding = defensePadding;
        this.hotbarMargin = hotbarMargin;
        this.reservePetWidth = reservePetWidth;
    }

    public Rect bounds(HudComponent component) {
        return bounds.get(component);
    }

    /** Attached read-only Pet frame; not an independently movable inventory slot. */
    public Rect petProgressBounds() {
        return petProgress;
    }

    public Rect hitBounds(HudComponent component) {
        var r = bounds(component);
        if (component == HudComponent.HOTBAR)
            return new Rect(r.x - hotbarMargin, r.y, r.width + 2 * hotbarMargin, r.height);
        // Reserve the attached width during group dragging too; keep the row's independent height.
        if (petProgress != null
                && (component == HudComponent.INVENTORY && enabled(component)
                        || component == HudComponent.EQUIPMENT && !enabled(HudComponent.INVENTORY)))
            return new Rect(r.x, r.y, r.width + petProgress.width, r.height);
        return r;
    }

    public boolean enabled(HudComponent component) {
        return enabled.contains(component);
    }

    public double orbScale() {
        return orbScale;
    }

    public double defensePadding() {
        return defensePadding;
    }

    public boolean inventoryAtDefault() {
        var current = bounds(HudComponent.INVENTORY);
        return Math.abs(current.x - automaticInventory.x) < .01
                && Math.abs(current.y - automaticInventory.y) < .01;
    }

    public static HudLayout resolve(OrbConfig c, int width, int height) {
        return resolve(c, width, height, false, false);
    }

    /** Transient visibility is separate from saved feature settings and placement anchors. */
    public static HudLayout resolve(
            OrbConfig c, int width, int height, boolean hideInventory, boolean hidePetFrame) {
        width = Math.max(1, width);
        height = Math.max(1, height);
        double s = HudPainter.scale(width, c.orbScale);
        double pad =
                c.hudText.showDefense || c.hudText.showReduction
                        ? 14 * s * Math.max(1, Math.max(c.hudText.defense, c.hudText.reduction))
                        : 0;
        boolean wantPetFrame =
                c.enabled
                        && c.inventoryHud.petProgress
                        && !hidePetFrame
                        && (c.inventoryHud.enabled || c.inventoryHud.equipment);
        boolean petFrame = wantPetFrame && !hideInventory;
        // Hidden inventory rows do not reserve space above the hotbar while E is open.
        double invScale =
                Math.min(
                        c.inventoryHud.inventoryScale,
                        Math.min(width / (wantPetFrame ? 194d : 182d), height / 62d));
        double hotScale =
                Math.min(c.inventoryHud.hotbarScale, Math.min(width / 206d, height / 22d));
        double wolfRadarSide = c.wolfSlayer.radarSide();
        int textExtra = 0;
        int flags =
                (c.enabled ? 1 : 0)
                        | (c.numericHud.enabled ? 4096 : 0)
                        | (c.inventoryHud.replaceHotbar ? 2 : 0)
                        | (c.inventoryHud.enabled ? 4 : 0)
                        | (c.inventoryHud.equipment ? 8 : 0)
                        | (c.experienceBar ? 16 : 0)
                        | (c.lifeOrb ? 32 : 0)
                        | (c.manaOrb ? 64 : 0)
                        | (c.inventorySearch.enabled ? 128 : 0)
                        | (petFrame ? 256 : 0)
                        | (hideInventory ? 512 : 0)
                        | (c.wolfSlayer.enabled && c.wolfSlayer.radarEnabled ? 1024 : 0)
                        // #if CHEAT
                        | (c.hollows.enabled && c.hollows.summaryHud ? 2048 : 0)
                        | (c.pickaxeAbility.enabled ? 8192 : 0)
                // #endif
                ;
        if (CACHE.layout != null
                && CACHE.width == width
                && CACHE.height == height
                && CACHE.scale == s
                && CACHE.pad == pad
                && CACHE.inventory == invScale
                && CACHE.hotbar == hotScale
                && CACHE.wolfRadarSide == wolfRadarSide
                && CACHE.textExtra == textExtra
                && CACHE.flags == flags
                && CACHE.positions(c, false)) return CACHE.layout;
        var layout = new HudLayout(width, height, s, pad, 12 * hotScale, petFrame);
        var hotbar =
                new Rect(
                        (width - 182 * hotScale) / 2,
                        height - 22 * hotScale,
                        182 * hotScale,
                        22 * hotScale);
        layout.add(c, HudComponent.HOTBAR, hotbar, c.enabled && c.inventoryHud.replaceHotbar);
        // Automatic rows stay in their default stack; moving one never silently moves another.
        double top = c.inventoryHud.replaceHotbar ? hotbar.y() : height - 22;
        var inventory =
                new Rect(
                        (width - 182 * invScale) / 2,
                        top - 2 - 62 * invScale,
                        182 * invScale,
                        62 * invScale);
        layout.add(
                c,
                HudComponent.INVENTORY,
                inventory,
                c.enabled && c.inventoryHud.enabled && !hideInventory);
        if (c.inventoryHud.enabled) top = inventory.y();
        var equipment =
                new Rect(
                        (width - 182 * invScale) / 2,
                        top - 2 - 22 * invScale,
                        182 * invScale,
                        22 * invScale);
        layout.add(
                c,
                HudComponent.EQUIPMENT,
                equipment,
                c.enabled && c.inventoryHud.equipment && !hideInventory);
        if (petFrame) {
            var anchor =
                    layout.bounds(
                            c.inventoryHud.enabled
                                    ? HudComponent.INVENTORY
                                    : HudComponent.EQUIPMENT);
            var hot =
                    c.inventoryHud.replaceHotbar
                            ? layout.bounds(HudComponent.HOTBAR)
                            : new Rect(width / 2d - 91, height - 22, 182, 22);
            double petTop = anchor.y(), petBottom = Math.max(anchor.bottom(), hot.bottom());
            petTop = Math.min(petTop, hot.y());
            if (c.inventoryHud.equipment) {
                var gear = layout.bounds(HudComponent.EQUIPMENT);
                petTop = Math.min(petTop, gear.y());
                petBottom = Math.max(petBottom, gear.bottom());
            }
            layout.petProgress =
                    new Rect(anchor.right(), petTop, 12 * invScale, petBottom - petTop);
        }
        if (c.inventoryHud.equipment) top = equipment.y();
        layout.add(
                c,
                HudComponent.EXPERIENCE,
                new Rect(width / 2d - 94, top - 2 - 11, 188, 11),
                c.enabled && !c.numericHud.enabled && c.experienceBar);
        if (hideInventory) {
            var base =
                    c.inventoryHud.replaceHotbar
                            ? layout.bounds(HudComponent.HOTBAR)
                            : new Rect(width / 2d - 91, height - 22, 182, 22);
            double xpWidth = Math.min(188, width);
            layout.bounds.put(
                    HudComponent.EXPERIENCE,
                    new Rect(
                            Math.clamp(
                                    base.x() + base.width() / 2 - xpWidth / 2, 0, width - xpWidth),
                            Math.max(0, base.y() - 13),
                            xpWidth,
                            11));
        }
        double offset = HudPainter.orbOffset(s);
        layout.add(
                c,
                HudComponent.HEALTH,
                new Rect(width / 2d - offset - 42 * s, height - 83 * s - pad, 84 * s, 83 * s + pad),
                c.enabled && !c.numericHud.enabled && c.lifeOrb);
        layout.add(
                c,
                HudComponent.MANA,
                new Rect(width / 2d + offset - 42 * s, height - 83 * s, 84 * s, 83 * s),
                c.enabled && !c.numericHud.enabled && c.manaOrb);
        double notificationHeight = Math.max(90, 2 * (2 * (11 + textExtra) + 14) + 6);
        layout.add(
                c,
                HudComponent.NOTIFICATIONS,
                new Rect(width - 232, height - 32 - notificationHeight, 220, notificationHeight),
                true);
        layout.add(
                c,
                HudComponent.SEARCH,
                new Rect(width - 204, 4, 200, 22),
                c.inventorySearch.enabled);
        layout.add(
                c,
                HudComponent.WOLF_RADAR,
                new Rect(
                        (width - wolfRadarSide) / 2.0,
                        (height - wolfRadarSide) / 2.0,
                        wolfRadarSide,
                        wolfRadarSide),
                c.wolfSlayer.enabled && c.wolfSlayer.radarEnabled);
        // #if CHEAT
        layout.add(
                c,
                HudComponent.HOLLOWS_SUMMARY,
                new Rect(8, 8, HollowsSummaryHud.DEFAULT_WIDTH, HollowsSummaryHud.DEFAULT_HEIGHT),
                c.hollows.enabled && c.hollows.summaryHud);
        layout.add(
                c,
                HudComponent.PICKAXE_ABILITY,
                new Rect(
                        (width - MiningAbilityHud.DEFAULT_WIDTH) / 2.0,
                        height / 2.0 + 26,
                        MiningAbilityHud.DEFAULT_WIDTH,
                        MiningAbilityHud.DEFAULT_HEIGHT),
                c.pickaxeAbility.enabled);
        // #endif
        // Only the position editor has the font-measured numeric bounds.
        for (var id : COMPONENTS)
            if (id.numeric()) layout.add(c, id, new Rect(0, 0, 0, 0), false);
        CACHE.layout = layout;
        CACHE.width = width;
        CACHE.height = height;
        CACHE.scale = s;
        CACHE.pad = pad;
        CACHE.inventory = invScale;
        CACHE.hotbar = hotScale;
        CACHE.wolfRadarSide = wolfRadarSide;
        CACHE.textExtra = textExtra;
        CACHE.flags = flags;
        CACHE.positions(c, true);
        builds++;
        return layout;
    }

    /** The cached layout and the drag-start snapshot must not change during a drag. */
    HudLayout withNumbers(java.util.Map<HudComponent, Rect> numbers) {
        if (numbers.isEmpty()) return this;
        var copy = new HudLayout(width, height, orbScale, defensePadding, hotbarMargin, reservePetWidth);
        copy.bounds.putAll(bounds);
        copy.enabled.addAll(enabled);
        copy.automaticInventory = automaticInventory;
        copy.petProgress = petProgress;
        copy.bounds.putAll(numbers);
        copy.enabled.addAll(numbers.keySet());
        return copy;
    }

    private void add(OrbConfig c, HudComponent component, Rect fallback, boolean visible) {
        double w = Math.min(width, fallback.width), h = Math.min(height, fallback.height);
        fallback = new Rect(fallback.x, fallback.y, w, h);
        var rect = c.hudPositions.resolve(component, fallback, width, height);
        double margin =
                component == HudComponent.HOTBAR
                        ? Math.min(hotbarMargin, Math.max(0, (width - w) / 2))
                        : 0;
        double rightMargin =
                reservePetWidth
                                && visible
                                && (component == HudComponent.INVENTORY
                                        || component == HudComponent.EQUIPMENT
                                                && !c.inventoryHud.enabled)
                        ? w / 182 * 12
                        : margin;
        if (component == HudComponent.INVENTORY)
            automaticInventory =
                    new Rect(
                            Math.clamp(fallback.x, 0, Math.max(0, width - w - rightMargin)),
                            Math.clamp(fallback.y, 0, Math.max(0, height - h)),
                            w,
                            h);
        bounds.put(
                component,
                new Rect(
                        Math.clamp(rect.x, margin, Math.max(margin, width - w - rightMargin)),
                        Math.clamp(rect.y, 0, Math.max(0, height - h)),
                        w,
                        h));
        if (visible) enabled.add(component);
    }
}
