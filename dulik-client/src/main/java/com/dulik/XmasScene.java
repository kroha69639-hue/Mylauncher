package com.dulik;

import java.util.HashMap;
import java.util.Map;

/**
 * Загрузка: чёрный экран, к нам по льду бежит дед мороз с подарками, поскальзывается, подарки разлетаются,
 * один золотой рассыпается и из него выпадает наш значок, камера приближается к нему и появляется надпись.
 * Все детали запекаются один раз (XmasArt), потом только рисуются (не лагает).
 */
final class XmasScene {
    private int W, H, accent; private double gy, iceY, h, gs, S0, SMAX; private boolean ready;
    private LoadArt.Sprite bg, txt, flake0, flake1, flake2, star;
    private final LoadArt.Sprite[] santa = new LoadArt.Sprite[8], santaF = new LoadArt.Sprite[8];
    private final Map<Integer, LoadArt.Sprite> gifts = new HashMap<>(), giftsF = new HashMap<>();
    private final LoadArt.Sprite[] conf = new LoadArt.Sprite[4 * 12]; private LoadArt.Sprite glowBig, glowSmall;
    private final Map<Integer, LoadArt.Sprite> logos = new HashMap<>(); private int[] tx0 = new int[12], tx1 = new int[12];
    String nick = "Player"; private String lastNick; private LoadArt.Sprite hello, year; private final LoadArt.Sprite[] hi = new LoadArt.Sprite[12];
    private static final double INTRO = 3.6;
    private int budget, warm; private double lag; private boolean first = true; private LoadArt.Sprite[] dots = new LoadArt.Sprite[4];

    private static final double T_RUN = 0.7, T_SLIP = 2.3, V = 0.30, G = 2.7;
    private static final int NG = 4;

    // --- состояние симуляции подарков
    private final double[] gx = new double[NG], gyy = new double[NG], gvx = new double[NG], gvy = new double[NG], ga = new double[NG], gw = new double[NG], gt0 = new double[NG], gRest = new double[NG];
    private final boolean[] landed = new boolean[NG]; private double simT = -1; double tBurst = 6, goldX; private double santaSlideX0;

    private static double ease(double x) { x = Math.max(0, Math.min(1, x)); return x * x * (3 - 2 * x); }
    private static double clamp(double x) { return Math.max(0, Math.min(1, x)); }
    private static double frac(double v) { return v - Math.floor(v); }

    boolean ok() { return ready; }

    private boolean failed;
    void init(int W, int H, int accent) {
        if (failed) return;
        if (ready && W == this.W && H == this.H && accent == this.accent) return;
        long t0 = System.nanoTime();
        this.W = W; this.H = H; this.accent = accent; ready = false; logos.clear(); warm = 0; gifts.clear(); giftsF.clear();
        iceY = H * 0.66; gy = H * 0.84; h = H * 0.36; gs = H * 0.06; S0 = H * 0.40; SMAX = H * 0.95;
        try {
            bg = XmasArt.background(W, H, iceY, 7);
            for (int i = 0; i < 8; i++) { santa[i] = XmasArt.santa(h, i); santaF[i] = XmasArt.flipV(santa[i]); }
            for (int c = 0; c < 5; c++) for (int a = 0; a < 24; a++) { if (c == 4 && a != 0) continue; gifts.put(c * 100 + a, XmasArt.gift(gs, c, a * 15.0, 0)); }
            for (int a = 0; a < 24; a++) gifts.put(900 + a, XmasArt.gift(gs, 4, a * 15.0, 2));   // крышка золотого
            gifts.put(800, XmasArt.gift(gs, 4, 0, 1));                                             // золотой без крышки
            for (Map.Entry<Integer, LoadArt.Sprite> e : gifts.entrySet()) giftsF.put(e.getKey(), XmasArt.flipV(e.getValue()));
            int[] cc = {0xFF5A6E, 0x3DDC84, 0x4F8CFF, 0xFFD84D};
            for (int c = 0; c < 4; c++) for (int a = 0; a < 12; a++) conf[c * 12 + a] = XmasArt.confetti(cc[c], a * Math.PI / 12, gs * 0.16, gs * 0.08);
            glowBig = XmasArt.glow(H * 0.3, 0xFFD36A, 0.85); glowSmall = XmasArt.glow(H * 0.09, 0xFFFFFF, 0.9); star = XmasArt.star(h * 0.045, 0xFFE27A);
            flake0 = LoadArt.dot(1.2 + H / 900.0, 0xFFFFFFFF); flake1 = LoadArt.dot(2.0 + H / 700.0, 0xFFFFFFFF); flake2 = LoadArt.dot(3.0 + H / 500.0, 0xFFFFFFFF);
            for (int i = 0; i < 4; i++) dots[i] = LoadArt.dot(2 + i * 2.2, i == 3 ? accent : 0xFFFFFFFF);
            double u = Math.max(4, Math.min(W, H) * 0.0125); txt = LoadArt.text(u, accent, tx0, tx1);
            for (int i = 0; i < 12; i++) hi[i] = XmasArt.santaSit(H * 0.55, i, 12);
            year = XmasArt.label("2027!", H * 0.20, 0xFFE9A8, accent);
            lastNick = null;
            ready = true; plan();
        } catch (Throwable t) { ready = false; failed = true; }
        if (first) { first = false; lag = (System.nanoTime() - t0) / 1e9; }
    }

