package com.dulik;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Окно ИИ-помощника: пишешь по-русски, что настроить, он выполняет команды клиента. */
public class AiScreen extends Screen {
    private final Screen parent; private EditBox box; private int px, py, pw, ph; private double scroll;

    public AiScreen(Screen parent) { super(Component.literal("ai")); this.parent = parent; }

    @Override protected void init() {
        pw = Math.min(380, width - 20); ph = Math.min(260, height - 30); px = (width - pw) / 2; py = (height - ph) / 2;
        box = new EditBox(font, px + 10, py + ph - 26, pw - 20, 16, Component.literal("ai")); box.setMaxLength(300); box.setHint(Component.literal("напиши, что сделать: «настрой киллауру под обход»"));
        addRenderableWidget(box); setInitialFocus(box);
        if (Ai.HIST.isEmpty()) Ai.HIST.add(new String[]{"ai", Ai.online() ? "Привет! Я на связи с Claude. Скажи, что настроить." : "Привет! Сейчас офлайн-режим (понимаю простые команды). Для умного режима: .ai key <ключ API>."});
    }

    private List<String[]> lines(int w) {
        List<String[]> out = new ArrayList<>();
        for (String[] h : Ai.HIST) {
            String pre = h[0].equals("you") ? "ты: " : ""; String txt = pre + h[1];
            StringBuilder cur = new StringBuilder();
            for (String word : txt.split(" ")) {
                if (Draw.tw(cur + word) > w && cur.length() > 0) { out.add(new String[]{h[0], cur.toString()}); cur = new StringBuilder("  "); }
                cur.append(word).append(' ');
            }
            out.add(new String[]{h[0], cur.toString()});
        }
        return out;
    }

    @Override public void render(GuiGraphics g, int mx, int my, float dt) {
        final int s = Draw.gs(), acc = Theme.acc();
        g.fillGradient(0, 0, width, height, 0xCC2B2B30, 0xEE0A0A0C);
        g.pose().pushMatrix(); g.pose().scale(1f / s, 1f / s);
        Draw.rrPx(g, (px - 1) * s, (py - 1) * s, (pw + 2) * s, (ph + 2) * s, 7 * s, acc & 0x00FFFFFF | 0x99000000);
        Draw.rrPx(g, px * s, py * s, pw * s, ph * s, 6 * s, 0xF017141F);
        Draw.rrPx(g, (px + 8) * s, (py + 26) * s, (pw - 16) * s, (ph - 58) * s, 5 * s, 0xFF100E17);
        g.pose().popMatrix();
        Draw.text(g, "AI помощник", px + 10, py + 9, 0xFFE9E9F2);
        String st = Ai.busy ? "думаю..." : Ai.online() ? "Claude API" : "офлайн";
        Draw.text(g, st, px + pw - 10 - Draw.tw(st), py + 9, Ai.online() ? 0xFF3DDC84 : 0xFFD9A441);
        int ax = px + 8, ay = py + 28, aw = pw - 16, ah = ph - 62;
        List<String[]> ls = lines(aw - 12); int lh = 11, vis = ah / lh, total = ls.size();
        int maxScroll = Math.max(0, total - vis); scroll = Math.max(0, Math.min(maxScroll, scroll));
        int from = Math.max(0, total - vis - (int) scroll);
        for (int i = 0; i < vis && from + i < total; i++) {
            String[] l = ls.get(from + i); int col = l[0].equals("you") ? 0xFFFFFFFF : l[1].startsWith("> ") ? 0xFF3DDC84 : l[1].startsWith("x ") ? 0xFFFF5470 : 0xFFC4C0D2;
            Draw.text(g, l[1], ax + 6, ay + 4 + i * lh, col);
        }
        super.render(g, mx, my, dt);
    }

    private void send() {
        String t = box.getValue().trim(); if (t.isEmpty() || Ai.busy) return; box.setValue(""); scroll = 0;
        if (t.toLowerCase().startsWith("key ") || t.toLowerCase().startsWith(".ai key ")) { Ai.setKey(t.substring(t.toLowerCase().indexOf("key ") + 4)); Ai.HIST.add(new String[]{"ai", "Ключ сохранён (dulik/ai.txt)."}); return; }
        Ai.ask(t, null);
    }
    @Override public boolean keyPressed(KeyEvent e) { if (e.key() == 257 || e.key() == 335) { send(); return true; } return super.keyPressed(e); }
    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) { scroll += sy * 2; return true; }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
