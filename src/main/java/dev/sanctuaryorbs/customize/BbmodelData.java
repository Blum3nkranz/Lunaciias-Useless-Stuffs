package dev.sanctuaryorbs.customize;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Pure Blockbench (.bbmodel) parser and geometry baker. Zero Minecraft client/OpenGL dependencies
 * so unit tests run fast and deterministically. Supports v4 inline and v5 flat outliner
 * hierarchies, cube elements (per-face UV, box UV, inflate, UV rotation), mesh elements (tris &
 * quads), embedded Base64 / sibling PNG textures, and display transforms.
 */
public final class BbmodelData {
    public record Quad(
            float x0,
            float y0,
            float z0,
            float u0,
            float v0,
            float x1,
            float y1,
            float z1,
            float u1,
            float v1,
            float x2,
            float y2,
            float z2,
            float u2,
            float v2,
            float x3,
            float y3,
            float z3,
            float u3,
            float v3,
            float nx,
            float ny,
            float nz) {}

    public record TextureEntry(
            String name, byte[] pngBytes, int uvWidth, int uvHeight, int frameTime) {}

    public record BoneNode(
            String uuid,
            String name,
            float pivotX,
            float pivotY,
            float pivotZ,
            float restRx,
            float restRy,
            float restRz,
            Map<Integer, List<Quad>> localQuadsByTexture,
            List<BoneNode> children) {}

    public record Transform(
            float rx,
            float ry,
            float rz,
            float tx,
            float ty,
            float tz,
            float sx,
            float sy,
            float sz) {}

    public record DisplaySet(
            Transform thirdPersonRight,
            Transform thirdPersonLeft,
            Transform firstPersonRight,
            Transform firstPersonLeft,
            Transform head,
            Transform gui,
            Transform ground,
            Transform fixed) {}

    public record Mesh(
            String name,
            List<TextureEntry> textures,
            Map<Integer, List<Quad>> quadsByTexture,
            DisplaySet display,
            float minX,
            float minY,
            float minZ,
            float maxX,
            float maxY,
            float maxZ,
            int elementCount,
            int quadCount,
            List<BoneNode> rootBones,
            List<BbmodelAnimation.Clip> animations) {}

    private static final float DEG_TO_RAD = (float) (Math.PI / 180.0);

    public static final DisplaySet DEFAULT_HANDHELD =
            new DisplaySet(
                    new Transform(0f, -90f, 55f, 0f, 4f / 16f, 0.5f / 16f, 0.85f, 0.85f, 0.85f),
                    new Transform(0f, 90f, -55f, 0f, 4f / 16f, 0.5f / 16f, 0.85f, 0.85f, 0.85f),
                    new Transform(
                            0f,
                            -90f,
                            25f,
                            1.13f / 16f,
                            3.2f / 16f,
                            1.13f / 16f,
                            0.68f,
                            0.68f,
                            0.68f),
                    new Transform(
                            0f,
                            90f,
                            -25f,
                            1.13f / 16f,
                            3.2f / 16f,
                            1.13f / 16f,
                            0.68f,
                            0.68f,
                            0.68f),
                    new Transform(0f, 0f, 0f, 0f, 0f, 0f, 1f, 1f, 1f),
                    new Transform(30f, 225f, 0f, 0f, 0f, 0f, 0.625f, 0.625f, 0.625f),
                    new Transform(0f, 0f, 0f, 0f, 3f / 16f, 0f, 0.5f, 0.5f, 0.5f),
                    new Transform(0f, 0f, 0f, 0f, 0f, 0f, 0.75f, 0.75f, 0.75f));

    private BbmodelData() {}

    public static Mesh parse(String jsonText, Path sourceFile) {
        return parse(jsonText, sourceFile, sourceFile == null ? null : sourceFile.getParent());
    }

