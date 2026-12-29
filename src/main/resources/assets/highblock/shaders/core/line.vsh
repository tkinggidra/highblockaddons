#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:globals.glsl>
#include <minecraft:projection.glsl>

// FlatHighlights puts our own number here.
#define WIDTH TextureMat[0].x

// Draws a line from the exact middle of the screen to a place in the world, as two triangles. The place is at 0,0,0 of
// ModelViewMat. The middle doesn't go through any camera, so looking around, walking and FOV can't move it.
void main() {
    vec4 place = ProjMat * ModelViewMat * vec4(0.0, 0.0, 0.0, 1.0);
    // Behind me it has no place on the screen, but we still know to which side it is: go there, past the edge.
    vec2 end = place.w > 0.05 ? place.xy / place.w : place.xy;
    float far = max(abs(end.x), abs(end.y));
    if (place.w <= 0.05 || far > 4.0) end *= 4.0 / max(far, 0.0001);

    vec2 pixels = end * ScreenSize / 2.0;
    float size = length(pixels);
    // Right behind the crosshair already: nothing to draw.
    vec2 side = size < 1.0 ? vec2(0.0) : vec2(-pixels.y, pixels.x) / size * WIDTH / ScreenSize;

    const vec2 CORNERS[6] = vec2[](vec2(0, -1), vec2(1, -1), vec2(1, 1), vec2(0, -1), vec2(1, 1), vec2(0, 1));
    vec2 corner = CORNERS[gl_VertexIndex];
    gl_Position = vec4(end * corner.x + side * corner.y, 0.0, 1.0);
}
