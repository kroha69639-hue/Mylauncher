// Воксельный снос — разрушаемый воксельный мир (оригинальная игра).
#include "raylib.h"
#include "raymath.h"
#include "rlgl.h"
#include <vector>
#include <map>
#include <cstdint>
#include <cmath>
#include <cstring>
#include <cstdio>
#include <cstdlib>
#include <algorithm>
#include <string>

typedef uint8_t u8;

// ------------------------------------------------------------------ мир
static const int NX = 224, NY = 112, NZ = 224;
static const float VS = 0.2f;              // размер вокселя, м
static const int CS = 16;                  // размер чанка
static const int CHX = NX / CS, CHY = NY / CS, CHZ = NZ / CS;
static const int NCH = CHX * CHY * CHZ;
static const int GY = 3;                   // верхний слой земли

enum Mat : u8 { M_AIR = 0, M_ASPH, M_GRASS, M_DIRT, M_CONC, M_BRICK, M_WOOD, M_METAL, M_GLASS, M_ROOF, M_WHITE,
                M_CARRED, M_BLACK, M_YELLOW, M_LEAF, M_TRUNK, M_BLUE, M_SIDEW, M_LINE, M_ORANGE, M_DCONC, M_TILE,
                M_GRASS2, M_GREEN, M_LEAF2, M_SKIN, M_COUNT };

static Color PAL[32];
static bool gShaderOn = false;
static float matPattern(u8 m, int x, int y, int z) {
    switch (m) {
    case 5: return (y % 4 == 0 || (x + z + ((y / 4) & 1) * 2) % 4 == 0) ? 0.80f : 1.0f;   // кирпич
    case 6: return ((x + z) % 3 == 0) ? 0.88f : 1.0f;                                     // доски
    case 7: return (x % 3 == 0 || z % 3 == 0) ? 1.12f : 0.96f;                            // рифлёный металл
    case 21: return (x % 5 == 0 || y % 5 == 0 || z % 5 == 0) ? 0.86f : 1.0f;              // плитка
    case 8: return ((x + y + z) % 9 == 0) ? 1.18f : 1.0f;                                 // блик на стекле
    case 4: return (y % 10 == 0) ? 0.9f : 1.0f;                                           // стыки бетона
    default: return 1.0f;
    }
}
static float RESIST[32];

static std::vector<u8> W;
static inline int IDX(int x, int y, int z) { return (y * NZ + z) * NX + x; }
static inline bool inb(int x, int y, int z) { return x >= 0 && y >= 0 && z >= 0 && x < NX && y < NY && z < NZ; }
static inline u8 getv(int x, int y, int z) { return inb(x, y, z) ? W[IDX(x, y, z)] : 0; }
static inline bool solidV(int x, int y, int z) {
    if (y < 0) return true;
    if (x < 0 || z < 0 || x >= NX || z >= NZ) return true;
    if (y >= NY) return false;
    return W[IDX(x, y, z)] != 0;
}
static inline bool solidM(float x, float y, float z) {
    return solidV((int)floorf(x / VS), (int)floorf(y / VS), (int)floorf(z / VS));
}

static uint32_t rngS = 12345;
static inline uint32_t rnd() { rngS = rngS * 1664525u + 1013904223u; return rngS >> 8; }
static inline float rf() { return (rnd() & 0xFFFF) / 65535.0f; }
static inline float rr(float a, float b) { return a + (b - a) * rf(); }
static inline float hash01(int x, int y, int z) {
    uint32_t h = (uint32_t)x * 73856093u ^ (uint32_t)y * 19349663u ^ (uint32_t)z * 83492791u;
    h ^= h >> 13; h *= 0x5bd1e995u; h ^= h >> 15;
    return (h & 0xFFFF) / 65535.0f;
}

static void initPalette() {
    auto s = [](int m, int r, int g, int b, float res) { PAL[m] = Color{(u8)r, (u8)g, (u8)b, 255}; RESIST[m] = res; };
    s(M_ASPH, 66, 68, 74, 0.9f);   s(M_GRASS, 82, 140, 62, 1.15f); s(M_DIRT, 118, 86, 58, 1.1f);
    s(M_CONC, 168, 168, 164, 0.8f); s(M_BRICK, 158, 74, 56, 0.9f);  s(M_WOOD, 160, 112, 64, 1.1f);
    s(M_METAL, 112, 124, 136, 0.62f); s(M_GLASS, 150, 205, 228, 1.5f); s(M_ROOF, 100, 62, 60, 1.0f);
    s(M_WHITE, 228, 226, 218, 1.1f); s(M_CARRED, 196, 40, 40, 0.8f); s(M_BLACK, 34, 34, 36, 1.0f);
    s(M_YELLOW, 236, 196, 44, 1.0f); s(M_LEAF, 52, 116, 52, 1.3f);   s(M_TRUNK, 96, 64, 42, 1.0f);
    s(M_BLUE, 54, 96, 176, 0.9f);   s(M_SIDEW, 186, 182, 170, 0.8f); s(M_LINE, 232, 222, 130, 0.9f);
    s(M_ORANGE, 238, 120, 36, 1.0f); s(M_DCONC, 120, 120, 122, 0.75f); s(M_TILE, 200, 210, 214, 0.95f);
    s(M_GRASS2, 96, 156, 70, 1.15f); s(M_GREEN, 60, 140, 90, 1.0f); s(M_LEAF2, 92, 152, 64, 1.3f); s(M_SKIN, 226, 172, 132, 1.0f);
}

// ------------------------------------------------------------------ построение мешей
template <class G>
static void smoothCorner(G &g, int X, int Y, int Z, float *sp, float *sn) {
    int o[2][2][2];
    for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) for (int c = 0; c < 2; c++) o[a][b][c] = g(X - 1 + a, Y - 1 + b, Z - 1 + c) ? 1 : 0;
    float ox = 0, oy = 0, oz = 0; int cnt = 0;
    for (int b = 0; b < 2; b++) for (int c = 0; c < 2; c++) if (o[0][b][c] != o[1][b][c]) { oy += b - 0.5f; oz += c - 0.5f; cnt++; }
    for (int a = 0; a < 2; a++) for (int c = 0; c < 2; c++) if (o[a][0][c] != o[a][1][c]) { ox += a - 0.5f; oz += c - 0.5f; cnt++; }
    for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) if (o[a][b][0] != o[a][b][1]) { ox += a - 0.5f; oy += b - 0.5f; cnt++; }
    if (cnt) { ox /= cnt; oy /= cnt; oz /= cnt; }
    sp[0] = X + ox; sp[1] = Y + oy; sp[2] = Z + oz;
    float gx = 0, gy = 0, gz = 0;
    for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) for (int c = 0; c < 2; c++) if (o[a][b][c]) { gx += a ? 1.0f : -1.0f; gy += b ? 1.0f : -1.0f; gz += c ? 1.0f : -1.0f; }
    float l = sqrtf(gx * gx + gy * gy + gz * gz);
    if (l < 1e-3f) { sn[0] = sn[1] = sn[2] = 0; } else { sn[0] = -gx / l; sn[1] = -gy / l; sn[2] = -gz / l; }
}
template <class G>
static Mesh buildMesh(int x0, int y0, int z0, int x1, int y1, int z1, G g) {
    std::vector<float> V, N; std::vector<unsigned char> C; std::vector<unsigned short> I;
    V.reserve(4096); C.reserve(4096); I.reserve(4096);
    static const int cu[4][2] = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
    for (int y = y0; y < y1; y++)
        for (int z = z0; z < z1; z++)
            for (int x = x0; x < x1; x++) {
                u8 m = g(x, y, z);
                if (!m) continue;
                float nz = 1.0f;
                float pat = gShaderOn ? 1.0f : matPattern(m, x, y, z);
                for (int d = 0; d < 6; d++) {
                    int a = d >> 1; int sg = (d & 1) ? -1 : 1;
                    int n[3] = {x, y, z}; n[a] += sg;
                    if (g(n[0], n[1], n[2])) continue;
                    if (V.size() / 3 > 65000) goto done;
                    int t1 = (a + 1) % 3, t2 = (a + 2) % 3;
                    float shade = gShaderOn ? 1.0f : ((a == 1) ? (sg > 0 ? 1.0f : 0.5f) : (a == 0 ? 0.82f : 0.68f));
                    int base[3] = {x, y, z}; if (sg > 0) base[a] += 1;
                    int ao[4];
                    unsigned short b0 = (unsigned short)(V.size() / 3);
                    for (int k = 0; k < 4; k++) {
                        int p[3] = {base[0], base[1], base[2]};
                        p[t1] += cu[k][0]; p[t2] += cu[k][1];
                        float sp[3], sn[3];
                        smoothCorner(g, p[0], p[1], p[2], sp, sn);
                        V.push_back(sp[0] - x0); V.push_back(sp[1] - y0); V.push_back(sp[2] - z0);
                        if (sn[0] == 0 && sn[1] == 0 && sn[2] == 0) { sn[a] = (float)sg; }
                        N.push_back(sn[0]); N.push_back(sn[1]); N.push_back(sn[2]);
                        int s1 = cu[k][0] ? 1 : -1, s2 = cu[k][1] ? 1 : -1;
                        int q1[3] = {n[0], n[1], n[2]}; q1[t1] += s1;
                        int q2[3] = {n[0], n[1], n[2]}; q2[t2] += s2;
                        int q3[3] = {n[0], n[1], n[2]}; q3[t1] += s1; q3[t2] += s2;
                        int a1 = g(q1[0], q1[1], q1[2]) ? 1 : 0, a2 = g(q2[0], q2[1], q2[2]) ? 1 : 0, a3 = g(q3[0], q3[1], q3[2]) ? 1 : 0;
                        ao[k] = (a1 && a2) ? 0 : 3 - (a1 + a2 + a3);
                        float f = shade * (0.50f + 0.17f * ao[k]) * nz * pat;
                        Color c = PAL[m];
                        C.push_back((u8)std::min(255.0f, c.r * f)); C.push_back((u8)std::min(255.0f, c.g * f));
                        C.push_back((u8)std::min(255.0f, c.b * f)); C.push_back(gShaderOn ? (u8)(m * 8 + 4) : (u8)255);
                    }
                    unsigned short tri[6];
                    if (ao[0] + ao[2] < ao[1] + ao[3]) { unsigned short t[6] = {1, 2, 3, 1, 3, 0}; memcpy(tri, t, sizeof(tri)); }
                    else { unsigned short t[6] = {0, 1, 2, 0, 2, 3}; memcpy(tri, t, sizeof(tri)); }
                    if (sg > 0) { for (int k = 0; k < 6; k++) I.push_back(b0 + tri[k]); }
                    else { for (int k = 0; k < 6; k += 3) { I.push_back(b0 + tri[k]); I.push_back(b0 + tri[k + 2]); I.push_back(b0 + tri[k + 1]); } }
                }
            }
done:
    Mesh m = {};
    if (V.empty()) return m;
    m.vertexCount = (int)(V.size() / 3);
    m.triangleCount = (int)(I.size() / 3);
    m.vertices = (float *)MemAlloc((unsigned)(V.size() * sizeof(float)));
    m.colors = (unsigned char *)MemAlloc((unsigned)C.size());
    m.indices = (unsigned short *)MemAlloc((unsigned)(I.size() * sizeof(unsigned short)));
    m.normals = (float *)MemAlloc((unsigned)(N.size() * sizeof(float)));
    memcpy(m.normals, N.data(), N.size() * sizeof(float));
    memcpy(m.vertices, V.data(), V.size() * sizeof(float));
    memcpy(m.colors, C.data(), C.size());
    memcpy(m.indices, I.data(), I.size() * sizeof(unsigned short));
    return m;
}

static Mesh chunkMesh[NCH];
static bool hasMesh[NCH];
static std::vector<int> dirtyQ;
static u8 inQ[NCH];
static Material gMat;
static Shader gWorldSh, gDebSh, gPostSh, gDepthSh, gSkySh;
static Material gShMat;
static RenderTexture2D gShadow; static bool gShadowOn = false; static Matrix gLightVP;
static const int SHADOW_RES = 2048;

static inline int chunkIndex(int cx, int cy, int cz) { return (cy * CHZ + cz) * CHX + cx; }

static void queueChunk(int ci) { if (!inQ[ci]) { inQ[ci] = 1; dirtyQ.push_back(ci); } }

static void markDirty(int x, int y, int z) {
    int cx = x / CS, cy = y / CS, cz = z / CS;
    int lx = x % CS, ly = y % CS, lz = z % CS;
    int ax = lx == 0 ? -1 : 0, bx = lx == CS - 1 ? 1 : 0;
    int ay = ly == 0 ? -1 : 0, by = ly == CS - 1 ? 1 : 0;
    int az = lz == 0 ? -1 : 0, bz = lz == CS - 1 ? 1 : 0;
    for (int dy = ay; dy <= by; dy++) for (int dz = az; dz <= bz; dz++) for (int dx = ax; dx <= bx; dx++) {
        int X = cx + dx, Y = cy + dy, Z = cz + dz;
        if (X < 0 || Y < 0 || Z < 0 || X >= CHX || Y >= CHY || Z >= CHZ) continue;
        queueChunk(chunkIndex(X, Y, Z));
    }
}

static void rebuildChunk(int ci) {
    int cx = ci % CHX, cz = (ci / CHX) % CHZ, cy = ci / (CHX * CHZ);
    if (hasMesh[ci]) { UnloadMesh(chunkMesh[ci]); hasMesh[ci] = false; }
    Mesh m = buildMesh(cx * CS, cy * CS, cz * CS, (cx + 1) * CS, (cy + 1) * CS, (cz + 1) * CS,
                       [](int x, int y, int z) { return getv(x, y, z); });
    if (m.vertexCount > 0) { UploadMesh(&m, false); chunkMesh[ci] = m; hasMesh[ci] = true; }
    inQ[ci] = 0;
}

// ------------------------------------------------------------------ частицы, обломки, тела
struct Deb { Vector3 p, v; Color c; float s, life; u8 type; bool rest; };
static std::vector<Deb> debs;

struct FallBody {
    int dx = 0, dy = 0, dz = 0; std::vector<u8> data; std::vector<int> cells; std::vector<Vector3> pts;
    Vector3 comL{0, 0, 0}, pos{0, 0, 0}, v{0, 0, 0}, w{0, 0, 0}; float R[9] = {1, 0, 0, 0, 1, 0, 0, 0, 1};
    float mass = 1, inertia = 1, sleepT = 0, age = 0, impact = 0; Mesh mesh = {}; bool alive = true;
};
static std::vector<FallBody> bodies;
static void shatterBody(FallBody &b, float prob);
static void carveBody(FallBody &b, Vector3 c, float Rm);
static bool quiet = false;
static float flashAmt = 0, boomI = 0; static Vector3 boomPos = {0, 0, 0};

struct Bomb { Vector3 p, v; float t; bool c4, stuck; };
static std::vector<Bomb> bombs;
struct Ball { Vector3 p, v; float t, cd; };
static std::vector<Ball> balls;
struct Rocket { Vector3 p, v; float t; };
static std::vector<Rocket> rockets;
struct Tracer { Vector3 a, b; float life; };
static std::vector<Tracer> tracers;

static float shakeAmt = 0;
static long destroyed = 0;
static Vector3 camPos = {0, 0, 0};

// звуки
static Sound sBoom, sHit, sShot, sThrow, sBeep;
static bool audioOK = false;
static void play(Sound &s, float vol, float pitch) {
    if (!audioOK) return;
    SetSoundVolume(s, vol); SetSoundPitch(s, pitch); PlaySound(s);
}
static Sound makeSound(float dur, float decay, float lp, float tone, float vol) {
    int sr = 22050; int n = (int)(dur * sr);
    short *d = (short *)MemAlloc(n * sizeof(short));
    float prev = 0;
    for (int i = 0; i < n; i++) {
        float t = (float)i / sr;
        float noise = (float)((int)(rnd() & 0xFFFF) - 32768) / 32768.0f;
        prev = prev + (noise - prev) * lp;
        float s = prev + (tone > 0 ? sinf(t * tone * 6.2831f) * 0.6f * expf(-t * decay * 0.6f) : 0.0f);
        float env = expf(-t * decay);
        float v = s * env * vol;
        if (v > 1) v = 1; if (v < -1) v = -1;
        d[i] = (short)(v * 30000);
    }
    Wave w = {}; w.frameCount = n; w.sampleRate = sr; w.sampleSize = 16; w.channels = 1; w.data = d;
    Sound snd = LoadSoundFromWave(w);
    MemFree(d);
    return snd;
}

static void addDeb(Vector3 p, Vector3 v, Color c, float s, float life, u8 type) {
    Deb d; d.p = p; d.v = v; d.c = c; d.s = s; d.life = life; d.type = type; d.rest = false;
    if (debs.size() > 2200) debs.erase(debs.begin(), debs.begin() + 300);
    debs.push_back(d);
}

static void spawnVoxelDeb(int x, int y, int z, u8 m, Vector3 vel) {
    Color c = PAL[m]; float k = rr(0.8f, 1.1f);
    c.r = (u8)std::min(255.0f, c.r * k); c.g = (u8)std::min(255.0f, c.g * k); c.b = (u8)std::min(255.0f, c.b * k);
    Vector3 p = {(x + 0.5f) * VS, (y + 0.5f) * VS, (z + 0.5f) * VS};
    addDeb(p, vel, c, VS * rr(0.7f, 1.3f), rr(4.f, 9.f), 0);
}

static void smokePuff(Vector3 p, int n, float spread, bool fire) {
    for (int i = 0; i < n; i++) {
        Vector3 v = {rr(-spread, spread), rr(0.5f, spread * 1.4f), rr(-spread, spread)};
        if (fire) addDeb(p, v, Color{255, (u8)rr(110, 200), 40, 255}, rr(0.18f, 0.4f), rr(0.25f, 0.55f), 1);
        else { unsigned char g = (u8)rr(70, 130); addDeb(p, v, Color{g, g, g, 255}, rr(0.2f, 0.4f), rr(0.9f, 1.8f), 2); }
    }
}

// ------------------------------------------------------------------ разрушение
static void floatingComponent(std::vector<int> &comp);

static void structural(int bx0, int by0, int bz0, int bx1, int by1, int bz1) {
    bx0 = std::max(0, bx0 - 2); by0 = std::max(0, by0 - 2); bz0 = std::max(0, bz0 - 2);
    bx1 = std::min(NX - 1, bx1 + 2); by1 = std::min(NY - 1, by1 + 2); bz1 = std::min(NZ - 1, bz1 + 2);
    int sx = bx1 - bx0 + 1, sy = by1 - by0 + 1, sz = bz1 - bz0 + 1;
    std::vector<u8> vis((size_t)sx * sy * sz, 0);
    std::vector<int> stack, comp;
    auto L = [&](int x, int y, int z) { return ((y - by0) * sz + (z - bz0)) * sx + (x - bx0); };
    static const int dd[6][3] = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    for (int y = by0; y <= by1; y++) for (int z = bz0; z <= bz1; z++) for (int x = bx0; x <= bx1; x++) {
        if (!W[IDX(x, y, z)] || vis[L(x, y, z)]) continue;
        stack.clear(); comp.clear();
        bool anchored = false;
        stack.push_back(IDX(x, y, z)); vis[L(x, y, z)] = 1;
        while (!stack.empty()) {
            int id = stack.back(); stack.pop_back();
            int cx = id % NX, cz = (id / NX) % NZ, cy = id / (NX * NZ);
            if (cy <= 0) anchored = true;
            if (!anchored && comp.size() < 160000) comp.push_back(id);
            else if (comp.size() >= 160000) anchored = true;
            for (int k = 0; k < 6; k++) {
                int nx = cx + dd[k][0], ny = cy + dd[k][1], nz = cz + dd[k][2];
                if (!inb(nx, ny, nz)) continue;
                if (!W[IDX(nx, ny, nz)]) continue;
                if (nx < bx0 || nx > bx1 || ny < by0 || ny > by1 || nz < bz0 || nz > bz1) { anchored = true; continue; }
                if (vis[L(nx, ny, nz)]) continue;
                vis[L(nx, ny, nz)] = 1; stack.push_back(IDX(nx, ny, nz));
            }
        }
        if (!anchored && !comp.empty()) floatingComponent(comp);
    }
}

static void rebuildBody(FallBody &b) {
    if (b.mesh.vertexCount > 0) { UnloadMesh(b.mesh); b.mesh = Mesh{}; }
    b.cells.clear(); b.pts.clear();
    auto at = [&b](int x, int y, int z) -> u8 {
        if (x < 0 || y < 0 || z < 0 || x >= b.dx || y >= b.dy || z >= b.dz) return 0;
        return b.data[(y * b.dz + z) * b.dx + x];
    };
    std::vector<int> surf;
    for (int y = 0; y < b.dy; y++) for (int z = 0; z < b.dz; z++) for (int x = 0; x < b.dx; x++) {
        if (!at(x, y, z)) continue;
        b.cells.push_back(x); b.cells.push_back(y); b.cells.push_back(z);
        if (!at(x - 1, y, z) || !at(x + 1, y, z) || !at(x, y - 1, z) || !at(x, y + 1, z) || !at(x, y, z - 1) || !at(x, y, z + 1)) {
            surf.push_back(x); surf.push_back(y); surf.push_back(z);
        }
    }
    int n = (int)(b.cells.size() / 3);
    if (n == 0) { b.alive = false; return; }
    b.mass = (float)n;
    double s2 = 0;
    for (size_t i = 0; i + 2 < b.cells.size(); i += 3) {
        float dx = (b.cells[i] + 0.5f - b.comL.x) * VS, dy = (b.cells[i + 1] + 0.5f - b.comL.y) * VS, dz = (b.cells[i + 2] + 0.5f - b.comL.z) * VS;
        s2 += dx * dx + dy * dy + dz * dz;
    }
    b.inertia = (float)std::max(s2 * 0.6, 1e-3);
    size_t stride = std::max<size_t>(1, surf.size() / 3 / 300);
    for (size_t i = 0; i + 2 < surf.size(); i += 3 * stride)
        b.pts.push_back(Vector3{(surf[i] + 0.5f - b.comL.x) * VS, (surf[i + 1] + 0.5f - b.comL.y) * VS, (surf[i + 2] + 0.5f - b.comL.z) * VS});
    const FallBody *pb = &b;
    b.mesh = buildMesh(0, 0, 0, b.dx, b.dy, b.dz, [pb](int x, int y, int z) -> u8 {
        if (x < 0 || y < 0 || z < 0 || x >= pb->dx || y >= pb->dy || z >= pb->dz) return 0;
        return pb->data[(y * pb->dz + z) * pb->dx + x];
    });
    if (b.mesh.vertexCount > 0) UploadMesh(&b.mesh, false);
}

static void debrisFromIds(std::vector<int> &ids, float prob) {
    for (int id : ids) {
        int x = id % NX, z = (id / NX) % NZ, y = id / (NX * NZ);
        u8 m = W[id]; W[id] = 0; destroyed++;
        markDirty(x, y, z);
        if (rf() < prob) spawnVoxelDeb(x, y, z, m, Vector3{rr(-1, 1), rr(0, 1.5f), rr(-1, 1)});
    }
}

static void makeBody(std::vector<int> &ids) {
    int x0 = NX, y0 = NY, z0 = NZ, x1 = -1, y1 = -1, z1 = -1;
    for (int id : ids) {
        int x = id % NX, z = (id / NX) % NZ, y = id / (NX * NZ);
        x0 = std::min(x0, x); x1 = std::max(x1, x); y0 = std::min(y0, y); y1 = std::max(y1, y); z0 = std::min(z0, z); z1 = std::max(z1, z);
    }
    FallBody b;
    b.dx = x1 - x0 + 1; b.dy = y1 - y0 + 1; b.dz = z1 - z0 + 1;
    b.data.assign((size_t)b.dx * b.dy * b.dz, 0);
    double sx = 0, sy = 0, sz = 0;
    for (int id : ids) {
        int x = id % NX, z = (id / NX) % NZ, y = id / (NX * NZ);
        b.data[((y - y0) * b.dz + (z - z0)) * b.dx + (x - x0)] = W[id];
        sx += x - x0; sy += y - y0; sz += z - z0;
        W[id] = 0; markDirty(x, y, z);
    }
    double n = (double)ids.size();
    b.comL = Vector3{(float)(sx / n + 0.5), (float)(sy / n + 0.5), (float)(sz / n + 0.5)};
    b.pos = Vector3{(x0 + b.comL.x) * VS, (y0 + b.comL.y) * VS, (z0 + b.comL.z) * VS};
    b.v = Vector3{rr(-0.4f, 0.4f), 0, rr(-0.4f, 0.4f)};
    b.w = Vector3{rr(-0.35f, 0.35f), rr(-0.1f, 0.1f), rr(-0.35f, 0.35f)};
    rebuildBody(b);
    if (b.alive) bodies.push_back(b);
}

static void floatingComponent(std::vector<int> &comp) {
    int n = (int)comp.size();
    if (n <= 12) { debrisFromIds(comp, 1.0f); return; }
    if (bodies.size() >= 70) { debrisFromIds(comp, 0.06f); return; }
    if (n <= 9000) { makeBody(comp); return; }
    std::map<int, std::vector<int>> groups;
    for (int id : comp) {
        int x = id % NX, z = (id / NX) % NZ, y = id / (NX * NZ);
        groups[((y / 20) * 16 + (z / 20)) * 16 + (x / 20)].push_back(id);
    }
    for (auto &g : groups) {
        if (g.second.size() <= 12) debrisFromIds(g.second, 1.0f);
        else if (bodies.size() >= 70) debrisFromIds(g.second, 0.06f);
        else makeBody(g.second);
    }
}

static void explode(Vector3 c, float R, float power, int maxDeb, bool fx, float shake) {
    for (size_t bi = 0; bi < bodies.size(); bi++) {
        FallBody &b = bodies[bi];
        if (!b.alive) continue;
        float radius = 0.5f * sqrtf((float)(b.dx * b.dx + b.dy * b.dy + b.dz * b.dz)) * VS;
        Vector3 dv = Vector3Subtract(b.pos, c); float d = Vector3Length(dv);
        if (d < R * VS + radius) carveBody(b, c, R * VS);
        if (!b.alive) continue;
        float pr = R * VS * 2.2f;
        if (d < pr && d > 0.01f) {
            b.v = Vector3Add(b.v, Vector3Scale(dv, power * 0.5f / d * (1 - d / pr) / (1.0f + b.mass / 4000.0f)));
            b.w = Vector3Add(b.w, Vector3{rr(-1, 1), rr(-1, 1), rr(-1, 1)});
            b.sleepT = 0;
        }
    }
    if (fx) { boomPos = c; boomI = std::max(boomI, 3.0f + R * 0.25f); flashAmt = std::max(flashAmt, std::min(1.0f, shake * 0.3f / (1.0f + Vector3Distance(c, camPos) * 0.12f))); }
    float cx = c.x / VS, cy = c.y / VS, cz = c.z / VS;
    int x0 = std::max(0, (int)floorf(cx - R - 1)), x1 = std::min(NX - 1, (int)ceilf(cx + R + 1));
    int y0 = std::max(1, (int)floorf(cy - R - 1)), y1 = std::min(NY - 1, (int)ceilf(cy + R + 1));
    int z0 = std::max(0, (int)floorf(cz - R - 1)), z1 = std::min(NZ - 1, (int)ceilf(cz + R + 1));
    int mx0 = NX, my0 = NY, mz0 = NZ, mx1 = -1, my1 = -1, mz1 = -1;
    float estimate = 4.18f * R * R * R * 0.4f + 1;
    float prob = std::min(0.7f, std::max(0.03f, maxDeb / estimate));
    int removed = 0;
    for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) {
        u8 m = W[IDX(x, y, z)];
        if (!m) continue;
        float dx = x + 0.5f - cx, dy = y + 0.5f - cy, dz = z + 0.5f - cz;
        float d2 = dx * dx + dy * dy + dz * dz;
        float rr2 = R * RESIST[m] * (0.88f + 0.24f * hash01(x, y, z));
        if (d2 > rr2 * rr2) continue;
        W[IDX(x, y, z)] = 0; removed++; if (y > GY) destroyed++;
        markDirty(x, y, z);
        mx0 = std::min(mx0, x); mx1 = std::max(mx1, x); my0 = std::min(my0, y); my1 = std::max(my1, y);
        mz0 = std::min(mz0, z); mz1 = std::max(mz1, z);
        if (rf() < prob) {
            float d = sqrtf(d2) + 0.001f;
            Vector3 v = {dx / d * power * rr(0.4f, 1.0f) + rr(-1, 1), dy / d * power * rr(0.4f, 1.0f) + rr(1, 3), dz / d * power * rr(0.4f, 1.0f) + rr(-1, 1)};
            spawnVoxelDeb(x, y, z, m, v);
        }
    }
    if (removed > 0) structural(mx0, my0, mz0, mx1, my1, mz1);
    // толкаем обломки
    float pr = R * VS * 2.2f;
    for (auto &d : debs) {
        if (d.type != 0) continue;
        Vector3 dv = Vector3Subtract(d.p, c); float dist = Vector3Length(dv);
        if (dist < pr && dist > 0.01f) { d.v = Vector3Add(d.v, Vector3Scale(dv, power * 0.5f / dist * (1 - dist / pr))); d.rest = false; }
    }
    if (fx) { smokePuff(c, (int)(R * 2.5f), power * 0.25f + 1, true); smokePuff(c, (int)(R * 2.0f), power * 0.2f + 1, false); }
    float dist = Vector3Distance(c, camPos);
    shakeAmt = std::max(shakeAmt, shake / (1.0f + dist * 0.25f));
    if (quiet) {} else if (fx) play(sBoom, std::min(1.0f, 1.2f / (1 + dist * 0.05f)), rr(0.85f, 1.1f));
    else play(sHit, std::min(1.0f, 1.0f / (1 + dist * 0.1f)), rr(0.8f, 1.2f));
}

static Vector3 bodyPt(const FallBody &b, Vector3 p) {
    return Vector3{b.pos.x + b.R[0] * p.x + b.R[1] * p.y + b.R[2] * p.z, b.pos.y + b.R[3] * p.x + b.R[4] * p.y + b.R[5] * p.z,
                   b.pos.z + b.R[6] * p.x + b.R[7] * p.y + b.R[8] * p.z};
}
static Matrix bodyMatrix(const FallBody &b) {
    Matrix m = {}; float s = VS;
    m.m0 = b.R[0] * s; m.m1 = b.R[3] * s; m.m2 = b.R[6] * s;
    m.m4 = b.R[1] * s; m.m5 = b.R[4] * s; m.m6 = b.R[7] * s;
    m.m8 = b.R[2] * s; m.m9 = b.R[5] * s; m.m10 = b.R[8] * s;
    Vector3 c = {b.comL.x * s, b.comL.y * s, b.comL.z * s};
    m.m12 = b.pos.x - (b.R[0] * c.x + b.R[1] * c.y + b.R[2] * c.z);
    m.m13 = b.pos.y - (b.R[3] * c.x + b.R[4] * c.y + b.R[5] * c.z);
    m.m14 = b.pos.z - (b.R[6] * c.x + b.R[7] * c.y + b.R[8] * c.z);
    m.m15 = 1.0f;
    return m;
}