    public static Mesh parse(String jsonText, Path sourceFile, Path modelsRoot) {
        JsonObject root = JsonParser.parseString(jsonText).getAsJsonObject();
        String name =
                str(
                        root,
                        "name",
                        sourceFile == null ? "model" : sourceFile.getFileName().toString());
        JsonObject meta = obj(root, "meta");
        String modelFormat = meta == null ? "" : str(meta, "model_format", "");
        boolean defaultBoxUv = meta != null && bool(meta, "box_uv", false);
        boolean centerXZ = !modelFormat.equalsIgnoreCase("java_block");

        JsonObject res = obj(root, "resolution");
        int resW = Math.max(1, res == null ? 16 : (int) Math.round(num(res, "width", 16)));
        int resH = Math.max(1, res == null ? 16 : (int) Math.round(num(res, "height", 16)));

        // Textures
        List<TextureEntry> textures = parseTextures(root, resW, resH, sourceFile, modelsRoot);

        // Groups & outliner hierarchy (supports both v5 flat groups[] and v4 inline objects)
        Map<String, JsonObject> groupDefs = new HashMap<>();
        if (root.has("groups") && root.get("groups").isJsonArray()) {
            for (JsonElement el : root.getAsJsonArray("groups")) {
                if (el.isJsonObject()) {
                    JsonObject g = el.getAsJsonObject();
                    String uuid = str(g, "uuid", "");
                    if (!uuid.isEmpty()) groupDefs.put(uuid, g);
                }
            }
        }
        Map<String, Matrix4f> elementMatrices = new HashMap<>();
        Set<String> hiddenElements = new HashSet<>();
        if (root.has("outliner") && root.get("outliner").isJsonArray()) {
            walkOutliner(
                    root.getAsJsonArray("outliner"),
                    groupDefs,
                    new Matrix4f(),
                    true,
                    elementMatrices,
                    hiddenElements);
        }

        // Elements (bake both flattened quads for fast static path and bone-local quads for
        // animation)
        Map<String, JsonObject> elementsByUuid = new LinkedHashMap<>();
        List<JsonObject> orphanElements = new ArrayList<>();
        Map<Integer, List<Quad>> byTexture = new LinkedHashMap<>();
        int elementCount = 0;
        int quadCount = 0;
        float minX = Float.POSITIVE_INFINITY,
                minY = Float.POSITIVE_INFINITY,
                minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY,
                maxY = Float.NEGATIVE_INFINITY,
                maxZ = Float.NEGATIVE_INFINITY;

        if (root.has("elements") && root.get("elements").isJsonArray()) {
            for (JsonElement el : root.getAsJsonArray("elements")) {
                if (!el.isJsonObject()) continue;
                JsonObject e = el.getAsJsonObject();
                String uuid = str(e, "uuid", "");
                if (!uuid.isEmpty() && hiddenElements.contains(uuid)) continue;
                if (!bool(e, "visibility", true)) continue;
                if (!uuid.isEmpty()) elementsByUuid.put(uuid, e);
                else orphanElements.add(e);

                Matrix4f groupMat =
                        (!uuid.isEmpty() && elementMatrices.containsKey(uuid))
                                ? elementMatrices.get(uuid)
                                : new Matrix4f();
                String type = str(e, "type", "cube").toLowerCase(Locale.ROOT);
                List<Map.Entry<Integer, Quad>> emitted = new ArrayList<>();
                if ("mesh".equals(type)) {
                    bakeMeshElement(e, groupMat, textures, resW, resH, centerXZ, emitted);
                } else {
                    bakeCubeElement(
                            e, groupMat, defaultBoxUv, textures, resW, resH, centerXZ, emitted);
                }
                if (!emitted.isEmpty()) {
                    elementCount++;
                    for (var pair : emitted) {
                        Quad q = pair.getValue();
                        byTexture.computeIfAbsent(pair.getKey(), k -> new ArrayList<>()).add(q);
                        quadCount++;
                        minX = Math.min(minX, Math.min(Math.min(q.x0, q.x1), Math.min(q.x2, q.x3)));
                        minY = Math.min(minY, Math.min(Math.min(q.y0, q.y1), Math.min(q.y2, q.y3)));
                        minZ = Math.min(minZ, Math.min(Math.min(q.z0, q.z1), Math.min(q.z2, q.z3)));
                        maxX = Math.max(maxX, Math.max(Math.max(q.x0, q.x1), Math.max(q.x2, q.x3)));
                        maxY = Math.max(maxY, Math.max(Math.max(q.y0, q.y1), Math.max(q.y2, q.y3)));
                        maxZ = Math.max(maxZ, Math.max(Math.max(q.z0, q.z1), Math.max(q.z2, q.z3)));
                    }
                }
            }
        }

        if (quadCount == 0) {
            minX = minY = minZ = 0f;
            maxX = maxY = maxZ = 1f;
        }

        Map<Integer, List<Quad>> immutableQuads = new LinkedHashMap<>();
        for (var entry : byTexture.entrySet()) {
            immutableQuads.put(entry.getKey(), List.copyOf(entry.getValue()));
        }

        // Build bone hierarchy for animated rendering
        List<BoneNode> rootBones =
                buildBoneTree(
                        root.has("outliner") && root.get("outliner").isJsonArray()
                                ? root.getAsJsonArray("outliner")
                                : null,
                        groupDefs,
                        elementsByUuid,
                        orphanElements,
                        hiddenElements,
                        defaultBoxUv,
                        textures,
                        resW,
                        resH,
                        centerXZ);
        List<BbmodelAnimation.Clip> animations = BbmodelAnimation.parseAnimations(root);

        DisplaySet display = parseDisplay(obj(root, "display"));
        return new Mesh(
                name,
                List.copyOf(textures),
                Collections.unmodifiableMap(immutableQuads),
                display,
                minX,
                minY,
                minZ,
                maxX,
                maxY,
                maxZ,
                elementCount,
                quadCount,
                List.copyOf(rootBones),
                animations);
    }

