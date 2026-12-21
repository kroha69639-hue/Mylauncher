package com.dulik;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Экран шахмат: меню выбора соперника и доска с фигурами (рисуются сглаженно, без шрифтов). */
public class ChessScreen extends Screen {
    private static final int LIGHT = 0xFFEBECD0, DARK = 0xFF739552, PANEL = 0xEE0D0D11, TXT = 0xFFE9E9F2, DIM = 0xFF7C7C8E;
    private boolean menu; private int colorPick;             // 0 белые, 1 чёрные, 2 случайно
    private int sel = -1; private List<Integer> selMoves = new ArrayList<>();
    private EditBox nick; private final List<int[]> hits = new ArrayList<>();
    private int ox, oy, sq;

    public ChessScreen() {
        super(Component.literal("Chess"));
        if (ChessMod.I != null && !ChessMod.I.on) ChessMod.I.setOn(true);
        menu = ChessMod.game == null;
    }

    @Override protected void init() {
        nick = new EditBox(font, width / 2 - 70, height / 2 + 6, 140, 16, Component.literal("Nickname"));
        nick.setMaxLength(16); nick.setHint(Component.literal("Player nickname"));
        addRenderableWidget(nick);
    }

    private ChessGame g() { return ChessMod.game; }

    @Override public void render(GuiGraphics g, int mx, int my, float dt) {
        g.fillGradient(0, 0, width, height, 0xFF202026, 0xFF09090B);
        hits.clear(); nick.visible = menu; nick.active = menu;
        if (menu) renderMenu(g, mx, my); else renderGame(g, mx, my);
        if (menu) super.render(g, mx, my, dt);
    }

    private void button(GuiGraphics g, int x, int y, int w, int h, String s, int mx, int my, int id) {
        boolean hov = Draw.in(mx, my, x, y, w, h); hits.add(new int[]{x, y, w, h, id});
        Draw.rr(g, x, y, w, h, 5, hov ? 0xFF2B2538 : 0xFF1B1824);
        if (hov) g.fill(x + 5, y + h - 2, x + w - 5, y + h - 1, Theme.acc());
        Draw.text(g, s, x + w / 2 - Draw.tw(s) / 2, y + h / 2 - 4, hov ? 0xFFFFFFFF : 0xFFC4C0D2);
    }

    // ------------------------------------------------------------------ меню
    private void renderMenu(GuiGraphics g, int mx, int my) {
        int pw = 220, ph = 214, x = width / 2 - pw / 2, y = height / 2 - ph / 2;
        Draw.rr(g, x - 1, y - 1, pw + 2, ph + 2, 7, Theme.acc() & 0x00FFFFFF | 0x99000000); Draw.rr(g, x, y, pw, ph, 6, PANEL);
        String t = "Chess"; Draw.text(g, t, width / 2 - Draw.tw(t) / 2, y + 8, Theme.acc());
        String[] cn = {"Play as: White", "Play as: Black", "Play as: Random"};
        button(g, x + 14, y + 24, pw - 28, 18, cn[colorPick], mx, my, 1);
        button(g, x + 14, y + 48, pw - 28, 18, "Magnus Carlsen  (strong engine)", mx, my, 2);
        button(g, x + 14, y + 72, pw - 28, 18, "Beginner bot", mx, my, 3);
        String s = "or play a real player:"; Draw.text(g, s, width / 2 - Draw.tw(s) / 2, y + 102, DIM);
        nick.setX(width / 2 - 70); nick.setY(y + 116);
        button(g, x + 14, y + 140, pw - 28, 18, ChessMod.outTo != null ? "Waiting for " + ChessMod.outTo + "... (click to cancel)" : "Send invite", mx, my, 4);
        String n1 = "They need Dulik Client with Chess on."; Draw.text(g, n1, width / 2 - Draw.tw(n1) / 2, y + 166, DIM);
        if (ChessMod.game != null) button(g, x + 14, y + 184, pw - 28, 18, "Back to current game", mx, my, 5);
    }

    // ------------------------------------------------------------------ доска
    private int sqX(int s, boolean flip) { int f = s % 8; return ox + (flip ? 7 - f : f) * sq; }
    private int sqY(int s, boolean flip) { int r = s / 8; return oy + (flip ? r : 7 - r) * sq; }

