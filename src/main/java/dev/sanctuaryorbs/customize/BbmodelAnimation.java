package dev.sanctuaryorbs.customize;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure Blockbench skeletal animation parser, keyframe interpolator (linear, catmullrom, step,
 * bezier), loop-mode wrapper, and safe recursive-descent Molang expression evaluator. Zero
 * Minecraft client/OpenGL dependencies.
 */
public final class BbmodelAnimation {
    public enum LoopMode {
        LOOP,
        ONCE,
        HOLD,
        PING_PONG
    }

    public enum Interp {
        LINEAR,
        CATMULLROM,
        STEP,
        BEZIER
    }

    public record Expr(float constant, String expression) {
        public float eval(double animTime) {
            return expression == null ? constant : evalMolang(expression, animTime);
        }
    }

    public record Vec3Expr(Expr x, Expr y, Expr z) {
        public static final Vec3Expr ZERO =
                new Vec3Expr(new Expr(0f, null), new Expr(0f, null), new Expr(0f, null));
        public static final Vec3Expr ONE =
                new Vec3Expr(new Expr(1f, null), new Expr(1f, null), new Expr(1f, null));
    }

    public record Keyframe(float time, Interp interp, Vec3Expr pre, Vec3Expr post) {}

    public record BoneTrack(
            List<Keyframe> rotation, List<Keyframe> position, List<Keyframe> scale) {}

    public record Clip(
            String name,
            float length,
            LoopMode loop,
            Map<String, BoneTrack> byUuid,
            Map<String, BoneTrack> byNameLower) {
        public BoneTrack trackFor(String uuid, String boneName) {
            if (uuid != null && !uuid.isEmpty()) {
                var hit = byUuid.get(uuid);
                if (hit != null) return hit;
            }
            if (boneName != null && !boneName.isEmpty()) {
                return byNameLower.get(boneName.toLowerCase(Locale.ROOT));
            }
            return null;
        }
    }

    public record PoseSample(
            float rx,
            float ry,
            float rz,
            float px,
            float py,
            float pz,
            float sx,
            float sy,
            float sz) {
        public static final PoseSample IDENTITY =
                new PoseSample(0f, 0f, 0f, 0f, 0f, 0f, 1f, 1f, 1f);
    }

    private BbmodelAnimation() {}

