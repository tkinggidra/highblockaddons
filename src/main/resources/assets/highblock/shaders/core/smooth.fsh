#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

// The number of the shape in alpha, as if nothing was in front of it.
uniform sampler2D Shape;
// First step: what I can see of it. Second step: what the first step made.
uniform sampler2D Seen;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

// FlatHighlights puts our own numbers here.
#define SECOND (ColorModulator.x > 0.5)
#define REACH int(ColorModulator.y)

// Decides which pixels belong to the part I can see: those where at least half of the shape around them is visible.
// So holes between leaves close, loose specks go, and the outline runs along whatever is in front.
// First we count along x, then along y. That is much less work than looking at a whole square for every pixel.
void main() {
    ivec2 here = ivec2(gl_FragCoord.xy);
    ivec2 last = textureSize(Shape, 0) - 1;
    float number = texelFetch(Shape, here, 0).a;
    if (SECOND && number == 0.0) {
        fragColor = vec4(0.0);
        return;
    }
    vec2 count = vec2(0.0); // Seen, and all of the shape.
    for (int i = -REACH; i <= REACH; i++) {
        ivec2 at = clamp(here + (SECOND ? ivec2(0, i) : ivec2(i, 0)), ivec2(0), last);
        if (SECOND) count += texelFetch(Seen, at, 0).rg;
        else count += vec2(texelFetch(Seen, at, 0).a > 0.0, texelFetch(Shape, at, 0).a > 0.0);
    }
    if (SECOND) fragColor = vec4(0.0, 0.0, 0.0, count.x * 2.0 >= count.y ? number : 0.0);
    else fragColor = vec4(count / float(2 * REACH + 1), 0.0, 1.0);
}
