package com.dulik;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/** Сидящий дед мороз (машет рукой, качает ногами) и маленький значок клиента. Запекаются один раз под размер экрана. Всё в физических пикселях. */
final class SantaSit {
    private SantaSit() {}
    private static final int FR = 36;
    private static final Identifier[] ID = new Identifier[FR]; private static DynamicTexture[] TEX = new DynamicTexture[FR];
    private static int curH = -1, w, h, count; private static boolean failed;
    private static Identifier logoId; private static DynamicTexture logoTex; private static int logoS = -1;

    private static DynamicTexture make(Identifier id, LoadArt.Sprite sp) {
        NativeImage img = new NativeImage(sp.w, sp.h, true);
        for (int y = 0; y < sp.h; y++) for (int x = 0; x < sp.w; x++) img.setPixel(x, y, sp.px[y * sp.w + x]);
        DynamicTexture t = new DynamicTexture(() -> id.toString(), img);
        Minecraft.getInstance().getTextureManager().register(id, t); t.upload(); return t;
    }

    /** Нарисовать: seat — точка, на которой он сидит (физические пиксели), hp — рост в пикселях. */
    static void draw(GuiGraphics g, int seatX, int seatY, int hp, double time) {
        if (failed) return;
        try {
            hp = Math.max(16, (hp + 4) / 8 * 8);
            if (hp != curH) {
                for (DynamicTexture t : TEX) if (t != null) t.close();
                count++;
                for (int i = 0; i < FR; i++) { LoadArt.Sprite sp = XmasArt.santaSit(hp, i, FR); w = sp.w; h = sp.h; ID[i] = Identifier.fromNamespaceAndPath("dulik", "sit" + count + "_" + i); TEX[i] = make(ID[i], sp); }
                curH = hp;
            }
            int f = (int) (time * 12) % FR;
            g.blit(RenderPipelines.GUI_TEXTURED, ID[f], seatX - w / 2, seatY - (int) (h * 0.6), 0f, 0f, w, h, w, h);
        } catch (Throwable t) { failed = true; }
    }

    /** Значок клиента (шестиугольник с D) по центру (cx, cy), размер квадрата sp (физические пиксели). */
    static void logo(GuiGraphics g, int cx, int cy, int sp) {
        if (failed) return;
        sp = Math.max(16, (sp + 3) / 6 * 6);
        try {
            if (sp != logoS) {
                if (logoTex != null) logoTex.close();
                logoId = Identifier.fromNamespaceAndPath("dulik", "logo_small" + (++count)); logoTex = make(logoId, XmasArt.logo(sp, Theme.acc() | 0xFF000000)); logoS = sp;
            }
            g.blit(RenderPipelines.GUI_TEXTURED, logoId, cx - sp / 2, cy - sp / 2, 0f, 0f, sp, sp, sp, sp);
        } catch (Throwable t) { failed = true; }
    }
}