    /** Один раз прогоняет физику, чтобы знать, когда и где золотой подарок остановится. */
    private void plan() {
        simT = -1; double t = T_SLIP; while (t < T_SLIP + 6) { t += 1 / 60.0; step(t); }
        double rest = gRest[NG - 1] > 0 ? gRest[NG - 1] : T_SLIP + 2.2; goldX = gx[NG - 1]; tBurst = rest + 0.45; simT = -1;
    }

    private double santaX(double t) {
        if (t < T_SLIP) return -0.20 * W + V * W * (t - T_RUN);
        double x0 = -0.20 * W + V * W * (T_SLIP - T_RUN), tau = t - T_SLIP; return x0 + V * W / 1.0 * (1 - Math.exp(-1.0 * tau));
    }
    private double stackBottom() { return gy - 0.56 * h; }

    private void launch() {
        double sx = -0.20 * W + V * W * (T_SLIP - T_RUN), v = V * W; double[] kx = {0.45, 0.7, 0.85, 0.95}, ky = {-0.5, -0.65, -0.8, -0.8}, w = {260, -340, 220, 0};
        for (int i = 0; i < NG; i++) {
            gx[i] = sx + 0.31 * h; gyy[i] = stackBottom() - gs * (i + 0.5); gvx[i] = v * kx[i]; gvy[i] = ky[i] * H; ga[i] = 0; gw[i] = w[i]; landed[i] = false; gt0[i] = -1; gRest[i] = -1;
        }
    }

    private void step(double t) {
        if (simT < 0 || t < simT) { launch(); simT = T_SLIP; }
        double dt = 1 / 120.0;
        while (simT + dt <= t) {
            simT += dt;
            for (int i = 0; i < NG; i++) {
                if (gRest[i] > 0) continue;
                gvy[i] += G * H * dt; gx[i] += gvx[i] * dt; gyy[i] += gvy[i] * dt; ga[i] += gw[i] * dt;
                double ang = Math.toRadians(ga[i] * (gt0[i] < 0 ? 1 : Math.max(0, 1 - (simT - gt0[i]) / 0.55)));
                double ground = gy - 0.5 * gs * (Math.abs(Math.cos(ang)) + Math.abs(Math.sin(ang)));
                if (gyy[i] >= ground) {
                    gyy[i] = ground; if (gt0[i] < 0) gt0[i] = simT;
                    if (Math.abs(gvy[i]) > 0.22 * H) { gvy[i] = -gvy[i] * 0.32; gw[i] *= 0.4; } else { gvy[i] = 0; }
                    gvx[i] *= Math.exp(-2.1 * dt * 3);
                    if (gvy[i] == 0 && Math.abs(gvx[i]) < 0.02 * W && simT - gt0[i] > 0.3) { gRest[i] = simT; gvx[i] = 0; }
                }
            }
        }
    }
    private double giftAngle(int i, double t) { return gt0[i] < 0 ? ga[i] : ga[i] * Math.max(0, 1 - (simT - gt0[i]) / 0.55); }

