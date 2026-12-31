package com.dulik;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Окно ИИ-помощника: пузыри сообщений, быстрые подсказки, индикатор «печатает», плавная прокрутка. */
public class AiScreen extends Screen {
    private final Screen parent; private EditBox box;
    private int px, py, pw, ph, ax, ay, aw, ah;
    private double scrollT, scrollC; private long opened = System.nanoTime();
    private final List<int[]> chipHit = new ArrayList<>(); private final List<String> chipTxt = new ArrayList<>();
    private int[] sendHit = new int[4], clearHit = new int[4], keyHit = new int[4];
    private static final String[] SUGG = {"настрой киллауру под обход", "включи ESP красным", "Spider обход", "Target круг размер 20", "оптимизируй fps", "настрой Fly обход", "выключи всё"};

    public AiScreen(Screen parent) { super(Component.literal("ai")); this.parent = parent; }

    @Override protected void init() {
        pw = Math.min(440, width - 16); ph = Math.min(310, height - 16); px = (width - pw) / 2; py = (height - ph) / 2;
        box = new EditBox(font, px + 14, py + ph - 24, pw - 28 - 46, 16, Component.literal("ai")); box.setMaxLength(300); box.setBordered(false);
        box.setHint(Component.literal("напиши, что сделать..."));
        addRenderableWidget(box); setInitialFocus(box);
        ax = px + 8; ay = py + 34; aw = pw - 16; ah = ph - 34 - 62;
        if (Ai.HIST.isEmpty()) Ai.HIST.add(new String[]{"ai", Ai.online() ? "Привет! Я на связи с Claude. Скажи, что настроить: модуль, цвет, форму, пресет под обход." : "Привет! Сейчас офлайн-режим: понимаю простые команды. Для умного режима нажми «ключ» и вставь ключ API."});
    }

    private static final class Msg { boolean me; List<String> lines = new ArrayList<>(); int w, h; boolean cmd, bad; }

    private List<Msg> layout(int maxW) {
        List<Msg> out = new ArrayList<>();
        for (String[] h : Ai.HIST) {
            Msg m = new Msg(); m.me = h[0].equals("you"); m.cmd = h[1].startsWith("> "); m.bad = h[1].startsWith("x ");
            StringBuilder cur = new StringBuilder(); int w = 0;
            for (String word : h[1].split(" ")) {
                String t = cur.length() == 0 ? word : cur + " " + word;
                if (Draw.tw(t) > maxW && cur.length() > 0) { m.lines.add(cur.toString()); w = Math.max(w, Draw.tw(cur.toString())); cur = new StringBuilder(word); } else cur = new StringBuilder(t);
            }
            m.lines.add(cur.toString()); w = Math.max(w, Draw.tw(cur.toString())); m.w = w + 14; m.h = m.lines.size() * 11 + 8; out.add(m);
        }
        return out;
    }

