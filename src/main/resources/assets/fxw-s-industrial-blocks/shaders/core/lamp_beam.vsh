#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

// Around the beam, and along it from 0 to 1
in vec3 Position;
in vec4 Color;

out vec3 seen;
out vec3 normal;
out vec4 vertexColor;

// TextureMat[0] to [2]: where the beam ends, at 12 places around it. [3]: radius at the lamp, how fast it widens, range
void main() {
    float place = Color.r * 255.0 / 2.0;
    int one = int(place) % 12;
    int next = (one + 1) % 12;
    float end = mix(TextureMat[one / 4][one % 4], TextureMat[next / 4][next % 4], fract(place));
    float along = Position.z * end;
    seen = vec3(Position.xy * (TextureMat[3].x + along * TextureMat[3].y), along) + ModelOffset;
    normal = vec3(Position.xy, -TextureMat[3].y);
    gl_Position = ProjMat * ModelViewMat * vec4(seen, 1.0);
    vertexColor = ColorModulator;
    vertexColor.a *= pow(1.0 - along / TextureMat[3].z, 2.0);
}
