#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
// x: how much white is added
in vec3 Normal;

out vec3 factor;
out float strength;
out float glow;
flat out float jittered;

// ColorModulator: daylight, distance at which the drawn world ends, strength of the added white, whether a shader pack drew the world
void main() {
    vec3 seen = Position + ModelOffset;
    gl_Position = ProjMat * ModelViewMat * vec4(seen, 1.0);
    jittered = ColorModulator.w;
    factor = Color.rgb * 2.0;
    // Color.a is the sky light: in daylight a lamp is hardly noticed.
    glow = Normal.x * ColorModulator.z;
    strength = (1.0 - ColorModulator.x * 0.9 * Color.a) * clamp((ColorModulator.y - length(seen.xz)) / 16.0, 0.0, 1.0);
}