    private LoadArt.Sprite logo(double S) {
        int lvl = (int) Math.round(Math.log(Math.max(S, 4) / (S0 * 0.3)) / Math.log(1.07));
        LoadArt.Sprite sp = logos.get(lvl);
        if (sp == null) {
            if (budget <= 0) { for (int d = 1; d < 40 && sp == null; d++) { sp = logos.get(lvl - d); if (sp == null) sp = logos.get(lvl + d); } if (sp != null) return sp; }
            budget--; sp = XmasArt.logo(S0 * 0.3 * Math.pow(1.07, lvl), accent); logos.put(lvl, sp);
        }
        return sp;
    }

    private void both(LoadScene.Sink k, LoadArt.Sprite a, LoadArt.Sprite f, double x, double y, double al) {
        if (al <= 0.004) return;
        k.img(a, (int) Math.round(x), (int) Math.round(y), al);
        if (f != null) k.img(f, (int) Math.round(x), (int) Math.round(2 * gy - (y + a.h)), al * 0.2);
    }
    private void gift(LoadScene.Sink k, int c, double ang, double cx, double cy, double al, int part) {
        int a = (int) Math.round(((ang % 360) + 360) % 360 / 15.0) % 24; int key = part == 2 ? 900 + a : part == 1 ? 800 : c * 100 + (c == 4 ? 0 : a);
        LoadArt.Sprite sp = gifts.get(key), f = giftsF.get(key); if (sp == null) return;
        both(k, sp, f, cx - sp.w / 2.0, cy - sp.h / 2.0, al);
    }

