package com.dulik;

import java.util.HashMap;
import java.util.Map;

/** Сцена загрузки (физические пиксели). Спрайты запекаются один раз и потом только рисуются, поэтому не лагает. */
final class LoadScene {
    interface Sink { void img(LoadArt.Sprite sp, int x, int y, double alpha); void fill(int x0, int y0, int x1, int y1, int argb); }

    private static final int[] COL = {0xFFE8935A, 0xFF4FA3F0, 0xFFB86AE8, 0xFF62D6A0, 0xFFE85A7A, 0xFFE8C45A};
    private static final int[] STY = {0, 1, 2, 3, 4, 5};
    private static final double[] RAD = {0.11, 0.145, 0.095, 0.12, 0.085, 0.10};
    private static final double[] ORB = {0.36, 0.52, 0.66, 0.80, 0.94, 1.08};
    private static final double[] A0 = {0.3, 2.2, 4.0, 5.3, 1.2, 3.1};
    private static final double[] SP = {0.9, -0.7, 0.55, -0.45, 0.38, -0.3};
    static final double T_GATHER = 3.0, T_MERGE = 4.2;
    private static final double LV = 0.9;   // шаг между запечёнными размерами

    private int W, H; private LoadArt.Sprite bg, txt; private int[] tx0 = new int[12], tx1 = new int[12];
    private final Map<Long, LoadArt.Sprite> cache = new HashMap<>(); private int budget;
    private LoadArt.Sprite[] dots = new LoadArt.Sprite[4]; private int coreCol;

    void init(int W, int H, int accent) {
        if (bg != null && W == this.W && H == this.H && accent == coreCol) return;
        this.W = W; this.H = H; coreCol = accent; cache.clear();
        bg = LoadArt.background(W, H, 11);
        double u = Math.max(4, Math.min(W, H) * 0.0125);
        txt = LoadArt.text(u, accent, tx0, tx1);
        for (int i = 0; i < 4; i++) dots[i] = LoadArt.dot(2 + i * 2.2, i == 3 ? accent : 0xFFFFFFFF);
    }

    private static double ease(double x) { x = Math.max(0, Math.min(1, x)); return x * x * (3 - 2 * x); }
    private static double back(double x) { x = Math.max(0, Math.min(1, x)); double c = 1.7; return 1 + (c + 1) * Math.pow(x - 1, 3) + c * Math.pow(x - 1, 2); }

    private LoadArt.Sprite planetSprite(int id, double r, int col, int style, boolean ring, int seed, double glowK) {
        int lvl = (int) Math.round(Math.log(Math.max(0.12, r) / 120.0) / Math.log(LV));
        long key = ((long) id << 32) | (lvl + 100);
        LoadArt.Sprite sp = cache.get(key);
        if (sp == null) {
            if (budget <= 0) { // нет бюджета: берём ближайший уже готовый размер
                for (int d = 1; d < 12 && sp == null; d++) { sp = cache.get(((long) id << 32) | (lvl + 100 + d)); if (sp == null) sp = cache.get(((long) id << 32) | (lvl + 100 - d)); }
                if (sp != null) return sp;
            }
            budget--; sp = LoadArt.planet(120.0 * Math.pow(LV, lvl), col, style, ring, seed, glowK); cache.put(key, sp);
        }
        return sp;
    }

