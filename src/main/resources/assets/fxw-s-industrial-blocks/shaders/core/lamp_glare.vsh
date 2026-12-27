#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;

out vec2 at;

// TextureMat[0].x: radius
void main() {
    vec4 middle = ModelViewMat * vec4(ModelOffset, 1.0);
    gl_Position = ProjMat * (middle + vec4(Position.xy * TextureMat[0].x, 0.0, 0.0));
    at = Position.xy;
}
