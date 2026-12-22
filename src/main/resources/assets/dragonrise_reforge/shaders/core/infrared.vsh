#version 150

in vec3 Position;
uniform mat4 ViewProjection;
uniform vec2 Resolution;
uniform vec3 Emitter;
uniform vec3 Endpoint;
uniform float Wide;
uniform float Pulse;
out vec2 flashUV;

void main() {
    // Bound the fragment work to the projected beam. If it crosses the camera
    // plane, let the fragment shader clip it in view space instead.
    vec4 a = ViewProjection * vec4(Emitter, 1.0);
    flashUV = Position.xy;
    if (Pulse > 0.0) {
        // A small screen-space footprint survives even beyond the far plane.
        float size = clamp(0.022 * Resolution.y + 56.0 / a.w, 12.0, 48.0);
        vec2 corner = a.xy / a.w + Position.xy * (2.0 * size) / Resolution;
        gl_Position = vec4(corner, 0.0, 1.0);
        return;
    }
    vec4 b = ViewProjection * vec4(Endpoint, 1.0);
    float r = Wide > 0.5 ? 0.20 * distance(Emitter, Endpoint) : 0.15;
    vec2 corner = Position.xy;
    if (max(a.w, b.w) < -r) {
        corner = vec2(2.0);
    } else if (min(a.w, b.w) > r) {
        vec2 p = a.xy / a.w;
        vec2 q = b.xy / b.w;
        vec2 scale = abs(vec2(ViewProjection[0][0], ViewProjection[1][1]));
        vec2 ra = (scale + abs(p)) * 0.025 / max(0.001, a.w - 0.025);
        vec2 rb = (scale + abs(q)) * r / (b.w - r);
        vec2 margin = 24.0 / Resolution;
        corner = mix(min(p - ra, q - rb) - margin, max(p + ra, q + rb) + margin, 0.5 + 0.5 * Position.xy);
    }
    gl_Position = vec4(corner, 0.0, 1.0);
}
