package com.xsize;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

/** Фон «падающие символы» в читерском стиле. Ничего не хранит: всё считается по времени. */
public final class MatrixRain {

    public static final Style UI_FONT = Style.EMPTY.withFont(
            new FontDescription.Resource(Identifier.fromNamespaceAndPath("xsize", "ui")));

    private static final String CHARS = "0123456789XSIZEРОСТЛМНКБЖЯФ<>/+=*%01";
    private static Component[] cache;

    private MatrixRain() {}

    private static long mix(long x) {
        x ^= x >>> 33; x *= 0xff51afd7ed558ccdL;
        x ^= x >>> 33; x *= 0xc4ceb9fe1a85ec53L;
        x ^= x >>> 33;
        return x & Long.MAX_VALUE;
    }

    /** alpha — общая прозрачность 0..1. */
    public static void draw(GuiGraphics g, Font font, int w, int h, float alpha) {
        if (cache == null) {
            cache = new Component[CHARS.length()];
            for (int i = 0; i < cache.length; i++) {
                cache[i] = Component.literal(String.valueOf(CHARS.charAt(i))).withStyle(UI_FONT);
            }
        }
        double t = System.nanoTime() / 1e9;
        int cell = 13, trail = 13;
        int cols = w / cell + 1, rows = h / cell + 1;
        int period = rows + trail * 2;
        for (int c = 0; c < cols; c++) {
            long seed = mix(c * 7919L + 17);
            double speed = 4 + (seed % 700) / 100.0;                 // строк в секунду
            double offset = ((seed >> 12) % 1000) / 1000.0 * period;
            double head = (t * speed + offset) % period - trail;
            for (int k = 0; k < trail; k++) {
                int row = (int) Math.floor(head) - k;
                if (row < 0 || row >= rows) continue;
                float fade = 1f - k / (float) trail;
                int a = (int) (255 * alpha * fade * fade);
                if (a < 12) continue;                                  // совсем прозрачное не рисуем
                int idx = (int) (mix(c * 131L + row * 7919L + (long) (t * 1.5 + c)) % cache.length);
                int rgb = k == 0 ? 0xE8F8FF : (k < 3 ? 0x6FE6FF : 0xA66DFF);
                g.drawString(font, cache[idx], c * cell + 2, row * cell, (a << 24) | rgb, false);
            }
        }
    }
}