    private void renderGame(GuiGraphics g, int mx, int my) {
        ChessGame gm = g(); boolean flip = !gm.humanWhite;
        sq = Math.max(20, Math.min((height - 24) / 8, (int) (width * 0.62) / 8)); int side = 150;
        ox = (width - (8 * sq + 14 + side)) / 2; oy = (height - 8 * sq) / 2;
        for (int s = 0; s < 64; s++) {
            int x = sqX(s, flip), y = sqY(s, flip), r = s / 8, f = s % 8;
            g.fill(x, y, x + sq, y + sq, ((r + f) % 2 == 0) ? DARK : LIGHT);
            if (s == gm.lastFrom || s == gm.lastTo) g.fill(x, y, x + sq, y + sq, 0x80F5F682);
            if (s == sel) g.fill(x, y, x + sq, y + sq, 0x9014B8A6);
        }
        // метки
        for (int i = 0; i < 8; i++) {
            int fs = flip ? 7 - i : i; Draw.text(g, "" + (char) ('a' + fs), ox + i * sq + sq - 9, oy + 8 * sq - 11, ((fs) % 2 == 0) ? LIGHT : DARK);
            int rs = flip ? i : 7 - i; Draw.text(g, "" + (rs + 1), ox + 3, oy + i * sq + 2, ((rs) % 2 == 1) ? DARK : LIGHT);
        }
        // король под шахом
        if (ChessEngine.inCheck(gm.pos, gm.pos.white)) for (int s = 0; s < 64; s++) if (gm.pos.b[s] == (gm.pos.white ? 6 : -6)) g.fill(sqX(s, flip), sqY(s, flip), sqX(s, flip) + sq, sqY(s, flip) + sq, 0x99FF4040);
        // фигуры
        for (int s = 0; s < 64; s++) if (gm.pos.b[s] != 0) piece(g, gm.pos.b[s], sqX(s, flip), sqY(s, flip), sq);
        // подсказки ходов
        int sc = Draw.gs(); g.pose().pushMatrix(); g.pose().scale(1f / sc, 1f / sc);
        for (int m : selMoves) {
            int t = ChessEngine.to(m); double cx = (sqX(t, flip) + sq / 2.0) * sc, cy = (sqY(t, flip) + sq / 2.0) * sc;
            boolean cap = gm.pos.b[t] != 0 || (Math.abs(gm.pos.b[ChessEngine.from(m)]) == 1 && t == gm.pos.ep);
            if (cap) { Draw.discPx(g, cx, cy, sq * sc * 0.48, 0x66D84040); Draw.discPx(g, cx, cy, sq * sc * 0.38, ((t / 8 + t % 8) % 2 == 0) ? DARK : LIGHT); piece0(g, gm.pos.b[t] != 0 ? gm.pos.b[t] : (gm.pos.b[ChessEngine.from(m)] > 0 ? -1 : 1), sqX(t, flip) * sc, sqY(t, flip) * sc, sq * sc); }
            else Draw.discPx(g, cx, cy, sq * sc * 0.16, 0x55000000);
        }
        g.pose().popMatrix();

        // правая панель
        int px = ox + 8 * sq + 14, py = oy, pw = side, ph = 8 * sq;
        Draw.rr(g, px, py, pw, ph, 6, PANEL);
        Draw.text(g, gm.oppName(), px + 10, py + 10, Theme.acc());
        Draw.text(g, "You: " + (gm.humanWhite ? "White" : "Black"), px + 10, py + 24, DIM);
        String st = gm.status(); Draw.text(g, st.length() > 24 ? st.substring(0, 24) : st, px + 10, py + 42, gm.over() ? 0xFFFFB347 : TXT);
        if (st.length() > 24) Draw.text(g, st.substring(24).trim(), px + 10, py + 54, gm.over() ? 0xFFFFB347 : TXT);
        int by = py + ph - 24;
        button(g, px + 10, by, pw - 20, 18, "Menu / new game", mx, my, 6);
        if (!gm.over()) button(g, px + 10, by - 22, pw - 20, 18, "Resign", mx, my, 7);
        // последние ходы
        int rows = Math.max(1, (ph - 80 - 60) / 11), total = gm.log.size(), start = Math.max(0, ((total + 1) / 2 - rows) * 2);
        int ly = py + 72;
        for (int i = start; i < total; i += 2) {
            String line = (i / 2 + 1) + ". " + gm.log.get(i) + (i + 1 < total ? "   " + gm.log.get(i + 1) : "");
            Draw.text(g, line, px + 10, ly, DIM); ly += 11;
        }
        if (gm.over() == false && gm.mode == ChessGame.ONLINE && !gm.humanTurn()) Draw.text(g, "Waiting for the move...", px + 10, by - 38, DIM);
    }

