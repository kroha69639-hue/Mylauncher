package com.dulik;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** Загрузка: чёрный фон и глаз, который следит за курсором. Всё рисуется кодом (без текстур), поэтому не лагает. */
final class EyeLoad {
    private EyeLoad() {}
    private static double ix, iy, lastMx = -1, lastMy = -1, idle, blinkAt = 2.5, blinkT = -1, pupil = 0.4; private static boolean inited;

    private static double ease(double x) { x = Math.max(0, Math.min(1, x)); return x * x * (3 - 2 * x); }

    static void draw(GuiGraphics g, double t, double fade, double exit, int acc) {
        Minecraft mc = Minecraft.getInstance();
        final int s = Draw.gs(), gw = g.guiWidth(), gh = g.guiHeight(), W = gw * s, H = gh * s;
        g.fill(0, 0, gw, gh, Draw.mulA(0xFF000000, fade));
        double cx = W / 2.0, cy = H * 0.42, Ew = Math.min(W * 0.46, H * 0.62), Eh = Ew * 0.40;

        // курсор в физических пикселях окна; если мышь не двигается — глаз сам «осматривается»
        double mx = cx, my = cy;
        try { var win = mc.getWindow(); mx = mc.mouseHandler.xpos() / Math.max(1.0, win.getScreenWidth()) * W; my = mc.mouseHandler.ypos() / Math.max(1.0, win.getScreenHeight()) * H; } catch (Throwable ignored) {}
        if (Math.abs(mx - lastMx) + Math.abs(my - lastMy) > 1.5) idle = 0; else idle += 1 / 60.0;
        lastMx = mx; lastMy = my;
        if (idle > 2.5) { mx = cx + Math.sin(t * 0.9) * Ew * 0.5; my = cy + Math.sin(t * 1.3 + 1) * Eh * 0.6; }
        double tx = (mx - cx) / (W * 0.5) * Ew * 0.30, ty = (my - cy) / (H * 0.5) * Eh * 0.55;
        double lim = Ew * 0.26, l = Math.hypot(tx / lim, ty / (Eh * 0.42)); if (l > 1) { tx /= l; ty /= l; }
        if (!inited) { ix = tx; iy = ty; inited = true; }
        ix += (tx - ix) * 0.18; iy += (ty - iy) * 0.18;
        double near = Math.max(0, 1 - Math.hypot(mx - cx, my - cy) / (W * 0.4)); pupil += ((0.30 + 0.16 * (1 - near)) - pupil) * 0.1;

        // моргание
        double open = ease((t - 0.3) / 0.9);
        if (t > blinkAt && blinkT < 0) blinkT = t;
        if (blinkT >= 0) { double u = (t - blinkT) / 0.22; if (u >= 1) { blinkT = -1; blinkAt = t + 2.2 + Util.RND.nextDouble() * 3.0; } else open *= Math.abs(u * 2 - 1) * 0.92 + 0.08; }
        open *= 1 - ease(exit * 1.2) * 0.98;
        if (open < 0.012) { drawText(g, t, fade, acc); return; }

        g.pose().pushMatrix(); g.pose().scale(1f / s, 1f / s);
        double a = fade;
        // мягкое свечение вокруг
        for (int i = 9; i >= 1; i--) Draw.discPx(g, cx, cy, Ew * (0.30 + i * 0.045), Draw.mulA((acc & 0x00FFFFFF) | 0xFF000000, a * 0.012 * (10 - i) * open));
        // парящие точки
        for (int i = 0; i < 36; i++) {
            double fx = frac(Math.sin(i * 12.9898) * 43758.5), sp = 0.012 + 0.03 * frac(Math.sin(i * 7.7) * 999.1), px = (fx * W + Math.sin(t * 0.3 + i) * 14), py = H - ((t * sp + frac(Math.sin(i * 3.3) * 777)) % 1.0) * H;
            double tw = 0.4 + 0.6 * Math.sin(t * 1.3 + i); Draw.discPx(g, px, py, s * (0.8 + 1.2 * (i % 3) / 2.0), Draw.mulA(0xFFFFFFFF, a * 0.18 * tw * tw * ease(t - 0.2)));
        }
        // форма века
        final int STEP = Math.max(2, s);
        int x0 = (int) (cx - Ew / 2), x1 = (int) (cx + Ew / 2);
        for (int x = x0; x < x1; x += STEP) {
            double u = (x + STEP / 2.0 - cx) / (Ew / 2), shape = Math.pow(Math.max(0, 1 - u * u), 0.85), up = Eh / 2 * shape * open * 1.05, dn = Eh / 2 * shape * open * 0.85;
            int yT = (int) (cy - up), yB = (int) (cy + dn); if (yB <= yT) continue;
            g.fill(x, yT, x + STEP, yB, Draw.mulA(0xFFE9EBF5, a));
            // радужка
            double irR = Eh * 0.50, dxI = (x + STEP / 2.0) - (cx + ix);
            if (Math.abs(dxI) < irR) {
                double h = Math.sqrt(irR * irR - dxI * dxI), y0i = Math.max(yT, cy + iy - h), y1i = Math.min(yB, cy + iy + h);
                if (y1i > y0i) {
                    g.fill(x, (int) y0i, x + STEP, (int) y1i, Draw.mulA(0xFF000000 | Draw.mix(acc, 0x101018, 0.55), a));
                    double r2 = irR * 0.84; if (Math.abs(dxI) < r2) { double h2 = Math.sqrt(r2 * r2 - dxI * dxI), a0 = Math.max(yT, cy + iy - h2), a1 = Math.min(yB, cy + iy + h2); if (a1 > a0) g.fill(x, (int) a0, x + STEP, (int) a1, Draw.mulA(0xFF000000 | acc, a)); }
                    double r3 = irR * pupil * 1.6; if (Math.abs(dxI) < r3) { double h3 = Math.sqrt(r3 * r3 - dxI * dxI), b0 = Math.max(yT, cy + iy - h3), b1 = Math.min(yB, cy + iy + h3); if (b1 > b0) g.fill(x, (int) b0, x + STEP, (int) b1, Draw.mulA(0xFF030308, a)); }
                }
            }
            // тень от верхнего века
            g.fill(x, yT, x + STEP, yT + Math.max(2, (int) (Eh * 0.07)), Draw.mulA(0x66000000, a));
        }
        // блики
        double hl = Eh * 0.10; if (open > 0.4) { Draw.discPx(g, cx + ix - Eh * 0.18, cy + iy - Eh * 0.20, hl, Draw.mulA(0xFFFFFFFF, a * 0.9 * open)); Draw.discPx(g, cx + ix + Eh * 0.14, cy + iy + Eh * 0.16, hl * 0.45, Draw.mulA(0xFFFFFFFF, a * 0.6 * open)); }
        // контур
        double[] pxu = new double[41], pyu = new double[41], pxd = new double[41], pyd = new double[41];
        for (int i = 0; i <= 40; i++) { double u = i / 20.0 - 1, sh = Math.pow(Math.max(0, 1 - u * u), 0.85); pxu[i] = pxd[i] = cx + u * Ew / 2; pyu[i] = cy - Eh / 2 * sh * open * 1.05; pyd[i] = cy + Eh / 2 * sh * open * 0.85; }
        for (int i = 0; i < 40; i++) { Vis.line(g, pxu[i], pyu[i], pxu[i + 1], pyu[i + 1], s * 2.2, Draw.mulA(0xFFFFFFFF, a * 0.85)); Vis.line(g, pxd[i], pyd[i], pxd[i + 1], pyd[i + 1], s * 1.6, Draw.mulA(0xFFFFFFFF, a * 0.55)); }
        g.pose().popMatrix();
        drawText(g, t, fade, acc);
    }

