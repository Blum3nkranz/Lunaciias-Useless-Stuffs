package dev.sanctuaryorbs.customize;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.textures.FilterMode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Loads local Blockbench (.bbmodel) weapon models from config/lus-models/, uploads embedded/sibling
 * textures as NEAREST-filtered DynamicTextures, and renders them through MC 26.3's native
 * SpecialModelRenderer pipeline with skeletal keyframe animations, Molang expressions, vertical
 * flipbook texture animation, display transforms, and enchantment glint.
 */
public final class BbmodelManager {
    private static final Logger LOG = LoggerFactory.getLogger("lus-bbmodel");
    private static final long MAX_MODEL_BYTES = 16L * 1024 * 1024;
    private static final float DEG_TO_RAD = (float) (Math.PI / 180.0);
    private static final Identifier WHITE_TEX_ID =
            Identifier.fromNamespaceAndPath("sanctuary_orbs", "bbmodel/_white");

    public record TextureMeta(
            Identifier id, int frameCount, long frameTimeMs, boolean translucent) {
        public float mapV(float v, long nowMs) {
            if (frameCount <= 1 || frameTimeMs <= 0L) return v;
            int frame = (int) ((nowMs / frameTimeMs) % frameCount);
            return (v + frame) / (float) frameCount;
        }
    }

    static int computeFlipbookFrames(
            int imageWidth, int imageHeight, int uvWidth, int uvHeight, int frameTime) {
        if (frameTime <= 0 || imageWidth <= 0 || imageHeight <= 0 || uvWidth <= 0 || uvHeight <= 0)
            return 1;
        int singleFrameHeight = Math.round(imageWidth * ((float) uvHeight / (float) uvWidth));
        if (singleFrameHeight <= 0
                || imageHeight <= singleFrameHeight
                || (imageHeight % singleFrameHeight) != 0) return 1;
        return imageHeight / singleFrameHeight;
    }

