#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:globals.glsl>
#moj_import <minecraft:chunksection.glsl>

uniform sampler2D Sampler0;

in float sphericalVertexDistance;
in float cylindricalVertexDistance;
in vec4 vertexColor;
in vec2 texCoord0;
in vec3 relPos;
in vec2 localXZ;
in float waterTop;

out vec4 fragColor;

vec4 sampleNearest(sampler2D sampler, vec2 uv, vec2 pixelSize, vec2 du, vec2 dv, vec2 texelScreenSize) {
    vec2 uvTexelCoords = uv / pixelSize;
    vec2 texelCenter = round(uvTexelCoords) - 0.5f;
    vec2 texelOffset = uvTexelCoords - texelCenter;
    texelOffset = (texelOffset - 0.5f) * pixelSize / texelScreenSize + 0.5f;
    texelOffset = clamp(texelOffset, 0.0f, 1.0f);
    uv = (texelCenter + texelOffset) * pixelSize;
    return textureGrad(sampler, uv, du, dv);
}

vec4 sampleNearest(sampler2D source, vec2 uv, vec2 pixelSize) {
    vec2 du = dFdx(uv);
    vec2 dv = dFdy(uv);
    vec2 texelScreenSize = sqrt(du * du + dv * dv);
    return sampleNearest(source, uv, pixelSize, du, dv, texelScreenSize);
}

// Rotated Grid Super-Sampling
vec4 sampleRGSS(sampler2D source, vec2 uv, vec2 pixelSize) {
    vec2 du = dFdx(uv);
    vec2 dv = dFdy(uv);

    vec2 texelScreenSize = sqrt(du * du + dv * dv);
    float maxTexelSize = max(texelScreenSize.x, texelScreenSize.y);

    float minPixelSize = min(pixelSize.x, pixelSize.y);

    float transitionStart = minPixelSize * 1.0;
    float transitionEnd = minPixelSize * 2.0;
    float blendFactor = smoothstep(transitionStart, transitionEnd, maxTexelSize);

    float duLength = length(du);
    float dvLength = length(dv);
    float minDerivative = min(duLength, dvLength);
    float maxDerivative = max(duLength, dvLength);

    float effectiveDerivative = sqrt(minDerivative * maxDerivative);

    float mipLevelExact = max(0.0, log2(effectiveDerivative / minPixelSize));

    float mipLevelLow = floor(mipLevelExact);
    float mipLevelHigh = mipLevelLow + 1.0;
    float mipBlend = fract(mipLevelExact);

    const vec2 offsets[4] = vec2[](
    vec2(0.125, 0.375),
    vec2(-0.125, -0.375),
    vec2(0.375, -0.125),
    vec2(-0.375, 0.125)
    );

    vec4 rgssColorLow = vec4(0.0);
    vec4 rgssColorHigh = vec4(0.0);
    for (int i = 0; i < 4; ++i) {
        vec2 sampleUV = uv + offsets[i] * pixelSize;
        rgssColorLow += textureLod(source, sampleUV, mipLevelLow);
        rgssColorHigh += textureLod(source, sampleUV, mipLevelHigh);
    }
    rgssColorLow *= 0.25;
    rgssColorHigh *= 0.25;

    vec4 rgssColor = mix(rgssColorLow, rgssColorHigh, mipBlend);

    vec4 nearestColor = sampleNearest(source, uv, pixelSize, du, dv, texelScreenSize);

    return mix(nearestColor, rgssColor, blendFactor);
}

// ---------------- XPhysics: реалистичная вода ----------------
const float TAU = 6.2831853;
const vec2 WD[6] = vec2[](vec2(0.95, 0.31), vec2(-0.37, 0.93), vec2(0.71, 0.71),
                          vec2(-0.90, 0.44), vec2(0.20, -0.98), vec2(0.60, -0.80));
const float WK[6] = float[](0.9, 1.5, 2.3, 3.7, 5.9, 8.3);
const float WA[6] = float[](0.060, 0.040, 0.020, 0.010, 0.006, 0.004);
const float WN[6] = float[](600.0, 900.0, 1300.0, 1700.0, 2300.0, 3100.0);

// x = высота, yz = наклон поверхности
vec3 waveField(vec2 p) {
    vec3 r = vec3(0.0);
    for (int i = 0; i < 6; ++i) {
        float ph = dot(WD[i], p) * WK[i] + GameTime * TAU * WN[i];
        float s = sin(ph);
        float c = cos(ph) * WA[i] * WK[i];
        r.x += WA[i] * s;
        r.y += c * WD[i].x;
        r.z += c * WD[i].y;
    }
    return r;
}

vec4 waterColor(vec4 tex) {
    vec2 p = localXZ + vec2(ChunkPosition.xz);
    vec3 wf = waveField(p);
    vec3 n = normalize(vec3(-wf.y * 3.0, 1.0, -wf.z * 3.0));
    vec3 V = normalize(-relPos);

    float lum = clamp(dot(vertexColor.rgb, vec3(0.3333)) * 1.2, 0.05, 1.0);
    vec4 color = tex * vertexColor;

    // Френель: чем более полого смотришь, тем больше вода похожа на зеркало неба
    float ndv = clamp(dot(n, V), 0.0, 1.0);
    float fres = 0.03 + 0.97 * pow(1.0 - ndv, 5.0);
    vec3 sky = mix(vec3(0.42, 0.62, 0.95), FogColor.rgb, 0.45) * lum;
    color.rgb = mix(color.rgb, sky, clamp(fres * 0.9, 0.0, 0.85));

    // блик солнца (или слабый блик луны ночью)
    float a = GameTime * TAU;
    vec3 L = vec3(cos(a), sin(a), 0.18);
    float strength = 1.0;
    if (L.y < 0.0) { L = -L; strength = 0.18; }
    L = normalize(L);
    float spec = pow(max(dot(reflect(-L, n), V), 0.0), 90.0) * strength * smoothstep(0.0, 0.15, L.y);
    color.rgb += vec3(1.0, 0.93, 0.8) * spec * 1.6 * lum;

    // белая пена на гребнях самых больших волн
    float crest = smoothstep(0.085, 0.125, wf.x);
    float sparkle = fract(sin(dot(floor(p * 6.0), vec2(12.9898, 78.233))) * 43758.5453);
    color.rgb = mix(color.rgb, vec3(0.92, 0.97, 1.0) * lum, crest * (0.25 + 0.35 * sparkle));

    // дальше и под углом вода плотнее
    color.a = clamp(color.a + fres * 0.45 + spec, 0.0, 1.0);
    return color;
}

void main() {
    vec4 color;
    if (waterTop > 0.5) {
        color = waterColor(sampleRGSS(Sampler0, texCoord0, 1.0f / TextureSize));
    } else {
        color = (UseRgss == 1 ? sampleRGSS(Sampler0, texCoord0, 1.0f / TextureSize) : sampleNearest(Sampler0, texCoord0, 1.0f / TextureSize)) * vertexColor;
    }
    color = mix(FogColor * vec4(1, 1, 1, color.a), color, ChunkVisibility);
#ifdef ALPHA_CUTOUT
    if (color.a < ALPHA_CUTOUT) {
        discard;
    }
#endif
    fragColor = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
