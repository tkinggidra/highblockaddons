#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

// The part of each shape that I can see, made smooth by smooth.fsh. It has the number of the shape in alpha, 0 is nothing.
uniform sampler2D Shape;
// Exactly which pixels I can see.
uniform sampler2D Seen;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

// FlatHighlights puts our own numbers here.
#define FILL ColorModulator
#define EDGE TextureMat[0]
#define WIDTH TextureMat[1].x
#define GLOW TextureMat[1].y

ivec2 last;

float numberAt(ivec2 at) {
    return texelFetch(Shape, clamp(at, ivec2(0), last), 0).a;
}

// How far it is to a pixel that isn't this shape, or that is behind something.
float toTheEnd(ivec2 here, float number) {
    int reach = int(ceil(WIDTH));
    float nearest = WIDTH + 1.0;
    for (int x = -reach; x <= reach; x++) {
        for (int y = -reach; y <= reach; y++) {
            float far = length(vec2(x, y));
            if (far < nearest && numberAt(here + ivec2(x, y)) != number) nearest = far;
        }
    }
    return nearest;
}

void main() {
    ivec2 here = ivec2(gl_FragCoord.xy);
    last = textureSize(Shape, 0) - 1;
    float number = numberAt(here);
    bool seen = texelFetch(Seen, here, 0).a > 0.0;

    if (number > 0.0 || seen) {
        float edge = 0.0;
        if (number > 0.0 && WIDTH > 0.0) edge = 1.0 - smoothstep(WIDTH - 0.5, WIDTH + 0.5, toTheEnd(here, number) - 0.5);
        if (seen) {
            fragColor = mix(FILL, EDGE, edge);
        } else {
            // A leaf in front, inside the outline. It keeps its own colour, but the outline goes on over it.
            if (edge < 0.01) discard;
            fragColor = vec4(EDGE.rgb, EDGE.a * edge);
        }
        return;
    }

    if (GLOW <= 0.0) discard;
    float light = 0.0;
    for (int ring = 1; ring <= 6; ring++) {
        for (int step = 0; step < 16; step++) {
            float angle = (float(step) + 0.5 * float(ring % 2)) * 0.3926991;
            ivec2 at = here + ivec2(round(vec2(cos(angle), sin(angle)) * GLOW * float(ring) / 6.0));
            if (numberAt(at) > 0.0) light += 1.0 - float(ring - 1) / 6.0;
        }
    }
    light = min(light / 20.0, 1.0);
    if (light == 0.0) discard;
    fragColor = vec4(EDGE.rgb, EDGE.a * light * 0.8);
}
