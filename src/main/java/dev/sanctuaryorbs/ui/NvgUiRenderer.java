// Adapted from Noamm9/NVGRenderer NVGPIP.kt and NVG.kt (Unlicense), commit f4e8272.
// Java / MC 26.1.2 port: content cache, one screen layer, owned stencil, complete GL state
// restoration.
package dev.sanctuaryorbs.ui;

import com.mojang.renderpearl.backend.opengl.GlTexture;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import org.lwjgl.nanovg.*;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import java.nio.ByteBuffer;
import java.util.List;
import static org.lwjgl.nanovg.NanoVG.*;
import static org.lwjgl.nanovg.NanoVGGL3.*;
import static org.lwjgl.opengl.GL33C.*;

public final class NvgUiRenderer extends PictureInPictureRenderer<NvgUi.Frame> {
    private long vg;
    private int fbo, stencil, lastColorTex, rawWidth, rawHeight;
    private List<NvgUi.Shape> previous;
    private final GlSnapshot snapshot = new GlSnapshot();
    public static long rendered, cached, renderNanos;

    public static void init() {
        PictureInPictureRendererRegistry.register(ctx -> new NvgUiRenderer());
    }

    private NvgUiRenderer() {
        super();
    }

    public Class<NvgUi.Frame> getRenderStateClass() {
        return NvgUi.Frame.class;
    }

    protected String getTextureLabel() {
        return "LUS NanoVG UI";
    }

    protected boolean textureIsReadyToBlit(NvgUi.Frame state) {
        if (state.commands.equals(previous)) {
            cached++;
            return true;
        }
        return false;
    }

