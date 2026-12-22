package com.dulik;

import net.minecraft.client.gui.GuiGraphics;

/**
 * Экран загрузки: появляются планеты, кружат, затем стягиваются в одну, вспышка — и проявляется надпись «dulik client».
 * Всё рисуется кругами и скруглёнными прямоугольниками (без шрифта и текстур — на загрузке ресурсы ещё не готовы).
 */
public final class Loading {
    private Loading() {}
    private static long start = -1, lastCall;

    // цвет, радиус, радиус орбиты, угол, скорость
    private static final int[] COL = {0xFFE8935A, 0xFF5AA9E8, 0xFFB86AE8, 0xFF62D6A0, 0xFFE85A7A, 0xFFE8D25A};
    private static final double[] RAD = {0.075, 0.10, 0.06, 0.085, 0.055, 0.07};
    private static final double[] ORB = {0.36, 0.52, 0.66, 0.80, 0.94, 1.08};
    private static final double[] A0 = {0.3, 2.2, 4.0, 5.3, 1.2, 3.1};
    private static final double[] SP = {0.9, -0.7, 0.55, -0.45, 0.38, -0.3};
    private static final double T_GATHER = 3.0, T_MERGE = 4.2;

    private static final String[] GL = {"d", "u", "l", "i", "k", " ", "c", "l", "i", "e", "n", "t"};
    private static final int[] GW = {4, 4, 1, 1, 4, 3, 4, 1, 1, 4, 4, 3};
    private static final int[][][] G = {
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

    private static double ease(double x) { x = Math.max(0, Math.min(1, x)); return x * x * (3 - 2 * x); }
    private static double back(double x) { x = Math.max(0, Math.min(1, x)); double c = 1.9; return 1 + (c + 1) * Math.pow(x - 1, 3) + c * Math.pow(x - 1, 2); }
    private static int mix(int a, int b, double t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t), gg = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t), bb = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | r << 16 | gg << 8 | bb;
    }
    private static int al(int c, double a) { return Draw.mulA(c, a); }

    /** Шар с подсветкой с левого верхнего угла и атмосферой. r — в физических пикселях. */
    private static void planet(GuiGraphics g, double x, double y, double r, int col, double a) {
        if (r < 1 || a <= 0.01) return;
        Draw.discPx(g, x, y, r * 1.35, al(col, 0.07 * a));
        Draw.discPx(g, x, y, r * 1.18, al(col, 0.14 * a));
        Draw.discPx(g, x, y, r, al(mix(col, 0xFF000000, 0.62), a));
        final int L = 8;
        for (int k = 1; k <= L; k++) {
            double f = k / (double) L;
            Draw.discPx(g, x - r * 0.28 * f, y - r * 0.28 * f, r * (1.0 - 0.62 * f) + r * 0.05, al(mix(col, 0xFFFFFFFF, 0.0 + 0.45 * f * f), a));
            if (k == 1) { /* первый слой уже ближе к цвету планеты */ }
        }
    }

    public static void draw(GuiGraphics g) {
        long now = System.nanoTime();
        if (start < 0 || now - lastCall > 1_500_000_000L) start = now;
        lastCall = now;
        double t = (now - start) / 1e9;
        int W = g.guiWidth(), H = g.guiHeight(), s = Draw.gs();
        g.fillGradient(0, 0, W, H, 0xFF14111C, 0xFF050509);

        g.pose().pushMatrix(); g.pose().scale(1f / s, 1f / s);
        // звёзды
        double fadeIn = ease(t / 0.8);
        for (int i = 0; i < 90; i++) {
            double fx = frac(Math.sin(i * 12.9898) * 43758.5453), fy = frac(Math.sin(i * 78.233) * 24634.6345);
            double tw = 0.5 + 0.5 * Math.sin(t * (0.8 + fx * 2.2) + i);
            int a = (int) (255 * fadeIn * (0.18 + 0.5 * tw)), sz = (i % 7 == 0) ? 2 * s / 2 + 1 : Math.max(1, s / 2);
            g.fill((int) (fx * W * s), (int) (fy * H * s), (int) (fx * W * s) + sz, (int) (fy * H * s) + sz, (a << 24) | 0xDDE0FF);
        }
        double U = Math.min(W, H) * 0.5 * s, cx = W * 0.5 * s, cy = H * 0.44 * s;

        // планеты
        double gather = ease((t - T_GATHER) / (T_MERGE - T_GATHER));
        double pull = gather * gather * gather;
        if (t < T_MERGE + 0.05) {
            for (int i = 0; i < 6; i++) {
                double appear = back((t - (0.3 + 0.38 * i)) / 0.7);
                if (appear <= 0) continue;
                double spd = SP[i] * (1 + 5 * gather * gather);
                double ang = A0[i] + SP[i] * t + (SP[i] * 4 * gather * gather * gather);
                double o = ORB[i] * U * 0.9 * (1 - pull) * (0.35 + 0.65 * Math.min(1, appear));
                double r = RAD[i] * U * appear * (1 - 0.55 * gather);
                double al = t > T_MERGE ? Math.max(0, 1 - (t - T_MERGE) / 0.05) : 1;
                // след
                for (int k = 6; k >= 1; k--) {
                    double ta = ang - Math.signum(SP[i]) * k * 0.05 * (1 + 3 * gather);
                    Draw.discPx(g, cx + Math.cos(ta) * o, cy + Math.sin(ta) * o * 0.62, r * (0.35 - k * 0.04) + 1, al(COL[i], 0.22 * (1 - k / 7.0) * Math.min(1, appear) * al));
                }
                planet(g, cx + Math.cos(ang) * o, cy + Math.sin(ang) * o * 0.62, r, COL[i], Math.min(1, appear) * al);
            }
        }
        // вспышка и итоговая планета
        double tm = t - T_MERGE;
        int core = Theme.acc() | 0xFF000000;
        if (tm > 0) {
            double flash = Math.max(0, 1 - tm / 0.9);
            Draw.discPx(g, cx, cy, U * (0.12 + tm * 0.9), al(0xFFFFFFFF, 0.22 * flash * flash));
            Draw.discPx(g, cx, cy, U * (0.12 + tm * 0.5), al(core, 0.18 * flash));
            double Rc = U * 0.17 * back(tm / 0.8);
            double pulse = 1 + 0.015 * Math.sin(t * 2.2);
            planet(g, cx, cy, Rc * pulse, mix(core, 0xFFB86AE8, 0.35), Math.min(1, tm / 0.3));
            // кольцо вокруг
            for (int k = 0; k < 120; k++) {
                double a = k / 120.0 * Math.PI * 2, rr = Rc * 1.7;
                double px = cx + Math.cos(a) * rr, py = cy + Math.sin(a) * rr * 0.28;
                if (Math.sin(a) < 0 && Math.abs(Math.cos(a)) < 0.42) continue; // уходит за планету
                Draw.discPx(g, px, py, Math.max(1, s * 0.55), al(0xFFFFFFFF, 0.35 * Math.min(1, tm / 0.8)));
            }
            // надпись
            double u = Math.max(3.2 * s, U * 0.028), total = 0;
            for (int w : GW) total += w + 2;
            total -= 2;
            double x0 = cx - total * u / 2, y0 = cy + Rc * 1.95 + u * 2;
            double x = x0;
            for (int i = 0; i < GL.length; i++) {
                double ti = (tm - 0.55 - i * 0.07) / 0.45, a = ease(ti), lift = (1 - a) * u * 2.5;
                for (int[] r : G[i]) {
                    int rx = (int) Math.round(x + r[0] * u), ry = (int) Math.round(y0 + r[1] * u + lift), rw = (int) Math.round(r[2] * u), rh = (int) Math.round(r[3] * u);
                    int rad = Math.max(1, Math.min(rw, rh) / 2);
                    if (a > 0.01) {
                        Draw.rrPx(g, rx - (int) u, ry - (int) u, rw + 2 * (int) u, rh + 2 * (int) u, rad + (int) u, al(core, 0.07 * a));
                        Draw.rrPx(g, rx, ry, rw, rh, rad, al(0xFFF1EEFA, a));
                    }
                }
                x += (GW[i] + 2) * u;
            }
        }
        g.pose().popMatrix();
    }
    private static double frac(double v) { return v - Math.floor(v); }
}
