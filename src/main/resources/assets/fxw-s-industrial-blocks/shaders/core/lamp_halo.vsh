#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
// Corner
in vec2 UV0;
in vec4 Color;
// Radius and half the length, in parts of 256
in ivec2 UV1;
// x: sky light, y: whether it stands on the ground
in vec3 Normal;

out vec2 at;
out float radius;
out float halfLength;
out float grounded;
out vec4 vertexColor;

// ColorModulator.x: daylight
void main() {
    vec3 seen = Position + ModelOffset;
    vec3 view = normalize(seen);
    vec3 side = cross(view, vec3(0.0, 1.0, 0.0));
    side = length(side) < 0.01 ? vec3(1.0, 0.0, 0.0) : normalize(side);
    vec3 up = cross(side, view);
    radius = float(UV1.x) / 256.0;
    // A column seen from above is short.
    float len = float(UV1.y) / 256.0;
    halfLength = len * abs(up.y);
    at = UV0 * vec2(radius, radius + halfLength);
    // Leans like the column and is in front of it, or it would cut through the column.
    float front = 0.3 / max(length(view.xz), 0.3);
    float lean = len > 0.0 ? view.y / max(up.y, 0.3) * at.y : 0.0;
    seen += view * (lean - min(front, length(seen) * 0.5));
    gl_Position = ProjMat * ModelViewMat * vec4(seen + side * at.x + up * at.y, 1.0);
    grounded = Normal.y;
    vertexColor = vec4(Color.rgb, Color.a * (1.0 - ColorModulator.x * 0.9 * Normal.x));
}