static void shatterBody(FallBody &b, float prob) {
    int n = (int)(b.cells.size() / 3);
    float p = std::min(prob, 500.0f / std::max(1, n));
    for (size_t i = 0; i + 2 < b.cells.size(); i += 3) {
        if (rf() > p) continue;
        int x = b.cells[i], y = b.cells[i + 1], z = b.cells[i + 2];
        u8 m = b.data[(y * b.dz + z) * b.dx + x];
        Vector3 loc = {(x + 0.5f - b.comL.x) * VS, (y + 0.5f - b.comL.y) * VS, (z + 0.5f - b.comL.z) * VS};
        Vector3 wp = bodyPt(b, loc);
        Vector3 r = Vector3Subtract(wp, b.pos);
        Vector3 vel = Vector3Add(Vector3Add(b.v, Vector3CrossProduct(b.w, r)), Vector3{rr(-2, 2), rr(0.5f, 3), rr(-2, 2)});
        Color c = PAL[m]; float k = rr(0.8f, 1.1f);
        c.r = (u8)std::min(255.0f, c.r * k); c.g = (u8)std::min(255.0f, c.g * k); c.b = (u8)std::min(255.0f, c.b * k);
        addDeb(wp, vel, c, VS * rr(0.8f, 1.4f), rr(4.f, 9.f), 0);
    }
    destroyed += n;
    smokePuff(b.pos, 30, 2.5f, false);
    float dist = Vector3Distance(b.pos, camPos);
    shakeAmt = std::max(shakeAmt, 0.5f / (1 + dist * 0.2f));
    play(sBoom, std::min(1.0f, 1.0f / (1 + dist * 0.06f)), 0.6f);
    b.alive = false;
}

static void carveBody(FallBody &b, Vector3 c, float Rm) {
    int removed = 0;
    for (size_t i = 0; i + 2 < b.cells.size(); i += 3) {
        int x = b.cells[i], y = b.cells[i + 1], z = b.cells[i + 2];
        u8 m = b.data[(y * b.dz + z) * b.dx + x];
        Vector3 loc = {(x + 0.5f - b.comL.x) * VS, (y + 0.5f - b.comL.y) * VS, (z + 0.5f - b.comL.z) * VS};
        Vector3 wp = bodyPt(b, loc);
        float d = Vector3Distance(wp, c), lim = Rm * RESIST[m] * (0.88f + 0.24f * hash01(x, y, z));
        if (d > lim) continue;
        b.data[(y * b.dz + z) * b.dx + x] = 0; removed++; destroyed++;
        if (rf() < 0.25f) {
            Color col = PAL[m];
            Vector3 dir = Vector3Normalize(Vector3Subtract(wp, c));
            addDeb(wp, Vector3Add(Vector3Scale(dir, rr(2, 6)), Vector3{0, rr(0.5f, 2.5f), 0}), col, VS * rr(0.8f, 1.3f), rr(4.f, 8.f), 0);
        }
    }
    if (removed > 0) rebuildBody(b);
}

static void rotateR(float *R, Vector3 w, float dt) {
    float ang = Vector3Length(w) * dt;
    if (ang < 1e-7f) return;
    Vector3 k = Vector3Scale(w, 1.0f / Vector3Length(w));
    float c = cosf(ang), s = sinf(ang), t = 1 - c;
    float d[9] = {t * k.x * k.x + c, t * k.x * k.y - s * k.z, t * k.x * k.z + s * k.y,
                  t * k.x * k.y + s * k.z, t * k.y * k.y + c, t * k.y * k.z - s * k.x,
                  t * k.x * k.z - s * k.y, t * k.y * k.z + s * k.x, t * k.z * k.z + c};
    float n[9];
    for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) n[i * 3 + j] = d[i * 3] * R[j] + d[i * 3 + 1] * R[3 + j] + d[i * 3 + 2] * R[6 + j];
    // ортонормировка строк
    Vector3 r0 = Vector3Normalize(Vector3{n[0], n[1], n[2]});
    Vector3 r1 = Vector3{n[3], n[4], n[5]};
    r1 = Vector3Normalize(Vector3Subtract(r1, Vector3Scale(r0, Vector3DotProduct(r0, r1))));
    Vector3 r2 = Vector3CrossProduct(r0, r1);
    R[0] = r0.x; R[1] = r0.y; R[2] = r0.z; R[3] = r1.x; R[4] = r1.y; R[5] = r1.z; R[6] = r2.x; R[7] = r2.y; R[8] = r2.z;
}

static void bodyStep(FallBody &b, float dt) {
    b.v.y -= 9.8f * dt;
    b.v = Vector3Scale(b.v, 1 - 0.05f * dt); b.w = Vector3Scale(b.w, 1 - 0.8f * dt);
    b.pos = Vector3Add(b.pos, Vector3Scale(b.v, dt));
    rotateR(b.R, b.w, dt);
    Vector3 corr = {0, 0, 0}; int cnt = 0;
    for (size_t pi = 0; pi < b.pts.size(); pi++) {
        Vector3 wp = bodyPt(b, b.pts[pi]);
        int ix = (int)floorf(wp.x / VS), iy = (int)floorf(wp.y / VS), iz = (int)floorf(wp.z / VS);
        if (!solidV(ix, iy, iz)) continue;
        Vector3 n = {(float)(solidV(ix - 1, iy, iz) - solidV(ix + 1, iy, iz)), (float)(solidV(ix, iy - 1, iz) - solidV(ix, iy + 1, iz)),
                     (float)(solidV(ix, iy, iz - 1) - solidV(ix, iy, iz + 1))};
        float nl = Vector3Length(n);
        if (nl < 0.01f) n = Vector3{0, 1, 0}; else n = Vector3Scale(n, 1.0f / nl);
        corr = Vector3Add(corr, n); cnt++;
        Vector3 r = Vector3Subtract(wp, b.pos);
        Vector3 vp = Vector3Add(b.v, Vector3CrossProduct(b.w, r));
        float vn = Vector3DotProduct(vp, n);
        if (vn >= 0) continue;
        Vector3 rxn = Vector3CrossProduct(r, n);
        float den = 1.0f / b.mass + Vector3DotProduct(rxn, rxn) / b.inertia;
        float e = (-vn > 0.6f) ? 0.2f : 0.0f;
        float j = -(1.0f + e) * vn / den;
        b.v = Vector3Add(b.v, Vector3Scale(n, j / b.mass));
        b.w = Vector3Add(b.w, Vector3Scale(Vector3CrossProduct(r, Vector3Scale(n, j)), 1.0f / b.inertia));
        Vector3 vt = Vector3Subtract(vp, Vector3Scale(n, vn)); float vtl = Vector3Length(vt);
        if (vtl > 1e-3f) {
            Vector3 d = Vector3Scale(vt, -1.0f / vtl);
            float jt = std::min(0.6f * j, vtl / den * 0.5f);
            b.v = Vector3Add(b.v, Vector3Scale(d, jt / b.mass));
            b.w = Vector3Add(b.w, Vector3Scale(Vector3CrossProduct(r, Vector3Scale(d, jt)), 1.0f / b.inertia));
        }
        b.impact = std::max(b.impact, -vn);
    }
    if (cnt) b.pos = Vector3Add(b.pos, Vector3Scale(corr, 0.02f / cnt));
}

static void settleBody(FallBody &b) {
    for (size_t i = 0; i + 2 < b.cells.size(); i += 3) {
        int x = b.cells[i], y = b.cells[i + 1], z = b.cells[i + 2];
        u8 m = b.data[(y * b.dz + z) * b.dx + x];
        for (int a = -1; a <= 1; a++) for (int bb = -1; bb <= 1; bb++) for (int c = -1; c <= 1; c++) {
            Vector3 loc = {(x + 0.5f + a / 3.0f - b.comL.x) * VS, (y + 0.5f + bb / 3.0f - b.comL.y) * VS, (z + 0.5f + c / 3.0f - b.comL.z) * VS};
            Vector3 wp = bodyPt(b, loc);
            int ix = (int)floorf(wp.x / VS), iy = (int)floorf(wp.y / VS), iz = (int)floorf(wp.z / VS);
            if (inb(ix, iy, iz) && !W[IDX(ix, iy, iz)]) { W[IDX(ix, iy, iz)] = m; markDirty(ix, iy, iz); }
        }
    }
    b.alive = false;
}

static void updateBodies(float dt) {
    const int sub = 4; float h = dt / sub;
    for (size_t i = 0; i < bodies.size(); i++) {
        FallBody &b = bodies[i];
        if (!b.alive) continue;
        b.age += dt; b.impact = 0;
        for (int s2 = 0; s2 < sub; s2++) bodyStep(b, h);
        if (b.impact > 10.0f) { shatterBody(b, 0.3f); continue; }
        if (b.impact > 4.0f) {
            smokePuff(b.pos, (int)(b.impact * 1.5f), 1.2f, false);
            float dist = Vector3Distance(b.pos, camPos);
            shakeAmt = std::max(shakeAmt, 0.15f * b.impact / (1 + dist * 0.2f));
        }
        if (Vector3Length(b.v) < 0.25f && Vector3Length(b.w) < 0.35f) b.sleepT += dt; else b.sleepT = 0;
        if (b.sleepT > 0.7f || b.age > 18.0f || b.pos.y < -3) settleBody(b);
    }
    for (size_t i = 0; i < bodies.size();) {
        if (!bodies[i].alive) { if (bodies[i].mesh.vertexCount > 0) UnloadMesh(bodies[i].mesh); bodies.erase(bodies.begin() + i); }
        else i++;
    }
}

static void updateDebs(float dt) {
    for (size_t i = 0; i < debs.size();) {
        Deb &d = debs[i];
        if (d.type == 0) {
            if (!d.rest) {
                d.v.y -= 9.8f * dt;
                Vector3 np = d.p; bool ground = false;
                np.x += d.v.x * dt; if (solidM(np.x, d.p.y, d.p.z)) { d.v.x *= -0.3f; np.x = d.p.x; }
                np.y += d.v.y * dt; if (solidM(np.x, np.y, d.p.z)) { if (d.v.y < 0) ground = true; d.v.y *= -0.25f; d.v.x *= 0.7f; d.v.z *= 0.7f; np.y = d.p.y; }
                np.z += d.v.z * dt; if (solidM(np.x, np.y, np.z)) { d.v.z *= -0.3f; np.z = d.p.z; }
                d.p = np;
                if (ground && Vector3Length(d.v) < 1.0f) { d.rest = true; d.life = rr(3, 6); }
            } else {
                d.life -= dt;
                if (!solidM(d.p.x, d.p.y - d.s, d.p.z)) d.rest = false;
            }
        } else {
            d.p = Vector3Add(d.p, Vector3Scale(d.v, dt));
            d.life -= dt;
            if (d.type == 2) d.s += dt * 0.25f;
            d.v.y += (d.type == 1 ? 1.0f : 0.4f) * dt;
        }
        if (d.life <= 0 || d.p.y < -5) { debs[i] = debs.back(); debs.pop_back(); }
        else i++;
    }
}

// ------------------------------------------------------------------ лучи
struct Hit { bool ok; Vector3 pos; Vector3 n; int vx, vy, vz; float t; };
static Hit raycast(Vector3 o, Vector3 d, float maxDist) {
    Hit h = {}; h.ok = false;
    float px = o.x / VS, py = o.y / VS, pz = o.z / VS;
    int x = (int)floorf(px), y = (int)floorf(py), z = (int)floorf(pz);
    int sx = d.x > 0 ? 1 : -1, sy = d.y > 0 ? 1 : -1, sz = d.z > 0 ? 1 : -1;
    float tdx = d.x != 0 ? fabsf(1.0f / d.x) : 1e30f, tdy = d.y != 0 ? fabsf(1.0f / d.y) : 1e30f, tdz = d.z != 0 ? fabsf(1.0f / d.z) : 1e30f;
    float tmx = d.x != 0 ? ((sx > 0 ? (x + 1 - px) : (px - x)) * tdx) : 1e30f;
    float tmy = d.y != 0 ? ((sy > 0 ? (y + 1 - py) : (py - y)) * tdy) : 1e30f;
    float tmz = d.z != 0 ? ((sz > 0 ? (z + 1 - pz) : (pz - z)) * tdz) : 1e30f;
    float maxV = maxDist / VS; float t = 0; Vector3 n = {0, 0, 0};
    for (int i = 0; i < 2000; i++) {
        if (solidV(x, y, z) && inb(x, y, z)) {
            h.ok = true; h.t = t * VS; h.vx = x; h.vy = y; h.vz = z; h.n = n;
            h.pos = Vector3{(px + d.x * t) * VS, (py + d.y * t) * VS, (pz + d.z * t) * VS};
            return h;
        }
        if (tmx < tmy && tmx < tmz) { t = tmx; tmx += tdx; x += sx; n = Vector3{(float)-sx, 0, 0}; }
        else if (tmy < tmz) { t = tmy; tmy += tdy; y += sy; n = Vector3{0, (float)-sy, 0}; }
        else { t = tmz; tmz += tdz; z += sz; n = Vector3{0, 0, (float)-sz}; }
        if (t > maxV) break;
        if (y < -2 || y > NY + 20) break;
    }
    return h;
}

// ------------------------------------------------------------------ генерация уровня
static void fillBox(int x0, int y0, int z0, int x1, int y1, int z1, u8 m) {
    x0 = std::max(0, x0); y0 = std::max(0, y0); z0 = std::max(0, z0);
    x1 = std::min(NX, x1); y1 = std::min(NY, y1); z1 = std::min(NZ, z1);
    for (int y = y0; y < y1; y++) for (int z = z0; z < z1; z++) for (int x = x0; x < x1; x++) W[IDX(x, y, z)] = m;
}

static void genTerrain() {
    std::fill(W.begin(), W.end(), 0);
    for (int z = 0; z < NZ; z++) for (int x = 0; x < NX; x++) {
        W[IDX(x, 0, z)] = M_DCONC;
        for (int y = 1; y <= 2; y++) W[IDX(x, y, z)] = M_DIRT;
        W[IDX(x, GY, z)] = (hash01(x / 3, 0, z / 3) > 0.7f) ? M_GRASS2 : M_GRASS;
    }
    // дороги
    for (int z = 0; z < NZ; z++) for (int x = 0; x < NX; x++) {
        bool roadH = z >= 94 && z < 130, roadV = x >= 94 && x < 130;
        bool swH = (z >= 90 && z < 94) || (z >= 130 && z < 134), swV = (x >= 90 && x < 94) || (x >= 130 && x < 134);
        if (roadH || roadV) {
            u8 m = M_ASPH;
            if (roadH && !roadV && (z == 111 || z == 112) && (x / 10) % 2 == 0) m = M_LINE;
            if (roadV && !roadH && (x == 111 || x == 112) && (z / 10) % 2 == 0) m = M_LINE;
            W[IDX(x, GY, z)] = m;
            if ((z >= 84 && z < 88 || z >= 136 && z < 140) && roadV && !roadH && (x / 3) % 2 == 0) W[IDX(x, GY, z)] = M_WHITE;
            if ((x >= 84 && x < 88 || x >= 136 && x < 140) && roadH && !roadV && (z / 3) % 2 == 0) W[IDX(x, GY, z)] = M_WHITE;
        } else if ((swH && !roadV) || (swV && !roadH) || (swH && swV)) { W[IDX(x, GY, z)] = M_SIDEW; W[IDX(x, GY + 1, z)] = M_SIDEW; }
    }
}

static void cylinder(int cx, int cz, int y0, int y1, float r, float ri, u8 m);
static void buildingDetails(int x0, int z0, int w, int d, int floors, int fh, u8 wall, u8 slab, u8 roof, int t) {
    int yb = GY + 1, H = floors * fh, z1 = z0 + d, x1 = x0 + w;
    auto ring = [&](int ya, int yb2, int out, u8 m) {
        fillBox(x0 - out, ya, z0 - out, x1 + out, yb2, z0, m);
        fillBox(x0 - out, ya, z1, x1 + out, yb2, z1 + out, m);
        fillBox(x0 - out, ya, z0, x0, yb2, z1, m);
        fillBox(x1, ya, z0, x1 + out, yb2, z1, m);
    };
    ring(yb, yb + 5, 1, M_DCONC);
    for (int f = 1; f < floors; f++) ring(yb + f * fh - 1, yb + f * fh + 1, 1, slab);
    ring(yb + H + 3, yb + H + 5, 1, slab);
    fillBox(x0 - 1, yb + 5, z0 - 1, x0 + 2, yb + H, z0 + 2, slab); fillBox(x1 - 2, yb + 5, z0 - 1, x1 + 1, yb + H, z0 + 2, slab);
    fillBox(x0 - 1, yb + 5, z1 - 2, x0 + 2, yb + H, z1 + 1, slab); fillBox(x1 - 2, yb + 5, z1 - 2, x1 + 1, yb + H, z1 + 1, slab);
    for (int f = 0; f < floors; f++) {
        int wy = yb + f * fh + 6;
        for (int x = x0 + 10; x + 6 < x1 - 8; x += 13) {
            fillBox(x - 1, wy + 7, z0 - 1, x + 7, wy + 8, z0, M_WHITE); fillBox(x - 1, wy - 1, z0 - 2, x + 7, wy, z0, M_WHITE);
            fillBox(x - 1, wy, z0 - 1, x, wy + 7, z0, M_WHITE); fillBox(x + 6, wy, z0 - 1, x + 7, wy + 7, z0, M_WHITE);
            fillBox(x + 3, wy, z0, x + 4, wy + 7, z0 + 1, M_WHITE);
            fillBox(x - 1, wy + 7, z1, x + 7, wy + 8, z1 + 1, M_WHITE); fillBox(x - 1, wy - 1, z1, x + 7, wy, z1 + 2, M_WHITE);
            fillBox(x - 1, wy, z1, x, wy + 7, z1 + 1, M_WHITE); fillBox(x + 6, wy, z1, x + 7, wy + 7, z1 + 1, M_WHITE);
            fillBox(x + 3, wy, z1 - 1, x + 4, wy + 7, z1, M_WHITE);
        }
        for (int z = z0 + 10; z + 6 < z1 - 8; z += 13) {
            fillBox(x0 - 1, wy + 7, z - 1, x0, wy + 8, z + 7, M_WHITE); fillBox(x0 - 2, wy - 1, z - 1, x0, wy, z + 7, M_WHITE);
            fillBox(x0 - 1, wy, z - 1, x0, wy + 7, z, M_WHITE); fillBox(x0 - 1, wy, z + 6, x0, wy + 7, z + 7, M_WHITE);
            fillBox(x0, wy, z + 3, x0 + 1, wy + 7, z + 4, M_WHITE);
            fillBox(x1, wy + 7, z - 1, x1 + 1, wy + 8, z + 7, M_WHITE); fillBox(x1, wy - 1, z - 1, x1 + 2, wy, z + 7, M_WHITE);
            fillBox(x1, wy, z - 1, x1 + 1, wy + 7, z, M_WHITE); fillBox(x1, wy, z + 6, x1 + 1, wy + 7, z + 7, M_WHITE);
            fillBox(x1 - 1, wy, z + 3, x1, wy + 7, z + 4, M_WHITE);
        }
    }
    int cx = x0 + w / 2;
    fillBox(cx - 8, yb, z0 - 3, cx + 8, yb + 2, z0, M_SIDEW); fillBox(cx - 8, yb, z1, cx + 8, yb + 2, z1 + 3, M_SIDEW);
    fillBox(cx - 9, yb + 19, z0 - 4, cx + 9, yb + 21, z0, roof); fillBox(cx - 9, yb + 19, z1, cx + 9, yb + 21, z1 + 4, roof);
    fillBox(cx - 9, yb + 5, z0 - 4, cx - 8, yb + 19, z0 - 3, M_WHITE); fillBox(cx + 8, yb + 5, z0 - 4, cx + 9, yb + 19, z0 - 3, M_WHITE);
    fillBox(cx - 9, yb + 5, z1 + 3, cx - 8, yb + 19, z1 + 4, M_WHITE); fillBox(cx + 8, yb + 5, z1 + 3, cx + 9, yb + 19, z1 + 4, M_WHITE);
    fillBox(cx - 6, yb + 2, z0 - 4, cx + 6, yb + 18, z0 + t, M_AIR); fillBox(cx - 6, yb + 2, z1 - t, cx + 6, yb + 18, z1 + 4, M_AIR);
    fillBox(cx - 6, yb + 18, z0 - 1, cx + 6, yb + 19, z0 + 1, M_WHITE);
    if (w >= 40 && d >= 30) {
        int rt = yb + H;
        fillBox(x0 + 10, rt, z0 + 10, x0 + 20, rt + 6, z0 + 16, M_METAL); fillBox(x0 + 11, rt + 6, z0 + 11, x0 + 19, rt + 7, z0 + 15, M_BLACK);
        fillBox(x1 - 24, rt, z0 + 12, x1 - 14, rt + 6, z0 + 18, M_METAL);
        fillBox(x0 + 28, rt, z0 + d / 2, x0 + 40, rt + 10, z0 + d / 2 + 10, wall);
        for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) fillBox(x0 + w / 2 - 4 + a * 7, rt, z1 - 18 + b * 7, x0 + w / 2 - 3 + a * 7, rt + 5, z1 - 17 + b * 7, M_METAL);
        cylinder(x0 + w / 2, z1 - 14, rt + 5, rt + 14, 5, 0, M_WOOD);
        fillBox(x1 - 10, rt, z0 + 8, x1 - 9, rt + 26, z0 + 9, M_METAL); fillBox(x1 - 13, rt + 20, z0 + 8, x1 - 6, rt + 21, z0 + 9, M_METAL);
    }
}

static void building(int x0, int z0, int w, int d, int floors, int fh, u8 wall, u8 slab, u8 roof, int t, bool furnish) {
    int yb = GY + 1, H = floors * fh;
    fillBox(x0, yb, z0, x0 + w, yb + H, z0 + d, wall);
    fillBox(x0 + t, yb, z0 + t, x0 + w - t, yb + H, z0 + d - t, M_AIR);
    for (int f = 0; f < floors; f++) fillBox(x0 + t, yb + f * fh, z0 + t, x0 + w - t, yb + f * fh + 2, z0 + d - t, slab);
    fillBox(x0, yb + H - 2, z0, x0 + w, yb + H, z0 + d, roof);
    // парапет
    fillBox(x0, yb + H, z0, x0 + w, yb + H + 4, z0 + 2, wall); fillBox(x0, yb + H, z0 + d - 2, x0 + w, yb + H + 4, z0 + d, wall);
    fillBox(x0, yb + H, z0, x0 + 2, yb + H + 4, z0 + d, wall); fillBox(x0 + w - 2, yb + H, z0, x0 + w, yb + H + 4, z0 + d, wall);
    // лестницы
    int sx = x0 + t + 2, sz = z0 + t + 2;
    for (int f = 1; f < floors; f++) {
        fillBox(sx, yb + f * fh, sz, sx + 30, yb + f * fh + 2, sz + 8, M_AIR);
        int base = yb + (f - 1) * fh + 2;
        for (int i = 0; i < 10; i++) fillBox(sx + i * 3, base, sz, sx + i * 3 + 3, base + 2 * (i + 1), sz + 8, M_WOOD);
    }
    // окна
    for (int f = 0; f < floors; f++) {
        int wy = yb + f * fh + 6;
        for (int x = x0 + 10; x + 6 < x0 + w - 8; x += 13) {
            fillBox(x, wy, z0, x + 6, wy + 7, z0 + t, M_AIR); fillBox(x, wy, z0, x + 6, wy + 7, z0 + 1, M_GLASS);
            fillBox(x, wy, z0 + d - t, x + 6, wy + 7, z0 + d, M_AIR); fillBox(x, wy, z0 + d - 1, x + 6, wy + 7, z0 + d, M_GLASS);
        }
        for (int z = z0 + 10; z + 6 < z0 + d - 8; z += 13) {
            fillBox(x0, wy, z, x0 + t, wy + 7, z + 6, M_AIR); fillBox(x0, wy, z, x0 + 1, wy + 7, z + 6, M_GLASS);
            fillBox(x0 + w - t, wy, z, x0 + w, wy + 7, z + 6, M_AIR); fillBox(x0 + w - 1, wy, z, x0 + w, wy + 7, z + 6, M_GLASS);
        }
    }
    // двери
    fillBox(x0 + w / 2 - 6, yb + 2, z0, x0 + w / 2 + 6, yb + 18, z0 + t, M_AIR);
    fillBox(x0 + w / 2 - 6, yb + 2, z0 + d - t, x0 + w / 2 + 6, yb + 18, z0 + d, M_AIR);
    // перегородка
    int px = x0 + (int)(w * 0.68f);
    for (int f = 0; f < floors; f++) {
        int top = yb + (f + 1) * fh - (f == floors - 1 ? 2 : 0);
        fillBox(px, yb + f * fh + 2, z0 + t, px + 2, top, z0 + d - t, M_WHITE);
        fillBox(px, yb + f * fh + 2, z0 + d / 2 - 5, px + 2, yb + f * fh + 18, z0 + d / 2 + 5, M_AIR);
    }
    if (furnish) {
        for (int f = 0; f < floors; f++) {
            int fy = yb + f * fh + 2;
            int lox = (floors > 1) ? sx + 32 : x0 + t + 3, hix = x0 + w - t - 16;
            int loz = z0 + t + 3, hiz = z0 + d - t - 10;
            if (hix <= lox || hiz <= loz) continue;
            for (int k = 0; k < 7; k++) {
                int fx = lox + (int)(rf() * (hix - lox)), fz = loz + (int)(rf() * (hiz - loz));
                if (fx > px - 16 && fx < px + 4) continue;
                int kind = rnd() % 4;
                if (kind == 0) { fillBox(fx, fy + 6, fz, fx + 14, fy + 7, fz + 8, M_WOOD); for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) fillBox(fx + a * 13, fy, fz + b * 7, fx + a * 13 + 1, fy + 6, fz + b * 7 + 1, M_WOOD); }
                else if (kind == 1) { fillBox(fx, fy, fz, fx + 4, fy + 14, fz + 12, M_WOOD); fillBox(fx + 1, fy + 3, fz + 1, fx + 4, fy + 4, fz + 11, M_TRUNK); }
                else if (kind == 2) { fillBox(fx, fy, fz, fx + 6, fy + 6, fz + 6, M_WOOD); fillBox(fx + 1, fy + 6, fz + 1, fx + 5, fy + 10, fz + 5, M_WOOD); }
                else { fillBox(fx, fy, fz, fx + 14, fy + 4, fz + 6, M_BLUE); fillBox(fx, fy + 4, fz, fx + 3, fy + 9, fz + 6, M_BLUE); }
            }
        }
    }
    if (furnish) buildingDetails(x0, z0, w, d, floors, fh, wall, slab, roof, t);
}

// ---- мелкие объекты
static void tree(int cx, int cz, int h) {
    int y0 = GY + 1;
    fillBox(cx - 1, y0, cz - 1, cx + 3, y0 + 3, cz + 3, M_TRUNK);
    fillBox(cx, y0 + 3, cz, cx + 2, y0 + h, cz + 2, M_TRUNK);
    float R = 5.0f + rf() * 2.0f;
    for (int k = 0; k < 4; k++) {
        int ox = (k == 0) ? 0 : (int)rr(-4, 4), oz = (k == 0) ? 0 : (int)rr(-4, 4), oy = (k == 0) ? 0 : (int)rr(-4, 2);
        float r = (k == 0) ? R : R * rr(0.65f, 0.85f); int ri = (int)r + 1;
        int ty = y0 + h + oy;
        for (int dy = -ri; dy <= ri; dy++) for (int dz = -ri; dz <= ri; dz++) for (int dx = -ri; dx <= ri; dx++) {
            if (dx * dx + dy * dy * 1.3f + dz * dz >= r * r) continue;
            int x = cx + 1 + ox + dx, y = ty + dy, z = cz + 1 + oz + dz;
            if (inb(x, y, z) && !W[IDX(x, y, z)]) W[IDX(x, y, z)] = (hash01(x, y, z) < 0.35f) ? M_LEAF2 : M_LEAF;
        }
    }
    for (int i = 0; i < 3; i++) { int bx = (i - 1) * 2; fillBox(cx + bx, y0 + h - 3, cz, cx + bx + 1, y0 + h, cz + 1, M_TRUNK); }
}
static void carV(int x, int z, bool alongX, u8 col) {
    int y0 = GY + 1;
    auto B = [&](int u0, int ya, int v0, int u1, int yb2, int v1, u8 m) {
        if (alongX) fillBox(x + u0, ya, z + v0, x + u1, yb2, z + v1, m);
        else fillBox(x + v0, ya, z + u0, x + v1, yb2, z + u1, m);
    };
    B(0, y0 + 2, 0, 24, y0 + 7, 11, col); B(0, y0 + 2, 0, 24, y0 + 3, 11, M_BLACK);
    B(18, y0 + 6, 0, 24, y0 + 7, 11, col); B(6, y0 + 7, 1, 18, y0 + 11, 10, M_GLASS);
    B(5, y0 + 7, 1, 7, y0 + 10, 10, col); B(17, y0 + 7, 1, 19, y0 + 9, 10, M_GLASS);
    B(7, y0 + 10, 1, 8, y0 + 11, 10, col); B(8, y0 + 11, 1, 16, y0 + 12, 10, col); B(16, y0 + 10, 1, 17, y0 + 11, 10, col);
    B(11, y0 + 7, 0, 12, y0 + 11, 1, col); B(11, y0 + 7, 10, 12, y0 + 11, 11, col);
    B(24, y0 + 2, 1, 25, y0 + 4, 10, M_METAL); B(-1, y0 + 2, 1, 0, y0 + 4, 10, M_METAL); B(24, y0 + 4, 3, 25, y0 + 6, 8, M_BLACK);
    B(8, y0 + 3, 0, 9, y0 + 7, 1, M_BLACK); B(16, y0 + 3, 0, 17, y0 + 7, 1, M_BLACK); B(8, y0 + 3, 10, 9, y0 + 7, 11, M_BLACK); B(16, y0 + 3, 10, 17, y0 + 7, 11, M_BLACK);
    B(23, y0 + 4, 1, 24, y0 + 6, 3, M_YELLOW); B(23, y0 + 4, 8, 24, y0 + 6, 10, M_YELLOW);
    B(0, y0 + 4, 1, 1, y0 + 6, 3, M_ORANGE); B(0, y0 + 4, 8, 1, y0 + 6, 10, M_ORANGE); B(0, y0 + 3, 4, 1, y0 + 4, 7, M_WHITE);
    B(15, y0 + 7, -1, 16, y0 + 8, 0, M_BLACK); B(15, y0 + 7, 11, 16, y0 + 8, 12, M_BLACK);
    for (int u : {2, 17}) {
        B(u + 1, y0, 0, u + 4, y0 + 5, 2, M_BLACK); B(u, y0 + 1, 0, u + 5, y0 + 4, 2, M_BLACK); B(u + 2, y0 + 2, 0, u + 3, y0 + 3, 1, M_METAL);
        B(u + 1, y0, 9, u + 4, y0 + 5, 11, M_BLACK); B(u, y0 + 1, 9, u + 5, y0 + 4, 11, M_BLACK); B(u + 2, y0 + 2, 10, u + 3, y0 + 3, 11, M_METAL);
    }
}
static void crate(int x, int z, int s) {
    int y0 = GY + 1;
    fillBox(x, y0, z, x + s, y0 + s, z + s, M_WOOD);
    fillBox(x, y0 + s / 2, z, x + s, y0 + s / 2 + 1, z + s, M_TRUNK);
}
static void lamp(int x, int z) {
    int y0 = GY + 1;
    fillBox(x, y0, z, x + 1, y0 + 28, z + 1, M_METAL);
    fillBox(x - 3, y0 + 28, z, x + 4, y0 + 29, z + 1, M_METAL);
    fillBox(x - 3, y0 + 27, z, x - 2, y0 + 28, z + 1, M_YELLOW);
}
static void fenceLine(int x0, int z0, int x1, int z1) {
    int y0 = GY + 1;
    fillBox(x0, y0 + 5, z0, x1, y0 + 6, z1, M_WOOD);
    fillBox(x0, y0 + 9, z0, x1, y0 + 10, z1, M_WOOD);
    if (x1 - x0 > z1 - z0) for (int x = x0; x < x1; x += 8) fillBox(x, y0, z0, x + 1, y0 + 11, z0 + 1, M_WOOD);
    else for (int z = z0; z < z1; z += 8) fillBox(x0, y0, z, x0 + 1, y0 + 11, z + 1, M_WOOD);
}

