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
 * Меню XSize в виде колонок-категорий: ИГРОК, МИР, ЧАТ, ПОИСК.
 * Левая кнопка мыши по модулю: действие / вкл-выкл. Правая: открыть настройки модуля.
 * В тексте только знаки из шрифта XSans (без длинных тире и стрелок).
 */
public class XSizeScreen extends Screen {

    // ---- цвета
    private static final int SHADE = 0xB0050510;
    private static final int COL_BG = 0xD00E0E18;
    private static final int HEAD_BG = 0xFF7B3FD6;
    private static final int PANEL = 0xEC12121F;
    private static final int ROW = 0xFF1E1E34;
    private static final int ROW_HOVER = 0xFF2A2A48;
    private static final int ROW_ON = 0xFF2D2352;
    private static final int PURPLE = 0xFFB66DFF;
    private static final int CYAN = 0xFF4DE1FF;
    private static final int WHITE = 0xFFF2F2FF;
    private static final int GRAY = 0xFF8D8DAE;
    private static final int GREEN = 0xFF5CFF9D;
    private static final int RED = 0xFFFF6B7A;
    private static final int LINE = 0xFF2A2A44;

    private static final Style UI_FONT = MatrixRain.UI_FONT;

    // ---- модули
    private static final String[] COLS = {"ИГРОК", "МИР", "ЧАТ", "ПОИСК"};
    private static final String[] MODS = {"Рост", "Ломание территории", "Спам"};
    private static final int[] MOD_COL = {0, 1, 2};

    // ---- состояние (живёт, пока открыта игра)
    private enum Mode { ME, PLAYER, ALL }

    private static Mode mode = Mode.ME;
    private static String targetName = "";
    private static float size = 3f;
    private static boolean active = false;
    private static String activeTarget = null;

    private static int openMod = -1;         // какой модуль открыт в настройках (-1 нет)
    private static int breakR = 5;           // сторона области = 2R+1
    private static int breakMode = 1;        // 0 вокруг, 1 до бедрока, 2 вперёд

    private static final float MIN = 0.1f, MAX = 20f;
    private static final float[] PRESETS = {0.5f, 2f, 3f, 5f, 10f};
    private static final int[] BPRESETS = {2, 4, 7, 10, 15};
    private static final String[] BMODES = {"ВОКРУГ", "ДО БЕДРОКА", "ВПЕРЕД"};
    private static final int[] SPAM_INT = {1, 2, 3, 5, 10};
    private static final int[] SPAM_LIM = {10, 50, 100, 500, 0};
    private static final int FILL_LIMIT = 32768;

    // ---- поля ввода
    private EditBox nickBox, spamBox, searchBox;
    private int dragging = 0;                // 1 - ползунок роста, 2 - ползунок радиуса
    private int scroll = 0;
    private String status = "";
    private int statusColor = GRAY;
    private long statusTime = 0;
    private final List<String> players = new ArrayList<>();

    // ---- геометрия
    private static final int CW = 118, CGAP = 8, ROWH = 15, TOP = 12, HDR = 16;
    private static final int HEAD = 30;
    private static final int COLS_BOTTOM = 102;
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

        spamBox = new EditBox(font, 0, 0, 100, 16, Component.literal("Спам"));
        spamBox.setMaxLength(256);
        spamBox.setBordered(false);
        spamBox.setHint(Component.literal("что писать в чат"));
        spamBox.setValue(Spam.text);
        spamBox.setResponder(s -> Spam.text = s);
        addRenderableWidget(spamBox);

        searchBox = new EditBox(font, 0, 0, CW - 12, 14, Component.literal("Поиск"));
        searchBox.setMaxLength(24);
        searchBox.setBordered(false);
        searchBox.setHint(Component.literal("поиск"));
        addRenderableWidget(searchBox);

