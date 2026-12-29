#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>
#include <minecraft:globals.glsl>

layout(location = 0) in vec3 look;
layout(location = 1) in float sphericalVertexDistance;
layout(location = 2) in float cylindricalVertexDistance;

layout(location = 0) out vec4 fragColor;

// A number from 0 to 1 that looks random, but is always the same for the same place.
float random(vec3 at) {
    at = fract(at * vec3(0.1031, 0.1030, 0.0973));
    at += dot(at, at.yxz + 33.33);
    return fract((at.x + at.y) * at.z);
}

// Soft hills between those numbers.
float hills(vec3 at) {
    vec3 cell = floor(at);
    vec3 in_cell = fract(at);
    vec3 soft = in_cell * in_cell * (3.0 - 2.0 * in_cell);
    float sum = 0.0;
    for (int i = 0; i < 8; i++) {
        vec3 corner = vec3(i & 1, i >> 1 & 1, i >> 2 & 1);
        vec3 near = mix(1.0 - soft, soft, corner);
        sum += random(cell + corner) * near.x * near.y * near.z;
    }
    return sum;
}

float clouds(vec3 at) {
    float sum = 0.0;
    float strength = 0.5;
    for (int i = 0; i < 4; i++) {
        sum += hills(at) * strength;
        at = at * 2.03 + 17.0;
        strength *= 0.5;
    }
    return sum;
}

// One star at most in each cell.
float stars(vec3 at, float amount, float time) {
    vec3 cell = floor(at);
    float chance = random(cell);
    if (chance > amount) return 0.0;
    vec3 middle = vec3(random(cell + 1.7), random(cell + 4.1), random(cell + 8.3)) * 0.6 + 0.2;
    float far = length(fract(at) - middle);
    float twinkle = 0.7 + 0.3 * sin(time * 2.0 + chance * 900.0);
    return smoothstep(0.16, 0.0, far) * twinkle;
}

void main() {
    // GameTime goes from 0 to 1 in 20 minutes.
    float time = GameTime * 1200.0;
    vec3 way = normalize(look);
    vec3 drift = vec3(time * 0.012, time * 0.004, -time * 0.009);

    float bend = clouds(way * 2.2 + drift);
    float cloud = clouds(way * 3.0 + bend * 1.6 - drift);
    float band = smoothstep(0.30, 0.75, cloud);
    float core = smoothstep(0.52, 0.80, clouds(way * 4.5 - bend * 2.0 + drift * 1.5));

    vec3 color = vec3(0.012, 0.008, 0.045);
    color += mix(vec3(0.05, 0.10, 0.42), vec3(0.44, 0.08, 0.52), smoothstep(0.35, 0.65, bend)) * band;
    color += vec3(0.95, 0.42, 0.62) * core * 0.55;
    // The closer stars move faster, which gives it depth.
    color += vec3(0.85, 0.92, 1.00) * stars(way * 26.0 + drift * 2.0, 0.22, time);
    color += vec3(1.00, 0.90, 0.80) * stars(way * 48.0 + drift, 0.20, time) * 0.7;
    fragColor = apply_fog(vec4(color, 1.0), sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