static long totalBuild = 1;
static const int GEN_STAGES = 8;
static void decorateCity();
static void genCity(int s) {
    switch (s) {
    case 0: rngS = 777; genTerrain(); break;
    case 1: building(12, 12, 64, 52, 3, 20, M_CONC, M_DCONC, M_DCONC, 3, true); break;
    case 2:
        building(12, 70, 38, 16, 1, 30, M_WHITE, M_WOOD, M_ROOF, 2, true);
        building(56, 70, 28, 16, 1, 30, M_YELLOW, M_WOOD, M_ROOF, 2, true);
        break;
    case 3: building(140, 12, 70, 52, 3, 20, M_BRICK, M_CONC, M_ROOF, 3, true); break;
    case 4:
        building(140, 70, 38, 16, 1, 30, M_ORANGE, M_WOOD, M_ROOF, 2, true);
        building(184, 70, 30, 16, 1, 30, M_WHITE, M_WOOD, M_ROOF, 2, true);
        break;
    case 5: {
        building(12, 140, 76, 70, 1, 44, M_METAL, M_DCONC, M_METAL, 2, false);
        for (int i = 0; i < 18; i++) { int s2 = 8 + (int)(rf() * 5); int x = 20 + (int)(rf() * 52), z = 148 + (int)(rf() * 50); crate(x, z, s2); if (rf() < 0.5f) { int y0 = GY + 5; fillBox(x + 1, y0 + s2 - 4, z + 1, x + s2 - 1, y0 + s2 + 3, z + s2 - 1, M_WOOD); } }
        break; }
    case 6: building(140, 140, 60, 56, 3, 20, M_TILE, M_CONC, M_DCONC, 3, true); break;
    case 7: {
        const u8 cols[6] = {M_CARRED, M_BLUE, M_YELLOW, M_WHITE, M_GREEN, M_ORANGE};
        int xs[] = {20, 56, 150, 190}; int zs[] = {20, 56, 150, 190};
        for (int i = 0; i < 4; i++) { carV(xs[i], 96, true, cols[(i + 1) % 6]); carV(96, zs[i], false, cols[(i + 3) % 6]); }
        carV(30, 118, true, M_CARRED); carV(170, 118, true, M_BLUE); carV(118, 40, false, M_YELLOW); carV(118, 170, false, M_WHITE);
        for (int z = 20; z <= 60; z += 14) { tree(82, z, 12 + (int)(rf() * 6)); tree(136, z + 4, 12 + (int)(rf() * 6)); }
        for (int z = 150; z <= 200; z += 16) tree(136, z, 12 + (int)(rf() * 6));
        for (int x = 20; x <= 70; x += 18) tree(x, 100 - 14, 12 + (int)(rf() * 6));
        tree(96, 8, 14); tree(96, 214, 14); tree(214, 100, 14);
        for (int i = 0; i < 4; i++) { int zz = (i < 2) ? 30 + i * 30 : 150 + (i - 2) * 30; lamp(91, zz); lamp(133, zz); lamp(zz, 91); lamp(zz, 133); }
        crate(80, 20, 9); crate(80, 29, 9); crate(81, 20, 8); crate(205, 120, 9);
        decorateCity();
        fenceLine(10, 94, 40, 95); fenceLine(150, 66, 200, 67);
        totalBuild = 1;
        for (int y = GY + 1; y < NY; y++) for (int z = 0; z < NZ; z++) for (int x = 0; x < NX; x++) if (W[IDX(x, y, z)]) totalBuild++;
        break; }
    }
}

// ------------------------------------------------------------------ карты
static int curMap = 0;
static const char *MAPN[5] = {"ГОРОД", "ПРОМЗОНА", "ПОСЁЛОК", "ДАУНТАУН", "ПОЛИГОН"};
static const char *MAPD[5] = {"офисы, дома, машины", "склады, цистерны, труба", "домики, амбар, стога", "высотки со стеклом", "стенды для сноса"};
static const float SPAWN[5][4] = {{22.4f, 0.9f, 7.6f, -1.5708f}, {22.4f, 0.9f, 19.0f, 0.0f}, {21.6f, 0.9f, 25.0f, 0.0f}, {22.4f, 0.9f, 7.6f, -1.5708f}, {22.4f, 0.9f, 6.0f, 0.0f}};

static void countTotal() {
    totalBuild = 1;
    for (int y = GY + 1; y < NY; y++) for (int z = 0; z < NZ; z++) for (int x = 0; x < NX; x++) if (W[IDX(x, y, z)]) totalBuild++;
}
static void ground(u8 a, u8 b) {
    std::fill(W.begin(), W.end(), 0);
    for (int z = 0; z < NZ; z++) for (int x = 0; x < NX; x++) {
        W[IDX(x, 0, z)] = M_DCONC;
        for (int y = 1; y <= 2; y++) W[IDX(x, y, z)] = M_DIRT;
        W[IDX(x, GY, z)] = (hash01(x / 3, 0, z / 3) > 0.7f) ? b : a;
    }
}
static void cylinder(int cx, int cz, int y0, int y1, float r, float ri, u8 m) {
    int R = (int)r + 1;
    for (int z = -R; z <= R; z++) for (int x = -R; x <= R; x++) {
        float d2 = (float)(x * x + z * z);
        if (d2 > r * r || d2 < ri * ri) continue;
        for (int y = y0; y < y1; y++) if (inb(cx + x, y, cz + z)) W[IDX(cx + x, y, cz + z)] = m;
    }
}
static void sphereFill(int cx, int cy, int cz, float r, u8 m) {
    int R = (int)r + 1;
    for (int y = -R; y <= R; y++) for (int z = -R; z <= R; z++) for (int x = -R; x <= R; x++)
        if (x * x + y * y + z * z <= r * r && inb(cx + x, cy + y, cz + z)) W[IDX(cx + x, cy + y, cz + z)] = m;
}
static void tank(int cx, int cz, float r, int h, u8 m) {
    int y0 = GY + 1;
    cylinder(cx, cz, y0, y0 + h, r, r - 2, m);
    cylinder(cx, cz, y0, y0 + 2, r, 0, m);
    cylinder(cx, cz, y0 + h - 2, y0 + h, r, 0, m);
    cylinder(cx, cz, y0 + h, y0 + h + 3, 3, 0, M_METAL);
}
static void container(int x, int z, int level, bool alongX, u8 col) {
    int y = GY + 1 + level * 10;
    int lx = alongX ? 24 : 10, lz = alongX ? 10 : 24;
    fillBox(x, y, z, x + lx, y + 10, z + lz, col);
    if (alongX) fillBox(x + 1, y + 1, z + 1, x + lx, y + 9, z + lz - 1, M_AIR);
    else fillBox(x + 1, y + 1, z + 1, x + lx - 1, y + 9, z + lz, M_AIR);
}
static void truck(int x, int z, bool alongX, u8 col) {
    int y0 = GY + 1;
    auto B = [&](int u0, int ya, int v0, int u1, int yb2, int v1, u8 m) {
        if (alongX) fillBox(x + u0, ya, z + v0, x + u1, yb2, z + v1, m); else fillBox(x + v0, ya, z + u0, x + v1, yb2, z + u1, m);
    };
    B(0, y0 + 3, 0, 36, y0 + 5, 14, M_BLACK);
    B(26, y0 + 5, 0, 36, y0 + 16, 14, col);
    B(33, y0 + 10, 1, 36, y0 + 15, 13, M_GLASS);
    B(0, y0 + 5, 0, 25, y0 + 20, 14, M_WHITE);
    for (int u : {3, 10, 28}) { B(u, y0, 0, u + 5, y0 + 5, 2, M_BLACK); B(u, y0, 12, u + 5, y0 + 5, 14, M_BLACK); }
}
static void cottage(int x0, int z0, int w, int d, int H, u8 wall, u8 roof) {
    int yb = GY + 1, t = 2;
    fillBox(x0, yb, z0, x0 + w, yb + H, z0 + d, wall);
    fillBox(x0 + t, yb + 2, z0 + t, x0 + w - t, yb + H, z0 + d - t, M_AIR);
    fillBox(x0 + t, yb, z0 + t, x0 + w - t, yb + 2, z0 + d - t, M_WOOD);
    fillBox(x0 + t, yb + H - 1, z0 + t, x0 + w - t, yb + H, z0 + d - t, M_WOOD);
    for (int x = x0 + 8; x + 6 < x0 + w - 6; x += 12) {
        fillBox(x, yb + 8, z0, x + 6, yb + 15, z0 + t, M_AIR); fillBox(x, yb + 8, z0, x + 6, yb + 15, z0 + 1, M_GLASS);
        fillBox(x, yb + 8, z0 + d - t, x + 6, yb + 15, z0 + d, M_AIR); fillBox(x, yb + 8, z0 + d - 1, x + 6, yb + 15, z0 + d, M_GLASS);
    }
    for (int z = z0 + 8; z + 6 < z0 + d - 6; z += 12) {
        fillBox(x0, yb + 8, z, x0 + t, yb + 15, z + 6, M_AIR); fillBox(x0, yb + 8, z, x0 + 1, yb + 15, z + 6, M_GLASS);
        fillBox(x0 + w - t, yb + 8, z, x0 + w, yb + 15, z + 6, M_AIR); fillBox(x0 + w - 1, yb + 8, z, x0 + w, yb + 15, z + 6, M_GLASS);
    }
    fillBox(x0 + w / 2 - 4, yb + 2, z0, x0 + w / 2 + 4, yb + 18, z0 + t, M_AIR);
    for (int k = 0; k < d / 2 + 3; k++) {
        int y = yb + H + k, zA = z0 - 2 + k, zB = z0 + d + 2 - k;
        if (zA + 3 > zB) break;
        fillBox(x0 - 2, y, zA, x0 + w + 2, y + 1, zA + 3, roof);
        fillBox(x0 - 2, y, zB - 3, x0 + w + 2, y + 1, zB, roof);
        if (z0 + k < z0 + d - k) { fillBox(x0, y, z0 + k, x0 + t, y + 1, z0 + d - k, wall); fillBox(x0 + w - t, y, z0 + k, x0 + w, y + 1, z0 + d - k, wall); }
    }
    {   // детали коттеджа
        int cxx = x0 + w / 2;
        fillBox(cxx - 9, yb, z0 - 6, cxx + 9, yb + 2, z0, M_WOOD);
        fillBox(cxx - 9, yb + 2, z0 - 6, cxx - 8, yb + 18, z0 - 5, M_WHITE); fillBox(cxx + 8, yb + 2, z0 - 6, cxx + 9, yb + 18, z0 - 5, M_WHITE);
        fillBox(cxx - 10, yb + 18, z0 - 7, cxx + 10, yb + 20, z0 + 1, roof);
        fillBox(cxx - 4, yb + 2, z0 - 6, cxx + 4, yb + 18, z0 + t, M_AIR);
        fillBox(cxx - 4, yb + 18, z0 - 1, cxx + 4, yb + 19, z0 + 1, M_WHITE);
        for (int x = x0 + 8; x + 6 < x0 + w - 6; x += 12) {
            if (x + 6 > cxx - 10 && x < cxx + 10) continue;
            fillBox(x - 2, yb + 8, z0 - 1, x - 1, yb + 15, z0, M_TRUNK); fillBox(x + 7, yb + 8, z0 - 1, x + 8, yb + 15, z0, M_TRUNK);
            fillBox(x - 1, yb + 6, z0 - 2, x + 7, yb + 8, z0, M_WOOD); fillBox(x, yb + 8, z0 - 2, x + 6, yb + 9, z0 - 1, M_CARRED);
            fillBox(x - 1, yb + 15, z0 - 1, x + 7, yb + 16, z0, M_WHITE);
        }
        int chx = x0 + w - 9, chz = z0 + d / 2 - 7;
        fillBox(chx, yb + H - 1, chz, chx + 4, yb + H + d / 2 + 5, chz + 4, M_BRICK); fillBox(chx - 1, yb + H + d / 2 + 5, chz - 1, chx + 5, yb + H + d / 2 + 6, chz + 5, M_DCONC);
    }
    // мебель
    int fy = yb + 2;
    fillBox(x0 + 6, fy, z0 + d - 12, x0 + 20, fy + 5, z0 + d - 5, M_BLUE);
    fillBox(x0 + w - 16, fy, z0 + 5, x0 + w - 6, fy + 6, z0 + 14, M_WOOD);
    fillBox(x0 + w / 2 - 4, fy + 5, z0 + d / 2 - 3, x0 + w / 2 + 6, fy + 6, z0 + d / 2 + 4, M_WOOD);
}
static void haystack(int cx, int cz, float r) {
    int y0 = GY + 1; int R = (int)r + 1;
    for (int y = 0; y <= R; y++) for (int z = -R; z <= R; z++) for (int x = -R; x <= R; x++)
        if (x * x + z * z + y * y * 1.8f <= r * r && inb(cx + x, y0 + y, cz + z)) W[IDX(cx + x, y0 + y, cz + z)] = M_YELLOW;
}
static bool freeSpot(int x, int z, int s) {
    for (int dz = -s; dz <= s; dz += s) for (int dx = -s; dx <= s; dx += s) if (getv(x + dx, GY + 1, z + dz)) return false;
    return true;
}
// ---- реалистичные модели: люди, техника, уличные объекты
static void person(int x, int z, u8 shirt, u8 pants, u8 hair) {
    int y0 = GY + 1;
    fillBox(x + 1, y0, z, x + 3, y0 + 5, z + 2, pants); fillBox(x + 3, y0, z, x + 5, y0 + 5, z + 2, pants);
    fillBox(x + 1, y0, z - 1, x + 3, y0 + 1, z + 2, M_BLACK); fillBox(x + 3, y0, z - 1, x + 5, y0 + 1, z + 2, M_BLACK);
    fillBox(x + 1, y0 + 5, z, x + 5, y0 + 9, z + 2, shirt);
    fillBox(x, y0 + 5, z, x + 1, y0 + 9, z + 2, shirt); fillBox(x + 5, y0 + 5, z, x + 6, y0 + 9, z + 2, shirt);
    fillBox(x, y0 + 4, z, x + 1, y0 + 5, z + 2, M_SKIN); fillBox(x + 5, y0 + 4, z, x + 6, y0 + 5, z + 2, M_SKIN);
    fillBox(x + 1, y0 + 9, z, x + 5, y0 + 12, z + 3, M_SKIN);
    fillBox(x + 1, y0 + 11, z, x + 5, y0 + 12, z + 3, hair); fillBox(x + 1, y0 + 9, z, x + 5, y0 + 12, z + 1, hair);
    fillBox(x + 2, y0 + 10, z + 2, x + 3, y0 + 11, z + 3, M_BLACK); fillBox(x + 3, y0 + 10, z + 2, x + 4, y0 + 11, z + 3, M_BLACK);
}
static void placePeople(int n, int x0, int z0, int x1, int z1) {
    const u8 sh[6] = {M_CARRED, M_BLUE, M_GREEN, M_ORANGE, M_YELLOW, M_WHITE}, pa[3] = {M_BLACK, M_BLUE, M_DCONC}, ha[3] = {M_BLACK, M_TRUNK, M_YELLOW};
    for (int i = 0, tries = 0; i < n && tries < 200; tries++) {
        int x = x0 + (int)(rf() * (x1 - x0)), z = z0 + (int)(rf() * (z1 - z0));
        if (!freeSpot(x + 3, z + 1, 4)) continue;
        person(x, z, sh[rnd() % 6], pa[rnd() % 3], ha[rnd() % 3]); i++;
    }
}
static void bench(int x, int z, bool alongX) {
    int y0 = GY + 1;
    auto B = [&](int u0, int ya, int v0, int u1, int yb2, int v1, u8 m) {
        if (alongX) fillBox(x + u0, ya, z + v0, x + u1, yb2, z + v1, m); else fillBox(x + v0, ya, z + u0, x + v1, yb2, z + u1, m);
    };
    B(0, y0 + 3, 0, 12, y0 + 4, 4, M_WOOD); B(0, y0 + 4, 0, 12, y0 + 8, 1, M_WOOD);
    B(1, y0, 0, 2, y0 + 3, 4, M_METAL); B(10, y0, 0, 11, y0 + 3, 4, M_METAL);
}
static void bin(int x, int z) { int y0 = GY + 1; cylinder(x, z, y0, y0 + 6, 2.2f, 0, M_GREEN); cylinder(x, z, y0 + 6, y0 + 7, 2.6f, 0, M_BLACK); }
static void barrel(int x, int z, int level) { int y0 = GY + 1 + level * 9; cylinder(x, z, y0, y0 + 9, 2.8f, 0, M_CARRED); cylinder(x, z, y0 + 3, y0 + 4, 3.0f, 0, M_BLACK); cylinder(x, z, y0 + 6, y0 + 7, 3.0f, 0, M_BLACK); }
static void hydrant(int x, int z) {
    int y0 = GY + 1;
    fillBox(x, y0, z, x + 3, y0 + 6, z + 3, M_CARRED); fillBox(x - 1, y0 + 3, z + 1, x + 4, y0 + 4, z + 2, M_CARRED); fillBox(x + 1, y0 + 6, z + 1, x + 2, y0 + 7, z + 2, M_YELLOW);
}
static void trafficLight(int x, int z) {
    int y0 = GY + 1;
    fillBox(x, y0, z, x + 1, y0 + 26, z + 1, M_METAL); fillBox(x - 10, y0 + 24, z, x + 1, y0 + 25, z + 1, M_METAL);
    fillBox(x - 12, y0 + 18, z - 1, x - 9, y0 + 25, z + 2, M_BLACK);
    fillBox(x - 11, y0 + 23, z + 2, x - 10, y0 + 24, z + 3, M_CARRED); fillBox(x - 11, y0 + 21, z + 2, x - 10, y0 + 22, z + 3, M_YELLOW); fillBox(x - 11, y0 + 19, z + 2, x - 10, y0 + 20, z + 3, M_GREEN);
}
static void busStop(int x, int z) {
    int y0 = GY + 1;
    fillBox(x, y0 + 14, z, x + 20, y0 + 15, z + 6, M_METAL);
    for (int px : {0, 19}) for (int pz : {0, 5}) fillBox(x + px, y0, z + pz, x + px + 1, y0 + 14, z + pz + 1, M_METAL);
    fillBox(x + 1, y0 + 3, z, x + 19, y0 + 14, z + 1, M_GLASS);
    fillBox(x + 3, y0 + 8, z + 4, x + 17, y0 + 9, z + 5, M_BLUE);
    bench(x + 4, z + 2, true);
}
static void fountain(int cx, int cz) {
    int y0 = GY + 1;
    cylinder(cx, cz, y0, y0 + 3, 12, 10, M_CONC); cylinder(cx, cz, y0, y0 + 2, 10, 0, M_BLUE);
    cylinder(cx, cz, y0 + 2, y0 + 10, 2, 0, M_CONC); cylinder(cx, cz, y0 + 10, y0 + 12, 5, 0, M_CONC); cylinder(cx, cz, y0 + 12, y0 + 13, 4, 0, M_BLUE);
}
static void windmill(int cx, int cz) {
    int y0 = GY + 1;
    for (int k = 0; k < 44; k++) { float r = 8.0f - k * 0.07f; cylinder(cx, cz, y0 + k, y0 + k + 1, r, r - 2.0f, k < 6 ? M_BRICK : M_WHITE); }
    cylinder(cx, cz, y0, y0 + 2, 8, 0, M_CONC);
    for (int k = 0; k < 7; k++) cylinder(cx, cz, y0 + 44 + k, y0 + 45 + k, 5.0f - k * 0.7f, 0, M_ROOF);
    fillBox(cx - 2, y0 + 46, cz - 10, cx + 2, y0 + 50, cz - 5, M_WOOD);
    fillBox(cx - 1, y0 + 26, cz - 12, cx + 1, y0 + 70, cz - 11, M_WOOD); fillBox(cx - 22, y0 + 47, cz - 12, cx + 22, y0 + 49, cz - 11, M_WOOD);
    fillBox(cx + 1, y0 + 52, cz - 12, cx + 9, y0 + 68, cz - 11, M_WHITE); fillBox(cx - 9, y0 + 28, cz - 12, cx - 1, y0 + 44, cz - 11, M_WHITE);
    fillBox(cx - 21, y0 + 49, cz - 12, cx - 7, y0 + 57, cz - 11, M_WHITE); fillBox(cx + 7, y0 + 40, cz - 12, cx + 21, y0 + 48, cz - 11, M_WHITE);
}
static void crane(int x, int z) {
    int y0 = GY + 1;
    for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) fillBox(x + a * 5, y0, z + b * 5, x + a * 5 + 1, y0 + 96, z + b * 5 + 1, M_YELLOW);
    for (int k = 4; k < 96; k += 8) { fillBox(x, y0 + k, z, x + 6, y0 + k + 1, z + 1, M_YELLOW); fillBox(x, y0 + k, z + 5, x + 6, y0 + k + 1, z + 6, M_YELLOW); fillBox(x, y0 + k, z, x + 1, y0 + k + 1, z + 6, M_YELLOW); fillBox(x + 5, y0 + k, z, x + 6, y0 + k + 1, z + 6, M_YELLOW); }
    fillBox(x - 36, y0 + 96, z + 2, x + 56, y0 + 99, z + 4, M_YELLOW); fillBox(x - 36, y0 + 99, z + 2, x + 56, y0 + 100, z + 3, M_YELLOW);
    fillBox(x - 40, y0 + 88, z + 1, x - 30, y0 + 99, z + 5, M_CONC); fillBox(x - 2, y0 + 92, z - 2, x + 8, y0 + 98, z + 8, M_ORANGE);
    fillBox(x + 40, y0 + 56, z + 3, x + 41, y0 + 96, z + 4, M_BLACK); fillBox(x + 38, y0 + 52, z + 2, x + 44, y0 + 56, z + 5, M_YELLOW);
}
static void van(int x, int z, bool alongX, u8 col) {
    int y0 = GY + 1;
    auto B = [&](int u0, int ya, int v0, int u1, int yb2, int v1, u8 m) {
        if (alongX) fillBox(x + u0, ya, z + v0, x + u1, yb2, z + v1, m); else fillBox(x + v0, ya, z + u0, x + v1, yb2, z + u1, m);
    };
    B(0, y0 + 2, 0, 26, y0 + 16, 12, col); B(0, y0 + 2, 0, 26, y0 + 4, 12, M_BLACK);
    B(25, y0 + 9, 1, 26, y0 + 14, 11, M_GLASS); B(15, y0 + 10, 0, 25, y0 + 14, 1, M_GLASS); B(15, y0 + 10, 11, 25, y0 + 14, 12, M_GLASS);
    B(26, y0 + 2, 1, 27, y0 + 4, 11, M_METAL); B(-1, y0 + 2, 1, 0, y0 + 4, 11, M_METAL);
    B(25, y0 + 5, 1, 26, y0 + 7, 3, M_YELLOW); B(25, y0 + 5, 9, 26, y0 + 7, 11, M_YELLOW);
    B(0, y0 + 5, 1, 1, y0 + 7, 3, M_ORANGE); B(0, y0 + 5, 9, 1, y0 + 7, 11, M_ORANGE);
    for (int u : {3, 19}) { B(u + 1, y0, 0, u + 4, y0 + 5, 2, M_BLACK); B(u, y0 + 1, 0, u + 5, y0 + 4, 2, M_BLACK); B(u + 2, y0 + 2, 0, u + 3, y0 + 3, 1, M_METAL);
                             B(u + 1, y0, 10, u + 4, y0 + 5, 12, M_BLACK); B(u, y0 + 1, 10, u + 5, y0 + 4, 12, M_BLACK); B(u + 2, y0 + 2, 11, u + 3, y0 + 3, 12, M_METAL); }
}



static void decorateCity() {
    for (int z : {45, 165}) { bench(91, z, false); bench(133, z + 8, false); }
    bin(92, 78); bin(132, 180); bin(92, 138); hydrant(93, 70); hydrant(133, 170);
    trafficLight(92, 92); trafficLight(133, 92); trafficLight(92, 133); trafficLight(133, 133);
    busStop(60, 86); van(150, 118, true, M_WHITE);

}

static void genIndustrial(int s) {
    switch (s) {
    case 0:
        rngS = 101; ground(M_DCONC, M_CONC);
        for (int z = 0; z < NZ; z++) for (int x = 0; x < NX; x++) if (x < 6 || z < 6 || x >= NX - 6 || z >= NZ - 6) W[IDX(x, GY, z)] = M_GRASS;
        for (int x = 96; x < 128; x++) for (int z = 6; z < NZ - 6; z++) if (x == 111 || x == 112) { if ((z / 8) % 2 == 0) W[IDX(x, GY, z)] = M_LINE; }
        break;
    case 1:
        building(10, 10, 84, 64, 1, 52, M_METAL, M_DCONC, M_METAL, 2, false);
        for (int i = 0; i < 16; i++) crate(18 + (int)(rf() * 62), 18 + (int)(rf() * 40), 8 + (int)(rf() * 5));
        break;
    case 2:
        building(130, 10, 84, 64, 1, 46, M_BRICK, M_DCONC, M_DCONC, 3, false);
        for (int i = 0; i < 6; i++) { int x = 140 + i * 12, z = 20 + (i % 3) * 16; fillBox(x, GY + 3, z, x + 8, GY + 14, z + 10, M_METAL); fillBox(x + 1, GY + 14, z + 1, x + 7, GY + 18, z + 9, M_ORANGE); }
        break;
    case 3:
        tank(34, 130, 14, 52, M_METAL); tank(70, 130, 14, 44, M_WHITE); tank(34, 172, 14, 60, M_METAL); tank(70, 172, 14, 40, M_BLUE);
        fillBox(48, GY + 10, 129, 56, GY + 13, 132, M_METAL); fillBox(48, GY + 10, 171, 56, GY + 13, 174, M_METAL);
        fillBox(33, GY + 10, 144, 36, GY + 13, 158, M_METAL);
        break;
    case 4: {
        int y0 = GY + 1;
        cylinder(180, 170, y0, y0 + 6, 12, 0, M_CONC);
        cylinder(180, 170, y0 + 6, y0 + 104, 9, 6, M_BRICK);
        for (int k = 14; k < 100; k += 22) cylinder(180, 170, y0 + k, y0 + k + 4, 9, 6, M_ORANGE);
        break; }
    case 5: {
        const u8 cc[5] = {M_CARRED, M_BLUE, M_GREEN, M_ORANGE, M_YELLOW};
        for (int i = 0; i < 4; i++) for (int j = 0; j < 3; j++) {
            int hgt = 1 + (int)(rf() * 3);
            for (int l = 0; l < hgt; l++) container(130 + i * 27, 88 + j * 14, l, true, cc[rnd() % 5]);
        }
        for (int i = 0; i < 3; i++) container(14 + i * 27, 196, 0, false, cc[i]);
        break; }
    case 6:
        building(96, 140, 44, 32, 2, 24, M_TILE, M_CONC, M_DCONC, 3, true);
        truck(20, 90, true, M_CARRED); truck(60, 92, true, M_BLUE); truck(160, 150, false, M_YELLOW);
        break;
    case 7:
        for (int i = 0; i < 8; i++) lamp(8 + i * 28, 80);
        fenceLine(6, 214, 100, 215); fenceLine(130, 214, 216, 215);
        crane(80, 100); van(40, 100, true, M_BLUE); van(150, 150, false, M_CARRED);
        for (int i = 0; i < 4; i++) for (int j = 0; j < 3 - i; j++) barrel(120 + i * 6 + j * 0, 56 + j * 0, 0);
        for (int i = 0; i < 5; i++) barrel(175 + i * 6, 190, 0); for (int i = 0; i < 4; i++) barrel(178 + i * 6, 190, 1);

        tree(10, 100, 14); tree(210, 100, 14); tree(10, 150, 14); tree(210, 60, 14);
        countTotal();
        break;
    }
}