    void frame(Sink k, double t, int s, double exit) {
        budget = 2;
        double U = Math.min(W, H) * 0.5, cx = W * 0.5, cy = H * 0.43;
        k.img(bg, 0, 0, ease(t / 0.9));
        // мерцание звёзд
        for (int i = 0; i < 26; i++) {
            double fx = frac(Math.sin(i * 12.9898) * 43758.5453), fy = frac(Math.sin(i * 78.233) * 24634.6345), tw = 0.5 + 0.5 * Math.sin(t * (0.9 + fx * 2.4) + i * 1.7);
            k.img(dots[0], (int) (fx * W) - dots[0].w / 2, (int) (fy * H) - dots[0].h / 2, 0.16 * tw * ease(t / 1.2));
        }
        double gather = ease((t - T_GATHER) / (T_MERGE - T_GATHER)), pull = gather * gather * gather;
        if (t < T_MERGE) {
            for (int i = 0; i < 6; i++) {
                double ap = back((t - (0.3 + 0.38 * i)) / 0.75); if (ap <= 0.02) continue;
                double ang = A0[i] + SP[i] * t + SP[i] * 4 * gather * gather * gather, o = ORB[i] * U * 0.9 * (1 - pull) * (0.35 + 0.65 * Math.min(1, ap));
                double r = RAD[i] * U * ap * (1 - 0.5 * gather), op = Math.min(1, ap * 1.3);
                for (int q = 6; q >= 1; q--) {
                    double ta = ang - Math.signum(SP[i]) * q * 0.05 * (1 + 3 * gather); LoadArt.Sprite d = dots[Math.min(3, (int) (r / 14))];
                    k.img(d, (int) (cx + Math.cos(ta) * o) - d.w / 2, (int) (cy + Math.sin(ta) * o * 0.62) - d.h / 2, 0.30 * (1 - q / 7.0) * op * (i == 3 ? 0.8 : 1));
                }
                LoadArt.Sprite p = planetSprite(i, r, COL[i], STY[i], i == 2 || i == 5, i * 17 + 3, 0.5);
                k.img(p, (int) (cx + Math.cos(ang) * o) - p.w / 2, (int) (cy + Math.sin(ang) * o * 0.62) - p.h / 2, op);
            }
        }
        double tm = t - T_MERGE;
        if (tm > -0.8 && tm < 0.0) { budget = 2; planetSprite(9, U * 0.22 * 0.6, 0, 0, true, 5, 0.9); } // прогрев спрайтов итоговой планеты
        if (tm > 0) {
            double flash = Math.max(0, 1 - tm / 0.7);
            if (flash > 0) k.fill(0, 0, W, H, ((int) (flash * flash * 70) << 24) | 0xE8E4FF);
            // искры
            for (int i = 0; i < 28; i++) {
                double a = i * 2.399 + 0.4, sp = 0.35 + frac(Math.sin(i * 91.7) * 1e3) * 0.9, d = U * sp * (1 - Math.exp(-tm * 2.2)) * 1.0, fa = Math.max(0, 1 - tm / 1.6);
                LoadArt.Sprite dd = dots[(i % 3)]; k.img(dd, (int) (cx + Math.cos(a) * d) - dd.w / 2, (int) (cy + Math.sin(a) * d) - dd.h / 2, 0.8 * fa * fa);
            }
            double Rc = U * 0.22 * back(tm / 0.9) * (1 + 0.012 * Math.sin(t * 2.2)) * (1 + 0.7 * exit * exit);
            LoadArt.Sprite core = planetSprite(9, Rc, mix(coreCol, 0xFFB86AE8, 0.35), 2, true, 5, 0.9);
            k.img(core, (int) cx - core.w / 2, (int) cy - core.h / 2, Math.min(1, tm / 0.25));
            for (int i = 0; i < LoadArt.G.length; i++) {
                double a = ease((tm - 0.65 - i * 0.07) / 0.5); if (a <= 0.01) continue;
                int lift = (int) ((1 - a) * Math.max(4, U * 0.03) - exit * U * 0.10);
                int x = (int) (cx - txt.w / 2.0) + tx0[i], y = (int) (cy + U * 0.22 * (1 + 0.7 * exit * exit) + U * 0.36) - txt.h / 2 + lift;
                sub(k, txt, tx0[i], tx1[i], x, y, a);
            }
        }
    }
    // отрисовка части спрайта по x: делаем через временный подспрайт (кэшируем)
    private final Map<Integer, LoadArt.Sprite> subs = new HashMap<>();
    private void sub(Sink k, LoadArt.Sprite src, int a, int b, int x, int y, double alpha) {
        int key = a * 31 + b; LoadArt.Sprite sp = subs.get(key);
        if (sp == null || sp.h != src.h) { sp = new LoadArt.Sprite(b - a, src.h); for (int yy = 0; yy < src.h; yy++) System.arraycopy(src.px, yy * src.w + a, sp.px, yy * sp.w, b - a); subs.put(key, sp); }
        k.img(sp, x, y, alpha);
    }
    private static int mix(int a, int b, double t) { int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t), g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t), bb = (int) ((a & 255) * (1 - t) + (b & 255) * t); return 0xFF000000 | r << 16 | g << 8 | bb; }
    private static double frac(double v) { return v - Math.floor(v); }
}