    public static List<Clip> parseAnimations(JsonObject root) {
        if (root == null || !root.has("animations") || !root.get("animations").isJsonArray())
            return List.of();
        var clips = new ArrayList<Clip>();
        for (JsonElement el : root.getAsJsonArray("animations")) {
            if (!el.isJsonObject()) continue;
            JsonObject anim = el.getAsJsonObject();
            String name = str(anim, "name", "anim_" + clips.size());
            float length = (float) num(anim, "length", 0.0);
            LoopMode loop = parseLoopMode(anim.get("loop"));
            float maxTime = 0f;

            Map<String, BoneTrack> byUuid = new HashMap<>();
            Map<String, BoneTrack> byNameLower = new HashMap<>();
            JsonObject animators = obj(anim, "animators");
            if (animators != null) {
                for (var entry : animators.entrySet()) {
                    if (!entry.getValue().isJsonObject()) continue;
                    JsonObject animator = entry.getValue().getAsJsonObject();
                    String boneKey = entry.getKey();
                    String boneName = str(animator, "name", boneKey);

                    var rot = new ArrayList<Keyframe>();
                    var pos = new ArrayList<Keyframe>();
                    var scl = new ArrayList<Keyframe>();

                    // Native Blockbench format: keyframes[] array with channel field
                    if (animator.has("keyframes") && animator.get("keyframes").isJsonArray()) {
                        for (JsonElement kEl : animator.getAsJsonArray("keyframes")) {
                            if (!kEl.isJsonObject()) continue;
                            JsonObject kfObj = kEl.getAsJsonObject();
                            String ch = str(kfObj, "channel", "").toLowerCase(Locale.ROOT);
                            Keyframe kf = parseKeyframe(kfObj, ch.equals("scale") ? 1f : 0f);
                            maxTime = Math.max(maxTime, kf.time());
                            switch (ch) {
                                case "rotation" -> rot.add(kf);
                                case "position" -> pos.add(kf);
                                case "scale" -> scl.add(kf);
                                default -> {}
                            }
                        }
                    }

                    // Alternate Bedrock-style channels: {rotation: [...], position: [...], scale:
                    // [...]}
                    JsonObject channels = obj(animator, "channels");
                    if (channels != null) {
                        maxTime =
                                Math.max(maxTime, parseChannelArray(channels, "rotation", 0f, rot));
                        maxTime =
                                Math.max(maxTime, parseChannelArray(channels, "position", 0f, pos));
                        maxTime = Math.max(maxTime, parseChannelArray(channels, "scale", 1f, scl));
                    }

                    if (rot.isEmpty() && pos.isEmpty() && scl.isEmpty()) continue;
                    var byTime = Comparator.comparingDouble(Keyframe::time);
                    rot.sort(byTime);
                    pos.sort(byTime);
                    scl.sort(byTime);
                    var track = new BoneTrack(List.copyOf(rot), List.copyOf(pos), List.copyOf(scl));
                    byUuid.put(boneKey, track);
                    if (!boneName.isEmpty())
                        byNameLower.putIfAbsent(boneName.toLowerCase(Locale.ROOT), track);
                }
            }
            if (byUuid.isEmpty()) continue;
            if (length <= 0f) length = maxTime;
            clips.add(
                    new Clip(
                            name,
                            Math.max(0f, length),
                            loop,
                            Map.copyOf(byUuid),
                            Map.copyOf(byNameLower)));
        }
        return List.copyOf(clips);
    }

    private static float parseChannelArray(
            JsonObject channels, String name, float def, List<Keyframe> out) {
        if (!channels.has(name) || !channels.get(name).isJsonArray()) return 0f;
        float maxT = 0f;
        for (JsonElement el : channels.getAsJsonArray(name)) {
            if (!el.isJsonObject()) continue;
            Keyframe kf = parseKeyframe(el.getAsJsonObject(), def);
            maxT = Math.max(maxT, kf.time());
            out.add(kf);
        }
        return maxT;
    }

    private static Keyframe parseKeyframe(JsonObject kfObj, float def) {
        float time = (float) Math.max(0.0, num(kfObj, "time", 0.0));
        Interp interp = parseInterp(str(kfObj, "interpolation", "linear"));
        Vec3Expr pre = def == 1f ? Vec3Expr.ONE : Vec3Expr.ZERO;
        Vec3Expr post = pre;
        if (kfObj.has("data_points") && kfObj.get("data_points").isJsonArray()) {
            JsonArray dps = kfObj.getAsJsonArray("data_points");
            if (!dps.isEmpty()) {
                pre = parseVec3Expr(dps.get(0), def);
                post = dps.size() >= 2 ? parseVec3Expr(dps.get(1), def) : pre;
            }
        }
        return new Keyframe(time, interp, pre, post);
    }

    private static Vec3Expr parseVec3Expr(JsonElement el, float def) {
        if (el == null) return def == 1f ? Vec3Expr.ONE : Vec3Expr.ZERO;
        if (el.isJsonArray()) {
            JsonArray arr = el.getAsJsonArray();
            return new Vec3Expr(
                    arr.size() > 0 ? parseExpr(arr.get(0), def) : new Expr(def, null),
                    arr.size() > 1 ? parseExpr(arr.get(1), def) : new Expr(def, null),
                    arr.size() > 2 ? parseExpr(arr.get(2), def) : new Expr(def, null));
        }
        if (el.isJsonObject()) {
            JsonObject o = el.getAsJsonObject();
            return new Vec3Expr(
                    parseExpr(o.get("x"), def),
                    parseExpr(o.get("y"), def),
                    parseExpr(o.get("z"), def));
        }
        return def == 1f ? Vec3Expr.ONE : Vec3Expr.ZERO;
    }