static void genVillage(int s) {
    switch (s) {
    case 0:
        rngS = 202; ground(M_GRASS, M_GRASS2);
        for (int z = 0; z < NZ; z++) for (int x = 0; x < NX; x++) if ((z >= 100 && z < 116) || (x >= 100 && x < 116)) W[IDX(x, GY, z)] = (hash01(x, 1, z) > 0.8f) ? M_SIDEW : M_DIRT;
        break;
    case 1: cottage(14, 24, 34, 24, 26, M_WHITE, M_ROOF); cottage(60, 28, 30, 22, 26, M_YELLOW, M_ROOF); break;
    case 2: cottage(130, 22, 34, 24, 26, M_ORANGE, M_ROOF); cottage(176, 26, 32, 24, 26, M_WHITE, M_BRICK); break;
    case 3: cottage(16, 140, 32, 22, 26, M_YELLOW, M_ROOF); cottage(60, 144, 30, 22, 26, M_WHITE, M_ROOF); cottage(24, 182, 34, 22, 26, M_TILE, M_ROOF); break;
    case 4: cottage(134, 142, 34, 24, 26, M_WHITE, M_ROOF); cottage(180, 146, 30, 22, 26, M_ORANGE, M_ROOF); break;
    case 5: cottage(130, 176, 56, 36, 36, M_CARRED, M_WOOD); haystack(120, 196, 9); haystack(108, 206, 7); haystack(204, 130, 8); break;
    case 6:
        carV(40, 104, true, M_BLUE); carV(150, 104, true, M_CARRED); carV(104, 40, false, M_WHITE); carV(104, 160, false, M_GREEN);
        for (int i = 0; i < 40; i++) { int x = 6 + (int)(rf() * 210), z = 6 + (int)(rf() * 210); if ((x > 92 && x < 124) || (z > 92 && z < 124)) continue; if (freeSpot(x, z, 8)) tree(x, z, 12 + (int)(rf() * 8)); }
        break;
    case 7:
        fenceLine(10, 60, 100, 61); fenceLine(124, 60, 216, 61); fenceLine(10, 134, 100, 135); fenceLine(124, 134, 216, 135);
        fenceLine(10, 20, 11, 60); fenceLine(124, 100, 125, 134);
        windmill(160, 80); fountain(60, 108); bench(40, 96, true); bench(80, 118, true); van(180, 104, true, M_YELLOW);

        countTotal();
        break;
    }
}

static void genDowntown(int s) {
    switch (s) {
    case 0: rngS = 303; genTerrain(); break;
    case 1: building(12, 12, 70, 70, 5, 20, M_GLASS, M_CONC, M_DCONC, 3, true); break;
    case 2: building(142, 12, 66, 70, 4, 20, M_TILE, M_CONC, M_DCONC, 3, true); break;
    case 3: building(12, 142, 70, 66, 5, 20, M_BLUE, M_CONC, M_DCONC, 3, true); break;
    case 4: building(142, 142, 66, 66, 3, 20, M_GLASS, M_DCONC, M_DCONC, 3, true); break;
    case 5: {
        const u8 cols[6] = {M_CARRED, M_BLUE, M_YELLOW, M_WHITE, M_GREEN, M_ORANGE};
        for (int i = 0; i < 4; i++) { carV(20 + i * 50, 96, true, cols[i % 6]); carV(96, 30 + i * 52, false, cols[(i + 2) % 6]); carV(40 + i * 40, 118, true, cols[(i + 4) % 6]); }
        break; }
    case 6:
        for (int i = 0; i < 4; i++) { int zz = 30 + i * 52; lamp(91, zz); lamp(133, zz); lamp(zz, 91); lamp(zz, 133); }
        for (int z = 20; z <= 70; z += 18) { tree(88, z, 12); tree(134, z + 90, 12); }
        break;
    case 7:
        fountain(112, 112); bench(96, 96, true); bench(128, 126, true);
        trafficLight(92, 92); trafficLight(133, 92); trafficLight(92, 133); trafficLight(133, 133);
        busStop(60, 86);
        countTotal(); break;
    }
}

static void genRange(int s) {
    int y0 = GY + 1;
    switch (s) {
    case 0: rngS = 404; ground(M_DCONC, M_CONC); for (int z = 0; z < NZ; z++) for (int x = 0; x < NX; x++) if (x < 5 || z < 5 || x >= NX - 5 || z >= NZ - 5) W[IDX(x, GY, z)] = M_GRASS; break;
    case 1: fillBox(20, y0, 70, 100, y0 + 36, 73, M_BRICK); fillBox(104, y0, 70, 108, y0 + 36, 73, M_CONC); break;
    case 2:
        for (int l = 0; l < 28; l++) for (int b = 0; b < 3; b++) {
            if (l % 2 == 0) fillBox(120, y0 + l * 3, 70 + b * 6, 138, y0 + l * 3 + 3, 76 + b * 6, M_WOOD);
            else fillBox(120 + b * 6, y0 + l * 3, 70, 126 + b * 6, y0 + l * 3 + 3, 88, M_TRUNK);
        }
        break;
    case 3:
        for (int r = 0; r < 6; r++) for (int i = 0; i < 6 - r; i++) crate(30 + r * 4 + i * 8, 110, 8);
        for (int r = 1; r < 6; r++) for (int i = 0; i < 6 - r; i++) { int x = 30 + r * 4 + i * 8; fillBox(x, y0 + r * 8, 110, x + 8, y0 + r * 8 + 8, 118, M_WOOD); fillBox(x, y0 + r * 8 + 4, 110, x + 8, y0 + r * 8 + 5, 118, M_TRUNK); }
        for (int r = 0; r < 6; r++) for (int i = 0; i < 12; i++) { int x = 110 + i * 8; fillBox(x, y0 + r * 8, 110, x + 8, y0 + r * 8 + 8, 118, ((i + r) & 1) ? M_WOOD : M_TRUNK); }
        break;
    case 4: {
        const u8 cols[6] = {M_CARRED, M_BLUE, M_YELLOW, M_WHITE, M_GREEN, M_ORANGE};
        for (int i = 0; i < 6; i++) carV(14 + i * 34, 150, true, cols[i]);
        fillBox(190, y0, 60, 198, y0 + 100, 68, M_CONC);
        for (int i = 0; i < 14; i++) fillBox(30 + i * 10, y0, 180, 32 + i * 10, y0 + 28, 194, M_BRICK);
        break; }
    case 5:
        fillBox(124, y0, 170, 130, y0 + 40, 176, M_CONC); fillBox(190, y0, 170, 196, y0 + 40, 176, M_CONC);
        fillBox(118, y0 + 40, 166, 202, y0 + 45, 182, M_DCONC);
        fillBox(118, y0 + 45, 166, 202, y0 + 48, 167, M_METAL); fillBox(118, y0 + 45, 181, 202, y0 + 48, 182, M_METAL);
        break;
    case 6: sphereFill(170, y0 + 18, 30, 18, M_METAL); sphereFill(100, y0 + 10, 40, 10, M_CARRED); break;
    case 7:
        for (int i = 0; i < 4; i++) for (int j = 0; j < 4 - i; j++) barrel(186 + i * 6 + j * 3, 110 + j * 0, i);
        fillBox(100, y0, 40, 140, y0 + 30, 41, M_GLASS); fillBox(100, y0, 46, 140, y0 + 30, 47, M_GLASS); countTotal(); break;
    }
}

static void genStep(int s) {
    switch (curMap) {
    case 0: genCity(s); break;
    case 1: genIndustrial(s); break;
    case 2: genVillage(s); break;
    case 3: genDowntown(s); break;
    default: genRange(s); break;
    }
}

// ------------------------------------------------------------------ интерфейс
struct Settings { float sens = 0.0030f, fov = 75, shake = 1.0f, dist = 70, vol = 0.8f, shadows = 1.0f; } S;
enum State { ST_LOADING, ST_MENU, ST_SETTINGS, ST_GAME, ST_PAUSE, ST_MAPS };
static State state = ST_LOADING, prevState = ST_MENU, loadTarget = ST_MENU;

static Font gFont; static bool fontOK = false;
static const Color ACC = {255, 196, 40, 255};

static void loadFont() {
    const char *paths[] = {"C:/Windows/Fonts/segoeuib.ttf", "C:/Windows/Fonts/arialbd.ttf", "C:/Windows/Fonts/arial.ttf",
                           "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"};
    std::vector<int> cps;
    for (int c = 32; c < 256; c++) cps.push_back(c);
    for (int c = 0x400; c < 0x460; c++) cps.push_back(c);
    cps.push_back(0x2014); cps.push_back(0x2022);
    for (const char *p : paths) {
        if (!FileExists(p)) continue;
        gFont = LoadFontEx(p, 56, cps.data(), (int)cps.size());
        if (gFont.texture.id > 0 && gFont.glyphCount > 0) { fontOK = true; SetTextureFilter(gFont.texture, TEXTURE_FILTER_BILINEAR); break; }
    }
}
static void T(const char *s, float x, float y, float size, Color c) {
    if (fontOK) DrawTextEx(gFont, s, Vector2{x, y}, size, size * 0.04f, c); else DrawText(s, (int)x, (int)y, (int)size, c);
}
static float TW(const char *s, float size) {
    if (fontOK) return MeasureTextEx(gFont, s, size, size * 0.04f).x;
    return (float)MeasureText(s, (int)size);
}

static void shot(const char *name) {
    rlDrawRenderBatchActive();
    Image im = LoadImageFromScreen();
    char p[160]; snprintf(p, sizeof(p), "shots/%s", name);
    ExportImage(im, p); UnloadImage(im);
}

static int menuList(const char **items, int n, float x, float y0, float size, float step) {
    Vector2 m = GetMousePosition(); int clicked = -1;
    for (int i = 0; i < n; i++) {
        float y = y0 + i * step, w = TW(items[i], size);
        bool hov = m.x >= x - 10 && m.x <= x + w + 30 && m.y >= y - 4 && m.y <= y + size * 1.25f;
        if (hov) { DrawRectangle((int)(x - 22), (int)(y + size * 0.12f), (int)(size * 0.14f), (int)(size * 0.76f), ACC); }
        T(items[i], x + (hov ? 8 : 0), y, size, hov ? ACC : Color{235, 235, 235, 255});
        if (hov && IsMouseButtonPressed(MOUSE_BUTTON_LEFT)) clicked = i;
    }
    return clicked;
}

// ------------------------------------------------------------------ игрок и инструменты
struct Player { Vector3 pos{0, 0, 0}, vel{0, 0, 0}; float yaw = 0, pitch = 0; bool ground = false; } pl;
static float vmKick = 0, vmBob = 0;
static int tool = 0; static float cool = 0, swing = 0; static bool swingHit = false;
static const char *TOOLN[8] = {"КУВАЛДА", "ВИНТОВКА", "ГРАНАТА", "РАКЕТНИЦА", "C4", "ДРОБОВИК", "РЕЗАК", "ШАР"};
static const char *TOOLH[8] = {"ЛКМ — удар", "ЛКМ (держать) — огонь", "ЛКМ — бросить", "ЛКМ — выстрел", "ЛКМ — поставить    ПКМ — взорвать", "ЛКМ — залп", "ЛКМ (держать) — резать", "ЛКМ — бросить разрушающий шар"};
static float gameT = 0; static int skipMouse = 0; static int gameFrames = 0;
static bool fakeL = false, fakeLP = false, fakeRP = false, video = false;
static int videoMap = 0;
static void videoScript2(int g) {
    fakeL = fakeLP = fakeRP = false;
    auto in = [&](int a, int b) { return g >= a && g < b; };
    auto at = [&](int a) { return g == a; };
    float k = std::min(1.0f, g / 200.0f);
    pl.pos.x = 21.6f + (19.0f - 21.6f) * k; pl.pos.z = 25.0f + 4.0f * k; pl.vel.x = pl.vel.z = 0;
    float ky = std::min(1.0f, g / 150.0f);
    pl.yaw = 0.0f + (-0.9f) * ky + (g < 150 ? 0.15f * sinf(g * 0.07f) : 0.0f);
    pl.pitch = 0.08f;
    if (in(205, 245)) pl.pitch = 0.2f;
    if (g < 160) tool = 0; else if (g < 200) tool = 5; else if (g < 260) tool = 3; else if (g < 300) tool = 2;
    else if (g < 370) tool = 7; else if (g < 430) tool = 4; else tool = 6;
    if (at(170) || at(185)) fakeLP = true;
    if (at(210) || at(240)) fakeLP = true;
    if (at(270)) fakeLP = true;
    if (at(320) || at(335) || at(350)) fakeLP = true;
    if (at(380) || at(395)) fakeLP = true;
    if (at(415)) fakeRP = true;
    if (in(440, 500)) { fakeL = true; pl.yaw += 0.25f * sinf((g - 440) * 0.12f); }
}
static void videoScript(int g) {
    if (videoMap == 2) { videoScript2(g); return; }
    fakeL = fakeLP = fakeRP = false;
    auto in = [&](int a, int b) { return g >= a && g < b; };
    auto at = [&](int a) { return g == a; };
    float x = 22.4f;
    if (g >= 60 && g < 100) x = 22.4f + (17.8f - 22.4f) * (g - 60) / 40.0f;
    else if (g >= 100 && g < 520) x = 17.8f;
    else if (g >= 520) x = 17.8f + (22.4f - 17.8f) * std::min(1.0f, (g - 520) / 60.0f);
    pl.pos.x = x; pl.pos.z = 7.6f; pl.vel.x = pl.vel.z = 0;
    pl.yaw = -1.5708f + (g < 60 ? 0.35f * sinf(g * 0.08f) : 0.0f);
    pl.pitch = 0.05f;
    if (in(320, 345)) pl.pitch = 0.25f;
    if (in(350, 375)) pl.pitch = 0.4f;
    if (in(430, 460)) pl.pitch = 0.1f;
    if (in(470, 520)) { pl.pitch = 0.1f + 0.15f * sinf((g - 470) * 0.2f); pl.yaw += 0.2f * sinf((g - 470) * 0.13f); }
    if (g >= 540) pl.pitch = 0.3f;
    if (g < 150) tool = 0; else if (g < 208) tool = 1; else if (g < 238) tool = 5; else if (g < 300) tool = 2;
    else if (g < 348) tool = 3; else if (g < 375) tool = 3; else if (g < 428) tool = 4; else if (g < 465) tool = 7; else if (g < 525) tool = 6;
    if (at(100) || at(115) || at(130) || at(145)) fakeLP = true;
    if (in(160, 205)) fakeL = true;
    if (at(210) || at(225)) fakeLP = true;
    if (at(240)) fakeLP = true;
    if (at(320) || at(350)) fakeLP = true;
    if (at(380) || at(395)) fakeLP = true;
    if (at(420)) fakeRP = true;
    if (at(430) || at(445)) fakeLP = true;
    if (in(470, 520)) fakeL = true;
    if (g == 150) tool = 1;
}

static Vector3 fwdVec() { float cp = cosf(pl.pitch); return Vector3{sinf(pl.yaw) * cp, sinf(pl.pitch), cosf(pl.yaw) * cp}; }
static bool pcol(Vector3 p) {
    const float r = 0.3f, h = 1.75f;
    int x0 = (int)floorf((p.x - r) / VS), x1 = (int)floorf((p.x + r) / VS);
    int y0 = (int)floorf(p.y / VS), y1 = (int)floorf((p.y + h) / VS);
    int z0 = (int)floorf((p.z - r) / VS), z1 = (int)floorf((p.z + r) / VS);
    for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) if (solidV(x, y, z)) return true;
    return false;
}

static void spawnPlayer() {
    pl.pos = Vector3{SPAWN[curMap][0], SPAWN[curMap][1], SPAWN[curMap][2]}; pl.vel = Vector3{0, 0, 0}; pl.yaw = SPAWN[curMap][3]; pl.pitch = 0.05f; pl.ground = false;
}

static void updatePlayer(float dt) {
    Vector3 f = fwdVec();
    Vector3 fh = Vector3Normalize(Vector3{f.x, 0, f.z});
    Vector3 rt = Vector3{-fh.z, 0, fh.x};
    // right = (-cos yaw, 0, sin yaw)
    rt = Vector3{-cosf(pl.yaw), 0, sinf(pl.yaw)};
    Vector3 wish = {0, 0, 0};
    if (IsKeyDown(KEY_W)) wish = Vector3Add(wish, fh);
    if (IsKeyDown(KEY_S)) wish = Vector3Subtract(wish, fh);
    if (IsKeyDown(KEY_D)) wish = Vector3Add(wish, rt);
    if (IsKeyDown(KEY_A)) wish = Vector3Subtract(wish, rt);
    if (Vector3Length(wish) > 0.01f) wish = Vector3Normalize(wish);
    float sp = IsKeyDown(KEY_LEFT_SHIFT) ? 8.0f : 4.5f;
    float k = std::min(1.0f, dt * (pl.ground ? 12.0f : 3.0f));
    pl.vel.x += (wish.x * sp - pl.vel.x) * k; pl.vel.z += (wish.z * sp - pl.vel.z) * k;
    pl.vel.y -= 20.0f * dt;
    if (pl.ground && IsKeyPressed(KEY_SPACE)) { pl.vel.y = 6.5f; pl.ground = false; }
    if (pl.vel.y < -30) pl.vel.y = -30;
    for (int i = 0; i < 30 && pcol(pl.pos); i++) pl.pos.y += VS;
    Vector3 np = pl.pos;
    np.x += pl.vel.x * dt;
    if (pcol(np)) { Vector3 su = np; su.y += 0.55f; if (pl.ground && !pcol(su)) np = su; else { np.x = pl.pos.x; pl.vel.x = 0; } }
    Vector3 p2 = np; p2.z += pl.vel.z * dt;
    if (pcol(p2)) { Vector3 su = p2; su.y += 0.55f; if (pl.ground && !pcol(su)) p2 = su; else { p2.z = np.z; pl.vel.z = 0; } }
    np = p2;
    pl.ground = false;
    Vector3 p3 = np; p3.y += pl.vel.y * dt;
    if (pcol(p3)) { if (pl.vel.y < 0) pl.ground = true; p3.y = np.y; pl.vel.y = 0; }
    pl.pos = p3;
    pl.pos.x = Clamp(pl.pos.x, 0.5f, NX * VS - 0.5f); pl.pos.z = Clamp(pl.pos.z, 0.5f, NZ * VS - 0.5f);
    if (pl.pos.y < -5) spawnPlayer();
}

static void detonateC4() {
    for (size_t i = 0; i < bombs.size();) {
        if (bombs[i].c4) { Vector3 p = bombs[i].p; bombs.erase(bombs.begin() + i); explode(p, 26, 12, 900, true, 1.6f); }
        else i++;
    }
}

static void updateTools(float dt, Vector3 eye, Vector3 fwd) {
    Vector3 rt = Vector3{-cosf(pl.yaw), 0, sinf(pl.yaw)};
    cool -= dt;
    bool lmb = fakeL || IsMouseButtonDown(MOUSE_BUTTON_LEFT), lmbP = fakeLP || IsMouseButtonPressed(MOUSE_BUTTON_LEFT);
    for (int i = 0; i < 8; i++) if (IsKeyPressed(KEY_ONE + i)) tool = i;
    float wh = GetMouseWheelMove();
    if (wh > 0) tool = (tool + 7) % 8; else if (wh < 0) tool = (tool + 1) % 8;
    switch (tool) {
    case 0:
        if (lmbP && cool <= 0) { cool = 0.5f; swing = 0.0001f; swingHit = false; }
        if (swing > 0) {
            swing += dt;
            if (!swingHit && swing > 0.14f) {
                swingHit = true;
                Hit h = raycast(eye, fwd, 3.2f);
                if (h.ok) explode(Vector3Add(h.pos, Vector3Scale(fwd, 0.08f)), 5.0f, 4.0f, 120, false, 0.18f);
            }
            if (swing > 0.4f) swing = 0;
        }
        break;
    case 1:
        if (lmb && cool <= 0) {
            cool = 0.085f;
            Vector3 dir = Vector3Normalize(Vector3{fwd.x + rr(-0.01f, 0.01f), fwd.y + rr(-0.01f, 0.01f), fwd.z + rr(-0.01f, 0.01f)});
            Hit h = raycast(eye, dir, 150);
            Vector3 end = h.ok ? h.pos : Vector3Add(eye, Vector3Scale(dir, 150));
            Vector3 st = Vector3Add(Vector3Add(eye, Vector3Scale(fwd, 0.7f)), Vector3Add(Vector3Scale(rt, 0.18f), Vector3{0, -0.15f, 0}));
            tracers.push_back(Tracer{st, end, 0.06f});
            if (h.ok) {
                explode(Vector3Add(h.pos, Vector3Scale(dir, 0.05f)), 2.5f, 2.0f, 16, false, 0.04f);
                for (int i = 0; i < 3; i++) addDeb(h.pos, Vector3{rr(-2, 2), rr(0, 3), rr(-2, 2)}, Color{255, 220, 120, 255}, 0.05f, 0.25f, 1);
            }
            play(sShot, 0.5f, rr(0.9f, 1.1f)); vmKick = std::max(vmKick, 0.6f);
            pl.pitch += 0.004f; shakeAmt = std::max(shakeAmt, 0.02f);
        }
        break;
    case 2:
        if (lmbP && cool <= 0) {
            cool = 0.6f; play(sThrow, 0.6f, 1.0f); vmKick = 0.6f;
            bombs.push_back(Bomb{Vector3Add(eye, Vector3Scale(fwd, 0.4f)), Vector3Add(Vector3Scale(fwd, 14.0f), Vector3{pl.vel.x, 2.0f, pl.vel.z}), 2.2f, false, false});
        }
        break;
    case 3:
        if (lmbP && cool <= 0) {
            cool = 1.0f; play(sShot, 0.9f, 0.5f); vmKick = 1.0f;
            rockets.push_back(Rocket{Vector3Add(eye, Vector3Scale(fwd, 0.6f)), Vector3Scale(fwd, 45.0f), 5.0f});
            shakeAmt = std::max(shakeAmt, 0.1f);
        }
        break;
    case 5:
        if (lmbP && cool <= 0) {
            cool = 0.8f; play(sShot, 1.0f, 0.6f);
            quiet = true;
            for (int i = 0; i < 9; i++) {
                Vector3 dir = Vector3Normalize(Vector3{fwd.x + rr(-0.06f, 0.06f), fwd.y + rr(-0.06f, 0.06f), fwd.z + rr(-0.06f, 0.06f)});
                Hit h = raycast(eye, dir, 40);
                Vector3 end = h.ok ? h.pos : Vector3Add(eye, Vector3Scale(dir, 40));
                tracers.push_back(Tracer{Vector3Add(eye, Vector3Add(Vector3Scale(fwd, 0.7f), Vector3{0, -0.15f, 0})), end, 0.05f});
                if (h.ok) explode(Vector3Add(h.pos, Vector3Scale(dir, 0.05f)), 2.2f, 2.5f, 10, false, 0.0f);
            }
            quiet = false; play(sHit, 0.8f, 0.7f);
            pl.pitch += 0.03f; shakeAmt = std::max(shakeAmt, 0.12f); vmKick = 1.0f;
        }
        break;
    case 6:
        if (lmb && cool <= 0) {
            cool = 0.03f;
            Hit h = raycast(eye, fwd, 7.0f);
            Vector3 end = h.ok ? h.pos : Vector3Add(eye, Vector3Scale(fwd, 7.0f));
            tracers.push_back(Tracer{Vector3Add(eye, Vector3Add(Vector3Scale(fwd, 0.6f), Vector3{0, -0.12f, 0})), end, 0.04f});
            if (h.ok) {
                quiet = true; explode(Vector3Add(h.pos, Vector3Scale(fwd, 0.05f)), 1.7f, 1.0f, 6, false, 0.0f); quiet = false;
                addDeb(h.pos, Vector3{rr(-2, 2), rr(0, 3), rr(-2, 2)}, Color{255, 170, 60, 255}, 0.05f, 0.3f, 1);
                addDeb(h.pos, Vector3{rr(-2, 2), rr(0, 3), rr(-2, 2)}, Color{255, 230, 140, 255}, 0.04f, 0.25f, 1);
            }
        }
        break;
    case 7:
        if (lmbP && cool <= 0 && balls.size() < 6) {
            cool = 0.9f; play(sThrow, 0.8f, 0.6f); vmKick = 0.8f;
            balls.push_back(Ball{Vector3Add(eye, Vector3Scale(fwd, 0.8f)), Vector3Add(Vector3Scale(fwd, 22.0f), Vector3{pl.vel.x, 1.0f, pl.vel.z}), 15.0f, 0.0f});
        }
        break;
    case 4:
        if (lmbP && cool <= 0) {
            cool = 0.3f;
            Hit h = raycast(eye, fwd, 6.0f);
            if (h.ok) { bombs.push_back(Bomb{Vector3Add(h.pos, Vector3Scale(h.n, 0.06f)), Vector3{0, 0, 0}, 9999.0f, true, true}); play(sBeep, 0.5f, 1.0f); }
        }
        if (fakeRP || IsMouseButtonPressed(MOUSE_BUTTON_RIGHT)) detonateC4();
        break;
    }
}

static void updateProjectiles(float dt) {
    for (size_t i = 0; i < balls.size();) {
        Ball &b = balls[i];
        b.t -= dt; b.cd -= dt;
        b.v.y -= 9.8f * dt;
        const float rad = 0.45f;
        for (int ax = 0; ax < 3; ax++) {
            Vector3 np = b.p;
            float *pv = (ax == 0) ? &np.x : (ax == 1 ? &np.y : &np.z);
            float *vv = (ax == 0) ? &b.v.x : (ax == 1 ? &b.v.y : &b.v.z);
            *pv += *vv * dt;
            float sgn = (*vv >= 0) ? 1.0f : -1.0f;
            Vector3 probe = np; (ax == 0 ? probe.x : (ax == 1 ? probe.y : probe.z)) += sgn * rad;
            bool hit = solidM(probe.x, probe.y, probe.z);
            if (!hit) { Vector3 p2 = probe; float *a2 = (ax == 0) ? &p2.z : &p2.x; *a2 += 0.3f; hit = solidM(p2.x, p2.y, p2.z); }
            if (hit) {
                float sp = Vector3Length(b.v);
                if (sp > 4.0f && b.cd <= 0) {
                    quiet = true; explode(probe, std::min(8.0f, 3.5f + sp * 0.25f), sp * 0.3f, 70, false, 0.0f); quiet = false;
                    play(sHit, 0.9f, 0.5f); shakeAmt = std::max(shakeAmt, 0.08f * sp / (1 + Vector3Distance(probe, camPos) * 0.3f));
                    b.cd = 0.08f;
                }
                *vv *= -0.45f; b.v.x *= 0.92f; b.v.z *= 0.92f;
            } else b.p = np;
        }
        if (b.t <= 0 || b.p.y < -5) balls.erase(balls.begin() + i); else i++;
    }
    for (size_t i = 0; i < bombs.size();) {
        Bomb &b = bombs[i];
        if (!b.stuck) {
            b.v.y -= 9.8f * dt;
            Vector3 np = Vector3Add(b.p, Vector3Scale(b.v, dt));
            if (solidM(np.x, b.p.y, b.p.z)) { b.v.x *= -0.4f; np.x = b.p.x; }
            if (solidM(np.x, np.y, b.p.z)) { if (b.v.y < 0) { b.v.x *= 0.75f; b.v.z *= 0.75f; } b.v.y *= -0.35f; np.y = b.p.y; }
            if (solidM(np.x, np.y, np.z)) { b.v.z *= -0.4f; np.z = b.p.z; }
            b.p = np;
        }
        if (!b.c4) b.t -= dt;
        if (!b.c4 && b.t <= 0) { Vector3 p = b.p; bombs.erase(bombs.begin() + i); explode(p, 16, 9, 700, true, 1.0f); }
        else i++;
    }
    for (size_t i = 0; i < rockets.size();) {
        Rocket &r = rockets[i];
        float dist = Vector3Length(r.v) * dt; int steps = std::max(1, (int)ceilf(dist / 0.3f));
        bool hit = false; Vector3 prev = r.p;
        for (int s = 0; s < steps; s++) {
            prev = r.p;
            r.p = Vector3Add(r.p, Vector3Scale(r.v, dt / steps));
            if (solidM(r.p.x, r.p.y, r.p.z)) { hit = true; break; }
        }
        r.t -= dt;
        smokePuff(prev, 1, 0.4f, false);
        addDeb(prev, Vector3{rr(-0.3f, 0.3f), rr(-0.3f, 0.3f), rr(-0.3f, 0.3f)}, Color{255, 170, 60, 255}, 0.12f, 0.2f, 1);
        if (hit || r.t <= 0) { Vector3 p = prev; rockets.erase(rockets.begin() + i); explode(p, 22, 11, 900, true, 1.4f); }
        else i++;
    }
    for (size_t i = 0; i < tracers.size();) { tracers[i].life -= dt; if (tracers[i].life <= 0) tracers.erase(tracers.begin() + i); else i++; }
}

static void processDirty() {
    double t0 = GetTime(); int n = 0;
    while (!dirtyQ.empty() && n < 24 && GetTime() - t0 < 0.005) {
        int ci = dirtyQ.back(); dirtyQ.pop_back();
        rebuildChunk(ci); n++;
    }
}

// ------------------------------------------------------------------ отрисовка мира
static void drawWorld(const Camera3D &cam, float aspect, float maxDist) {
    Vector3 f = Vector3Normalize(Vector3Subtract(cam.target, cam.position));
    float tv = tanf(cam.fovy * DEG2RAD * 0.5f), th = tv * aspect;
    float halfDiag = atanf(sqrtf(tv * tv + th * th));
    const float rad = 2.8f;
    for (int cy = 0; cy < CHY; cy++) for (int cz = 0; cz < CHZ; cz++) for (int cx = 0; cx < CHX; cx++) {
        int ci = chunkIndex(cx, cy, cz);
        if (!hasMesh[ci]) continue;
        Vector3 c = {(cx * CS + 8) * VS, (cy * CS + 8) * VS, (cz * CS + 8) * VS};
        Vector3 v = Vector3Subtract(c, cam.position); float d = Vector3Length(v);
        if (d > maxDist + rad) continue;
        if (d > rad) {
            float ang = acosf(Clamp(Vector3DotProduct(f, v) / d, -1.0f, 1.0f));
            float margin = asinf(std::min(1.0f, rad / d));
            if (ang > halfDiag + margin) continue;
        }
        Matrix m = MatrixMultiply(MatrixScale(VS, VS, VS), MatrixTranslate(cx * CS * VS, cy * CS * VS, cz * CS * VS));
        DrawMesh(chunkMesh[ci], gMat, m);
    }
    for (auto &b : bodies) {
        if (!b.alive || b.mesh.vertexCount == 0) continue;
        { float one = 1.0f; SetShaderValue(gWorldSh, GetShaderLocation(gWorldSh, "isBody"), &one, SHADER_UNIFORM_FLOAT); }
        DrawMesh(b.mesh, gMat, bodyMatrix(b));
        { float zero = 0.0f; SetShaderValue(gWorldSh, GetShaderLocation(gWorldSh, "isBody"), &zero, SHADER_UNIFORM_FLOAT); }
    }
}

