package dev.sanctuaryorbs.damage;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.damage.DamageMergeLogic.MergedDamageEntry;
import dev.sanctuaryorbs.damage.DamageNumberAtlas.GlyphQuad;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Renders merged target-following damage numbers in 3D space via either billboarded nametags
 * (Feature 2) or sprite-atlas textured quads (Feature 3, requiring Feature 2).
 */
public final class DamageNumberRenderer {
    private static final int FULL_BRIGHT = 0x00F000F0;

    private record RenderItem(
            MergedDamageEntry entry,
            double relX,
            double relY,
            double relZ,
            double distSq,
            float distScale,
            float alpha,
            int alphaByte,
            float totalScale,
            String text) {}

    private DamageNumberRenderer() {}

    public static void init() {
        LevelRenderEvents.COLLECT_SUBMITS.register(DamageNumberRenderer::render);
    }

    private static void render(LevelRenderContext ctx) {
        if (OrbHudClient.config == null) return;
        DamageNumberConfig cfg = OrbHudClient.config.damageNumber;
        if (cfg == null || !cfg.isMergeActive()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.gui.hud.isHidden()) return;
        var camera = ctx.levelState().cameraRenderState;
        if (!camera.initialized) return;

        List<MergedDamageEntry> entries = DamageNumberTracker.snapshotEntries();
        if (entries.isEmpty()) return;

        float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        long nowMs = System.currentTimeMillis();
        Vec3 camPos = camera.pos;
        Quaternionf camRot = mc.gameRenderer.mainCamera().rotation();
        Vector3f camRight = new Vector3f(1f, 0f, 0f).rotate(camRot);
        Vector3f camDown = new Vector3f(0f, -1f, 0f).rotate(camRot);

        double sideX = camRight.x * cfg.sideOffset;
        double sideY = camRight.y * cfg.sideOffset;
        double sideZ = camRight.z * cfg.sideOffset;

        var items = new ArrayList<RenderItem>(entries.size());
        for (MergedDamageEntry entry : entries) {
            float fadeAlpha = entry.fadeAlpha(nowMs);
            float combinedAlpha = (float) (cfg.opacity * fadeAlpha);
            int alphaByte = Math.clamp(Math.round(combinedAlpha * 255f), 0, 255);
            if (alphaByte <= 2) continue;

            double worldX = entry.anchorX;
            double worldY = entry.anchorY;
            double worldZ = entry.anchorZ;
            double entityH = entry.entityHeight;
            if (!entry.floating && entry.boundEntityId >= 0) {
                Entity bound = mc.level.getEntity(entry.boundEntityId);
                if (bound instanceof LivingEntity living && living.isAlive() && !living.isRemoved()) {
                    Vec3 interpolated = living.getPosition(partialTick);
                    worldX = interpolated.x;
                    worldY = interpolated.y;
                    worldZ = interpolated.z;
                    entityH = living.getBbHeight();
                }
            }

            float bounceStrength = (float) cfg.bounceStrength;
            double relX = worldX + sideX - camPos.x;
            double relY =
                    worldY
                            + entityH
                            + cfg.yOffset
                            + entry.floatRiseY(nowMs)
                            + entry.punchRiseY(nowMs, cfg.punchAnimation, bounceStrength)
                            + sideY
                            - camPos.y;
            double relZ = worldZ + sideZ - camPos.z;
            double distSq = relX * relX + relY * relY + relZ * relZ;
            double dist = Math.sqrt(distSq);
            float distScale = (float) (1.0 + Math.clamp((dist - 6.0) * 0.035, 0.0, 2.0));
            float punch = entry.punchScale(nowMs, cfg.punchAnimation, bounceStrength);
            float fadeScale = entry.fadeScale(nowMs);
            float totalScale = (float) cfg.scale * distScale * punch * fadeScale;

            String formatted =
                    DamageNumberParser.formatNumber(
                            entry.totalDamage, cfg.compactNumbers, cfg.decimalPlaces);
            items.add(
                    new RenderItem(
                            entry,
                            relX,
                            relY,
                            relZ,
                            distSq,
                            distScale,
                            combinedAlpha,
                            alphaByte,
                            totalScale,
                            formatted));
        }

        if (items.isEmpty()) return;
        // Sort back-to-front so overlapping translucent numbers blend cleanly.
        items.sort((a, b) -> Double.compare(b.distSq(), a.distSq()));

        if (cfg.isTextureActive()) {
            renderTexturedBatch(ctx, cfg, items, camRight, camDown);
        } else {
            renderNametags(ctx, mc, cfg, items, camRot);
        }
    }

