package com.xsize;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Меню XSize. Модуль «Рост»:
 *  • левая кнопка мыши — включить / выключить;
 *  • правая кнопка мыши — открыть настройки: какой рост и кому.
 */
public class XSizeScreen extends Screen {

    // ---- цвета
    private static final int SHADE = 0x99070710;
    private static final int PANEL = 0xF2141424;
    private static final int PANEL2 = 0xFF1B1B30;
    private static final int ROW = 0xFF222238;
    private static final int ROW_HOVER = 0xFF2C2C48;
    private static final int PURPLE = 0xFFB66DFF;
    private static final int CYAN = 0xFF4DE1FF;
    private static final int WHITE = 0xFFF2F2FF;
    private static final int GRAY = 0xFF8D8DAE;
    private static final int GREEN = 0xFF5CFF9D;
    private static final int RED = 0xFFFF6B7A;

    private static final Style UI_FONT = Style.EMPTY.withFont(
            new FontDescription.Resource(Identifier.fromNamespaceAndPath("xsize", "ui")));

    // ---- состояние (сохраняется между открытиями меню)
    private enum Mode { ME, PLAYER, ALL }

    private static Mode mode = Mode.ME;
    private static String targetName = "";
    private static float size = 3f;
    private static boolean active = false;
    private static String activeTarget = null;     // кому сейчас применён рост
    private static boolean open = false;           // открыты ли настройки

    private static final float MIN = 0.1f, MAX = 20f;
    private static final float[] PRESETS = {0.5f, 2f, 3f, 5f, 10f};

    private EditBox nickBox;
    private boolean dragging = false;
    private int scroll = 0;
    private String status = "";
    private int statusColor = GRAY;
    private long statusTime = 0;
    private final List<String> players = new ArrayList<>();

    // ---- геометрия
    private int px, py, pw = 340, ph;
    private static final int ROWS = 4;

    public XSizeScreen() {
        super(Component.literal("XSize"));
    }

    @Override
    protected void init() {
        nickBox = new EditBox(font, 0, 0, 100, 16, Component.literal("Ник"));
        nickBox.setMaxLength(16);
        nickBox.setBordered(false);
        nickBox.setHint(Component.literal("или введи ник"));
        nickBox.setResponder(s -> {
            if (!s.isBlank()) { mode = Mode.PLAYER; targetName = s.trim(); }
        });
        addRenderableWidget(nickBox);
        refresh();
        layout();
    }

    private void layout() {
        ph = open ? 372 : 98;
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        nickBox.setVisible(open);
        nickBox.setX(px + 28);
        nickBox.setY(py + 313);
        nickBox.setWidth(pw - 56);
    }

    private void refresh() {
        players.clear();
        var conn = Minecraft.getInstance().getConnection();
        if (conn == null) return;
        for (PlayerInfo info : conn.getOnlinePlayers()) players.add(info.getProfile().name());
        players.sort(String.CASE_INSENSITIVE_ORDER);
    }

    // ---------------------------------------------------------------- логика
    private String selector() {
        return switch (mode) {
            case ME -> "@s";
            case ALL -> "@a";
            case PLAYER -> targetName.isBlank() ? "@s" : targetName;
        };
    }

    private String targetLabel() {
        return switch (mode) {
            case ME -> "Я";
            case ALL -> "ВСЕ";
            case PLAYER -> targetName.isBlank() ? "Я" : targetName;
        };
    }

    private void send(String who, float s) {
        var conn = Minecraft.getInstance().getConnection();
        if (conn == null) return;
        conn.sendCommand("attribute " + who + " minecraft:scale base set "
                + String.format(Locale.US, "%.2f", s));
    }

    private void toggle() {
        if (active) {
            send(activeTarget, 1f);
            active = false;
            say("Рост выключен: " + labelOf(activeTarget), GRAY);
        } else {
            activeTarget = selector();
            send(activeTarget, size);
            active = true;
            say("Рост x" + fmt(size) + " → " + targetLabel() + "  (нужны права оператора)", GREEN);
        }
    }

    private static String labelOf(String sel) {
        return "@s".equals(sel) ? "Я" : "@a".equals(sel) ? "ВСЕ" : sel;
    }

    /** Если рост включён — сразу применить новые настройки. */
    private void reapply() {
        if (!active) return;
        if (activeTarget != null && !activeTarget.equals(selector())) send(activeTarget, 1f);
        activeTarget = selector();
        send(activeTarget, size);
    }

    private static String fmt(float f) {
        return Math.abs(f - Math.round(f)) < 0.005f ? String.valueOf(Math.round(f))
                : String.format(Locale.US, "%.1f", f);
    }

    private void say(String s, int color) {
        status = s;
        statusColor = color;
        statusTime = System.currentTimeMillis();
    }