static void renderScene(const Camera3D &cam, float aspect, float maxDist);
static RenderTexture2D gRT; static int rtW = 0, rtH = 0;
static void setU3(Shader &sh, const char *n, Vector3 v) { SetShaderValue(sh, GetShaderLocation(sh, n), &v, SHADER_UNIFORM_VEC3); }
static void setU1(Shader &sh, const char *n, float v) { SetShaderValue(sh, GetShaderLocation(sh, n), &v, SHADER_UNIFORM_FLOAT); }
static Vector3 sunDirV() { return Vector3Normalize(Vector3{0.45f, 0.8f, 0.35f}); }

// ------------------------------------------------------------------ 3D-модели инструментов (вид от первого лица)
static RenderTexture2D gVM; static int vmW = 0, vmH = 0; static bool drawVM = false;
static Color MC(u8 m, float k = 1.0f) {
    Color c = PAL[m];
    return Color{(u8)std::min(255.0f, c.r * k), (u8)std::min(255.0f, c.g * k), (u8)std::min(255.0f, c.b * k), 255};
}
// ------------------------------------------------------------------ 3D-руки и инструменты: свои меши, нормали, шейдер материалов
enum { K_PAINT = 0, K_SKIN, K_FAB, K_STEEL, K_POLY, K_WOOD, K_GLASS, K_EMIS, K_NAIL, K_GUN };
static const Color VSKIN = {198, 148, 114, 255}, VSKIN2 = {180, 130, 100, 255}, VSLEEVE = {50, 60, 82, 255}, VCUFF = {28, 30, 36, 255},
                   VDARK = {26, 27, 31, 255}, VMID = {64, 68, 78, 255}, VSTEEL = {150, 158, 168, 255}, VGUN = {44, 46, 52, 255}, VNAIL = {242, 208, 198, 255};
typedef Vector3 V3;
static inline V3 P(float x, float y, float z) { return V3{x, y, z}; }
static inline V3 PA(V3 a, float x, float y, float z) { return V3{a.x + x, a.y + y, a.z + z}; }
static Shader gVMSh; static Material gVMMat; static Mesh mSph, mCyl, mBox; static bool vmInit = false, vmOK = false;
static int lShape, lAlb, lKind, lTaper, lOsz, lSunV, lSunC, lAmbT, lAmbB, lSunVis;
static float vmSun = 1.0f;
static Matrix vmStack[32]; static int vmSp = 0; static Matrix vmM;
static void vmPush() { vmStack[vmSp++] = vmM; }
static void vmPop() { vmM = vmStack[--vmSp]; }
static void vmT(float x, float y, float z) { vmM = MatrixMultiply(MatrixTranslate(x, y, z), vmM); }
static void vmR(float deg, float x, float y, float z) { vmM = MatrixMultiply(MatrixRotate(Vector3{x, y, z}, deg * DEG2RAD), vmM); }
static void vmS(float x, float y, float z) { vmM = MatrixMultiply(MatrixScale(x, y, z), vmM); }
struct MB { std::vector<float> P, N; std::vector<unsigned short> I; };
static void mbTri(MB &b, int a, int c, int d) {
    V3 p0 = {b.P[a * 3], b.P[a * 3 + 1], b.P[a * 3 + 2]}, p1 = {b.P[c * 3], b.P[c * 3 + 1], b.P[c * 3 + 2]}, p2 = {b.P[d * 3], b.P[d * 3 + 1], b.P[d * 3 + 2]};
    V3 n = Vector3CrossProduct(Vector3Subtract(p1, p0), Vector3Subtract(p2, p0));
    V3 vn = {b.N[a * 3] + b.N[c * 3] + b.N[d * 3], b.N[a * 3 + 1] + b.N[c * 3 + 1] + b.N[d * 3 + 1], b.N[a * 3 + 2] + b.N[c * 3 + 2] + b.N[d * 3 + 2]};
    if (Vector3DotProduct(n, vn) < 0) std::swap(c, d);
    b.I.push_back((unsigned short)a); b.I.push_back((unsigned short)c); b.I.push_back((unsigned short)d);
}
static Mesh mbUpload(MB &b) {
    Mesh m = {};
    m.vertexCount = (int)(b.P.size() / 3); m.triangleCount = (int)(b.I.size() / 3);
    m.vertices = (float *)MemAlloc((unsigned)(b.P.size() * 4)); m.normals = (float *)MemAlloc((unsigned)(b.N.size() * 4));
    m.indices = (unsigned short *)MemAlloc((unsigned)(b.I.size() * 2));
    memcpy(m.vertices, b.P.data(), b.P.size() * 4); memcpy(m.normals, b.N.data(), b.N.size() * 4); memcpy(m.indices, b.I.data(), b.I.size() * 2);
    UploadMesh(&m, false);
    return m;
}
static Mesh makeSphere(int rings, int sl) {
    MB b;
    for (int i = 0; i <= rings; i++) for (int j = 0; j <= sl; j++) {
        float a = PI * i / rings, t = 2 * PI * j / sl; V3 p = {sinf(a) * cosf(t), cosf(a), sinf(a) * sinf(t)};
        b.P.push_back(p.x); b.P.push_back(p.y); b.P.push_back(p.z); b.N.push_back(p.x); b.N.push_back(p.y); b.N.push_back(p.z);
    }
    for (int i = 0; i < rings; i++) for (int j = 0; j < sl; j++) {
        int a = i * (sl + 1) + j, c = a + sl + 1; mbTri(b, a, c, a + 1); mbTri(b, a + 1, c, c + 1);
    }
    return mbUpload(b);
}
static Mesh makeCyl(int sl) {   // радиус 1, y от 0 до 1, с крышками
    MB b;
    for (int j = 0; j <= sl; j++) {
        float t = 2 * PI * j / sl, c = cosf(t), s = sinf(t);
        for (int k = 0; k < 2; k++) { b.P.push_back(c); b.P.push_back((float)k); b.P.push_back(s); b.N.push_back(c); b.N.push_back(0); b.N.push_back(s); }
    }
    for (int j = 0; j < sl; j++) { int a = j * 2; mbTri(b, a, a + 1, a + 2); mbTri(b, a + 1, a + 3, a + 2); }
    for (int k = 0; k < 2; k++) {
        int cen = (int)(b.P.size() / 3);
        b.P.push_back(0); b.P.push_back((float)k); b.P.push_back(0); b.N.push_back(0); b.N.push_back(k ? 1.0f : -1.0f); b.N.push_back(0);
        int st = (int)(b.P.size() / 3);
        for (int j = 0; j <= sl; j++) { float t = 2 * PI * j / sl; b.P.push_back(cosf(t)); b.P.push_back((float)k); b.P.push_back(sinf(t)); b.N.push_back(0); b.N.push_back(k ? 1.0f : -1.0f); b.N.push_back(0); }
        for (int j = 0; j < sl; j++) mbTri(b, cen, st + j, st + j + 1);
    }
    return mbUpload(b);
}
static Mesh makeRBox(int n, float r) {   // куб [-1,1] со скруглёнными рёбрами
    MB b;
    for (int f = 0; f < 6; f++) {
        int a = f / 2; float s = (f & 1) ? -1.0f : 1.0f; int t1 = (a + 1) % 3, t2 = (a + 2) % 3; int st = (int)(b.P.size() / 3);
        for (int i = 0; i <= n; i++) for (int j = 0; j <= n; j++) {
            float p[3]; p[a] = s; p[t1] = -1 + 2.0f * i / n; p[t2] = -1 + 2.0f * j / n;
            float q[3], d[3], l = 0;
            for (int k = 0; k < 3; k++) { q[k] = std::max(-(1 - r), std::min(1 - r, p[k])); d[k] = p[k] - q[k]; l += d[k] * d[k]; }
            l = sqrtf(l);
            for (int k = 0; k < 3; k++) { float nn = d[k] / l; b.P.push_back(q[k] + nn * r); b.N.push_back(nn); }
        }
        for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) { int a0 = st + i * (n + 1) + j, c = a0 + n + 1; mbTri(b, a0, c, a0 + 1); mbTri(b, a0 + 1, c, c + 1); }
    }
    return mbUpload(b);
}
static int kindOf(Color c) {
    auto eq = [&](int r, int g, int b) { return c.r == r && c.g == g && c.b == b; };
    if (c.r == 255) return K_EMIS;
    if (eq(60, 230, 90) || eq(70, 235, 110)) return K_EMIS;
    if (eq(198, 148, 114) || eq(180, 130, 100)) return K_SKIN;
    if (eq(242, 208, 198)) return K_NAIL;
    if (eq(50, 60, 82) || eq(28, 30, 36)) return K_FAB;
    if (eq(150, 158, 168) || eq(86, 92, 102) || eq(150, 156, 166)) return K_STEEL;
    if (eq(64, 68, 78) || eq(44, 46, 52) || eq(40, 42, 48) || eq(30, 30, 30)) return K_GUN;
    if (eq(26, 27, 31)) return K_POLY;
    if (eq(132, 86, 52) || eq(96, 60, 38)) return K_WOOD;
    if (eq(90, 150, 190) || eq(24, 30, 26)) return K_GLASS;
    return K_PAINT;
}
static void vmDraw(Mesh &m, Matrix loc, Color c, float taper, V3 osz, int shape = 0) {
    if (!vmOK) return;
    float a[3] = {c.r / 255.0f, c.g / 255.0f, c.b / 255.0f}; int k = kindOf(c);
    SetShaderValue(gVMSh, lAlb, a, SHADER_UNIFORM_VEC3); SetShaderValue(gVMSh, lKind, &k, SHADER_UNIFORM_INT);
    SetShaderValue(gVMSh, lShape, &shape, SHADER_UNIFORM_INT); SetShaderValue(gVMSh, lTaper, &taper, SHADER_UNIFORM_FLOAT); float o[3] = {osz.x, osz.y, osz.z}; SetShaderValue(gVMSh, lOsz, o, SHADER_UNIFORM_VEC3);
    DrawMesh(m, gVMMat, MatrixMultiply(loc, vmM));
}
static void ball(V3 p, float r, Color c) { vmDraw(mSph, MatrixMultiply(MatrixScale(r, r, r), MatrixTranslate(p.x, p.y, p.z)), c, 1.0f, V3{r, r, r}); }
static void ell(V3 p, float sx, float sy, float sz, Color c) { vmDraw(mSph, MatrixMultiply(MatrixScale(sx, sy, sz), MatrixTranslate(p.x, p.y, p.z)), c, 1.0f, V3{sx, sy, sz}); }
static void rod(V3 a, V3 b, float r0, float r1, Color c) {
    V3 d = Vector3Subtract(b, a); float len = Vector3Length(d); if (len < 1e-5f) return;
    V3 dn = Vector3Scale(d, 1.0f / len);
    Matrix rot = dn.y < -0.9999f ? MatrixRotateX(PI) : QuaternionToMatrix(QuaternionFromVector3ToVector3(V3{0, 1, 0}, dn));
    Matrix loc = MatrixMultiply(MatrixMultiply(MatrixScale(r0, len, r0), rot), MatrixTranslate(a.x, a.y, a.z));
    vmDraw(mCyl, loc, c, r1 / r0, V3{r0, len, r0}, 1);
}
static void cap(V3 a, V3 b, float r, Color c) { rod(a, b, r, r, c); ball(a, r, c); ball(b, r, c); }
static void rbox(V3 p, float sx, float sy, float sz, Color c) {
    vmDraw(mBox, MatrixMultiply(MatrixScale(sx / 2, sy / 2, sz / 2), MatrixTranslate(p.x, p.y, p.z)), c, 1.0f, V3{sx / 2, sy / 2, sz / 2});
}
static void vmSetup() {
    if (vmInit) return;
    vmInit = true;
    const char *vs = R"GLSL(#version 330
in vec3 vertexPosition; in vec3 vertexNormal; in vec4 vertexColor; uniform mat4 mvp; uniform mat4 matModel; uniform float taper; uniform vec3 osz;
out vec3 wpos; out vec3 wn; out vec3 op; out vec4 vcol;
void main(){ vec3 p = vertexPosition; if(abs(taper-1.0) > 1e-4){ p.xz *= mix(1.0, taper, clamp(p.y, 0.0, 1.0)); }
  op = p*osz; vcol = vertexColor; wpos = (matModel*vec4(p,1.0)).xyz; wn = transpose(inverse(mat3(matModel)))*vertexNormal; gl_Position = mvp*vec4(p,1.0); })GLSL";
    const char *fs = R"GLSL(#version 330
in vec3 wpos; in vec3 wn; in vec3 op; in vec4 vcol; out vec4 finalColor;
uniform vec3 albedo; uniform int kind; uniform int shape; uniform vec3 osz; uniform vec3 sunV; uniform vec3 sunC; uniform vec3 ambT; uniform vec3 ambB; uniform float sunVis;
float h31(vec3 p){ p = fract(p*0.3183099 + vec3(0.1,0.2,0.3)); p *= 17.0; return fract(p.x*p.y*p.z*(p.x+p.y+p.z)); }
float vn3(vec3 p){ vec3 i=floor(p), f=fract(p); f=f*f*(3.0-2.0*f);
  return mix(mix(mix(h31(i),h31(i+vec3(1,0,0)),f.x), mix(h31(i+vec3(0,1,0)),h31(i+vec3(1,1,0)),f.x), f.y),
             mix(mix(h31(i+vec3(0,0,1)),h31(i+vec3(1,0,1)),f.x), mix(h31(i+vec3(0,1,1)),h31(i+vec3(1,1,1)),f.x), f.y), f.z); }
float fbm(vec3 p){ return 0.5*vn3(p) + 0.25*vn3(p*2.03) + 0.125*vn3(p*4.1) + 0.0625*vn3(p*8.3); }
vec2 worley(vec3 p){ vec3 ip=floor(p), fp=fract(p); float f1=8.0, f2=8.0;
  for(int i=-1;i<=1;i++) for(int j=-1;j<=1;j++) for(int k=-1;k<=1;k++){ vec3 g=vec3(float(i),float(j),float(k));
    vec3 o=vec3(h31(ip+g), h31(ip+g+17.3), h31(ip+g+41.7)); float d=length(g+o-fp); if(d<f1){ f2=f1; f1=d; } else if(d<f2){ f2=d; } }
  return vec2(f1,f2); }
vec3 bump(vec3 n, vec3 p, float hv, float amt){
  vec3 dpx = dFdx(p), dpy = dFdy(p); float hx = dFdx(hv), hy = dFdy(hv);
  vec3 r1 = cross(dpy, n), r2 = cross(n, dpx); float det = dot(dpx, r1);
  vec3 g = sign(det)*(hx*r1 + hy*r2); return normalize(abs(det)*n - amt*g); }
vec3 env(vec3 r){ float u = clamp(r.y*0.5+0.5, 0.0, 1.0);
  vec3 sky = mix(vec3(0.62,0.70,0.80), vec3(0.28,0.46,0.80), smoothstep(0.5,1.0,u));
  vec3 gnd = mix(vec3(0.30,0.28,0.26), vec3(0.14,0.14,0.15), smoothstep(0.5,0.0,u));
  vec3 c = mix(gnd, sky, smoothstep(0.42,0.56,u)); c += vec3(0.5)*exp(-abs(u-0.5)*30.0)*0.4; return c; }
