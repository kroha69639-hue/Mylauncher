package com.dulik;

import net.minecraft.client.gui.GuiGraphics;

/** Чёрный живой фон: медленные световые «занавесы» и плывущие огоньки. Только прямоугольники и градиенты, поэтому лёгкий. */
final class BlackBg {
    private BlackBg() {}
    static boolean draw(GuiGraphics g, int w, int h, double alpha) {
        double t = System.nanoTime() / 1e9; int acc = Theme.acc() & 0xFFFFFF;
        g.fill(0, 0, w, h, Draw.mulA(0xFF020205, alpha));
        int cw = Math.max(4, w / 120);
        for (int layer = 0; layer < 3; layer++) {
            int col = layer == 0 ? acc : layer == 1 ? Draw.mix(acc, 0x4F8CFF, 0.6) : Draw.mix(acc, 0xA96BFF, 0.7);
            double sp = 0.12 + layer * 0.05, amp = h * (0.07 + layer * 0.02), base = h * (0.30 + layer * 0.12);
            for (int x = 0; x < w; x += cw) {
                double u = x / (double) w, y = base + Math.sin(u * 5.0 + t * sp * 2 + layer) * amp + Math.sin(u * 11.0 - t * sp * 3.1) * amp * 0.35;
                double hh = h * (0.28 + 0.07 * Math.sin(u * 7 + t * 0.4 + layer * 2)), br = 0.5 + 0.5 * Math.sin(u * 3.5 - t * 0.25 + layer * 1.7);
                int a = (int) (alpha * (16 + 34 * br) * (layer == 0 ? 1 : 0.7));
                g.fillGradient(x, (int) y, x + cw, (int) (y + hh * 0.5), (col) | 0x00000000, ((a & 255) << 24) | col);
                g.fillGradient(x, (int) (y + hh * 0.5), x + cw, (int) (y + hh), ((a & 255) << 24) | col, col);
            }
        }
        // огоньки
        for (int i = 0; i < 70; i++) {
            double fx = frac(Math.sin(i * 12.9898) * 43758.5453), sp = 0.008 + 0.02 * frac(Math.sin(i * 7.7) * 999.1), z = frac(Math.sin(i * 3.3) * 777.7);
            double px = fx * w + Math.sin(t * 0.25 + i) * 6, py = h - ((t * sp + z) % 1.0) * h, tw = 0.35 + 0.65 * Math.sin(t * (0.6 + fx * 1.6) + i);
            int a = (int) (alpha * (30 + 110 * z) * tw * tw), sz = z > 0.8 ? 2 : 1;
            if (a > 3) g.fill((int) px, (int) py, (int) px + sz, (int) py + sz, ((a & 255) << 24) | (z > 0.6 ? 0xFFFFFF : acc));
        }
        // виньетка
        g.fillGradient(0, 0, w, (int) (h * 0.18), Draw.mulA(0xFF000000, alpha * 0.8), 0x00000000);
        g.fillGradient(0, (int) (h * 0.78), w, h, 0x00000000, Draw.mulA(0xFF000000, alpha * 0.9));
        return true;
    }
    private static double frac(double v) { return v - Math.floor(v); }
}