    // ---------------------------------------------------------------- рисование
    private Component t(String s) {
        return Component.literal(s).withStyle(UI_FONT);
    }

    private int tw(String s) {
        return font.width(t(s));
    }

    private void text(GuiGraphics g, String s, int x, int y, int color) {
        g.drawString(font, t(s), x, y, color, false);
    }

    private void textC(GuiGraphics g, String s, int cx, int y, int color) {
        text(g, s, cx - tw(s) / 2, y, color);
    }

    /** Прямоугольник со скруглёнными углами. */
    private static void rr(GuiGraphics g, int x, int y, int w, int h, int r, int c) {
        r = Math.min(r, Math.min(w, h) / 2);
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            int d = r - (int) Math.round(Math.sqrt(r * r - dy * dy));
            g.fill(x + d, y + i, x + w - d, y + i + 1, c);
            g.fill(x + d, y + h - i - 1, x + w - d, y + h - i, c);
        }
        g.fill(x, y + r, x + w, y + h - r, c);
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void chip(GuiGraphics g, int x, int y, int w, int h, String label, boolean on, int mx, int my) {
        boolean hov = in(mx, my, x, y, w, h);
        rr(g, x, y, w, h, 5, on ? PURPLE : hov ? ROW_HOVER : ROW);
        textC(g, label, x + w / 2, y + (h - 9) / 2, on ? 0xFF14101F : WHITE);
    }

    private int sliderX() { return px + 28; }
    private int sliderW() { return pw - 56; }
    private int sliderY() { return py + 156; }

    private float posToSize(double mx) {
        double t = Math.max(0, Math.min(1, (mx - sliderX()) / sliderW()));
        float v = (float) (MIN * Math.pow(MAX / MIN, t));      // плавно: мелкие значения точнее
        return Math.round(v * 20f) / 20f;
    }

    private double sizeToPos(float s) {
        return Math.log(s / MIN) / Math.log(MAX / MIN);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        g.fill(0, 0, width, height, SHADE);
        rr(g, px - 1, py - 1, pw + 2, ph + 2, 11, 0xFF3A2D66);   // рамка
        rr(g, px, py, pw, ph, 10, PANEL);

        // шапка
        text(g, "X", px + 16, py + 12, PURPLE);
        text(g, "SIZE", px + 28, py + 12, CYAN);
        String hint = "ПКМ — настройки";
        text(g, hint, px + pw - 16 - tw(hint), py + 12, GRAY);
        g.fill(px + 14, py + 30, px + pw - 14, py + 31, 0xFF2A2A44);

        // модуль «РОСТ»
        int mxp = px + 14, myp = py + 42, mw = pw - 28, mh = 42;
        boolean hov = in(mx, my, mxp, myp, mw, mh);
        rr(g, mxp, myp, mw, mh, 8, active ? 0xFF2D2352 : hov ? ROW_HOVER : ROW);
        if (active) rr(g, mxp, myp, 4, mh, 2, PURPLE);
        text(g, "РОСТ", mxp + 18, myp + 9, WHITE);
        text(g, "x" + fmt(size) + "  →  " + targetLabel(), mxp + 18, myp + 24, active ? CYAN : GRAY);
        // переключатель
        int sw = 38, sh = 20, sx = mxp + mw - sw - 14, sy = myp + (mh - sh) / 2;
        rr(g, sx, sy, sw, sh, 10, active ? PURPLE : 0xFF3A3A58);
        rr(g, sx + (active ? sw - sh + 2 : 2), sy + 2, sh - 4, sh - 4, 8, WHITE);

        if (open) {
            int y = py + 98;
            g.fill(px + 14, y, px + pw - 14, y + 1, 0xFF2A2A44);

            // --- какой рост
            text(g, "КАКОЙ РОСТ", px + 16, y + 12, GRAY);
            String val = "x" + fmt(size);
            text(g, val, px + pw - 16 - tw(val), y + 12, CYAN);
            int bx = px + 28;
            int cw = (pw - 56 - 4 * 6) / 5;
            for (float p : PRESETS) {
                chip(g, bx, y + 28, cw, 18, "x" + fmt(p), Math.abs(size - p) < 0.01f, mx, my);
                bx += cw + 6;
            }
            // слайдер
            int sx0 = sliderX(), sw0 = sliderW(), sy0 = sliderY();
            rr(g, sx0, sy0 + 3, sw0, 6, 3, 0xFF2A2A44);
            int kx = sx0 + (int) (sizeToPos(size) * sw0);
            rr(g, sx0, sy0 + 3, Math.max(6, kx - sx0), 6, 3, PURPLE);
            rr(g, kx - 7, sy0 - 1, 14, 14, 7, WHITE);

            // --- кому
            int y2 = py + 188;
            g.fill(px + 14, y2, px + pw - 14, y2 + 1, 0xFF2A2A44);
            text(g, "КОМУ", px + 16, y2 + 10, GRAY);
            int cx = px + pw - 16;
            int w2 = 46;
            cx -= w2;
            chip(g, cx, y2 + 6, w2, 18, "ВСЕ", mode == Mode.ALL, mx, my);
            cx -= w2 + 6;
            chip(g, cx, y2 + 6, w2, 18, "Я", mode == Mode.ME, mx, my);
            int rowTop = y2 + 30;
            for (int i = 0; i < ROWS; i++) {
                int idx = i + scroll;
                if (idx >= players.size()) break;
                String n = players.get(idx);
                boolean sel = mode == Mode.PLAYER && n.equalsIgnoreCase(targetName);
                int ry = rowTop + i * 20;
                boolean h = in(mx, my, px + 28, ry, pw - 56, 18);
                rr(g, px + 28, ry, pw - 56, 18, 6, sel ? 0xFF3A2D66 : h ? ROW_HOVER : ROW);
                if (sel) rr(g, px + 28, ry + 4, 3, 10, 1, PURPLE);
                text(g, n, px + 40, ry + 5, sel ? WHITE : 0xFFCFCFE8);
            }
            if (players.isEmpty()) text(g, "Игроков нет — зайди на сервер", px + 40, rowTop + 6, GRAY);
            else if (players.size() > ROWS) {
                String more = (scroll + 1) + "–" + Math.min(players.size(), scroll + ROWS) + " из " + players.size();
                text(g, more, px + pw - 16 - tw(more), y2 + 10, GRAY);
            }
            // поле ника
            rr(g, px + 22, py + 306, pw - 44, 26, 7, ROW);
            if (nickBox.getValue().isEmpty() && !nickBox.isFocused()) { /* подсказка рисует само поле */ }
            textC(g, "ОБНОВИТЬ СПИСОК", px + pw / 2, py + 345, hov(mx, my, px + 22, py + 338, pw - 44, 24) ? WHITE : GRAY);
        }

        if (System.currentTimeMillis() - statusTime < 5000 && !status.isEmpty()) {
            textC(g, status, width / 2, py + ph + 10, statusColor);
        }
        super.render(g, mx, my, delta);
    }