    // ------------------------------------------------------------------ фигуры
    private void piece(GuiGraphics g, int pc, int gx, int gy, int gsz) {
        int s = Draw.gs(); g.pose().pushMatrix(); g.pose().scale(1f / s, 1f / s);
        piece0(g, pc, gx * s, gy * s, gsz * s);
        g.pose().popMatrix();
    }
    /** Рисует фигуру в физических пикселях: сначала контур (чуть крупнее), потом заливка. */
    private void piece0(GuiGraphics g, int pc, double X, double Y, double S) {
        boolean white = pc > 0; int t = Math.abs(pc);
        int fill = white ? 0xFFF6F6F8 : 0xFF2A2A32, line = white ? 0xFF22222A : 0xFFE2E2EA;
        shapes(g, t, X, Y, S, line, 1.085, fill);
        shapes(g, t, X, Y, S, fill, 1.0, line);
    }

    private static void poly(GuiGraphics g, double X, double Y, double S, double k, int c, double... uv) {
        int n = uv.length / 2; double[] px = new double[n], py = new double[n];
        for (int i = 0; i < n; i++) { px[i] = X + (0.5 + (uv[2 * i] - 0.5) * k) * S; py[i] = Y + (0.55 + (uv[2 * i + 1] - 0.55) * k) * S; }
        Draw.polyAA(g, px, py, c);
    }
    private static void rect(GuiGraphics g, double X, double Y, double S, double k, int c, double u0, double v0, double u1, double v1) { poly(g, X, Y, S, k, c, u0, v0, u1, v0, u1, v1, u0, v1); }
    private static void disc(GuiGraphics g, double X, double Y, double S, double k, int c, double u, double v, double r) {
        Draw.discPx(g, X + (0.5 + (u - 0.5) * k) * S, Y + (0.55 + (v - 0.55) * k) * S, r * k * S, c);
    }

    private static void shapes(GuiGraphics g, int t, double X, double Y, double S, int c, double k, int eye) {
        rect(g, X, Y, S, k, c, 0.24, 0.76, 0.76, 0.85);                       // основание
        switch (t) {
            case 1 -> { disc(g, X, Y, S, k, c, 0.5, 0.33, 0.13); poly(g, X, Y, S, k, c, 0.42, 0.42, 0.58, 0.42, 0.66, 0.77, 0.34, 0.77); rect(g, X, Y, S, k, c, 0.39, 0.42, 0.61, 0.48); }
            case 2 -> { poly(g, X, Y, S, k, c, 0.29, 0.77, 0.33, 0.56, 0.42, 0.45, 0.35, 0.39, 0.40, 0.30, 0.47, 0.21, 0.52, 0.13, 0.58, 0.22, 0.70, 0.34, 0.75, 0.52, 0.69, 0.77); if (k == 1.0) disc(g, X, Y, S, 1.0, eye, 0.55, 0.29, 0.028); }
            case 3 -> { poly(g, X, Y, S, k, c, 0.50, 0.20, 0.60, 0.33, 0.62, 0.47, 0.56, 0.58, 0.65, 0.77, 0.35, 0.77, 0.44, 0.58, 0.38, 0.47, 0.40, 0.33); disc(g, X, Y, S, k, c, 0.5, 0.16, 0.05); rect(g, X, Y, S, k, c, 0.38, 0.59, 0.62, 0.64); }
            case 4 -> { poly(g, X, Y, S, k, c, 0.34, 0.34, 0.66, 0.34, 0.64, 0.77, 0.36, 0.77); rect(g, X, Y, S, k, c, 0.29, 0.30, 0.71, 0.37); rect(g, X, Y, S, k, c, 0.29, 0.19, 0.39, 0.32); rect(g, X, Y, S, k, c, 0.45, 0.19, 0.55, 0.32); rect(g, X, Y, S, k, c, 0.61, 0.19, 0.71, 0.32); }
            case 5 -> { poly(g, X, Y, S, k, c, 0.28, 0.30, 0.36, 0.53, 0.41, 0.28, 0.50, 0.53, 0.59, 0.28, 0.64, 0.53, 0.72, 0.30, 0.68, 0.77, 0.32, 0.77); disc(g, X, Y, S, k, c, 0.28, 0.27, 0.04); disc(g, X, Y, S, k, c, 0.41, 0.24, 0.04); disc(g, X, Y, S, k, c, 0.5, 0.20, 0.045); disc(g, X, Y, S, k, c, 0.59, 0.24, 0.04); disc(g, X, Y, S, k, c, 0.72, 0.27, 0.04); }
            default -> { poly(g, X, Y, S, k, c, 0.38, 0.38, 0.62, 0.38, 0.69, 0.77, 0.31, 0.77); rect(g, X, Y, S, k, c, 0.465, 0.09, 0.535, 0.37); rect(g, X, Y, S, k, c, 0.39, 0.16, 0.61, 0.23); }
        }
    }

