package dev.sanctuaryorbs.core;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.lang.reflect.Method;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GlyphRenderState;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.resources.Identifier;
import org.slf4j.LoggerFactory;
import dev.sanctuaryorbs.OrbHudClient;

/**
 * Caxton compatibility: SkyHanni Chroma MSDF pipeline and UnitRangeU uniform fallback for
 * third-party render passes (e.g. Essential UFontRenderer).
 */
public final class CaxtonChromaCompat {
    private static RenderPipeline pipeline;
    private static volatile boolean caxtonChecked;
    private static volatile boolean caxtonPresent;
    private static volatile boolean reflectionInit;
    private static Class<?> hasCaxtonClass;
    private static Method getCaxtonTextRenderer;
    private static Method getCache;
    private static Method getAtlas;
    private static Method getPageByGpuTexture;
    private static Method getUnitRangeBuffer;

    public static boolean caxtonLoaded() {
        if (!caxtonChecked) {
            caxtonPresent = FabricLoader.getInstance().isModLoaded("caxton");
            caxtonChecked = true;
        }
        return caxtonPresent;
    }

    public static boolean active() {
        var loader = FabricLoader.getInstance();
        return caxtonLoaded() && loader.isModLoaded("skyhanni");
    }

    public static void init() {
        if (!active() || pipeline != null) return;
        var layout =
                BindGroupLayout.builder()
                        .withUniform("UnitRangeU", UniformType.UNIFORM_BUFFER)
                        .withUniform("SkyHanniChromaUniforms", UniformType.UNIFORM_BUFFER)
                        .build();
        pipeline =
                RenderPipelines.register(
                        RenderPipeline.builder(RenderPipelines.GUI_TEXT_SNIPPET)
                                .withLocation(OrbHudClient.id("pipeline/caxton_chroma_text"))
                                .withVertexShader(OrbHudClient.id("core/caxton_chroma_text"))
                                .withFragmentShader(OrbHudClient.id("core/caxton_chroma_text"))
                                .withBindGroupLayout(layout)
                                .build());
    }

    public static RenderPipeline resolve(GuiElementRenderState state, RenderPipeline chosen) {
        if (pipeline == null || chosen == null || !(state instanceof GlyphRenderState))
            return chosen;
        Identifier chosenId = chosen.getLocation();
        if (!"skyhanni".equals(chosenId.getNamespace())
                || !chosenId.getPath().contains("chroma_text")) return chosen;
        RenderPipeline base = state.pipeline();
        if (base == null) return chosen;
        Identifier baseId = base.getLocation();
        if ("caxton".equals(baseId.getNamespace()) && baseId.getPath().contains("gui_text")) {
            return pipeline;
        }
        return chosen;
    }

    /**
     * Resolves Caxton's UnitRangeU buffer for a Sampler0 texture view when a non-GuiRenderer pass
     * (such as Essential's UFontRenderer) binds a Caxton atlas page.
     */
    public static GpuBuffer unitRangeFor(GpuTextureView textureView) {
        if (textureView == null || !caxtonLoaded()) return null;
        if (!reflectionInit) initReflection();
        if (getUnitRangeBuffer == null) return null;
        try {
            var mc = Minecraft.getInstance();
            if (mc == null || mc.font == null || !hasCaxtonClass.isInstance(mc.font)) return null;
            GpuTexture texture = textureView.texture();
            if (texture == null) return null;
            Object renderer = getCaxtonTextRenderer.invoke(mc.font);
            if (renderer == null) return null;
            Object cache = getCache.invoke(renderer);
            if (cache == null) return null;
            Object atlas = getAtlas.invoke(cache);
            if (atlas == null) return null;
            Object page = getPageByGpuTexture.invoke(atlas, texture);
            if (page == null) return null;
            return (GpuBuffer) getUnitRangeBuffer.invoke(page);
        } catch (Throwable t) {
            getUnitRangeBuffer = null;
            LoggerFactory.getLogger("lus-caxton")
                    .warn("Failed to resolve Caxton UnitRangeU buffer; disabling fallback", t);
            return null;
        }
    }

    private static synchronized void initReflection() {
        if (reflectionInit) return;
        try {
            hasCaxtonClass = Class.forName("xyz.flirora.caxton.render.HasCaxtonTextRenderer");
            getCaxtonTextRenderer = hasCaxtonClass.getMethod("getCaxtonTextRenderer");
            Class<?> rendererClass = Class.forName("xyz.flirora.caxton.render.CaxtonTextRenderer");
            getCache = rendererClass.getMethod("getCache");
            Class<?> cacheClass = Class.forName("xyz.flirora.caxton.render.CaxtonGlyphCache");
            getAtlas = cacheClass.getMethod("getAtlas");
            Class<?> atlasClass = Class.forName("xyz.flirora.caxton.render.CaxtonAtlas");
            getPageByGpuTexture = atlasClass.getMethod("getPageByGpuTexture", GpuTexture.class);
            Class<?> pageClass = Class.forName("xyz.flirora.caxton.render.CaxtonAtlas$Page");
            getUnitRangeBuffer = pageClass.getMethod("getUnitRangeBuffer");
        } catch (Throwable t) {
            getUnitRangeBuffer = null;
            LoggerFactory.getLogger("lus-caxton")
                    .warn("Caxton atlas API not found; UnitRangeU fallback disabled", t);
        } finally {
            reflectionInit = true;
        }
    }

    private CaxtonChromaCompat() {}
}
