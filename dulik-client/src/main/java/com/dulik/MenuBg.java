package com.dulik;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/** Зимняя ночь для фона меню: запекается Java2D в фоновом потоке (меню не подвисает), потом рисуется одной текстурой. */
final class MenuBg {
    private MenuBg() {}
    private static volatile LoadArt.Sprite baked; private static volatile int bakedW, bakedH; private static int wantW, wantH, texW, texH, n;
    private static Identifier id; private static DynamicTexture tex; private static boolean busy, failed;

    static boolean draw(GuiGraphics g, int width, int height, double alpha) {
        if (failed) return false;
        final int s = Draw.gs(), W = width * s, H = height * s;
        if (!busy && (W != wantW || H != wantH)) {
            wantW = W; wantH = H; busy = true;
            Thread th = new Thread(() -> {
                try { System.setProperty("java.awt.headless", "true"); LoadArt.Sprite sp = XmasArt.background(W, H, H * 0.74, 11); bakedW = W; bakedH = H; baked = sp; }
                catch (Throwable t) { failed = true; }
                busy = false;
            }, "dulik-menubg"); th.setDaemon(true); th.start();
        }
        LoadArt.Sprite sp = baked;
        if (sp != null && (texW != sp.w || texH != sp.h || tex == null)) {
            try {
                NativeImage img = new NativeImage(sp.w, sp.h, true);
                for (int y = 0; y < sp.h; y++) for (int x = 0; x < sp.w; x++) img.setPixel(x, y, sp.px[y * sp.w + x]);
                Identifier nid = Identifier.fromNamespaceAndPath("dulik", "menubg" + (n++)); final Identifier fid = nid;
                DynamicTexture nt = new DynamicTexture(() -> fid.toString(), img); Minecraft.getInstance().getTextureManager().register(nid, nt); nt.upload();
                if (id != null) Minecraft.getInstance().getTextureManager().release(id);
                id = nid; tex = nt; texW = sp.w; texH = sp.h;
            } catch (Throwable t) { failed = true; return false; }
        }
        if (tex == null) return false;
        g.pose().pushMatrix(); g.pose().scale(1f / s, 1f / s);
        int al = (int) Math.round(Math.max(0, Math.min(1, alpha)) * 255);
        g.blit(RenderPipelines.GUI_TEXTURED, id, 0, 0, 0f, 0f, texW, texH, texW, texH, (al << 24) | 0xFFFFFF);
        g.pose().popMatrix();
        // лёгкий снег поверх
        double t = System.nanoTime() / 1e9;
        for (int i = 0; i < 40; i++) {
            double fx = frac(Math.sin(i * 91.7) * 1e4), sp2 = 0.03 + 0.06 * frac(Math.sin(i * 17.3) * 1e3), z = frac(Math.sin(i * 5.7) * 1e2);
            int px = (int) ((fx * width + Math.sin(t * (0.4 + z) + i) * 4) % width), py = (int) (((t * sp2 * (0.6 + z) + frac(Math.sin(i * 3.1) * 1e3)) % 1.0) * height);
            int a = (int) ((60 + 120 * z) * alpha); g.fill(px, py, px + 1 + (z > 0.7 ? 1 : 0), py + 1 + (z > 0.7 ? 1 : 0), (a << 24) | 0xFFFFFF);
        }
        return true;
    }
    private static double frac(double v) { return v - Math.floor(v); }
}
