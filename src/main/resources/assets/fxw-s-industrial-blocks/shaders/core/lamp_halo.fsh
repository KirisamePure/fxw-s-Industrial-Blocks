#version 330

in vec2 at;
in float radius;
in float halfLength;
in float grounded;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    float away = length(vec2(at.x, max(abs(at.y) - halfLength, 0.0))) / radius;
    float light = max(1.0 - away, 0.0);
    // Without a hard edge on the ground
    light *= mix(1.0, smoothstep(-0.1, 0.9, at.y + halfLength), grounded);
    fragColor = vec4(vertexColor.rgb, vertexColor.a * light * light * light);
}