void main(){
  vec3 N = normalize(wn); if(!gl_FrontFacing) N = -N;
  vec3 V = normalize(-wpos), L = normalize(sunV);
  vec3 base = albedo; vec3 col; float nv0 = max(dot(N,V),0.0);
  if(kind == 7){ finalColor = vec4(albedo*1.35, 1.0); return; }
  if(kind == 1){            // кожа
    float sk = fbm(op*70.0); float bl = vn3(op*22.0);
    vec2 w = worley(op*950.0); float cells = smoothstep(0.0, 0.16, w.y - w.x);      // сетка кожных ромбиков
    vec2 w2 = worley(op*2400.0); float micro = smoothstep(0.0, 0.2, w2.y - w2.x);
    float dj = 1.0; float crease = 0.0;
    if(shape == 1 && osz.x < 0.0145){ dj = min(op.y, osz.y - op.y);
      crease = exp(-pow((dj-0.0035)/0.0013, 2.0)) + 0.75*exp(-pow((dj-0.0088)/0.0011, 2.0)); crease *= 0.55 + 0.9*vn3(op*300.0); }
    float redv = smoothstep(0.0055, 0.0, dj)*0.35;
    if(shape == 2){ crease = vcol.r*(0.55+0.9*vn3(op*300.0)); redv = vcol.g*0.40; }
    base = mix(albedo, vec3(dot(albedo, vec3(0.33))), 0.22)*0.97; base = base*(0.90+0.14*sk); base = mix(base, base*vec3(1.08,0.88,0.84), bl);
    base = mix(base, base*vec3(1.06,0.86,0.84), clamp(crease*0.8 + redv, 0.0, 1.0));
    float vein = smoothstep(0.045, 0.0, abs(fbm(op*14.0 + vec3(3.0,1.0,7.0)) - 0.46)); base = mix(base, base*vec3(0.74,0.80,0.96), vein*0.55);
    float fr0 = h31(floor(op*260.0)); base = mix(base, base*vec3(0.78,0.62,0.52), step(2.0, fr0));   // веснушки
    base *= 0.975 + 0.05*cells;
    float hairV = (shape == 2) ? smoothstep(0.80, 0.95, vn3(op*700.0))*smoothstep(0.55, 0.9, vcol.b)*0.5 : (shape == 1 && osz.x > 0.02) ? smoothstep(0.80, 0.93, vn3(op*vec3(1500.0, 90.0, 1500.0))) : smoothstep(0.90, 0.97, vn3(op*850.0))*0.5;
    base = mix(base, base*vec3(0.42,0.34,0.30), hairV*0.38);
    float hv = cells*0.12 + fbm(op*120.0)*0.6 + vn3(op*60.0)*0.4 - crease*1.4;
    vec3 Ng = N; N = bump(N, wpos, hv, 0.00012);
    float nl = dot(N,L); float wrap = clamp((nl+0.5)/1.5, 0.0, 1.0);
    float nlG = dot(Ng, L), nlB = nl;
    vec3 dif = vec3(clamp((nlG+0.60)/1.60, 0.0, 1.0), clamp((mix(nlG,nlB,0.5)+0.30)/1.30, 0.0, 1.0), clamp((nlB+0.12)/1.12, 0.0, 1.0));
    dif = dif*dif*(3.0-2.0*dif);
    vec3 amb = mix(ambB, ambT, N.y*0.5+0.5);
    vec3 H = normalize(L+V); float nh = max(dot(N,H),0.0), vh = max(dot(V,H),0.0), nll = max(nlB, 0.0);
    float a1 = 0.42*0.42, dd1 = nh*nh*(a1*a1-1.0)+1.0, D1 = a1*a1/(3.14159*dd1*dd1);
    float a2 = 0.20*0.20, dd2 = nh*nh*(a2*a2-1.0)+1.0, D2 = a2*a2/(3.14159*dd2*dd2);
    float F = 0.028 + 0.972*pow(1.0-vh, 5.0);
    float oil = 0.35+0.65*vn3(op*60.0);
    vec3 spec = sunC*sunVis*nll*F*(D1*0.15 + D2*0.10*oil)*(0.7+0.3*cells);
    float fr = pow(1.0-nv0, 4.0);
    float cav = (1.0 - 0.28*crease) * (shape == 2 ? mix(0.42, 1.0, vcol.a) : 1.0);
    float trans = pow(max(dot(V,-L), 0.0), 3.0) * pow(1.0-nv0, 1.5);
    col = base*cav*(amb*0.78 + sunC*sunVis*dif*1.08) + spec + fr*ambT*0.20 + base*vec3(1.0,0.30,0.15)*trans*sunVis*0.9;
    col += base*vec3(0.55,0.20,0.12)*0.06*(1.0-nv0*0.5);
  } else if(kind == 8){     // ноготь
    float tt = clamp(op.x/max(osz.x,1e-4)*0.5+0.5, 0.0, 1.0);
    vec3 pink = vec3(0.90,0.58,0.56), whiteE = vec3(0.96,0.90,0.85), luna = vec3(0.95,0.82,0.80);
    base = mix(pink, whiteE, smoothstep(0.80,0.95,tt)); base = mix(base, luna, smoothstep(0.30,0.10,tt)*0.8); base = mix(base, vec3(0.42,0.34,0.28), smoothstep(0.90,0.99,tt)*0.6);
    float ridge = vn3(vec3(op.z*900.0, op.x*30.0, 0.0)); base *= 0.94+0.08*ridge;
    N = bump(N, wpos, ridge, 0.00018);
    float nl = max(dot(N,L),0.0); vec3 H = normalize(L+V);
    col = base*(mix(ambB,ambT,N.y*0.5+0.5)*0.95 + sunC*sunVis*nl*0.8) + sunC*sunVis*pow(max(dot(N,H),0.0),90.0)*0.6 + pow(1.0-nv0,3.0)*ambT*0.18;
  } else if(kind == 2){     // ткань
    float wv = sin(op.x*1500.0)*sin(op.y*1500.0) + sin(op.z*1500.0)*sin(op.y*1500.0);
    float fiber = vn3(op*700.0);
    base = albedo*(0.82+0.22*fbm(op*90.0))*(0.92+0.10*wv);
    N = bump(N, wpos, wv*0.5 + fiber, 0.00028);
    float nl = dot(N,L); float wrap = clamp((nl+0.3)/1.3, 0.0, 1.0);
    vec3 amb = mix(ambB, ambT, N.y*0.5+0.5);
    float sheen = pow(1.0-nv0, 2.5)*0.22;
    col = base*(amb + sunC*sunVis*wrap) + sheen*ambT*(0.4+base) + base*0.02;
  } else if(kind == 3 || kind == 9){  // сталь / воронёный металл
    float br = vn3(vec3(op.x*30.0, op.y*600.0, op.z*30.0)) + vn3(vec3(op.x*500.0, op.y*20.0, op.z*500.0))*0.6;
    N = bump(N, wpos, br, 0.00012);
    float nl = max(dot(N,L),0.0); vec3 R = reflect(-V, N); vec3 H = normalize(L+V); float nh = max(dot(N,H),0.0);
    float refl = (kind == 3) ? 0.62 : 0.30; float rough = (kind == 3) ? 1.0 : 0.6;
    vec3 diffc = base*(mix(ambB,ambT,N.y*0.5+0.5)*0.65 + sunC*sunVis*nl*0.55);
    vec3 e = env(R)*(0.55+0.45*sunVis)*base*1.7;
    float fr = pow(1.0-nv0, 4.0);
    col = mix(diffc, e, refl*(0.6+0.4*fr)) + sunC*sunVis*(pow(nh, 70.0*rough)*0.55 + pow(nh, 12.0)*0.08);
  } else if(kind == 5){     // дерево
    vec3 q = vec3(op.x*70.0, op.y*5.0, op.z*70.0);
    float gr = fbm(q); float ring = sin((op.x+op.z)*260.0 + gr*9.0)*0.5+0.5;
    base = albedo*(0.70+0.34*gr)*(0.88+0.2*ring); N = bump(N, wpos, gr + ring*0.4, 0.00030);
    float nl = max(dot(N,L),0.0); vec3 H = normalize(L+V);
    col = base*(mix(ambB,ambT,N.y*0.5+0.5) + sunC*sunVis*nl*0.8) + sunC*sunVis*pow(max(dot(N,H),0.0),36.0)*0.10;
  } else if(kind == 6){     // стекло
    vec3 R = reflect(-V, N); float fr = 0.15 + 0.85*pow(1.0-nv0, 3.0); vec3 H = normalize(L+V);
    col = base*0.25*(ambT+0.1) + env(R)*fr*(0.5+0.5*sunVis) + sunC*sunVis*pow(max(dot(N,H),0.0),120.0)*1.2;
  } else if(kind == 4){     // резина / пластик
    float gr = vn3(op*320.0) + vn3(op*90.0)*0.6; base = albedo*(0.85+0.25*vn3(op*140.0));
    N = bump(N, wpos, gr, 0.00030);
    float nl = max(dot(N,L),0.0); vec3 H = normalize(L+V);
    col = base*(mix(ambB,ambT,N.y*0.5+0.5)*1.1 + sunC*sunVis*nl*0.8) + sunC*sunVis*pow(max(dot(N,H),0.0),22.0)*0.07 + pow(1.0-nv0,3.0)*ambT*0.06;
  } else {                   // краска
    float nl = max(dot(N,L),0.0); vec3 R = reflect(-V,N); vec3 H = normalize(L+V);
    base = albedo*(0.94+0.1*vn3(op*180.0));
    col = base*(mix(ambB,ambT,N.y*0.5+0.5) + sunC*sunVis*nl*0.85) + sunC*sunVis*pow(max(dot(N,H),0.0),55.0)*0.3 + env(R)*pow(1.0-nv0,3.0)*0.25;
  }
  col = col/(1.0+0.12*col);
  finalColor = vec4(col, 1.0); })GLSL";
    gVMSh = LoadShaderFromMemory(vs, fs);
    vmOK = gVMSh.id != rlGetShaderIdDefault() && gVMSh.id > 0;
    if (!vmOK) return;
    gVMMat = LoadMaterialDefault(); gVMMat.shader = gVMSh;
    mSph = makeSphere(20, 32); mCyl = makeCyl(32); mBox = makeRBox(10, 0.28f);
    lShape = GetShaderLocation(gVMSh, "shape"); lAlb = GetShaderLocation(gVMSh, "albedo"); lKind = GetShaderLocation(gVMSh, "kind"); lTaper = GetShaderLocation(gVMSh, "taper"); lOsz = GetShaderLocation(gVMSh, "osz");
    lSunV = GetShaderLocation(gVMSh, "sunV"); lSunC = GetShaderLocation(gVMSh, "sunC"); lAmbT = GetShaderLocation(gVMSh, "ambT"); lAmbB = GetShaderLocation(gVMSh, "ambB"); lSunVis = GetShaderLocation(gVMSh, "sunVis");
}
// Кисть. mode 0: хват вокруг вертикальной рукояти в точке G; mode 1: рука снизу держит горизонтальную трубку вдоль z.
static void oell(V3 c, V3 U, V3 Nn, float su, float sn, float sw, Color col) {   // эллипсоид по локальному базису
    V3 W = Vector3CrossProduct(U, Nn);
    Matrix R = MatrixIdentity();
    R.m0 = U.x; R.m1 = U.y; R.m2 = U.z; R.m4 = Nn.x; R.m5 = Nn.y; R.m6 = Nn.z; R.m8 = W.x; R.m9 = W.y; R.m10 = W.z;
    vmDraw(mSph, MatrixMultiply(MatrixMultiply(MatrixScale(su, sn, sw), R), MatrixTranslate(c.x, c.y, c.z)), col, 1.0f, V3{su, sn, sw});
}
// ---- единая гладкая кисть: поле расстояний (SDF) + surface nets, нормали и AO считаются на CPU
struct HPose {
    V3 f[4][5]; float fr[4]; V3 th[4]; float thr[4]; V3 pc, he, hl, wr, wr2, dors; int mode; float s;
};
static const float FRK[5] = {1.0f, 0.95f, 0.88f, 0.80f, 0.74f};
static HPose poseOf(int mode, bool right) {
    HPose H = {}; H.mode = mode; H.s = right ? 1.0f : -1.0f; float s = H.s;
    const float lenK[4] = {1.0f, 1.08f, 0.98f, 0.80f}; const float r0[4] = {0.0092f, 0.0097f, 0.0090f, 0.0074f};
    const float R = mode == 0 ? 0.030f : 0.036f;
    for (int i = 0; i < 4; i++) H.fr[i] = r0[i];
    if (mode == 0) {
        H.pc = P(0.036f, 0.0f, 0.022f); H.he = P(0.0045f, 0.036f, 0.022f); H.hl = P(0.040f, -0.004f, 0.036f); H.dors = Vector3Normalize(P(0.8f, 0.1f, 0.6f));
        for (int i = 0; i < 4; i++) {
            float y = 0.039f - i * 0.0255f, a0 = 6, a1 = 6 + 205 * lenK[i];
            for (int k = 0; k < 5; k++) { float a = (a0 + (a1 - a0) * k / 4.0f) * DEG2RAD; float RR = R * (1.0f - 0.02f * k); H.f[i][k] = P(RR * cosf(a), y + (k == 4 ? -0.002f : 0.0f), -RR * sinf(a) + (k == 4 ? 0.004f : 0.0f)); }
        }
        H.th[0] = P(0.042f, 0.034f, 0.020f); H.th[1] = P(0.008f, 0.064f, 0.026f); H.th[2] = P(-0.020f, 0.066f, 0.026f); H.th[3] = P(-0.040f, 0.056f, 0.006f);
    } else {
        H.pc = P(-0.012f, -0.046f, 0.0f); H.he = P(0.022f, 0.0045f, 0.036f); H.hl = P(-0.012f + s * 0.020f, -0.050f, 0.020f); H.dors = P(0.0f, -1.0f, 0.0f);
        for (int i = 0; i < 4; i++) {
            float z = 0.039f - i * 0.0255f, a0 = -125, a1 = -125 + 215 * lenK[i];
            for (int k = 0; k < 5; k++) { float a = (a0 + (a1 - a0) * k / 4.0f) * DEG2RAD; float RR = R * (1.0f - 0.02f * k); H.f[i][k] = P(RR * cosf(a), RR * sinf(a), z); }
        }
        H.th[0] = P(-0.042f, -0.042f, 0.030f); H.th[1] = P(-0.030f, 0.008f, -0.030f); H.th[2] = P(-0.026f, 0.026f, -0.056f); H.th[3] = P(-0.008f, 0.040f, -0.066f);
    }
    const float tr[4] = {0.0128f, 0.0118f, 0.0108f, 0.0098f}; for (int k = 0; k < 4; k++) H.thr[k] = tr[k];
    H.wr = PA(H.hl, s * 0.028f, -0.034f, 0.050f);
    V3 el = PA(H.wr, s * 0.26f, -0.40f, 0.42f);
    H.wr2 = P(H.wr.x + (el.x - H.wr.x) * 0.14f, H.wr.y + (el.y - H.wr.y) * 0.14f, H.wr.z + (el.z - H.wr.z) * 0.14f);
    return H;
}
static inline float d2v(V3 v) { return v.x * v.x + v.y * v.y + v.z * v.z; }
static float sdRC(V3 p, V3 a, V3 b, float r1, float r2) {
    V3 ba = Vector3Subtract(b, a); float l2 = d2v(ba), rr = r1 - r2, a2 = l2 - rr * rr, il2 = 1.0f / l2;
    V3 pa = Vector3Subtract(p, a); float y = Vector3DotProduct(pa, ba), z = y - l2;
    float x2 = d2v(Vector3Subtract(Vector3Scale(pa, l2), Vector3Scale(ba, y))), y2 = y * y * l2, z2 = z * z * l2;
    float k = (rr > 0 ? 1.0f : -1.0f) * rr * rr * x2;
    if ((z > 0 ? 1.0f : -1.0f) * a2 * z2 > k) return sqrtf(x2 + z2) * il2 - r2;
    if ((y > 0 ? 1.0f : -1.0f) * a2 * y2 < k) return sqrtf(x2 + y2) * il2 - r1;
    return (sqrtf(x2 * a2 * il2) + y * rr) * il2 - r1;
}
static inline float smin(float a, float b, float k) { float h = std::max(k - fabsf(a - b), 0.0f) / k; return std::min(a, b) - h * h * k * 0.25f; }
static float sdRBox(V3 p, V3 c, V3 he, float r) {
    V3 q = {fabsf(p.x - c.x) - he.x, fabsf(p.y - c.y) - he.y, fabsf(p.z - c.z) - he.z};
    V3 m = {std::max(q.x, 0.0f), std::max(q.y, 0.0f), std::max(q.z, 0.0f)};
    return Vector3Length(m) + std::min(std::max(q.x, std::max(q.y, q.z)), 0.0f) - r;
}
static inline float hh3(int x, int y, int z) { unsigned h = (unsigned)x * 73856093u ^ (unsigned)y * 19349663u ^ (unsigned)z * 83492791u; h = (h ^ (h >> 13)) * 1274126177u; return ((h ^ (h >> 16)) & 0xffff) / 65535.0f; }
static float vnz(V3 p) {
    int ix = (int)floorf(p.x), iy = (int)floorf(p.y), iz = (int)floorf(p.z); float fx = p.x - ix, fy = p.y - iy, fz = p.z - iz;
    fx = fx * fx * (3 - 2 * fx); fy = fy * fy * (3 - 2 * fy); fz = fz * fz * (3 - 2 * fz);
    auto L = [](float a, float b, float t) { return a + (b - a) * t; };
    return L(L(L(hh3(ix, iy, iz), hh3(ix + 1, iy, iz), fx), L(hh3(ix, iy + 1, iz), hh3(ix + 1, iy + 1, iz), fx), fy), L(L(hh3(ix, iy, iz + 1), hh3(ix + 1, iy, iz + 1), fx), L(hh3(ix, iy + 1, iz + 1), hh3(ix + 1, iy + 1, iz + 1), fx), fy), fz);
}
static float handSDF(const HPose &H, V3 p) {
    float palm = sdRBox(p, H.pc, H.he, 0.0085f);
    float fore = std::min(sdRC(p, H.hl, H.wr, 0.020f, 0.0225f), sdRC(p, H.wr, H.wr2, 0.0225f, 0.027f));
    float d = smin(palm, fore, 0.012f);
    for (int i = 0; i < 4; i++) { V3 kn = Vector3Add(H.f[i][0], Vector3Scale(H.dors, 0.002f)); d = smin(d, Vector3Length(Vector3Subtract(p, kn)) - 0.0076f, 0.006f); }
    for (int i = 0; i < 4; i++) {   // сухожилия на тыле кисти
        V3 a = Vector3Add(H.f[i][0], Vector3Scale(H.dors, 0.0045f)); V3 bq = Vector3Add(Vector3Lerp(H.hl, H.wr, 0.35f), Vector3Scale(H.dors, 0.013f));
        d = smin(d, sdRC(p, a, bq, 0.0034f, 0.0046f), 0.0045f);
    }
    d = smin(d, Vector3Length(Vector3Subtract(p, Vector3Add(Vector3Lerp(H.hl, H.wr, 0.55f), Vector3Scale(H.dors, 0.010f)))) - 0.0125f, 0.008f);   // косточка запястья
    float res = d;
    {   // большой палец
        V3 c = Vector3Scale(Vector3Add(H.th[0], H.th[3]), 0.5f);
        if (Vector3Length(Vector3Subtract(p, c)) < 0.12f) {
            float td = sdRC(p, H.th[0], H.th[1], H.thr[0] + 0.004f, H.thr[1]);
            td = std::min(td, sdRC(p, H.th[1], H.th[2], H.thr[1], H.thr[2])); td = std::min(td, sdRC(p, H.th[2], H.th[3], H.thr[2], H.thr[3]));
            res = std::min(res, smin(d, td, 0.010f));
        }
    }
    for (int i = 0; i < 4; i++) {
        V3 c = Vector3Scale(Vector3Add(H.f[i][0], H.f[i][4]), 0.5f);
        if (Vector3Length(Vector3Subtract(p, c)) > 0.09f) continue;
        float fd = 1e9f;
        for (int k = 0; k < 4; k++) fd = std::min(fd, sdRC(p, H.f[i][k], H.f[i][k + 1], H.fr[i] * FRK[k], H.fr[i] * FRK[k + 1]));
        fd = smin(fd, Vector3Length(Vector3Subtract(p, Vector3Add(H.f[i][1], Vector3Scale(H.dors, 0.0015f)))) - H.fr[i] * FRK[1] * 1.12f, 0.003f);
        fd = smin(fd, Vector3Length(Vector3Subtract(p, H.f[i][2])) - H.fr[i] * FRK[2] * 1.07f, 0.003f);
        res = std::min(res, smin(d, fd, 0.007f));
    }
    res += 0.0010f * (vnz(Vector3Scale(p, 150.0f)) - 0.5f) + 0.0004f * (vnz(Vector3Scale(p, 330.0f)) - 0.5f);
    return res;
}
static Mesh buildHand(const HPose &H) {
    V3 lo = H.pc, hi = H.pc;
    auto ext = [&](V3 v) { lo = P(std::min(lo.x, v.x), std::min(lo.y, v.y), std::min(lo.z, v.z)); hi = P(std::max(hi.x, v.x), std::max(hi.y, v.y), std::max(hi.z, v.z)); };
    for (int i = 0; i < 4; i++) for (int k = 0; k < 5; k++) ext(H.f[i][k]);
    for (int k = 0; k < 4; k++) ext(H.th[k]);
    ext(H.hl); ext(H.wr2); ext(PA(H.pc, 0.05f, 0.05f, 0.05f)); ext(PA(H.pc, -0.05f, -0.05f, -0.05f));
    lo = PA(lo, -0.03f, -0.03f, -0.03f); hi = PA(hi, 0.03f, 0.03f, 0.03f);
    float h = 0.0015f; int nx, ny, nz; std::vector<float> val; std::vector<int> cid;
    MB b; std::vector<unsigned char> col;
    for (int attempt = 0; attempt < 4; attempt++) {
        nx = (int)((hi.x - lo.x) / h) + 2; ny = (int)((hi.y - lo.y) / h) + 2; nz = (int)((hi.z - lo.z) / h) + 2;
        val.assign((size_t)nx * ny * nz, 0.0f);
        {
            int cnx = (nx - 1) / 4 + 2, cny = (ny - 1) / 4 + 2, cnz = (nz - 1) / 4 + 2;
            std::vector<float> cv((size_t)cnx * cny * cnz);
            for (int k = 0; k < cnz; k++) for (int j = 0; j < cny; j++) for (int i = 0; i < cnx; i++) cv[((size_t)k * cny + j) * cnx + i] = handSDF(H, P(lo.x + i * 4 * h, lo.y + j * 4 * h, lo.z + k * 4 * h));
            for (int k = 0; k < nz; k++) for (int j = 0; j < ny; j++) for (int i = 0; i < nx; i++) val[((size_t)k * ny + j) * nx + i] = cv[((size_t)(k / 4) * cny + (j / 4)) * cnx + (i / 4)];
            std::vector<char> done((size_t)nx * ny * nz, 0);
            for (int ck = 0; ck < cnz - 1; ck++) for (int cj = 0; cj < cny - 1; cj++) for (int ci = 0; ci < cnx - 1; ci++) {
                float mn = 1e9f;
                for (int q = 0; q < 8; q++) mn = std::min(mn, fabsf(cv[((size_t)(ck + (q >> 2)) * cny + (cj + ((q >> 1) & 1))) * cnx + (ci + (q & 1))]));
                if (mn > 7.6f * h) continue;
                for (int k = ck * 4; k <= ck * 4 + 4 && k < nz; k++) for (int j = cj * 4; j <= cj * 4 + 4 && j < ny; j++) for (int i = ci * 4; i <= ci * 4 + 4 && i < nx; i++) {
                    size_t id = ((size_t)k * ny + j) * nx + i; if (done[id]) continue; done[id] = 1;
                    val[id] = handSDF(H, P(lo.x + i * h, lo.y + j * h, lo.z + k * h));
                }
            }
        }
        cid.assign((size_t)(nx - 1) * (ny - 1) * (nz - 1), -1);
        b.P.clear(); b.N.clear(); b.I.clear();
        auto V = [&](int i, int j, int k) { return val[((size_t)k * ny + j) * nx + i]; };
        static const int ce[12][2] = {{0,1},{2,3},{4,5},{6,7},{0,2},{1,3},{4,6},{5,7},{0,4},{1,5},{2,6},{3,7}};
        for (int k = 0; k < nz - 1; k++) for (int j = 0; j < ny - 1; j++) for (int i = 0; i < nx - 1; i++) {
            float c[8]; int mask = 0;
            for (int q = 0; q < 8; q++) { c[q] = V(i + (q & 1), j + ((q >> 1) & 1), k + ((q >> 2) & 1)); if (c[q] < 0) mask |= 1 << q; }
            if (mask == 0 || mask == 255) continue;
            V3 acc = {0, 0, 0}; int cnt = 0;
            for (int e = 0; e < 12; e++) {
                int a = ce[e][0], bb = ce[e][1]; if ((c[a] < 0) == (c[bb] < 0)) continue;
                float t = c[a] / (c[a] - c[bb]);
                V3 pa = {(float)(a & 1), (float)((a >> 1) & 1), (float)((a >> 2) & 1)}, pb = {(float)(bb & 1), (float)((bb >> 1) & 1), (float)((bb >> 2) & 1)};
                acc = Vector3Add(acc, Vector3Lerp(pa, pb, t)); cnt++;
            }
            acc = Vector3Scale(acc, 1.0f / cnt);
            V3 pos = P(lo.x + (i + acc.x) * h, lo.y + (j + acc.y) * h, lo.z + (k + acc.z) * h);
            cid[((size_t)k * (ny - 1) + j) * (nx - 1) + i] = (int)(b.P.size() / 3);
            b.P.push_back(pos.x); b.P.push_back(pos.y); b.P.push_back(pos.z);
            float e = 0.0009f;
            V3 g = {handSDF(H, P(pos.x + e, pos.y, pos.z)) - handSDF(H, P(pos.x - e, pos.y, pos.z)), handSDF(H, P(pos.x, pos.y + e, pos.z)) - handSDF(H, P(pos.x, pos.y - e, pos.z)), handSDF(H, P(pos.x, pos.y, pos.z + e)) - handSDF(H, P(pos.x, pos.y, pos.z - e))};
            g = Vector3Normalize(g); b.N.push_back(g.x); b.N.push_back(g.y); b.N.push_back(g.z);
        }
        if (b.P.size() / 3 < 62000) break;
        h *= 1.25f;
    }
    auto CI = [&](int i, int j, int k) { return cid[((size_t)k * (ny - 1) + j) * (nx - 1) + i]; };
    for (int k = 0; k < nz; k++) for (int j = 0; j < ny; j++) for (int i = 0; i < nx; i++) {
        float v0 = val[((size_t)k * ny + j) * nx + i];
        for (int ax = 0; ax < 3; ax++) {
            int i2 = i + (ax == 0), j2 = j + (ax == 1), k2 = k + (ax == 2);
            if (i2 >= nx || j2 >= ny || k2 >= nz) continue;
            float v1 = val[((size_t)k2 * ny + j2) * nx + i2];
            if ((v0 < 0) == (v1 < 0)) continue;
            int u = (ax + 1) % 3, w = (ax + 2) % 3; int q[4];
            bool okc = true;
            int base[3] = {i, j, k};
            for (int m = 0; m < 4; m++) {
                int cc[3] = {base[0], base[1], base[2]};
                cc[u] -= (m & 1); cc[w] -= (m >> 1);
                if (cc[0] < 0 || cc[1] < 0 || cc[2] < 0 || cc[0] >= nx - 1 || cc[1] >= ny - 1 || cc[2] >= nz - 1) { okc = false; break; }
                q[m] = CI(cc[0], cc[1], cc[2]); if (q[m] < 0) { okc = false; break; }
            }
            if (!okc) continue;
            mbTri(b, q[0], q[1], q[3]); mbTri(b, q[0], q[3], q[2]);
        }
    }
    // цвета вершин: R - складка сустава, G - покраснение, B - волоски, A - окклюзия
    int nv = (int)(b.P.size() / 3); col.resize((size_t)nv * 4);
    for (int v = 0; v < nv; v++) {
        V3 p = {b.P[v * 3], b.P[v * 3 + 1], b.P[v * 3 + 2]}, n = {b.N[v * 3], b.N[v * 3 + 1], b.N[v * 3 + 2]};
        float cr = 0, rd = 0;
        for (int i = 0; i < 4; i++) {
            for (int k = 1; k < 4; k++) {
                float rj = H.fr[i] * FRK[k], dd = Vector3Length(Vector3Subtract(p, H.f[i][k])) - rj;
                cr = std::max(cr, expf(-powf(dd / 0.0008f, 2.0f))); rd = std::max(rd, expf(-powf(Vector3Length(Vector3Subtract(p, H.f[i][k])) / (rj + 0.004f), 2.0f)) * 0.6f);
            }
            rd = std::max(rd, expf(-powf(Vector3Length(Vector3Subtract(p, H.f[i][4])) / 0.011f, 2.0f)));
        }
        for (int k = 1; k < 3; k++) { float dd = Vector3Length(Vector3Subtract(p, H.th[k])) - H.thr[k]; cr = std::max(cr, expf(-powf(dd / 0.0008f, 2.0f))); }
        V3 ax = Vector3Subtract(H.wr2, H.hl); float L = Vector3Length(ax); float tt = Vector3DotProduct(Vector3Subtract(p, H.hl), ax) / (L * L);
        float hair = std::max(std::min(1.0f, std::max(0.0f, (tt - 0.1f) / 0.5f)), (Vector3Length(Vector3Subtract(p, H.pc)) < 0.05f ? 0.6f : 0.0f) * std::min(1.0f, std::max(0.0f, (Vector3DotProduct(n, H.dors) - 0.2f) / 0.6f)));
        float d1 = handSDF(H, Vector3Add(p, Vector3Scale(n, 0.004f))), d2 = handSDF(H, Vector3Add(p, Vector3Scale(n, 0.012f)));
        float ao = 0.5f * (std::min(1.0f, std::max(0.0f, d1 / 0.004f)) + std::min(1.0f, std::max(0.0f, d2 / 0.012f)));
        col[v * 4] = (unsigned char)(cr * 255); col[v * 4 + 1] = (unsigned char)(std::min(1.0f, rd) * 255); col[v * 4 + 2] = (unsigned char)(hair * 255); col[v * 4 + 3] = (unsigned char)(ao * 255);
    }
    Mesh m = {};
    m.vertexCount = nv; m.triangleCount = (int)(b.I.size() / 3);
    m.vertices = (float *)MemAlloc((unsigned)(b.P.size() * 4)); m.normals = (float *)MemAlloc((unsigned)(b.N.size() * 4));
    m.colors = (unsigned char *)MemAlloc((unsigned)col.size()); m.indices = (unsigned short *)MemAlloc((unsigned)(b.I.size() * 2));
    memcpy(m.vertices, b.P.data(), b.P.size() * 4); memcpy(m.normals, b.N.data(), b.N.size() * 4); memcpy(m.colors, col.data(), col.size()); memcpy(m.indices, b.I.data(), b.I.size() * 2);
    UploadMesh(&m, false);
    return m;
}
static Mesh gHandM[2][2]; static bool gHandOK[2][2];
static void vmPrebuild() {
    vmSetup(); if (!vmOK) return;
    for (int m = 0; m < 2; m++) for (int r = 0; r < 2; r++) if (!gHandOK[m][r]) { gHandM[m][r] = buildHand(poseOf(m, r != 0)); gHandOK[m][r] = true; }
}
static void nailOn(V3 G, V3 a, V3 b2, float r, V3 outN) {
    V3 d = Vector3Normalize(Vector3Subtract(b2, a));
    V3 Nn = Vector3Normalize(Vector3Subtract(outN, Vector3Scale(d, Vector3DotProduct(outN, d))));
    V3 c = P(G.x + a.x * 0.30f + b2.x * 0.70f + Nn.x * r * 0.62f, G.y + a.y * 0.30f + b2.y * 0.70f + Nn.y * r * 0.62f, G.z + a.z * 0.30f + b2.z * 0.70f + Nn.z * r * 0.62f);
    oell(c, d, Nn, r * 0.88f, r * 0.18f, r * 0.62f, VNAIL);
}
static void hand(V3 G, int mode, bool right) {
    int ri = right ? 1 : 0;
    HPose H = poseOf(mode, right);
    if (!gHandOK[mode][ri]) { gHandM[mode][ri] = buildHand(H); gHandOK[mode][ri] = true; }
    vmDraw(gHandM[mode][ri], MatrixTranslate(G.x, G.y, G.z), VSKIN, 1.0f, V3{1, 1, 1}, 2);
    for (int i = 0; i < 4; i++) {
        V3 outN = mode == 0 ? Vector3Normalize(P(H.f[i][3].x + H.f[i][4].x, 0, H.f[i][3].z + H.f[i][4].z)) : Vector3Normalize(P(H.f[i][3].x + H.f[i][4].x, H.f[i][3].y + H.f[i][4].y, 0));
        nailOn(G, H.f[i][3], H.f[i][4], H.fr[i] * 0.9f, outN);
    }
    nailOn(G, H.th[2], H.th[3], 0.0105f, mode == 0 ? Vector3Normalize(P(0.3f, 0.7f, 0.6f)) : Vector3Normalize(P(-0.5f, 0.3f, -0.4f)));
}
static void forearm(V3 G, int mode, bool right) {
    float s = right ? 1.0f : -1.0f;
    HPose H = poseOf(mode, right);
    V3 wr = PA(G, H.wr.x, H.wr.y, H.wr.z), el = PA(wr, s * 0.26f, -0.40f, 0.42f);
    auto at = [&](float t) { return P(wr.x + (el.x - wr.x) * t, wr.y + (el.y - wr.y) * t, wr.z + (el.z - wr.z) * t); };
    if (!right) {   // часы на запястье
        V3 w0 = at(0.016f), w1 = at(0.050f);
        rod(w0, w1, 0.0285f, 0.0295f, VGUN);
        V3 up = Vector3Normalize(P(0.0f, 1.0f, 0.15f)); V3 dc = P(w0.x + (w1.x - w0.x) * 0.5f + up.x * 0.028f, w0.y + (w1.y - w0.y) * 0.5f + up.y * 0.028f, w0.z + (w1.z - w0.z) * 0.5f + up.z * 0.028f);
        ell(dc, 0.020f, 0.006f, 0.020f, VSTEEL); ell(PA(dc, 0, 0.003f, 0), 0.0165f, 0.004f, 0.0165f, Color{24, 30, 26, 255}); ell(PA(dc, 0, 0.0055f, 0), 0.0155f, 0.0025f, 0.0155f, Color{90, 150, 190, 255});
    }
    rod(at(0.046f), at(0.11f), 0.037f, 0.038f, VCUFF);
    rod(at(0.044f), at(0.0465f), 0.0335f, 0.0335f, Color{12, 12, 14, 255});
    rod(at(0.105f), at(0.125f), 0.041f, 0.041f, VCUFF);
    rod(at(0.12f), at(1.0f), 0.041f, 0.052f, VSLEEVE); ball(el, 0.052f, VSLEEVE);
    for (int i = 0; i < 5; i++) { float t = 0.28f + i * 0.12f; rod(at(t), at(t + 0.014f), 0.0455f + 0.0025f * i, 0.0455f + 0.0025f * i, VSLEEVE); }
}

static void drawViewModel() {
    vmM = MatrixIdentity(); vmSp = 0;
    float t = (float)GetTime();
    float spd = std::min(1.0f, hypotf(pl.vel.x, pl.vel.z) / 4.5f);
    float bx = sinf(vmBob) * 0.010f * spd, by = fabsf(cosf(vmBob)) * 0.012f * spd + sinf(t * 1.3f) * 0.002f;
    V3 base = {0.22f + bx, -0.17f + by, -0.48f + vmKick * 0.06f};
    float kickA = vmKick * 4.0f;
    Color wood = {132, 86, 52, 255}, woodD = {96, 60, 38, 255}, steel = VSTEEL, olive = {72, 86, 52, 255}, orange = {226, 110, 32, 255}, glass = {90, 150, 190, 255};
    switch (tool) {
    case 0: {   // кувалда
        float p = swing > 0 ? swing / 0.4f : 0, ang;
        if (swing <= 0) ang = -12 + sinf(t * 1.5f) * 1.0f;
        else if (p < 0.3f) ang = -12 + 55 * (p / 0.3f);
        else if (p < 0.7f) ang = 43 - 125 * ((p - 0.3f) / 0.4f);
        else ang = -82 + 70 * ((p - 0.7f) / 0.3f);
        vmPush(); vmT(base.x, base.y, base.z); vmR(ang, 1, 0, 0); vmR(-10, 0, 0, 1);
        rod(P(0, -0.13f, 0), P(0, 0.64f, 0), 0.0155f, 0.0185f, wood);
        rod(P(0, -0.12f, 0), P(0, 0.18f, 0), 0.0215f, 0.0215f, VDARK); ball(P(0, -0.125f, 0), 0.026f, VDARK);
        for (int i = 0; i < 6; i++) rod(P(0, -0.09f + i * 0.05f, 0), P(0, -0.083f + i * 0.05f, 0), 0.0228f, 0.0228f, VGUN);
        rod(P(-0.14f, 0.70f, 0), P(0.14f, 0.70f, 0), 0.046f, 0.046f, steel);
        rod(P(-0.17f, 0.70f, 0), P(-0.135f, 0.70f, 0), 0.056f, 0.056f, VSTEEL); rod(P(0.135f, 0.70f, 0), P(0.17f, 0.70f, 0), 0.056f, 0.056f, VSTEEL);
        rod(P(-0.172f, 0.70f, 0), P(-0.168f, 0.70f, 0), 0.050f, 0.050f, VMID); rod(P(0.168f, 0.70f, 0), P(0.172f, 0.70f, 0), 0.050f, 0.050f, VMID);
        rod(P(0, 0.62f, 0), P(0, 0.66f, 0), 0.034f, 0.034f, VMID);
        hand(P(0, 0.02f, 0), 0, true);
        vmPop();
        forearm(P(base.x, base.y + 0.02f, base.z), 0, true);
        break; }
    case 1: {   // винтовка
        V3 G = P(base.x - 0.03f, base.y + 0.02f, base.z);
        vmPush(); vmT(G.x, G.y, G.z); vmR(kickA, 1, 0, 0);
        rbox(P(0, 0.0f, -0.08f), 0.050f, 0.060f, 0.34f, VGUN);                       // ствольная коробка
        rbox(P(0, 0.040f, -0.10f), 0.046f, 0.030f, 0.30f, VMID); rbox(P(0, 0.062f, -0.10f), 0.032f, 0.010f, 0.28f, VDARK);
        rod(P(0, 0.010f, -0.24f), P(0, 0.010f, -0.52f), 0.026f, 0.024f, VMID);       // цевьё
        for (int i = 0; i < 5; i++) rod(P(0, 0.010f, -0.28f - i * 0.05f), P(0, 0.010f, -0.292f - i * 0.05f), 0.0285f, 0.0285f, VDARK);
        rod(P(0, 0.016f, -0.50f), P(0, 0.016f, -0.86f), 0.0105f, 0.0090f, VDARK);     // ствол
        rod(P(0, 0.016f, -0.84f), P(0, 0.016f, -0.93f), 0.0165f, 0.0165f, VGUN);      // пламегаситель
        rod(P(0, 0.016f, -0.90f), P(0, 0.016f, -0.905f), 0.0185f, 0.0185f, VDARK);
        rbox(P(0, 0.050f, -0.56f), 0.012f, 0.040f, 0.012f, VGUN);                    // мушка
        rbox(P(0, -0.035f, 0.30f), 0.044f, 0.075f, 0.30f, VGUN);                     // приклад
        rbox(P(0, -0.040f, 0.465f), 0.050f, 0.115f, 0.030f, VDARK);
        vmPush(); vmT(0, -0.105f, 0.045f); vmR(16, 1, 0, 0); rbox(P(0, 0, 0), 0.034f, 0.120f, 0.030f, VDARK); vmPop();   // рукоять
        vmPush(); vmT(0, -0.115f, -0.125f); vmR(-10, 1, 0, 0); rbox(P(0, 0, 0), 0.032f, 0.150f, 0.052f, VMID); vmPop();   // магазин
        rod(P(0, 0.083f, -0.00f), P(0, 0.083f, -0.17f), 0.021f, 0.021f, VDARK);        // оптика
        rod(P(0, 0.083f, 0.0f), P(0, 0.083f, -0.01f), 0.026f, 0.026f, VGUN); rod(P(0, 0.083f, -0.17f), P(0, 0.083f, -0.18f), 0.027f, 0.027f, VGUN);
        rod(P(0, 0.083f, -0.181f), P(0, 0.083f, -0.183f), 0.021f, 0.021f, glass);
        rbox(P(0, 0.065f, -0.04f), 0.014f, 0.022f, 0.04f, VGUN); rbox(P(0, 0.065f, -0.13f), 0.014f, 0.022f, 0.04f, VGUN);
        hand(P(0, -0.105f, 0.045f), 0, true);
        vmPop();
        forearm(P(G.x, G.y - 0.105f, G.z + 0.045f), 0, true);
        hand(P(G.x - 0.012f, G.y + 0.012f, G.z - 0.36f), 1, false); forearm(P(G.x - 0.012f, G.y + 0.012f, G.z - 0.36f), 1, false);
        if (cool > 0.05f) {
            vmPush(); vmT(G.x, G.y + 0.016f, G.z - 0.97f);
            ball(P(0, 0, 0), 0.045f + 0.025f * rf(), Color{255, 220, 120, 255}); rod(P(0, 0, 0), P(0, 0, -0.16f), 0.02f, 0.0f, Color{255, 190, 80, 255});
            ball(P(0, 0, -0.03f), 0.025f, Color{255, 255, 225, 255});
            vmPop();
        }
        break; }
    case 5: {   // дробовик
        V3 G = P(base.x - 0.03f, base.y + 0.02f, base.z);
        vmPush(); vmT(G.x, G.y, G.z); vmR(kickA * 1.4f, 1, 0, 0);
        rbox(P(0, 0.0f, -0.04f), 0.056f, 0.075f, 0.20f, VGUN); rbox(P(0, 0.0f, -0.04f), 0.060f, 0.040f, 0.12f, VMID);
        rod(P(-0.0155f, 0.020f, -0.12f), P(-0.0155f, 0.020f, -0.86f), 0.0145f, 0.0145f, VDARK);
        rod(P(0.0155f, 0.020f, -0.12f), P(0.0155f, 0.020f, -0.86f), 0.0145f, 0.0145f, VDARK);
        rbox(P(0, 0.039f, -0.50f), 0.016f, 0.008f, 0.74f, VMID);
        ball(P(0, 0.047f, -0.855f), 0.007f, steel);
        rod(P(-0.0155f, 0.020f, -0.86f), P(-0.0155f, 0.020f, -0.868f), 0.0165f, 0.0165f, VMID); rod(P(0.0155f, 0.020f, -0.86f), P(0.0155f, 0.020f, -0.868f), 0.0165f, 0.0165f, VMID);
        rbox(P(0, -0.012f, -0.36f), 0.052f, 0.048f, 0.22f, woodD);
        rod(P(0, -0.012f, -0.46f), P(0, -0.012f, -0.47f), 0.036f, 0.036f, VGUN);
        vmPush(); vmT(0, -0.040f, 0.28f); vmR(-9, 1, 0, 0); rbox(P(0, 0, 0), 0.050f, 0.105f, 0.32f, wood); vmPop();
        rbox(P(0, -0.060f, 0.455f), 0.052f, 0.125f, 0.026f, VDARK);
        vmPush(); vmT(0, -0.085f, 0.04f); vmR(12, 1, 0, 0); rbox(P(0, 0, 0), 0.034f, 0.115f, 0.030f, woodD); vmPop();
        hand(P(0, -0.085f, 0.04f), 0, true);
        vmPop();
        forearm(P(G.x, G.y - 0.085f, G.z + 0.04f), 0, true);
        hand(P(G.x - 0.012f, G.y - 0.012f, G.z - 0.38f), 1, false); forearm(P(G.x - 0.012f, G.y - 0.012f, G.z - 0.38f), 1, false);
        if (cool > 0.68f) {
            vmPush(); vmT(G.x, G.y + 0.02f, G.z - 0.93f);
            ball(P(0, 0, 0), 0.08f + 0.04f * rf(), Color{255, 215, 110, 255}); rod(P(0, 0, 0), P(0, 0, -0.26f), 0.05f, 0.0f, Color{255, 170, 70, 255});
            ball(P(0, 0, -0.04f), 0.045f, Color{255, 255, 230, 255});
            vmPop();
        }
        break; }
    case 2: {   // граната
        V3 h = {base.x - 0.03f, base.y + 0.04f, base.z - 0.04f};
        vmPush(); vmT(h.x, h.y, h.z); vmR(sinf(t * 1.4f) * 2.0f, 0, 0, 1);
        ell(P(0, 0, 0), 0.034f, 0.052f, 0.034f, olive);
        for (int i = -2; i <= 2; i++) rod(P(0, i * 0.018f - 0.002f, 0), P(0, i * 0.018f + 0.002f, 0), 0.0352f * sqrtf(1.0f - powf(i * 0.018f / 0.052f, 2.0f)) + 0.002f, 0.0352f * sqrtf(1.0f - powf(i * 0.018f / 0.052f, 2.0f)) + 0.002f, Color{54, 66, 40, 255});
        rod(P(0, 0.050f, 0), P(0, 0.078f, 0), 0.016f, 0.014f, steel);
        rod(P(0.0f, 0.078f, 0), P(0.0f, 0.082f, 0), 0.020f, 0.020f, VMID);
        cap(P(0.018f, 0.082f, 0), P(0.045f, 0.060f, 0), 0.006f, steel); cap(P(0.045f, 0.060f, 0), P(0.040f, 0.0f, 0), 0.006f, steel);
        for (int i = 0; i < 12; i++) { float a = i * 0.5236f; ball(P(-0.014f + 0.014f * cosf(a), 0.092f, 0.014f * sinf(a)), 0.0026f, steel); }
        vmPush(); vmS(1.15f, 1.15f, 1.15f); hand(P(0, 0, 0), 0, true); vmPop();
        vmPop();
        forearm(P(h.x, h.y, h.z + 0.004f), 0, true);
        break; }
    case 3: {   // ракетница
        V3 G = P(base.x - 0.08f, base.y + 0.075f, base.z);
        vmPush(); vmT(G.x, G.y, G.z); vmR(kickA * 0.6f, 1, 0, 0);
        Color gr = {74, 92, 58, 255};
        rod(P(0, 0, 0.45f), P(0, 0, -0.78f), 0.064f, 0.064f, gr);
        rod(P(0, 0, 0.45f), P(0, 0, 0.58f), 0.064f, 0.098f, VDARK); rod(P(0, 0, -0.78f), P(0, 0, -0.84f), 0.064f, 0.078f, VDARK);
        rod(P(0, 0, -0.84f), P(0, 0, -0.842f), 0.070f, 0.070f, Color{30, 30, 30, 255});
        for (float z : {-0.55f, -0.18f, 0.18f}) rod(P(0, 0, z), P(0, 0, z + 0.035f), 0.0675f, 0.0675f, Color{226, 188, 60, 255});
        rbox(P(0, 0.090f, -0.20f), 0.040f, 0.050f, 0.20f, VDARK); rod(P(0, 0.090f, -0.30f), P(0, 0.090f, -0.31f), 0.020f, 0.020f, glass);
        rbox(P(0, 0.068f, 0.18f), 0.030f, 0.030f, 0.10f, VMID);
        vmPush(); vmT(0.03f, -0.115f, 0.03f); vmR(10, 1, 0, 0); rbox(P(0, 0, 0), 0.034f, 0.120f, 0.030f, VDARK); vmPop();
        vmPush(); vmT(0.0f, -0.10f, -0.34f); vmR(-12, 1, 0, 0); rbox(P(0, 0, 0), 0.034f, 0.110f, 0.030f, VDARK); vmPop();
        hand(P(0.03f, -0.115f, 0.03f), 0, true);
        vmPop();
        forearm(P(G.x + 0.03f, G.y - 0.115f, G.z + 0.03f), 0, true);
        hand(P(G.x, G.y - 0.10f + 0.0f, G.z - 0.34f), 0, false); forearm(P(G.x, G.y - 0.10f, G.z - 0.34f), 0, false);
        break; }
    case 4: {   // C4 и пульт
        V3 a = {base.x - 0.04f, base.y + 0.02f, base.z - 0.06f};
        vmPush(); vmT(a.x, a.y, a.z); vmR(-18, 1, 0, 0);
        rbox(P(0, 0.0f, 0), 0.062f, 0.028f, 0.125f, VGUN);
        rod(P(0, 0.014f, -0.02f), P(0, 0.024f, -0.02f), 0.011f, 0.011f, Color{215, 40, 36, 255}); ball(P(0, 0.024f, -0.02f), 0.011f, Color{235, 52, 46, 255});
        ball(P(0.02f, 0.016f, 0.03f), 0.005f, Color{60, 230, 90, 255});
        rod(P(-0.022f, 0.014f, 0.055f), P(-0.022f, 0.12f, 0.062f), 0.003f, 0.0025f, VMID);
        hand(P(0, 0.0f, 0.0f), 1, true);
        vmPop();
        forearm(P(a.x, a.y, a.z), 1, true);
        V3 b = {base.x - 0.27f, base.y + 0.03f, base.z - 0.10f};
        vmPush(); vmT(b.x, b.y, b.z); vmR(-12, 1, 0, 0); vmR(10, 0, 1, 0);
        rbox(P(0, 0, 0), 0.17f, 0.050f, 0.095f, Color{206, 196, 170, 255});
        rbox(P(0, 0.027f, 0), 0.14f, 0.008f, 0.070f, Color{176, 166, 142, 255});
        rbox(P(0.045f, 0.034f, 0), 0.050f, 0.010f, 0.032f, Color{24, 30, 26, 255});
        rod(P(-0.07f, 0.030f, 0), P(-0.07f, 0.038f, 0), 0.008f, 0.008f, Color{205, 40, 40, 255});
        cap(P(-0.085f, 0.0f, 0.03f), P(-0.11f, -0.05f, 0.12f), 0.003f, Color{200, 40, 40, 255});
        vmPop();
        hand(P(base.x - 0.27f, base.y - 0.03f, base.z - 0.10f), 1, false); forearm(P(base.x - 0.27f, base.y - 0.03f, base.z - 0.10f), 1, false);
        break; }
    case 6: {   // плазменный резак
        V3 G = P(base.x - 0.05f, base.y + 0.03f, base.z - 0.02f);
        vmPush(); vmT(G.x, G.y, G.z);
        rod(P(0, 0, 0.30f), P(0, 0, -0.22f), 0.036f, 0.036f, orange);
        rod(P(0, 0, -0.22f), P(0, 0, -0.36f), 0.036f, 0.016f, steel); rod(P(0, 0, -0.36f), P(0, 0, -0.45f), 0.016f, 0.011f, VSTEEL);
        for (float z : {0.02f, -0.19f}) rod(P(0, 0, z), P(0, 0, z - 0.03f), 0.040f, 0.040f, VDARK);
        rod(P(0, 0.0f, 0.30f), P(0, 0, 0.33f), 0.040f, 0.040f, VDARK);
        cap(P(0, -0.01f, 0.33f), P(0.05f, -0.12f, 0.55f), 0.014f, VDARK);
        rbox(P(0, 0.048f, -0.05f), 0.050f, 0.030f, 0.12f, VMID); ball(P(0, 0.066f, -0.05f), 0.007f, Color{70, 235, 110, 255});
        vmPush(); vmT(0, -0.075f, 0.09f); vmR(10, 1, 0, 0); rbox(P(0, 0, 0), 0.034f, 0.105f, 0.030f, VDARK); vmPop();
        hand(P(0, -0.075f, 0.09f), 0, true);
        vmPop();
        forearm(P(G.x, G.y - 0.075f, G.z + 0.09f), 0, true);
        hand(P(G.x, G.y, G.z - 0.12f), 1, false); forearm(P(G.x, G.y, G.z - 0.12f), 1, false);
        if (fakeL || IsMouseButtonDown(MOUSE_BUTTON_LEFT)) {
            vmPush(); vmT(G.x, G.y, G.z - 0.50f);
            ball(P(0, 0, 0), 0.020f + 0.010f * rf(), Color{255, 248, 210, 255});
            rod(P(0, 0, 0), P(0, 0, -0.20f - 0.06f * rf()), 0.014f, 0.0f, Color{255, 170, 60, 255});
            rod(P(0, 0, 0), P(0, 0, -0.12f), 0.024f, 0.0f, Color{255, 120, 40, 200});
            vmPop();
        }
        break; }
    default: {  // разрушающий шар на цепи
        V3 h = {base.x - 0.02f, base.y + 0.02f, base.z - 0.02f};
        float sw = sinf(t * 2.0f) * 0.02f + sinf(vmBob) * 0.03f * spd;
        rod(P(h.x, h.y - 0.08f, h.z), P(h.x, h.y + 0.14f, h.z), 0.017f, 0.017f, wood);
        rod(P(h.x, h.y - 0.07f, h.z), P(h.x, h.y + 0.05f, h.z), 0.0215f, 0.0215f, VDARK);
        hand(P(h.x, h.y, h.z), 0, true); forearm(P(h.x, h.y, h.z), 0, true);
        V3 top = {h.x, h.y + 0.14f, h.z};
        V3 ballp = {h.x + sw, h.y - 0.36f, h.z - 0.10f};
        V3 hang = P(ballp.x, ballp.y + 0.10f, ballp.z);
        for (int i = 0; i < 9; i++) {
            float k = i / 8.0f; V3 p = Vector3Lerp(top, hang, k); V3 q = Vector3Lerp(top, hang, std::min(1.0f, k + 0.1f));
            // звено цепи
            cap(p, q, (i & 1) ? 0.0055f : 0.0055f, steel);
            ball(p, 0.0075f, VSTEEL);
        }
        ball(ballp, 0.10f, Color{86, 92, 102, 255});
        ell(P(ballp.x - 0.03f, ballp.y + 0.04f, ballp.z - 0.05f), 0.03f, 0.015f, 0.015f, Color{150, 156, 166, 255});
        for (int i = 0; i < 10; i++) {
            float a = i * 0.6283f; float b2 = (i % 3 - 1) * 0.5f;
            V3 d = Vector3Normalize(P(cosf(a) * cosf(b2), sinf(a) * cosf(b2), sinf(b2) + (i & 1 ? 0.6f : -0.6f)));
            rod(P(ballp.x + d.x * 0.095f, ballp.y + d.y * 0.095f, ballp.z + d.z * 0.095f), P(ballp.x + d.x * 0.145f, ballp.y + d.y * 0.145f, ballp.z + d.z * 0.145f), 0.016f, 0.0f, Color{40, 42, 48, 255});
        }
        break; }
    }
}

