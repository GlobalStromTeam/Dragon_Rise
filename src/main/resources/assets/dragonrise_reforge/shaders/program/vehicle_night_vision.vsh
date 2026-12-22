#version 150

in vec4 Position;
uniform mat4 ProjMat;
uniform vec2 OutSize;
uniform sampler2D DiffuseSampler;
uniform sampler2D InfraredSampler;
uniform float EyeProtection;

out vec2 texCoord;
flat out float glare;

// Meter the original scene once per fullscreen vertex, before tint and HUD.
// A weighted area keeps the gain stable when a thin edge crosses the reticle.
float centerGlare() {
    vec2 stepUV = 0.008 * min(OutSize.x, OutSize.y) / OutSize;
    float energy = 0.0;
    float weights = 0.0;
    for (int y = -6; y <= 6; ++y) {
        for (int x = -6; x <= 6; ++x) {
            vec2 p = vec2(x, y);
            float weight = 1.0 / (1.0 + dot(p, p) * 0.32);
            vec2 uv = vec2(0.5) + p * stepUV;
            vec3 rgb = textureLod(DiffuseSampler, uv, 0.0).rgb;
            float ir = textureLod(InfraredSampler, uv, 0.0).r;
            float light = max(dot(rgb, vec3(0.299, 0.587, 0.114)), ir);
            energy += light * light * weight;
            weights += weight;
        }
    }
    return smoothstep(0.12, 0.72, sqrt(energy / weights));
}

void main() {
    vec4 position = ProjMat * vec4(Position.xy, 0.0, 1.0);
    gl_Position = vec4(position.xy, 0.2, 1.0);
    texCoord = Position.xy / OutSize;
    glare = EyeProtection > 0.5 ? centerGlare() : 0.0;
}
