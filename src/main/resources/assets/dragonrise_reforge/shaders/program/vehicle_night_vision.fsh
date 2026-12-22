#version 150

uniform sampler2D DiffuseSampler;
uniform sampler2D InfraredSampler;
uniform vec2 OutSize;
uniform vec3 Tint;
uniform float LensCount;
uniform float EyeProtection;
in vec2 texCoord;
flat in float glare;
out vec4 fragColor;

// Measure in pixels to keep the lenses round. Only the multi-tube views
// extend to the edges of the display and darken their uncovered corners.
float lensDistance(vec2 pixel) {
    if (LensCount == 1.0) {
        float radius = (EyeProtection > 0.5 ? 0.48 : 0.40) * min(OutSize.x, OutSize.y);
        return length(pixel) / radius;
    }
    float x = abs(pixel.x);
    float radius;
    float dx;
    if (LensCount == 2.0) {
        // Keep the two inner edges overlapping even on ultrawide screens.
        radius = max(0.516 * OutSize.y, OutSize.x / 3.48);
        dx = abs(x - min(0.25 * OutSize.x, 0.77 * radius));
    } else {
        // Each of the four axes sits at the center of its quarter of the screen.
        radius = max(0.51 * OutSize.y, OutSize.x / 6.2);
        float offset = OutSize.x * 0.125;
        dx = min(abs(x - offset), abs(x - 3.0 * offset));
    }
    return length(vec2(dx, pixel.y)) / radius;
}

void main() {
    vec3 scene = texture(DiffuseSampler, texCoord).rgb;
    float luma = dot(scene, vec3(0.299, 0.587, 0.114));
    // Circular views use the unmodified lightmap. Lower gain and peak output
    // together so even a pure white light source can be attenuated.
    float gain = LensCount > 0.5 ? mix(6.5, 1.25, glare) : 2.4;
    float intensity = gain * luma / (1.0 + (gain - 1.0) * luma);
    float coverage = 1.0;
    if (LensCount > 0.5) {
        float d = lensDistance((texCoord - 0.5) * OutSize);
        intensity *= 1.0 - 0.32 * smoothstep(0.70, 1.0, d);
        coverage = 1.0 - smoothstep(LensCount > 1.0 ? 0.96 : 0.92, 1.0, d);
    }
    // Never add IR to the unfiltered scene. Every beam and halo goes through
    // the same lens coverage, including the feathered edge of the pilot view.
    float ir = texture(InfraredSampler, texCoord).r;
    vec3 phosphor = mix(Tint * intensity, mix(Tint, vec3(1.0), ir * ir * 0.75), ir);
    phosphor *= mix(1.0, 0.55, glare);
    vec3 outside = LensCount > 1.0 ? scene * 0.35 : scene;
    fragColor = vec4(mix(outside, phosphor, coverage), 1.0);
}
