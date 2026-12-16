// Воксельный снос — разрушаемый воксельный мир (оригинальная игра).
#include "raylib.h"
#include "raymath.h"
#include "rlgl.h"
#include <vector>
#include <cstdint>
#include <cmath>
#include <cstring>
#include <cstdio>
#include <cstdlib>
#include <algorithm>
#include <string>

typedef uint8_t u8;

// ------------------------------------------------------------------ мир
static const int NX = 224, NY = 80, NZ = 224;
static const float VS = 0.2f;              // размер вокселя, м
static const int CS = 16;                  // размер чанка
static const int CHX = NX / CS, CHY = NY / CS, CHZ = NZ / CS;
static const int NCH = CHX * CHY * CHZ;
static const int GY = 3;                   // верхний слой земли

enum Mat : u8 { M_AIR = 0, M_ASPH, M_GRASS, M_DIRT, M_CONC, M_BRICK, M_WOOD, M_METAL, M_GLASS, M_ROOF, M_WHITE,
                M_CARRED, M_BLACK, M_YELLOW, M_LEAF, M_TRUNK, M_BLUE, M_SIDEW, M_LINE, M_ORANGE, M_DCONC, M_TILE,
                M_GRASS2, M_GREEN, M_COUNT };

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
    s(M_GRASS2, 96, 156, 70, 1.15f); s(M_GREEN, 60, 140, 90, 1.0f);
}

