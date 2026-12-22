package com.dulik;

import java.util.ArrayList;
import java.util.List;

/**
 * Свой заяц и своя капуста, собранные из кубиков. Чистая геометрия без Minecraft: на вход позиция, курс и камера, на выход
 * список закрашенных многоугольников в экранных координатах (с учётом глубины и освещения).
 */
final class PatrickModel {
    static final class Poly { double[] x = new double[4], y = new double[4]; int color; double depth; }

    /** cx,cy,cz, sx,sy,sz, цвет, группа (0 тело, 1 передние лапы, 2 задние лапы, 3 уши, 4 капуста, 5 хвост). */
    private static final Object[][] PARTS = {
        {0.00, 0.34, 0.00, 0.34, 0.30, 0.50, 0xFFF1EDE6, 0},
        {0.00, 0.22, 0.04, 0.30, 0.10, 0.36, 0xFFFFF6E4, 0},          // брюшко
        {-0.155, 0.30, -0.15, 0.15, 0.26, 0.24, 0xFFE7E1D8, 0}, {0.155, 0.30, -0.15, 0.15, 0.26, 0.24, 0xFFE7E1D8, 0},
        {-0.09, 0.10, 0.19, 0.09, 0.20, 0.09, 0xFFF1EDE6, 1}, {0.09, 0.10, 0.19, 0.09, 0.20, 0.09, 0xFFF1EDE6, 1},
        {-0.155, 0.045, -0.12, 0.11, 0.09, 0.30, 0xFFF4F0E9, 2}, {0.155, 0.045, -0.12, 0.11, 0.09, 0.30, 0xFFF4F0E9, 2},
        {0.00, 0.55, 0.31, 0.30, 0.26, 0.26, 0xFFF4F0E9, 0},          // голова
        {0.00, 0.50, 0.42, 0.16, 0.12, 0.08, 0xFFFFF6E4, 0},          // мордочка
        {-0.105, 0.84, 0.25, 0.08, 0.36, 0.05, 0xFFF1EDE6, 3}, {0.105, 0.84, 0.25, 0.08, 0.36, 0.05, 0xFFF1EDE6, 3},
        {-0.105, 0.84, 0.28, 0.045, 0.28, 0.012, 0xFFF2A6B8, 3}, {0.105, 0.84, 0.28, 0.045, 0.28, 0.012, 0xFFF2A6B8, 3},
        {-0.105, 0.60, 0.445, 0.065, 0.075, 0.02, 0xFF1B1620, 0}, {0.105, 0.60, 0.445, 0.065, 0.075, 0.02, 0xFF1B1620, 0},
        {-0.115, 0.615, 0.457, 0.025, 0.025, 0.01, 0xFFFFFFFF, 0}, {0.095, 0.615, 0.457, 0.025, 0.025, 0.01, 0xFFFFFFFF, 0},
        {0.00, 0.535, 0.465, 0.055, 0.04, 0.02, 0xFFE8798F, 0},       // нос
        {-0.145, 0.46, 0.33, 0.04, 0.06, 0.1, 0xFFF4C9CF, 0}, {0.145, 0.46, 0.33, 0.04, 0.06, 0.1, 0xFFF4C9CF, 0}, // щёки
        {0.00, 0.40, -0.31, 0.15, 0.15, 0.13, 0xFFFFFFFF, 5},         // хвост
        // капуста во рту: кочан из слоёв
        {0.00, 0.37, 0.60, 0.17, 0.17, 0.17, 0xFF7CC24F, 4},
        {0.00, 0.37, 0.60, 0.21, 0.12, 0.12, 0xFF5FA83A, 4}, {0.00, 0.37, 0.60, 0.12, 0.21, 0.12, 0xFF5FA83A, 4}, {0.00, 0.37, 0.60, 0.12, 0.12, 0.21, 0xFF6BB543, 4},
        {0.00, 0.46, 0.60, 0.10, 0.04, 0.10, 0xFFD6EDA8, 4},
        {-0.095, 0.39, 0.60, 0.04, 0.14, 0.15, 0xFF4E9631, 4}, {0.095, 0.39, 0.60, 0.04, 0.14, 0.15, 0xFF4E9631, 4},
        {0.00, 0.35, 0.69, 0.14, 0.12, 0.04, 0xFF8ED35F, 4},
    };
    private static final int[][] F = {{0, 1, 2, 3}, {4, 5, 6, 7}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 3, 7, 4}, {1, 2, 6, 5}};

    static List<Poly> build(double ox, double oy, double oz, double fx, double fz, double t, boolean moving, double scale,
                            double ex, double ey, double ez, double yawDeg, double pitchDeg, double W, double H, double fovDeg) {
        double yr = Math.toRadians(yawDeg), pr = Math.toRadians(pitchDeg);
        double[] f = {-Math.sin(yr) * Math.cos(pr), -Math.sin(pr), Math.cos(yr) * Math.cos(pr)}, r = {-Math.cos(yr), 0, -Math.sin(yr)};
        double[] u = {r[1] * f[2] - r[2] * f[1], r[2] * f[0] - r[0] * f[2], r[0] * f[1] - r[1] * f[0]};
        double F0 = (H / 2) / Math.tan(Math.toRadians(fovDeg) / 2);
        double ph = t * 0.5, hop = moving ? Math.abs(Math.sin(ph)) : 0, tilt = moving ? Math.cos(ph) * 0.35 : 0, swing = moving ? Math.sin(ph) : 0;
        double ct = Math.cos(tilt), st = Math.sin(tilt), idle = moving ? 0 : Math.sin(t * 0.12) * 0.015;
        List<Poly> out = new ArrayList<>();
        double[][] cs = new double[8][3];
        for (Object[] p : PARTS) {
            double cx = (double) p[0], cy = (double) p[1], cz = (double) p[2], sx = (double) p[3], sy = (double) p[4], sz = (double) p[5]; int col = (int) p[6], grp = (int) p[7];
            if (grp == 1) cz += swing * 0.07; if (grp == 2) cz -= swing * 0.09; if (grp == 3) cz -= (moving ? 0.03 + 0.02 * Math.sin(ph * 2) : idle * 2);
            if (grp == 4) cy += Math.sin(t * 0.3) * 0.004;
            for (int i = 0; i < 8; i++) {
                double lx = cx + ((i & 1) == 0 ? -1 : 1) * sx / 2, ly = cy + ((i & 2) == 0 ? -1 : 1) * sy / 2, lz = cz + ((i & 4) == 0 ? -1 : 1) * sz / 2;
                double py = ly - 0.3, pz = lz;          // наклон корпуса во время прыжка
                double ny = py * ct - pz * st + 0.3, nz = py * st + pz * ct;
                ly = ny + hop * 0.4; lz = nz;
                lx *= scale; ly *= scale; lz *= scale;
                cs[i][0] = ox + lx * fz + lz * fx; cs[i][1] = oy + ly; cs[i][2] = oz - lx * fx + lz * fz;
            }
            int[][] faces = {{0, 1, 3, 2}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 3, 7, 5}};
            for (int[] fc : faces) {
                double[] a = cs[fc[0]], b = cs[fc[1]], c = cs[fc[2]];
                double[] n = cross(sub(b, a), sub(c, a));
                double[] mid = {0, 0, 0}; for (int k : fc) for (int j = 0; j < 3; j++) mid[j] += cs[k][j] / 4;
                // нормаль должна смотреть наружу от центра детали
                double[] cen = {ox, 0, 0}; double ccx = 0, ccy = 0, ccz = 0; for (int i = 0; i < 8; i++) { ccx += cs[i][0] / 8; ccy += cs[i][1] / 8; ccz += cs[i][2] / 8; }
                double dx = mid[0] - ccx, dy = mid[1] - ccy, dz = mid[2] - ccz;
                if (n[0] * dx + n[1] * dy + n[2] * dz < 0) { n[0] = -n[0]; n[1] = -n[1]; n[2] = -n[2]; }
                double nl = Math.sqrt(n[0] * n[0] + n[1] * n[1] + n[2] * n[2]); if (nl < 1e-9) continue; n[0] /= nl; n[1] /= nl; n[2] /= nl;
                if (n[0] * (ex - mid[0]) + n[1] * (ey - mid[1]) + n[2] * (ez - mid[2]) <= 0) continue;
                Poly po = new Poly(); boolean ok = true; double sxm = 0, sym = 0, zs = 0;
                for (int q = 0; q < 4; q++) {
                    double vx = cs[fc[q]][0] - ex, vy = cs[fc[q]][1] - ey, vz = cs[fc[q]][2] - ez;
                    double zc = vx * f[0] + vy * f[1] + vz * f[2]; if (zc < 0.08) { ok = false; break; }
                    po.x[q] = W / 2 + (vx * r[0] + vy * r[1] + vz * r[2]) / zc * F0; po.y[q] = H / 2 - (vx * u[0] + vy * u[1] + vz * u[2]) / zc * F0;
                    sxm += po.x[q] / 4; sym += po.y[q] / 4; zs += zc / 4;
                }
                if (!ok) continue;
                for (int q = 0; q < 4; q++) { double ddx = po.x[q] - sxm, ddy = po.y[q] - sym, dl = Math.max(1e-6, Math.hypot(ddx, ddy)); po.x[q] += ddx / dl * 0.45; po.y[q] += ddy / dl * 0.45; }
                double lit = 0.58 + 0.42 * Math.max(0, n[0] * 0.38 + n[1] * 0.80 + n[2] * 0.46);
                if (n[1] < -0.5) lit = 0.5;
                po.color = shade(col, lit); po.depth = zs - (grp == 4 || grp == 5 ? 0.0 : 0) - 0.0001 * out.size() * 0; out.add(po);
            }
        }
        out.sort((a, b) -> Double.compare(b.depth, a.depth));
        return out;
    }
    private static double[] sub(double[] a, double[] b) { return new double[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]}; }
    private static double[] cross(double[] a, double[] b) { return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]}; }
    private static int shade(int c, double k) {
        int rr = (int) Math.min(255, ((c >> 16) & 255) * k), g = (int) Math.min(255, ((c >> 8) & 255) * k), b = (int) Math.min(255, (c & 255) * k);
        return (c & 0xFF000000) | rr << 16 | g << 8 | b;
    }
}