static void shadowPass() {
    Vector3 sun = sunDirV(), c = {22.4f, 4.0f, 22.4f};
    Camera3D lc = {};
    lc.position = Vector3Add(c, Vector3Scale(sun, 60.0f)); lc.target = c; lc.up = Vector3{0, 1, 0};
    lc.fovy = 70.0f; lc.projection = CAMERA_ORTHOGRAPHIC;
    BeginTextureMode(gShadow);
    ClearBackground(WHITE);
    rlDisableColorBlend();
    rlSetClipPlanes(10.0, 110.0);
    BeginMode3D(lc);
    Matrix lv = rlGetMatrixModelview(), lp = rlGetMatrixProjection();
    for (int cy = 0; cy < CHY; cy++) for (int cz = 0; cz < CHZ; cz++) for (int cx = 0; cx < CHX; cx++) {
        int ci = chunkIndex(cx, cy, cz);
        if (!hasMesh[ci]) continue;
        Matrix m = MatrixMultiply(MatrixScale(VS, VS, VS), MatrixTranslate(cx * CS * VS, cy * CS * VS, cz * CS * VS));
        DrawMesh(chunkMesh[ci], gShMat, m);
    }
    for (auto &b : bodies) if (b.alive && b.mesh.vertexCount > 0) DrawMesh(b.mesh, gShMat, bodyMatrix(b));
    BeginShaderMode(gDepthSh);
    for (auto &d : debs) if (d.type == 0) DrawCube(d.p, d.s, d.s, d.s, WHITE);
    EndShaderMode();
    EndMode3D();
    rlSetClipPlanes(0.05, 300.0);
    rlEnableColorBlend();
    EndTextureMode();
    gLightVP = MatrixMultiply(lv, lp);
}

static void renderPost(const Camera3D &cam, float aspect, float maxDist) {
    if (!gShaderOn) { renderScene(cam, aspect, maxDist); return; }
    int w = GetScreenWidth(), h = GetScreenHeight();
    if (w != rtW || h != rtH) { if (rtW) UnloadRenderTexture(gRT); gRT = LoadRenderTexture(w, h); rtW = w; rtH = h; SetTextureFilter(gRT.texture, TEXTURE_FILTER_BILINEAR); }
    bool shadows = gShadowOn && S.shadows > 0.5f;
    if (shadows) shadowPass();
    Vector3 sun = sunDirV(), fog = {0.80f, 0.88f, 0.94f};
    Shader *shs[2] = {&gWorldSh, &gDebSh};
    for (Shader *sh : shs) {
        setU3(*sh, "camPos", cam.position); setU3(*sh, "sunDir", sun); setU3(*sh, "fogColor", fog);
        setU1(*sh, "fogDist", 95.0f);
        setU1(*sh, "shadowOn", shadows ? 1.0f : 0.0f);
        setU3(*sh, "boomPos", boomPos); setU1(*sh, "boomI", boomI);
        int slot = 10; SetShaderValue(*sh, GetShaderLocation(*sh, "shadowMap"), &slot, SHADER_UNIFORM_INT);
        SetShaderValueMatrix(*sh, GetShaderLocation(*sh, "lightVP"), gLightVP);
    }
    BeginTextureMode(gRT);
    ClearBackground(BLACK);
    if (shadows) { rlActiveTextureSlot(10); rlEnableTexture(gShadow.texture.id); rlActiveTextureSlot(0); }
    renderScene(cam, aspect, maxDist);
    EndTextureMode();
    if (drawVM) {
        if (w != vmW || h != vmH) { if (vmW) UnloadRenderTexture(gVM); gVM = LoadRenderTexture(w, h); vmW = w; vmH = h; SetTextureFilter(gVM.texture, TEXTURE_FILTER_BILINEAR); }
        vmSetup();
        if (vmOK) {
            V3 sw = sunDirV(); Matrix Vw = GetCameraMatrix(cam);
            V3 sv = {Vw.m0 * sw.x + Vw.m4 * sw.y + Vw.m8 * sw.z, Vw.m1 * sw.x + Vw.m5 * sw.y + Vw.m9 * sw.z, Vw.m2 * sw.x + Vw.m6 * sw.y + Vw.m10 * sw.z};
            float tgt = 1.0f;
            for (float t = 0.4f; t < 30.0f; t += 0.4f) {
                V3 q = Vector3Add(cam.position, Vector3Scale(sw, t));
                if (getv((int)floorf(q.x / VS), (int)floorf(q.y / VS), (int)floorf(q.z / VS))) { tgt = 0.0f; break; }
            }
            vmSun += (tgt - vmSun) * 0.2f;
            float svv[3] = {sv.x, sv.y, sv.z}, sc[3] = {1.0f, 0.90f, 0.74f}, at[3] = {0.70f, 0.76f, 0.88f}, ab[3] = {0.42f, 0.41f, 0.44f};
            SetShaderValue(gVMSh, lSunV, svv, SHADER_UNIFORM_VEC3); SetShaderValue(gVMSh, lSunC, sc, SHADER_UNIFORM_VEC3);
            SetShaderValue(gVMSh, lAmbT, at, SHADER_UNIFORM_VEC3); SetShaderValue(gVMSh, lAmbB, ab, SHADER_UNIFORM_VEC3);
            SetShaderValue(gVMSh, lSunVis, &vmSun, SHADER_UNIFORM_FLOAT);
        }
        BeginTextureMode(gVM);
        ClearBackground(BLANK);
        Camera3D vc = {};
        vc.position = Vector3{0, 0, 0}; vc.target = Vector3{0, 0, -1}; vc.up = Vector3{0, 1, 0}; vc.fovy = 70; vc.projection = CAMERA_PERSPECTIVE;
        rlSetClipPlanes(0.02, 6.0);
        BeginMode3D(vc);
        drawViewModel();
        EndMode3D();
        rlSetClipPlanes(0.05, 300.0);
        EndTextureMode();
        BeginTextureMode(gRT);
        DrawTextureRec(gVM.texture, Rectangle{0, 0, (float)w, -(float)h}, Vector2{0, 0}, WHITE);
        EndTextureMode();
    }
    float res[2] = {(float)w, (float)h};
    SetShaderValue(gPostSh, GetShaderLocation(gPostSh, "res"), res, SHADER_UNIFORM_VEC2);
    setU1(gPostSh, "flash", flashAmt);
    BeginShaderMode(gPostSh);
    DrawTextureRec(gRT.texture, Rectangle{0, 0, (float)w, -(float)h}, Vector2{0, 0}, WHITE);
    EndShaderMode();
}
static void renderScene(const Camera3D &cam, float aspect, float maxDist) {
    if (gShaderOn) {
        int w = GetScreenWidth(), h = GetScreenHeight();
        Vector3 f = Vector3Normalize(Vector3Subtract(cam.target, cam.position));
        Vector3 r = Vector3Normalize(Vector3CrossProduct(f, cam.up)), u = Vector3CrossProduct(r, f);
        float tv = tanf(cam.fovy * DEG2RAD * 0.5f); float th[2] = {tv * aspect, tv}; float res[2] = {(float)w, (float)h};
        setU3(gSkySh, "camF", f); setU3(gSkySh, "camR", r); setU3(gSkySh, "camU", u); setU3(gSkySh, "sunDir", sunDirV());
        SetShaderValue(gSkySh, GetShaderLocation(gSkySh, "tanHV"), th, SHADER_UNIFORM_VEC2);
        SetShaderValue(gSkySh, GetShaderLocation(gSkySh, "res"), res, SHADER_UNIFORM_VEC2);
        setU1(gSkySh, "time", (float)GetTime());
        BeginShaderMode(gSkySh); DrawRectangle(0, 0, w, h, WHITE); EndShaderMode();
    } else DrawRectangleGradientV(0, 0, GetScreenWidth(), GetScreenHeight(), Color{96, 150, 215, 255}, Color{205, 225, 240, 255});
    BeginMode3D(cam);
    DrawPlane(Vector3{22.4f, -0.02f, 22.4f}, Vector2{800, 800}, Color{58, 78, 52, 255});
    drawWorld(cam, aspect, maxDist);
    if (gShaderOn) BeginShaderMode(gDebSh);
    for (auto &d : debs) if (d.type == 0) DrawCube(d.p, d.s, d.s, d.s, d.c);
    for (auto &b : balls) DrawSphere(b.p, 0.45f, Color{85, 88, 98, 255});
    if (gShaderOn) EndShaderMode();
    for (auto &b : bombs) {
        if (b.c4) {
            DrawCube(b.p, 0.28f, 0.1f, 0.18f, Color{210, 205, 190, 255});
            if (fmodf((float)GetTime(), 0.8f) < 0.2f) DrawSphere(Vector3{b.p.x, b.p.y + 0.08f, b.p.z}, 0.035f, RED);
        } else DrawSphere(b.p, 0.1f, Color{50, 70, 50, 255});
    }
    for (auto &r : rockets) DrawSphere(r.p, 0.12f, Color{200, 200, 210, 255});
    for (auto &t : tracers) DrawLine3D(t.a, t.b, Color{255, 230, 140, 255});
    rlDisableDepthMask();
    for (auto &d : debs) {
        if (d.type == 1) {
            float a = Clamp(d.life * 3.0f, 0.0f, 1.0f);
            DrawCube(d.p, d.s, d.s, d.s, Color{d.c.r, d.c.g, d.c.b, (u8)(255 * a)});
        } else if (d.type == 2) {
            float a = Clamp(d.life / 1.4f, 0.0f, 1.0f);
            DrawCube(d.p, d.s, d.s, d.s, Color{d.c.r, d.c.g, d.c.b, (u8)(150 * a)});
        }
    }
    rlEnableDepthMask();
    EndMode3D();
}

// ------------------------------------------------------------------ загрузка / сброс мира
static int genStage = 0, meshNext = 0;
static float dispProg = 0, loadT = 0;
static const char *STAGE_TXT[GEN_STAGES + 1] = {"Готовим местность", "Возводим главные здания", "Ставим постройки", "Достраиваем кварталы", "Доделываем детали", "Завозим грузы и технику", "Добавляем объекты", "Деревья, фонари, ограды", "Собираем геометрию"};
static const char *TIPS[] = {"Кувалда пробивает стены вблизи, ракета выносит целые этажи.",
                             "Если убрать опору, дом начнёт падать — целься в основание.",
                             "С4 можно расставить по всему зданию и взорвать одновременно.",
                             "Стекло ломается легче всего, металл — тяжелее всего.",
                             "Нажми N, чтобы построить город заново."};

static void startGen(State target) {
    for (int i = 0; i < NCH; i++) { if (hasMesh[i]) { UnloadMesh(chunkMesh[i]); hasMesh[i] = false; } inQ[i] = 0; }
    for (auto &b : bodies) if (b.mesh.vertexCount > 0) UnloadMesh(b.mesh);
    balls.clear(); bodies.clear(); debs.clear(); bombs.clear(); rockets.clear(); tracers.clear(); dirtyQ.clear();
    destroyed = 0; shakeAmt = 0; genStage = 0; meshNext = 0; dispProg = 0; loadT = 0;
    state = ST_LOADING; loadTarget = target;
}

static void loadStep() {
    if (genStage < GEN_STAGES) { genStep(genStage); genStage++; }
    else if (meshNext < NCH) { int n = 0; while (meshNext < NCH && n < 48) { rebuildChunk(meshNext++); n++; } }
}

static void startGame() {
    spawnPlayer(); tool = 0; cool = 0; swing = 0; gameT = 0;
    bombs.clear(); rockets.clear(); tracers.clear(); balls.clear(); gameFrames = 0;
    state = ST_GAME; DisableCursor(); skipMouse = 2;
}

int main(int argc, char **argv) {
    video = (argc > 1 && strcmp(argv[1], "--video") == 0);
    if (video && argc > 2) videoMap = atoi(argv[2]);
    if (video) curMap = videoMap;
    bool shots = (argc > 1 && strcmp(argv[1], "--shots") == 0) || video;
    int vf = 0;
    SetConfigFlags(FLAG_WINDOW_RESIZABLE | (shots ? 0 : (FLAG_MSAA_4X_HINT | FLAG_VSYNC_HINT)));
    SetTraceLogLevel(LOG_WARNING);
    InitWindow(1280, 720, "VOXSMASH");
    SetExitKey(0);
    SetWindowMinSize(800, 450);
    rlSetClipPlanes(0.05, 300.0);
    initPalette();
    W.assign((size_t)NX * NY * NZ, 0);
    gMat = LoadMaterialDefault();
    {
        const char *fsLight = R"GLSL(#version 330
in vec4 fragColor; in vec3 wpos; in vec3 vpos; in vec3 fnorm; out vec4 finalColor;
float h21(vec2 p){ return fract(sin(dot(p, vec2(127.1,311.7)))*43758.5453); }
float vn(vec2 p){ vec2 i=floor(p), f=fract(p); f=f*f*(3.0-2.0*f);
  return mix(mix(h21(i),h21(i+vec2(1,0)),f.x), mix(h21(i+vec2(0,1)),h21(i+vec2(1,1)),f.x), f.y); }
vec2 uvOf(vec3 p, vec3 n){ vec3 a=abs(n); if(a.y>=a.x && a.y>=a.z) return p.xz; if(a.x>=a.z) return p.zy; return p.xy; }
vec3 matTex(int m, vec3 c, vec3 p, vec3 n){
  vec2 q = uvOf(p, n);
  float lum = dot(c, vec3(0.3,0.59,0.11));
  if(m==5){
    float rowH = 0.0875; float row = floor(q.y/rowH);
    float bx = (q.x + mod(row,2.0)*0.125)/0.25; vec2 cell = vec2(floor(bx), row);
    vec2 f = vec2(fract(bx), fract(q.y/rowH));
    float mort = clamp(step(f.x,0.05)+step(f.y,0.13), 0.0, 1.0);
    vec3 br = c*(0.82+0.34*h21(cell))*(0.92+0.16*vn(q*70.0));
    vec3 mo = vec3(0.78,0.76,0.70)*lum*1.5;
    return mix(br, mo, mort*0.9);
  }
  if(m==1){ float s=vn(q*13.5); vec3 r=c*(0.82+0.3*s)*(0.93+0.14*vn(q*4.0)); if(s>0.96) r+=0.10; return r; }
  if(m==2||m==22){ float bl=vn(vec2(q.x*55.0,q.y*7.0)); float bl2=vn(vec2(q.x*7.0,q.y*55.0)); return c*(0.72+0.55*(bl*0.5+bl2*0.5)); }
  if(m==3){ float s=vn(q*22.0); float pb=step(0.93,vn(q*9.0)); return c*(0.7+0.5*s)+0.08*pb; }
  if(m==4||m==20){
    float seam = step(fract(q.x/0.8),0.012)+step(fract(q.y/0.8),0.012);
    float tie = step(length(fract(q/0.4)-0.5),0.02);
    return c*(0.88+0.2*vn(q*18.0))*(0.94+0.1*vn(q*5.0))*(1.0-0.18*clamp(seam,0.0,1.0))*(1.0-0.2*tie);
  }
  if(m==6){
    float across = q.y, along = q.x; if(abs(n.y)>0.5){ across=q.y; along=q.x; }
    float pr = floor(across/0.1); float gap = step(fract(across/0.1),0.07);
    float tint = 0.82+0.3*h21(vec2(pr, floor(along/0.8)));
    float grain = 0.85+0.3*vn(vec2(along*7.0, across*90.0));
    return c*tint*grain*(1.0-0.35*gap);
  }
  if(m==7){ float rg=0.5+0.5*sin(q.x*75.0); float sc=vn(vec2(q.x*2.0,q.y*70.0)); return c*(0.80+0.28*rg)*(0.9+0.2*sc); }
  if(m==8){ float st=smoothstep(0.0,0.12,fract((q.x+q.y)*2.5)); vec3 r=c*(0.88+0.22*st); return mix(r, vec3(0.75,0.88,1.0)*lum*1.4, 0.18*(1.0-st)); }
  if(m==9){
    float rowH=0.1; float row=floor(q.y/rowH); float bx=(q.x+mod(row,2.0)*0.1)/0.2; vec2 cell=vec2(floor(bx),row);
    float edge=smoothstep(0.0,0.25,fract(q.y/rowH)); return c*(0.74+0.4*h21(cell))*(0.6+0.4*edge);
  }
  if(m==10||m==21){
    if(m==21){ vec2 g=fract(q/0.2); float gr=step(g.x,0.05)+step(g.y,0.05); return mix(c*(0.95+0.08*h21(floor(q/0.2))), vec3(0.85,0.85,0.82)*lum*1.1, clamp(gr,0.0,1.0)); }
    return c*(0.94+0.1*vn(q*60.0));
  }
  if(m==11||m==13||m==16||m==19||m==23) return c*(0.95+0.09*vn(q*35.0));
  if(m==12) return c*(0.75+0.5*step(0.5,fract(q.x*22.0)));
  if(m==14||m==24){ float s=vn(q*38.0); float d=vn(q*6.0); return c*(0.62+0.7*s)*(0.9+0.2*d); }
  if(m==15){ return c*(0.65+0.7*vn(vec2(q.x*35.0,q.y*3.0))); }
  if(m==17){ vec2 g=fract(q/0.5); float gr=step(g.x,0.015)+step(g.y,0.015); return c*(0.92+0.14*vn(q*12.0))*(1.0-0.22*clamp(gr,0.0,1.0)); }
  return c*(0.95+0.1*vn(q*30.0));
}
uniform vec3 camPos; uniform vec3 sunDir; uniform vec3 fogColor; uniform float fogDist;
uniform sampler2D shadowMap; uniform mat4 lightVP; uniform float shadowOn;
uniform vec3 boomPos; uniform float boomI;
float unpackD(vec4 c){ return dot(c, vec4(1.0, 1.0/255.0, 1.0/65025.0, 1.0/16581375.0)); }
float hash3(vec3 p){ return fract(sin(dot(p, vec3(12.9898, 78.233, 37.719))) * 43758.5453); }
float shadowF(vec3 p, vec3 n){
  vec4 lp = lightVP * vec4(p + n*0.06, 1.0); vec3 pc = lp.xyz / lp.w * 0.5 + 0.5;
  if(pc.x<0.0||pc.x>1.0||pc.y<0.0||pc.y>1.0||pc.z>1.0) return 1.0;
  float cur = pc.z - 0.0012; vec2 ts = vec2(1.0/2048.0); float s = 0.0;
  for(int x=-1;x<=1;x++) for(int y=-1;y<=1;y++){ float d = unpackD(texture(shadowMap, pc.xy + vec2(x,y)*ts*1.4)); s += (cur <= d) ? 1.0 : 0.0; }
  return s/9.0;
}
void main(){
  vec3 n = normalize(cross(dFdx(wpos), dFdy(wpos)));
  if(dot(fnorm,fnorm) > 0.25) n = normalize(fnorm);
  float sun = max(dot(n, sunDir), 0.0);
  float sh = shadowOn > 0.5 ? shadowF(wpos, n) : 1.0;
  float hemi = 0.5 + 0.5*n.y;
  vec3 amb = mix(vec3(0.32,0.34,0.42), vec3(0.52,0.58,0.70), hemi);
  vec3 nl = normalize(cross(dFdx(vpos), dFdy(vpos)));
  int mid = int(fragColor.a*255.0/8.0);
  vec3 base = (mid >= 31) ? fragColor.rgb : matTex(mid, fragColor.rgb, vpos, nl);
  float g = 1.0;
  vec3 col = base * g * (amb + vec3(1.0,0.90,0.74) * sun * 0.55 * sh);
  vec3 v = normalize(camPos - wpos); vec3 hv = normalize(sunDir + v);
  col += vec3(1.0,0.95,0.85) * pow(max(dot(n,hv),0.0), 40.0) * 0.10 * sun * sh;
  vec3 bl = boomPos - wpos; float bd = length(bl) + 0.001;
  col += base * vec3(1.0,0.55,0.2) * boomI * max(dot(n, bl/bd), 0.0) / (1.0 + bd*bd*0.12);
  float d = length(camPos - wpos); float f = 1.0 - exp(-pow(d/fogDist, 1.5));
  col = mix(col, fogColor, clamp(f, 0.0, 1.0));
  finalColor = vec4(col, 1.0);
})GLSL";
        const char *vsMesh = R"GLSL(#version 330
in vec3 vertexPosition; in vec3 vertexNormal; in vec4 vertexColor; uniform mat4 mvp; uniform mat4 matModel; uniform float isBody;
out vec4 fragColor; out vec3 wpos; out vec3 vpos; out vec3 fnorm;
void main(){ fnorm = mat3(matModel)*vertexNormal; fragColor = vertexColor; wpos = (matModel*vec4(vertexPosition,1.0)).xyz; vpos = isBody > 0.5 ? vertexPosition*0.2 : wpos; gl_Position = mvp*vec4(vertexPosition,1.0); })GLSL";
        const char *vsBatch = R"GLSL(#version 330