// ------------------------------------------------------------------ построение мешей
template <class G>
static Mesh buildMesh(int x0, int y0, int z0, int x1, int y1, int z1, G g) {
    std::vector<float> V; std::vector<unsigned char> C; std::vector<unsigned short> I;
    V.reserve(4096); C.reserve(4096); I.reserve(4096);
    static const int cu[4][2] = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
    for (int y = y0; y < y1; y++)
        for (int z = z0; z < z1; z++)
            for (int x = x0; x < x1; x++) {
                u8 m = g(x, y, z);
                if (!m) continue;
                float nz = 0.93f + 0.14f * hash01(x, y, z);
                float pat = matPattern(m, x, y, z);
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
                        V.push_back((float)(p[0] - x0)); V.push_back((float)(p[1] - y0)); V.push_back((float)(p[2] - z0));
                        int s1 = cu[k][0] ? 1 : -1, s2 = cu[k][1] ? 1 : -1;
                        int q1[3] = {n[0], n[1], n[2]}; q1[t1] += s1;
                        int q2[3] = {n[0], n[1], n[2]}; q2[t2] += s2;
                        int q3[3] = {n[0], n[1], n[2]}; q3[t1] += s1; q3[t2] += s2;
                        int a1 = g(q1[0], q1[1], q1[2]) ? 1 : 0, a2 = g(q2[0], q2[1], q2[2]) ? 1 : 0, a3 = g(q3[0], q3[1], q3[2]) ? 1 : 0;
                        ao[k] = (a1 && a2) ? 0 : 3 - (a1 + a2 + a3);
                        float f = shade * (0.50f + 0.17f * ao[k]) * nz * pat;
                        Color c = PAL[m];
                        C.push_back((u8)std::min(255.0f, c.r * f)); C.push_back((u8)std::min(255.0f, c.g * f));
                        C.push_back((u8)std::min(255.0f, c.b * f)); C.push_back(255);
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
static Shader gWorldSh, gDebSh, gPostSh;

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
    int ox, oz, dx, dy, dz; float py; float vy; std::vector<u8> data; std::vector<int> cells; Mesh mesh; bool alive;
};
static std::vector<FallBody> bodies;

struct Bomb { Vector3 p, v; float t; bool c4, stuck; };
static std::vector<Bomb> bombs;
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
            if (!anchored && comp.size() < 20000) comp.push_back(id);
            else if (comp.size() >= 20000) anchored = true;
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

static void floatingComponent(std::vector<int> &comp) {
    int n = (int)comp.size();
    int x0 = NX, y0 = NY, z0 = NZ, x1 = -1, y1 = -1, z1 = -1;
    for (int id : comp) {
        int x = id % NX, z = (id / NX) % NZ, y = id / (NX * NZ);
        x0 = std::min(x0, x); x1 = std::max(x1, x); y0 = std::min(y0, y); y1 = std::max(y1, y); z0 = std::min(z0, z); z1 = std::max(z1, z);
    }
    if (n <= 12 || n > 7000) {
        for (int id : comp) {
            int x = id % NX, z = (id / NX) % NZ, y = id / (NX * NZ);
            u8 m = W[id]; W[id] = 0; destroyed++;
            markDirty(x, y, z);
            if (n <= 12 || rf() < 0.06f) spawnVoxelDeb(x, y, z, m, Vector3{rr(-1, 1), rr(0, 1.5f), rr(-1, 1)});
        }
        return;
    }
    FallBody b; b.ox = x0; b.oz = z0; b.dx = x1 - x0 + 1; b.dy = y1 - y0 + 1; b.dz = z1 - z0 + 1;
    b.py = (float)y0; b.vy = 0; b.alive = true;
    b.data.assign((size_t)b.dx * b.dy * b.dz, 0);
    for (int id : comp) {
        int x = id % NX, z = (id / NX) % NZ, y = id / (NX * NZ);
        b.data[((y - y0) * b.dz + (z - z0)) * b.dx + (x - x0)] = W[id];
        b.cells.push_back(x - x0); b.cells.push_back(y - y0); b.cells.push_back(z - z0);
        W[id] = 0; markDirty(x, y, z);
    }
    {
        const FallBody *pb = &b;
        b.mesh = buildMesh(0, 0, 0, b.dx, b.dy, b.dz, [pb](int x, int y, int z) -> u8 {
            if (x < 0 || y < 0 || z < 0 || x >= pb->dx || y >= pb->dy || z >= pb->dz) return 0;
            return pb->data[(y * pb->dz + z) * pb->dx + x];
        });
        if (b.mesh.vertexCount > 0) UploadMesh(&b.mesh, false);
    }
    bodies.push_back(b);
}

static void explode(Vector3 c, float R, float power, int maxDeb, bool fx, float shake) {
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
    if (fx) play(sBoom, std::min(1.0f, 1.2f / (1 + dist * 0.05f)), rr(0.85f, 1.1f));
    else play(sHit, std::min(1.0f, 1.0f / (1 + dist * 0.1f)), rr(0.8f, 1.2f));
}

static void shatterBody(FallBody &b) {
    for (size_t i = 0; i + 2 < b.cells.size(); i += 3) {
        if (rf() > 0.25f) continue;
        int x = b.cells[i], y = b.cells[i + 1], z = b.cells[i + 2];
        u8 m = b.data[(y * b.dz + z) * b.dx + x];
        spawnVoxelDeb(b.ox + x, (int)b.py + y, b.oz + z, m, Vector3{rr(-3, 3), rr(0.5f, 4), rr(-3, 3)});
    }
    destroyed += (long)(b.cells.size() / 3);
    Vector3 c = {(b.ox + b.dx * 0.5f) * VS, (b.py + 1) * VS, (b.oz + b.dz * 0.5f) * VS};
    smokePuff(c, 30, 2.5f, false);
    float dist = Vector3Distance(c, camPos);
    shakeAmt = std::max(shakeAmt, 0.5f / (1 + dist * 0.2f));
    play(sBoom, std::min(1.0f, 1.0f / (1 + dist * 0.06f)), 0.6f);
}

static bool bodyHits(const FallBody &b, int yoff) {
    for (size_t i = 0; i + 2 < b.cells.size(); i += 3)
        if (solidV(b.ox + b.cells[i], yoff + b.cells[i + 1], b.oz + b.cells[i + 2])) return true;
    return false;
}

static void updateBodies(float dt) {
    for (auto &b : bodies) {
        if (!b.alive) continue;
        b.vy += 9.8f * dt;
        float target = b.py - b.vy * dt / VS;
        int cur = (int)floorf(b.py), tgt = (int)floorf(target);
        bool hit = false;
        for (int l = cur - 1; l >= tgt; l--) {
            if (bodyHits(b, l)) { hit = true; break; }
            cur = l;
        }
        if (hit) {
            b.py = (float)cur;
            if (b.vy > 3.5f) shatterBody(b);
            else {
                for (size_t i = 0; i + 2 < b.cells.size(); i += 3) {
                    int x = b.cells[i], y = b.cells[i + 1], z = b.cells[i + 2];
                    u8 m = b.data[(y * b.dz + z) * b.dx + x];
                    if (inb(b.ox + x, cur + y, b.oz + z)) { W[IDX(b.ox + x, cur + y, b.oz + z)] = m; markDirty(b.ox + x, cur + y, b.oz + z); }
                }
            }
            b.alive = false;
        } else b.py = target;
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
        } else if ((swH && !roadV) || (swV && !roadH) || (swH && swV)) W[IDX(x, GY, z)] = M_SIDEW;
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
}

// ---- мелкие объекты
static void tree(int cx, int cz, int h) {
    int y0 = GY + 1;
    fillBox(cx, y0, cz, cx + 2, y0 + h, cz + 2, M_TRUNK);
    int ty = y0 + h; float R = 5.0f + rf() * 2.0f; int ri = (int)R + 1;
    for (int dy = -ri; dy <= ri; dy++) for (int dz = -ri; dz <= ri; dz++) for (int dx = -ri; dx <= ri; dx++) {
        if (dx * dx + dy * dy * 1.3f + dz * dz >= R * R) continue;
        int x = cx + 1 + dx, y = ty + dy, z = cz + 1 + dz;
        if (inb(x, y, z) && !W[IDX(x, y, z)]) W[IDX(x, y, z)] = M_LEAF;
    }
}
static void carV(int x, int z, bool alongX, u8 col) {
    int y0 = GY + 1;
    auto B = [&](int u0, int ya, int v0, int u1, int yb2, int v1, u8 m) {
        if (alongX) fillBox(x + u0, ya, z + v0, x + u1, yb2, z + v1, m);
        else fillBox(x + v0, ya, z + u0, x + v1, yb2, z + u1, m);
    };
    B(0, y0 + 2, 0, 24, y0 + 7, 11, col);
    B(7, y0 + 7, 1, 17, y0 + 11, 10, M_GLASS);
    B(7, y0 + 11, 1, 17, y0 + 12, 10, col);
    B(23, y0 + 3, 1, 24, y0 + 5, 3, M_YELLOW); B(23, y0 + 3, 8, 24, y0 + 5, 10, M_YELLOW);
    B(0, y0 + 3, 1, 1, y0 + 5, 3, M_ORANGE); B(0, y0 + 3, 8, 1, y0 + 5, 10, M_ORANGE);
    for (int u : {3, 16}) { B(u, y0, 0, u + 5, y0 + 4, 2, M_BLACK); B(u, y0, 9, u + 5, y0 + 4, 11, M_BLACK); }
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
static void genStep(int s) {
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
        fenceLine(10, 94, 40, 95); fenceLine(150, 66, 200, 67);
        totalBuild = 1;
        for (int y = GY + 1; y < NY; y++) for (int z = 0; z < NZ; z++) for (int x = 0; x < NX; x++) if (W[IDX(x, y, z)]) totalBuild++;
        break; }
    }
}

