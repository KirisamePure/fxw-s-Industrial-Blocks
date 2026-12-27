#version 330

#moj_import <minecraft:projection.glsl>

uniform sampler2D DepthSampler;

in vec3 factor;
in float strength;
in float glow;

out vec4 fragColor;

void main() {
    // Only what is really there is tinted: not the holes in a grating, nor the air in front of a slope that moved.
    float at = 1.0 / gl_FragCoord.w;
    float far = length(vec3(ProjMat[0][2], ProjMat[1][2], ProjMat[2][2]));
    float drawn = at * (far - (gl_FragCoord.z * 2.0 - 1.0)) / (far - (texelFetch(DepthSampler, ivec2(gl_FragCoord.xy), 0).r * 2.0 - 1.0));
    if (abs(drawn - at) > 0.004 + at * at * 4.0e-6 + 0.15 * fwidth(at)) {
        discard;
    }
#ifdef GLOW
    fragColor = vec4(0.82, 0.92, 1.0, glow * strength);
#else
    fragColor = vec4(mix(vec3(0.5), factor * 0.5, strength), 1.0);
#endif
}
