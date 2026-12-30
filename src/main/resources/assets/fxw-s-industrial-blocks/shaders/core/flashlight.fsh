#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <fxw-s-industrial-blocks:flashlight.glsl>

uniform sampler2D Sampler0;

in vec3 seen;
in vec3 normal;
in vec2 texCoord;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    vec3 ray = seen - Lamp.xyz;
    if (dot(normal, ray) >= 0.0) {
        discard;
    }
    float light = flashlight(seen, normalize(normal)) * vertexColor.a * (1.0 - smoothstep(World.z, World.w, length(ray)));
    vec4 surface = texture(Sampler0, texCoord);
    if (surface.a < 0.1 || light < 0.004) {
        discard;
    }
    fragColor = vec4(surface.rgb * vertexColor.rgb * LampColor.rgb, light);
}