    static boolean hasSemiTransparentPixels(NativeImage image) {
        int w = image.getWidth();
        int h = image.getHeight();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int alpha = (image.getPixel(x, y) >>> 24) & 0xFF;
                if (alpha > 0 && alpha < 255) return true;
            }
        }
        return false;
    }

    public record RenderArg(
            CompiledModel model, float scale, BbmodelAnimation.Clip clip, float animSpeed) {}

    public static final class CompiledModel {
        public final BbmodelData.Mesh mesh;
        public final Map<Integer, TextureMeta> textures;
        public final TextureMeta fallbackTexture;
        public final boolean hasFlipbook;
        public final ItemTransforms itemTransforms;
        public final Supplier<Vector3fc[]> extentsSupplier;
        public final String identityKey;

        CompiledModel(
                BbmodelData.Mesh mesh,
                Map<Integer, TextureMeta> textures,
                Identifier fallbackTextureId,
                boolean hasFlipbook,
                ItemTransforms itemTransforms,
                String identityKey) {
            this.mesh = mesh;
            this.textures = textures;
            this.fallbackTexture = new TextureMeta(fallbackTextureId, 1, 0L, false);
            this.hasFlipbook = hasFlipbook;
            this.itemTransforms = itemTransforms;
            this.identityKey = identityKey;
            Vector3fc[] corners =
                    new Vector3fc[] {
                        new Vector3f(mesh.minX(), mesh.minY(), mesh.minZ()),
                        new Vector3f(mesh.maxX(), mesh.maxY(), mesh.maxZ())
                    };
            this.extentsSupplier = () -> corners;
        }
    }

    private static final SpecialModelRenderer<RenderArg> RENDERER =
            new SpecialModelRenderer<>() {
                @Override
                public void submit(
                        RenderArg arg,
                        PoseStack poseStack,
                        SubmitNodeCollector collector,
                        int light,
                        int overlay,
                        boolean hasFoil,
                        int outlineColor) {
                    if (arg == null || arg.model == null) return;
                    long nowMs = System.currentTimeMillis();
                    poseStack.pushPose();
                    float s = arg.scale;
                    if (Math.abs(s - 1.0f) > 0.001f) {
                        poseStack.translate(0.5f, 0.5f, 0.5f);
                        poseStack.scale(s, s, s);
                        poseStack.translate(-0.5f, -0.5f, -0.5f);
                    }
                    if (arg.clip == null) {
                        submitQuads(
                                arg.model,
                                arg.model.mesh.quadsByTexture(),
                                poseStack,
                                collector,
                                light,
                                overlay,
                                hasFoil,
                                nowMs);
                    } else {
                        double rawSec = (nowMs / 1000.0) * arg.animSpeed;
                        double animTime = BbmodelAnimation.wrapTime(arg.clip, rawSec);
                        for (var root : arg.model.mesh.rootBones()) {
                            submitBone(
                                    arg.model, root, arg.clip, animTime, poseStack, collector,
                                    light, overlay, hasFoil, nowMs);
                        }
                    }
                    poseStack.popPose();
                }

                private void submitBone(
                        CompiledModel model,
                        BbmodelData.BoneNode bone,
                        BbmodelAnimation.Clip clip,
                        double animTime,
                        PoseStack poseStack,
                        SubmitNodeCollector collector,
                        int light,
                        int overlay,
                        boolean hasFoil,
                        long nowMs) {
                    poseStack.pushPose();
                    var p = BbmodelAnimation.sampleBone(clip, bone.uuid(), bone.name(), animTime);
                    float rx = bone.restRx() + p.rx();
                    float ry = bone.restRy() + p.ry();
                    float rz = bone.restRz() + p.rz();
                    boolean hasPivot =
                            bone.pivotX() != 0f || bone.pivotY() != 0f || bone.pivotZ() != 0f;
                    boolean hasRot = rx != 0f || ry != 0f || rz != 0f;
                    boolean hasPos = p.px() != 0f || p.py() != 0f || p.pz() != 0f;
                    boolean hasScale = p.sx() != 1f || p.sy() != 1f || p.sz() != 1f;

                    if (hasPos || hasRot || hasScale) {
                        poseStack.translate(
                                bone.pivotX() + p.px() / 16f,
                                bone.pivotY() + p.py() / 16f,
                                bone.pivotZ() + p.pz() / 16f);
                        if (hasRot) {
                            var q =
                                    new Quaternionf()
                                            .rotateZ(rz * DEG_TO_RAD)
                                            .rotateY(ry * DEG_TO_RAD)
                                            .rotateX(rx * DEG_TO_RAD);
                            poseStack.rotate(q);
                        }
                        if (hasScale) {
                            poseStack.scale(p.sx(), p.sy(), p.sz());
                        }
                        if (hasPivot) {
                            poseStack.translate(-bone.pivotX(), -bone.pivotY(), -bone.pivotZ());
                        }
                    }

                    if (!bone.localQuadsByTexture().isEmpty()) {
                        submitQuads(
                                model,
                                bone.localQuadsByTexture(),
                                poseStack,
                                collector,
                                light,
                                overlay,
                                hasFoil,
                                nowMs);
                    }
                    for (var child : bone.children()) {
                        submitBone(
                                model, child, clip, animTime, poseStack, collector, light, overlay,
                                hasFoil, nowMs);
                    }
                    poseStack.popPose();
                }

                private void submitQuads(
                        CompiledModel model,
                        Map<Integer, List<BbmodelData.Quad>> byTex,
                        PoseStack poseStack,
                        SubmitNodeCollector collector,
                        int light,
                        int overlay,
                        boolean hasFoil,
                        long nowMs) {
                    for (var entry : byTex.entrySet()) {
                        var quads = entry.getValue();
                        if (quads.isEmpty()) continue;
                        TextureMeta meta =
                                model.textures.getOrDefault(entry.getKey(), model.fallbackTexture);
                        RenderType rt =
                                meta.translucent()
                                        ? (hasFoil
                                                ? RenderTypes.itemTranslucentGlint(meta.id())
                                                : RenderTypes.entityTranslucent(meta.id()))
                                        : (hasFoil
                                                ? RenderTypes.itemCutoutGlint(meta.id())
                                                : RenderTypes.entityCutout(meta.id()));
                        collector.submitCustomGeometry(
                                poseStack,
                                rt,
                                (pose, consumer) -> {
                                    for (var q : quads) {
                                        consumer.addVertex(pose, q.x0(), q.y0(), q.z0())
                                                .setColor(0xFFFFFFFF)
                                                .setUv(q.u0(), meta.mapV(q.v0(), nowMs))
                                                .setOverlay(overlay)
                                                .setLight(light)
                                                .setNormal(pose, q.nx(), q.ny(), q.nz());
                                        consumer.addVertex(pose, q.x1(), q.y1(), q.z1())
                                                .setColor(0xFFFFFFFF)
                                                .setUv(q.u1(), meta.mapV(q.v1(), nowMs))
                                                .setOverlay(overlay)
                                                .setLight(light)
                                                .setNormal(pose, q.nx(), q.ny(), q.nz());
                                        consumer.addVertex(pose, q.x2(), q.y2(), q.z2())
                                                .setColor(0xFFFFFFFF)
                                                .setUv(q.u2(), meta.mapV(q.v2(), nowMs))
                                                .setOverlay(overlay)
                                                .setLight(light)
                                                .setNormal(pose, q.nx(), q.ny(), q.nz());
                                        consumer.addVertex(pose, q.x3(), q.y3(), q.z3())
                                                .setColor(0xFFFFFFFF)
                                                .setUv(q.u3(), meta.mapV(q.v3(), nowMs))
                                                .setOverlay(overlay)
                                                .setLight(light)
                                                .setNormal(pose, q.nx(), q.ny(), q.nz());
                                    }
                                });
                    }
                }

                @Override
                public void getExtents(Consumer<Vector3fc> consumer) {}

                @Override
                public RenderArg extractArgument(ItemStack stack) {
                    return null;
                }
            };

    private static final Map<String, CompiledModel> loadedModels = new HashMap<>();
    private static final Set<String> failedModels = new HashSet<>();
    private static final Map<Identifier, DynamicTexture> registeredTextures = new HashMap<>();
    private static DynamicTexture whiteTexture;
    private static List<String> availableCache;
    private static long generation = 1L;

    private BbmodelManager() {}

    public static Path modelsDir() {
        return FabricLoader.getInstance().getConfigDir().resolve("lus-models");
    }

    public static void init() {
        try {
            Files.createDirectories(modelsDir());
        } catch (IOException e) {
            LOG.warn("Could not create models directory {}", modelsDir(), e);
        }
        availableCache = null;
    }

    public static void openModelsFolder() {
        Path dir = modelsDir();
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            LOG.warn("Could not create models directory {}", dir, e);
            return;
        }
        CompletableFuture.runAsync(() -> com.mojang.blaze3d.Blaze3D.openUri(dir.toUri()))
                .exceptionally(err -> {
                    LOG.warn("Could not open models folder {}", dir, err);
                    return null;
                });
    }

    public static synchronized List<String> listAvailable() {
        if (availableCache != null) return availableCache;
        Path root = modelsDir().toAbsolutePath().normalize();
        if (!Files.isDirectory(root)) {
            availableCache = List.of();
            return availableCache;
        }
        var found = new ArrayList<String>();
        try (Stream<Path> stream = Files.walk(root, 3)) {
            stream.filter(p ->
                            Files.isRegularFile(p)
                                    && p.getFileName()
                                            .toString()
                                            .toLowerCase(Locale.ROOT)
                                            .endsWith(".bbmodel"))
                    .forEach(p -> {
                        String rel =
                                root.relativize(p.toAbsolutePath().normalize())
                                        .toString()
                                        .replace('\\', '/');
                        String safe = ItemCustomizeConfig.sanitizeBbmodelPath(rel);
                        if (!safe.isEmpty()) found.add(safe);
                    });
        } catch (IOException e) {
            LOG.warn("Could not scan models directory {}", root, e);
        }
        found.sort(Comparator.comparing(s -> s.toLowerCase(Locale.ROOT)));
        availableCache = List.copyOf(found);
        return availableCache;
    }

    public static List<String> listAnimations(String relPath) {
        if (relPath == null || relPath.isBlank()) return List.of();
        var compiled = getOrLoad(relPath);
        if (compiled == null || compiled.mesh.animations().isEmpty()) return List.of();
        var out = new ArrayList<String>(compiled.mesh.animations().size());
        for (var clip : compiled.mesh.animations()) out.add(clip.name());
        return out;
    }

    public static void reload() {
        var mc = Minecraft.getInstance();
        if (mc != null && !mc.isSameThread()) {
            mc.execute(BbmodelManager::reloadOnClientThread);
            return;
        }
        reloadOnClientThread();
    }

    public static void shutdown() {
        var mc = Minecraft.getInstance();
        if (mc != null && !mc.isSameThread()) {
            mc.execute(BbmodelManager::releaseAllTextures);
            return;
        }
        releaseAllTextures();
    }

    private static synchronized void reloadOnClientThread() {
        releaseAllTextures();
        loadedModels.clear();
        failedModels.clear();
        availableCache = null;
        generation++;
    }

    private static synchronized void releaseAllTextures() {
        var mc = Minecraft.getInstance();
        var texManager = mc == null ? null : mc.getTextureManager();
        for (var e : registeredTextures.entrySet()) {
            try {
                if (texManager != null) texManager.release(e.getKey());
                e.getValue().close();
            } catch (Throwable t) {
                LOG.debug("Error releasing bbmodel texture {}", e.getKey(), t);
            }
        }
        registeredTextures.clear();
        if (whiteTexture != null) {
            try {
                if (texManager != null) texManager.release(WHITE_TEX_ID);
                whiteTexture.close();
            } catch (Throwable ignored) {
            }
            whiteTexture = null;
        }
    }

    private static Identifier ensureWhiteTexture() {
        if (whiteTexture == null) {
            var img = new NativeImage(1, 1, false);
            img.setPixelABGR(0, 0, 0xFFFFFFFF);
            whiteTexture = createNearestTexture("LUS bbmodel fallback", img);
            Minecraft.getInstance().getTextureManager().register(WHITE_TEX_ID, whiteTexture);
        }
        return WHITE_TEX_ID;
    }

    private static DynamicTexture createNearestTexture(String label, NativeImage image) {
        return new DynamicTexture(() -> label, image) {
            {
                this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
            }
        };
    }

    public static synchronized CompiledModel getOrLoad(String rawRelPath) {
        String rel = ItemCustomizeConfig.sanitizeBbmodelPath(rawRelPath);
        if (rel.isEmpty()) return null;
        var existing = loadedModels.get(rel);
        if (existing != null) return existing;
        if (failedModels.contains(rel)) return null;

        var mc = Minecraft.getInstance();
        if (mc == null || !mc.isSameThread()) return null;

        Path root = modelsDir().toAbsolutePath().normalize();
        Path file = root.resolve(rel).normalize();
        if (!file.startsWith(root) || !Files.isRegularFile(file)) {
            failedModels.add(rel);
            LOG.warn("Blockbench model not found: {}", rel);
            return null;
        }

        try {
            long size = Files.size(file);
            if (size <= 0 || size > MAX_MODEL_BYTES) {
                failedModels.add(rel);
                LOG.warn("Blockbench model {} has invalid size: {} bytes", rel, size);
                return null;
            }
            String json = Files.readString(file, StandardCharsets.UTF_8);
            BbmodelData.Mesh mesh = BbmodelData.parse(json, file, root);
            if (mesh.quadCount() == 0) {
                failedModels.add(rel);
                LOG.warn("Blockbench model {} produced 0 quads", rel);
                return null;
            }

            Identifier fallbackId = ensureWhiteTexture();
            Map<Integer, TextureMeta> texMeta = new HashMap<>();
            boolean hasFlipbook = false;
            String slug = Integer.toHexString(rel.hashCode()) + "_" + generation;
            for (int i = 0; i < mesh.textures().size(); i++) {
                var entry = mesh.textures().get(i);
                if (entry.pngBytes().length == 0) continue;
                try {
                    NativeImage image = NativeImage.read(entry.pngBytes());
                    int frameCount =
                            computeFlipbookFrames(
                                    image.getWidth(),
                                    image.getHeight(),
                                    entry.uvWidth(),
                                    entry.uvHeight(),
                                    entry.frameTime());
                    long frameTimeMs = frameCount > 1 ? entry.frameTime() * 50L : 0L;
                    if (frameCount > 1) {
                        hasFlipbook = true;
                    }
                    boolean translucent = hasSemiTransparentPixels(image);
                    DynamicTexture dyn =
                            createNearestTexture("LUS bbmodel " + rel + "#" + i, image);
                    Identifier texId =
                            Identifier.fromNamespaceAndPath(
                                    "sanctuary_orbs", "bbmodel/" + slug + "_" + i);
                    mc.getTextureManager().register(texId, dyn);
                    registeredTextures.put(texId, dyn);
                    texMeta.put(i, new TextureMeta(texId, frameCount, frameTimeMs, translucent));
                } catch (Exception e) {
                    LOG.warn("Could not decode texture #{} in {}", i, rel, e);
                }
            }

            var d = mesh.display();
            ItemTransforms transforms =
                    new ItemTransforms(
                            toItemTransform(d.thirdPersonLeft()),
                            toItemTransform(d.thirdPersonRight()),
                            toItemTransform(d.firstPersonLeft()),
                            toItemTransform(d.firstPersonRight()),
                            toItemTransform(d.head()),
                            toItemTransform(d.gui()),
                            toItemTransform(d.ground()),
                            toItemTransform(d.fixed()),
                            toItemTransform(d.fixed()));
            var compiled =
                    new CompiledModel(
                            mesh,
                            Map.copyOf(texMeta),
                            fallbackId,
                            hasFlipbook,
                            transforms,
                            "bbmodel:" + rel + "@" + generation);
            loadedModels.put(rel, compiled);
            LOG.info(
                    "Loaded .bbmodel '{}': {} elements, {} quads, {} textures, {} animations"
                        + " (flipbook={})",
                    rel,
                    mesh.elementCount(),
                    mesh.quadCount(),
                    texMeta.size(),
                    mesh.animations().size(),
                    hasFlipbook);
            return compiled;
        } catch (Exception e) {
            failedModels.add(rel);
            LOG.warn("Failed to load .bbmodel '{}': {}", rel, e.getMessage());
            return null;
        }
    }

    private static ItemTransform toItemTransform(BbmodelData.Transform t) {
        return new ItemTransform(
                new Vector3f(t.rx(), t.ry(), t.rz()),
                new Vector3f(t.tx(), t.ty(), t.tz()),
                new Vector3f(t.sx(), t.sy(), t.sz()));
    }

    public static boolean populate(
            ItemStackRenderState state,
            ItemStack stack,
            ItemDisplayContext ctx,
            ItemCustomizeConfig.Rule rule) {
        if (state == null || stack == null || rule == null || rule.bbmodel.isBlank()) return false;
        if (!rule.bbmodelGui3d && ctx == ItemDisplayContext.GUI) return false;
        CompiledModel compiled = getOrLoad(rule.bbmodel);
        if (compiled == null) return false;

        boolean hasFoil =
                switch (rule.glint) {
                    case FORCE_ON -> true;
                    case FORCE_OFF -> false;
                    case DEFAULT -> ItemCustomize.withoutOverrides(stack::hasFoil);
                };
        var clip = BbmodelAnimation.selectClip(compiled.mesh.animations(), rule.bbmodelAnim);
        if (clip != null || compiled.hasFlipbook) {
            state.setAnimated();
        }

        var layer = state.newLayer();
        layer.setUsesBlockLight(true);
        layer.setItemTransform(compiled.itemTransforms.getTransform(ctx));
        layer.setFoilType(
                hasFoil
                        ? ItemStackRenderState.FoilType.STANDARD
                        : ItemStackRenderState.FoilType.NONE);
        layer.setExtents(compiled.extentsSupplier);
        layer.setupSpecialModel(
                RENDERER, new RenderArg(compiled, rule.bbmodelScale, clip, rule.bbmodelAnimSpeed));
        state.appendModelIdentityElement(
                compiled.identityKey
                        + ":"
                        + rule.bbmodelScale
                        + ":"
                        + (clip == null ? "static" : clip.name())
                        + ":"
                        + rule.bbmodelAnimSpeed);
        return true;
    }
}