    void frame(LoadScene.Sink k, double t0, int s, double exit) {
        if (!ready) return;
        budget = 1; double tl0 = Math.max(0, t0 - lag), t = tl0 - INTRO;
        if (!nick.equals(lastNick)) { try { hello = XmasArt.label("Привет, " + nick + "!", H * 0.075, 0xFFFFFF, 0x6FA8FF); } catch (Throwable e) { hello = null; } lastNick = nick; }
        // фон: из чёрного
        k.img(bg, 0, 0, ease((tl0 - 0.15) / 1.1));
        double bgFade = 1 - 0.78 * ease((t - (tBurst + 2.2)) / 1.2);
        if (bgFade < 1) k.fill(0, 0, W, H, ((int) ((1 - bgFade) * 235) << 24));
        // звёзды
        for (int i = 0; i < 40; i++) {
            double fx = frac(Math.sin(i * 12.9898) * 43758.5453), fy = frac(Math.sin(i * 78.233) * 24634.6345) * 0.62, tw = 0.5 + 0.5 * Math.sin(t * (0.9 + fx * 2.4) + i * 1.7);
            k.img(dots[i % 2 == 0 ? 0 : 1], (int) (fx * W) - dots[0].w / 2, (int) (fy * H) - dots[0].h / 2, 0.30 * tw * ease((tl0 - 0.5) / 1.5));
        }
        // подготовка запекания значка заранее (по одному размеру за кадр)
        if (tl0 > 0.35 && budget > 0) { double need = S0 * 0.3 * Math.pow(1.07, warm); if (need <= SMAX) { logo(need); warm++; } }
        double sceneA = 1 - ease((t - (tBurst + 1.9)) / 0.9);
        if (sceneA > 0.003 && t > 0.3) scene(k, t, sceneA);
        double zoom = ease((t - (tBurst + 1.9)) / 1.9), x, y, S;
        // значок
        double tl = t - tBurst;
        if (tl > 0.05 && t > 0) {
            double rest = gy - S0 * 0.5 * 0.68 * 0.0; double hexH = 0.34 * 2;
            double rS0 = S0 * 0.82;                         // размер на льду
            double a, sc; double bx = goldX, by = gy - gs * 0.5;
            double ground = gy - 0.34 * rS0 * 1.0;           // центр значка на льду
            double top = by - 0.40 * H;
            if (tl < 0.55) { double u = ease(tl / 0.55); a = by - 0.1 * gs + (top - by) * u; sc = 0.35 + 0.65 * u; }
            else if (tl < 1.0) { double u = (tl - 0.55) / 0.45; a = top + (ground - top) * u * u; sc = 1; }
            else { double u = (tl - 1.0) / 0.35; a = ground - Math.abs(Math.sin(u * Math.PI * 2.0)) * H * 0.03 * Math.exp(-u * 2.2); sc = 1; }
            x = bx; y = a; S = rS0 * sc;
            double zx = W * 0.5, zy = H * 0.42, zS = Math.min(W, H) * 0.64;
            x = x + (zx - x) * zoom; y = y + (zy - y) * zoom; S = S + (zS - S) * zoom; S *= 1 + 0.45 * exit * exit; S = Math.min(S, SMAX);
            double al = ease(tl / 0.12) * (1 - exit * exit);
            LoadArt.Sprite sp = logo(S);
            double pulse = 1 + 0.015 * Math.sin(t * 2.4) * zoom;
            k.img(sp, (int) Math.round(x - sp.w / 2.0 * pulse * 0 - sp.w / 2.0), (int) Math.round(y - sp.h / 2.0), al);
            if (zoom < 0.98) { LoadArt.Sprite rf = null; }
            // текст
            for (int i = 0; i < LoadArt.G.length; i++) {
                double ta = ease((t - (tBurst + 3.3) - i * 0.07) / 0.5) * (1 - exit * exit); if (ta <= 0.01) continue;
                int lift = (int) ((1 - ta) * Math.max(4, H * 0.03) - exit * H * 0.08);
                int px = (int) (W * 0.5 - txt.w / 2.0) + tx0[i], py = (int) (zy + zS * 0.5 + H * 0.03) - txt.h / 2 + lift + (int) (zS * 0.12);
                sub(k, txt, tx0[i], tx1[i], px, py, ta);
            }
        }
        // снег
        for (int i = 0; i < 80; i++) {
            double fx = frac(Math.sin(i * 91.7) * 1e4), sp = 0.04 + 0.09 * frac(Math.sin(i * 17.3) * 1e3), z = frac(Math.sin(i * 5.7) * 1e2);
            double px = (fx * W + Math.sin(t * (0.5 + z) + i) * W * 0.012) % W, py = ((t * sp * (0.6 + z) + frac(Math.sin(i * 3.1) * 1e3)) % 1.0) * H;
            LoadArt.Sprite d = z < 0.5 ? flake0 : z < 0.85 ? flake1 : flake2;
            k.img(d, (int) px - d.w / 2, (int) py - d.h / 2, (0.35 + 0.5 * z) * ease((tl0 - 0.8) / 1.0));
        }
        if (tl0 < INTRO + 0.1) intro(k, tl0);
    }

