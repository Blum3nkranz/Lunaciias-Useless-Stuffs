package dev.sanctuaryorbs;

import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GlyphRenderState;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.resources.Identifier;

/** Renders SkyHanni Chroma text with Caxton's MSDF glyph sampling when both mods are installed. */
public final class CaxtonChromaCompat {
    private static RenderPipeline pipeline;

    public static boolean active() {
        var loader = FabricLoader.getInstance();
        return loader.isModLoaded("caxton") && loader.isModLoaded("skyhanni");
    }

    public static void init() {
        if (!active() || pipeline != null) return;
        var layout = BindGroupLayout.builder()
            .withUniform("UnitRangeU", UniformType.UNIFORM_BUFFER)
            .withUniform("SkyHanniChromaUniforms", UniformType.UNIFORM_BUFFER)
            .build();
        pipeline = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.GUI_TEXT_SNIPPET)
                .withLocation(OrbHudClient.id("pipeline/caxton_chroma_text"))
                .withVertexShader(OrbHudClient.id("core/caxton_chroma_text"))
                .withFragmentShader(OrbHudClient.id("core/caxton_chroma_text"))
                .withBindGroupLayout(layout)
                .build()
        );
    }

    public static RenderPipeline resolve(GuiElementRenderState state, RenderPipeline chosen) {
        if (pipeline == null || chosen == null || !(state instanceof GlyphRenderState)) return chosen;
        Identifier chosenId = chosen.getLocation();
        if (!"skyhanni".equals(chosenId.getNamespace()) || !chosenId.getPath().contains("chroma_text")) return chosen;
        RenderPipeline base = state.pipeline();
        if (base == null) return chosen;
        Identifier baseId = base.getLocation();
        if ("caxton".equals(baseId.getNamespace()) && baseId.getPath().contains("gui_text")) {
            return pipeline;
        }
        return chosen;
    }

    private CaxtonChromaCompat() {}
}
