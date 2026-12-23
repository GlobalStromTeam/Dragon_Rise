#version 120
#define DUST_START 16 // [0 2 4 6 8 10 12 14 16 18 20 22 24 26 28 30 32]
#define DUST_DENSE 54 // [36 38 40 42 44 46 48 50 52 54 56 58 60 64 72 80 96 112 128 160 192 224 256]
varying vec2 uv;
uniform sampler2D colortex0;
uniform sampler2D depthtex0;
uniform mat4 gbufferProjectionInverse;
uniform mat4 gbufferModelViewInverse;
uniform vec3 cameraPosition;
uniform vec3 fogColor;
uniform int isEyeInWater;
uniform float sunAngle;
uniform ivec2 eyeBrightnessSmooth;
uniform float rainStrength;

// Distance in blocks. Sample air density along the view ray so a ridge
// above the dust layer keeps its silhouette against the valley floor.
float layer(float y){
    return 1.0 - smoothstep(74.0, 188.0, y);
}
void main(){
    vec3 scene = texture2D(colortex0, uv).rgb;
    float z = texture2D(depthtex0, uv).r;
    vec4 view = gbufferProjectionInverse * vec4(vec3(uv,z)*2.0-1.0,1.0);
    vec3 ray = mat3(gbufferModelViewInverse) * (view.xyz/view.w);
    float distanceXZ = length(ray.xz);
    float elevation = normalize(ray).y;
    float sky = step(0.9999999,z);
    float day = smoothstep(-0.12,0.22,sin(sunAngle*6.2831853));
    float outdoors = smoothstep(18.0,185.0,float(eyeBrightnessSmooth.y));
    float y = cameraPosition.y;
    float basin = (layer(y)+2.0*layer(y+ray.y*0.5)+layer(y+ray.y))/4.0;
    float start = float(DUST_START);
    float dense = max(start + 1.0, float(DUST_DENSE));
    float column = max(distanceXZ-start,0.0)*smoothstep(start,dense,distanceXZ)*38.0/(dense-start);
    float haze = 1.0-exp(-column*mix(0.004,0.032,basin));
    float horizon = 1.0-smoothstep(0.0,0.58,abs(elevation));
    float veil = mix(haze,0.99*horizon,sky)*outdoors;
    vec3 dust = mix(vec3(0.135,0.145,0.17),vec3(0.81,0.752,0.627),day);
    dust = mix(dust,fogColor,0.12+rainStrength*0.32);
    // Work in display RGB, before dust. Preserve black, night and submerged views.
    if (isEyeInWater == 0 && day > 0.0) {
        float value = max(scene.r,max(scene.g,scene.b));
        float toe = 0.048 * smoothstep(0.0,0.17,value) * (1.0-smoothstep(0.17,0.54,value));
        float shoulder = 0.065 * smoothstep(0.63,1.0,value);
        scene *= 1.0 + day * (toe-shoulder) / max(value,0.001);
    }
    float luma = dot(scene,vec3(0.299,0.587,0.114));
    vec3 dry = mix(scene,vec3(luma),0.20*veil)*vec3(1.015,1.0,0.965);
    vec3 result = mix(mix(scene,dry,smoothstep(start,start+29.0,distanceXZ)*outdoors),dust,veil);
    if(isEyeInWater!=0 || length(ray)<start) result=scene;
    gl_FragData[0] = vec4(result,1.0);
}
