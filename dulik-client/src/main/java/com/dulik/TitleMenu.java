package com.dulik;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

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
    private final int[][] hits = new int[5][4]; private int[] acctHit = new int[4], cfgHit = new int[4], aiHit = new int[4]; private final float[] hv = new float[5];

    public TitleMenu() {
        super(Component.literal("Dulik Client"));
        for (int i = 0; i < N; i++) respawn(i, true);
    }

    private void respawn(int i, boolean anywhere) {
        sx[i] = rnd.nextFloat(); sy[i] = anywhere ? rnd.nextFloat() : -0.02f;
        sv[i] = 0.04f + rnd.nextFloat() * 0.07f; ss[i] = 1 + rnd.nextInt(3); sp[i] = rnd.nextFloat() * 6.28f;
    }

    // ---- текстуры звезды и снега: рисуются один раз, потом выводятся одним вызовом (быстро)
    private static final int FR = 7; private static final double STEP = 0.03;
    private static final Identifier[] STAR_ID = new Identifier[FR]; private static DynamicTexture[] starTex = new DynamicTexture[FR]; private static int starN = -1, starCount;
    private static final Identifier[] DOT_ID = new Identifier[3]; private static DynamicTexture[] dotTex = new DynamicTexture[3]; private static final int[] dotN = new int[3]; private static int dotGs = -1;

    private static DynamicTexture make(Identifier id, int n, int[] argb) {
        NativeImage img = new NativeImage(n, n, true);
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) img.setPixel(x, y, argb[y * n + x]);
        DynamicTexture t = new DynamicTexture(() -> id.toString(), img);
        Minecraft.getInstance().getTextureManager().register(id, t); t.upload(); return t;
    }

    private static void ensureTextures(double Rp, int gs) {
        int n = 2 * (int) Math.ceil(Rp * 2.25);
        if (n != starN) {
            for (DynamicTexture t : starTex) if (t != null) t.close();
            starCount++;
            for (int i = 0; i < FR; i++) {
                STAR_ID[i] = Identifier.fromNamespaceAndPath("dulik", "star" + starCount + "_" + i);
                starTex[i] = make(STAR_ID[i], n, StarArt.star(n, Rp, (i - FR / 2) * STEP));
            }
            starN = n;
        }
        if (gs != dotGs) {
            for (DynamicTexture t : dotTex) if (t != null) t.close();
            for (int k = 0; k < 3; k++) {
                double r = (0.55 + 0.45 * (k + 1)) * gs * 0.75; int m = (int) Math.ceil(r * 1.9 * 2) + 2; dotN[k] = m;
                DOT_ID[k] = Identifier.fromNamespaceAndPath("dulik", "dot" + starCount + "_" + k + "_" + gs);
                dotTex[k] = make(DOT_ID[k], m, StarArt.dot(m, r));
            }
            dotGs = gs;
        }
    }

    @Override public void render(GuiGraphics g, int mx, int my, float dt) {
        long now = System.nanoTime(); double d = Math.min(0.1, (now - last) / 1e9); last = now; time += d;
        final int acc = Theme.acc(), s = Draw.gs();
        if (!MenuBg.draw(g, width, height, 1.0)) g.fillGradient(0, 0, width, height, 0xFF2B2B30, 0xFF0A0A0C);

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
        ensureTextures(Rp, s);
        for (int i = 0; i < 46; i++) {
            double fx = frac(Math.sin(i * 12.9898) * 43758.5453), fy = frac(Math.sin(i * 78.233) * 24634.6345), tw = 0.5 + 0.5 * Math.sin(time * (0.8 + fx * 2.2) + i * 1.9);
            int m0 = dotN[0]; g.blit(RenderPipelines.GUI_TEXTURED, DOT_ID[i % 5 == 0 ? 1 : 0], (int) (fx * width * s) - m0 / 2, (int) (fy * height * s * 0.8) - m0 / 2, 0f, 0f, m0, m0, m0, m0, ((int) (40 + 150 * tw * tw) << 24) | 0xFFFFFF);
        }
        double cyc = 7.5, ph0 = (time % cyc) / 1.2;
        if (ph0 < 1) {
            double bx = width * (0.12 + 0.6 * frac(Math.floor(time / cyc) * 0.37)), by0 = height * (0.04 + 0.12 * frac(Math.floor(time / cyc) * 0.61));
            for (int q = 0; q < 14; q++) {
                double u = ph0 - q * 0.012; if (u < 0) continue; double xx = bx + u * width * 0.3, yy = by0 + u * height * 0.14; int m1 = dotN[q < 2 ? 1 : 0];
                g.blit(RenderPipelines.GUI_TEXTURED, DOT_ID[q < 2 ? 1 : 0], (int) (xx * s) - m1 / 2, (int) (yy * s) - m1 / 2, 0f, 0f, m1, m1, m1, m1, ((int) (230 * (1 - q / 14.0) * (1 - ph0 * 0.6)) << 24) | 0xFFFFFF);
            }
        }
        int fi = Math.max(0, Math.min(FR - 1, (int) Math.round(sway / STEP) + FR / 2));
        g.blit(RenderPipelines.GUI_TEXTURED, STAR_ID[fi], (int) Math.round(cxp) - starN / 2, (int) Math.round(cyp) - starN / 2, 0f, 0f, starN, starN, starN, starN);
        // глаза
        int eh = blink ? 3 * s / 2 : (int) (Rp * 0.42), ew = Math.max(5, (int) (Rp * 0.13)), exo = (int) (Rp * 0.24), off = (int) (gust * 1.5 * s);
        int ey = (int) (cyp + Rp * 0.02) - eh / 2 + (blink ? (int) (Rp * 0.2) : 0) + (int) (Math.max(-1, Math.min(1, (my - sy0) / (height * 0.35))) * Rp * 0.05);
        Draw.rrPx(g, (int) cxp - exo - ew / 2 + off, ey, ew, eh, ew / 2, 0xFF2A2A30);
        Draw.rrPx(g, (int) cxp + exo - ew / 2 + off, ey, ew, eh, ew / 2, 0xFF2A2A30);
        // снег
        for (int i = 0; i < N; i++) {
            sy[i] += sv[i] * (float) d; sx[i] += (float) ((gust * 0.035 + Math.sin(time * 0.9 + sp[i]) * 0.012) * d);
            if (sy[i] > 1.02f) respawn(i, false);
            if (sx[i] > 1.02f) sx[i] -= 1.04f; if (sx[i] < -0.02f) sx[i] += 1.04f;
            int k = (int) ss[i] - 1, m = dotN[k], a = Math.min(255, 110 + (int) (ss[i] * 48));
            g.blit(RenderPipelines.GUI_TEXTURED, DOT_ID[k], (int) (sx[i] * width * s) - m / 2, (int) (sy[i] * height * s) - m / 2, 0f, 0f, m, m, m, m, (a << 24) | 0xFFFFFF);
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
            hv[i] += ((hov ? 1f : 0f) - hv[i]) * (float) Math.min(1, d * 12); float hp = hv[i];
            int cc = 0xFF000000 | ((int) (0x1B + (0x2B - 0x1B) * hp) << 16) | ((int) (0x18 + (0x25 - 0x18) * hp) << 8) | (int) (0x24 + (0x38 - 0x24) * hp);
            Draw.rrPx(g, (r[0] - (int) (hp * 2)) * s, r[1] * s, (r[2] + (int) (hp * 4)) * s, r[3] * s, 4 * s, cc);
            if (hp > 0.02f) { int uw = (int) ((r[2] - 8) * s * hp), ux = (r[0] + r[2] / 2) * s - uw / 2; g.fill(ux, (r[1] + r[3]) * s - s, ux + uw, (r[1] + r[3]) * s, acc); }
        }
        SantaSit.draw(g, (px + pw - 30) * s, py * s, (int) (38 * s), time);
        g.pose().popMatrix();

        // ---- текст (GUI-координаты, чёткий шрифт)
        String t = "Dulik Client"; Draw.text(g, t, cx - Draw.tw(t) / 2, py + 8, 0xFFE9E9F2);
        for (int i = 0; i < 5; i++) {
            int[] r = rect[i]; boolean hov = Draw.in(mx, my, r[0], r[1], r[2], r[3]);
            Draw.text(g, labels[i], r[0] + r[2] / 2 - Draw.tw(labels[i]) / 2, r[1] + 5, hov ? 0xFFFFFFFF : 0xFFC4C0D2);
        }
        Draw.text(g, "Minecraft 1.21.11", 6, height - 12, 0x88FFFFFF);
        // аккаунт (правый верхний угол)
        String an = "аккаунт: " + Account.name(); int aw = Draw.tw(an) + 14, ax = width - aw - 6;
        acctHit = new int[]{ax, 6, aw, 17};
        String cn = "конфиги"; int cw = Draw.tw(cn) + 14, cx2 = ax - cw - 4; cfgHit = new int[]{cx2, 6, cw, 17}; boolean ch = Draw.in(mx, my, cx2, 6, cw, 17);
        boolean ah = Draw.in(mx, my, ax, 6, aw, 17);
        String an2 = "AI"; int aw2 = Draw.tw(an2) + 14, ax2 = cx2 - aw2 - 4; aiHit = new int[]{ax2, 6, aw2, 17}; boolean aih = Draw.in(mx, my, ax2, 6, aw2, 17);
        g.pose().pushMatrix(); g.pose().scale(1f / s, 1f / s);
        Draw.rrPx(g, ax * s, 6 * s, aw * s, 17 * s, 4 * s, ah ? 0xEE2B2538 : 0xCC17141F);
        Draw.rrPx(g, cx2 * s, 6 * s, cw * s, 17 * s, 4 * s, ch ? 0xEE2B2538 : 0xCC17141F);
        Draw.rrPx(g, ax2 * s, 6 * s, aw2 * s, 17 * s, 4 * s, aih ? 0xEE2B2538 : 0xCC17141F);
        g.pose().popMatrix();
        Draw.text(g, an, ax + 7, 11, ah ? 0xFFFFFFFF : 0xFFC4C0D2);
        Draw.text(g, cn, cx2 + 7, 11, ch ? 0xFFFFFFFF : 0xFFC4C0D2);
        Draw.text(g, an2, ax2 + 7, 11, aih ? 0xFFFFFFFF : acc);
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        if (e.button() != 0 || minecraft == null) return super.mouseClicked(e, dbl);
        if (aiHit[2] > 0 && Draw.in(e.x(), e.y(), aiHit[0], aiHit[1], aiHit[2], aiHit[3])) { minecraft.setScreen(new AiScreen(this)); return true; }
        if (cfgHit[2] > 0 && Draw.in(e.x(), e.y(), cfgHit[0], cfgHit[1], cfgHit[2], cfgHit[3])) { minecraft.setScreen(new ConfigScreen(this)); return true; }
        if (Draw.in(e.x(), e.y(), acctHit[0], acctHit[1], acctHit[2], acctHit[3]) && acctHit[2] > 0) { minecraft.setScreen(new AccountScreen(this)); return true; }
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
    private static double frac(double v) { return v - Math.floor(v); }
    @Override public boolean shouldCloseOnEsc() { return false; }
    @Override public boolean isPauseScreen() { return false; }
}