    private static void renderTexturedBatch(
            LevelRenderContext ctx,
            DamageNumberConfig cfg,
            List<RenderItem> items,
            Vector3f camRight,
            Vector3f camDown) {
        Identifier atlas = OrbHudClient.id(cfg.textureStyle.texturePath());
        RenderType renderType =
                cfg.seeThrough ? RenderTypes.textSeeThrough(atlas) : RenderTypes.text(atlas);
        float advanceRatio = cfg.textureStyle.digitAdvanceRatio();
        float spacing = (float) cfg.letterSpacing;

        ctx.submitNodeCollector()
                .submitCustomGeometry(
                        ctx.poseStack(),
                        renderType,
                        (pose, vc) -> {
                            for (RenderItem item : items) {
                                float glyphHeight = 0.52f * item.totalScale();
                                List<GlyphQuad> quads =
                                        DamageNumberAtlas.layout(
                                                item.text(),
                                                glyphHeight,
                                                false,
                                                false,
                                                advanceRatio,
                                                spacing);
                                if (quads.isEmpty()) continue;

                                int color = (item.alphaByte() << 24) | 0x00FFFFFF;
                                float cx = (float) item.relX();
                                float cy = (float) item.relY();
                                float cz = (float) item.relZ();

                                for (GlyphQuad q : quads) {
                                    // Top-left (x0, y0)
                                    vc.addVertex(
                                                    pose,
                                                    cx + camRight.x * q.x0() + camDown.x * q.y0(),
                                                    cy + camRight.y * q.x0() + camDown.y * q.y0(),
                                                    cz + camRight.z * q.x0() + camDown.z * q.y0())
                                            .setColor(color)
                                            .setUv(q.u0(), q.v0())
                                            .setLight(FULL_BRIGHT);
                                    // Bottom-left (x0, y1)
                                    vc.addVertex(
                                                    pose,
                                                    cx + camRight.x * q.x0() + camDown.x * q.y1(),
                                                    cy + camRight.y * q.x0() + camDown.y * q.y1(),
                                                    cz + camRight.z * q.x0() + camDown.z * q.y1())
                                            .setColor(color)
                                            .setUv(q.u0(), q.v1())
                                            .setLight(FULL_BRIGHT);
                                    // Bottom-right (x1, y1)
                                    vc.addVertex(
                                                    pose,
                                                    cx + camRight.x * q.x1() + camDown.x * q.y1(),
                                                    cy + camRight.y * q.x1() + camDown.y * q.y1(),
                                                    cz + camRight.z * q.x1() + camDown.z * q.y1())
                                            .setColor(color)
                                            .setUv(q.u1(), q.v1())
                                            .setLight(FULL_BRIGHT);
                                    // Top-right (x1, y0)
                                    vc.addVertex(
                                                    pose,
                                                    cx + camRight.x * q.x1() + camDown.x * q.y0(),
                                                    cy + camRight.y * q.x1() + camDown.y * q.y0(),
                                                    cz + camRight.z * q.x1() + camDown.z * q.y0())
                                            .setColor(color)
                                            .setUv(q.u1(), q.v0())
                                            .setLight(FULL_BRIGHT);
                                }
                            }
                        });
    }

    private static void renderNametags(
            LevelRenderContext ctx,
            Minecraft mc,
            DamageNumberConfig cfg,
            List<RenderItem> items,
            Quaternionf camRot) {
        PoseStack stack = ctx.poseStack();
        Font.DisplayMode displayMode =
                cfg.seeThrough ? Font.DisplayMode.SEE_THROUGH : Font.DisplayMode.NORMAL;
        int baseBgArgb = cfg.resolvedNametagBackgroundArgb();
        int baseBgAlpha = (baseBgArgb >>> 24) & 0xFF;

        for (RenderItem item : items) {
            MergedDamageEntry e = item.entry();
            Component comp =
                    DamageNumberParser.buildMergedComponent(
                            e.totalDamage,
                            e.hasCrit,
                            e.hasOverload,
                            e.lastColorRgb,
                            cfg.compactNumbers,
                            cfg.decimalPlaces);
            FormattedCharSequence seq = comp.getVisualOrderText();
            float textWidth = mc.font.width(seq);
            int textColor = (item.alphaByte() << 24) | 0x00FFFFFF;
            int bgAlpha = Math.clamp(Math.round(baseBgAlpha * item.alpha()), 0, 255);
            int bgColor = bgAlpha == 0 ? 0 : (bgAlpha << 24);
            float scale = 0.025f * item.totalScale();

            stack.pushPose();
            stack.translate(item.relX(), item.relY(), item.relZ());
            stack.rotate(camRot);
            stack.scale(scale, -scale, scale);
            ctx.submitNodeCollector()
                    .submitText(
                            stack,
                            -textWidth * 0.5f,
                            -4f,
                            seq,
                            true,
                            displayMode,
                            FULL_BRIGHT,
                            textColor,
                            bgColor,
                            0);
            stack.popPose();
        }
    }
}
