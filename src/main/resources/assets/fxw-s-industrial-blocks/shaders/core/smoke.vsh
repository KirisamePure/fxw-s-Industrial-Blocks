#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

// Different for each puff: when it starts, and two random numbers
in vec3 Position;
// Corner, and two more random numbers
in vec4 Color;
// Where the vent points
in vec3 Normal;

out vec2 texCoord;
out vec4 vertexColor;

// ColorModulator: brightness of the smoke itself, how dense it is, how fast it thins out, how far it spreads
// TextureMat[0] to [2]: light at the bottom, in the middle and at the top. Then time, how far it is blown, how high it rises
// TextureMat[3]: radius at the start and the end, wind, height of the ceiling
void main() {
    float age = fract(TextureMat[0].w + Position.x);
    float jet = TextureMat[1].w;
    float rise = TextureMat[2].w * (jet > 0.0 ? pow(age, 1.6) : pow(age, 0.75));
    float above = max(rise - TextureMat[3].w, 0.0);
    float size = mix(TextureMat[3].x, TextureMat[3].y, sqrt(age)) * (0.75 + 0.5 * Color.b);
    float turn = Position.y * 6.2831853;
    vec2 side = vec2(cos(turn), sin(turn)) * Position.z * (ColorModulator.w * age + above * 0.8);
    vec3 middle = Normal * (jet > 0.0 ? jet * (1.0 - exp(-4.0 * age)) : 0.0) + vec3(side.x, rise - above, side.y)
            + vec3(0.8, 0.0, 0.6) * TextureMat[3].z * age * age;
    vec3 seen = middle + ModelOffset;

    float alpha = ColorModulator.y * smoothstep(0.0, 0.06, age) * pow(1.0 - age, ColorModulator.z) * (0.7 + 0.6 * Color.a);
    // Puffs right in front of the camera would cover everything and cost the most.
    alpha *= smoothstep(0.4, 1.4, length(seen) / size);
    if (alpha < 0.004) {
        size = 0.0;
    }
    vec2 corner = Color.rg * 2.0 - 1.0;
    float spin = turn + (Color.b - 0.5) * 2.5 * age;
    vec2 turned = vec2(corner.x * cos(spin) - corner.y * sin(spin), corner.x * sin(spin) + corner.y * cos(spin));
    gl_Position = ProjMat * (ModelViewMat * vec4(seen, 1.0) + vec4(turned * size, 0.0, 0.0));

    vec3 light = age < 0.35 ? mix(TextureMat[0].xyz, TextureMat[1].xyz, age / 0.35) : mix(TextureMat[1].xyz, TextureMat[2].xyz, (age - 0.35) / 0.65);
    vertexColor = vec4(light * ColorModulator.x, alpha);
    float kind = floor(Color.a * 3.99);
    texCoord = (Color.rg + vec2(mod(kind, 2.0), floor(kind / 2.0))) / 2.0;
}
