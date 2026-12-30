// Positions are relative to the camera.
layout(std140) uniform Flashlight {
    // Position, range
    vec4 Lamp;
    // Direction, how fast the cone widens
    vec4 Axis;
    // Colour, sky light where nothing else shines (-1 with a shader pack)
    vec4 LampColor;
    // Daylight, distance at which the drawn world ends, where drawing surfaces ends and making the picture brighter begins
    vec4 World;
    // How far light gets, as seen from the lamp a moment ago. w: size of the grid, 0 without shadows, less if not known
    vec4 GridAxis;
    // w: how strong the light is
    vec4 GridRight;
    vec4 GridUp;
    vec4 GridLamp;
    vec4 Grid[256];
};

const int GRID = 32;

float gridDistance(ivec2 at) {
    at = clamp(at, 0, GRID - 1);
    int i = at.y * GRID + at.x;
    return Grid[i / 4][i % 4];
}

float shadow(vec3 at, float facing) {
    if (GridAxis.w <= 0.0) {
        return GridAxis.w < 0.0 ? 0.0 : 1.0;
    }
    vec3 ray = at - GridLamp.xyz;
    float along = dot(ray, GridAxis.xyz);
    if (along <= 0.0) {
        return 0.0;
    }
    vec2 place = (vec2(dot(ray, GridRight.xyz), dot(ray, GridUp.xyz)) / (along * GridAxis.w) * 0.5 + 0.5) * GRID - 0.5;
    ivec2 cell = ivec2(floor(place));
    vec2 part = place - vec2(cell);
    // The less a surface faces the light, the more its distance changes from one ray to the next.
    float distance = length(ray);
    float reach = distance - 0.3 - 1.5 * distance * (2.0 * GridAxis.w / GRID) / max(facing, 0.03);
    vec4 lit = step(vec4(reach), vec4(gridDistance(cell), gridDistance(cell + ivec2(1, 0)), gridDistance(cell + ivec2(0, 1)), gridDistance(cell + ivec2(1, 1))));
    return mix(mix(lit.x, lit.y, part.x), mix(lit.z, lit.w, part.x), part.y);
}

// How much light falls on a surface: a bright spot in the middle of a wide, softer one
float flashlight(vec3 at, vec3 normal) {
    vec3 ray = at - Lamp.xyz;
    float distance = length(ray);
    float along = dot(ray, Axis.xyz);
    float far = distance / Lamp.w;
    if (along <= 0.0 || far >= 1.0) {
        return 0.0;
    }
    float off = length(ray - Axis.xyz * along) / (along * Axis.w + 0.03);
    if (off >= 1.0) {
        return 0.0;
    }
    float edge = 1.0 - off * off;
    float light = 0.6 * edge * edge * (3.0 - 2.0 * edge) + 0.4 * exp(-7.0 * off * off);
    float facing = clamp(-dot(normal, ray) / distance, 0.0, 1.0);
    float fade = 1.0 - far * far;
    light *= fade * fade * (0.4 + 0.6 * sqrt(facing)) * shadow(at, facing);
    // Strong light gets no brighter than the texture, it fills more of the cone instead.
    return 1.1 * (1.0 - exp(-GridRight.w * light));
}
