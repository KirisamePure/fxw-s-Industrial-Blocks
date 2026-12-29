#version 330

#moj_import <minecraft:projection.glsl>

uniform sampler2D DepthSampler;

in vec3 factor;
in float strength;
in float glow;
flat in float jittered;

out vec4 fragColor;

// 1 / distance of what is drawn, which unlike the distance changes evenly across a flat surface.
float drawn(ivec2 to, float scale, float far) {
    ivec2 at = clamp(ivec2(gl_FragCoord.xy) + to, ivec2(0), textureSize(DepthSampler, 0) - 1);
    return (far - (texelFetch(DepthSampler, at, 0).r * 2.0 - 1.0)) * scale;
}

void main() {
    // Only what is really there is tinted: not the holes in a grating, nor the air in front of a slope that moved.
    float here = gl_FragCoord.w;
    vec2 slope = vec2(dFdx(here), dFdy(here));
    float far = length(vec3(ProjMat[0][2], ProjMat[1][2], ProjMat[2][2]));
    float scale = here / (far - (gl_FragCoord.z * 2.0 - 1.0));
    float tolerance = 0.004 * here * here + 4.0e-6;
    float found;
    if (jittered > 0.5) {
        // For their antialiasing many shader packs move the whole picture by up to half a pixel, differently in each
        // frame. The surface has to be found anyway, and edges must not come and go: they fade across the pixels around.
        tolerance += 0.75 * (abs(slope.x) + abs(slope.y));
        found = step(abs(drawn(ivec2(0), scale, far) - here), tolerance) / 3.0;
        found += step(abs(drawn(ivec2(1, 0), scale, far) - here - slope.x), tolerance) / 6.0;
        found += step(abs(drawn(ivec2(-1, 0), scale, far) - here + slope.x), tolerance) / 6.0;
        found += step(abs(drawn(ivec2(0, 1), scale, far) - here - slope.y), tolerance) / 6.0;
        found += step(abs(drawn(ivec2(0, -1), scale, far) - here + slope.y), tolerance) / 6.0;
    } else {
        tolerance += 0.15 * (abs(slope.x) + abs(slope.y));
        found = step(abs(drawn(ivec2(0), scale, far) - here), tolerance);
    }
    if (found == 0.0) {
        discard;
    }
#ifdef GLOW
    fragColor = vec4(0.82, 0.92, 1.0, glow * strength * found);
#else
    fragColor = vec4(mix(vec3(0.5), factor * 0.5, strength * found), 1.0);
#endif
}
