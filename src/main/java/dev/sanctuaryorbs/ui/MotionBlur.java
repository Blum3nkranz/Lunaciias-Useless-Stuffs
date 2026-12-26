package dev.sanctuaryorbs.ui;

import java.util.Optional;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.renderpearl.api.pipeline.*;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderPipelines;
import org.lwjgl.system.MemoryStack;
import dev.sanctuaryorbs.OrbHudClient;

/**
 * Noryea's temporal frame blend, adapted to the native 26.1.2 GPU API. Reference: motionblur-fabric
 * bf73386fe24932b9e09a973fa459be82f2ef1843 (GPL-3.0). World-only: executed before the GUI; history
 * never contains text or menus.
 */
public final class MotionBlur {
    private static RenderPipeline pipeline;
    private static TextureTarget history, scratch;
    private static GpuBuffer uniform;
    private static ClientLevel world;
    private static boolean seeded;
    private static long lastFrame;
    private static float lastFactor = Float.NaN;

    public static void init() {
        pipeline =
                RenderPipelines.register(
                        RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                                .withLocation(OrbHudClient.id("pipeline/motion_blur"))
                                .withVertexShader("core/screenquad")
                                .withFragmentShader(OrbHudClient.id("core/motion_blur"))
                                .withBindGroupLayout(
                                        BindGroupLayout.builder()
                                                .withUniform(
                                                        "InSampler",
                                                        UniformType.COMBINED_IMAGE_SAMPLER)
                                                .withUniform(
                                                        "HistorySampler",
                                                        UniformType.COMBINED_IMAGE_SAMPLER)
                                                .withUniform(
                                                        "BlurSettings", UniformType.UNIFORM_BUFFER)
                                                .build())
                                .withCull(false)
                                .withDepthStencilState(Optional.empty())
                                .withColorTargetState(ColorTargetState.DEFAULT)
                                .build());
    }

    public static void reset() {
        if (history != null) history.destroyBuffers();
        if (scratch != null) scratch.destroyBuffers();
        if (uniform != null) uniform.close();
        history = null;
        scratch = null;
        uniform = null;
        world = null;
        seeded = false;
        lastFrame = 0;
        lastFactor = Float.NaN;
    }

    public static void render(boolean renderLevel) {
        var mc = Minecraft.getInstance();
        var config = OrbHudClient.config;
        if (config == null
                || !config.motionBlur.enabled
                || config.motionBlur.factor() == 0
                || mc.level == null
                || mc.player == null) {
            if (history != null) reset();
            return;
        }
        if (world != mc.level) {
            reset();
            world = mc.level;
        }
        // Menus pause the history, but do not repeatedly destroy/reallocate full-resolution
        // targets.
        // Reseed before the next blend so menu pixels and an old world frame can never ghost.
        if (!renderLevel || mc.gui.screen() != null || mc.gui.overlay() != null) {
            seeded = false;
            lastFrame = 0;
            return;
        }
        apply(mc.gameRenderer.mainRenderTarget(), config.motionBlur.factor());
    }

    static void apply(RenderTarget target, float factor) {
        long now = System.nanoTime();
        if (history == null || history.width != target.width || history.height != target.height) {
            var currentWorld = world;
            reset();
            world = currentWorld;
            var format =
                    target.getColorTexture() != null
                            ? target.getColorTexture().getFormat()
                            : GpuFormat.RGBA8_UNORM;
            history =
                    new TextureTarget(
                            "LUS blur history", target.width, target.height, format, null);
            scratch =
                    new TextureTarget("LUS blur blend", target.width, target.height, format, null);
            uniform =
                    RenderSystem.getDevice()
                            .createBuffer(
                                    () -> "LUS blur strength",
                                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                                    16);
        }
        if (now - lastFrame > 500_000_000L) seeded = false;
        lastFrame = now;
        blend(target, factor);
    }

    // Package-visible for deterministic GPU fixture checks, including first-frame and resize reset.
    static void blend(RenderTarget target, float factor) {
        var encoder = RenderSystem.getDevice().createCommandEncoder();
        if (!seeded) {
            encoder.copyTextureToTexture(
                    target.getColorTexture(),
                    history.getColorTexture(),
                    0,
                    0,
                    0,
                    0,
                    0,
                    target.width,
                    target.height);
            seeded = true;
            return;
        }
        if (factor != lastFactor) {
            try (var stack = MemoryStack.stackPush()) {
                var data = stack.calloc(16);
                data.putFloat(0, factor);
                encoder.writeToBuffer(uniform.slice(), data);
            }
            lastFactor = factor;
        }
        try (var pass =
                encoder.createRenderPass(
                        () -> "LUS motion blur", scratch.getColorTextureView(), Optional.empty())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
            RenderSystem.bindDefaultUniforms(pass);
            var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
            pass.setUniform("InSampler", target.getColorTextureView(), sampler);
            pass.setUniform("HistorySampler", history.getColorTextureView(), sampler);
            pass.setUniform("BlurSettings", uniform);
            pass.draw(3, 1, 0, 0);
        }
        encoder.copyTextureToTexture(
                scratch.getColorTexture(),
                target.getColorTexture(),
                0,
                0,
                0,
                0,
                0,
                target.width,
                target.height);
        var old = history;
        history = scratch;
        scratch = old;
    }

    private MotionBlur() {}
}
