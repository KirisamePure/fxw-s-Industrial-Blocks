#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec2 UV0;
in vec4 Color;
in vec3 Normal;

out vec3 ray;
out vec3 normal;
out vec2 texCoord;
out vec4 vertexColor;
out float strength;

// Position is relative to the lamp. TextureMat[3]: daylight, distance at which the drawn world ends
void main() {
    vec3 seen = Position + ModelOffset;
    gl_Position = ProjMat * ModelViewMat * vec4(seen, 1.0);
    ray = Position;
    normal = Normal;
    texCoord = UV0;
    vertexColor = vec4(Color.rgb, 1.0);
    // Color.a is the sky light
    strength = (1.0 - TextureMat[3].x * 0.85 * Color.a) * clamp((TextureMat[3].y - length(seen.xz)) / 16.0, 0.0, 1.0);
}
