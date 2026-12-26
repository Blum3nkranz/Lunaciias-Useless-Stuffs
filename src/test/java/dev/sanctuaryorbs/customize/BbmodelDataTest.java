package dev.sanctuaryorbs.customize;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BbmodelDataTest {
    @Test
    void parsesV5GroupsCubeBoxUvAndEmbeddedTexture() {
        byte[] fakePng = new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        String b64 = Base64.getEncoder().encodeToString(fakePng);
        String json =
                """
                {
                  "name": "test_blade",
                  "meta": {"format_version": "5.0", "model_format": "free", "box_uv": true},
                  "resolution": {"width": 16, "height": 16},
                  "textures": [{"name": "blade", "uv_width": 32, "uv_height": 32, "source": "data:image/png;base64,%s"}],
                  "groups": [{"uuid": "g1", "origin": [0, 8, 0], "rotation": [0, 90, 0], "visibility": true}],
                  "outliner": [{"uuid": "g1", "children": ["e1"]}],
                  "elements": [{
                    "uuid": "e1",
                    "type": "cube",
                    "from": [0, 0, 0],
                    "to": [4, 8, 2],
                    "origin": [0, 0, 0],
                    "rotation": [0, 0, 0],
                    "uv_offset": [0, 0],
                    "inflate": 0.5,
                    "faces": {
                      "north": {"texture": 0},
                      "south": {"texture": 0},
                      "east": {"texture": 0},
                      "west": {"texture": 0},
                      "up": {"texture": 0},
                      "down": {"texture": 0}
                    }
                  }],
                  "display": {
                    "thirdperson_righthand": {"rotation": [10, 20, 30], "translation": [0, 8, -4], "scale": [1.2, 1.2, 1.2]}
                  }
                }
                """
                        .formatted(b64);

        var mesh = BbmodelData.parse(json, null);
        assertEquals("test_blade", mesh.name());
        assertEquals(1, mesh.elementCount());
        assertEquals(6, mesh.quadCount());
        assertEquals(1, mesh.textures().size());
        assertArrayEquals(fakePng, mesh.textures().getFirst().pngBytes());
        assertEquals(32, mesh.textures().getFirst().uvWidth());

        // Group rotated +90 deg around Y and format is "free" (+8 X/Z centering)
        assertTrue(mesh.maxY() > 0.5f);
        assertTrue(mesh.minX() >= 0.4f && mesh.maxX() <= 0.8f);

        // Display translation converted from pixels to blocks (8 / 16 = 0.5, -4 / 16 = -0.25)
        var tp = mesh.display().thirdPersonRight();
        assertEquals(10f, tp.rx(), 0.001f);
        assertEquals(0.5f, tp.ty(), 0.001f);
        assertEquals(-0.25f, tp.tz(), 0.001f);
        assertEquals(1.2f, tp.sx(), 0.001f);
        // Unspecified GUI slot uses handheld default
        assertEquals(30f, mesh.display().gui().rx(), 0.001f);
    }

    @Test
    void respectsV4HiddenGroupNullFaceAndUvRotation() {
        String json =
                """
                {
                  "meta": {"format_version": "4.9", "model_format": "java_block", "box_uv": false},
                  "resolution": {"width": 16, "height": 16},
                  "textures": [{"name": "t0", "source": ""}],
                  "outliner": [
                    {"uuid": "hidden", "visibility": false, "children": ["c_hidden"]},
                    "c_visible"
                  ],
                  "elements": [
                    {"uuid": "c_hidden", "from": [0,0,0], "to": [16,16,16], "faces": {"north": {"uv": [0,0,16,16], "texture": 0}}},
                    {"uuid": "c_visible", "from": [2,2,2], "to": [14,14,14], "faces": {
                      "north": {"uv": [0,0,16,8], "rotation": 90, "texture": 0},
                      "south": {"uv": [0,0,16,16], "texture": null}
                    }}
                  ]
                }
                """;
        var mesh = BbmodelData.parse(json, null);
        assertEquals(1, mesh.elementCount());
        assertEquals(1, mesh.quadCount());
        var q = mesh.quadsByTexture().get(0).getFirst();
        // java_block format does not add +8 X/Z offset: 2/16 = 0.125, 14/16 = 0.875
        assertEquals(0.125f, mesh.minX(), 0.001f);
        assertEquals(0.875f, mesh.maxX(), 0.001f);
        // With 90 deg UV rotation, corner 0 gets previous corner 3 (u2=1.0, v1=0.0)
        assertEquals(1.0f, q.u0(), 0.001f);
        assertEquals(0.0f, q.v0(), 0.001f);
    }

    @Test
    void parsesMeshElementsWithTrianglesAndQuads() {
        String json =
                """
                {
                  "meta": {"model_format": "java_block"},
                  "resolution": {"width": 16, "height": 16},
                  "textures": [{"name": "m", "source": ""}],
                  "elements": [{
                    "uuid": "m1",
                    "type": "mesh",
                    "origin": [8, 0, 8],
                    "vertices": {
                      "v0": [0, 0, 0],
                      "v1": [4, 0, 0],
                      "v2": [4, 16, 0],
                      "v3": [0, 16, 0]
                    },
                    "faces": {
                      "f_tri": {"vertices": ["v0", "v1", "v2"], "uv": {"v0": [0,0], "v1": [4,0], "v2": [4,16]}, "texture": 0},
                      "f_quad": {"vertices": ["v0", "v1", "v2", "v3"], "uv": {"v0": [0,0], "v1": [4,0], "v2": [4,16], "v3": [0,16]}, "texture": 0}
                    }
                  }]
                }
                """;
        var mesh = BbmodelData.parse(json, null);
        assertEquals(1, mesh.elementCount());
        assertEquals(2, mesh.quadCount());
        assertEquals(0.5f, mesh.minX(), 0.001f);
        assertEquals(0.75f, mesh.maxX(), 0.001f);
        assertEquals(1.0f, mesh.maxY(), 0.001f);
    }

    @Test
    void parsesAnimationsBoneTreeFlipbookAndEvaluatesMolang() {
        String json =
                """
                {
                  "meta": {"format_version": "5.0", "model_format": "free"},
                  "resolution": {"width": 16, "height": 16},
                  "textures": [{"name": "glow", "uv_width": 16, "uv_height": 16, "frame_time": 4, "source": ""}],
                  "groups": [
                    {"uuid": "hilt", "name": "hilt", "origin": [0, 0, 0], "rotation": [0, 0, 0], "visibility": true},
                    {"uuid": "blade", "name": "blade", "origin": [0, 8, 0], "rotation": [0, 0, 0], "visibility": true}
                  ],
                  "outliner": [{"uuid": "hilt", "children": ["e1", {"uuid": "blade", "children": ["e2"]}]}],
                  "elements": [
                    {"uuid": "e1", "from": [-1, 0, -1], "to": [1, 8, 1], "faces": {"north": {"uv": [0,0,2,8], "texture": 0}}},
                    {"uuid": "e2", "from": [-1, 8, -1], "to": [1, 20, 1], "faces": {"north": {"uv": [0,0,2,12], "texture": 0}}}
                  ],
                  "animations": [
                    {
                      "name": "swing",
                      "length": 1.0,
                      "loop": "once",
                      "animators": {
                        "blade": {"name": "blade", "keyframes": [
                          {"channel": "rotation", "time": 0.0, "interpolation": "step", "data_points": [{"x": 0, "y": 0, "z": 0}]},
                          {"channel": "rotation", "time": 1.0, "interpolation": "linear", "data_points": [{"x": 90, "y": 0, "z": 0}]}
                        ]}
                      }
                    },
                    {
                      "name": "idle_float",
                      "length": 2.0,
                      "loop": "loop",
                      "animators": {
                        "blade": {"name": "blade", "keyframes": [
                          {"channel": "position", "time": 0.0, "interpolation": "linear", "data_points": [{"x": 0, "y": "math.sin(query.anim_time * 180) * 15", "z": 0}]},
                          {"channel": "position", "time": 2.0, "interpolation": "linear", "data_points": [{"x": 0, "y": "math.sin(query.anim_time * 180) * 15", "z": 0}]}
                        ],
                        "channels": {
                          "scale": [
                            {"time": 0.0, "interpolation": "catmullrom", "data_points": [{"x": 1, "y": 1, "z": 1}]},
                            {"time": 1.0, "interpolation": "catmullrom", "data_points": [{"x": 2, "y": 2, "z": 2}]},
                            {"time": 2.0, "interpolation": "catmullrom", "data_points": [{"x": 1, "y": 1, "z": 1}]}
                          ]
                        }}
                      }
                    }
                  ]
                }
                """;
        var mesh = BbmodelData.parse(json, null);
        assertEquals(4, mesh.textures().getFirst().frameTime());
        assertEquals(1, mesh.rootBones().size());
        assertEquals("hilt", mesh.rootBones().getFirst().name());
        assertEquals(1, mesh.rootBones().getFirst().children().size());
        assertEquals("blade", mesh.rootBones().getFirst().children().getFirst().name());
        assertEquals(2, mesh.animations().size());

        // Auto-select picks idle_float over swing
        var idle = BbmodelAnimation.selectClip(mesh.animations(), "");
        assertNotNull(idle);
        assertEquals("idle_float", idle.name());
        assertNull(BbmodelAnimation.selectClip(mesh.animations(), "none"));
        assertEquals("swing", BbmodelAnimation.selectClip(mesh.animations(), "swing").name());

        // Step interpolation holds start value until keyframe time
        var swing = BbmodelAnimation.selectClip(mesh.animations(), "swing");
        var midSwing = BbmodelAnimation.sampleBone(swing, "blade", "blade", 0.5);
        assertEquals(0f, midSwing.rx(), 0.001f);

        // Molang evaluation in animated position + catmullrom scale
        var idleHalf = BbmodelAnimation.sampleBone(idle, "blade", "blade", 0.5);
        assertEquals(15f, idleHalf.py(), 0.01f);
        assertTrue(idleHalf.sx() > 1.3f && idleHalf.sx() < 2.2f);

        // Loop wrapping modes
        assertEquals(0.5f, BbmodelAnimation.wrapTime(idle, 2.5), 0.001f);
        var pingPong =
                new BbmodelAnimation.Clip(
                        "pp",
                        2.0f,
                        BbmodelAnimation.LoopMode.PING_PONG,
                        java.util.Map.of(),
                        java.util.Map.of());
        assertEquals(1.5f, BbmodelAnimation.wrapTime(pingPong, 2.5), 0.001f);
        assertEquals(
                2.0f,
                BbmodelAnimation.wrapTime(
                        new BbmodelAnimation.Clip(
                                "h",
                                2.0f,
                                BbmodelAnimation.LoopMode.HOLD,
                                java.util.Map.of(),
                                java.util.Map.of()),
                        5.0),
                0.001f);

        // Direct Molang evaluator checks
        assertEquals(
                15f,
                BbmodelAnimation.evalMolang("Math.sin(query.anim_time * 180) * 15", 0.5),
                0.001f);
        assertEquals(100f, BbmodelAnimation.evalMolang("q.anim_time * 90 + 10", 1.0), 0.001f);
        assertEquals(2f, BbmodelAnimation.evalMolang("math.clamp(5, 0, 2)", 0.0), 0.001f);
        assertEquals(0f, BbmodelAnimation.evalMolang("broken(((", 0.0), 0.001f);
    }

    @Test
    void computesFlipbookFramesWithoutBreakingHighResStaticTextures() {
        // Static 256x256 java_block texture with uv=16x16 and default frame_time=1 must NOT be
        // treated as 16 frames
        assertEquals(1, BbmodelManager.computeFlipbookFrames(256, 256, 16, 16, 1));
        assertEquals(1, BbmodelManager.computeFlipbookFrames(64, 32, 64, 32, 1));
        // Real vertical flipbook sheets
        assertEquals(4, BbmodelManager.computeFlipbookFrames(16, 64, 16, 16, 2));
        assertEquals(4, BbmodelManager.computeFlipbookFrames(64, 256, 16, 16, 2));
        // Non-divisible height or disabled frame_time
        assertEquals(1, BbmodelManager.computeFlipbookFrames(16, 50, 16, 16, 2));
        assertEquals(1, BbmodelManager.computeFlipbookFrames(16, 64, 16, 16, 0));
    }
}
