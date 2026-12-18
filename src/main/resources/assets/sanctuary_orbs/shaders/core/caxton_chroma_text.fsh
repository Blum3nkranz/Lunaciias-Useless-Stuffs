#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

layout(std140) uniform UnitRangeU {
    float UnitRange;
};

layout(std140) uniform SkyHanniChromaUniforms {
    float chromaSize;
    float timeOffset;
    float saturation;
    int forwardDirection;
};

uniform sampler2D Sampler0;

layout(location = 0) in vec4 vertexColor;
layout(location = 1) in vec2 texCoord0;

layout(location = 0) out vec4 fragColor;

float median(float r, float g, float b) {
    return max(min(r, g), min(max(r, g), b));
}

float screenPxRange(vec2 texCoord) {
    vec2 screenTexSize = vec2(1.0) / fwidth(texCoord);
    return max(0.5 * dot(vec2(UnitRange), screenTexSize), 1.0);
}

float msdf(sampler2D tex, vec2 uv, float distanceFactor) {
    vec3 samp = texture(tex, uv).rgb;
    float sigDist = distanceFactor * (median(samp.r, samp.g, samp.b) - 0.5);
    return clamp(sigDist + 0.5, 0.0, 1.0);
}

float rgb2b(vec3 rgb) {
    return max(max(rgb.r, rgb.g), rgb.b);
}

vec3 hsb2rgb_smooth(vec3 c) {
    vec3 rgb = clamp(abs(mod(c.x * 6.0 + vec3(0.0, 4.0, 2.0), 6.0) - 3.0) - 1.0, 0.0, 1.0);
    rgb = rgb * rgb * (3.0 - 2.0 * rgb);
    return c.z * mix(vec3(1.0), rgb, c.y);
}

void main() {
    float opacity = msdf(Sampler0, texCoord0, screenPxRange(texCoord0));
    vec4 color = vec4(1.0, 1.0, 1.0, opacity) * vertexColor * ColorModulator;
    if (color.a < 0.1) {
        discard;
    }

    float fragCoord = (forwardDirection == 1)
        ? (gl_FragCoord.x - gl_FragCoord.y)
        : (gl_FragCoord.x + gl_FragCoord.y);
    float hue = mod((fragCoord / chromaSize) - timeOffset, 1.0);
    fragColor = vec4(hsb2rgb_smooth(vec3(hue, saturation, rgb2b(color.rgb))), color.a);
}
