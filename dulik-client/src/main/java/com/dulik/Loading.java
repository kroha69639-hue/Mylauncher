package com.dulik;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/** Экран загрузки поверх стандартного: сцена из LoadScene, спрайты превращаются в текстуры один раз. */
public final class Loading {
    private Loading() {}
    private static long start = -1, lastCall; private static final XmasScene SCENE = new XmasScene(); private static final LoadScene OLD = new LoadScene(); private static int counter;
    private static final int[] FULL = {0xFF14111C};

    private static final class Tex { Identifier id; DynamicTexture t; }

    public static void draw(GuiGraphics g, long fadeOutStart) {
        final double exit = fadeOutStart < 0 ? 0 : Math.max(0, Math.min(1, (net.minecraft.util.Util.getMillis() - fadeOutStart) / 1000.0));
        final double fade = 1 - exit * exit * exit * exit;
        long now = System.nanoTime();
        if (start < 0 || now - lastCall > 1_500_000_000L) start = now;
        lastCall = now;
        double t = (now - start) / 1e9;
        final int s = Draw.gs(), W = g.guiWidth() * s, H = g.guiHeight() * s;
        if (true) { EyeLoad.draw(g, t, fade, exit, Theme.acc()); return; }
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), Draw.mulA(0xFF050509, fade));
        try { SCENE.nick = Minecraft.getInstance().getUser().getName(); } catch (Throwable ignored) {}
        SCENE.init(W, H, Theme.acc() | 0xFF000000); final boolean xm = SCENE.ok(); if (!xm) OLD.init(W, H, Theme.acc() | 0xFF000000);
        g.pose().pushMatrix(); g.pose().scale(1f / s, 1f / s);
        LoadScene.Sink sink = new LoadScene.Sink() {
            @Override public void img(LoadArt.Sprite sp, int x, int y, double a) {
                a *= fade; if (a <= 0.004) return;
                Tex tx = (Tex) sp.tex;
                if (tx == null) {
                    tx = new Tex(); tx.id = Identifier.fromNamespaceAndPath("dulik", "ld" + (counter++));
                    NativeImage img = new NativeImage(sp.w, sp.h, true);
                    for (int yy = 0; yy < sp.h; yy++) for (int xx = 0; xx < sp.w; xx++) img.setPixel(xx, yy, sp.px[yy * sp.w + xx]);
                    final Identifier id = tx.id; tx.t = new DynamicTexture(() -> id.toString(), img);
                    Minecraft.getInstance().getTextureManager().register(tx.id, tx.t); tx.t.upload(); sp.tex = tx;
                }
                int al = (int) Math.round(Math.min(1, a) * 255);
                g.blit(RenderPipelines.GUI_TEXTURED, tx.id, x, y, 0f, 0f, sp.w, sp.h, sp.w, sp.h, (al << 24) | 0xFFFFFF);
            }
            @Override public void fill(int x0, int y0, int x1, int y1, int argb) { g.fill(x0, y0, x1, y1, Draw.mulA(argb, fade)); }
        };
        if (xm) SCENE.frame(sink, t, s, exit); else OLD.frame(sink, t, s, exit);
        g.pose().popMatrix();
    }
}
