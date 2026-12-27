#version 330

in vec3 seen;
in vec3 normal;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    // Fades where the side of the cone is seen edge-on, so that it has no hard outline.
    float edge = dot(normalize(normal), normalize(seen));
    fragColor = vec4(vertexColor.rgb, vertexColor.a * edge * edge);
}
