package com.strikezone.app;

import java.util.ArrayDeque;

/** Карта: сетка 1×1 м с высотами. Даёт коллизии, лучи, навигацию и геометрию. */
final class GameMap {
    static final int COUNT = 3;
    static final String[] NAME = {"Пустынный город", "Склад", "Арена"};
    static final String[] INFO = {"Кварталы и площадь: ближний и средний бой", "Контейнеры и узкие проходы: засады и снайперы", "Небольшая арена с колоннами: быстрые перестрелки"};

    int W, H;
    float[] hgt;
    byte[] mat;
    float[][] spawn0 = new float[5][2], spawn1 = new float[5][2];
    int id;
    // оформление
    int skyTop, skyBottom, fog, floorA, floorB;
    int[] wallCol = new int[8];
    float sunX = 0.45f, sunY = 0.8f, sunZ = 0.3f; int sunCol = 0xffeccc;

    float h(int x, int z) { return (x < 0 || z < 0 || x >= W || z >= H) ? 99f : hgt[z * W + x]; }
    float hAt(float x, float z) { return h((int) Math.floor(x), (int) Math.floor(z)); }
    boolean walkable(int x, int z) { return h(x, z) <= 0.6f; }

    private void set(int x, int z, float hh, int m) {
        if (x < 0 || z < 0 || x >= W || z >= H) return;
        hgt[z * W + x] = hh; mat[z * W + x] = (byte) m;
    }
    /** прямоугольник [x0,x1)×[z0,z1) и его зеркальная (поворот на 180°) копия */
    private void add(int x0, int z0, int x1, int z1, float hh, int m) {
        for (int z = z0; z < z1; z++) for (int x = x0; x < x1; x++) { set(x, z, hh, m); set(W - 1 - x, H - 1 - z, hh, m); }
    }
    private void clear(int x0, int z0, int x1, int z1) { add(x0, z0, x1, z1, 0, 0); }
    /** пустое здание со стенами 1 м и проёмами */
    private void room(int x0, int z0, int x1, int z1, float hh, int m, int[][] gaps) {
        add(x0, z0, x1, z1, hh, m);
        add(x0 + 1, z0 + 1, x1 - 1, z1 - 1, 0, 0);
        if (gaps != null) for (int[] g : gaps) clear(g[0], g[1], g[2], g[3]);
    }
    private void crate(int x, int z, int w, int d) { add(x, z, x + w, z + d, 1.1f, 4); }
    private void tall(int x, int z, int w, int d) { add(x, z, x + w, z + d, 2.2f, 4); }
    private void container(int x, int z, int len, boolean alongX) { if (alongX) add(x, z, x + len, z + 2, 2.6f, 5); else add(x, z, x + 2, z + len, 2.6f, 5); }
    private void barrier(int x0, int z0, int x1, int z1) { add(x0, z0, x1, z1, 1.15f, 6); }

    static GameMap build(int id) {
        GameMap g = new GameMap();
        g.id = id;
        switch (id) {
            case 0: g.desert(); break;
            case 1: g.depot(); break;
            default: g.arena(); break;
        }
        return g;
    }

    private void init(int w, int hh) {
        W = w; H = hh; hgt = new float[W * H]; mat = new byte[W * H];
        for (int x = 0; x < W; x++) { set(x, 0, 5f, 3); set(x, H - 1, 5f, 3); }
        for (int z = 0; z < H; z++) { set(0, z, 5f, 3); set(W - 1, z, 5f, 3); }
    }

    private void spawns(int zc) {
        for (int i = 0; i < 5; i++) {
            spawn0[i][0] = 3.5f + (i % 2) * 2; spawn0[i][1] = zc - 4 + i * 2 + 0.5f;
            spawn1[i][0] = W - spawn0[i][0]; spawn1[i][1] = H - spawn0[i][1];
        }
    }

