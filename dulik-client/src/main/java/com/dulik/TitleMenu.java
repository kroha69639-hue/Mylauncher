package com.dulik;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.Random;

/**
 * Главное меню: тёмный фон, светящаяся звезда с глазами (слегка качается от ветра), падающий снег, панель с кнопками.
 * Все фигуры рисуются в физических пикселях экрана со сглаживанием, поэтому не «пиксельные» при любом масштабе интерфейса.
 */
public class TitleMenu extends Screen {
    private static final String[] BTN = {"singleplayer", "multiplayer", "client menu"};
    private static final int N = 80;
    private final float[] sx = new float[N], sy = new float[N], sv = new float[N], ss = new float[N], sp = new float[N];
    private final Random rnd = new Random(7);
    private long last = System.nanoTime(); private double time;
    private final int[][] hits = new int[5][4];

    public TitleMenu() {
        super(Component.literal("Dulik Client"));
        for (int i = 0; i < N; i++) respawn(i, true);
    }

    private void respawn(int i, boolean anywhere) {
        sx[i] = rnd.nextFloat(); sy[i] = anywhere ? rnd.nextFloat() : -0.02f;
        sv[i] = 0.04f + rnd.nextFloat() * 0.07f; ss[i] = 1 + rnd.nextInt(3); sp[i] = rnd.nextFloat() * 6.28f;
    }

