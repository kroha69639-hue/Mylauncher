package com.xsize;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Меню XSize. Два модуля:
 *  РОСТ — левая кнопка включает/выключает, правая открывает настройки (какой рост и кому);
 *  ЛОМАНИЕ ТЕРРИТОРИИ — левая кнопка ломает область командой /fill, правая открывает настройки.
 * В тексте только знаки, которые есть в шрифте XSans (без длинных тире и стрелок).
 */
public class XSizeScreen extends Screen {

    private static final int SHADE = 0xB0050510;
    private static final int PANEL = 0xEC12121F;
    private static final int ROW = 0xFF1E1E34;
    private static final int ROW_HOVER = 0xFF2A2A48;
    private static final int PURPLE = 0xFFB66DFF;
    private static final int CYAN = 0xFF4DE1FF;
    private static final int WHITE = 0xFFF2F2FF;
    private static final int GRAY = 0xFF8D8DAE;
    private static final int GREEN = 0xFF5CFF9D;
    private static final int RED = 0xFFFF6B7A;
    private static final int LINE = 0xFF2A2A44;

    private static final Style UI_FONT = MatrixRain.UI_FONT;

    // ---- состояние (живёт, пока открыта игра)
    private enum Mode { ME, PLAYER, ALL }

    private static Mode mode = Mode.ME;
    private static String targetName = "";
    private static float size = 3f;
    private static boolean active = false;
    private static String activeTarget = null;

    private static int openMod = 0;          // 0 - ничего, 1 - рост, 2 - ломание
    private static int breakR = 5;           // радиус: сторона = 2R+1
    private static int breakMode = 0;        // 0 вокруг, 1 вниз, 2 вперёд

    private static final float MIN = 0.1f, MAX = 20f;
    private static final float[] PRESETS = {0.5f, 2f, 3f, 5f, 10f};
    private static final int[] BPRESETS = {2, 4, 7, 10, 15};
    private static final String[] BMODES = {"ВОКРУГ", "ВНИЗ", "ВПЕРЕД"};
    private static final int FILL_LIMIT = 32768;

    private EditBox nickBox;
    private int dragging = 0;                // 1 - ползунок роста, 2 - ползунок радиуса
    private int scroll = 0;
    private String status = "";
    private int statusColor = GRAY;
    private long statusTime = 0;
    private final List<String> players = new ArrayList<>();

