package com.xsize;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Меню в «читерском» стиле: тёмная панель, неоновая рамка, список игроков. */
public class XSizeScreen extends Screen {

    private static final int BG = 0xE60B0B14;
    private static final int PANEL = 0xF0151522;
    private static final int NEON = 0xFFB66DFF;
    private static final int NEON2 = 0xFF4DE1FF;
    private static final int ROW = 0xFF1E1E30;
    private static final int ROW_SEL = 0xFF3A2A66;
    private static final int GREEN = 0xFF5CFF9D;
    private static final int RED = 0xFFFF5C6C;
    private static final int GRAY = 0xFF8A8AA8;

    private static final float[] SCALES = {2f, 3f, 5f, 10f, 20f};

    private static float scale = 3f;
    private static String selected = null;

    private EditBox nickBox;
    private boolean typing = false;
    private int scroll = 0;
    private String status = "";
    private int statusColor = GRAY;
    private long statusTime = 0;

    private int px, py, pw = 320, ph = 250;
    private List<String> players = new ArrayList<>();

    public XSizeScreen() {
        super(Component.literal("XSize"));
    }

    @Override
    protected void init() {
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        nickBox = new EditBox(font, px + 14, py + ph - 60, pw - 28, 18, Component.literal("Ник"));
        nickBox.setMaxLength(16);
        nickBox.setHint(Component.literal("Введи ник и нажми Enter"));
        nickBox.setVisible(false);
        addRenderableWidget(nickBox);
        refresh();
    }

    private void refresh() {
        players.clear();
        var conn = Minecraft.getInstance().getConnection();
        if (conn == null) return;
        for (PlayerInfo info : conn.getOnlinePlayers()) {
            players.add(info.getProfile().name());
        }
        players.sort(String.CASE_INSENSITIVE_ORDER);
    }

    // ---------------------------------------------------------------- действия
    private void apply(String nick, float s) {
        var conn = Minecraft.getInstance().getConnection();
        if (conn == null || nick == null || nick.isBlank()) return;
        conn.sendCommand("attribute " + nick + " minecraft:scale base set "
                + String.format(Locale.US, "%.2f", s));
        say(s == 1f ? nick + ": обычный размер" : nick + ": размер x" + trim(s)
                + "  (нужны права оператора)", GREEN);
    }

    private static String trim(float f) {
        return f == (int) f ? String.valueOf((int) f) : String.valueOf(f);
    }

    private void say(String s, int color) {
        status = s;
        statusColor = color;
        statusTime = System.currentTimeMillis();
    }

    // ---------------------------------------------------------------- отрисовка
    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        g.fill(0, 0, width, height, 0x88000000);
        // панель и неоновая рамка
        g.fill(px - 2, py - 2, px + pw + 2, py + ph + 2, NEON);
        g.fill(px, py, px + pw, py + ph, PANEL);
        g.fill(px, py, px + pw, py + 24, BG);
        g.fill(px, py + 24, px + pw, py + 25, NEON2);
        g.drawString(font, "X", px + 10, py + 8, NEON, true);
        g.drawString(font, "SIZE", px + 20, py + 8, NEON2, true);
        g.drawString(font, "только для операторов", px + pw - 10 - font.width("только для операторов"),
                py + 8, GRAY, false);

        // выбор размера
        g.drawString(font, "Размер:", px + 14, py + 34, GRAY, false);
        int bx = px + 62;
        for (float s : SCALES) {
            boolean on = s == scale;
            box(g, bx, py + 30, 34, 16, "x" + trim(s), on ? NEON : ROW, on ? 0xFF000000 : 0xFFFFFFFF, mx, my);
            bx += 38;
        }
        box(g, px + pw - 50, py + 30, 38, 16, "Обычн.", ROW, 0xFFFFFFFF, mx, my);