    /** Начало: «Привет, ник!», улыбающийся дед мороз машет рукой, «2027!» и салют. */
    private void intro(LoadScene.Sink k, double t) {
        double A = 1 - ease((t - (INTRO - 0.7)) / 0.7); if (A <= 0.004) return;
        LoadArt.Sprite sp = hi[(int) (t * 9) % 12];
        double sx = W * 0.5, top = H * 0.30;
        both(k, sp, null, sx - sp.w / 2.0, top, ease((t - 0.2) / 0.5) * A);
        double ha = ease((t - 0.5) / 0.5) * A;
        if (hello != null && ha > 0.01) k.img(hello, (int) (W * 0.5 - hello.w / 2.0), (int) (H * 0.07 + (1 - ha) * H * 0.02), ha);
        double ya = ease((t - 1.2) / 0.5) * A, pop = 1 + 0.06 * Math.exp(-(t - 1.2) * 4) * Math.sin((t - 1.2) * 16);
        if (year != null && ya > 0.01) k.img(year, (int) (W * 0.5 - year.w / 2.0), (int) (H * 0.11 - (pop - 1) * H * 0.3), ya);
        // салют: три залпа вокруг надписи
        double[][] sh = {{1.3, 0.22, 0.2}, {1.7, 0.78, 0.22}, {2.1, 0.5, 0.12}};
        for (int s = 0; s < sh.length; s++) {
            double u = t - sh[s][0]; if (u < 0 || u > 1.3) continue;
            double cx = sh[s][1] * W, cy = sh[s][2] * H;
            for (int i = 0; i < 18; i++) {
                double ang = i * Math.PI * 2 / 18 + s, sp2 = (0.12 + 0.05 * frac(Math.sin(i * 7.3 + s) * 1e3)) * H, ex = cx + Math.cos(ang) * sp2 * u, ey = cy + Math.sin(ang) * sp2 * u + 0.25 * H * u * u;
                LoadArt.Sprite c = conf[((s + i) % 4) * 12 + (int) ((u * 12 + i) % 12)];
                k.img(c, (int) ex - c.w / 2, (int) ey - c.h / 2, (1 - u / 1.3) * A);
            }
            if (u < 0.2) k.img(glowSmall, (int) (cx - glowSmall.w / 2.0), (int) (cy - glowSmall.h / 2.0), (1 - u / 0.2) * A);
        }
    }

