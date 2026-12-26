package dev.sanctuaryorbs.lite;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Read-only overlay. Neither constructs block entities nor alters the level. */
public final class LiteRender {
    public record Cell(BlockPos pos, BlockState state, boolean wrong, int hiddenFaces) {}

    private record Face(int cull, Direction normal, int tint, float[] xyzuv) {}

    private record Draw(Cell cell, Vec3 offset, AABB bounds, Face[] mesh, int[] colors) {}

    private record Scene(
            ClientLevel level,
            List<Cell> cells,
            int alpha,
            BlockStateModelSet models,
            List<Draw> draws,
            List<Draw> errors) {}

    private static final Direction[] DIRECTIONS = Direction.values();
    private static final int[] NO_TINTS = {};
    private static volatile Scene scene;

    private LiteRender() {}

    public static void init() {
        LevelRenderEvents.COLLECT_SUBMITS.register(LiteRender::render);
    }

    /** Called on the client thread after the comparison pass. */
    public static void show(Object level, List<Cell> cells, int opacity) {
        Minecraft mc = Minecraft.getInstance();
        if (level == null || level != mc.level || cells == null || cells.isEmpty()) {
            scene = null;
            return;
        }
        var models = mc.getModelManager().getBlockStateModelSet();
        int alpha = Math.round(Math.clamp(opacity, 10, 90) * 2.55f) << 24;
        var old = scene;
        if (old != null
                && old.level == level
                && old.models == models
                && old.alpha == alpha
                && old.cells.equals(cells)) return;
        scene = prepare(List.copyOf(cells), alpha, models);
    }

    private static Scene prepare(List<Cell> cells, int alpha, BlockStateModelSet models) {
        var mc = Minecraft.getInstance();
        var draws = new ArrayList<Draw>(cells.size());
        var errors = new ArrayList<Draw>();
        var meshes = new HashMap<List<BlockStateModelPart>, Face[]>();
        var substitutes = new IdentityHashMap<BlockState, Face[]>();
        var parts = new ArrayList<BlockStateModelPart>();
        var random = RandomSource.create(0L);
        for (var cell : cells) {
            BlockState state = cell.state;
            if (state.isAir()) continue;
            // The seed selects the same weighted model variants as the terrain renderer.
            parts.clear();
            random.setSeed(state.getSeed(cell.pos));
            models.get(state).collectParts(random, parts);
            Face[] mesh = meshes.get(parts);
            if (mesh == null) {
                var faces = new ArrayList<Face>();
                for (var part : parts) {
                    for (var d : DIRECTIONS) readFaces(faces, part.getQuads(d), 1 << d.ordinal());
                    readFaces(faces, part.getQuads(null), 0);
                }
                mesh = faces.toArray(Face[]::new);
                meshes.put(List.copyOf(parts), mesh);
            }
            int[] colors = NO_TINTS;
            if (mesh.length == 0) {
                // Animated block entities and liquids may have only a particle material.
                mesh = substitutes.computeIfAbsent(state, s -> substitute(models, s));
                var fluid = state.getFluidState();
                if (!fluid.isEmpty()) {
                    var source =
                            mc.getModelManager().getFluidStateModelSet().get(fluid).tintSource();
                    if (source != null) colors = new int[] {color(source, cell)};
                }
            } else {
                var sources = mc.getBlockColors().getTintSources(state);
                if (!sources.isEmpty()) {
                    colors = new int[sources.size()];
                    for (int i = 0; i < colors.length; i++) colors[i] = color(sources.get(i), cell);
                }
            }
            var draw =
                    new Draw(
                            cell,
                            state.getOffset(cell.pos),
                            new AABB(cell.pos).inflate(.55),
                            mesh,
                            colors);
            draws.add(draw);
            if (cell.wrong) errors.add(draw);
        }
        return new Scene(mc.level, cells, alpha, models, draws, errors);
    }

    private static int color(BlockTintSource source, Cell cell) {
        var mc = Minecraft.getInstance();
        return mc.level.hasChunkAt(cell.pos)
                ? source.colorInWorld(cell.state, mc.level, cell.pos)
                : source.color(cell.state);
    }