        // список игроков
        g.drawString(font, "Игроки на сервере (" + players.size() + ")", px + 14, py + 54, NEON2, false);
        box(g, px + pw - 62, py + 50, 48, 14, "Обновить", ROW, 0xFFFFFFFF, mx, my);
        int top = py + 68, rowH = 17, rows = 6;
        for (int i = 0; i < rows; i++) {
            int idx = i + scroll;
            if (idx >= players.size()) break;
            String name = players.get(idx);
            boolean sel = name.equals(selected);
            int y = top + i * (rowH + 1);
            boolean hover = mx >= px + 14 && mx < px + pw - 14 && my >= y && my < y + rowH;
            g.fill(px + 14, y, px + pw - 14, y + rowH, sel ? ROW_SEL : hover ? 0xFF29293F : ROW);
            if (sel) g.fill(px + 14, y, px + 16, y + rowH, NEON);
            g.drawString(font, name, px + 22, y + 5, sel ? 0xFFFFFFFF : 0xFFCFCFE8, false);
        }
        if (players.isEmpty()) {
            g.drawString(font, "Нет игроков (зайди на сервер)", px + 22, top + 6, GRAY, false);
        }

        // кнопка применения
        String label = selected == null ? "Выбери игрока" : "Сделать " + selected + " x" + trim(scale);
        box(g, px + 14, py + ph - 34, pw - 28, 22, label, selected == null ? ROW : NEON,
                selected == null ? GRAY : 0xFF000000, mx, my);

        g.drawString(font, typing ? "Ник игрока:" : "ПКМ — ввести ник вручную", px + 14, py + ph - 72,
                typing ? NEON2 : GRAY, false);

        if (System.currentTimeMillis() - statusTime < 5000 && !status.isEmpty()) {
            g.drawCenteredString(font, status, width / 2, py + ph + 8, statusColor);
        }
        super.render(g, mx, my, delta);
    }

    private void box(GuiGraphics g, int x, int y, int w, int h, String text, int bg, int fg, int mx, int my) {
        boolean hover = mx >= x && mx < x + w && my >= y && my < y + h;
        g.fill(x, y, x + w, y + h, hover ? brighten(bg) : bg);
        g.drawString(font, text, x + (w - font.width(text)) / 2, y + (h - 8) / 2 + 1, fg, false);
    }

    private static int brighten(int c) {
        int r = Math.min(255, ((c >> 16) & 255) + 25), gg = Math.min(255, ((c >> 8) & 255) + 25),
                b = Math.min(255, (c & 255) + 25);
        return 0xFF000000 | r << 16 | gg << 8 | b;
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    // ---------------------------------------------------------------- ввод
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        int button = event.button();

        if (button == 1) {                       // правая кнопка: ввод ника
            typing = true;
            nickBox.setVisible(true);
            nickBox.setValue(selected == null ? "" : selected);
            setFocused(nickBox);
            nickBox.setFocused(true);
            return true;
        }
        if (button != 0) return super.mouseClicked(event, doubleClick);

        if (typing && nickBox.mouseClicked(event, doubleClick)) return true;

        int bx = px + 62;
        for (float s : SCALES) {
            if (in(mx, my, bx, py + 30, 34, 16)) { scale = s; return true; }
            bx += 38;
        }
        if (in(mx, my, px + pw - 50, py + 30, 38, 16)) {
            if (selected != null) apply(selected, 1f); else say("Сначала выбери игрока", RED);
            return true;
        }
        if (in(mx, my, px + pw - 62, py + 50, 48, 14)) { refresh(); return true; }

        int top = py + 68;
        for (int i = 0; i < 6; i++) {
            int idx = i + scroll;
            if (idx >= players.size()) break;
            if (in(mx, my, px + 14, top + i * 18, pw - 28, 17)) {
                selected = players.get(idx);
                return true;
            }
        }
        if (in(mx, my, px + 14, py + ph - 34, pw - 28, 22)) {
            if (selected == null) say("Сначала выбери игрока", RED); else apply(selected, scale);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        scroll = Math.max(0, Math.min(Math.max(0, players.size() - 6), scroll - (int) Math.signum(dy)));
        return true;
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        int key = event.key();
        if (typing && (key == 257 || key == 335)) {          // Enter
            String nick = nickBox.getValue().trim();
            if (!nick.isEmpty()) { selected = nick; apply(nick, scale); }
            typing = false;
            nickBox.setVisible(false);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
