package dev.sanctuaryorbs.ui;

import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.joml.Matrix3x2f;

/** One immutable vector background per screen; native widgets retain input, text and narration. */
public final class NvgUi {
    private static Frame collecting;
    private static List<Shape> previous = List.of();
    private static final ArrayList<Shape> commands = new ArrayList<>();
    private static boolean changed;
    static long shapeBuilds, listReuses;
    public static boolean available = true;

    public static boolean active() {
        return collecting != null;
    }

    public static void begin(GuiGraphicsExtractor g) {
        UiTheme.apply();
        if (!available) return;
        // NanoVG calls native GL before it can catch errors. Use the existing native UI on Vulkan.
        var target = net.minecraft.client.Minecraft.getInstance().gameRenderer.mainRenderTarget();
        if (!(target.getColorTexture() instanceof com.mojang.renderpearl.backend.opengl.GlTexture))
            return;
        if (collecting != null) throw new IllegalStateException("Nested LUS vector frame");
        commands.clear();
        changed = false;
        collecting = new Frame(g.guiWidth(), g.guiHeight());
        collecting.commands = commands;
        g.guiRenderState.addPicturesInPictureState(collecting);
        // All native text, edit fields and scrollbars are above the shared vector layer.
        g.nextStratum();
    }

    public static void end() {
        if (collecting != null) {
            if (!changed && commands.size() == previous.size()) {
                collecting.commands = previous;
                listReuses++;
            } else previous = collecting.commands = List.copyOf(commands);
            collecting = null;
        }
    }

    public static void rect(GuiGraphicsExtractor g, int x, int y, int x1, int y1, int color) {
        rounded(g, x, y, x1 - x, y1 - y, UiTheme.rounding, color);
    }

    public static void rounded(
            GuiGraphicsExtractor g, float x, float y, float w, float h, float radius, int color) {
        if (!active()) {
            NativeUi.rounded(g, (int) x, (int) y, (int) w, (int) h, radius, color, false);
            return;
        }
        add(g, 0, x, y, w, h, radius, 0, color, color);
    }

    public static void border(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        if (active()) add(g, 1, x + .5f, y + .5f, w - 1, h - 1, UiTheme.rounding, 1, color, color);
        else NativeUi.rounded(g, x, y, w, h, UiTheme.rounding, color, true);
    }

    public static void gradient(
            GuiGraphicsExtractor g,
            float x,
            float y,
            float w,
            float h,
            int a,
            int b,
            boolean vertical) {
        add(g, vertical ? 3 : 2, x, y, w, h, 0, 0, a, b);
    }

    public static void palette(GuiGraphicsExtractor g, int x, int y, int w, int h, double hue) {
        gradient(g, x, y, w, h, 0xffffffff, ColorMath.rgb(hue, 1, 1), false);
        gradient(g, x, y, w, h, 0x00000000, 0xff000000, true);
    }

    public static void hue(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        for (int i = 0; i < 6; i++)
            gradient(
                    g,
                    x,
                    y + h * i / 6f,
                    w,
                    h / 6f + .25f,
                    ColorMath.rgb(i / 6d, 1, 1),
                    ColorMath.rgb((i + 1) / 6d, 1, 1),
                    true);
    }

    private static void add(
            GuiGraphicsExtractor g,
            int kind,
            float x,
            float y,
            float w,
            float h,
            float radius,
            float stroke,
            int a,
            int b) {
        if (w <= 0 || h <= 0) return;
        float r = Math.min(radius, Math.min(w, h) / 2);
        int ca = UiOpacity.color(a), cb = UiOpacity.color(b);
        var clip = g.scissorStack.peek();
        int index = commands.size();
        if (index < previous.size()) {
            var old = previous.get(index);
            if (old.kind == kind
                    && old.x == x
                    && old.y == y
                    && old.w == w
                    && old.h == h
                    && old.radius == r
                    && old.stroke == stroke
                    && old.a == ca
                    && old.b == cb
                    && old.pose.equals(g.pose())
                    && Objects.equals(old.clip, clip)) {
                commands.add(old);
                return;
            }
        }
        changed = true;
        shapeBuilds++;
        commands.add(
                new Shape(kind, x, y, w, h, r, stroke, ca, cb, new Matrix3x2f(g.pose()), clip));
    }

    public record Shape(
            int kind,
            float x,
            float y,
            float w,
            float h,
            float radius,
            float stroke,
            int a,
            int b,
            Matrix3x2f pose,
            ScreenRectangle clip) {}

    public static final class Frame implements PictureInPictureRenderState {
        private final int width, height;
        List<Shape> commands = new ArrayList<>();

        Frame(int width, int height) {
            this.width = width;
            this.height = height;
        }

        public int x0() {
            return 0;
        }

        public int y0() {
            return 0;
        }

        public int x1() {
            return width;
        }

        public int y1() {
            return height;
        }

        public float scale() {
            return 1;
        }

        public ScreenRectangle scissorArea() {
            return null;
        }

        public ScreenRectangle bounds() {
            return new ScreenRectangle(0, 0, width, height);
        }
    }
}