    private static void readFaces(List<Face> faces, List<BakedQuad> quads, int cull) {
        for (var quad : quads) {
            if (!TextureAtlas.LOCATION_BLOCKS.equals(quad.materialInfo().sprite().atlasLocation()))
                continue;
            float[] data = new float[20];
            for (int i = 0; i < 4; i++) {
                var p = quad.position(i);
                long uv = quad.packedUV(i);
                int k = 5 * i;
                data[k] = p.x();
                data[k + 1] = p.y();
                data[k + 2] = p.z();
                data[k + 3] = UVPair.unpackU(uv);
                data[k + 4] = UVPair.unpackV(uv);
            }
            faces.add(new Face(cull, quad.direction(), quad.materialInfo().tintIndex(), data));
        }
    }

    // Outward winding in Direction order. Each corner uses x=1, y=2, z=4 as high bits.
    private static final int[][] CORNERS = {
        {0, 1, 5, 4}, {2, 6, 7, 3}, {3, 1, 0, 2}, {6, 4, 5, 7}, {2, 0, 4, 6}, {7, 5, 1, 3}
    };

    private static Face[] substitute(BlockStateModelSet models, BlockState state) {
        var mc = Minecraft.getInstance();
        var fluid = state.getFluidState();
        var sprite = models.getParticleMaterial(state).sprite();
        AABB bounds;
        if (!fluid.isEmpty()) {
            sprite =
                    mc.getModelManager()
                            .getFluidStateModelSet()
                            .get(fluid)
                            .stillMaterial()
                            .sprite();
            bounds = new AABB(0, 0, 0, 1, fluid.getOwnHeight(), 1);
        } else {
            var shape = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            bounds = shape.isEmpty() ? new AABB(0, 0, 0, 1, 1, 1) : shape.bounds();
        }
        Face[] mesh = new Face[6];
        for (var d : DIRECTIONS) {
            float[] data = new float[20];
            for (int i = 0; i < 4; i++) {
                int corner = CORNERS[d.ordinal()][i], k = 5 * i;
                data[k] = (float) ((corner & 1) == 0 ? bounds.minX : bounds.maxX);
                data[k + 1] = (float) ((corner & 2) == 0 ? bounds.minY : bounds.maxY);
                data[k + 2] = (float) ((corner & 4) == 0 ? bounds.minZ : bounds.maxZ);
                data[k + 3] = i < 2 ? sprite.getU0() : sprite.getU1();
                data[k + 4] = i == 1 || i == 2 ? sprite.getV1() : sprite.getV0();
            }
            mesh[d.ordinal()] = new Face(1 << d.ordinal(), d, 0, data);
        }
        return mesh;
    }

    private static void render(LevelRenderContext ctx) {
        Scene s = scene;
        if (s == null) return;
        var mc = Minecraft.getInstance();
        if (mc.level != s.level || mc.player == null || mc.gui.hud.isHidden()) return;
        var camera = ctx.levelState().cameraRenderState;
        if (!camera.initialized) return;
        var models = mc.getModelManager().getBlockStateModelSet();
        // A resource reload can replace all atlas coordinates without changing the plan.
        if (models != s.models) scene = s = prepare(s.cells, s.alpha, models);
        Scene frame = s;
        Vec3 eye = camera.pos;
        var clip = camera.cullFrustum == null ? null : new Frustum(camera.cullFrustum);
        // This vanilla pipeline depth-tests, sorts translucent quads and tests the
        // texture's own alpha before opacity modulation, including on stained glass.
        var type = RenderTypes.entityTranslucentCull(TextureAtlas.LOCATION_BLOCKS);
        ctx.submitNodeCollector()
                .submitCustomGeometry(
                        ctx.poseStack(), type, (pose, out) -> draw(frame, eye, clip, pose, out));
        if (!frame.errors.isEmpty()) {
            ctx.submitNodeCollector()
                    .submitCustomGeometry(
                            ctx.poseStack(),
                            RenderTypes.linesTranslucentNoDepthWrite(),
                            (pose, out) -> {
                                for (var draw : frame.errors) {
                                    if (clip != null && !clip.isVisible(draw.bounds)) continue;
                                    var p = draw.cell.pos;
                                    box(
                                            pose,
                                            out,
                                            (float) (p.getX() - eye.x),
                                            (float) (p.getY() - eye.y),
                                            (float) (p.getZ() - eye.z));
                                }
                            });
        }
    }