in vec3 vertexPosition; in vec4 vertexColor; uniform mat4 mvp;
out vec4 fragColor; out vec3 wpos; out vec3 vpos; out vec3 fnorm;
void main(){ fnorm = vec3(0.0); fragColor = vertexColor; wpos = vertexPosition; vpos = vertexPosition; gl_Position = mvp*vec4(vertexPosition,1.0); })GLSL";
        const char *vsPost = R"GLSL(#version 330
in vec3 vertexPosition; in vec2 vertexTexCoord; uniform mat4 mvp; out vec2 uv;
void main(){ uv = vertexTexCoord; gl_Position = mvp*vec4(vertexPosition,1.0); })GLSL";
        const char *fsPost = R"GLSL(#version 330
in vec2 uv; out vec4 finalColor; uniform sampler2D texture0; uniform vec2 res; uniform float flash;
vec3 S(vec2 o){ return texture(texture0, uv + o/res).rgb; }
float L(vec3 c){ return dot(c, vec3(0.299,0.587,0.114)); }
void main(){
  vec3 c = S(vec2(0.0)); vec3 n = S(vec2(0,-1)), s = S(vec2(0,1)), e = S(vec2(1,0)), w = S(vec2(-1,0));
  float lc=L(c), ln=L(n), ls=L(s), le=L(e), lw=L(w);
  float mn = min(lc, min(min(ln,ls), min(le,lw))), mx = max(lc, max(max(ln,ls), max(le,lw)));
  float ct = mx - mn; if(ct > 0.06){ vec3 avg = (n+s+e+w+c)/5.0; c = mix(c, avg, clamp(ct*3.0, 0.0, 0.6)); }
  vec3 b = vec3(0.0);
  for(int i=0;i<12;i++){ float a = float(i)*0.5236; for(int k=1;k<=2;k++){ vec2 o = vec2(cos(a),sin(a))*float(k)*6.0; b += max(S(o)-0.92, 0.0); } }
  c += b/24.0*1.7;
  vec2 q = uv - 0.5;
  c += vec3(1.0,0.72,0.45) * flash * 0.45 * clamp(1.0 - dot(q,q)*1.6, 0.0, 1.0);
  float l = L(c); c = mix(vec3(l), c, 1.14); c = clamp(c, 0.0, 1.0); c = c*c*(3.0-2.0*c)*0.4 + c*0.6;
  c *= clamp(1.0 - dot(q,q)*0.95, 0.0, 1.0);
  finalColor = vec4(c, 1.0);
})GLSL";
        const char *vsDepth = R"GLSL(#version 330
in vec3 vertexPosition; uniform mat4 mvp;
void main(){ gl_Position = mvp*vec4(vertexPosition,1.0); })GLSL";
        const char *fsDepth = R"GLSL(#version 330
out vec4 finalColor;
vec4 packD(float d){ vec4 e = fract(d*vec4(1.0,255.0,65025.0,16581375.0)); e -= e.yzww*vec4(1.0/255.0,1.0/255.0,1.0/255.0,0.0); return e; }
void main(){ finalColor = packD(gl_FragCoord.z); })GLSL";
        const char *fsSky = R"GLSL(#version 330
in vec2 uv; out vec4 finalColor;
uniform vec3 camR; uniform vec3 camU; uniform vec3 camF; uniform vec2 tanHV; uniform vec2 res; uniform vec3 sunDir; uniform float time;
float h(vec2 p){ return fract(sin(dot(p, vec2(127.1,311.7)))*43758.5453); }
float nz(vec2 p){ vec2 i=floor(p), f=fract(p); f=f*f*(3.0-2.0*f);
  return mix(mix(h(i),h(i+vec2(1,0)),f.x), mix(h(i+vec2(0,1)),h(i+vec2(1,1)),f.x), f.y); }
float fbm(vec2 p){ float a=0.5, s=0.0; for(int i=0;i<5;i++){ s+=a*nz(p); p*=2.02; a*=0.5; } return s; }
void main(){
  vec2 q = gl_FragCoord.xy/res*2.0 - 1.0;
  vec3 r = normalize(camF + q.x*tanHV.x*camR + q.y*tanHV.y*camU);
  float y = r.y;
  vec3 top = vec3(0.16,0.36,0.78), hor = vec3(0.80,0.88,0.94);
  vec3 col = mix(hor, top, pow(clamp(y,0.0,1.0), 0.55));
  float sd = max(dot(r, sunDir), 0.0);
  col += vec3(1.0,0.85,0.6)*(pow(sd,700.0)*3.0 + pow(sd,18.0)*0.22);
  if(y > 0.0){
    vec2 p = r.xz/(y+0.15)*1.2 + vec2(time*0.01, 0.0);
    float c = smoothstep(0.5, 0.8, fbm(p*1.5));
    col = mix(col, vec3(1.0), c*0.85*clamp(y*3.0,0.0,1.0));
  } else col = hor*0.8;
  finalColor = vec4(col, 1.0);
})GLSL";
        gWorldSh = LoadShaderFromMemory(vsMesh, fsLight);
        gDebSh = LoadShaderFromMemory(vsBatch, fsLight);
        gPostSh = LoadShaderFromMemory(vsPost, fsPost);
        gDepthSh = LoadShaderFromMemory(vsDepth, fsDepth);
        gSkySh = LoadShaderFromMemory(vsPost, fsSky);
        unsigned int def = rlGetShaderIdDefault();
        gShaderOn = gWorldSh.id != def && gDebSh.id != def && gPostSh.id != def && gSkySh.id != def && gWorldSh.id > 0;
        if (gShaderOn) {
            gMat.shader = gWorldSh;
            gShMat = LoadMaterialDefault();
            if (gDepthSh.id != def && gDepthSh.id > 0) {
                gShMat.shader = gDepthSh;
                gShadow = LoadRenderTexture(SHADOW_RES, SHADOW_RES);
                SetTextureFilter(gShadow.texture, TEXTURE_FILTER_POINT);
                gShadowOn = gShadow.id > 0;
            }
        }
        printf("shaders: %s shadows: %s\n", gShaderOn ? "ON" : "OFF (fallback)", gShadowOn ? "ON" : "OFF"); fflush(stdout);
    }
    loadFont();
    InitAudioDevice();
    audioOK = IsAudioDeviceReady();
    if (audioOK) {
        sBoom = makeSound(1.4f, 3.0f, 0.06f, 50, 1.8f); sHit = makeSound(0.35f, 12, 0.3f, 0, 1.2f);
        sShot = makeSound(0.15f, 30, 0.5f, 0, 1.0f); sThrow = makeSound(0.12f, 40, 0.2f, 0, 0.6f); sBeep = makeSound(0.12f, 25, 1.0f, 1200, 0.5f);
    }
    startGen(ST_MENU);
    double tAll = 0; int menuFrames = 0; int dragging = -1;
    bool shotLoad = false;

    while (!WindowShouldClose()) {
        float dt = shots ? (1.0f / 30.0f) : std::min(GetFrameTime(), 0.05f);
        int SW = GetScreenWidth(), SH = GetScreenHeight(); float ui = SH / 720.0f;
        tAll += dt;
        if (audioOK) SetMasterVolume(S.vol);
        flashAmt *= expf(-5.0f * dt); boomI *= expf(-3.5f * dt);
        if (IsKeyPressed(KEY_F11)) ToggleFullscreen();

        // ---------------- обновление
        if (state == ST_LOADING) {
            { static int vmPre = 0; if (++vmPre == 4) vmPrebuild(); }
            loadStep(); loadT += dt;
            float tgt = genStage < GEN_STAGES ? 0.55f * genStage / GEN_STAGES : 0.55f + 0.45f * meshNext / (float)NCH;
            float minSpeed = (loadTarget == ST_MENU) ? 0.4f : 1.2f;
            dispProg = std::min(tgt, dispProg + dt * minSpeed);
            if (dispProg >= 0.999f && genStage >= GEN_STAGES && meshNext >= NCH) {
                if (loadTarget == ST_GAME) startGame(); else { state = ST_MENU; menuFrames = 0; EnableCursor(); }
            }
        } else if (state == ST_GAME) {
            gameT += dt; gameFrames++;
            if (IsKeyPressed(KEY_ESCAPE)) { state = ST_PAUSE; EnableCursor(); }
            else if (IsKeyPressed(KEY_N)) { startGen(ST_GAME); }
            else {
                Vector2 md = GetMouseDelta();
                if (skipMouse > 0) { skipMouse--; md = Vector2{0, 0}; }
                pl.yaw -= md.x * S.sens; pl.pitch = Clamp(pl.pitch - md.y * S.sens, -1.5f, 1.5f);
                if (video) videoScript(gameFrames);
                updatePlayer(dt);
                Vector3 eye = {pl.pos.x, pl.pos.y + 1.6f, pl.pos.z};
                camPos = eye;
                vmBob += dt * (3.0f + 5.0f * std::min(1.0f, hypotf(pl.vel.x, pl.vel.z) / 4.5f)); vmKick *= expf(-12.0f * dt);
                updateTools(dt, eye, fwdVec());
                updateProjectiles(dt);
                updateBodies(dt); updateDebs(dt);
                shakeAmt *= expf(-4.0f * dt);
            }
        } else if (state == ST_MENU) {
            menuFrames++;
            camPos = Vector3{22.4f, 8, 22.4f};
        }
        if (state == ST_MENU && IsKeyPressed(KEY_ENTER)) state = ST_MAPS;
        if (state == ST_SETTINGS && IsKeyPressed(KEY_ESCAPE)) { state = prevState; if (state == ST_GAME) DisableCursor(); }
        if (state == ST_PAUSE && IsKeyPressed(KEY_ESCAPE)) { state = ST_GAME; DisableCursor(); skipMouse = 2; }
        if (state != ST_LOADING) processDirty();
        

        // ---------------- отрисовка
        BeginDrawing();
        ClearBackground(Color{10, 10, 12, 255});
        if (state == ST_LOADING) {
            DrawRectangleGradientV(0, 0, SW, SH, Color{22, 22, 27, 255}, Color{8, 8, 10, 255});
            for (int i = 0; i < 26; i++) {
                float sz = (10 + (i * 37) % 38) * ui;
                float x = fmodf(SW * 0.45f + (i * 197) % (int)(SW * 0.6f) + tAll * (6 + i % 5), (float)SW);
                float y = fmodf(i * 131.0f + tAll * (14 + (i % 7) * 4), (float)SH);
                DrawRectangle((int)x, (int)y, (int)sz, (int)sz, Color{255, 196, 40, (u8)(10 + (i % 4) * 6)});
            }
            float lx = 80 * ui;
            T("VOXSMASH", lx, SH * 0.30f, 96 * ui, Color{240, 240, 240, 255});
            DrawRectangle((int)lx, (int)(SH * 0.30f + 108 * ui), (int)(150 * ui), (int)(6 * ui), ACC);
            T("ВОКСЕЛЬНАЯ ПЕСОЧНИЦА РАЗРУШЕНИЯ", lx, SH * 0.30f + 126 * ui, 24 * ui, Color{170, 170, 175, 255});
            float by = SH - 120 * ui, bw = SW - 2 * lx;
            T(STAGE_TXT[std::min(genStage, GEN_STAGES)], lx, by - 62 * ui, 24 * ui, Color{225, 225, 225, 255});
            T(TIPS[((int)(tAll / 3.5)) % 5], lx, by - 30 * ui, 18 * ui, Color{140, 140, 146, 255});
            DrawRectangle((int)lx, (int)by, (int)bw, (int)(6 * ui), Color{50, 50, 56, 255});
            DrawRectangle((int)lx, (int)by, (int)(bw * dispProg), (int)(6 * ui), ACC);
            char pc[32]; snprintf(pc, sizeof(pc), "%d%%", (int)(dispProg * 100));
            T(pc, lx + bw - TW(pc, 22 * ui), by + 14 * ui, 22 * ui, Color{200, 200, 200, 255});
            if (shots && !shotLoad && dispProg > 0.5f) { shotLoad = true; shot("01_loading.png"); }
        } else if (state == ST_MENU || state == ST_MAPS) {
            float a = (float)tAll * 0.07f;
            Camera3D cam = {};
            cam.position = Vector3{22.4f + cosf(a) * 36, 12.0f, 22.4f + sinf(a) * 36};
            cam.target = Vector3{22.4f, 3.5f, 22.4f}; cam.up = Vector3{0, 1, 0}; cam.fovy = 55; cam.projection = CAMERA_PERSPECTIVE;
            drawVM = false;
            renderPost(cam, (float)SW / SH, 140);
            DrawRectangleGradientH(0, 0, (int)(620 * ui), SH, Color{8, 8, 10, 240}, Color{8, 8, 10, 0});
            DrawRectangleGradientV(0, SH - (int)(120 * ui), SW, (int)(120 * ui), Color{0, 0, 0, 0}, Color{0, 0, 0, 150});
            float lx = 70 * ui;
            T("VOXSMASH", lx, 80 * ui, 84 * ui, Color{245, 245, 245, 255});
            DrawRectangle((int)lx, (int)(80 * ui + 96 * ui), (int)(130 * ui), (int)(6 * ui), ACC);
            T("ВОКСЕЛЬНАЯ ПЕСОЧНИЦА РАЗРУШЕНИЯ", lx, 80 * ui + 112 * ui, 20 * ui, Color{175, 175, 180, 255});
            T("v0.2   оригинальная игра", lx, SH - 44 * ui, 16 * ui, Color{150, 150, 155, 255});
            if (state == ST_MENU) {
                const char *items[3] = {"ИГРАТЬ", "НАСТРОЙКИ", "ВЫХОД"};
                int c = menuList(items, 3, lx, 330 * ui, 36 * ui, 62 * ui);
                if (c == 0) state = ST_MAPS;
                else if (c == 1) { prevState = ST_MENU; state = ST_SETTINGS; }
                else if (c == 2) { EndDrawing(); break; }
            } else {
                T("ВЫБОР КАРТЫ", lx, 270 * ui, 26 * ui, Color{200, 200, 205, 255});
                const char *items[6] = {MAPN[0], MAPN[1], MAPN[2], MAPN[3], MAPN[4], "НАЗАД"};
                for (int i = 0; i < 5; i++) T(MAPD[i], lx + 250 * ui, 320 * ui + i * 52 * ui + 10 * ui, 17 * ui, Color{150, 150, 158, 255});
                int c = menuList(items, 6, lx, 320 * ui, 30 * ui, 52 * ui);
                if (c >= 0 && c < 5) { curMap = c; startGen(ST_GAME); }
                else if (c == 5) state = ST_MENU;
                if (IsKeyPressed(KEY_ESCAPE)) state = ST_MENU;
            }
            if (shots && menuFrames == 60) shot("02_menu.png");
        }
        if (state == ST_GAME || state == ST_PAUSE || (state == ST_SETTINGS && prevState != ST_MENU)) {
            Vector3 eye = {pl.pos.x, pl.pos.y + 1.6f, pl.pos.z};
            float sh = shakeAmt * S.shake;
            Vector3 off = {rr(-1, 1) * sh * 0.08f, rr(-1, 1) * sh * 0.08f, rr(-1, 1) * sh * 0.08f};
            Camera3D cam = {};
            cam.position = Vector3Add(eye, off); cam.target = Vector3Add(cam.position, fwdVec());
            cam.up = Vector3{0, 1, 0}; cam.fovy = S.fov; cam.projection = CAMERA_PERSPECTIVE;
            drawVM = true;
            renderPost(cam, (float)SW / SH, S.dist);
            // модель инструмента (2D запасной вариант)
            if (!gShaderOn) {
                float ox = SW * 0.80f, oy = SH * 1.02f + (tool == 1 ? cool * 40 * ui : 0);
                Color dark = {40, 42, 48, 255}, mid = {90, 94, 104, 255};
                if (tool == 0) {
                    float ang = 28.0f - (swing > 0 ? sinf(PI * swing / 0.4f) * 70.0f : 0.0f);
                    DrawRectanglePro(Rectangle{ox, oy, 18 * ui, 340 * ui}, Vector2{9 * ui, 340 * ui}, ang, Color{140, 98, 58, 255});
                    float tx = ox + sinf(ang * DEG2RAD) * 340 * ui, ty = oy - cosf(ang * DEG2RAD) * 340 * ui;
                    DrawRectanglePro(Rectangle{tx, ty, 120 * ui, 66 * ui}, Vector2{60 * ui, 33 * ui}, ang, mid);
                    DrawRectanglePro(Rectangle{tx, ty, 120 * ui, 14 * ui}, Vector2{60 * ui, 33 * ui}, ang, Color{150, 154, 164, 255});
                } else if (tool == 1) {
                    DrawRectanglePro(Rectangle{ox + 40 * ui, oy - 70 * ui, 470 * ui, 46 * ui}, Vector2{470 * ui, 23 * ui}, -6, dark);
                    DrawRectanglePro(Rectangle{ox + 40 * ui, oy - 70 * ui, 150 * ui, 80 * ui}, Vector2{150 * ui, 0}, -6, Color{70, 52, 36, 255});
                    DrawRectanglePro(Rectangle{ox - 120 * ui, oy - 60 * ui, 36 * ui, 110 * ui}, Vector2{0, 0}, 8, mid);
                    if (cool > 0.05f) DrawCircle((int)(ox - 440 * ui), (int)(oy - 130 * ui), 34 * ui, Color{255, 220, 120, 230});
                } else if (tool == 2) {
                    DrawCircle((int)ox, (int)(oy - 120 * ui), 70 * ui, Color{58, 78, 56, 255});
                    DrawCircle((int)(ox - 20 * ui), (int)(oy - 140 * ui), 24 * ui, Color{90, 112, 86, 255});
                    DrawRectangle((int)(ox - 14 * ui), (int)(oy - 210 * ui), 28 * ui, 30 * ui, mid);
                } else if (tool == 3) {
                    DrawRectanglePro(Rectangle{ox + 60 * ui, oy - 60 * ui, 560 * ui, 78 * ui}, Vector2{560 * ui, 39 * ui}, -5, Color{70, 84, 66, 255});
                    DrawRectanglePro(Rectangle{ox - 500 * ui, oy - 150 * ui, 40 * ui, 100 * ui}, Vector2{0, 0}, -5, dark);
                    DrawRectangle((int)(ox - 90 * ui), (int)(oy - 40 * ui), (int)(30 * ui), (int)(90 * ui), mid);
                } else if (tool == 4) {
                    DrawRectanglePro(Rectangle{ox, oy - 100 * ui, 200 * ui, 110 * ui}, Vector2{100 * ui, 55 * ui}, -8, Color{205, 200, 182, 255});
                    DrawRectanglePro(Rectangle{ox, oy - 100 * ui, 170 * ui, 20 * ui}, Vector2{85 * ui, 8 * ui}, -8, dark);
                    DrawCircle((int)(ox + 70 * ui), (int)(oy - 125 * ui), 8 * ui, fmodf((float)GetTime(), 0.8f) < 0.2f ? RED : Color{90, 20, 20, 255});
                } else if (tool == 5) {
                    DrawRectanglePro(Rectangle{ox + 40 * ui, oy - 80 * ui, 460 * ui, 34 * ui}, Vector2{460 * ui, 17 * ui}, -6, dark);
                    DrawRectanglePro(Rectangle{ox + 40 * ui, oy - 50 * ui, 460 * ui, 34 * ui}, Vector2{460 * ui, 17 * ui}, -6, Color{55, 58, 66, 255});
                    DrawRectanglePro(Rectangle{ox + 40 * ui, oy - 60 * ui, 170 * ui, 90 * ui}, Vector2{170 * ui, 0}, -6, Color{96, 64, 38, 255});
                    if (cool > 0.7f) DrawCircle((int)(ox - 430 * ui), (int)(oy - 140 * ui), 44 * ui, Color{255, 210, 110, 230});
                } else if (tool == 6) {
                    DrawRectanglePro(Rectangle{ox, oy - 90 * ui, 300 * ui, 80 * ui}, Vector2{300 * ui, 40 * ui}, -4, Color{200, 90, 30, 255});
                    DrawRectanglePro(Rectangle{ox - 290 * ui, oy - 106 * ui, 80 * ui, 36 * ui}, Vector2{80 * ui, 18 * ui}, -4, dark);
                    DrawRectangle((int)(ox - 80 * ui), (int)(oy - 40 * ui), (int)(40 * ui), (int)(110 * ui), mid);
                    if (IsMouseButtonDown(MOUSE_BUTTON_LEFT)) DrawCircle((int)(ox - 380 * ui), (int)(oy - 112 * ui), 28 * ui, Color{255, 190, 80, 240});
                } else {
                    DrawCircle((int)ox, (int)(oy - 90 * ui), 110 * ui, Color{70, 72, 82, 255});
                    DrawCircle((int)(ox - 34 * ui), (int)(oy - 124 * ui), 36 * ui, Color{120, 124, 136, 255});
                    DrawRectangle((int)(ox - 6 * ui), (int)(oy - 290 * ui), (int)(12 * ui), (int)(100 * ui), mid);
                }
            }
            // прицел и HUD
            float cx = SW * 0.5f, cyy = SH * 0.5f;
            DrawCircle((int)cx, (int)cyy, 2.5f * ui, Color{255, 255, 255, 230});
            DrawCircleLines((int)cx, (int)cyy, 8 * ui, Color{255, 255, 255, 110});
            int pct = (int)std::min(100.0f, 100.0f * destroyed / (float)totalBuild);
            char buf[96]; snprintf(buf, sizeof(buf), "РАЗРУШЕНО  %d%%", pct);
            DrawRectangle((int)(24 * ui), (int)(24 * ui), (int)(260 * ui), (int)(8 * ui), Color{0, 0, 0, 140});
            DrawRectangle((int)(24 * ui), (int)(24 * ui), (int)(260 * ui * pct / 100.0f), (int)(8 * ui), ACC);
            T(buf, 24 * ui, 38 * ui, 26 * ui, Color{255, 255, 255, 240});
            snprintf(buf, sizeof(buf), "%d FPS", GetFPS());
            if (!video) T(buf, SW - 110 * ui, 20 * ui, 18 * ui, Color{200, 200, 200, 190});
            for (int i = 0; i < 8; i++) {
                float sw2 = 78 * ui, x = SW * 0.5f - 4.0f * sw2 + i * sw2, y = SH - 74 * ui;
                DrawRectangle((int)x + 3, (int)y, (int)sw2 - 6, (int)(56 * ui), Color{0, 0, 0, (u8)(i == tool ? 190 : 110)});
                if (i == tool) DrawRectangleLinesEx(Rectangle{x + 3, y, sw2 - 6, 56 * ui}, 2 * ui, ACC);
                snprintf(buf, sizeof(buf), "%d", i + 1); T(buf, x + 9, y + 4, 16 * ui, Color{190, 190, 190, 255});
                float nw = TW(TOOLN[i], 13 * ui); T(TOOLN[i], x + sw2 * 0.5f - nw * 0.5f, y + 28 * ui, 13 * ui, i == tool ? ACC : Color{225, 225, 225, 255});
            }
            float hw = TW(TOOLH[tool], 18 * ui); T(TOOLH[tool], SW * 0.5f - hw * 0.5f, SH - 106 * ui, 18 * ui, Color{235, 235, 235, 220});
            if (gameT < 9.0f && state == ST_GAME) {
                const char *hl = "WASD — ходить    Shift — бег    Пробел — прыжок    1-8 / колесо — оружие    N — новый город    Esc — пауза";
                float w2 = TW(hl, 16 * ui); T(hl, SW * 0.5f - w2 * 0.5f, 28 * ui + 40 * ui, 16 * ui, Color{255, 255, 255, (u8)(gameT > 7 ? 255 * (9 - gameT) / 2 : 230)});
            }
            if (state == ST_PAUSE) {
                DrawRectangle(0, 0, SW, SH, Color{0, 0, 0, 150});
                DrawRectangleGradientH(0, 0, (int)(560 * ui), SH, Color{8, 8, 10, 235}, Color{8, 8, 10, 0});
                T("ПАУЗА", 70 * ui, 120 * ui, 70 * ui, Color{245, 245, 245, 255});
                DrawRectangle((int)(70 * ui), (int)(205 * ui), (int)(110 * ui), (int)(6 * ui), ACC);
                const char *items[3] = {"ПРОДОЛЖИТЬ", "НАСТРОЙКИ", "В ГЛАВНОЕ МЕНЮ"};
                int c = menuList(items, 3, 70 * ui, 270 * ui, 34 * ui, 58 * ui);
                if (c == 0) { state = ST_GAME; DisableCursor(); skipMouse = 2; }
                else if (c == 1) { prevState = ST_PAUSE; state = ST_SETTINGS; }
                else if (c == 2) { state = ST_MENU; menuFrames = 0; }
            }
        }
        if (state == ST_SETTINGS) {
            DrawRectangle(0, 0, SW, SH, Color{0, 0, 0, 170});
            float lx = 90 * ui;
            T("НАСТРОЙКИ", lx, 70 * ui, 60 * ui, Color{245, 245, 245, 255});
            DrawRectangle((int)lx, (int)(142 * ui), (int)(100 * ui), (int)(6 * ui), ACC);
            struct Row { const char *name; float *v; float lo, hi; const char *fmt; float mul; };
            Row rows[6] = {{"Чувствительность мыши", &S.sens, 0.0008f, 0.0080f, "%.1f", 1000.0f}, {"Поле зрения", &S.fov, 55, 105, "%.0f", 1}, {"Тряска камеры", &S.shake, 0, 1.5f, "%.0f%%", 100},
                           {"Дальность прорисовки", &S.dist, 25, 100, "%.0f м", 1}, {"Громкость", &S.vol, 0, 1, "%.0f%%", 100}, {"Тени (0 — выкл, 1 — вкл)", &S.shadows, 0, 1, "%.0f", 1}};
            Vector2 m = GetMousePosition();
            for (int i = 0; i < 6; i++) {
                float y = 200 * ui + i * 64 * ui, tx = lx + 420 * ui, tw = 380 * ui;
                T(rows[i].name, lx, y, 26 * ui, Color{225, 225, 225, 255});
                DrawRectangle((int)tx, (int)(y + 14 * ui), (int)tw, (int)(6 * ui), Color{70, 70, 78, 255});
                float k = (*rows[i].v - rows[i].lo) / (rows[i].hi - rows[i].lo);
                DrawRectangle((int)tx, (int)(y + 14 * ui), (int)(tw * k), (int)(6 * ui), ACC);
                DrawCircle((int)(tx + tw * k), (int)(y + 17 * ui), 11 * ui, ACC);
                if (IsMouseButtonPressed(MOUSE_BUTTON_LEFT) && m.x > tx - 12 && m.x < tx + tw + 12 && fabsf(m.y - (y + 17 * ui)) < 18 * ui) dragging = i;
                if (dragging == i) { float kk = Clamp((m.x - tx) / tw, 0.0f, 1.0f); *rows[i].v = rows[i].lo + kk * (rows[i].hi - rows[i].lo); }
                char vb[32]; snprintf(vb, sizeof(vb), rows[i].fmt, *rows[i].v * rows[i].mul);
                T(vb, tx + tw + 30 * ui, y, 24 * ui, Color{255, 255, 255, 255});
            }
            if (!IsMouseButtonDown(MOUSE_BUTTON_LEFT)) dragging = -1;
            const char *back[1] = {"НАЗАД"};
            if (menuList(back, 1, lx, 200 * ui + 6 * 64 * ui + 10 * ui, 34 * ui, 60 * ui) == 0) { state = prevState; if (state == ST_GAME) DisableCursor(); }
        }

        // ---------------- сценарий скриншотов
        if (shots && state == ST_MENU && menuFrames == 62) startGame();
        if (video && state == ST_GAME && gameFrames >= (videoMap == 2 ? 560 : 650)) { EndDrawing(); break; }
        if (shots && !video && state == ST_GAME) {
            bool nextMap = false;
            if (curMap == 0) {
                if (gameFrames == 20) shot("03_game.png");
                if (gameFrames == 21) { explode(Vector3{15.0f, 3.0f, 7.6f}, 22, 11, 900, true, 1.4f); }
                if (gameFrames == 40) shot("04_after_rocket.png");
                if (gameFrames == 41) { explode(Vector3{15.0f, 6.5f, 4.0f}, 26, 12, 900, true, 1.6f); explode(Vector3{15.0f, 6.5f, 11.0f}, 26, 12, 900, true, 1.6f); }
                if (gameFrames == 70) shot("05_collapse1.png");
                if (gameFrames == 130) shot("06_collapse2.png");
                if (gameFrames == 240) {
                    shot("07_settled.png");
                    printf("map0 destroyed=%ld total=%ld debs=%zu bodies=%zu fps=%d\n", destroyed, totalBuild, debs.size(), bodies.size(), GetFPS()); fflush(stdout);
                    nextMap = true;
                }
            } else {
                char nm[32];
                if (gameFrames == 15) { snprintf(nm, sizeof(nm), "m%d_a.png", curMap); shot(nm); }
                if (gameFrames == 16) {
                    Vector3 e = {pl.pos.x, pl.pos.y + 1.6f, pl.pos.z}, f = fwdVec();
                    Hit h = raycast(e, f, 60);
                    Vector3 c = h.ok ? h.pos : Vector3Add(e, Vector3Scale(f, 10));
                    explode(c, 26, 12, 900, true, 1.6f); explode(Vector3Add(c, Vector3{0, 2.5f, 0}), 22, 11, 700, true, 1.4f);
                }
                if (gameFrames == 45) { snprintf(nm, sizeof(nm), "m%d_b.png", curMap); shot(nm); }
                if (gameFrames == 120) {
                    snprintf(nm, sizeof(nm), "m%d_c.png", curMap); shot(nm);
                    printf("map%d destroyed=%ld total=%ld bodies=%zu fps=%d\n", curMap, destroyed, totalBuild, bodies.size(), GetFPS()); fflush(stdout);
                    if (curMap != 4) nextMap = true;
                }
                if (curMap == 4 && gameFrames > 120) {
                    int k = (gameFrames - 121) / 4, ph = (gameFrames - 121) % 4;
                    if (k < 8) { if (ph == 0) tool = k; if (ph == 3) { snprintf(nm, sizeof(nm), "t%d.png", k); shot(nm); } }
                    else nextMap = true;
                }
            }
            if (nextMap) {
                if (curMap < 4) { curMap++; startGen(ST_GAME); }
                else { EndDrawing(); break; }
            }
        }
        if (video) {
            char vp[64]; snprintf(vp, sizeof(vp), "frames%d/f%05d.jpg", videoMap, vf++);
            rlDrawRenderBatchActive(); Image vim = LoadImageFromScreen(); ExportImage(vim, vp); UnloadImage(vim);
        }
        EndDrawing();
    }
    CloseWindow();
    return 0;
}