    @Override public void render(GuiGraphics g, int mx, int my, float dt) {
        final int s = Draw.gs(), acc = Theme.acc(); final double now = System.nanoTime() / 1e9;
        if (BlackBg.draw(g, width, height, 0.95)) g.fillGradient(0, 0, width, height, 0x88101020, 0xCC05050A); else g.fillGradient(0, 0, width, height, 0xCC2B2B30, 0xEE0A0A0C);
        double oe = Math.min(1, (System.nanoTime() - opened) / 2.2e8); oe = 1 - (1 - oe) * (1 - oe) * (1 - oe);
        g.pose().pushMatrix(); g.pose().translate(0f, (float) ((1 - oe) * 16));
        g.pose().pushMatrix(); g.pose().scale(1f / s, 1f / s);
        Draw.rrPx(g, (px - 3) * s, (py - 3) * s, (pw + 6) * s, (ph + 6) * s, 11 * s, acc & 0x00FFFFFF | 0x22000000);
        Draw.rrPx(g, (px - 1) * s, (py - 1) * s, (pw + 2) * s, (ph + 2) * s, 9 * s, acc & 0x00FFFFFF | 0x88000000);
        Draw.rrPx(g, px * s, py * s, pw * s, ph * s, 8 * s, 0xF3141119);
        Draw.rrPx(g, px * s, py * s, pw * s, 28 * s, 8 * s, 0xFF1B1824); g.fill(px * s, (py + 18) * s, (px + pw) * s, (py + 28) * s, 0xFF1B1824);
        Draw.rrPx(g, ax * s, ay * s, aw * s, ah * s, 6 * s, 0xFF0F0D14);
        Draw.rrPx(g, (px + 8) * s, (py + ph - 29) * s, (pw - 16) * s, 24 * s, 12 * s, 0xFF1B1824);
        boolean online = Ai.online(); int pulse = (int) (140 + 100 * Math.sin(now * 3));
        Draw.discPx(g, (px + pw - 18) * s, (py + 14) * s, 3.2 * s, (online ? 0x3DDC84 : 0xD9A441) | (pulse << 24));
        SantaSit.logo(g, (px + 20) * s, (py + 14) * s, 22 * s);
        g.pose().popMatrix();
        Draw.text(g, "AI помощник", px + 36, py + 6, 0xFFE9E9F2);
        String st = Ai.busy ? "думает" : online ? "Claude API" : "офлайн";
        Draw.text(g, st, px + pw - 28 - Draw.tw(st), py + 9, online ? 0xFF3DDC84 : 0xFFD9A441);
        String sub = online ? Ai.model() : "простые команды без ключа"; Draw.text(g, sub, px + 36, py + 17, 0xFF7C7C8E);

        // ---- сообщения (пузыри)
        List<Msg> ms = layout((int) (aw * 0.72)); int total = 10;
        for (Msg m : ms) total += m.h + 6; if (Ai.busy) total += 22;
        double maxS = Math.max(0, total - ah); scrollT = Math.max(0, Math.min(maxS, scrollT)); scrollC += (scrollT - scrollC) * Math.min(1, dt * 0.5 + 0.25);
        g.enableScissor(ax, ay + 1, ax + aw, ay + ah - 1);
        int y = ay + ah - 6 + (int) Math.round(scrollC); int cy = y;
        List<Object[]> draw = new ArrayList<>(); int yy = ay + ah - 6 + (int) Math.round(scrollC) - (total - 10);
        yy = ay + ah - total + 6 + (int) Math.round(scrollC);
        if (total < ah) yy = ay + 6;
        for (Msg m : ms) {
            int bx = m.me ? ax + aw - 8 - m.w : ax + 28;
            if (yy + m.h > ay - 20 && yy < ay + ah + 20) {
                int bg = m.me ? (acc & 0x00FFFFFF) | 0xFF000000 : m.cmd ? 0xFF14261C : m.bad ? 0xFF2A1218 : 0xFF1F1B2A;
                int fg = m.me ? 0xFF0A0A0E : m.cmd ? 0xFF3DDC84 : m.bad ? 0xFFFF6B80 : 0xFFD5D1E3;
                g.pose().pushMatrix(); g.pose().scale(1f / s, 1f / s); Draw.rrPx(g, bx * s, yy * s, m.w * s, m.h * s, 7 * s, bg);
                if (!m.me && !m.cmd && !m.bad) Draw.discPx(g, (ax + 15) * s, (yy + 9) * s, 8 * s, 0xFF000000 | (acc & 0xFFFFFF));
                g.pose().popMatrix();
                if (!m.me && !m.cmd && !m.bad) Draw.text(g, "AI", ax + 15 - Draw.tw("AI") / 2, yy + 5, 0xFF0A0A0E);
                for (int i = 0; i < m.lines.size(); i++) Draw.text(g, m.lines.get(i), bx + 7, yy + 5 + i * 11, fg);
            }
            yy += m.h + 6;
        }
        if (Ai.busy) { for (int i = 0; i < 3; i++) { int dy = (int) (Math.sin(now * 7 - i * 0.8) * 3); g.fill(ax + 36 + i * 7, yy + 8 + dy, ax + 40 + i * 7, yy + 12 + dy, 0xFFC4C0D2); } }
        g.disableScissor();

        // ---- подсказки
        chipHit.clear(); chipTxt.clear(); int cx = ax, cyy = py + ph - 48;
        for (String sg : SUGG) {
            int cw = Draw.tw(sg) + 12; if (cx + cw > ax + aw) break; boolean hov = Draw.in(mx, my, cx, cyy, cw, 14);
            Draw.rrf(g, cx, cyy, cw, 14, 6, hov ? 0xFF2B2538 : 0xFF1B1824); Draw.text(g, sg, cx + 6, cyy + 3, hov ? 0xFFFFFFFF : 0xFFA9A5BA);
            chipHit.add(new int[]{cx, cyy, cw, 14}); chipTxt.add(sg); cx += cw + 4;
        }
        // ---- кнопки
        sendHit = new int[]{px + pw - 54, py + ph - 26, 40, 20}; boolean sh = Draw.in(mx, my, sendHit[0], sendHit[1], sendHit[2], sendHit[3]);
        g.pose().pushMatrix(); g.pose().scale(1f / s, 1f / s); Draw.rrPx(g, sendHit[0] * s, sendHit[1] * s, sendHit[2] * s, sendHit[3] * s, 10 * s, sh ? 0xFFFFFFFF : 0xFF000000 | (acc & 0xFFFFFF)); g.pose().popMatrix();
        Draw.text(g, "ок", sendHit[0] + 20 - Draw.tw("ок") / 2, sendHit[1] + 6, 0xFF0A0A0E);
        String kt = "ключ"; keyHit = new int[]{px + pw - 14 - Draw.tw(kt) - 10 - 64, py + 6, Draw.tw(kt) + 10, 14};
        String ct = "очистить"; clearHit = new int[]{px + pw - 14 - Draw.tw(ct) - 8, py + 6 + 0, 0, 0}; clearHit[2] = 0;
        boolean kh = Draw.in(mx, my, keyHit[0], keyHit[1], keyHit[2], keyHit[3]); Draw.rrf(g, keyHit[0], keyHit[1], keyHit[2], keyHit[3], 5, kh ? 0xFF2B2538 : 0xFF241F33); Draw.text(g, kt, keyHit[0] + 5, keyHit[1] + 3, 0xFFC4C0D2);
        super.render(g, mx, my, dt);
        g.pose().popMatrix();
    }