    private void desert() {
        init(64, 48);
        skyTop = 0x4d8fe0; skyBottom = 0xd9e8f5; fog = 0xd8dfe6; floorA = 0xc9ad7c; floorB = 0xbf9f6d;
        wallCol[1] = 0xd9c49a; wallCol[2] = 0xb4694a; wallCol[3] = 0x8f8b84; wallCol[4] = 0x8a5a2b; wallCol[5] = 0x3f6b8c; wallCol[6] = 0x9b978f;
        // кварталы
        room(11, 3, 23, 15, 4.2f, 1, new int[][]{{16, 14, 19, 15}, {22, 8, 23, 11}, {11, 8, 12, 10}});
        room(11, 33, 23, 45, 4.2f, 2, new int[][]{{16, 33, 19, 34}, {22, 36, 23, 39}});
        room(27, 5, 37, 12, 3.6f, 2, new int[][]{{30, 11, 34, 12}, {27, 7, 28, 10}});
        add(28, 19, 31, 22, 3.2f, 3);           // центральный блок
        barrier(25, 23, 27, 25);
        // укрытия
        crate(15, 19, 2, 2); crate(15, 27, 2, 2); crate(25, 16, 2, 2); crate(8, 11, 2, 2); crate(8, 35, 2, 2);
        crate(24, 28, 1, 3); crate(20, 22, 1, 4);
        tall(18, 23, 1, 2);
        barrier(34, 14, 38, 15); barrier(24, 10, 25, 14);
        spawns(24);
        clear(1, 1, 10, H - 1);
        // заново границы
        for (int x = 0; x < W; x++) { set(x, 0, 5f, 3); set(x, H - 1, 5f, 3); }
        for (int z = 0; z < H; z++) { set(0, z, 5f, 3); set(W - 1, z, 5f, 3); }
    }

    private void depot() {
        init(64, 48);
        skyTop = 0x3a4a63; skyBottom = 0x9aa7b8; fog = 0x8e99a8; floorA = 0x6c7078; floorB = 0x62666e;
        wallCol[1] = 0x7d8794; wallCol[2] = 0x5d6672; wallCol[3] = 0x4e535b; wallCol[4] = 0x8a6a3c; wallCol[5] = 0xb5532f; wallCol[6] = 0x8f949c;
        sunX = 0.2f; sunY = 0.9f; sunZ = 0.4f; sunCol = 0xdfe8ff;
        // ряды контейнеров
        container(11, 5, 9, true); container(11, 10, 9, true);
        container(11, 17, 2, false);
        container(12, 22, 9, true);
        container(24, 5, 2, false); container(24, 30, 8, true);
        container(8, 36, 9, true); container(19, 38, 7, true);
        // центральный склад
        room(27, 14, 37, 34, 4.5f, 1, new int[][]{{27, 20, 28, 23}, {36, 25, 37, 28}, {31, 14, 33, 15}, {31, 33, 33, 34}});
        add(30, 21, 34, 27, 1.1f, 4);       // стеллажи внутри
        crate(16, 14, 2, 2); crate(8, 24, 2, 2); crate(20, 28, 2, 2); crate(8, 8, 2, 2);
        barrier(15, 22, 19, 23); barrier(22, 19, 23, 23);
        tall(5, 14, 2, 2);
        spawns(24);
        clear(1, 1, 9, H - 1);
        for (int x = 0; x < W; x++) { set(x, 0, 5f, 3); set(x, H - 1, 5f, 3); }
        for (int z = 0; z < H; z++) { set(0, z, 5f, 3); set(W - 1, z, 5f, 3); }
    }

    private void arena() {
        init(44, 44);
        skyTop = 0x2a2f55; skyBottom = 0xb784d6; fog = 0x8d7fb0; floorA = 0x4a4d63; floorB = 0x3f4258;
        wallCol[1] = 0x6a6f9a; wallCol[2] = 0x4f547d; wallCol[3] = 0x3c4062; wallCol[4] = 0x7a5ea8; wallCol[5] = 0x2fb7c9; wallCol[6] = 0x7d83b3;
        sunX = -0.3f; sunY = 0.6f; sunZ = 0.5f; sunCol = 0xffc8e0;
        // колонны и стенки
        add(10, 8, 12, 10, 4.5f, 1); add(10, 34, 12, 36, 4.5f, 1);
        add(18, 14, 20, 16, 4.5f, 1);
        barrier(14, 18, 18, 19); barrier(14, 25, 18, 26);
        barrier(21, 8, 22, 14);
        crate(7, 19, 2, 2); crate(15, 21, 2, 2);
        crate(24, 10, 2, 2);
        add(20, 20, 24, 24, 1.1f, 6);
        spawns(22);
        clear(1, 1, 7, H - 1);
        for (int x = 0; x < W; x++) { set(x, 0, 5f, 3); set(x, H - 1, 5f, 3); }
        for (int z = 0; z < H; z++) { set(0, z, 5f, 3); set(W - 1, z, 5f, 3); }
    }

