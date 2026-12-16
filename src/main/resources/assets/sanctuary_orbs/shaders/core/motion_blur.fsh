// Adapted from Noryea/motionblur-fabric (GPL-3.0), commit bf73386fe24932b9e09a973fa459be82f2ef1843.
#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D InSampler;
uniform sampler2D HistorySampler;
layout(std140) uniform BlurSettings { float BlendFactor; };
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;
void main() {
    fragColor = mix(texture(InSampler, texCoord), texture(HistorySampler, texCoord), BlendFactor);
    fragColor.a = 1.0;
}
