#version 330

#moj_import <minecraft:dynamictransforms.glsl>

in vec2 at;

out vec4 fragColor;

void main() {
    float light = max(1.0 - length(at), 0.0);
    // Paler in the middle, where the filament is
    fragColor = vec4(mix(ColorModulator.rgb, vec3(1.0), 0.5 * smoothstep(0.7, 0.95, light)), ColorModulator.a * light * light * light);
}
