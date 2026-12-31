package com.dulik;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

/** Общие функции рисования: скруглённые прямоугольники и текст своим шрифтом. */
final class Draw {
    static final Style UI = Style.EMPTY.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath("dulik", "ui")));
    private Draw() {}

    static Component t(String s) { return Component.literal(s).withStyle(UI); }
    static void text(GuiGraphics g, String s, int x, int y, int c) { g.drawString(Minecraft.getInstance().font, t(s), x, y, c, false); }
    static int tw(String s) { return Minecraft.getInstance().font.width(t(s)); }
    static boolean in(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }

    static int gs() { return Math.max(1, (int) Math.round(Minecraft.getInstance().getWindow().getGuiScale())); }
    static int mix(int a, int b, double f) { int r = (int) (((a >> 16) & 255) * (1 - f) + ((b >> 16) & 255) * f), gg = (int) (((a >> 8) & 255) * (1 - f) + ((b >> 8) & 255) * f), bl = (int) ((a & 255) * (1 - f) + (b & 255) * f); return (r << 16) | (gg << 8) | bl; }
    static int mulA(int c, double f) { int a = (int) Math.round(((c >>> 24) & 255) * Math.max(0, Math.min(1, f))); return (a << 24) | (c & 0xFFFFFF); }

    /** Быстрый скруглённый прямоугольник без сглаживания (3 заливки) — для строк и мелких деталей. */
    static void rrf(GuiGraphics g, int x, int y, int w, int h, int r, int c) {
        if (w < 5 || h < 5 || r < 2) { g.fill(x, y, x + w, y + h, c); return; }
        g.fill(x + 2, y, x + w - 2, y + h, c); g.fill(x + 1, y + 1, x + w - 1, y + h - 1, c); g.fill(x, y + 2, x + w, y + h - 2, c);
    }

    /** Скруглённый прямоугольник в GUI-координатах, но рисуется в физических пикселях экрана со сглаженными углами. */
    static void rr(GuiGraphics g, int x, int y, int w, int h, int r, int c) {
        int s = gs();
        g.pose().pushMatrix(); g.pose().scale(1f / s, 1f / s);
        rrPx(g, x * s, y * s, w * s, h * s, r * s, c);
        g.pose().popMatrix();
    }

    /** Сглаженный скруглённый прямоугольник; координаты в физических пикселях (pose уже уменьшен на 1/gs). */
    static void rrPx(GuiGraphics g, int x, int y, int w, int h, int r, int c) {
        r = Math.min(r, Math.min(w, h) / 2);
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5, e = r - Math.sqrt(Math.max(0, r * r - dy * dy));
            int d = (int) Math.floor(e); double frac = e - d; int col = mulA(c, 1 - frac);
            for (int row : new int[]{y + i, y + h - 1 - i}) {
                if (x + d + 1 < x + w - d - 1) g.fill(x + d + 1, row, x + w - d - 1, row + 1, c);
                if (frac < 0.995) { g.fill(x + d, row, x + d + 1, row + 1, col); g.fill(x + w - d - 1, row, x + w - d, row + 1, col); }
            }
        }
        g.fill(x, y + r, x + w, y + h - r, c);
    }

    /** Сглаженный круг в физических пикселях. */
    static void discPx(GuiGraphics g, double cx, double cy, double r, int c) {
        for (int py = (int) Math.floor(cy - r); py <= (int) Math.ceil(cy + r); py++) {
            double dy = py + 0.5 - cy; if (Math.abs(dy) >= r) continue;
            double hw = Math.sqrt(r * r - dy * dy), x0 = cx - hw, x1 = cx + hw;
            int cc = mulA(c, Math.min(1, r - Math.abs(dy) + 0.5));
            int ix0 = (int) Math.ceil(x0), ix1 = (int) Math.floor(x1);
            if (ix1 > ix0) g.fill(ix0, py, ix1, py + 1, cc);
            if (ix0 - x0 > 0.03) g.fill(ix0 - 1, py, ix0, py + 1, mulA(cc, ix0 - x0));
            if (x1 - ix1 > 0.03 && ix1 >= ix0) g.fill(ix1, py, ix1 + 1, py + 1, mulA(cc, x1 - ix1));
        }
    }

    /** Многоугольник с точным покрытием пикселей (4 подстроки на строку): края без «лесенки». Физические пиксели. */
    static void polyAA(GuiGraphics g, double[] px, double[] py, int c) {
        int n = px.length; double minY = 1e9, maxY = -1e9, minX = 1e9, maxX = -1e9;
        for (int i = 0; i < n; i++) { minY = Math.min(minY, py[i]); maxY = Math.max(maxY, py[i]); minX = Math.min(minX, px[i]); maxX = Math.max(maxX, px[i]); }
        int ox = (int) Math.floor(minX) - 1, wd = (int) Math.ceil(maxX) - ox + 2; float[] cov = new float[wd]; double[] xs = new double[n];
        for (int y = (int) Math.floor(minY); y <= (int) Math.ceil(maxY); y++) {
            java.util.Arrays.fill(cov, 0f);
            for (int sub = 0; sub < 4; sub++) {
                double yy = y + (sub + 0.5) / 4; int k = 0;
                for (int i = 0; i < n; i++) {
                    int j = (i + 1) % n;
                    if ((py[i] <= yy && py[j] > yy) || (py[j] <= yy && py[i] > yy)) xs[k++] = px[i] + (yy - py[i]) / (py[j] - py[i]) * (px[j] - px[i]);
                }
                java.util.Arrays.sort(xs, 0, k);
                for (int q = 0; q + 1 < k; q += 2) {
                    double a = xs[q], b = xs[q + 1];
                    for (int ix = (int) Math.floor(a); ix <= (int) Math.floor(b) && ix - ox < wd; ix++) {
                        double ov = Math.min(b, ix + 1) - Math.max(a, ix);
                        if (ov > 0) cov[ix - ox] += (float) ov * 0.25f;
                    }
                }
            }
            int run = -1;
            for (int i = 0; i <= wd; i++) {
                float v = i < wd ? cov[i] : 0f;
                boolean full = v >= 0.995f;
                if (full && run < 0) run = i;
                if (!full && run >= 0) { g.fill(ox + run, y, ox + i, y + 1, c); run = -1; }
                if (!full && v > 0.01f) g.fill(ox + i, y, ox + i + 1, y + 1, mulA(c, v));
            }
        }
    }
}