    // ------------------------------------------------------------------ лучи
    /** расстояние до первого препятствия (карта/пол) по лучу; maxD, если чисто */
    float ray(float ox, float oy, float oz, float dx, float dy, float dz, float maxD) {
        float step = 0.2f;
        for (float t = 0; t < maxD; t += step) {
            float x = ox + dx * t, y = oy + dy * t, z = oz + dz * t;
            if (y < 0) return t;
            if (y < hAt(x, z)) return t;
        }
        return maxD;
    }
    boolean los(float ax, float ay, float az, float bx, float by, float bz) {
        float dx = bx - ax, dy = by - ay, dz = bz - az;
        float d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (d < 0.01f) return true;
        return ray(ax, ay, az, dx / d, dy / d, dz / d, d) >= d - 0.25f;
    }

    // ------------------------------------------------------------------ навигация
    /** индексы клеток от старта до цели (включая обе) либо null */
    int[] path(int sx, int sz, int gx, int gz) {
        if (!walkable(gx, gz) || !walkable(sx, sz)) return null;
        int n = W * H; int[] prev = new int[n]; java.util.Arrays.fill(prev, -2);
        ArrayDeque<Integer> q = new ArrayDeque<>();
        int s = sz * W + sx, g = gz * W + gx; prev[s] = -1; q.add(s);
        int[] dx = {1, -1, 0, 0, 1, 1, -1, -1}, dz = {0, 0, 1, -1, 1, -1, 1, -1};
        while (!q.isEmpty()) {
            int c = q.poll(); if (c == g) break;
            int cx = c % W, cz = c / W;
            for (int k = 0; k < 8; k++) {
                int nx = cx + dx[k], nz = cz + dz[k];
                if (!walkable(nx, nz)) continue;
                if (k >= 4 && (!walkable(cx + dx[k], cz) || !walkable(cx, cz + dz[k]))) continue;
                int ni = nz * W + nx;
                if (prev[ni] != -2) continue;
                prev[ni] = c; q.add(ni);
            }
        }
        if (prev[g] == -2) return null;
        int len = 0; for (int c = g; c != -1; c = prev[c]) len++;
        int[] out = new int[len]; int i = len - 1; for (int c = g; c != -1; c = prev[c]) out[i--] = c;
        return out;
    }
    /** доля достижимых клеток из спавна (для проверки карты) */
    float reachable() {
        int sx = (int) spawn0[0][0], sz = (int) spawn0[0][1];
        boolean[] seen = new boolean[W * H]; ArrayDeque<Integer> q = new ArrayDeque<>(); q.add(sz * W + sx); seen[sz * W + sx] = true;
        int cnt = 0, open = 0;
        for (int i = 0; i < W * H; i++) if (hgt[i] <= 0.6f) open++;
        while (!q.isEmpty()) {
            int c = q.poll(); cnt++; int cx = c % W, cz = c / W;
            int[] dx = {1, -1, 0, 0}, dz = {0, 0, 1, -1};
            for (int k = 0; k < 4; k++) { int nx = cx + dx[k], nz = cz + dz[k]; if (walkable(nx, nz) && !seen[nz * W + nx]) { seen[nz * W + nx] = true; q.add(nz * W + nx); } }
        }
        boolean s1 = false;
        int ex = (int) spawn1[0][0], ez = (int) spawn1[0][1]; s1 = seen[ez * W + ex];
        return s1 ? (float) cnt / open : -1f;
    }

    // ------------------------------------------------------------------ геометрия
    private static float[] rgb(int c, float k) {
        return new float[]{Math.min(1f, ((c >> 16) & 255) / 255f * k), Math.min(1f, ((c >> 8) & 255) / 255f * k), Math.min(1f, (c & 255) / 255f * k)};
    }
    private static int hash(int x, int z) { int h = x * 73856093 ^ z * 19349663; h ^= h >>> 13; h *= 0x5bd1e995; return h ^ (h >>> 15); }

    private static float kindA(int mt) {
        switch (mt) { case 1: return 0.97f; case 2: return 0.94f; case 3: case 6: return 0.96f; case 4: return 0.88f; case 5: return 0.91f; default: return 0.97f; }
    }
    /** прямоугольник на грани ячейки: t0..t1 вдоль ребра A->B, y0..y1, сдвиг off по нормали */
    private static void wq(Mesh m, float ax, float az, float bx, float bz, float t0, float t1, float y0, float y1, float off, int nx, int nz, float[] c, float a) {
        float x0 = ax + (bx - ax) * t0 + nx * off, z0 = az + (bz - az) * t0 + nz * off, x1 = ax + (bx - ax) * t1 + nx * off, z1 = az + (bz - az) * t1 + nz * off;
        m.quad(x0, y0, z0, x1, y0, z1, x1, y1, z1, x0, y1, z0, nx, 0, nz, c[0], c[1], c[2], a);
    }

