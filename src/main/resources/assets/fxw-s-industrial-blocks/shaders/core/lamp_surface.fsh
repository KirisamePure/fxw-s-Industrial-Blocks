#version 330

#moj_import <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

in vec3 ray;
// Zero where the lamp is hidden
in vec3 normal;
in vec2 texCoord;
in vec4 vertexColor;
in float strength;

out vec4 fragColor;

// TextureMat[0]: direction of the beam, how fast it widens (0 shines all around)
// TextureMat[1]: radius at the lamp, range, whether there is a second beam at the back, light outside the beams
void main() {
    float distance = length(ray);
    float facing = -dot(normal, ray) / distance;
    float far = distance / TextureMat[1].y;
    float light = sqrt(clamp((facing - 0.05) / 0.95, 0.0, 1.0)) * clamp(1.0 - far * far, 0.0, 1.0);
    if (TextureMat[0].w > 0.0) {
        float along = dot(ray, TextureMat[0].xyz);
        float off = length(ray - TextureMat[0].xyz * along);
        along = TextureMat[1].z > 0.0 ? abs(along) : along;
        off /= TextureMat[1].x + max(along, 0.0) * TextureMat[0].w;
        float edge = along > 0.0 ? clamp(1.0 - off * off, 0.0, 1.0) : 0.0;
        light *= mix(edge * edge * (3.0 - 2.0 * edge), 1.0, TextureMat[1].w);
    } else {
        light *= 1.0 - far;
    }
    vec4 surface = texture(Sampler0, texCoord) * vertexColor;
    if (surface.a < 0.1 || light < 0.004) {
        discard;
    }
    fragColor = vec4(surface.rgb * ColorModulator.rgb, light * strength * ColorModulator.a);
}
