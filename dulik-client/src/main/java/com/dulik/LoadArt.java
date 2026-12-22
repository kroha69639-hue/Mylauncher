package com.dulik;

/** Рисование спрайтов для загрузки в массивы ARGB (без Minecraft): планеты с освещением, кольцо, туманность, надпись. */
final class LoadArt {
    private LoadArt() {}
    static final class Sprite { final int[] px; final int w, h; Object tex; Sprite(int w, int h) { this.w = w; this.h = h; px = new int[w * h]; } }

    private static double sm(double a, double b, double x) { double t = Math.max(0, Math.min(1, (x - a) / (b - a))); return t * t * (3 - 2 * t); }
    private static double hash(int x, int y, int seed) { int h = x * 374761393 + y * 668265263 + seed * 1442695041; h = (h ^ (h >>> 13)) * 1274126177; h ^= h >>> 16; return (h & 0xFFFFFF) / (double) 0xFFFFFF; }
    private static double vnoise(double x, double y, int seed) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y); double fx = x - ix, fy = y - iy; fx = fx * fx * (3 - 2 * fx); fy = fy * fy * (3 - 2 * fy);
        double a = hash(ix, iy, seed), b = hash(ix + 1, iy, seed), c = hash(ix, iy + 1, seed), d = hash(ix + 1, iy + 1, seed);
        return (a + (b - a) * fx) + ((c + (d - c) * fx) - (a + (b - a) * fx)) * fy;
    }
    private static double fbm(double x, double y, int seed) { return vnoise(x, y, seed) * 0.55 + vnoise(x * 2.1, y * 2.1, seed + 7) * 0.3 + vnoise(x * 4.3, y * 4.3, seed + 13) * 0.15; }
    private static double[] rgb(int c) { return new double[]{((c >> 16) & 255) / 255.0, ((c >> 8) & 255) / 255.0, (c & 255) / 255.0}; }
    private static double[] mixc(double[] a, double[] b, double t) { return new double[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t}; }
    private static int pack(double r, double g, double b, double a) {
        int A = (int) Math.round(Math.max(0, Math.min(1, a)) * 255), R = (int) Math.round(Math.max(0, Math.min(1, r)) * 255), G = (int) Math.round(Math.max(0, Math.min(1, g)) * 255), B = (int) Math.round(Math.max(0, Math.min(1, b)) * 255);
        return A << 24 | R << 16 | G << 8 | B;
    }

    /** style: 0 каменистая, 1 океан, 2 газовая полосатая, 3 зелёная, 4 лава, 5 золотой газовый гигант. */
    static Sprite planet(double r, int col, int style, boolean ring, int seed, double glowK) {
        double ext = ring ? 2.25 : 1.0 + glowK; int n = 2 * (int) Math.ceil(r * ext) + 2; Sprite sp = new Sprite(n, n);
        double c0 = n / 2.0; double[] base = rgb(col), dark = mixc(base, new double[]{0.02, 0.02, 0.06}, 0.72), light = mixc(base, new double[]{1, 1, 1}, 0.55);
        double[] L = {-0.55, -0.5, 0.67}; double[] Hh = {L[0], L[1], L[2] + 1}; double hl = Math.sqrt(Hh[0] * Hh[0] + Hh[1] * Hh[1] + Hh[2] * Hh[2]); for (int i = 0; i < 3; i++) Hh[i] /= hl;
        double tilt = -0.38, ct = Math.cos(tilt), st = Math.sin(tilt);
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
            double dx = x + 0.5 - c0, dy = y + 0.5 - c0, d = Math.hypot(dx, dy);
            // атмосферное свечение
            double ga = d > r ? Math.exp(-(d - r) / (r * 0.22)) * 0.42 * sm(r * ext, r * 0.9, d) : 0;
            double R = light[0], G = light[1], B = light[2], A = 0; // накопитель (непрозрачность A)
            double[] acc = {0, 0, 0}; double accA = 0;
            // кольцо
            double rx = dx * ct + dy * st, ry = -dx * st + dy * ct, e = Math.hypot(rx, ry / 0.30) / r;
            double ra = 0; double[] rc = {0, 0, 0}; boolean front = ry > 0;
            if (ring) {
                double band = 0.65 + 0.35 * Math.sin(e * 46 + seed), edge = sm(1.38, 1.46, e) * (1 - sm(1.92, 2.0, e)), gap = 1 - 0.8 * Math.exp(-Math.pow((e - 1.70) / 0.025, 2));
                ra = edge * band * gap * 0.78; rc = mixc(mixc(base, new double[]{1, 1, 1}, 0.5), new double[]{0.85, 0.8, 0.7}, 0.4);
            }
            double pa = sm(r + 0.7, r - 0.7, d);
            double[] pc = {0, 0, 0};
            if (pa > 0) {
                double nx = dx / r, ny = dy / r, nz = Math.sqrt(Math.max(0, 1 - nx * nx - ny * ny));
                double lon = Math.atan2(nx, nz), lat = Math.asin(Math.max(-1, Math.min(1, ny)));
                double u = lon * 2.2 + seed, v = lat * 2.2, nz1 = fbm(u * 1.7, v * 1.7, seed), nz2 = fbm(u * 3.1 + 9, v * 3.1, seed + 3);
                double[] surf;
                switch (style) {
                    case 1 -> { double land = sm(0.52, 0.58, nz1); surf = mixc(mixc(new double[]{0.05, 0.18, 0.45}, base, 0.35 + 0.3 * nz2), new double[]{0.28, 0.5, 0.22}, land); double cl = sm(0.55, 0.8, fbm(u * 2.3 + 4, v * 3.5, seed + 5)); surf = mixc(surf, new double[]{1, 1, 1}, cl * 0.75); }
                    case 2, 5 -> { double b = 0.5 + 0.5 * Math.sin(lat * (style == 2 ? 9 : 13) + nz1 * 4.5); surf = mixc(mixc(dark, base, 0.55), light, b * 0.85); }
                    case 4 -> { double cr = sm(0.42, 0.62, nz1); surf = mixc(new double[]{0.15, 0.03, 0.05}, base, 0.3 + 0.7 * cr); double lava = sm(0.62, 0.7, nz2) * 0.7; surf = mixc(surf, new double[]{1, 0.7, 0.25}, lava); }
                    case 3 -> { surf = mixc(mixc(dark, base, 0.7), light, nz1 * 0.7); double cl = sm(0.6, 0.85, nz2); surf = mixc(surf, new double[]{0.9, 1, 0.9}, cl * 0.35); }
                    default -> { surf = mixc(mixc(dark, base, 0.5 + 0.5 * nz1), light, nz2 * 0.35); double crt = 0; for (int k = 0; k < 7; k++) { double cx = hash(k, 1, seed) * 1.6 - 0.8, cy = hash(k, 2, seed) * 1.6 - 0.8, cr = 0.07 + hash(k, 3, seed) * 0.1, dd = Math.hypot(nx - cx, ny - cy); crt = Math.max(crt, sm(cr, cr * 0.7, dd) * 0.5 + (Math.abs(dd - cr) < 0.015 ? 0.15 : 0)); } surf = mixc(surf, dark, crt * 0.8); }
                }
                double diff = Math.max(0, nx * L[0] + ny * L[1] + nz * L[2]), lit = 0.07 + 1.0 * Math.pow(diff, 0.85);
                double sp2 = Math.pow(Math.max(0, nx * Hh[0] + ny * Hh[1] + nz * Hh[2]), 34) * ((style == 1 || style == 2 || style == 5) ? 0.35 : 0.06);
                double rim = Math.pow(1 - nz, 3.2) * (0.25 + 0.9 * diff);
                for (int i = 0; i < 3; i++) pc[i] = Math.min(1, surf[i] * lit + sp2 + rim * (0.35 + 0.65 * light[i]) * 0.9);
                // тень от кольца на планете
                if (ring && !front) { }
            }
            // композитинг: заднее кольцо -> планета -> переднее кольцо -> свечение под всем
            double outA = 0; double[] o = {0, 0, 0};
            if (ga > 0) { outA = ga; o = mixc(light, base, 0.4); }
            if (ring && !front && ra > 0) { double na = ra + outA * (1 - ra); for (int i = 0; i < 3; i++) o[i] = (rc[i] * ra + o[i] * outA * (1 - ra)) / Math.max(1e-6, na); outA = na; }
            if (pa > 0) { double na = pa + outA * (1 - pa); for (int i = 0; i < 3; i++) o[i] = (pc[i] * pa + o[i] * outA * (1 - pa)) / Math.max(1e-6, na); outA = na; }
            if (ring && front && ra > 0) { double na = ra + outA * (1 - ra); for (int i = 0; i < 3; i++) o[i] = (rc[i] * ra + o[i] * outA * (1 - ra)) / Math.max(1e-6, na); outA = na; }
            sp.px[y * n + x] = pack(o[0], o[1], o[2], outA);
        }
        return sp;
    }

    /** Мягкая круглая точка / вспышка. */
    static Sprite dot(double r, int col) {
        int n = 2 * (int) Math.ceil(r) + 2; Sprite sp = new Sprite(n, n); double c0 = n / 2.0; double[] c = rgb(col);
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) { double d = Math.hypot(x + 0.5 - c0, y + 0.5 - c0) / r; double a = d >= 1 ? 0 : Math.pow(1 - d, 2.2); sp.px[y * n + x] = pack(c[0], c[1], c[2], a); }
        return sp;
    }

    /** Фон: туманность, виньетка и звёзды. Считается в 1/4 разрешения и растягивается билинейно (плавные пятна), звёзды — в полном. */
    static Sprite background(int W, int H, long seed) {
        Sprite sp = new Sprite(W, H); int q = 4, w = W / q + 2, h = H / q + 2; double[][][] lo = new double[h][w][3];
        double[][] blobs = {{0.22, 0.30, 0.45, 0.38, 0.12, 0.62}, {0.78, 0.62, 0.40, 0.10, 0.28, 0.58}, {0.55, 0.15, 0.30, 0.45, 0.14, 0.30}, {0.35, 0.85, 0.35, 0.10, 0.45, 0.50}};
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            double u = x * q / (double) W, v = y * q / (double) H, ar = W / (double) H;
            double r = 0.020, g = 0.018, b = 0.040 + 0.02 * (1 - v);
            for (double[] bl : blobs) { double dx = (u - bl[0]) * ar, dy = v - bl[1], k = Math.exp(-(dx * dx + dy * dy) / (bl[2] * bl[2] * 0.5)) * 0.55; double nzz = 0.6 + 0.8 * fbm(u * 3 + bl[0] * 9, v * 3, 1); k *= nzz; r += bl[3] * k; g += bl[4] * k; b += bl[5] * k; }
            double vx = (u - 0.5) * 1.25, vy = (v - 0.46), vig = Math.max(0, 1 - (vx * vx + vy * vy) * 1.25); r *= vig; g *= vig; b *= vig;
            lo[y][x][0] = r; lo[y][x][1] = g; lo[y][x][2] = b;
        }
        for (int y = 0; y < H; y++) { double fy = y / (double) q; int y0 = (int) fy; double ty = fy - y0;
            for (int x = 0; x < W; x++) { double fx = x / (double) q; int x0 = (int) fx; double tx = fx - x0; double[] c = new double[3];
                for (int i = 0; i < 3; i++) c[i] = (lo[y0][x0][i] * (1 - tx) + lo[y0][x0 + 1][i] * tx) * (1 - ty) + (lo[y0 + 1][x0][i] * (1 - tx) + lo[y0 + 1][x0 + 1][i] * tx) * ty;
                double dith = (hash(x, y, 5) - 0.5) / 255.0; sp.px[y * W + x] = pack(c[0] + dith, c[1] + dith, c[2] + dith, 1); } }
        java.util.Random rnd = new java.util.Random(seed);
        int stars = W * H / 5500;
        for (int i = 0; i < stars; i++) {
            int sx = rnd.nextInt(W), sy = rnd.nextInt(H); double br = 0.25 + 0.75 * Math.pow(rnd.nextDouble(), 2.2), sz = rnd.nextDouble() < 0.06 ? 1.8 : 0.9; double[] tint = rnd.nextBoolean() ? new double[]{0.85, 0.9, 1} : new double[]{1, 0.92, 0.85};
            int rr = (int) Math.ceil(sz * 3);
            for (int dy = -rr; dy <= rr; dy++) for (int dx = -rr; dx <= rr; dx++) { int px = sx + dx, py = sy + dy; if (px < 0 || py < 0 || px >= W || py >= H) continue;
                double d = Math.hypot(dx, dy), a = br * (Math.exp(-d * d / (sz * sz * 0.6)) + 0.12 * Math.exp(-d / (sz * 2.5)));
                int o = sp.px[py * W + px]; double or = ((o >> 16) & 255) / 255.0, og = ((o >> 8) & 255) / 255.0, ob = (o & 255) / 255.0;
                sp.px[py * W + px] = pack(or + tint[0] * a, og + tint[1] * a, ob + tint[2] * a, 1); }
        }
        return sp;
    }

    // ---- надпись «dulik client» из скруглённых штрихов (SDF), с мягким свечением
    static final String TEXT = "dulik client";
    static final int[] GW = {4, 4, 1, 1, 4, 3, 4, 1, 1, 4, 4, 3};
    static final int[][][] G = {
        {{0, 2, 1, 5}, {0, 2, 3, 1}, {0, 6, 3, 1}, {3, 0, 1, 7}},
        {{0, 2, 1, 5}, {3, 2, 1, 5}, {0, 6, 4, 1}},
        {{0, 0, 1, 7}},
        {{0, 2, 1, 5}, {0, 0, 1, 1}},
        {{0, 0, 1, 7}, {1, 4, 1, 1}, {2, 3, 1, 1}, {3, 2, 1, 1}, {2, 5, 1, 1}, {3, 6, 1, 1}},
        {},
        {{0, 2, 1, 5}, {0, 2, 4, 1}, {0, 6, 4, 1}},
        {{0, 0, 1, 7}},
        {{0, 2, 1, 5}, {0, 0, 1, 1}},
        {{0, 2, 1, 5}, {0, 2, 4, 1}, {0, 4, 4, 1}, {0, 6, 4, 1}, {3, 2, 1, 3}},
        {{0, 2, 1, 5}, {0, 2, 4, 1}, {3, 2, 1, 5}},
        {{1, 0, 1, 7}, {0, 2, 3, 1}, {1, 6, 2, 1}},
    };
    /** Возвращает {спрайт всей строки, начало каждой буквы по x, конец}. unit — размер штриха в пикселях. */
    static Sprite text(double u, int glowCol, int[] x0, int[] x1) {
        double pad = u * 9, total = 0; for (int w : GW) total += w + 2; total -= 2;
        int Wt = (int) Math.ceil(total * u + 2 * pad), Ht = (int) Math.ceil(7 * u + 2 * pad); Sprite sp = new Sprite(Wt, Ht);
        double[] gc = rgb(glowCol), white = {0.96, 0.94, 1.0};
        double x = pad; double[][] rects = new double[40][4]; int[] owner = new int[40]; int cnt = 0;
        for (int i = 0; i < G.length; i++) { x0[i] = (int) Math.floor(x - u); for (int[] r : G[i]) { rects[cnt] = new double[]{x + r[0] * u, pad + r[1] * u, r[2] * u, r[3] * u}; owner[cnt++] = i; } x += GW[i] * u; x1[i] = (int) Math.ceil(x + u); x += 2 * u; }
        for (int i = 0; i < G.length; i++) { x0[i] = i == 0 ? 0 : (x1[i - 1] + x0[i]) / 2; }
        for (int i = 0; i < G.length - 1; i++) x1[i] = x0[i + 1]; x1[G.length - 1] = Wt;
        for (int py = 0; py < Ht; py++) for (int px = 0; px < Wt; px++) {
            double sd = 1e9;
            for (int k = 0; k < cnt; k++) { double[] r = rects[k]; double hx = r[2] / 2, hy = r[3] / 2, rad = Math.min(hx, hy), qx = Math.abs(px + 0.5 - (r[0] + hx)) - (hx - rad), qy = Math.abs(py + 0.5 - (r[1] + hy)) - (hy - rad);
                double d = Math.hypot(Math.max(qx, 0), Math.max(qy, 0)) + Math.min(Math.max(qx, qy), 0) - rad; if (d < sd) sd = d; }
            double core = sm(0.8, -0.8, sd), glow = Math.exp(-Math.max(0, sd) / (u * 1.1)) * 0.38, glow2 = Math.exp(-Math.max(0, sd) / (u * 3.2)) * 0.16;
            double edge = Math.min(1, Math.min(Math.min(px, Wt - 1 - px), Math.min(py, Ht - 1 - py)) / (pad * 0.6)); edge = edge * edge * (3 - 2 * edge);
            double ga = Math.min(1, glow + glow2) * edge, a = core + ga * (1 - core);
            double[] c = mixc(gc, white, core); double aa = a;
            sp.px[py * Wt + px] = pack(c[0], c[1], c[2], aa);
        }
        return sp;
    }
}