    private static Expr parseExpr(JsonElement el, float def) {
        if (el == null || el.isJsonNull()) return new Expr(def, null);
        if (el.isJsonPrimitive()) {
            var p = el.getAsJsonPrimitive();
            if (p.isNumber()) {
                float v = p.getAsFloat();
                return new Expr(Float.isFinite(v) ? v : def, null);
            }
            if (p.isString()) {
                String raw = p.getAsString().trim();
                if (raw.isEmpty()) return new Expr(def, null);
                try {
                    float v = Float.parseFloat(raw);
                    return new Expr(Float.isFinite(v) ? v : def, null);
                } catch (NumberFormatException ignored) {
                    return new Expr(def, raw);
                }
            }
        }
        return new Expr(def, null);
    }

    private static LoopMode parseLoopMode(JsonElement el) {
        if (el == null || el.isJsonNull()) return LoopMode.LOOP;
        if (el.isJsonPrimitive()) {
            var p = el.getAsJsonPrimitive();
            if (p.isBoolean()) return p.getAsBoolean() ? LoopMode.LOOP : LoopMode.ONCE;
            if (p.isString()) {
                return switch (p.getAsString().trim().toLowerCase(Locale.ROOT)) {
                    case "loop", "true" -> LoopMode.LOOP;
                    case "hold", "hold_on_last_frame" -> LoopMode.HOLD;
                    case "ping_pong", "pingpong" -> LoopMode.PING_PONG;
                    case "once", "false" -> LoopMode.ONCE;
                    default -> LoopMode.LOOP;
                };
            }
        }
        return LoopMode.LOOP;
    }