    // ------------------------------------------------------------------ ввод
    private int squareAt(double mx, double my, boolean flip) {
        if (mx < ox || my < oy || mx >= ox + 8 * sq || my >= oy + 8 * sq) return -1;
        int col = (int) ((mx - ox) / sq), row = (int) ((my - oy) / sq);
        int f = flip ? 7 - col : col, r = flip ? row : 7 - row; return r * 8 + f;
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        double mx = e.x(), my = e.y();
        for (int[] h : hits) if (Draw.in(mx, my, h[0], h[1], h[2], h[3])) { if (action(h[4])) return true; }
        if (!menu && e.button() == 0 && g() != null && g().humanTurn()) {
            ChessGame gm = g(); int s = squareAt(mx, my, !gm.humanWhite);
            if (s >= 0) {
                int pc = gm.pos.b[s]; boolean mine = pc != 0 && (pc > 0) == gm.humanWhite;
                int chosen = -1;
                for (int m : selMoves) if (ChessEngine.to(m) == s && (ChessEngine.promo(m) == 0 || ChessEngine.promo(m) == 5)) { chosen = m; break; }
                if (sel >= 0 && chosen >= 0) {
                    if (gm.apply(chosen)) { if (gm.mode == ChessGame.ONLINE) ChessMod.send(gm.opp, gm.gid, "M", ChessEngine.uci(chosen)); }
                    sel = -1; selMoves = new ArrayList<>();
                } else if (mine) { sel = s; selMoves = gm.movesFrom(s); }
                else { sel = -1; selMoves = new ArrayList<>(); }
                return true;
            }
        }
        return super.mouseClicked(e, dbl);
    }

    private boolean action(int id) {
        switch (id) {
            case 1 -> colorPick = (colorPick + 1) % 3;
            case 2, 3 -> { ChessMod.startGame(id == 2 ? ChessGame.MAGNUS : ChessGame.DUMB, white(), null, "bot"); menu = false; sel = -1; selMoves = new ArrayList<>(); }
            case 4 -> { if (ChessMod.outTo != null) { ChessMod.outTo = null; ChessMod.note("Invite cancelled"); } else ChessMod.invite(nick.getValue().trim(), white()); }
            case 5 -> menu = false;
            case 6 -> { menu = true; }
            case 7 -> { ChessGame gm = g(); if (gm != null && !gm.over()) { gm.resign(true); if (gm.mode == ChessGame.ONLINE) ChessMod.send(gm.opp, gm.gid, "R", ""); } }
            default -> { return false; }
        }
        return true;
    }
    private boolean white() { return colorPick == 0 || (colorPick == 2 && Math.random() < 0.5); }

    @Override public boolean isPauseScreen() { return false; }
}
