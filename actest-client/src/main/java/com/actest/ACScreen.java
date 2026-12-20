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
    private static final int CW = 128, GAP = 12, HDR = 22, ROW = 17, SROW = 15;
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
        int total = CATS.length * CW + (CATS.length - 1) * GAP, x0 = (width - total) / 2, top = Math.max(30, height / 2 - 120);
        for (int c = 0; c < CATS.length; c++) {
            int x = x0 + c * (CW + GAP);
            List<Module> mods = new ArrayList<>();
            for (Module m : ModuleManager.ALL) if (m.category.equals(CATS[c])) mods.add(m);
            int bodyH = 6;
            for (Module m : mods) bodyH += ROW + (m == open ? m.settings.size() * SROW + 6 : 0);
            if (mods.isEmpty()) bodyH = 24;
            rr(g, x, top, CW, HDR + bodyH, 7, PANEL);
            rr(g, x, top, CW, HDR, 7, HEAD); g.fill(x, top + HDR - 3, x + CW, top + HDR, HEAD);
            g.fill(x + 8, top + HDR, x + CW - 8, top + HDR + 1, LINE);
            text(g, CATS[c], x + CW / 2 - tw(CATS[c]) / 2, top + 7, TXT);
            int y = top + HDR + 4;
            if (mods.isEmpty()) text(g, "нет модулей", x + CW / 2 - tw("нет модулей") / 2, y + 6, DIM);
            for (Module m : mods) {
                boolean hov = in(mx, my, x + 4, y, CW - 8, ROW - 1);
                if (hov || m == open) rr(g, x + 4, y, CW - 8, ROW - 1, 4, hov ? HOV : SUB);
                if (m.on) g.fill(x + 4, y + 3, x + 6, y + ROW - 4, ACC);
                text(g, m.name, x + 11, y + 4, m.on ? TXT : DIM);
                text(g, m == open ? "v" : ">", x + CW - 15, y + 4, m.on ? ACC : DIM);
                hitsMod.add(new int[]{x + 4, y, CW - 8, ROW - 1, ModuleManager.ALL.indexOf(m)});
                y += ROW;
                if (m == open) {
                    for (int i = 0; i < m.settings.size(); i++) {
                        Setting s = m.settings.get(i);
                        text(g, s.name, x + 11, y + 3, DIM);
                        String v = s.text();
                        text(g, v, x + CW - 10 - tw(v), y + 3, s.type == Setting.Type.BOOL && !s.on ? DIM : TXT);
                        if (s.type == Setting.Type.NUM) {
                            int tx = x + 10, tww = CW - 20; double f = (s.val - s.min) / (s.max - s.min);
                            g.fill(tx, y + SROW - 3, tx + tww, y + SROW - 2, LINE); g.fill(tx, y + SROW - 3, tx + (int) (tww * f), y + SROW - 2, ACC);
                        }
                        hitsSet.add(new int[]{x + 4, y, CW - 8, SROW, ModuleManager.ALL.indexOf(m), i});
                        y += SROW;
                    }
                    y += 6;
                }
            }
        }
        text(g, "Dind Client", width / 2 - tw("Dind Client") / 2, Math.max(8, top - 22), ACC);
        String hint = "ЛКМ - вкл/выкл     ПКМ - настройки";
        text(g, hint, width / 2 - tw(hint) / 2, top + 6 + 180 + 40, DIM);
    }

    private void setNum(Setting s, double mx, int x, int w) {
        double f = Math.max(0, Math.min(1, (mx - x) / w)); double v = s.min + f * (s.max - s.min);
        s.val = Math.round(v / s.step) * s.step;
        s.val = Math.max(s.min, Math.min(s.max, s.val));
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        double mx = e.x(), my = e.y(); int b = e.button();
        for (int[] h : hitsSet) if (in(mx, my, h[0], h[1], h[2], h[3])) {
            Setting s = ModuleManager.ALL.get(h[4]).settings.get(h[5]);
            switch (s.type) {
                case BOOL -> s.on = !s.on;
                case MODE -> s.idx = (s.idx + (b == 1 ? s.opts.length - 1 : 1)) % s.opts.length;
                case NUM -> { drag = s; dragX = h[0] + 6; dragW = h[2] - 12; setNum(s, mx, dragX, dragW); }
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
        if (drag != null) { setNum(drag, e.x(), dragX, dragW); return true; }
        return super.mouseDragged(e, dx, dy);
    }
    @Override public boolean mouseReleased(MouseButtonEvent e) { if (drag != null) { drag = null; return true; } return super.mouseReleased(e); }
    @Override public boolean isPauseScreen() { return false; }
}