    private static boolean hov(int mx, int my, int x, int y, int w, int h) {
        return in(mx, my, x, y, w, h);
    }

    // ---------------------------------------------------------------- ввод
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        int button = event.button();

        int mxp = px + 14, myp = py + 42, mw = pw - 28, mh = 42;
        if (in(mx, my, mxp, myp, mw, mh)) {
            if (button == 0) toggle();
            else if (button == 1) { open = !open; layout(); }
            return true;
        }
        if (!open) return super.mouseClicked(event, doubleClick);

        if (button == 0) {
            int y = py + 98;
            int bx = px + 28;
            int cw = (pw - 56 - 4 * 6) / 5;
            for (float p : PRESETS) {
                if (in(mx, my, bx, y + 28, cw, 18)) { size = p; reapply(); return true; }
                bx += cw + 6;
            }
            if (in(mx, my, sliderX() - 8, sliderY() - 4, sliderW() + 16, 20)) {
                dragging = true;
                size = posToSize(mx);
                return true;
            }
            int y2 = py + 188;
            int cx = px + pw - 16 - 46;
            if (in(mx, my, cx, y2 + 6, 46, 18)) { mode = Mode.ALL; reapply(); return true; }
            cx -= 52;
            if (in(mx, my, cx, y2 + 6, 46, 18)) { mode = Mode.ME; nickBox.setValue(""); reapply(); return true; }
            int rowTop = y2 + 30;
            for (int i = 0; i < ROWS; i++) {
                int idx = i + scroll;
                if (idx >= players.size()) break;
                if (in(mx, my, px + 28, rowTop + i * 20, pw - 56, 18)) {
                    mode = Mode.PLAYER;
                    targetName = players.get(idx);
                    nickBox.setValue("");
                    reapply();
                    return true;
                }
            }
            if (in(mx, my, px + 22, py + 338, pw - 44, 24)) { refresh(); return true; }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragging) { size = posToSize(event.x()); return true; }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragging) { dragging = false; reapply(); return true; }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (open) scroll = Math.max(0, Math.min(Math.max(0, players.size() - ROWS), scroll - (int) Math.signum(dy)));
        return true;
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        int key = event.key();
        if (nickBox.isFocused() && (key == 257 || key == 335)) {      // Enter в поле ника
            if (!nickBox.getValue().isBlank()) { mode = Mode.PLAYER; targetName = nickBox.getValue().trim(); }
            nickBox.setFocused(false);
            reapply();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
