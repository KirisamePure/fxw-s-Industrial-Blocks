#version 330

#moj_import <fxw-s-industrial-blocks:flashlight.glsl>

uniform sampler2D SceneSampler;
uniform sampler2D DepthSampler;
uniform sampler2D LightSampler;

in vec2 texCoord;
flat in mat4 toWorld;

out vec4 fragColor;

vec3 position(ivec2 pixel, vec2 size) {
    vec4 at = toWorld * vec4(vec3((vec2(pixel) + 0.5) / size, texelFetch(DepthSampler, pixel, 0).r) * 2.0 - 1.0, 1.0);
    return at.xyz / at.w;
}

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    vec2 size = vec2(textureSize(DepthSampler, 0));
    if (texelFetch(DepthSampler, pixel, 0).r >= 1.0) {
        discard;
    }
    vec3 at = position(pixel, size);
    float away = length(at - Lamp.xyz);
    if (away < World.z || away > Lamp.w) {
        discard;
    }
    // From two neighbours. At edges that is wrong, but the light does not depend much on it.
    vec3 normal = cross(position(pixel + ivec2(1, 0), size) - at, position(pixel + ivec2(0, 1), size) - at);
    normal = dot(normal, normal) > 0.0 ? normalize(normal) : vec3(0.0, 1.0, 0.0);
    normal *= -sign(dot(normal, at));
    float light = flashlight(at, normal) * smoothstep(World.z, World.w, away) * (1.0 - World.x * 0.9) * clamp((World.y - length(at.xz)) / 16.0, 0.0, 1.0);
    if (light < 0.004) {
        discard;
    }
    // What the surface looks like in full light: as it is drawn, without the light it is drawn with
    vec3 drawn = texelFetch(SceneSampler, pixel, 0).rgb;
    vec3 dim = LampColor.a < 0.0 ? vec3(0.2) : texelFetch(LightSampler, ivec2(0, int(LampColor.a)), 0).rgb;
    vec3 surface = drawn / max(dim, 0.04);
    float most = max(surface.r, max(surface.g, surface.b));
    surface *= min(1.0, 0.75 / max(most, 0.001));
    fragColor = vec4(surface * LampColor.rgb * (1.0 - max(drawn.r, max(drawn.g, drawn.b))), light);
}