// ------------------------------------------------------------------ интерфейс
struct Settings { float sens = 0.0030f, fov = 75, shake = 1.0f, dist = 70, vol = 0.8f; } S;
enum State { ST_LOADING, ST_MENU, ST_SETTINGS, ST_GAME, ST_PAUSE };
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
static int tool = 0; static float cool = 0, swing = 0; static bool swingHit = false;
static const char *TOOLN[5] = {"КУВАЛДА", "ВИНТОВКА", "ГРАНАТА", "РАКЕТНИЦА", "C4"};
static const char *TOOLH[5] = {"ЛКМ — удар", "ЛКМ (держать) — огонь", "ЛКМ — бросить", "ЛКМ — выстрел", "ЛКМ — поставить    ПКМ — взорвать"};
static float gameT = 0; static int skipMouse = 0;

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
    pl.pos = Vector3{22.2f, 0.9f, 7.6f}; pl.vel = Vector3{0, 0, 0}; pl.yaw = -PI / 2; pl.pitch = 0.05f; pl.ground = false;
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
    bool lmb = IsMouseButtonDown(MOUSE_BUTTON_LEFT), lmbP = IsMouseButtonPressed(MOUSE_BUTTON_LEFT);
    for (int i = 0; i < 5; i++) if (IsKeyPressed(KEY_ONE + i)) tool = i;
    float wh = GetMouseWheelMove();
    if (wh > 0) tool = (tool + 4) % 5; else if (wh < 0) tool = (tool + 1) % 5;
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
            play(sShot, 0.5f, rr(0.9f, 1.1f));
            pl.pitch += 0.004f; shakeAmt = std::max(shakeAmt, 0.02f);
        }
        break;
    case 2:
        if (lmbP && cool <= 0) {
            cool = 0.6f; play(sThrow, 0.6f, 1.0f);
            bombs.push_back(Bomb{Vector3Add(eye, Vector3Scale(fwd, 0.4f)), Vector3Add(Vector3Scale(fwd, 14.0f), Vector3{pl.vel.x, 2.0f, pl.vel.z}), 2.2f, false, false});
        }
        break;
    case 3:
        if (lmbP && cool <= 0) {
            cool = 1.0f; play(sShot, 0.9f, 0.5f);
            rockets.push_back(Rocket{Vector3Add(eye, Vector3Scale(fwd, 0.6f)), Vector3Scale(fwd, 45.0f), 5.0f});
            shakeAmt = std::max(shakeAmt, 0.1f);
        }
        break;
    case 4:
        if (lmbP && cool <= 0) {
            cool = 0.3f;
            Hit h = raycast(eye, fwd, 6.0f);
            if (h.ok) { bombs.push_back(Bomb{Vector3Add(h.pos, Vector3Scale(h.n, 0.06f)), Vector3{0, 0, 0}, 9999.0f, true, true}); play(sBeep, 0.5f, 1.0f); }
        }
        if (IsMouseButtonPressed(MOUSE_BUTTON_RIGHT)) detonateC4();
        break;
    }
}

