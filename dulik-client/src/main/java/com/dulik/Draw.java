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

    static void rr(GuiGraphics g, int x, int y, int w, int h, int r, int c) {
        r = Math.min(r, Math.min(w, h) / 2);
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5; int d = r - (int) Math.round(Math.sqrt(r * r - dy * dy));
            g.fill(x + d, y + i, x + w - d, y + i + 1, c); g.fill(x + d, y + h - i - 1, x + w - d, y + h - i, c);
        }
        g.fill(x, y + r, x + w, y + h - r, c);
    }
}