    void buildMesh(Mesh m) {
        for (int tz = 0; tz < H; tz += 4) for (int tx = 0; tx < W; tx += 4) {
            int c = (((tx / 4) + (tz / 4)) & 1) == 0 ? floorA : floorB;
            float k = 0.96f + (hash(tx, tz) & 15) / 15f * 0.08f; float[] col = rgb(c, k);
            m.quad(tx, 0, tz + 4, tx + 4, 0, tz + 4, tx + 4, 0, tz, tx, 0, tz, 0, 1, 0, col[0], col[1], col[2], 1f);
        }
        for (int z = 0; z < H; z++) for (int x = 0; x < W; x++) {
            float hh = hgt[z * W + x]; if (hh <= 0) continue;
            int mt = mat[z * W + x]; int base = wallCol[mt]; float ka = kindA(mt);
            int hs = hash(x, z); float var = 0.95f + (hs & 7) / 7f * 0.08f;
            if (mt == 5) { int[] cc = {0xb5532f, 0x2f6fb5, 0x3f8f4a, 0xc8a02c}; base = cc[(hash(x / 4, z / 2) >>> 3) & 3]; }
            float[] top = rgb(base, 1.12f * var), side = rgb(base, var), dark = rgb(base, 0.8f * var), trim = rgb(base, 1.2f);
            float topA = (mt == 5 || mt == 4) ? ka : 0.96f;
            m.quad(x, hh, z + 1, x + 1, hh, z + 1, x + 1, hh, z, x, hh, z, 0, 1, 0, top[0], top[1], top[2], topA);
            boolean bld = (mt == 1 || mt == 2) && hh > 3f;
            for (int f = 0; f < 4; f++) {
                int nx = f == 0 ? 1 : f == 1 ? -1 : 0, nz = f == 2 ? 1 : f == 3 ? -1 : 0;
                float nh = h(x + nx, z + nz); if (nh >= hh) continue;
                float y0 = Math.max(0, nh);
                float ax, az, bx, bz;
                if (f == 0) { ax = x + 1; az = z + 1; bx = x + 1; bz = z; }
                else if (f == 1) { ax = x; az = z; bx = x; bz = z + 1; }
                else if (f == 2) { ax = x; az = z + 1; bx = x + 1; bz = z + 1; }
                else { ax = x + 1; az = z; bx = x; bz = z; }
                float bandTop = (mt == 1 || mt == 2 || mt == 3) ? Math.min(hh, y0 + 0.5f) : y0;
                if (y0 < bandTop) wq(m, ax, az, bx, bz, 0, 1, y0, bandTop, 0, nx, nz, dark, 0.96f);        // цоколь — бетон
                float mainTop = bld ? hh - 0.35f : hh;
                if (bandTop < mainTop) wq(m, ax, az, bx, bz, 0, 1, bandTop, mainTop, 0, nx, nz, side, ka);
                if (bld) { wq(m, ax, az, bx, bz, 0, 1, mainTop, hh, 0.03f, nx, nz, trim, 0.96f); wq(m, ax, az, bx, bz, 0, 1, mainTop - 0.06f, mainTop, 0.03f, nx, nz, dark, 0.96f); }
                float o = 0.015f;
                if (bld && y0 < 0.6f && ((hs >>> 5) & 3) != 3) {
                    for (int row = 0; row < (hh > 4.2f ? 2 : 1); row++) {
                        float w0 = row == 0 ? 1.25f : 2.95f, w1 = w0 + 1.15f; if (w1 > mainTop - 0.2f) break;
                        float[] fr = rgb(base, 1.25f);
                        wq(m, ax, az, bx, bz, 0.1f, 0.9f, w0, w1, o * 2, nx, nz, fr, 0.97f);
                        wq(m, ax, az, bx, bz, 0.16f, 0.84f, w0 + 0.07f, w1 - 0.07f, o * 3, nx, nz, new float[]{0.1f, 0.15f, 0.2f}, 0.85f);
                        wq(m, ax, az, bx, bz, 0.48f, 0.52f, w0 + 0.07f, w1 - 0.07f, o * 4, nx, nz, fr, 0.97f);
                        wq(m, ax, az, bx, bz, 0.06f, 0.94f, w0 - 0.06f, w0, o * 5, nx, nz, rgb(base, 1.3f), 0.96f);
                    }
                } else if (mt == 4) {
                    float[] st = rgb(base, 0.55f); float ym = (y0 + hh) / 2;
                    wq(m, ax, az, bx, bz, 0, 1, ym - 0.05f, ym + 0.05f, o, nx, nz, st, 0.88f);
                } else if (mt == 5) {
                    float[] st = rgb(base, 0.6f);
                    wq(m, ax, az, bx, bz, 0, 0.18f, y0 + 0.1f, hh - 0.1f, o, nx, nz, st, 0.91f);
                    wq(m, ax, az, bx, bz, 0.5f, 0.54f, y0 + 0.1f, hh - 0.1f, o, nx, nz, st, 0.91f);
                } else if (mt == 6) {
                    wq(m, ax, az, bx, bz, 0, 1, hh - 0.28f, hh - 0.12f, o, nx, nz, new float[]{0.85f, 0.7f, 0.1f}, 0.96f);
                }
            }
        }
        skyline(m);
    }

