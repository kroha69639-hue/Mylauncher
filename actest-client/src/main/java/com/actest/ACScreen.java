package com.actest;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/** Меню колонками-категориями. ЛКМ по модулю: вкл/выкл. ПКМ: настройки. Правый Shift закрывает меню. */
public class ACScreen extends Screen {
    private static final Style UI = Style.EMPTY.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath("actest", "ui")));
    private static final String[] CATS = {"Бой", "Движение", "Игрок", "Мир", "Визуал"};
    private int CW = 140; private static final int GAP = 6, HDR = 20, ROW = 16, SROW = 14;
    private static final int PANEL = 0xEC0D0D11, HEAD = 0xF2111116, LINE = 0xFF24242E, TXT = 0xFFE9E9F2, DIM = 0xFF7C7C8E, ACC = 0xFF8C6CFF, SUB = 0xFF16161C, HOV = 0xFF1C1C25;

    private static Module open;                       // модуль с раскрытыми настройками
    private final List<int[]> hitsMod = new ArrayList<>();   // x,y,w,h,индекс модуля
    private final List<int[]> hitsSet = new ArrayList<>();   // x,y,w,h,индекс настройки
    private Setting drag; private int dragX, dragW;
    private boolean rightWasDown = true;

    public ACScreen() { super(Component.literal("Dind Client")); }

    private Component t(String s) { return Component.literal(s).withStyle(UI); }
    private void text(GuiGraphics g, String s, int x, int y, int c) { g.drawString(font, t(s), x, y, c, false); }
    private int tw(String s) { return font.width(t(s)); }

    private static void rr(GuiGraphics g, int x, int y, int w, int h, int r, int c) {
        r = Math.min(r, Math.min(w, h) / 2);
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5; int d = r - (int) Math.round(Math.sqrt(r * r - dy * dy));
            g.fill(x + d, y + i, x + w - d, y + i + 1, c); g.fill(x + d, y + h - i - 1, x + w - d, y + h - i, c);
        }
        g.fill(x, y + r, x + w, y + h - r, c);
    }
    private static boolean in(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }

    @Override public void render(GuiGraphics g, int mx, int my, float dt) {
        g.fill(0, 0, width, height, 0x88000000);
        hitsMod.clear(); hitsSet.clear();
        k = Math.max(0.5f, Math.min(1.4f, width * 0.62f / (CATS.length * CW + (CATS.length - 1) * GAP)));
        final int vw = Math.round(width / k), vh = Math.round(height / k);
        mx = Math.round(mx / k); my = Math.round(my / k);
        g.pose().pushMatrix(); g.pose().scale(k, k);
        int need0 = 104;
        for (Module m : ModuleManager.ALL) {
            need0 = Math.max(need0, tw(m.name) + 44);
            for (Setting st : m.settings) {
                int vw = tw(st.text());
                if (st.type == Setting.Type.MODE) for (String o : st.opts) vw = Math.max(vw, tw(o));
                need0 = Math.max(need0, tw(st.name) + vw + 34);
            }
        }
        CW = need0;
        int total = CATS.length * CW + (CATS.length - 1) * GAP, x0 = (vw - total) / 2;
        int need = 0;
        for (int c = 0; c < CATS.length; c++) {
            int bh = 10;
            for (Module m : ModuleManager.ALL) if (m.category.equals(CATS[c])) bh += ROW + (m == open ? m.settings.size() * SROW + 8 : 0);
            need = Math.max(need, HDR + bh);
        }
        int ph = Math.max(need, (int) (vh * 0.46)), top = Math.max(24, (int) (vh * 0.5 - ph / 2.0) + 6);
        // плашка активных модулей слева сверху и координаты слева снизу
        int ky = 6, kw = 84; List<String> act = new ArrayList<>();
        for (Module m : ModuleManager.ALL) if (m.on) act.add(m.name);
        rr(g, 6, ky, kw, 16, 4, HEAD); text(g, "Активные", 6 + kw / 2 - tw("Активные") / 2, ky + 3, TXT);
        int ay = ky + 19;
        for (String n : act) { rr(g, 6, ay, kw, 14, 3, PANEL); text(g, n, 11, ay + 2, ACC); ay += 16; }
        if (minecraft != null && minecraft.player != null) text(g, String.format(java.util.Locale.ROOT, "x: %d  y: %d  z: %d", (int) minecraft.player.getX(), (int) minecraft.player.getY(), (int) minecraft.player.getZ()), 8, vh - 12, TXT);
        for (int c = 0; c < CATS.length; c++) {
            int x = x0 + c * (CW + GAP);
            List<Module> mods = new ArrayList<>();
            for (Module m : ModuleManager.ALL) if (m.category.equals(CATS[c])) mods.add(m);
            rr(g, x, top, CW, ph, 6, PANEL);
            rr(g, x, top, CW, HDR, 6, HEAD); g.fill(x, top + HDR - 4, x + CW, top + HDR, HEAD);
            g.fill(x + 10, top + HDR, x + CW - 10, top + HDR + 1, LINE);
            text(g, CATS[c], x + CW / 2 - tw(CATS[c]) / 2, top + 6, TXT);
            int y = top + HDR + 5;
            if (mods.isEmpty()) text(g, "нет модулей", x + CW / 2 - tw("нет модулей") / 2, y + 6, DIM);
            for (Module m : mods) {
                boolean hov = in(mx, my, x + 5, y, CW - 10, ROW - 2);
                if (hov || m == open) rr(g, x + 5, y, CW - 10, ROW - 2, 5, hov ? HOV : SUB);
                if (m.on) g.fill(x + 5, y + 3, x + 7, y + ROW - 5, ACC);
                text(g, m.name, x + 12, y + 4, m.on ? TXT : DIM);
                text(g, m == open ? "v" : ">", x + CW - 15, y + 4, m.on ? ACC : DIM);
                hitsMod.add(new int[]{x + 5, y, CW - 10, ROW - 2, ModuleManager.ALL.indexOf(m)});
                y += ROW;
                if (m == open) {
                    for (int i = 0; i < m.settings.size(); i++) {
                        Setting st = m.settings.get(i);
                        text(g, st.name, x + 12, y + 3, DIM);
                        String v = st.text();
                        text(g, v, x + CW - 10 - tw(v), y + 3, st.type == Setting.Type.BOOL && !st.on ? DIM : TXT);
                        if (st.type == Setting.Type.NUM) {
                            int tx = x + 10, tww = CW - 20; double f = (st.val - st.min) / (st.max - st.min);
                            g.fill(tx, y + SROW - 3, tx + tww, y + SROW - 2, LINE); g.fill(tx, y + SROW - 3, tx + (int) (tww * f), y + SROW - 2, ACC);
                        }
                        hitsSet.add(new int[]{x + 5, y, CW - 10, SROW, ModuleManager.ALL.indexOf(m), i});
                        y += SROW;
                    }
                    y += 8;
                }
            }
        }
        text(g, "Dind Client", vw / 2 - tw("Dind Client") / 2, Math.max(6, top - 20), ACC);
        String hint = "ЛКМ - вкл/выкл     ПКМ - настройки";
        text(g, hint, vw / 2 - tw(hint) / 2, top + ph + 12, DIM);
            g.pose().popMatrix();
    }

    private void setNum(Setting s, double mx, int x, int w) {
        double f = Math.max(0, Math.min(1, (mx - x) / w)); double v = s.min + f * (s.max - s.min);
        s.val = Math.round(v / s.step) * s.step;
        s.val = Math.max(s.min, Math.min(s.max, s.val));
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        double mx = e.x() / k, my = e.y() / k; int b = e.button();
        for (int[] h : hitsSet) if (in(mx, my, h[0], h[1], h[2], h[3])) {
            Setting s = ModuleManager.ALL.get(h[4]).settings.get(h[5]);
            switch (s.type) {
                case BOOL -> s.on = !s.on;
                case MODE -> s.idx = (s.idx + (b == 1 ? s.opts.length - 1 : 1)) % s.opts.length;
                case NUM -> { drag = s; dragX = h[0] + 5; dragW = h[2] - 10; setNum(s, mx, dragX, dragW); }
            }
            return true;
        }
        for (int[] h : hitsMod) if (in(mx, my, h[0], h[1], h[2], h[3])) {
            Module m = ModuleManager.ALL.get(h[4]);
            if (b == 0) m.toggle(); else if (b == 1) open = open == m ? null : m;
            return true;
        }
        return super.mouseClicked(e, dbl);
    }
    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (drag != null) { setNum(drag, e.x() / k, dragX, dragW); return true; }
        return super.mouseDragged(e, dx, dy);
    }
    @Override public boolean mouseReleased(MouseButtonEvent e) { if (drag != null) { drag = null; return true; } return super.mouseReleased(e); }
    @Override public boolean isPauseScreen() { return false; }
}
