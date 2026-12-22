#version 150

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform mat4 InverseProjection;
uniform vec2 Resolution;
uniform vec3 Emitter;
uniform vec3 Endpoint;
uniform vec3 HitNormal;
uniform float Wide;
uniform float Hit;
uniform float HasHand;
uniform float Pulse;
in vec2 flashUV;
out vec4 fragColor;

float falloff(float d) {
    return 1.0 - smoothstep(0.0, 1.0, d);
}

void main() {
    vec2 uv = gl_FragCoord.xy / Resolution;
    if (HasHand > 0.5 && texture(Sampler1, uv).r < 1.0) discard;
    float depth = texture(Sampler0, uv).r;
    vec4 h = InverseProjection * vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec3 surface = h.xyz / h.w;
    // An untouched depth pixel is sky, not a wall at the draw distance.
    // Keep actual nearby occluders, including cockpit frames and terrain.
    float visibleDistance = depth >= 1.0 ? 1e6 : length(surface);
    if (Pulse > 0.0) {
        if (length(Emitter) > visibleDistance + 0.17) discard;
        float r = length(flashUV);
        float glow = 1.25 * falloff(r / 0.31) + 0.53 * falloff(r / 0.60) + 0.20 * falloff(r);
        fragColor = vec4(1.0, 1.0, 1.0, Pulse * min(glow, 1.0));
        return;
    }
    vec3 ray = normalize(surface);
    float pixel = 2.0 * abs(InverseProjection[1][1]) / Resolution.y;

    // Closest point on the finite beam to this pixel's line of sight.
    float reach = distance(Endpoint, Emitter);
    vec3 axis = (Endpoint - Emitter) / reach;
    vec3 perp = axis - ray * dot(axis, ray);
    float t = clamp(-dot(Emitter, perp) / max(dot(perp, perp), 1e-9), 0.0, reach);
    vec3 point = Emitter + t * axis;
    float z = dot(point, ray);
    float strength = 0.0;
    if (z > 0.05 && z <= visibleDistance + 0.01) {
        float d = length(point - z * ray);
        float w = max(0.0025, z * pixel * 1.35);
        if (Wide > 0.5) {
            strength = 0.16 * falloff(d / (0.025 + 0.15 * t));
        } else {
            strength = 0.68 * falloff(d / w) + 0.24 * falloff(d / (3.0 * w));
        }
    }

    // A distant illuminator's cone can be much narrower than a pixel.
    float sourceZ = dot(Emitter, ray);
    if (sourceZ > 64.0 && sourceZ <= visibleDistance + 0.05) {
        float radius = length(Emitter - sourceZ * ray) / (sourceZ * pixel);
        strength += smoothstep(64.0, 128.0, sourceZ) * (0.9 * falloff(radius / 2.6) + 0.25 * falloff(radius / 6.0));
    }

    if (Wide > 0.5 && depth < 1.0) {
        // Project onto visible surfaces, so the illuminated patch follows the
        // terrain instead of painting a flat disc over walls or the sky.
        vec3 offset = surface - Emitter;
        float along = dot(offset, axis);
        // Clip the cone against the hit face, not a plane perpendicular to
        // the beam. Otherwise a slanted wall loses half its illuminated area.
        bool inFront = dot(surface - Endpoint, HitNormal) >= -0.04;
        float limit = reach * (1.0 + 0.15 * length(HitNormal));
        if (along > 0.0 && along <= limit + 0.04 && inFront) {
            float d = length(offset - axis * along) / (0.04 + 0.15 * along);
            float light = (0.52 * falloff(d) + 0.35 * falloff(2.2 * d)) * (1.0 - smoothstep(32.0, 64.0, along));
            strength += light;
        }
    } else if (Wide < 0.5 && Hit > 0.5) {
        float endZ = dot(Endpoint, ray);
        if (endZ > 0.05 && endZ <= visibleDistance + 0.05) {
            float radius = max(0.04, endZ * pixel * 3.5);
            float d = length(Endpoint - endZ * ray) / radius;
            strength += 1.5 * falloff(d) + 0.44 * falloff(d / 3.0);
        }
    }
    if (strength < 0.002) discard;
    fragColor = vec4(1.0, 1.0, 1.0, min(strength, 1.0));
}