    /** фон: дальние здания за границами карты */
    private void skyline(Mesh m) {
        for (int side = 0; side < 4; side++) {
            boolean horiz = side < 2; int len = horiz ? W : H; int nx = side == 0 || side == 1 ? 0 : (side == 2 ? 1 : -1), nz = side == 0 ? 1 : side == 1 ? -1 : 0;
            for (int p = -22; p < len + 22; ) {
                int hs = hash(p + side * 977, side + 31); int w = 5 + (hs & 7); float hgt = 8 + ((hs >>> 4) & 15); float gap = 4 + ((hs >>> 9) & 7);
                float dep = 9; float cx0 = horiz ? p : (side == 2 ? -gap - dep : W + gap), cz0 = horiz ? (side == 0 ? -gap - dep : H + gap) : p;
                float x1 = horiz ? cx0 + w : cx0 + dep, z1 = horiz ? cz0 + dep : cz0 + w;
                float sh = 0.82f + ((hs >>> 14) & 7) / 7f * 0.25f; float[] col = rgb(wallCol[1 + ((hs >>> 17) & 1)], sh * 0.85f);
                m.boxMM(cx0, 0, cz0, x1, hgt, z1, col[0], col[1], col[2], 0.97f, Mesh.F_ALL);
                // окна на стороне, обращённой к карте
                float[] gl = {0.1f, 0.14f, 0.19f};
                for (float wy = 2.2f; wy < hgt - 1.2f; wy += 2.6f) for (float wt = 0.8f; wt < w - 1.2f; wt += 2.0f) {
                    float a0 = wt, a1 = wt + 1.1f;
                    if (side == 0) m.quad(cx0 + a0, wy, z1 + 0.02f, cx0 + a1, wy, z1 + 0.02f, cx0 + a1, wy + 1.3f, z1 + 0.02f, cx0 + a0, wy + 1.3f, z1 + 0.02f, 0, 0, 1, gl[0], gl[1], gl[2], 0.85f);
                    else if (side == 1) m.quad(cx0 + a1, wy, cz0 - 0.02f, cx0 + a0, wy, cz0 - 0.02f, cx0 + a0, wy + 1.3f, cz0 - 0.02f, cx0 + a1, wy + 1.3f, cz0 - 0.02f, 0, 0, -1, gl[0], gl[1], gl[2], 0.85f);
                    else if (side == 2) m.quad(x1 + 0.02f, wy, cz0 + a1, x1 + 0.02f, wy, cz0 + a0, x1 + 0.02f, wy + 1.3f, cz0 + a0, x1 + 0.02f, wy + 1.3f, cz0 + a1, 1, 0, 0, gl[0], gl[1], gl[2], 0.85f);
                    else m.quad(cx0 - 0.02f, wy, cz0 + a0, cx0 - 0.02f, wy, cz0 + a1, cx0 - 0.02f, wy + 1.3f, cz0 + a1, cx0 - 0.02f, wy + 1.3f, cz0 + a0, -1, 0, 0, gl[0], gl[1], gl[2], 0.85f);
                }
                p += w + (int) gap / 2;
            }
        }
    }
}