static void updateProjectiles(float dt) {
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
        Matrix m = MatrixMultiply(MatrixScale(VS, VS, VS), MatrixTranslate(b.ox * VS, b.py * VS, b.oz * VS));
        DrawMesh(b.mesh, gMat, m);
    }
}

static void renderScene(const Camera3D &cam, float aspect, float maxDist);
static RenderTexture2D gRT; static int rtW = 0, rtH = 0;
static void setU3(Shader &sh, const char *n, Vector3 v) { SetShaderValue(sh, GetShaderLocation(sh, n), &v, SHADER_UNIFORM_VEC3); }
static void setU1(Shader &sh, const char *n, float v) { SetShaderValue(sh, GetShaderLocation(sh, n), &v, SHADER_UNIFORM_FLOAT); }
static void renderPost(const Camera3D &cam, float aspect, float maxDist) {
    if (!gShaderOn) { renderScene(cam, aspect, maxDist); return; }
    int w = GetScreenWidth(), h = GetScreenHeight();
    if (w != rtW || h != rtH) { if (rtW) UnloadRenderTexture(gRT); gRT = LoadRenderTexture(w, h); rtW = w; rtH = h; SetTextureFilter(gRT.texture, TEXTURE_FILTER_BILINEAR); }
    Vector3 sun = Vector3Normalize(Vector3{0.45f, 0.8f, 0.35f}), fog = {0.80f, 0.88f, 0.94f};
    Shader *shs[2] = {&gWorldSh, &gDebSh};
    for (Shader *sh : shs) {
        setU3(*sh, "camPos", cam.position); setU3(*sh, "sunDir", sun); setU3(*sh, "fogColor", fog);
        setU1(*sh, "fogDist", 95.0f);
    }
    BeginTextureMode(gRT);
    ClearBackground(BLACK);
    renderScene(cam, aspect, maxDist);
    EndTextureMode();
    float res[2] = {(float)w, (float)h};
    SetShaderValue(gPostSh, GetShaderLocation(gPostSh, "res"), res, SHADER_UNIFORM_VEC2);
    BeginShaderMode(gPostSh);
    DrawTextureRec(gRT.texture, Rectangle{0, 0, (float)w, -(float)h}, Vector2{0, 0}, WHITE);
    EndShaderMode();
}
static void renderScene(const Camera3D &cam, float aspect, float maxDist) {
    DrawRectangleGradientV(0, 0, GetScreenWidth(), GetScreenHeight(), Color{96, 150, 215, 255}, Color{205, 225, 240, 255});
    BeginMode3D(cam);
    DrawPlane(Vector3{22.4f, -0.02f, 22.4f}, Vector2{800, 800}, Color{58, 78, 52, 255});
    drawWorld(cam, aspect, maxDist);
    if (gShaderOn) BeginShaderMode(gDebSh);
    for (auto &d : debs) if (d.type == 0) DrawCube(d.p, d.s, d.s, d.s, d.c);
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
static const char *STAGE_TXT[GEN_STAGES + 1] = {"Заливаем асфальт и траву", "Строим офисный центр", "Ставим жилые дома", "Кладём кирпич",
                                                "Достраиваем кварталы", "Завозим склад и ящики", "Возводим второй офис", "Парковка, деревья, фонари", "Собираем геометрию"};
static const char *TIPS[] = {"Кувалда пробивает стены вблизи, ракета выносит целые этажи.",
                             "Если убрать опору, дом начнёт падать — целься в основание.",
                             "С4 можно расставить по всему зданию и взорвать одновременно.",
                             "Стекло ломается легче всего, металл — тяжелее всего.",
                             "Нажми N, чтобы построить город заново."};

static void startGen(State target) {
    for (int i = 0; i < NCH; i++) { if (hasMesh[i]) { UnloadMesh(chunkMesh[i]); hasMesh[i] = false; } inQ[i] = 0; }
    for (auto &b : bodies) if (b.mesh.vertexCount > 0) UnloadMesh(b.mesh);
    bodies.clear(); debs.clear(); bombs.clear(); rockets.clear(); tracers.clear(); dirtyQ.clear();
    destroyed = 0; shakeAmt = 0; genStage = 0; meshNext = 0; dispProg = 0; loadT = 0;
    state = ST_LOADING; loadTarget = target;
}

static void loadStep() {
    if (genStage < GEN_STAGES) { genStep(genStage); genStage++; }
    else if (meshNext < NCH) { int n = 0; while (meshNext < NCH && n < 48) { rebuildChunk(meshNext++); n++; } }
}

static void startGame() {
    spawnPlayer(); tool = 0; cool = 0; swing = 0; gameT = 0;
    bombs.clear(); rockets.clear(); tracers.clear();
    state = ST_GAME; DisableCursor(); skipMouse = 2;
}

int main(int argc, char **argv) {
    bool shots = (argc > 1 && strcmp(argv[1], "--shots") == 0);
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
        const char *fsLight =
            "#version 330\nin vec4 fragColor; in vec3 wpos; out vec4 finalColor;\n"
            "uniform vec3 camPos; uniform vec3 sunDir; uniform vec3 fogColor; uniform float fogDist;\n"
            "void main(){\n"
            " vec3 n=normalize(cross(dFdx(wpos),dFdy(wpos)));\n"
            " float sun=max(dot(n,sunDir),0.0); float hemi=0.5+0.5*n.y;\n"
            " vec3 amb=mix(vec3(0.40,0.42,0.50),vec3(0.62,0.68,0.80),hemi);\n"
            " vec3 col=fragColor.rgb*(amb+vec3(1.0,0.90,0.74)*sun*0.78);\n"
            " vec3 v=normalize(camPos-wpos); vec3 h=normalize(sunDir+v);\n"
            " col+=vec3(1.0,0.95,0.85)*pow(max(dot(n,h),0.0),40.0)*0.10*sun;\n"
            " float d=length(camPos-wpos); float f=1.0-exp(-pow(d/fogDist,1.5));\n"
            " col=mix(col,fogColor,clamp(f,0.0,1.0));\n"
            " finalColor=vec4(col,1.0);}\n";
        const char *vsMesh =
            "#version 330\nin vec3 vertexPosition; in vec4 vertexColor; uniform mat4 mvp; uniform mat4 matModel;\n"
            "out vec4 fragColor; out vec3 wpos;\n"
            "void main(){ fragColor=vertexColor; wpos=(matModel*vec4(vertexPosition,1.0)).xyz; gl_Position=mvp*vec4(vertexPosition,1.0);}\n";
        const char *vsBatch =
            "#version 330\nin vec3 vertexPosition; in vec4 vertexColor; uniform mat4 mvp;\n"
            "out vec4 fragColor; out vec3 wpos;\n"
            "void main(){ fragColor=vertexColor; wpos=vertexPosition; gl_Position=mvp*vec4(vertexPosition,1.0);}\n";
        const char *vsPost =
            "#version 330\nin vec3 vertexPosition; in vec2 vertexTexCoord; uniform mat4 mvp; out vec2 uv;\n"
            "void main(){ uv=vertexTexCoord; gl_Position=mvp*vec4(vertexPosition,1.0);}\n";
        const char *fsPost =
            "#version 330\nin vec2 uv; out vec4 finalColor; uniform sampler2D texture0; uniform vec2 res;\n"
            "vec3 S(vec2 o){return texture(texture0,uv+o/res).rgb;}\n"
            "float L(vec3 c){return dot(c,vec3(0.299,0.587,0.114));}\n"
            "void main(){\n"
            " vec3 c=S(vec2(0.0)); vec3 n=S(vec2(0,-1)),s=S(vec2(0,1)),e=S(vec2(1,0)),w=S(vec2(-1,0));\n"
            " float lc=L(c),ln=L(n),ls=L(s),le=L(e),lw=L(w);\n"
            " float mn=min(lc,min(min(ln,ls),min(le,lw))),mx=max(lc,max(max(ln,ls),max(le,lw)));\n"
            " float ct=mx-mn; if(ct>0.06){ vec3 avg=(n+s+e+w+c)/5.0; c=mix(c,avg,clamp(ct*3.0,0.0,0.6)); }\n"
            " vec3 b=vec3(0.0);\n"
            " for(int i=0;i<12;i++){ float a=float(i)*0.5236; for(int k=1;k<=2;k++){ vec2 o=vec2(cos(a),sin(a))*float(k)*6.0; b+=max(S(o)-0.80,0.0);} }\n"
            " c+=b/24.0*1.7;\n"
            " float l=L(c); c=mix(vec3(l),c,1.14); c=clamp(c,0.0,1.0); c=c*c*(3.0-2.0*c)*0.4+c*0.6;\n"
            " vec2 q=uv-0.5; c*=clamp(1.0-dot(q,q)*0.95,0.0,1.0);\n"
            " finalColor=vec4(c,1.0);}\n";
        gWorldSh = LoadShaderFromMemory(vsMesh, fsLight);
        gDebSh = LoadShaderFromMemory(vsBatch, fsLight);
        gPostSh = LoadShaderFromMemory(vsPost, fsPost);
        unsigned int def = rlGetShaderIdDefault();
        gShaderOn = gWorldSh.id != def && gDebSh.id != def && gPostSh.id != def && gWorldSh.id > 0;
        if (gShaderOn) gMat.shader = gWorldSh;
        printf("shaders: %s\n", gShaderOn ? "ON" : "OFF (fallback)"); fflush(stdout);
    }
    loadFont();
    InitAudioDevice();
    audioOK = IsAudioDeviceReady();
    if (audioOK) {
        sBoom = makeSound(1.4f, 3.0f, 0.06f, 50, 1.8f); sHit = makeSound(0.35f, 12, 0.3f, 0, 1.2f);
        sShot = makeSound(0.15f, 30, 0.5f, 0, 1.0f); sThrow = makeSound(0.12f, 40, 0.2f, 0, 0.6f); sBeep = makeSound(0.12f, 25, 1.0f, 1200, 0.5f);
    }
    startGen(ST_MENU);
    double tAll = 0; int menuFrames = 0, gameFrames = 0; int dragging = -1;
    bool shotLoad = false;

    while (!WindowShouldClose()) {
        float dt = shots ? (1.0f / 30.0f) : std::min(GetFrameTime(), 0.05f);
        int SW = GetScreenWidth(), SH = GetScreenHeight(); float ui = SH / 720.0f;
        tAll += dt;
        if (audioOK) SetMasterVolume(S.vol);
        if (IsKeyPressed(KEY_F11)) ToggleFullscreen();

        // ---------------- обновление
        if (state == ST_LOADING) {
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
                updatePlayer(dt);
                Vector3 eye = {pl.pos.x, pl.pos.y + 1.6f, pl.pos.z};
                camPos = eye;
                updateTools(dt, eye, fwdVec());
                updateProjectiles(dt);
                updateBodies(dt); updateDebs(dt);
                shakeAmt *= expf(-4.0f * dt);
            }
        } else if (state == ST_MENU) {
            menuFrames++;
            camPos = Vector3{22.4f, 8, 22.4f};
        }
        if (state == ST_MENU && IsKeyPressed(KEY_ENTER)) startGame();
        if (state == ST_SETTINGS && IsKeyPressed(KEY_ESCAPE)) { state = prevState; if (state == ST_GAME) DisableCursor(); }
        if (state == ST_PAUSE && IsKeyPressed(KEY_ESCAPE)) { state = ST_GAME; DisableCursor(); skipMouse = 2; }
        if (state != ST_LOADING) processDirty();
        if (state == ST_PAUSE) { updateBodies(dt); updateDebs(dt * 0.0f); }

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
        } else if (state == ST_MENU || ((state == ST_SETTINGS || state == ST_PAUSE) && prevState == ST_MENU && false)) {
            float a = (float)tAll * 0.07f;
            Camera3D cam = {};
            cam.position = Vector3{22.4f + cosf(a) * 36, 12.0f, 22.4f + sinf(a) * 36};
            cam.target = Vector3{22.4f, 3.5f, 22.4f}; cam.up = Vector3{0, 1, 0}; cam.fovy = 55; cam.projection = CAMERA_PERSPECTIVE;
            renderPost(cam, (float)SW / SH, 140);
            DrawRectangleGradientH(0, 0, (int)(620 * ui), SH, Color{8, 8, 10, 240}, Color{8, 8, 10, 0});
            DrawRectangleGradientV(0, SH - (int)(120 * ui), SW, (int)(120 * ui), Color{0, 0, 0, 0}, Color{0, 0, 0, 150});
            float lx = 70 * ui;
            T("VOXSMASH", lx, 80 * ui, 84 * ui, Color{245, 245, 245, 255});
            DrawRectangle((int)lx, (int)(80 * ui + 96 * ui), (int)(130 * ui), (int)(6 * ui), ACC);
            T("ВОКСЕЛЬНАЯ ПЕСОЧНИЦА РАЗРУШЕНИЯ", lx, 80 * ui + 112 * ui, 20 * ui, Color{175, 175, 180, 255});
            const char *items[3] = {"ИГРАТЬ", "НАСТРОЙКИ", "ВЫХОД"};
            int c = menuList(items, 3, lx, 330 * ui, 36 * ui, 62 * ui);
            T("v0.1   оригинальная игра", lx, SH - 44 * ui, 16 * ui, Color{150, 150, 155, 255});
            if (c == 0) startGame();
            else if (c == 1) { prevState = ST_MENU; state = ST_SETTINGS; }
            else if (c == 2) { EndDrawing(); break; }
            if (shots && menuFrames == 60) shot("02_menu.png");
        }
        if (state == ST_GAME || state == ST_PAUSE || (state == ST_SETTINGS && prevState != ST_MENU)) {
            Vector3 eye = {pl.pos.x, pl.pos.y + 1.6f, pl.pos.z};
            float sh = shakeAmt * S.shake;
            Vector3 off = {rr(-1, 1) * sh * 0.08f, rr(-1, 1) * sh * 0.08f, rr(-1, 1) * sh * 0.08f};
            Camera3D cam = {};
            cam.position = Vector3Add(eye, off); cam.target = Vector3Add(cam.position, fwdVec());
            cam.up = Vector3{0, 1, 0}; cam.fovy = S.fov; cam.projection = CAMERA_PERSPECTIVE;
            renderPost(cam, (float)SW / SH, S.dist);
            // модель инструмента
            {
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
                } else {
                    DrawRectanglePro(Rectangle{ox, oy - 100 * ui, 200 * ui, 110 * ui}, Vector2{100 * ui, 55 * ui}, -8, Color{205, 200, 182, 255});
                    DrawRectanglePro(Rectangle{ox, oy - 100 * ui, 170 * ui, 20 * ui}, Vector2{85 * ui, 8 * ui}, -8, dark);
                    DrawCircle((int)(ox + 70 * ui), (int)(oy - 125 * ui), 8 * ui, fmodf((float)GetTime(), 0.8f) < 0.2f ? RED : Color{90, 20, 20, 255});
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
            T(buf, SW - 110 * ui, 20 * ui, 18 * ui, Color{200, 200, 200, 190});
            for (int i = 0; i < 5; i++) {
                float sw2 = 78 * ui, x = SW * 0.5f - 2.5f * sw2 + i * sw2, y = SH - 74 * ui;
                DrawRectangle((int)x + 3, (int)y, (int)sw2 - 6, (int)(56 * ui), Color{0, 0, 0, (u8)(i == tool ? 190 : 110)});
                if (i == tool) DrawRectangleLinesEx(Rectangle{x + 3, y, sw2 - 6, 56 * ui}, 2 * ui, ACC);
                snprintf(buf, sizeof(buf), "%d", i + 1); T(buf, x + 9, y + 4, 16 * ui, Color{190, 190, 190, 255});
                float nw = TW(TOOLN[i], 13 * ui); T(TOOLN[i], x + sw2 * 0.5f - nw * 0.5f, y + 28 * ui, 13 * ui, i == tool ? ACC : Color{225, 225, 225, 255});
            }
            float hw = TW(TOOLH[tool], 18 * ui); T(TOOLH[tool], SW * 0.5f - hw * 0.5f, SH - 106 * ui, 18 * ui, Color{235, 235, 235, 220});
            if (gameT < 9.0f && state == ST_GAME) {
                const char *hl = "WASD — ходить    Shift — бег    Пробел — прыжок    1-5 / колесо — оружие    N — новый город    Esc — пауза";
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
            Row rows[5] = {{"Чувствительность мыши", &S.sens, 0.0008f, 0.0080f, "%.1f", 1000.0f}, {"Поле зрения", &S.fov, 55, 105, "%.0f", 1}, {"Тряска камеры", &S.shake, 0, 1.5f, "%.0f%%", 100},
                           {"Дальность прорисовки", &S.dist, 25, 100, "%.0f м", 1}, {"Громкость", &S.vol, 0, 1, "%.0f%%", 100}};
            Vector2 m = GetMousePosition();
            for (int i = 0; i < 5; i++) {
                float y = 200 * ui + i * 74 * ui, tx = lx + 420 * ui, tw = 380 * ui;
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
            if (menuList(back, 1, lx, 200 * ui + 5 * 74 * ui + 20 * ui, 34 * ui, 60 * ui) == 0) { state = prevState; if (state == ST_GAME) DisableCursor(); }
        }

        // ---------------- сценарий скриншотов
        if (shots && state == ST_MENU && menuFrames == 62) startGame();
        if (shots && state == ST_GAME) {
            if (gameFrames == 20) shot("03_game.png");
            if (gameFrames == 21) { explode(Vector3{15.0f, 3.0f, 7.6f}, 22, 11, 900, true, 1.4f); }
            if (gameFrames == 40) shot("04_after_rocket.png");
            if (gameFrames == 41) { explode(Vector3{15.0f, 6.5f, 4.0f}, 26, 12, 900, true, 1.6f); explode(Vector3{15.0f, 6.5f, 11.0f}, 26, 12, 900, true, 1.6f); }
            if (gameFrames == 70) shot("05_collapse1.png");
            if (gameFrames == 130) shot("06_collapse2.png");
            if (gameFrames == 240) {
                shot("07_settled.png");
                printf("destroyed=%ld total=%ld debs=%zu bodies=%zu fps=%d\n", destroyed, totalBuild, debs.size(), bodies.size(), GetFPS()); fflush(stdout);
                EndDrawing(); break;
            }
        }
        EndDrawing();
    }
    CloseWindow();
    return 0;
}