    // Cull only directional boundary faces. Interior and crossed quads remain untouched.
    private static int back(float relative, Direction negative, Direction positive) {
        if (relative > .002f) return 1 << positive.ordinal();
        if (relative < -1.002f) return 1 << negative.ordinal();
        return 0;
    }

    private static void draw(
            Scene frame, Vec3 eye, Frustum clip, PoseStack.Pose pose, VertexConsumer out) {
        var v = new Vector3f();
        var n = new Vector3f();
        for (var draw : frame.draws) {
            if (clip != null && !clip.isVisible(draw.bounds)) continue;
            Cell c = draw.cell;
            float x = (float) (c.pos.getX() - eye.x + draw.offset.x);
            float y = (float) (c.pos.getY() - eye.y + draw.offset.y);
            float z = (float) (c.pos.getZ() - eye.z + draw.offset.z);
            float grow = c.wrong ? .002f : 0;
            float scale = 1 + 2 * grow;
            int backFaces =
                    back(x, Direction.WEST, Direction.EAST)
                            | back(y, Direction.DOWN, Direction.UP)
                            | back(z, Direction.NORTH, Direction.SOUTH);
            for (var face : draw.mesh) {
                if ((face.cull & c.hiddenFaces) != 0) continue;
                var d = face.normal;
                if ((face.cull & backFaces & (1 << d.ordinal())) != 0) continue;
                int rgb =
                        face.tint >= 0 && face.tint < draw.colors.length
                                ? draw.colors[face.tint]
                                : 0xffffff;
                int color = frame.alpha | (c.wrong ? 0xff5959 : rgb & 0xffffff);
                pose.transformNormal(d.getStepX(), d.getStepY(), d.getStepZ(), n);
                float[] data = face.xyzuv;
                for (int k = 0; k < 20; k += 5) {
                    pose.pose()
                            .transformPosition(
                                    x - grow + scale * data[k],
                                    y - grow + scale * data[k + 1],
                                    z - grow + scale * data[k + 2],
                                    v);
                    out.addVertex(
                            v.x,
                            v.y,
                            v.z,
                            color,
                            data[k + 3],
                            data[k + 4],
                            OverlayTexture.NO_OVERLAY,
                            LightCoordsUtil.FULL_BRIGHT,
                            n.x,
                            n.y,
                            n.z);
                }
            }
        }
    }

    private static void box(PoseStack.Pose pose, VertexConsumer out, float x, float y, float z) {
        for (int axis = 1; axis <= 4; axis <<= 1) {
            int dx = axis == 1 ? 1 : 0, dy = axis == 2 ? 1 : 0, dz = axis == 4 ? 1 : 0;
            for (int i = 0; i < 8; i++) {
                if ((i & axis) != 0) continue;
                float x0 = x + ((i & 1) == 0 ? -.005f : 1.005f);
                float y0 = y + ((i & 2) == 0 ? -.005f : 1.005f);
                float z0 = z + ((i & 4) == 0 ? -.005f : 1.005f);
                out.addVertex(pose, x0, y0, z0)
                        .setColor(0xedff3846)
                        .setNormal(pose, dx, dy, dz)
                        .setLineWidth(2f);
                out.addVertex(pose, x0 + 1.01f * dx, y0 + 1.01f * dy, z0 + 1.01f * dz)
                        .setColor(0xedff3846)
                        .setNormal(pose, dx, dy, dz)
                        .setLineWidth(2f);
            }
        }
    }
}