    private static void drawText(GuiGraphics g, double t, double fade, int acc) {
        final int gw = g.guiWidth(), gh = g.guiHeight();
        String title = "D U L I K   C L I E N T"; double ta = ease((t - 1.1) / 0.8) * fade;
        g.pose().pushMatrix(); float k = Math.max(1.4f, Math.min(2.6f, gw / 380f)); g.pose().translate(gw / 2f, gh * 0.72f); g.pose().scale(k, k);
        Draw.text(g, title, -Draw.tw(title) / 2, 0, Draw.mulA(0xFFFFFFFF, ta)); g.pose().popMatrix();
        // индикатор загрузки: бегущий блик
        int bw = (int) (gw * 0.26), bx = gw / 2 - bw / 2, by = (int) (gh * 0.72f + 20 * Math.max(1.4f, Math.min(2.6f, gw / 380f)) * 0.9);
        g.fill(bx, by, bx + bw, by + 1, Draw.mulA(0xFF2A2C3A, ta));
        double p = (t * 0.55) % 1.6 - 0.3; int sx = (int) (bx + bw * p), sw = (int) (bw * 0.25);
        int l0 = Math.max(bx, sx), r0 = Math.min(bx + bw, sx + sw); if (r0 > l0) g.fill(l0, by - 1, r0, by + 1, Draw.mulA(0xFF000000 | acc, ta));
        String nick = ""; try { nick = Minecraft.getInstance().getUser().getName(); } catch (Throwable ignored) {}
        String hi = "Привет, " + nick; Draw.text(g, hi, gw / 2 - Draw.tw(hi) / 2, by + 8, Draw.mulA(0xFF8A8DA6, ta * 0.9));
    }
    private static double frac(double v) { return v - Math.floor(v); }
}
