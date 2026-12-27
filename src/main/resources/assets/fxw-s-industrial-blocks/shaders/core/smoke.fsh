#version 330

uniform sampler2D Sampler0;

in vec2 texCoord;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    vec4 puff = texture(Sampler0, texCoord);
    fragColor = vec4(puff.rgb * vertexColor.rgb, puff.a * vertexColor.a);
}