    private static List<TextureEntry> parseTextures(
            JsonObject root, int resW, int resH, Path sourceFile, Path modelsRoot) {
        var list = new ArrayList<TextureEntry>();
        if (!root.has("textures") || !root.get("textures").isJsonArray()) return list;
        Path safeRoot = modelsRoot == null ? null : modelsRoot.toAbsolutePath().normalize();
        for (JsonElement el : root.getAsJsonArray("textures")) {
            if (!el.isJsonObject()) {
                list.add(new TextureEntry("", new byte[0], resW, resH, 0));
                continue;
            }
            JsonObject t = el.getAsJsonObject();
            String texName = str(t, "name", "tex_" + list.size());
            int uvW = Math.max(1, (int) Math.round(num(t, "uv_width", resW)));
            int uvH = Math.max(1, (int) Math.round(num(t, "uv_height", resH)));
            int frameTime = Math.max(0, (int) Math.round(num(t, "frame_time", 0)));
            byte[] png = decodeEmbeddedPng(str(t, "source", ""));
            if (png.length == 0 && sourceFile != null) {
                png = readSiblingTexture(t, sourceFile, safeRoot);
            }
            list.add(new TextureEntry(texName, png, uvW, uvH, frameTime));
        }
        return list;
    }

    private static byte[] decodeEmbeddedPng(String source) {
        if (source == null || source.isEmpty()) return new byte[0];
        if (!source.startsWith("data:image/")) return new byte[0];
        int marker = source.indexOf(";base64,");
        if (marker < 0) return new byte[0];
        String b64 = source.substring(marker + ";base64,".length()).trim();
        if (b64.isEmpty()) return new byte[0];
        try {
            return Base64.getDecoder().decode(b64);
        } catch (IllegalArgumentException e) {
            return new byte[0];
        }
    }

    private static byte[] readSiblingTexture(JsonObject tex, Path sourceFile, Path safeRoot) {
        Path parent = sourceFile.toAbsolutePath().normalize().getParent();
        if (parent == null) return new byte[0];
        for (String key : new String[] {"relative_path", "name"}) {
            String rel = str(tex, key, "").trim();
            if (rel.isEmpty() || rel.contains("\0")) continue;
            if (!rel.toLowerCase(Locale.ROOT).endsWith(".png")) {
                if (key.equals("name")) rel = rel + ".png";
                else continue;
            }
            try {
                Path candidate = parent.resolve(rel.replace('\\', '/')).normalize();
                if (safeRoot != null && !candidate.startsWith(safeRoot)) continue;
                if (Files.isRegularFile(candidate) && Files.size(candidate) <= 16L * 1024 * 1024) {
                    return Files.readAllBytes(candidate);
                }
            } catch (IOException | RuntimeException ignored) {
            }
        }
        return new byte[0];
    }

    private static List<BoneNode> buildBoneTree(
            JsonArray outliner,
            Map<String, JsonObject> groupDefs,
            Map<String, JsonObject> elementsByUuid,
            List<JsonObject> orphanElements,
            Set<String> hiddenElements,
            boolean defaultBoxUv,
            List<TextureEntry> textures,
            int resW,
            int resH,
            boolean centerXZ) {
        Set<String> placed = new HashSet<>();
        Map<Integer, List<Quad>> rootQuads = new LinkedHashMap<>();
        List<BoneNode> rootChildren = new ArrayList<>();
        Matrix4f identity = new Matrix4f();

        if (outliner != null) {
            buildBoneChildren(
                    outliner,
                    groupDefs,
                    elementsByUuid,
                    hiddenElements,
                    placed,
                    defaultBoxUv,
                    textures,
                    resW,
                    resH,
                    centerXZ,
                    identity,
                    rootQuads,
                    rootChildren);
        }
        // Attach any elements not referenced in outliner[]
        for (var e : elementsByUuid.entrySet()) {
            if (!placed.contains(e.getKey())) {
                appendLocalElement(
                        e.getValue(),
                        identity,
                        defaultBoxUv,
                        textures,
                        resW,
                        resH,
                        centerXZ,
                        rootQuads);
            }
        }
        for (var e : orphanElements) {
            appendLocalElement(
                    e, identity, defaultBoxUv, textures, resW, resH, centerXZ, rootQuads);
        }

        if (rootQuads.isEmpty()) {
            return rootChildren;
        }
        Map<Integer, List<Quad>> immRoot = freezeQuads(rootQuads);
        var syntheticRoot =
                new BoneNode("__root__", "__root__", 0f, 0f, 0f, 0f, 0f, 0f, immRoot, List.of());
        var all = new ArrayList<BoneNode>(rootChildren.size() + 1);
        all.add(syntheticRoot);
        all.addAll(rootChildren);
        return all;
    }