    private void scene(LoadScene.Sink k, double t, double A) {
        double sx = santaX(Math.max(t, 0)), tau = t - T_SLIP;
        // ---- дед мороз
        if (t > T_RUN - 0.3) {
            int pose; int prev = -1; double f = 1;
            if (t < T_SLIP) pose = (int) (t * 9.5) % 4;
            else if (tau < 0.20) { pose = 4; prev = (int) (t * 9.5) % 4; f = ease(tau / 0.06); }
            else if (tau < 0.42) { pose = 5; prev = 4; f = ease((tau - 0.20) / 0.08); }
            else if (tau < 0.66) { pose = 6; prev = 5; f = ease((tau - 0.42) / 0.08); }
            else { pose = 7; prev = 6; f = ease((tau - 0.66) / 0.10); }
            double rise = 0;
            if (tau > 0 && tau < 0.66) rise = Math.sin(clamp(tau / 0.66) * Math.PI) * 0.0;
            if (prev >= 0 && f < 1) { LoadArt.Sprite p = santa[prev]; both(k, p, santaF[prev], sx - p.w / 2.0, gy - 0.82 * p.h - rise, A); }
            LoadArt.Sprite sp = santa[pose]; both(k, sp, santaF[pose], sx - sp.w / 2.0, gy - 0.82 * sp.h - rise, A * (prev >= 0 ? f : 1));
            // кружатся звёзды над головой
            if (tau > 0.8 && t < tBurst + 1.5) {
                double hx = sx - 0.40 * h, hy = gy - 0.24 * h, fa = ease((tau - 0.8) / 0.3) * (1 - ease((t - tBurst) / 1.2));
                for (int i = 0; i < 3; i++) { double a = t * 4.5 + i * 2.094; k.img(star, (int) (hx + Math.cos(a) * h * 0.13) - star.w / 2, (int) (hy - h * 0.20 + Math.sin(a) * h * 0.04) - star.h / 2, fa * A * (0.6 + 0.4 * Math.sin(a))); }
            }
        }
        // ---- подарки
        if (t < T_SLIP) {
            double bob = Math.sin(t * 19) * 0.006 * h, sway = Math.sin(t * 9.5) * 0.004 * h; int[] cols = {0, 1, 2, 4};
            for (int i = 0; i < NG; i++) gift(k, cols[i], 0, sx + 0.31 * h + sway * (i + 1), stackBottom() - gs * (i + 0.5) + bob * (1 + i * 0.2), A, 0);
        } else {
            step(t); int[] cols = {0, 1, 2, 4};
            for (int i = 0; i < NG; i++) {
                if (i == NG - 1 && t >= tBurst) continue;
                gift(k, cols[i], giftAngle(i, t), gx[i], gyy[i], A, 0);
            }
        }
        // ---- взрыв золотого подарка
        double tl = t - tBurst;
        if (tl > -0.02 && tl < 5) {
            double gxp = goldX, gyp = gy - gs * 0.5;
            gift(k, 4, 0, gxp, gyp, A, 1);
            double fl = Math.max(0, 1 - tl / 0.25); if (fl > 0) k.fill(0, 0, W, H, ((int) (fl * fl * 55) << 24) | 0xFFF0C8);
            double ga2 = Math.max(0, 1 - tl / 1.6) * A; if (ga2 > 0) k.img(glowBig, (int) (gxp - glowBig.w / 2.0), (int) (gyp - glowBig.h / 2.0 - gs * 0.4), ga2 * (0.6 + 0.4 * Math.sin(tl * 14)));
            if (tl > 0 && tl < 0.25) k.img(glowSmall, (int) (gxp - glowSmall.w / 2.0), (int) (gyp - glowSmall.h / 2.0), (1 - tl / 0.25) * A);
            // крышка
            if (tl > 0 && tl < 1.6) {
                double lx = gxp + 0.09 * W * (1 - Math.exp(-2.2 * tl)), vy0 = -1.25 * H, ly = gyp - gs * 0.35 + vy0 * tl + 0.5 * G * H * tl * tl;
                double ang = 540 * tl; LoadArt.Sprite lid = gifts.get(900 + (int) Math.round(((ang % 360) / 15.0)) % 24);
                if (lid != null && ly < gy + gs) k.img(lid, (int) (lx - lid.w / 2.0), (int) (ly - lid.h / 2.0), (1 - ease((tl - 1.1) / 0.5)) * A);
            }
            // конфетти и искры
            if (tl > 0) for (int i = 0; i < 46; i++) {
                double r1 = frac(Math.sin(i * 12.9898 + 1) * 43758.5453), r2 = frac(Math.sin(i * 78.233 + 2) * 24634.6345), r3 = frac(Math.sin(i * 39.3 + 3) * 9154.3);
                double ang = -Math.PI / 2 + (r1 - 0.5) * 2.1, spd = (0.35 + 0.75 * r2) * H, ex = gxp + Math.cos(ang) * spd * tl, ey = gyp - gs * 0.3 + Math.sin(ang) * spd * tl + 0.5 * 1.5 * G * H * tl * tl;
                double al = (1 - ease((tl - 1.2 - r3 * 0.8) / 0.8)) * A; if (al <= 0.01 || ey > gy + 2) continue;
                if (i % 3 == 0) { LoadArt.Sprite d = dots[i % 3 == 0 ? 1 + (i / 3) % 3 : 0]; k.img(d, (int) ex - d.w / 2, (int) ey - d.h / 2, al * 0.8); }
                else { LoadArt.Sprite c = conf[(i % 4) * 12 + (int) ((tl * 14 + i) % 12)]; k.img(c, (int) ex - c.w / 2, (int) ey - c.h / 2, al); }
            }
        }
    }

    private final Map<Integer, LoadArt.Sprite> subs = new HashMap<>();
    private void sub(LoadScene.Sink k, LoadArt.Sprite src, int a, int b, int x, int y, double alpha) {
        int key = a * 31 + b; LoadArt.Sprite sp = subs.get(key);
        if (sp == null || sp.h != src.h) { sp = new LoadArt.Sprite(b - a, src.h); for (int yy = 0; yy < src.h; yy++) System.arraycopy(src.px, yy * src.w + a, sp.px, yy * sp.w, b - a); subs.put(key, sp); }
        k.img(sp, x, y, alpha);
    }
}
