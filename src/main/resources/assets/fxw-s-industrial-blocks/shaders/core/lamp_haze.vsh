#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec3 Normal;

out vec4 vertexColor;
out float soft;

// ColorModulator: how far in front of a surface it fades, -, -, brightness
void main() {
    vec3 seen = Position + ModelOffset;
    gl_Position = ProjMat * ModelViewMat * vec4(seen, 1.0);
    // Fades where the side of the cone is seen edge-on, so that it has no hard outline.
    float edge = dot(normalize(Normal), normalize(seen));
    vertexColor = vec4(Color.rgb, Color.a * edge * edge * ColorModulator.w);
    soft = ColorModulator.x;
}
