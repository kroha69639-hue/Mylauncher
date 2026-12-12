#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:globals.glsl>
#moj_import <minecraft:chunksection.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV2;
in vec3 Normal;

uniform sampler2D Sampler2;

out float sphericalVertexDistance;
out float cylindricalVertexDistance;
out vec4 vertexColor;
out vec2 texCoord0;
out vec3 relPos;
out vec2 localXZ;
out float waterTop;

vec4 minecraft_sample_lightmap(sampler2D lightMap, ivec2 uv) {
    return texture(lightMap, clamp((uv / 256.0) + 0.5 / 16.0, vec2(0.5 / 16.0), vec2(15.5 / 16.0)));
}

// XPhysics: волны на воде. Вершины верхней грани воды лежат не на сетке 1/16 блока,
// по этому признаку их отличают от остальных блоков.
const float TAU = 6.2831853;

void main() {
    vec3 local = Position;
    float isWater = 0.0;

    float fy = fract(Position.y * 16.0);
    if (fy > 0.05 && fy < 0.95) {
        vec2 w = Position.xz + vec2(ChunkPosition.xz);
        float p1 = dot(w, vec2(0.95, 0.31)) * 0.9 + GameTime * TAU * 600.0;
        float p2 = dot(w, vec2(-0.37, 0.93)) * 1.5 + GameTime * TAU * 900.0;
        float p3 = dot(w, vec2(0.71, 0.71)) * 2.3 + GameTime * TAU * 1300.0;
        local.y += 0.060 * sin(p1) + 0.040 * sin(p2) + 0.020 * sin(p3);
        if (Normal.y > 0.5) isWater = 1.0;
    }

    vec3 pos = local + (ChunkPosition - CameraBlockPos) + CameraOffset;
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);

    sphericalVertexDistance = fog_spherical_distance(pos);
    cylindricalVertexDistance = fog_cylindrical_distance(pos);
    vertexColor = Color * minecraft_sample_lightmap(Sampler2, UV2);
    texCoord0 = UV0;
    relPos = pos;
    localXZ = Position.xz;
    waterTop = isWater;
}