    private int px, py, pw = 340, ph;
    private static final int ROWS = 4;
    private static final int HEAD = 146;     // высота шапки с двумя модулями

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
        ph = openMod == 1 ? HEAD + 274 : openMod == 2 ? HEAD + 182 : HEAD;
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        nickBox.setVisible(openMod == 1);
        nickBox.setX(px + 28);
        nickBox.setY(py + HEAD + 215);
        nickBox.setWidth(pw - 56);
    }

    private void refresh() {
        players.clear();
        var conn = Minecraft.getInstance().getConnection();
        if (conn == null) return;
        for (PlayerInfo info : conn.getOnlinePlayers()) players.add(info.getProfile().name());
        players.sort(String.CASE_INSENSITIVE_ORDER);
    }

    // ================================================================ РОСТ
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

    private void command(String c) {
        var conn = Minecraft.getInstance().getConnection();
        if (conn != null) conn.sendCommand(c);
    }

    private void sendScale(String who, float s) {
        command("attribute " + who + " minecraft:scale base set " + String.format(Locale.US, "%.2f", s));
    }

    private void toggleGrowth() {
        if (active) {
            sendScale(activeTarget, 1f);
            active = false;
            say("Рост выключен: " + labelOf(activeTarget), GRAY);
        } else {
            activeTarget = selector();
            sendScale(activeTarget, size);
            active = true;
            say("Рост x" + fmt(size) + " для: " + targetLabel() + "  (нужны права оператора)", GREEN);
        }
    }

    private static String labelOf(String sel) {
        return "@s".equals(sel) ? "Я" : "@a".equals(sel) ? "ВСЕ" : sel;
    }

    private void reapply() {
        if (!active) return;
        if (activeTarget != null && !activeTarget.equals(selector())) sendScale(activeTarget, 1f);
        activeTarget = selector();
        sendScale(activeTarget, size);
    }

    private static String fmt(float f) {
        return Math.abs(f - Math.round(f)) < 0.005f ? String.valueOf(Math.round(f))
                : String.format(Locale.US, "%.1f", f);
    }

    // ================================================================ ЛОМАНИЕ ТЕРРИТОРИИ
    private int breakWidth() { return breakR * 2 + 1; }

    /** Глубина/высота области (по оси, которую задаёт режим), чтобы не выйти за лимит /fill. */
    private int breakDepth() {
        int w = breakWidth();
        if (breakMode == 0) return w;
        return Math.max(1, Math.min(w * 2, FILL_LIMIT / (w * w)));
    }

    private int breakCount() {
        int w = breakWidth();
        return w * w * breakDepth();
    }

    private void doBreak() {
        int r = breakR, d = breakDepth();
        String cmd = switch (breakMode) {
            case 0 -> "fill ~-" + r + " ~-" + r + " ~-" + r + " ~" + r + " ~" + r + " ~" + r + " air destroy";
            case 1 -> "fill ~-" + r + " ~-1 ~-" + r + " ~" + r + " ~-" + d + " ~" + r + " air destroy";
            default -> "fill ^-" + r + " ^-" + r + " ^1 ^" + r + " ^" + r + " ^" + d + " air destroy";
        };
        command(cmd);
        say("Ломание: " + breakCount() + " блоков  (нужны права оператора)", GREEN);
    }

    // ================================================================ рисование
    private void say(String s, int color) {
        status = s;
        statusColor = color;
        statusTime = System.currentTimeMillis();
    }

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
    private int sliderY() { return py + HEAD + 58; }

    private double tOf(double mx) {
        return Math.max(0, Math.min(1, (mx - sliderX()) / sliderW()));
    }

    private float posToSize(double mx) {
        float v = (float) (MIN * Math.pow(MAX / MIN, tOf(mx)));
        return Math.round(v * 20f) / 20f;
    }

    private double sizeToPos(float s) {
        return Math.log(s / MIN) / Math.log(MAX / MIN);
    }

    private void module(GuiGraphics g, int y, String title, String sub, boolean on, boolean toggle,
                        boolean opened, int mx, int my) {
        int x = px + 14, w = pw - 28, h = 42;
        boolean hov = in(mx, my, x, y, w, h);
        rr(g, x, y, w, h, 8, on ? 0xFF2D2352 : hov ? ROW_HOVER : ROW);
        if (on || opened) rr(g, x, y, 4, h, 2, PURPLE);
        text(g, title, x + 18, y + 9, WHITE);
        text(g, sub, x + 18, y + 24, on ? CYAN : GRAY);
        if (toggle) {
            int sw = 38, sh = 20, sx = x + w - sw - 14, sy = y + (h - sh) / 2;
            rr(g, sx, sy, sw, sh, 10, on ? PURPLE : 0xFF3A3A58);
            rr(g, sx + (on ? sw - sh + 2 : 2), sy + 2, sh - 4, sh - 4, 8, WHITE);
        } else {
            String b = "СЛОМАТЬ";
            int bw = tw(b) + 22, bx = x + w - bw - 12;
            rr(g, bx, y + 10, bw, 22, 7, PURPLE);
            textC(g, b, bx + bw / 2, y + 16, 0xFF14101F);
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        g.fill(0, 0, width, height, SHADE);
        MatrixRain.draw(g, font, width, height, 0.6f);          // падающие символы на фоне

        rr(g, px - 1, py - 1, pw + 2, ph + 2, 11, 0xFF3A2D66);
        rr(g, px, py, pw, ph, 10, PANEL);

        text(g, "X", px + 16, py + 12, PURPLE);
        text(g, "SIZE", px + 28, py + 12, CYAN);
        String hint = "ПКМ - настройки";
        text(g, hint, px + pw - 16 - tw(hint), py + 12, GRAY);
        g.fill(px + 14, py + 30, px + pw - 14, py + 31, LINE);

        module(g, py + 42, "РОСТ", "x" + fmt(size) + "  для: " + targetLabel(), active, true, openMod == 1, mx, my);
        module(g, py + 92, "ЛОМАНИЕ ТЕРРИТОРИИ",
                breakWidth() + "x" + breakWidth() + "x" + breakDepth() + "  " + BMODES[breakMode],
                false, false, openMod == 2, mx, my);

        if (openMod == 1) drawGrowth(g, mx, my);
        else if (openMod == 2) drawBreak(g, mx, my);

        if (System.currentTimeMillis() - statusTime < 5000 && !status.isEmpty()) {
            textC(g, status, width / 2, py + ph + 10, statusColor);
        }
        super.render(g, mx, my, delta);
    }

    private void drawGrowth(GuiGraphics g, int mx, int my) {
        int y = py + HEAD;
        g.fill(px + 14, y, px + pw - 14, y + 1, LINE);
        text(g, "КАКОЙ РОСТ", px + 16, y + 12, GRAY);
        String val = "x" + fmt(size);
        text(g, val, px + pw - 16 - tw(val), y + 12, CYAN);
        int bx = px + 28;
        int cw = (pw - 56 - 4 * 6) / 5;
        for (float p : PRESETS) {
            chip(g, bx, y + 28, cw, 18, "x" + fmt(p), Math.abs(size - p) < 0.01f, mx, my);
            bx += cw + 6;
        }
        slider(g, sizeToPos(size));

        int y2 = y + 90;
        g.fill(px + 14, y2, px + pw - 14, y2 + 1, LINE);
        text(g, "КОМУ", px + 16, y2 + 10, GRAY);
        int cx = px + pw - 16 - 46;
        chip(g, cx, y2 + 6, 46, 18, "ВСЕ", mode == Mode.ALL, mx, my);
        cx -= 52;
        chip(g, cx, y2 + 6, 46, 18, "Я", mode == Mode.ME, mx, my);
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
        if (players.isEmpty()) text(g, "Игроков нет, зайди на сервер", px + 40, rowTop + 6, GRAY);
        else if (players.size() > ROWS) {
            String more = (scroll + 1) + "-" + Math.min(players.size(), scroll + ROWS) + " из " + players.size();
            text(g, more, px + 16 + 60, y2 + 10, GRAY);
        }
        rr(g, px + 22, y + 208, pw - 44, 26, 7, ROW);
        textC(g, "ОБНОВИТЬ СПИСОК", px + pw / 2, y + 245,
                in(mx, my, px + 22, y + 238, pw - 44, 24) ? WHITE : GRAY);
    }

    private void drawBreak(GuiGraphics g, int mx, int my) {
        int y = py + HEAD;
        g.fill(px + 14, y, px + pw - 14, y + 1, LINE);
        text(g, "СКОЛЬКО БЛОКОВ", px + 16, y + 12, GRAY);
        String val = "радиус " + breakR;
        text(g, val, px + pw - 16 - tw(val), y + 12, CYAN);
        int bx = px + 28;
        int cw = (pw - 56 - 4 * 6) / 5;
        for (int p : BPRESETS) {
            chip(g, bx, y + 28, cw, 18, String.valueOf(p), breakR == p, mx, my);
            bx += cw + 6;
        }
        slider(g, (breakR - 1) / 14.0);

        text(g, "КУДА", px + 16, y + 94, GRAY);
        int cx = px + 28;
        int w3 = (pw - 56 - 2 * 6) / 3;
        for (int i = 0; i < 3; i++) {
            chip(g, cx, y + 110, w3, 20, BMODES[i], breakMode == i, mx, my);
            cx += w3 + 6;
        }
        String info = breakWidth() + "x" + breakWidth() + "x" + breakDepth() + " = " + breakCount() + " блоков";
        textC(g, info, px + pw / 2, y + 144, CYAN);
        textC(g, "ломает всё, включая землю под ногами", px + pw / 2, y + 160, GRAY);
    }

    private void slider(GuiGraphics g, double t) {
        int sx = sliderX(), sw = sliderW(), sy = sliderY();
        rr(g, sx, sy + 3, sw, 6, 3, LINE);
        int kx = sx + (int) (t * sw);
        rr(g, sx, sy + 3, Math.max(6, kx - sx), 6, 3, PURPLE);
        rr(g, kx - 7, sy - 1, 14, 14, 7, WHITE);
    }

    // ================================================================ ввод
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        int button = event.button();

        int x = px + 14, w = pw - 28;
        for (int m = 1; m <= 2; m++) {
            int y = py + 42 + (m - 1) * 50;
            if (!in(mx, my, x, y, w, 42)) continue;
            if (button == 0) { if (m == 1) toggleGrowth(); else doBreak(); }
            else if (button == 1) { openMod = openMod == m ? 0 : m; layout(); }
            return true;
        }
        if (button != 0) return super.mouseClicked(event, doubleClick);
        int y = py + HEAD;

        if (openMod == 1) {
            int bx = px + 28, cw = (pw - 56 - 4 * 6) / 5;
            for (float p : PRESETS) {
                if (in(mx, my, bx, y + 28, cw, 18)) { size = p; reapply(); return true; }
                bx += cw + 6;
            }
            if (in(mx, my, sliderX() - 8, sliderY() - 4, sliderW() + 16, 20)) {
                dragging = 1; size = posToSize(mx); return true;
            }
            int y2 = y + 90;
            int cx = px + pw - 16 - 46;
            if (in(mx, my, cx, y2 + 6, 46, 18)) { mode = Mode.ALL; reapply(); return true; }
            cx -= 52;
            if (in(mx, my, cx, y2 + 6, 46, 18)) { mode = Mode.ME; nickBox.setValue(""); reapply(); return true; }
            int rowTop = y2 + 30;
            for (int i = 0; i < ROWS; i++) {
                int idx = i + scroll;
                if (idx >= players.size()) break;
                if (in(mx, my, px + 28, rowTop + i * 20, pw - 56, 18)) {
                    mode = Mode.PLAYER; targetName = players.get(idx); nickBox.setValue(""); reapply();
                    return true;
                }
            }
            if (in(mx, my, px + 22, y + 238, pw - 44, 24)) { refresh(); return true; }
        } else if (openMod == 2) {
            int bx = px + 28, cw = (pw - 56 - 4 * 6) / 5;
            for (int p : BPRESETS) {
                if (in(mx, my, bx, y + 28, cw, 18)) { breakR = p; return true; }
                bx += cw + 6;
            }
            if (in(mx, my, sliderX() - 8, sliderY() - 4, sliderW() + 16, 20)) {
                dragging = 2; breakR = 1 + (int) Math.round(tOf(mx) * 14); return true;
            }
            int cx = px + 28, w3 = (pw - 56 - 2 * 6) / 3;
            for (int i = 0; i < 3; i++) {
                if (in(mx, my, cx, y + 110, w3, 20)) { breakMode = i; return true; }
                cx += w3 + 6;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragging == 1) { size = posToSize(event.x()); return true; }
        if (dragging == 2) { breakR = 1 + (int) Math.round(tOf(event.x()) * 14); return true; }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragging != 0) {
            if (dragging == 1) reapply();
            dragging = 0;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (openMod == 1) {
            scroll = Math.max(0, Math.min(Math.max(0, players.size() - ROWS), scroll - (int) Math.signum(dy)));
        }
        return true;
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        int key = event.key();
        if (nickBox.isFocused() && (key == 257 || key == 335)) {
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