    /** Быстрая заливка без сглаживания (для мягких слабых ореолов). */
    private static void polyFast(GuiGraphics g, double[] px, double[] py, int c) {
        int n = px.length; double minY = 1e9, maxY = -1e9;
        for (double v : py) { minY = Math.min(minY, v); maxY = Math.max(maxY, v); }
        double[] xs = new double[n];
        for (int y = (int) Math.floor(minY); y <= (int) Math.ceil(maxY); y++) {
            double yy = y + 0.5; int k = 0;
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                if ((py[i] <= yy && py[j] > yy) || (py[j] <= yy && py[i] > yy)) xs[k++] = px[i] + (yy - py[i]) / (py[j] - py[i]) * (px[j] - px[i]);
            }
            java.util.Arrays.sort(xs, 0, k);
            for (int i = 0; i + 1 < k; i += 2) g.fill((int) Math.round(xs[i]), y, (int) Math.round(xs[i + 1]), y + 1, c);
        }
    }

    /** Контур мягкой пятиконечной звезды (полярная кривая). */
    private static double[][] starPts(double cx, double cy, double R, double rot, int m) {
        double[] px = new double[m], py = new double[m];
        for (int i = 0; i < m; i++) {
            double th = i * Math.PI * 2 / m, cs = Math.cos(5 * (th - rot));
            double r = R * (0.42 + 0.58 * Math.pow((cs + 1) / 2, 0.75));
            px[i] = cx + Math.sin(th) * r; py[i] = cy - Math.cos(th) * r;
        }
        return new double[][]{px, py};
    }

    @Override public void render(GuiGraphics g, int mx, int my, float dt) {
        long now = System.nanoTime(); double d = Math.min(0.1, (now - last) / 1e9); last = now; time += d;
        final int acc = Theme.acc(), s = Draw.gs();
        g.fillGradient(0, 0, width, height, 0xFF2B2B30, 0xFF0A0A0C);

        // ---- раскладка в GUI-координатах
        int cx = width / 2, cy = Math.max(44, height / 5 + 8);
        double R = Math.max(26, Math.min(width, height) * 0.095);
        int pw = 118, bh = 17, gap = 5, ph = 30 + 4 * (bh + gap) + 8;
        int px = cx - pw / 2, py = (int) Math.max(cy + R + 40, height * 0.42);
        // ветер
        double gust = Math.sin(time * 0.7) * 0.6 + Math.sin(time * 1.9 + 1.3) * 0.4;
        double sway = gust * 0.09, bob = Math.sin(time * 1.4) * 2.2;
        double sx0 = cx + gust * 3.0, sy0 = cy + bob;
        boolean blink = (time % 4.3) < 0.12;

        // ---- фигуры (физические пиксели)
        g.pose().pushMatrix(); g.pose().scale(1f / s, 1f / s);
        double Rp = R * s, cxp = sx0 * s, cyp = sy0 * s;
        for (int i = 8; i >= 1; i--) {
            double[][] h = starPts(cxp, cyp, Rp + i * 5.0 * s, sway, 90);
            polyFast(g, h[0], h[1], ((int) (7 + (9 - i) * 1.7) << 24) | 0xFFFFFF);
        }
        double[][] halo = starPts(cxp, cyp, Rp * 1.07, sway, 150); Draw.polyAA(g, halo[0], halo[1], 0x44FFFFFF);
        double[][] st = starPts(cxp, cyp, Rp, sway, 180); Draw.polyAA(g, st[0], st[1], 0xFFFFFFFF);
        // глаза
        int eh = blink ? 3 * s / 2 : (int) (Rp * 0.42), ew = Math.max(5, (int) (Rp * 0.13)), exo = (int) (Rp * 0.24), off = (int) (gust * 1.5 * s);
        int ey = (int) (cyp + Rp * 0.02) - eh / 2 + (blink ? (int) (Rp * 0.2) : 0);
        Draw.rrPx(g, (int) cxp - exo - ew / 2 + off, ey, ew, eh, ew / 2, 0xFF2A2A30);
        Draw.rrPx(g, (int) cxp + exo - ew / 2 + off, ey, ew, eh, ew / 2, 0xFF2A2A30);
        // снег
        for (int i = 0; i < N; i++) {
            sy[i] += sv[i] * (float) d; sx[i] += (float) ((gust * 0.035 + Math.sin(time * 0.9 + sp[i]) * 0.012) * d);
            if (sy[i] > 1.02f) respawn(i, false);
            if (sx[i] > 1.02f) sx[i] -= 1.04f; if (sx[i] < -0.02f) sx[i] += 1.04f;
            double fx = sx[i] * width * s, fy = sy[i] * height * s, r = (0.55 + 0.45 * ss[i]) * s * 0.75;
            int a = Math.min(255, 110 + (int) (ss[i] * 48));
            Draw.discPx(g, fx, fy, r * 1.9, (a / 7 << 24) | 0xFFFFFF);   // мягкий ореол
            Draw.discPx(g, fx, fy, r, (a << 24) | 0xFFFFFF);
        }
        // панель
        Draw.rrPx(g, (px - 1) * s, (py - 1) * s, (pw + 2) * s, (ph + 2) * s, 6 * s, acc & 0x00FFFFFF | 0x99000000);
        Draw.rrPx(g, px * s, py * s, pw * s, ph * s, 5 * s, 0xEE17141F);
        int by = py + 24;
        String[] labels = {BTN[0], BTN[1], BTN[2], "options", "exit"};
        int[][] rect = new int[5][];
        for (int i = 0; i < 3; i++) { rect[i] = new int[]{px + 10, by, pw - 20, bh}; by += bh + gap; }
        int hw = (pw - 25) / 2;
        rect[3] = new int[]{px + 10, by, hw, bh}; rect[4] = new int[]{px + 15 + hw, by, hw, bh};
        for (int i = 0; i < 5; i++) {
            int[] r = rect[i]; hits[i] = r; boolean hov = Draw.in(mx, my, r[0], r[1], r[2], r[3]);
            Draw.rrPx(g, r[0] * s, r[1] * s, r[2] * s, r[3] * s, 4 * s, hov ? 0xFF2B2538 : 0xFF1B1824);
            if (hov) g.fill((r[0] + 4) * s, (r[1] + r[3]) * s - s, (r[0] + r[2] - 4) * s, (r[1] + r[3]) * s, acc);
        }
        g.pose().popMatrix();

        // ---- текст (GUI-координаты, чёткий шрифт)
        String t = "Dulik Client"; Draw.text(g, t, cx - Draw.tw(t) / 2, py + 8, 0xFFE9E9F2);
        for (int i = 0; i < 5; i++) {
            int[] r = rect[i]; boolean hov = Draw.in(mx, my, r[0], r[1], r[2], r[3]);
            Draw.text(g, labels[i], r[0] + r[2] / 2 - Draw.tw(labels[i]) / 2, r[1] + 5, hov ? 0xFFFFFFFF : 0xFFC4C0D2);
        }
        Draw.text(g, "Minecraft 1.21.11", 6, height - 12, 0x88FFFFFF);
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        if (e.button() != 0 || minecraft == null) return super.mouseClicked(e, dbl);
        for (int i = 0; i < 5; i++) {
            int[] h = hits[i];
            if (h[2] > 0 && Draw.in(e.x(), e.y(), h[0], h[1], h[2], h[3])) {
                switch (i) {
                    case 0 -> minecraft.setScreen(new SelectWorldScreen(this));
                    case 1 -> minecraft.setScreen(new JoinMultiplayerScreen(this));
                    case 2 -> minecraft.setScreen(new DulikScreen());
                    case 3 -> minecraft.setScreen(new OptionsScreen(this, minecraft.options));
                    default -> minecraft.stop();
                }
                return true;
            }
        }
        return super.mouseClicked(e, dbl);
    }
    @Override public boolean shouldCloseOnEsc() { return false; }
    @Override public boolean isPauseScreen() { return false; }
}
