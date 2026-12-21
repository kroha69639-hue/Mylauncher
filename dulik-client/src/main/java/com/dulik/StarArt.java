package com.dulik;

/** Рисует звезду с мягким свечением и снежинку в массив ARGB один раз: потом это выводится одной текстурой (быстро). Без зависимостей от игры. */
final class StarArt {
    private StarArt() {}

    /** Расстояние от точки (y вверх) до пятиконечной звезды: tip — радиус до кончика, rf — «жирность» (меньше — тоньше лучи). */
    private static double sdStar5(double px, double py, double r, double rf) {
        final double k1x = 0.809016994375, k1y = -0.587785252292, k2x = -k1x, k2y = k1y;
        px = Math.abs(px);
        double t = 2.0 * Math.max(k1x * px + k1y * py, 0.0); px -= t * k1x; py -= t * k1y;
        t = 2.0 * Math.max(k2x * px + k2y * py, 0.0); px -= t * k2x; py -= t * k2y;
        px = Math.abs(px); py -= r;
        double bax = rf * (-k1y) - 0.0, bay = rf * k1x - 1.0;
        double h = Math.max(0.0, Math.min(r, (px * bax + py * bay) / (bax * bax + bay * bay)));
        double dx = px - bax * h, dy = py - bay * h;
        return Math.hypot(dx, dy) * Math.signum(py * bax - px * bay);
    }

    /** Квадрат n×n: звезда со скруглёнными концами (внешний радиус R px), повёрнутая на rot радиан, и свечение вокруг неё. */
    static int[] star(int n, double R, double rot) {
        int[] px = new int[n * n]; double c = n / 2.0, rad = R * 0.17, r0 = R - rad, sigma = R * 0.30, maxR = n / 2.0, cr = Math.cos(rot), sr = Math.sin(rot);
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
            double dx = x + 0.5 - c, dy = c - (y + 0.5), dist = Math.hypot(dx, dy);
            if (dist > maxR) continue;
            double qx = dx * cr + dy * sr, qy = -dx * sr + dy * cr;           // поворот звезды
            double d = sdStar5(qx, qy, r0, 0.62) - rad;
            double star = Math.max(0, Math.min(1, 0.5 - d));
            double glow = (d > 0 ? Math.exp(-d / sigma) : 1.0) * 0.34 * Math.max(0, Math.min(1, (maxR - dist) / (maxR * 0.18)));
            double a = star + glow * (1 - star);
            px[y * n + x] = ((int) Math.round(a * 255) << 24) | 0xFFFFFF;
        }
        return px;
    }

    /** Мягкая круглая точка (снежинка): плотное ядро радиуса r и тонкий ореол. */
    static int[] dot(int n, double r) {
        int[] px = new int[n * n]; double c = n / 2.0;
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
            double dist = Math.hypot(x + 0.5 - c, y + 0.5 - c);
            double core = Math.max(0, Math.min(1, r + 0.5 - dist));
            double halo = dist > r ? 0.16 * Math.exp(-(dist - r) / (r * 0.7)) : 0.16;
            double a = Math.min(1, core + halo * (1 - core)) * Math.max(0, Math.min(1, (c - dist) / Math.max(1, c * 0.25)));
            px[y * n + x] = ((int) Math.round(a * 255) << 24) | 0xFFFFFF;
        }
        return px;
    }
}
