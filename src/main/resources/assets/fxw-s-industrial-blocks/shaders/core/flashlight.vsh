#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>
#moj_import <fxw-s-industrial-blocks:flashlight.glsl>

in vec3 Position;
in vec2 UV0;
in vec4 Color;
in vec3 Normal;

out vec3 seen;
out vec3 normal;
out vec2 texCoord;
out vec4 vertexColor;

void main() {
    seen = Position + ModelOffset;
    gl_Position = ProjMat * ModelViewMat * vec4(seen, 1.0);
    normal = Normal;
    texCoord = UV0;
    // Color.a is the sky light: in daylight a flashlight is hardly noticed.
    vertexColor = vec4(Color.rgb, (1.0 - World.x * 0.9 * Color.a) * clamp((World.y - length(seen.xz)) / 16.0, 0.0, 1.0));
}