    protected void renderToTexture(
            NvgUi.Frame frame, PoseStack ignored, SubmitNodeCollector collector) {
        long started = System.nanoTime();
        boolean saveUnpack = vg == 0;
        snapshot.capture(saveUnpack);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            if (vg == 0) {
                vg = nvgCreate(NVG_ANTIALIAS);
                if (vg == 0) throw new IllegalStateException("NanoVG context creation failed");
            }
            var target = this.textureView;
            if (target == null || !(target.texture() instanceof GlTexture texture))
                throw new IllegalStateException("NanoVG requires OpenGL");
            int w = target.getWidth(0), h = target.getHeight(0);
            boolean fboDirty = false;
            if (fbo == 0) {
                fbo = glGenFramebuffers();
                stencil = glGenRenderbuffers();
                fboDirty = true;
            }
            glBindFramebuffer(GL_FRAMEBUFFER, fbo);
            int colorTex = texture.glId();
            if (fboDirty || colorTex != lastColorTex) {
                glFramebufferTexture2D(
                        GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, colorTex, 0);
                lastColorTex = colorTex;
                fboDirty = true;
            }
            if (w != rawWidth || h != rawHeight) {
                glBindRenderbuffer(GL_RENDERBUFFER, stencil);
                glRenderbufferStorage(GL_RENDERBUFFER, GL_STENCIL_INDEX8, w, h);
                rawWidth = w;
                rawHeight = h;
                fboDirty = true;
            }
            if (fboDirty) {
                glFramebufferRenderbuffer(
                        GL_FRAMEBUFFER, GL_STENCIL_ATTACHMENT, GL_RENDERBUFFER, stencil);
                if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE)
                    throw new IllegalStateException("Incomplete NanoVG framebuffer");
            }
            glViewport(0, 0, w, h);
            glDisable(GL_SCISSOR_TEST);
            glDisable(GL_FRAMEBUFFER_SRGB);
            glColorMask(true, true, true, true);
            glStencilMask(0xff);
            glClearStencil(0);
            glClearColor(0, 0, 0, 0);
            glClear(GL_COLOR_BUFFER_BIT | GL_STENCIL_BUFFER_BIT);
            glBindSampler(0, 0);
            var a = NVGColor.malloc(stack);
            var b = NVGColor.malloc(stack);
            var paint = NVGPaint.malloc(stack);
            nvgBeginFrame(vg, frame.x1(), frame.y1(), w / (float) frame.x1());
            try {
                for (var s : frame.commands) {
                    nvgSave(vg);
                    if (s.clip() != null) {
                        var r = s.clip();
                        nvgScissor(vg, r.left(), r.top(), r.width(), r.height());
                    }
                    var p = s.pose();
                    nvgTransform(vg, p.m00(), p.m01(), p.m10(), p.m11(), p.m20(), p.m21());
                    nvgBeginPath(vg);
                    nvgRoundedRect(vg, s.x(), s.y(), s.w(), s.h(), s.radius());
                    color(a, s.a());
                    if (s.kind() == 1) {
                        nvgStrokeWidth(vg, s.stroke());
                        nvgStrokeColor(vg, a);
                        nvgStroke(vg);
                    } else if (s.kind() >= 2) {
                        color(b, s.b());
                        nvgLinearGradient(
                                vg,
                                s.x(),
                                s.y(),
                                s.x() + (s.kind() == 2 ? s.w() : 0),
                                s.y() + (s.kind() == 3 ? s.h() : 0),
                                a,
                                b,
                                paint);
                        nvgFillPaint(vg, paint);
                        nvgFill(vg);
                    } else {
                        nvgFillColor(vg, a);
                        nvgFill(vg);
                    }
                    nvgRestore(vg);
                }
                nvgEndFrame(vg);
            } catch (RuntimeException ex) {
                nvgCancelFrame(vg);
                throw ex;
            }
            previous = frame.commands;
            rendered++;
        } catch (RuntimeException | LinkageError ex) {
            NvgUi.available = false;
            org.slf4j.LoggerFactory.getLogger("sanctuary_orbs")
                    .error("NanoVG UI unavailable; using native UI", ex);
        } finally {
            snapshot.restore(saveUnpack);
            renderNanos += System.nanoTime() - started;
        }
    }

    private static void color(NVGColor c, int argb) {
        c.r(((argb >>> 16) & 255) / 255f)
                .g(((argb >>> 8) & 255) / 255f)
                .b((argb & 255) / 255f)
                .a((argb >>> 24) / 255f);
    }

    @Override
    public void close() {
        if (vg != 0) {
            nvgDelete(vg);
            vg = 0;
        }
        if (fbo != 0) {
            glDeleteFramebuffers(fbo);
            fbo = 0;
        }
        if (stencil != 0) {
            glDeleteRenderbuffers(stencil);
            stencil = 0;
        }
        lastColorTex = 0;
        rawWidth = 0;
        rawHeight = 0;
        snapshot.close();
        previous = null;
        super.close();
    }

    /** NanoVG uses raw GL calls. Restore actual state so Minecraft's cached state stays valid. */
    private static final class GlSnapshot {
        private static final int[] CAPS = {
            GL_BLEND,
            GL_CULL_FACE,
            GL_DEPTH_TEST,
            GL_SCISSOR_TEST,
            GL_STENCIL_TEST,
            GL_FRAMEBUFFER_SRGB
        };
        int program, vao, array, uniform, uniform0, draw, read, render, active, sampler, texture;
        long uniformStart, uniformSize;
        int srcRgb, dstRgb, srcA, dstA, cull, front, clearStencil;
        int unpackAlignment, unpackRowLength, unpackSkipPixels, unpackSkipRows;
        final int[] viewport = new int[4];
        final float[] clear = new float[4];
        final ByteBuffer mask = MemoryUtil.memAlloc(4);
        final boolean[] enabled = new boolean[CAPS.length];
        final int[] stencilFront = new int[7], stencilBack = new int[7];

        void capture(boolean saveUnpack) {
            program = glGetInteger(GL_CURRENT_PROGRAM);
            vao = glGetInteger(GL_VERTEX_ARRAY_BINDING);
            array = glGetInteger(GL_ARRAY_BUFFER_BINDING);
            uniform = glGetInteger(GL_UNIFORM_BUFFER_BINDING);
            uniform0 = glGetIntegeri(GL_UNIFORM_BUFFER_BINDING, 0);
            uniformStart = glGetInteger64i(GL_UNIFORM_BUFFER_START, 0);
            uniformSize = glGetInteger64i(GL_UNIFORM_BUFFER_SIZE, 0);
            draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
            read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
            render = glGetInteger(GL_RENDERBUFFER_BINDING);
            active = glGetInteger(GL_ACTIVE_TEXTURE);
            sampler = glGetIntegeri(GL_SAMPLER_BINDING, 0);
            glGetIntegerv(GL_VIEWPORT, viewport);
            glGetFloatv(GL_COLOR_CLEAR_VALUE, clear);
            mask.clear();
            glGetBooleanv(GL_COLOR_WRITEMASK, mask);
            srcRgb = glGetInteger(GL_BLEND_SRC_RGB);
            dstRgb = glGetInteger(GL_BLEND_DST_RGB);
            srcA = glGetInteger(GL_BLEND_SRC_ALPHA);
            dstA = glGetInteger(GL_BLEND_DST_ALPHA);
            cull = glGetInteger(GL_CULL_FACE_MODE);
            front = glGetInteger(GL_FRONT_FACE);
            clearStencil = glGetInteger(GL_STENCIL_CLEAR_VALUE);
            if (saveUnpack) {
                unpackAlignment = glGetInteger(GL_UNPACK_ALIGNMENT);
                unpackRowLength = glGetInteger(GL_UNPACK_ROW_LENGTH);
                unpackSkipPixels = glGetInteger(GL_UNPACK_SKIP_PIXELS);
                unpackSkipRows = glGetInteger(GL_UNPACK_SKIP_ROWS);
            }
            for (int i = 0; i < CAPS.length; i++) enabled[i] = glIsEnabled(CAPS[i]);
            stencil(false, stencilFront);
            stencil(true, stencilBack);
            glActiveTexture(GL_TEXTURE0);
            texture = glGetInteger(GL_TEXTURE_BINDING_2D);
        }

        static void stencil(boolean back, int[] out) {
            out[0] = glGetInteger(back ? GL_STENCIL_BACK_FUNC : GL_STENCIL_FUNC);
            out[1] = glGetInteger(back ? GL_STENCIL_BACK_REF : GL_STENCIL_REF);
            out[2] = glGetInteger(back ? GL_STENCIL_BACK_VALUE_MASK : GL_STENCIL_VALUE_MASK);
            out[3] = glGetInteger(back ? GL_STENCIL_BACK_WRITEMASK : GL_STENCIL_WRITEMASK);
            out[4] = glGetInteger(back ? GL_STENCIL_BACK_FAIL : GL_STENCIL_FAIL);
            out[5] =
                    glGetInteger(
                            back ? GL_STENCIL_BACK_PASS_DEPTH_FAIL : GL_STENCIL_PASS_DEPTH_FAIL);
            out[6] =
                    glGetInteger(
                            back ? GL_STENCIL_BACK_PASS_DEPTH_PASS : GL_STENCIL_PASS_DEPTH_PASS);
        }

        static void restoreStencil(int face, int[] s) {
            glStencilFuncSeparate(face, s[0], s[1], s[2]);
            glStencilMaskSeparate(face, s[3]);
            glStencilOpSeparate(face, s[4], s[5], s[6]);
        }

        void restore(boolean restoreUnpack) {
            glUseProgram(program);
            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, array);
            if (uniform0 != 0 && uniformSize > 0)
                glBindBufferRange(GL_UNIFORM_BUFFER, 0, uniform0, uniformStart, uniformSize);
            else glBindBufferBase(GL_UNIFORM_BUFFER, 0, uniform0);
            glBindBuffer(GL_UNIFORM_BUFFER, uniform);
            glActiveTexture(GL_TEXTURE0);
            glBindTexture(GL_TEXTURE_2D, texture);
            glBindSampler(0, sampler);
            glActiveTexture(active);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
            glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
            glBindRenderbuffer(GL_RENDERBUFFER, render);
            glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            glBlendFuncSeparate(srcRgb, dstRgb, srcA, dstA);
            glCullFace(cull);
            glFrontFace(front);
            glColorMask(mask.get(0) != 0, mask.get(1) != 0, mask.get(2) != 0, mask.get(3) != 0);
            glClearColor(clear[0], clear[1], clear[2], clear[3]);
            glClearStencil(clearStencil);
            if (restoreUnpack) {
                glPixelStorei(GL_UNPACK_ALIGNMENT, unpackAlignment);
                glPixelStorei(GL_UNPACK_ROW_LENGTH, unpackRowLength);
                glPixelStorei(GL_UNPACK_SKIP_PIXELS, unpackSkipPixels);
                glPixelStorei(GL_UNPACK_SKIP_ROWS, unpackSkipRows);
            }
            restoreStencil(GL_FRONT, stencilFront);
            restoreStencil(GL_BACK, stencilBack);
            for (int i = 0; i < CAPS.length; i++) {
                if (enabled[i]) glEnable(CAPS[i]);
                else glDisable(CAPS[i]);
            }
        }

        void close() {
            MemoryUtil.memFree(mask);
        }
    }
}
