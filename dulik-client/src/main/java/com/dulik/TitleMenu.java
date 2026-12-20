package com.dulik;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.Random;

/** Главное меню: тёмный фон, светящаяся звезда с глазами (слегка качается от ветра), падающий снег, панель с кнопками. */
public class TitleMenu extends Screen {
    private static final String[] BTN = {"singleplayer", "multiplayer", "client menu"};
    private static final int N = 90;
    private final float[] sx = new float[N], sy = new float[N], sv = new float[N], ss = new float[N], sp = new float[N];
    private final Random rnd = new Random(7);
    private long last = System.nanoTime(); private double time;
    private final int[][] hits = new int[6][4];

    public TitleMenu() {
        super(Component.literal("Dulik Client"));
        for (int i = 0; i < N; i++) respawn(i, true);
    }

    private void respawn(int i, boolean anywhere) {
        sx[i] = rnd.nextFloat(); sy[i] = anywhere ? rnd.nextFloat() : -0.02f;
        sv[i] = 0.04f + rnd.nextFloat() * 0.07f; ss[i] = 1 + rnd.nextInt(3); sp[i] = rnd.nextFloat() * 6.28f;
    }

    /** Заливка многоугольника построчно (чётно-нечётное правило). */
    private static void poly(GuiGraphics g, double[] px, double[] py, int c) {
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

    /** Мягкая пятиконечная звезда: полярная кривая r(θ). */
    private static void star(GuiGraphics g, double cx, double cy, double R, double rot, int c) {
        int M = 100; double[] px = new double[M], py = new double[M];
        for (int i = 0; i < M; i++) {
            double th = i * Math.PI * 2 / M, cs = Math.cos(5 * (th - rot) );
            double r = R * (0.42 + 0.58 * Math.pow((cs + 1) / 2, 0.75));
            px[i] = cx + Math.sin(th) * r; py[i] = cy - Math.cos(th) * r;
        }
        poly(g, px, py, c);
    }

    @Override public void render(GuiGraphics g, int mx, int my, float dt) {
        long now = System.nanoTime(); double d = Math.min(0.1, (now - last) / 1e9); last = now; time += d;
        final int acc = Theme.acc();
        g.fillGradient(0, 0, width, height, 0xFF2B2B30, 0xFF0A0A0C);

        int cx = width / 2, cy = Math.max(44, height / 5 + 8);
        double R = Math.max(26, Math.min(width, height) * 0.095);
        // ветер: слабое качание звезды и порывы, действующие и на снег
        double gust = Math.sin(time * 0.7) * 0.6 + Math.sin(time * 1.9 + 1.3) * 0.4;
        double sway = gust * 0.09, bob = Math.sin(time * 1.4) * 2.2;
        double sx0 = cx + gust * 3.0, sy0 = cy + bob;

        // свечение
        for (int i = 9; i >= 1; i--) star(g, sx0, sy0, R + i * 5.5, sway, ((int) (10 + (10 - i) * 1.6) << 24) | 0xFFFFFF);
        star(g, sx0, sy0, R * 1.08, sway, 0x55FFFFFF);
        star(g, sx0, sy0, R, sway, 0xFFFFFFFF);
        // глаза, моргание изредка
        boolean blink = (time % 4.3) < 0.12;
        int ey = (int) (sy0 + R * 0.02), eh = blink ? 2 : (int) (R * 0.42), ew = Math.max(4, (int) (R * 0.13));
        int ex = (int) (R * 0.24), off = (int) (gust * 1.5);
        Draw.rr(g, (int) sx0 - ex - ew / 2 + off, ey - eh / 2 + (blink ? 6 : 0), ew, eh, ew / 2, 0xFF2A2A30);
        Draw.rr(g, (int) sx0 + ex - ew / 2 + off, ey - eh / 2 + (blink ? 6 : 0), ew, eh, ew / 2, 0xFF2A2A30);

        // снег
        for (int i = 0; i < N; i++) {
            sy[i] += sv[i] * (float) d; sx[i] += (float) ((gust * 0.035 + Math.sin(time * 0.9 + sp[i]) * 0.012) * d);
            if (sy[i] > 1.02f) respawn(i, false);
            if (sx[i] > 1.02f) sx[i] -= 1.04f; if (sx[i] < -0.02f) sx[i] += 1.04f;
            int x = (int) (sx[i] * width), y = (int) (sy[i] * height), a = 90 + (int) (ss[i] * 55);
            int c = (Math.min(255, a) << 24) | 0xFFFFFF; int s = (int) ss[i];
            g.fill(x, y, x + s, y + s, c);
            if (s >= 2) { g.fill(x - 1, y, x, y + s, c & 0x66FFFFFF | 0x66000000); g.fill(x + s, y, x + s + 1, y + s, c & 0x66FFFFFF | 0x66000000); }
        }

        // панель
        int pw = 118, bh = 17, gap = 5, ph = 30 + 3 * (bh + gap) + (bh + gap) + 8;
        int px = cx - pw / 2, py = (int) Math.max(cy + R + 40, height * 0.42);
        Draw.rr(g, px - 1, py - 1, pw + 2, ph + 2, 5, acc & 0x00FFFFFF | 0x99000000);
        Draw.rr(g, px, py, pw, ph, 5, 0xEE17141F);
        String t = "Dulik Client"; Draw.text(g, t, cx - Draw.tw(t) / 2, py + 8, 0xFFE9E9F2);
        int by = py + 24;
        for (int i = 0; i < BTN.length; i++) { button(g, px + 10, by, pw - 20, bh, BTN[i], mx, my, i); by += bh + gap; }
        int hw = (pw - 25) / 2;
        button(g, px + 10, by, hw, bh, "options", mx, my, 3);
        button(g, px + 15 + hw, by, hw, bh, "exit", mx, my, 4);

        String v = "Minecraft 1.21.11"; Draw.text(g, v, 6, height - 12, 0x88FFFFFF);
    }

    private void button(GuiGraphics g, int x, int y, int w, int h, String s, int mx, int my, int idx) {
        hits[idx] = new int[]{x, y, w, h};
        boolean hov = Draw.in(mx, my, x, y, w, h);
        Draw.rr(g, x, y, w, h, 4, hov ? 0xFF2B2538 : 0xFF1B1824);
        if (hov) g.fill(x + 4, y + h - 2, x + w - 4, y + h - 1, Theme.acc());
        Draw.text(g, s, x + w / 2 - Draw.tw(s) / 2, y + 5, hov ? 0xFFFFFFFF : 0xFFC4C0D2);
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