    private static Interp parseInterp(String raw) {
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "catmullrom", "smooth" -> Interp.CATMULLROM;
            case "step" -> Interp.STEP;
            case "bezier" -> Interp.BEZIER;
            default -> Interp.LINEAR;
        };
    }

    public static Clip selectClip(List<Clip> clips, String setting) {
        if (clips == null || clips.isEmpty()) return null;
        if (setting != null && setting.trim().equalsIgnoreCase("none")) return null;
        if (setting != null && !setting.isBlank() && !setting.trim().equalsIgnoreCase("auto")) {
            String target = setting.trim();
            for (var c : clips) {
                if (c.name().equalsIgnoreCase(target)) return c;
            }
        }
        for (var c : clips) {
            if (c.name().toLowerCase(Locale.ROOT).contains("idle")) return c;
        }
        for (var c : clips) {
            if (c.loop() == LoopMode.LOOP) return c;
        }
        return clips.getFirst();
    }

    public static float wrapTime(Clip clip, double rawSec) {
        if (clip == null || clip.length() <= 1e-5f) return 0f;
        double len = clip.length();
        double t = Math.max(0.0, rawSec);
        return switch (clip.loop()) {
            case LOOP -> (float) posMod(t, len);
            case PING_PONG -> {
                double p = posMod(t, len * 2.0);
                yield (float) (p <= len ? p : (len * 2.0 - p));
            }
            case ONCE, HOLD -> (float) Math.min(t, len);
        };
    }

    private static double posMod(double a, double b) {
        double m = a % b;
        return m < 0 ? m + b : m;
    }

    public static PoseSample sampleBone(
            Clip clip, String boneUuid, String boneName, double animTimeSec) {
        if (clip == null) return PoseSample.IDENTITY;
        BoneTrack track = clip.trackFor(boneUuid, boneName);
        if (track == null) return PoseSample.IDENTITY;
        float t = (float) animTimeSec;
        boolean loop = clip.loop() == LoopMode.LOOP;
        float[] r = sampleChannel(track.rotation(), t, animTimeSec, 0f, loop);
        float[] p = sampleChannel(track.position(), t, animTimeSec, 0f, loop);
        float[] s = sampleChannel(track.scale(), t, animTimeSec, 1f, loop);
        return new PoseSample(r[0], r[1], r[2], p[0], p[1], p[2], s[0], s[1], s[2]);
    }

    static float[] sampleChannel(
            List<Keyframe> kfs, float t, double evalTime, float def, boolean loop) {
        if (kfs == null || kfs.isEmpty()) return new float[] {def, def, def};
        int n = kfs.size();
        if (n == 1) return evalVec(kfs.getFirst().post(), evalTime);
        if (t <= kfs.getFirst().time()) return evalVec(kfs.getFirst().pre(), evalTime);
        if (t >= kfs.getLast().time()) return evalVec(kfs.getLast().post(), evalTime);

        int idx = 0;
        for (int i = 0; i < n - 1; i++) {
            if (t >= kfs.get(i).time() && t <= kfs.get(i + 1).time()) {
                idx = i;
                break;
            }
        }
        Keyframe a = kfs.get(idx);
        Keyframe b = kfs.get(idx + 1);
        float span = b.time() - a.time();
        if (span <= 1e-6f || a.interp() == Interp.STEP) {
            return evalVec(a.post(), evalTime);
        }
        float u = Math.clamp((t - a.time()) / span, 0f, 1f);
        float[] p1 = evalVec(a.post(), evalTime);
        float[] p2 = evalVec(b.pre(), evalTime);

        if (a.interp() == Interp.CATMULLROM) {
            Keyframe k0 = idx > 0 ? kfs.get(idx - 1) : (loop ? kfs.get(n - 1) : a);
            Keyframe k3 = idx + 2 < n ? kfs.get(idx + 2) : (loop ? kfs.get(0) : b);
            float[] p0 = evalVec(k0.post(), evalTime);
            float[] p3 = evalVec(k3.pre(), evalTime);
            return new float[] {
                catmullRom(p0[0], p1[0], p2[0], p3[0], u),
                catmullRom(p0[1], p1[1], p2[1], p3[1], u),
                catmullRom(p0[2], p1[2], p2[2], p3[2], u)
            };
        }
        if (a.interp() == Interp.BEZIER) {
            u = u * u * (3f - 2f * u);
        }
        return new float[] {
            p1[0] + (p2[0] - p1[0]) * u, p1[1] + (p2[1] - p1[1]) * u, p1[2] + (p2[2] - p1[2]) * u
        };
    }

    private static float[] evalVec(Vec3Expr v, double evalTime) {
        return new float[] {v.x().eval(evalTime), v.y().eval(evalTime), v.z().eval(evalTime)};
    }

    private static float catmullRom(float p0, float p1, float p2, float p3, float t) {
        float t2 = t * t;
        float t3 = t2 * t;
        return 0.5f
                * ((2f * p1)
                        + (-p0 + p2) * t
                        + (2f * p0 - 5f * p1 + 4f * p2 - p3) * t2
                        + (-p0 + 3f * p1 - 3f * p2 + p3) * t3);
    }

    /** Safe recursive-descent Molang expression evaluator (returns 0 on invalid syntax). */
    public static float evalMolang(String expr, double animTime) {
        if (expr == null || expr.isBlank()) return 0f;
        try {
            var parser = new MolangParser(expr.trim(), animTime);
            double v = parser.parseExpression();
            parser.skipWs();
            if (parser.pos != parser.len || !Double.isFinite(v)) return 0f;
            return (float) v;
        } catch (RuntimeException e) {
            return 0f;
        }
    }

    private static final class MolangParser {
        final String s;
        final int len;
        final double animTime;
        int pos;

        MolangParser(String s, double animTime) {
            this.s = s;
            this.len = s.length();
            this.animTime = animTime;
        }

        void skipWs() {
            while (pos < len && Character.isWhitespace(s.charAt(pos))) pos++;
        }

        boolean eat(char c) {
            skipWs();
            if (pos < len && s.charAt(pos) == c) {
                pos++;
                return true;
            }
            return false;
        }

        double parseExpression() {
            double v = parseTerm();
            while (true) {
                skipWs();
                if (eat('+')) v += parseTerm();
                else if (eat('-')) v -= parseTerm();
                else return v;
            }
        }

        double parseTerm() {
            double v = parsePower();
            while (true) {
                skipWs();
                if (eat('*')) v *= parsePower();
                else if (eat('/')) {
                    double d = parsePower();
                    v = d == 0.0 ? 0.0 : v / d;
                } else if (eat('%')) {
                    double d = parsePower();
                    v = d == 0.0 ? 0.0 : v % d;
                } else {
                    return v;
                }
            }
        }

        double parsePower() {
            double base = parseUnary();
            if (eat('^')) {
                return Math.pow(base, parseUnary());
            }
            return base;
        }

        double parseUnary() {
            if (eat('+')) return parseUnary();
            if (eat('-')) return -parseUnary();
            return parsePrimary();
        }

        double parsePrimary() {
            skipWs();
            if (pos >= len) throw new IllegalArgumentException("Unexpected end");
            if (eat('(')) {
                double v = parseExpression();
                if (!eat(')')) throw new IllegalArgumentException("Missing ')'");
                return v;
            }
            char c = s.charAt(pos);
            if ((c >= '0' && c <= '9') || c == '.') {
                int start = pos;
                while (pos < len
                        && ((s.charAt(pos) >= '0' && s.charAt(pos) <= '9') || s.charAt(pos) == '.'))
                    pos++;
                return Double.parseDouble(s.substring(start, pos));
            }
            if (Character.isLetter(c) || c == '_') {
                int start = pos;
                while (pos < len
                        && (Character.isLetterOrDigit(s.charAt(pos))
                                || s.charAt(pos) == '_'
                                || s.charAt(pos) == '.')) pos++;
                String ident = s.substring(start, pos).toLowerCase(Locale.ROOT);
                skipWs();
                if (eat('(')) {
                    var args = new ArrayList<Double>(3);
                    if (!eat(')')) {
                        do {
                            args.add(parseExpression());
                        } while (eat(','));
                        if (!eat(')')) throw new IllegalArgumentException("Missing ')'");
                    }
                    return evalFunc(ident, args);
                }
                return switch (ident) {
                    case "query.anim_time", "q.anim_time", "anim_time", "time" -> animTime;
                    case "pi", "math.pi" -> Math.PI;
                    default -> 0.0;
                };
            }
            throw new IllegalArgumentException("Unexpected char: " + c);
        }

        private static double arg(List<Double> args, int i) {
            return i < args.size() ? args.get(i) : 0.0;
        }

        private static double evalFunc(String ident, List<Double> args) {
            String fn = ident.startsWith("math.") ? ident.substring(5) : ident;
            return switch (fn) {
                case "sin" -> Math.sin(Math.toRadians(arg(args, 0)));
                case "cos" -> Math.cos(Math.toRadians(arg(args, 0)));
                case "tan" -> Math.tan(Math.toRadians(arg(args, 0)));
                case "abs" -> Math.abs(arg(args, 0));
                case "sqrt" -> Math.sqrt(Math.max(0.0, arg(args, 0)));
                case "floor" -> Math.floor(arg(args, 0));
                case "ceil" -> Math.ceil(arg(args, 0));
                case "round" -> Math.rint(arg(args, 0));
                case "min" -> Math.min(arg(args, 0), arg(args, 1));
                case "max" -> Math.max(arg(args, 0), arg(args, 1));
                case "clamp" -> Math.clamp(arg(args, 0), arg(args, 1), arg(args, 2));
                case "pow" -> Math.pow(arg(args, 0), arg(args, 1));
                case "mod" -> {
                    double d = arg(args, 1);
                    yield d == 0.0 ? 0.0 : arg(args, 0) % d;
                }
                case "lerp" -> arg(args, 0) + (arg(args, 1) - arg(args, 0)) * arg(args, 2);
                case "hermite_blend" -> {
                    double t = Math.clamp(arg(args, 0), 0.0, 1.0);
                    yield t * t * (3.0 - 2.0 * t);
                }
                default -> 0.0;
            };
        }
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
}
