#version 330

#moj_import <minecraft:projection.glsl>

uniform sampler2D DepthSampler;

in vec4 vertexColor;
in float soft;

out vec4 fragColor;

void main() {
    float at = 1.0 / gl_FragCoord.w;
    float far = length(vec3(ProjMat[0][2], ProjMat[1][2], ProjMat[2][2]));
    float depth = texelFetch(DepthSampler, ivec2(gl_FragCoord.xy), 0).r;
    if (gl_FragCoord.z > depth) {
        discard;
    }
    float drawn = at * (far - (gl_FragCoord.z * 2.0 - 1.0)) / max(far - (depth * 2.0 - 1.0), 1.0e-7);
    float fade = soft > 0.0 ? smoothstep(0.0, soft, drawn - at) : 1.0;
    fragColor = vec4(vertexColor.rgb, vertexColor.a * fade);
}