        refresh();
        layout();
    }

    private int colX(int i) {
        int total = COLS.length * CW + (COLS.length - 1) * CGAP;
        return (width - total) / 2 + i * (CW + CGAP);
    }

    private void layout() {
        ph = switch (openMod) {
            case 0 -> HEAD + 274;
            case 1 -> HEAD + 196;
            case 2 -> HEAD + 236;
            default -> 0;
        };
        px = (width - pw) / 2;
        py = COLS_BOTTOM + 14;
        if (py + ph > height - 14) py = Math.max(4, height - ph - 14);

        nickBox.setVisible(openMod == 0);
        nickBox.setX(px + 28);
        nickBox.setY(py + HEAD + 215);
        nickBox.setWidth(pw - 56);

        spamBox.setVisible(openMod == 2);
        spamBox.setX(px + 28);
        spamBox.setY(py + HEAD + 34);
        spamBox.setWidth(pw - 56);

        searchBox.setX(colX(3) + 6);
        searchBox.setY(TOP + HDR + 6);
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

    /** Команды /fill для текущих настроек. Для «до бедрока» область режется на слои по лимиту /fill. */
    private List<String> breakCommands() {
        List<String> out = new ArrayList<>();
        int r = breakR, w = breakWidth();
        var mc = Minecraft.getInstance();
        switch (breakMode) {
            case 0 -> out.add("fill ~-" + r + " ~-" + r + " ~-" + r + " ~" + r + " ~" + r + " ~" + r + " air destroy");
            case 1 -> {
                if (mc.player == null || mc.level == null) break;
                int yTop = mc.player.blockPosition().getY() - 1;      // начиная с блока под ногами
                int yBot = mc.level.getMinY() + 5;                     // выше слоя бедрока
                int h = Math.max(1, FILL_LIMIT / (w * w));
                for (int hi = yTop; hi >= yBot; hi -= h) {
                    int lo = Math.max(yBot, hi - h + 1);
                    out.add("fill ~-" + r + " " + hi + " ~-" + r + " ~" + r + " " + lo + " ~" + r + " air destroy");
                }
            }
            default -> {
                int d = Math.max(1, Math.min(w * 2, FILL_LIMIT / (w * w)));
                out.add("fill ^-" + r + " ^-" + r + " ^1 ^" + r + " ^" + r + " ^" + d + " air destroy");
            }
        }
        return out;
    }

    private long breakBlocks() {
        int w = breakWidth();
        var mc = Minecraft.getInstance();
        if (breakMode == 0) return (long) w * w * w;
        if (breakMode == 1) {
            if (mc.player == null || mc.level == null) return 0;
            int depth = mc.player.blockPosition().getY() - 1 - (mc.level.getMinY() + 5) + 1;
            return (long) w * w * Math.max(0, depth);
        }
        return (long) w * w * Math.max(1, Math.min(w * 2, FILL_LIMIT / (w * w)));
    }

    private void doBreak() {
        List<String> cmds = breakCommands();
        if (cmds.isEmpty()) { say("Ниже уже нечего ломать", RED); return; }
        XSizeClient.enqueue(cmds);
        say("Ломание: " + breakBlocks() + " блоков, команд: " + cmds.size() + "  (нужны права оператора)", GREEN);
    }

    // ================================================================ СПАМ
    private void toggleSpam() {
        if (Spam.running) { Spam.stop(); say("Спам остановлен, отправлено: " + Spam.sent, GRAY); return; }
        if (Spam.text.isBlank()) {
            openMod = 2; layout();
            say("Сначала впиши, что спамить", RED);
            return;
        }
        Spam.start();
        say("Спам запущен (права оператора не нужны)", GREEN);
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

    private boolean modActive(int m) {
        return m == 0 ? active : m == 2 && Spam.running;
    }

    private int modRowY(int m) {
        return TOP + HDR + 2 + ROWH * 0;     // в каждой колонке пока по одному модулю
    }

    private boolean matchesSearch(int m) {
        String q = searchBox == null ? "" : searchBox.getValue().trim().toLowerCase(Locale.ROOT);
        return q.isEmpty() || MODS[m].toLowerCase(Locale.ROOT).contains(q);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        g.fill(0, 0, width, height, SHADE);
        MatrixRain.draw(g, font, width, height, 0.6f);

        // ---- колонки
        boolean searching = !searchBox.getValue().isBlank();
        for (int c = 0; c < COLS.length; c++) {
            int x = colX(c);
            int rows = c == 3 ? 1 : 1;
            int bodyH = c == 3 ? 26 + (searching ? 3 * ROWH : 0) : rows * ROWH + 4;
            g.fill(x, TOP, x + CW, TOP + HDR, HEAD_BG);
            textC(g, COLS[c], x + CW / 2, TOP + 4, WHITE);
            g.fill(x, TOP + HDR, x + CW, TOP + HDR + bodyH, COL_BG);
            if (c == 3) {
                g.fill(x + 4, TOP + HDR + 4, x + CW - 4, TOP + HDR + 22, 0xFF000000);
                g.fill(x + 4, TOP + HDR + 22, x + CW - 4, TOP + HDR + 23, 0xFF3A2D66);
                if (searching) {
                    int n = 0;
                    for (int m = 0; m < MODS.length && n < 3; m++) {
                        if (!matchesSearch(m)) continue;
                        int ry = TOP + HDR + 26 + n * ROWH;
                        boolean hov = in(mx, my, x, ry, CW, ROWH);
                        if (hov) g.fill(x, ry, x + CW, ry + ROWH, ROW_HOVER);
                        text(g, MODS[m], x + 6, ry + 4, CYAN);
                        n++;
                    }
                }
            }
        }
        for (int m = 0; m < MODS.length; m++) {
            int x = colX(MOD_COL[m]);
            int ry = modRowY(m);
            boolean on = modActive(m);
            boolean hov = in(mx, my, x, ry, CW, ROWH);
            if (on) g.fill(x, ry, x + CW, ry + ROWH, ROW_ON);
            else if (hov) g.fill(x, ry, x + CW, ry + ROWH, ROW_HOVER);
            if (on) g.fill(x, ry, x + 2, ry + ROWH, PURPLE);
            int col = !matchesSearch(m) ? 0xFF55556E : on ? WHITE : openMod == m ? CYAN : 0xFFC9C9E6;
            text(g, MODS[m], x + 6, ry + 4, col);
            if (openMod == m) g.fill(x + CW - 4, ry + 4, x + CW - 2, ry + ROWH - 4, CYAN);
        }
        String hint = "ЛКМ - включить, ПКМ - настройки";
        textC(g, hint, width / 2, TOP + HDR + 40, GRAY);

        // ---- панель настроек
        if (openMod >= 0) {
            rr(g, px - 1, py - 1, pw + 2, ph + 2, 11, 0xFF3A2D66);
            rr(g, px, py, pw, ph, 10, PANEL);
            text(g, "X", px + 16, py + 12, PURPLE);
            text(g, "SIZE", px + 28, py + 12, CYAN);
            String title = MODS[openMod];
            text(g, title, px + pw - 16 - tw(title), py + 12, WHITE);
            g.fill(px + 14, py + 30, px + pw - 14, py + 31, LINE);
            switch (openMod) {
                case 0 -> drawGrowth(g, mx, my);
                case 1 -> drawBreak(g, mx, my);
                default -> drawSpam(g, mx, my);
            }
        }

        if (System.currentTimeMillis() - statusTime < 5000 && !status.isEmpty()) {
            textC(g, status, width / 2, height - 14, statusColor);
        }
        super.render(g, mx, my, delta);
    }

    private void drawGrowth(GuiGraphics g, int mx, int my) {
        int y = py + HEAD;
        text(g, "КАКОЙ РОСТ", px + 16, y + 12, GRAY);
        String val = "x" + fmt(size) + (active ? "  ВКЛ" : "");
        text(g, val, px + pw - 16 - tw(val), y + 12, active ? GREEN : CYAN);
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
            text(g, more, px + 76, y2 + 10, GRAY);
        }
        rr(g, px + 22, y + 208, pw - 44, 26, 7, ROW);
        textC(g, "ОБНОВИТЬ СПИСОК", px + pw / 2, y + 245,
                in(mx, my, px + 22, y + 238, pw - 44, 24) ? WHITE : GRAY);
    }

    private void drawBreak(GuiGraphics g, int mx, int my) {
        int y = py + HEAD;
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
        int cmds = breakCommands().size();
        textC(g, breakWidth() + "x" + breakWidth() + "  =  " + breakBlocks() + " блоков", px + pw / 2, y + 144, CYAN);
        textC(g, "команд: " + cmds + (breakMode == 1 ? "  (вниз до бедрока)" : ""), px + pw / 2, y + 160, GRAY);
        textC(g, "ломает всё, включая землю под ногами", px + pw / 2, y + 176, GRAY);
    }

    private void drawSpam(GuiGraphics g, int mx, int my) {
        int y = py + HEAD;
        text(g, "ЧТО СПАМИТЬ", px + 16, y + 12, GRAY);
        rr(g, px + 22, y + 28, pw - 44, 26, 7, ROW);

        text(g, "ИНТЕРВАЛ", px + 16, y + 66, GRAY);
        String iv = Spam.intervalSec + " с";
        text(g, iv, px + pw - 16 - tw(iv), y + 66, CYAN);
        int cw = (pw - 56 - 4 * 6) / 5;
        int bx = px + 28;
        for (int s : SPAM_INT) {
            chip(g, bx, y + 82, cw, 18, s + " с", Spam.intervalSec == s, mx, my);
            bx += cw + 6;
        }

        text(g, "СКОЛЬКО РАЗ", px + 16, y + 112, GRAY);
        bx = px + 28;
        for (int n : SPAM_LIM) {
            chip(g, bx, y + 128, cw, 18, n == 0 ? "ВСЕГДА" : String.valueOf(n), Spam.limit == n, mx, my);
            bx += cw + 6;
        }

        boolean run = Spam.running;
        boolean hov = in(mx, my, px + 28, y + 162, pw - 56, 28);
        rr(g, px + 28, y + 162, pw - 56, 28, 8, run ? RED : hov ? 0xFFC58BFF : PURPLE);
        textC(g, run ? "СТОП" : "СТАРТ", px + pw / 2, y + 172, 0xFF14101F);

        textC(g, "отправлено: " + Spam.sent + (run ? "  идёт..." : ""), px + pw / 2, y + 200, run ? GREEN : GRAY);
        textC(g, "права оператора не нужны. слишком часто - сервер кикнет", px + pw / 2, y + 216, GRAY);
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

        // ---- модули в колонках
        for (int m = 0; m < MODS.length; m++) {
            if (!in(mx, my, colX(MOD_COL[m]), modRowY(m), CW, ROWH)) continue;
            if (button == 0) {
                if (m == 0) toggleGrowth();
                else if (m == 1) doBreak();
                else toggleSpam();
            } else if (button == 1) {
                openMod = openMod == m ? -1 : m;
                layout();
            }
            return true;
        }
        // ---- результаты поиска
        if (!searchBox.getValue().isBlank() && button == 0) {
            int n = 0;
            for (int m = 0; m < MODS.length && n < 3; m++) {
                if (!matchesSearch(m)) continue;
                if (in(mx, my, colX(3), TOP + HDR + 26 + n * ROWH, CW, ROWH)) {
                    openMod = m; layout(); return true;
                }
                n++;
            }
        }
        if (button != 0 || openMod < 0) return super.mouseClicked(event, doubleClick);
        int y = py + HEAD;

        if (openMod == 0) {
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
        } else if (openMod == 1) {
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
        } else if (openMod == 2) {
            int cw = (pw - 56 - 4 * 6) / 5;
            int bx = px + 28;
            for (int s : SPAM_INT) {
                if (in(mx, my, bx, y + 82, cw, 18)) { Spam.intervalSec = s; return true; }
                bx += cw + 6;
            }
            bx = px + 28;
            for (int n : SPAM_LIM) {
                if (in(mx, my, bx, y + 128, cw, 18)) { Spam.limit = n; return true; }
                bx += cw + 6;
            }
            if (in(mx, my, px + 28, y + 162, pw - 56, 28)) { toggleSpam(); return true; }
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
        if (openMod == 0) {
            scroll = Math.max(0, Math.min(Math.max(0, players.size() - ROWS), scroll - (int) Math.signum(dy)));
        }
        return true;
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        int key = event.key();
        boolean enter = key == 257 || key == 335;
        if (enter && nickBox.isFocused()) {
            if (!nickBox.getValue().isBlank()) { mode = Mode.PLAYER; targetName = nickBox.getValue().trim(); }
            nickBox.setFocused(false);
            reapply();
            return true;
        }
        if (enter && spamBox.isFocused()) {
            spamBox.setFocused(false);
            if (!Spam.running) toggleSpam();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