    private void send(String t) {
        t = t.trim(); if (t.isEmpty() || Ai.busy) return; scrollT = 0;
        String l = t.toLowerCase();
        if (l.startsWith("key ") || l.startsWith(".ai key ")) { Ai.setKey(t.substring(l.indexOf("key ") + 4)); Ai.HIST.add(new String[]{"ai", "Ключ сохранён (dulik/ai.txt). Теперь отвечает Claude."}); return; }
        Ai.ask(t, null);
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        double mx = e.x(), my = e.y();
        if (Draw.in(mx, my, sendHit[0], sendHit[1], sendHit[2], sendHit[3])) { send(box.getValue()); box.setValue(""); return true; }
        if (Draw.in(mx, my, keyHit[0], keyHit[1], keyHit[2], keyHit[3])) { box.setValue("key "); setFocused(box); Ai.HIST.add(new String[]{"ai", "Вставь ключ API после слова key и нажми Enter. Он хранится только у тебя в dulik/ai.txt."}); return true; }
        for (int i = 0; i < chipHit.size(); i++) { int[] c = chipHit.get(i); if (Draw.in(mx, my, c[0], c[1], c[2], c[3])) { send(chipTxt.get(i)); return true; } }
        return super.mouseClicked(e, dbl);
    }
    @Override public boolean keyPressed(KeyEvent e) { if (e.key() == 257 || e.key() == 335) { send(box.getValue()); box.setValue(""); return true; } return super.keyPressed(e); }
    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) { scrollT += sy * 24; return true; }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