    private static void buildBoneChildren(
            JsonArray arr,
            Map<String, JsonObject> groupDefs,
            Map<String, JsonObject> elementsByUuid,
            Set<String> hiddenElements,
            Set<String> placed,
            boolean defaultBoxUv,
            List<TextureEntry> textures,
            int resW,
            int resH,
            boolean centerXZ,
            Matrix4f identity,
            Map<Integer, List<Quad>> parentLocalQuads,
            List<BoneNode> parentChildren) {
        float offsetX = centerXZ ? 8f : 0f;
        float offsetZ = centerXZ ? 8f : 0f;
        for (JsonElement el : arr) {
            if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isString()) {
                String uuid = el.getAsString();
                if (hiddenElements.contains(uuid)) continue;
                JsonObject elem = elementsByUuid.get(uuid);
                if (elem != null) {
                    placed.add(uuid);
                    appendLocalElement(
                            elem,
                            identity,
                            defaultBoxUv,
                            textures,
                            resW,
                            resH,
                            centerXZ,
                            parentLocalQuads);
                }
            } else if (el.isJsonObject()) {
                JsonObject node = el.getAsJsonObject();
                String uuid = str(node, "uuid", "");
                JsonObject def =
                        (!uuid.isEmpty() && groupDefs.containsKey(uuid))
                                ? groupDefs.get(uuid)
                                : node;
                if (!bool(def, "visibility", bool(node, "visibility", true))) continue;
                String name = str(def, "name", str(node, "name", uuid));
                float[] origin = vec3(def, "origin", vec3(node, "origin", 0f, 0f, 0f));
                float[] rot = vec3(def, "rotation", vec3(node, "rotation", 0f, 0f, 0f));
                Map<Integer, List<Quad>> localQuads = new LinkedHashMap<>();
                List<BoneNode> children = new ArrayList<>();
                if (node.has("children") && node.get("children").isJsonArray()) {
                    buildBoneChildren(
                            node.getAsJsonArray("children"),
                            groupDefs,
                            elementsByUuid,
                            hiddenElements,
                            placed,
                            defaultBoxUv,
                            textures,
                            resW,
                            resH,
                            centerXZ,
                            identity,
                            localQuads,
                            children);
                }
                parentChildren.add(
                        new BoneNode(
                                uuid,
                                name,
                                (origin[0] + offsetX) / 16f,
                                origin[1] / 16f,
                                (origin[2] + offsetZ) / 16f,
                                rot[0],
                                rot[1],
                                rot[2],
                                freezeQuads(localQuads),
                                List.copyOf(children)));
            }
        }
    }

    private static void appendLocalElement(
            JsonObject e,
            Matrix4f identity,
            boolean defaultBoxUv,
            List<TextureEntry> textures,
            int resW,
            int resH,
            boolean centerXZ,
            Map<Integer, List<Quad>> target) {
        String type = str(e, "type", "cube").toLowerCase(Locale.ROOT);
        List<Map.Entry<Integer, Quad>> emitted = new ArrayList<>();
        if ("mesh".equals(type)) {
            bakeMeshElement(e, identity, textures, resW, resH, centerXZ, emitted);
        } else {
            bakeCubeElement(e, identity, defaultBoxUv, textures, resW, resH, centerXZ, emitted);
        }
        for (var pair : emitted) {
            target.computeIfAbsent(pair.getKey(), k -> new ArrayList<>()).add(pair.getValue());
        }
    }

    private static Map<Integer, List<Quad>> freezeQuads(Map<Integer, List<Quad>> map) {
        if (map.isEmpty()) return Map.of();
        Map<Integer, List<Quad>> out = new LinkedHashMap<>(map.size() * 2);
        for (var e : map.entrySet()) out.put(e.getKey(), List.copyOf(e.getValue()));
        return Collections.unmodifiableMap(out);
    }

    private static void walkOutliner(
            JsonArray children,
            Map<String, JsonObject> groupDefs,
            Matrix4f parentMat,
            boolean parentVisible,
            Map<String, Matrix4f> elementMatrices,
            Set<String> hiddenElements) {
        for (JsonElement el : children) {
            if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isString()) {
                String id = el.getAsString();
                elementMatrices.put(id, new Matrix4f(parentMat));
                if (!parentVisible) hiddenElements.add(id);
            } else if (el.isJsonObject()) {
                JsonObject node = el.getAsJsonObject();
                String uuid = str(node, "uuid", "");
                // v5 outliner nodes hold only {uuid, children}; transform/visibility live in
                // groups[]
                JsonObject def =
                        (!uuid.isEmpty() && groupDefs.containsKey(uuid))
                                ? groupDefs.get(uuid)
                                : node;
                boolean vis =
                        parentVisible && bool(def, "visibility", bool(node, "visibility", true));
                float[] origin = vec3(def, "origin", vec3(node, "origin", 0f, 0f, 0f));
                float[] rot = vec3(def, "rotation", vec3(node, "rotation", 0f, 0f, 0f));
                Matrix4f local = pivotMatrix(origin, rot);
                Matrix4f combined = new Matrix4f(parentMat).mul(local);
                if (node.has("children") && node.get("children").isJsonArray()) {
                    walkOutliner(
                            node.getAsJsonArray("children"),
                            groupDefs,
                            combined,
                            vis,
                            elementMatrices,
                            hiddenElements);
                }
            }
        }
    }

    private static Matrix4f pivotMatrix(float[] origin, float[] rotDeg) {
        var m = new Matrix4f();
        if (rotDeg[0] == 0f && rotDeg[1] == 0f && rotDeg[2] == 0f) return m;
        m.translate(origin[0], origin[1], origin[2]);
        if (rotDeg[2] != 0f) m.rotateZ(rotDeg[2] * DEG_TO_RAD);
        if (rotDeg[1] != 0f) m.rotateY(rotDeg[1] * DEG_TO_RAD);
        if (rotDeg[0] != 0f) m.rotateX(rotDeg[0] * DEG_TO_RAD);
        m.translate(-origin[0], -origin[1], -origin[2]);
        return m;
    }

    private static void bakeCubeElement(
            JsonObject e,
            Matrix4f groupMat,
            boolean defaultBoxUv,
            List<TextureEntry> textures,
            int resW,
            int resH,
            boolean centerXZ,
            List<Map.Entry<Integer, Quad>> out) {
        float[] from = vec3(e, "from", 0f, 0f, 0f);
        float[] to = vec3(e, "to", 16f, 16f, 16f);
        float inflate = (float) num(e, "inflate", 0.0);
        float x0 = from[0] - inflate, y0 = from[1] - inflate, z0 = from[2] - inflate;
        float x1 = to[0] + inflate, y1 = to[1] + inflate, z1 = to[2] + inflate;

        float[] origin = vec3(e, "origin", 0f, 0f, 0f);
        float[] rot = vec3(e, "rotation", 0f, 0f, 0f);
        Matrix4f mat = new Matrix4f(groupMat).mul(pivotMatrix(origin, rot));

        boolean boxUv = bool(e, "box_uv", defaultBoxUv);
        boolean mirrorUv = bool(e, "mirror_uv", false);
        float[] uvOffset = vec2(e, "uv_offset", 0f, 0f);
        float dx = Math.max(0f, to[0] - from[0]);
        float dy = Math.max(0f, to[1] - from[1]);
        float dz = Math.max(0f, to[2] - from[2]);

        JsonObject faces = obj(e, "faces");
        String[] faceNames = {"north", "south", "east", "west", "up", "down"};
        for (String faceName : faceNames) {
            JsonObject f = faces == null ? null : obj(faces, faceName);
            int texIdx;
            float[] uv;
            int uvRot = 0;

            if (f != null) {
                if (!f.has("texture") || f.get("texture").isJsonNull()) {
                    if (boxUv && !textures.isEmpty()) texIdx = 0;
                    else continue;
                } else {
                    texIdx = (int) Math.round(num(f, "texture", -1));
                    if (texIdx < 0) continue;
                }
                if (boxUv && !hasUvArray(f)) {
                    uv = computeBoxUv(faceName, uvOffset[0], uvOffset[1], dx, dy, dz, mirrorUv);
                } else if (hasUvArray(f)) {
                    uv = vec4(f, "uv");
                } else if (boxUv) {
                    uv = computeBoxUv(faceName, uvOffset[0], uvOffset[1], dx, dy, dz, mirrorUv);
                } else {
                    uv = new float[] {0f, 0f, resW, resH};
                }
                uvRot = (int) Math.round(num(f, "rotation", 0));
            } else if (boxUv && !textures.isEmpty()) {
                texIdx = 0;
                uv = computeBoxUv(faceName, uvOffset[0], uvOffset[1], dx, dy, dz, mirrorUv);
            } else {
                continue;
            }

            float uvW =
                    (texIdx >= 0 && texIdx < textures.size())
                            ? textures.get(texIdx).uvWidth()
                            : resW;
            float uvH =
                    (texIdx >= 0 && texIdx < textures.size())
                            ? textures.get(texIdx).uvHeight()
                            : resH;
            float u1 = uv[0] / uvW, v1 = uv[1] / uvH, u2 = uv[2] / uvW, v2 = uv[3] / uvH;

            // Outward CCW vertex positions per face in Minecraft coordinates (+Y up, +Z south, +X
            // east)
            float[][] corners =
                    switch (faceName) {
                        case "north" ->
                                new float[][] {
                                    {x1, y1, z0}, {x1, y0, z0}, {x0, y0, z0}, {x0, y1, z0}
                                };
                        case "south" ->
                                new float[][] {
                                    {x0, y1, z1}, {x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}
                                };
                        case "east" ->
                                new float[][] {
                                    {x1, y1, z1}, {x1, y0, z1}, {x1, y0, z0}, {x1, y1, z0}
                                };
                        case "west" ->
                                new float[][] {
                                    {x0, y1, z0}, {x0, y0, z0}, {x0, y0, z1}, {x0, y1, z1}
                                };
                        case "up" ->
                                new float[][] {
                                    {x0, y1, z0}, {x0, y1, z1}, {x1, y1, z1}, {x1, y1, z0}
                                };
                        default ->
                                new float[][] {
                                    {x0, y0, z1}, {x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}
                                }; // down
                    };
            float[][] uvs = rotatedUvCorners(u1, v1, u2, v2, uvRot);
            Quad q = buildQuad(corners, uvs, mat, centerXZ);
            out.add(Map.entry(texIdx, q));
        }
    }

    private static float[] computeBoxUv(
            String face, float u, float v, float dx, float dy, float dz, boolean mirror) {
        float w = (float) Math.floor(dx);
        float h = (float) Math.floor(dy);
        float d = (float) Math.floor(dz);
        float[] raw =
                switch (face) {
                    case "east" -> new float[] {u, v + d, u + d, v + d + h};
                    case "north" -> new float[] {u + d, v + d, u + d + w, v + d + h};
                    case "west" -> new float[] {u + d + w, v + d, u + d + w + d, v + d + h};
                    case "south" ->
                            new float[] {u + d + w + d, v + d, u + d + w + d + w, v + d + h};
                    case "up" -> new float[] {u + d + w, v + d, u + d, v};
                    default -> new float[] {u + d + w + w, v, u + d + w, v + d}; // down
                };
        if (mirror) {
            if ("east".equals(face)) {
                raw = new float[] {u + d + w + d, v + d, u + d + w, v + d + h};
            } else if ("west".equals(face)) {
                raw = new float[] {u + d, v + d, u, v + d + h};
            } else {
                raw = new float[] {raw[2], raw[1], raw[0], raw[3]};
            }
        }
        return raw;
    }

    private static float[][] rotatedUvCorners(
            float u1, float v1, float u2, float v2, int rotationDeg) {
        // Base order matches corner order: top-left, bottom-left, bottom-right, top-right
        float[][] base = {{u1, v1}, {u1, v2}, {u2, v2}, {u2, v1}};
        int steps = Math.floorMod(Math.round(rotationDeg / 90f), 4);
        if (steps == 0) return base;
        float[][] rotated = new float[4][2];
        for (int i = 0; i < 4; i++) {
            rotated[i] = base[Math.floorMod(i - steps, 4)];
        }
        return rotated;
    }

    private static void bakeMeshElement(
            JsonObject e,
            Matrix4f groupMat,
            List<TextureEntry> textures,
            int resW,
            int resH,
            boolean centerXZ,
            List<Map.Entry<Integer, Quad>> out) {
        JsonObject verticesObj = obj(e, "vertices");
        JsonObject facesObj = obj(e, "faces");
        if (verticesObj == null || facesObj == null) return;

        float[] origin = vec3(e, "origin", 0f, 0f, 0f);
        float[] rot = vec3(e, "rotation", 0f, 0f, 0f);
        Matrix4f mat = new Matrix4f(groupMat).mul(pivotMatrix(origin, rot));

        Map<String, float[]> verts = new HashMap<>();
        for (var entry : verticesObj.entrySet()) {
            if (entry.getValue().isJsonArray()) {
                float[] local = toFloatArray(entry.getValue().getAsJsonArray(), 3);
                verts.put(
                        entry.getKey(),
                        new float[] {
                            local[0] + origin[0], local[1] + origin[1], local[2] + origin[2]
                        });
            }
        }

        for (var entry : facesObj.entrySet()) {
            if (!entry.getValue().isJsonObject()) continue;
            JsonObject f = entry.getValue().getAsJsonObject();
            if (!f.has("texture") || f.get("texture").isJsonNull()) continue;
            int texIdx = (int) Math.round(num(f, "texture", -1));
            if (texIdx < 0) continue;
            if (!f.has("vertices") || !f.get("vertices").isJsonArray()) continue;
            JsonArray fv = f.getAsJsonArray("vertices");
            if (fv.size() < 3) continue;

            int count = Math.min(4, fv.size());
            float[][] pos = new float[4][3];
            float[][] uvs = new float[4][2];
            JsonObject uvObj = obj(f, "uv");
            float uvW =
                    (texIdx >= 0 && texIdx < textures.size())
                            ? textures.get(texIdx).uvWidth()
                            : resW;
            float uvH =
                    (texIdx >= 0 && texIdx < textures.size())
                            ? textures.get(texIdx).uvHeight()
                            : resH;

            boolean valid = true;
            for (int i = 0; i < count; i++) {
                String vid = fv.get(i).getAsString();
                float[] v = verts.get(vid);
                if (v == null) {
                    valid = false;
                    break;
                }
                pos[i][0] = v[0];
                pos[i][1] = v[1];
                pos[i][2] = v[2];
                if (uvObj != null && uvObj.has(vid) && uvObj.get(vid).isJsonArray()) {
                    float[] rawUv = toFloatArray(uvObj.getAsJsonArray(vid), 2);
                    uvs[i][0] = rawUv[0] / uvW;
                    uvs[i][1] = rawUv[1] / uvH;
                }
            }
            if (!valid) continue;
            if (count == 3) {
                pos[3][0] = pos[2][0];
                pos[3][1] = pos[2][1];
                pos[3][2] = pos[2][2];
                uvs[3][0] = uvs[2][0];
                uvs[3][1] = uvs[2][1];
            } else {
                // Order quad vertices consistently around centroid to avoid bowtie twist
                orderQuad(pos, uvs);
            }
            out.add(Map.entry(texIdx, buildQuad(pos, uvs, mat, centerXZ)));
        }
    }

    private static void orderQuad(float[][] pos, float[][] uvs) {
        // Compute centroid
        float cx = 0f, cy = 0f, cz = 0f;
        for (int i = 0; i < 4; i++) {
            cx += pos[i][0];
            cy += pos[i][1];
            cz += pos[i][2];
        }
        cx *= 0.25f;
        cy *= 0.25f;
        cz *= 0.25f;
        Vector3f e1 =
                new Vector3f(pos[1][0] - pos[0][0], pos[1][1] - pos[0][1], pos[1][2] - pos[0][2]);
        Vector3f e2 =
                new Vector3f(pos[2][0] - pos[0][0], pos[2][1] - pos[0][1], pos[2][2] - pos[0][2]);
        Vector3f n = e1.cross(e2, new Vector3f());
        if (n.lengthSquared() < 1e-8f) return;
        n.normalize();
        Vector3f uAxis = new Vector3f(pos[0][0] - cx, pos[0][1] - cy, pos[0][2] - cz);
        if (uAxis.lengthSquared() < 1e-8f) return;
        uAxis.normalize();
        Vector3f vAxis = n.cross(uAxis, new Vector3f()).normalize();
        Integer[] order = {0, 1, 2, 3};
        double[] angles = new double[4];
        for (int i = 0; i < 4; i++) {
            Vector3f d = new Vector3f(pos[i][0] - cx, pos[i][1] - cy, pos[i][2] - cz);
            angles[i] = Math.atan2(d.dot(vAxis), d.dot(uAxis));
        }
        java.util.Arrays.sort(order, (a, b) -> Double.compare(angles[a], angles[b]));
        float[][] newPos = new float[4][3];
        float[][] newUvs = new float[4][2];
        for (int i = 0; i < 4; i++) {
            newPos[i] = pos[order[i]];
            newUvs[i] = uvs[order[i]];
        }
        System.arraycopy(newPos, 0, pos, 0, 4);
        System.arraycopy(newUvs, 0, uvs, 0, 4);
    }

    private static Quad buildQuad(
            float[][] corners, float[][] uvs, Matrix4f mat, boolean centerXZ) {
        float offsetX = centerXZ ? 8f : 0f;
        float offsetZ = centerXZ ? 8f : 0f;
        Vector3f[] p = new Vector3f[4];
        for (int i = 0; i < 4; i++) {
            p[i] =
                    mat.transformPosition(
                            corners[i][0], corners[i][1], corners[i][2], new Vector3f());
            p[i].x = (p[i].x + offsetX) / 16f;
            p[i].y = p[i].y / 16f;
            p[i].z = (p[i].z + offsetZ) / 16f;
        }
        Vector3f ab = new Vector3f(p[1]).sub(p[0]);
        Vector3f ac = new Vector3f(p[2]).sub(p[0]);
        Vector3f normal = ab.cross(ac, new Vector3f());
        if (normal.lengthSquared() < 1e-10f) {
            normal.set(0f, 1f, 0f);
        } else {
            normal.normalize();
        }
        return new Quad(
                p[0].x, p[0].y, p[0].z, uvs[0][0], uvs[0][1], p[1].x, p[1].y, p[1].z, uvs[1][0],
                uvs[1][1], p[2].x, p[2].y, p[2].z, uvs[2][0], uvs[2][1], p[3].x, p[3].y, p[3].z,
                uvs[3][0], uvs[3][1], normal.x, normal.y, normal.z);
    }

    private static DisplaySet parseDisplay(JsonObject d) {
        if (d == null) return DEFAULT_HANDHELD;
        return new DisplaySet(
                parseTransform(
                        obj(d, "thirdperson_righthand"), DEFAULT_HANDHELD.thirdPersonRight()),
                parseTransform(obj(d, "thirdperson_lefthand"), DEFAULT_HANDHELD.thirdPersonLeft()),
                parseTransform(
                        obj(d, "firstperson_righthand"), DEFAULT_HANDHELD.firstPersonRight()),
                parseTransform(obj(d, "firstperson_lefthand"), DEFAULT_HANDHELD.firstPersonLeft()),
                parseTransform(obj(d, "head"), DEFAULT_HANDHELD.head()),
                parseTransform(obj(d, "gui"), DEFAULT_HANDHELD.gui()),
                parseTransform(obj(d, "ground"), DEFAULT_HANDHELD.ground()),
                parseTransform(obj(d, "fixed"), DEFAULT_HANDHELD.fixed()));
    }

    private static Transform parseTransform(JsonObject o, Transform fallback) {
        if (o == null) return fallback;
        float[] r = vec3(o, "rotation", fallback.rx, fallback.ry, fallback.rz);
        float[] t =
                o.has("translation") && o.get("translation").isJsonArray()
                        ? toFloatArray(o.getAsJsonArray("translation"), 3)
                        : new float[] {fallback.tx * 16f, fallback.ty * 16f, fallback.tz * 16f};
        float[] s = vec3(o, "scale", fallback.sx, fallback.sy, fallback.sz);
        return new Transform(
                r[0],
                r[1],
                r[2],
                Math.clamp(t[0] / 16f, -5f, 5f),
                Math.clamp(t[1] / 16f, -5f, 5f),
                Math.clamp(t[2] / 16f, -5f, 5f),
                Math.clamp(s[0], 0f, 4f),
                Math.clamp(s[1], 0f, 4f),
                Math.clamp(s[2], 0f, 4f));
    }

    private static JsonObject obj(JsonObject parent, String key) {
        return parent != null && parent.has(key) && parent.get(key).isJsonObject()
                ? parent.getAsJsonObject(key)
                : null;
    }

    private static String str(JsonObject parent, String key, String fallback) {
        return parent != null
                        && parent.has(key)
                        && parent.get(key).isJsonPrimitive()
                        && parent.get(key).getAsJsonPrimitive().isString()
                ? parent.get(key).getAsString()
                : fallback;
    }

    private static boolean bool(JsonObject parent, String key, boolean fallback) {
        return parent != null
                        && parent.has(key)
                        && parent.get(key).isJsonPrimitive()
                        && parent.get(key).getAsJsonPrimitive().isBoolean()
                ? parent.get(key).getAsBoolean()
                : fallback;
    }

    private static double num(JsonObject parent, String key, double fallback) {
        if (parent == null || !parent.has(key) || !parent.get(key).isJsonPrimitive())
            return fallback;
        try {
            double v = parent.get(key).getAsDouble();
            return Double.isFinite(v) ? v : fallback;
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private static boolean hasUvArray(JsonObject o) {
        return o != null
                && o.has("uv")
                && o.get("uv").isJsonArray()
                && o.getAsJsonArray("uv").size() >= 4;
    }

    private static float[] vec2(JsonObject o, String key, float dx, float dy) {
        if (o == null || !o.has(key) || !o.get(key).isJsonArray()) return new float[] {dx, dy};
        return toFloatArray(o.getAsJsonArray(key), 2);
    }

    private static float[] vec3(JsonObject o, String key, float dx, float dy, float dz) {
        if (o == null || !o.has(key) || !o.get(key).isJsonArray()) return new float[] {dx, dy, dz};
        return toFloatArray(o.getAsJsonArray(key), 3);
    }

    private static float[] vec3(JsonObject o, String key, float[] fallback) {
        if (o == null || !o.has(key) || !o.get(key).isJsonArray()) return fallback;
        return toFloatArray(o.getAsJsonArray(key), 3);
    }

    private static float[] vec4(JsonObject o, String key) {
        if (o == null || !o.has(key) || !o.get(key).isJsonArray())
            return new float[] {0f, 0f, 16f, 16f};
        return toFloatArray(o.getAsJsonArray(key), 4);
    }

    private static float[] toFloatArray(JsonArray arr, int len) {
        float[] out = new float[len];
        for (int i = 0; i < Math.min(len, arr.size()); i++) {
            try {
                float v = arr.get(i).getAsFloat();
                out[i] = Float.isFinite(v) ? v : 0f;
            } catch (RuntimeException ignored) {
            }
        }
        return out;
    }
}
