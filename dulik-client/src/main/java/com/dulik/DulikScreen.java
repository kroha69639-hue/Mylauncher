package com.dulik;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Меню: пять тёмных колонок-категорий. ЛКМ по модулю: вкл/выкл. ПКМ: настройки
 * (у KillAura открывается отдельное окно с режимами Legit / HVH). СКМ: назначить клавишу.
 */
public class DulikScreen extends Screen {
    static final String[] CATS = {"Combat", "Movement", "Player", "Misc", "Visuals", "Bot"};
    private static final int GAP = 6, HDR = 20, ROW = 16, SROW = 14;
    static final int PANEL = 0xE60A0C13, HEAD = 0xF00F121C, LINE = 0xFF222633, TXT = 0xFFE9E9F2, DIM = 0xFF7C7C8E, SUB = 0xFF16161C, HOV = 0xFF1C1C25;
    private int CW = 112; private float k = 1f;

    private static Module open;
    private final List<int[]> hitsMod = new ArrayList<>(), hitsSet = new ArrayList<>(); private final List<Setting> hitsSetS = new ArrayList<>();
    private int[] themeBtn = new int[4];
    private Setting drag; private int dragX, dragW;
    private Module binding;
    private KillAuraWindow ka;
    private long cwStamp; private int cwLast = 112;
    private String query = ""; private int[] aiBtn = new int[4], cfgBtn = new int[4]; private String tip = "";
    private static boolean match(Module m, String q) { return q.isEmpty() || m.name.toLowerCase(java.util.Locale.ROOT).contains(q) || m.category.toLowerCase(java.util.Locale.ROOT).contains(q); }

    private final long opened0 = System.nanoTime();
    public DulikScreen() { super(Component.literal("Dulik Client")); }

    @Override public void render(GuiGraphics g, int mx, int my, float dt) {
        double fa = Math.min(1, (System.nanoTime() - opened0) / 2.5e8);
        if (minecraft != null && minecraft.level != null) g.fillGradient(0, 0, width, height, Draw.mulA(0x30000000, fa), Draw.mulA(0x70000000, fa));   // в мире видно игру, как в примере
        else if (MenuBg.draw(g, width, height, 0.6 * fa)) g.fill(0, 0, width, height, Draw.mulA(0x66000000, fa)); else g.fill(0, 0, width, height, Draw.mulA(0x88000000, fa));
        hitsMod.clear(); hitsSet.clear(); hitsSetS.clear(); tip = "";
        final int acc = Theme.acc();
        long nowMs = System.currentTimeMillis();
        if (nowMs - cwStamp > 400 || cwStamp == 0) {
        int need0 = 104;
        for (Module m : ModuleManager.ALL) {
            need0 = Math.max(need0, Draw.tw(m.name) + 44);
            if (m instanceof KillAura) continue;
            for (Setting st : m.settings) {
                int sw = Draw.tw(st.text());
                if (st.type == Setting.Type.MODE) for (String o : st.opts) sw = Math.max(sw, Draw.tw(o));
                need0 = Math.max(need0, Draw.tw(st.name) + sw + 34);
            }
        }
        CW = Math.max(CW, need0); cwStamp = nowMs; cwLast = CW; }
        else CW = cwLast;
        int needPre = 0;
        for (int c = 0; c < CATS.length; c++) { int bh = 10; for (Module m : ModuleManager.ALL) if (m.category.equals(CATS[c])) bh += ROW + (m == open ? openH(m) : 0); needPre = Math.max(needPre, HDR + bh); }
        k = Math.max(0.35f, Math.min(1.4f, Math.min(width * 0.62f / (CATS.length * CW + (CATS.length - 1) * GAP), height / (Math.max(needPre, 150) + 120f))));
        final int vw = Math.round(width / k), vh = Math.round(height / k);
        mx = Math.round(mx / k); my = Math.round(my / k);
        g.pose().pushMatrix(); g.pose().scale(k, k);

        final int gsz = Draw.gs(); final double tnow = System.nanoTime() / 1e9;
        g.pose().pushMatrix(); g.pose().scale(1f / (gsz * k), 1f / (gsz * k));
        for (int i = 0; i < 46; i++) {
            double z = fr(Math.sin(i * 5.7) * 1e2), fx = fr(Math.sin(i * 12.9898) * 43758.5453), sp = 0.05 + 0.08 * z;
            double xx = (fx * width + Math.sin(tnow * (0.4 + z) + i) * 14) * gsz, yy = ((tnow * sp + fr(Math.sin(i * 78.233) * 24634.6345)) % 1.0) * height * gsz;
            Draw.discPx(g, xx, yy, (0.6 + z * 1.2) * gsz, ((int) (60 + 90 * z) << 24) | 0xFFFFFF);
        }
        g.pose().popMatrix();
        int total = CATS.length * CW + (CATS.length - 1) * GAP, x0 = (vw - total) / 2;
        int need = 0;
        for (int c = 0; c < CATS.length; c++) {
            int bh = 10;
            for (Module m : ModuleManager.ALL) if (m.category.equals(CATS[c])) bh += ROW + (m == open ? openH(m) : 0);
            need = Math.max(need, HDR + bh);
        }
        int ph = Math.max(need, (int) (vh * 0.48)), top = Math.max(44, (int) (vh * 0.2));

        // Themes
        themeBtn = new int[]{6, 6, 84, 16};
        Draw.rr(g, 6, 6, 84, 16, 4, HEAD); Draw.text(g, "Themes: " + Theme.N[Theme.i], 12, 9, acc);
        // KeyBinds
        int ky = 26; Draw.rr(g, 6, ky, 84, 16, 4, HEAD); Draw.text(g, "KeyBinds", 6 + 42 - Draw.tw("KeyBinds") / 2, ky + 3, TXT);
        int ay = ky + 19;
        for (Module m : ModuleManager.ALL) if (m.key >= 0) {
            Draw.rr(g, 6, ay, 84, 14, 3, PANEL); Draw.text(g, m.name, 11, ay + 2, m.on ? acc : DIM);
            String kn = keyName(m.key); Draw.text(g, kn, 86 - Draw.tw(kn), ay + 2, DIM); ay += 16;
        }
        if (minecraft != null && minecraft.player != null)
            Draw.text(g, String.format(java.util.Locale.ROOT, "x: %d  y: %d  z: %d", (int) minecraft.player.getX(), (int) minecraft.player.getY(), (int) minecraft.player.getZ()), 8, vh - 12, TXT);

        for (int c = 0; c < CATS.length; c++) {
            int x = x0 + c * (CW + GAP);
            List<Module> mods = new ArrayList<>();
            for (Module m : ModuleManager.ALL) if (m.category.equals(CATS[c]) && match(m, query)) mods.add(m);
            double ce = Math.max(0, Math.min(1, ((System.nanoTime() - opened0) / 1e9 - c * 0.05) / 0.28)); ce = 1 - (1 - ce) * (1 - ce) * (1 - ce);
            g.pose().pushMatrix(); g.pose().translate(0f, (float) ((1 - ce) * 14));
            Draw.rr(g, x - 1, top - 1, CW + 2, ph + 2, 7, (acc & 0x00FFFFFF) | 0x26000000);
            Draw.rr(g, x, top, CW, ph, 6, PANEL);
            Draw.rr(g, x, top, CW, HDR, 6, HEAD); g.fill(x, top + HDR - 4, x + CW, top + HDR, HEAD);
            g.fill(x + 10, top + HDR, x + CW - 10, top + HDR + 1, LINE);
            Draw.text(g, CATS[c], x + CW / 2 - Draw.tw(CATS[c]) / 2 + 5, top + 6, TXT);
            Draw.rrf(g, x + CW / 2 - Draw.tw(CATS[c]) / 2 - 8, top + 7, 7, 7, 2, acc);
            int y = top + HDR + 5;
            for (Module m : mods) {
                boolean hov = Draw.in(mx, my, x + 5, y, CW - 10, ROW - 2);
                if (hov) Draw.rrf(g, x + 4, y, CW - 8, ROW - 2, 4, 0x1CFFFFFF);
                Draw.text(g, m == binding ? "press key..." : m.name, x + 10, y + 4, m.on ? 0xFFFFFFFF : 0xFF9A9CB0);
                if (m.on) { Draw.rrf(g, x + CW - 17, y + 3, 9, 9, 4, (acc & 0x00FFFFFF) | 0x55000000); Draw.rrf(g, x + CW - 15, y + 5, 5, 5, 2, acc); }
                else { Draw.rrf(g, x + CW - 16, y + 4, 7, 7, 3, 0xFF3A3E52); Draw.rrf(g, x + CW - 15, y + 5, 5, 5, 2, 0xFF12141D); }
                if (hov) tip = m.desc;
                hitsMod.add(new int[]{x + 5, y, CW - 10, ROW - 2, ModuleManager.ALL.indexOf(m)});
                y += ROW;
                if (m == open) {
                    for (Setting st : items(m)) {
                        int mi = ModuleManager.ALL.indexOf(m);
                        if (st.type == Setting.Type.MODE) {
                            Draw.text(g, st.name, x + 10, y + 3, DIM); y += SROW;
                            int cx = x + 8, maxX = x + CW - 8, cy = y;
                            for (int o = 0; o < st.opts.length; o++) {
                                int w = Draw.tw(st.opts[o]) + 8; if (cx > x + 8 && cx + w > maxX) { cx = x + 8; cy += 13; }
                                boolean sel = st.idx == o, hv = Draw.in(mx, my, cx, cy, w, 12);
                                Draw.rrf(g, cx, cy, w, 12, 5, sel ? (acc & 0x00FFFFFF) | 0xFF000000 : hv ? 0xFF2A2E42 : 0xFF181B28);
                                Draw.text(g, st.opts[o], cx + 4, cy + 2, sel ? 0xFF0A0A10 : 0xFFA9ABC0);
                                hitsSet.add(new int[]{cx, cy, w, 12, mi, 0, o}); hitsSetS.add(st); cx += w + 3;
                            }
                            y = cy + 13 + 2; continue;
                        }
                        Draw.text(g, st.name, x + 10, y + 3, DIM);
                        String v = st.text();
                        Draw.text(g, v, x + CW - 10 - Draw.tw(v), y + 3, st.type == Setting.Type.BOOL && !st.on ? DIM : TXT);
                        if (st.type == Setting.Type.NUM) {
                            int tx = x + 10, tww = CW - 20; double f = (st.val - st.min) / (st.max - st.min);
                            g.fill(tx, y + SROW - 3, tx + tww, y + SROW - 2, LINE); g.fill(tx, y + SROW - 3, tx + (int) (tww * f), y + SROW - 2, acc);
                        }
                        hitsSet.add(new int[]{x + 5, y, CW - 10, SROW, mi, 0, -1}); hitsSetS.add(st);
                        y += SROW;
                    }
                    y += 8;
                }
            }
            g.pose().popMatrix();
        }
        Draw.text(g, "Dulik Client", vw / 2 - Draw.tw("Dulik Client") / 2, top - 36, acc);
        String qs = query.isEmpty() ? "Search..." : query + (System.currentTimeMillis() / 500 % 2 == 0 ? "_" : ""); int qw = Math.max(120, Draw.tw(qs) + 16);
        int sy = top + ph + 8; Draw.rr(g, vw / 2 - qw / 2 - 1, sy - 1, qw + 2, 17, 8, (acc & 0x00FFFFFF) | 0x30000000); Draw.rr(g, vw / 2 - qw / 2, sy, qw, 15, 7, HEAD); Draw.text(g, qs, vw / 2 - Draw.tw(qs) / 2, sy + 3, query.isEmpty() ? DIM : TXT);
        aiBtn = new int[]{vw - 58, 6, 52, 16}; cfgBtn = new int[]{vw - 58 - 66, 6, 62, 16};
        Draw.rr(g, aiBtn[0], aiBtn[1], aiBtn[2], aiBtn[3], 5, Draw.in(mx, my, aiBtn[0], aiBtn[1], aiBtn[2], aiBtn[3]) ? HOV : HEAD); Draw.text(g, "AI", aiBtn[0] + 26 - Draw.tw("AI") / 2, 9, acc);
        Draw.rr(g, cfgBtn[0], cfgBtn[1], cfgBtn[2], cfgBtn[3], 5, Draw.in(mx, my, cfgBtn[0], cfgBtn[1], cfgBtn[2], cfgBtn[3]) ? HOV : HEAD); Draw.text(g, "Configs", cfgBtn[0] + 31 - Draw.tw("Configs") / 2, 9, TXT);
        int onN = 0; for (Module m : ModuleManager.ALL) if (m.on) onN++;
        Draw.text(g, "включено: " + onN + " / " + ModuleManager.ALL.size(), vw - 8 - Draw.tw("включено: " + onN + " / " + ModuleManager.ALL.size()), vh - 12, DIM);
        // значок и дед мороз (физические пиксели)
        g.pose().pushMatrix(); g.pose().scale(1f / (gsz * k), 1f / (gsz * k)); final double kk = gsz * k;
        SantaSit.logo(g, (int) ((vw / 2.0 - Draw.tw("Dulik Client") / 2.0 - 12) * kk), (int) ((top - 31) * kk), (int) (30 * kk));
        SantaSit.draw(g, (int) ((x0 + total - 34) * kk), (int) (top * kk), (int) (42 * kk), tnow);
        g.pose().popMatrix();
        String hint = "LMB toggle    RMB settings    MMB bind key";
        Draw.text(g, hint, vw / 2 - Draw.tw(hint) / 2, top + ph + 28, DIM);
        if (!tip.isEmpty() && ka == null) { int tw2 = Draw.tw(tip) + 12, tx = Math.min(vw - tw2 - 4, mx + 10), ty = Math.min(vh - 20, my + 14); Draw.rr(g, tx, ty, tw2, 15, 5, 0xF0101018); Draw.text(g, tip, tx + 6, ty + 4, TXT); }
        if (ka != null) ka.render(g, vw, vh, mx, my);
        g.pose().popMatrix();
    }

    /** Что показывать в раскрытом модуле (у KillAura: режим, ротация, её параметры, общие настройки выбранного режима). */
    static List<Setting> items(Module m) {
        if (m instanceof KillAura ka) { int md = ka.mode.i(); List<Setting> l = new ArrayList<>(); l.add(ka.mode); l.add(ka.rotSel(md)); l.addAll(ka.rotParams(md)); l.addAll(ka.general(md)); return l; }
        return m.settings;
    }
    private int chipLines(Setting st) {
        int lines = 1, cx = 0, maxW = CW - 18;
        for (String o : st.opts) { int w = Draw.tw(o) + 8; if (cx > 0 && cx + w > maxW) { lines++; cx = 0; } cx += w + 3; }
        return lines;
    }
    private int itemH(Setting st) { return st.type == Setting.Type.MODE ? SROW + chipLines(st) * 13 + 2 : SROW; }
    private int openH(Module m) { int h = 8; for (Setting st : items(m)) h += itemH(st); return h; }

    static String keyName(int key) {
        String n = GLFW.glfwGetKeyName(key, 0);
        if (n != null) return n.toUpperCase();
        return switch (key) {
            case GLFW.GLFW_KEY_RIGHT_SHIFT -> "RSHIFT"; case GLFW.GLFW_KEY_LEFT_SHIFT -> "LSHIFT"; case GLFW.GLFW_KEY_LEFT_CONTROL -> "LCTRL";
            case GLFW.GLFW_KEY_LEFT_ALT -> "LALT"; case GLFW.GLFW_KEY_SPACE -> "SPACE"; case GLFW.GLFW_KEY_TAB -> "TAB"; default -> "K" + key;
        };
    }

    static void setNum(Setting s, double mx, int x, int w) {
        double f = Math.max(0, Math.min(1, (mx - x) / w)); double v = s.min + f * (s.max - s.min);
        s.val = Math.round(v / s.step) * s.step;
        s.val = Math.max(s.min, Math.min(s.max, s.val));
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        double mx = e.x() / k, my = e.y() / k; int b = e.button();
        if (ka != null) { if (ka.click(mx, my, b)) return true; if (!ka.inside(mx, my)) ka = null; return true; }
        if (Draw.in(mx, my, aiBtn[0], aiBtn[1], aiBtn[2], aiBtn[3])) { minecraft.setScreen(new AiScreen(this)); return true; }
        if (Draw.in(mx, my, cfgBtn[0], cfgBtn[1], cfgBtn[2], cfgBtn[3])) { minecraft.setScreen(new ConfigScreen(this)); return true; }
        if (Draw.in(mx, my, themeBtn[0], themeBtn[1], themeBtn[2], themeBtn[3])) { Theme.i = (Theme.i + (b == 1 ? Theme.C.length - 1 : 1)) % Theme.C.length; return true; }
        for (int hi = 0; hi < hitsSet.size(); hi++) { int[] h = hitsSet.get(hi); if (!Draw.in(mx, my, h[0], h[1], h[2], h[3])) continue;
            Setting s = hitsSetS.get(hi);
            switch (s.type) {
                case BOOL -> s.on = !s.on;
                case MODE -> { if (h[6] >= 0) s.idx = h[6]; else s.idx = (s.idx + (b == 1 ? s.opts.length - 1 : 1)) % s.opts.length; }
                case NUM -> { drag = s; dragX = h[0] + 5; dragW = h[2] - 10; setNum(s, mx, dragX, dragW); }
            }
            return true;
        }
        }
        for (int[] h : hitsMod) if (Draw.in(mx, my, h[0], h[1], h[2], h[3])) {
            Module m = ModuleManager.ALL.get(h[4]);
            if (b == 0) m.toggle();
            else if (b == 1) { if (m instanceof ChessMod) minecraft.setScreen(new ChessScreen()); else if (m instanceof BotMod) minecraft.setScreen(new BotScreen(this)); else open = open == m ? null : m; }
            else if (b == 2) binding = m;
            return true;
        }
        return super.mouseClicked(e, dbl);
    }
    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (drag != null) { setNum(drag, e.x() / k, dragX, dragW); return true; }
        if (ka != null && ka.drag(e.x() / k)) return true;
        return super.mouseDragged(e, dx, dy);
    }
    @Override public boolean mouseReleased(MouseButtonEvent e) { drag = null; if (ka != null) ka.release(); return super.mouseReleased(e); }
    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (ka != null) { ka.scroll(sy); return true; }
        return super.mouseScrolled(mx, my, sx, sy);
    }
    @Override public boolean keyPressed(KeyEvent e) {
        if (binding != null) {
            int key = e.key();
            binding.key = (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE) ? -1 : key;
            binding = null; return true;
        }
        if (e.key() == GLFW.GLFW_KEY_ESCAPE && ka != null) { ka = null; return true; }
        if (ka == null && !query.isEmpty()) {
            if (e.key() == GLFW.GLFW_KEY_ESCAPE) { query = ""; return true; }
            if (e.key() == GLFW.GLFW_KEY_BACKSPACE) { query = query.substring(0, query.length() - 1); return true; }
        }
        return super.keyPressed(e);
    }
    @Override public boolean charTyped(net.minecraft.client.input.CharacterEvent e) {
        if (binding == null && ka == null && query.length() < 20) { int cp = e.codepoint(); if (cp >= 32 && cp != 127) { query += new String(Character.toChars(cp)).toLowerCase(java.util.Locale.ROOT); return true; } }
        return super.charTyped(e);
    }
    private static double fr(double v) { return v - Math.floor(v); }
    @Override public boolean isPauseScreen() { return false; }

    /** Окно KillAura: вкладки Legit / HVH; плашки ротаций (у каждой свои настройки); общие настройки режима. */
    static final class KillAuraWindow {
        private final KillAura m;
        private static final int W = 244, RH = 16; private int x, y, h, scroll, maxScroll;
        private final List<Object[]> hits = new ArrayList<>(); // {int[] rect, Object what}
        private Setting dragS; private int dX, dW;

        KillAuraWindow(KillAura m) { this.m = m; }
        boolean inside(double mx, double my) { return Draw.in(mx, my, x, y, W, h); }

        void render(GuiGraphics g, int vw, int vh, int mx, int my) {
            final int acc = Theme.acc();
            hits.clear();
            h = Math.min(vh - 30, 330); x = (vw - W) / 2; y = (vh - h) / 2;
            g.fill(0, 0, vw, vh, 0x66000000);
            Draw.rr(g, x - 2, y - 2, W + 4, h + 4, 9, acc & 0x00FFFFFF | 0x55000000);
            Draw.rr(g, x, y, W, h, 8, 0xF20C0C10);
            Draw.rr(g, x, y, W, 24, 8, HEAD); g.fill(x, y + 16, x + W, y + 24, HEAD);
            Draw.text(g, "KillAura", x + 10, y + 8, TXT);
            int sx = x + W - 38, sy = y + 6;
            Draw.rr(g, sx, sy, 28, 12, 6, m.on ? acc : LINE); Draw.rr(g, m.on ? sx + 16 : sx + 2, sy + 2, 10, 8, 4, TXT);
            hits.add(new Object[]{new int[]{sx, sy, 28, 12}, "toggle"});
            // вкладки режимов
            int tw = (W - 30) / 2, ty = y + 30;
            for (int i = 0; i < 2; i++) {
                int tx = x + 10 + i * (tw + 10); boolean sel = m.mode.i() == i;
                Draw.rr(g, tx, ty, tw, 20, 6, sel ? acc : SUB);
                String n = i == 0 ? "Legit" : "HVH";
                Draw.text(g, n, tx + tw / 2 - Draw.tw(n) / 2, ty + 6, sel ? 0xFF0A0A0E : DIM);
                hits.add(new Object[]{new int[]{tx, ty, tw, 20}, "mode" + i});
            }
            int md = m.mode.i(); Setting rotSel = m.rotSel(md);
            // плашки ротаций выбранного режима
            Draw.text(g, "Rotation", x + 10, ty + 26, DIM);
            int cols = 4, cw = (W - 20 - (cols - 1) * 4) / cols, cy0 = ty + 38;
            for (int i = 0; i < Rotations.NAMES.length; i++) {
                int cx = x + 10 + (i % cols) * (cw + 4), cyy = cy0 + (i / cols) * 19; boolean sel = rotSel.i() == i;
                boolean hov = Draw.in(mx, my, cx, cyy, cw, 16);
                Draw.rr(g, cx, cyy, cw, 16, 5, sel ? acc : hov ? HOV : SUB);
                String n = Rotations.NAMES[i];
                Draw.text(g, n, cx + cw / 2 - Draw.tw(n) / 2, cyy + 4, sel ? 0xFF0A0A0E : TXT);
                hits.add(new Object[]{new int[]{cx, cyy, cw, 16}, "rot" + i});
            }
            // список: настройки выбранной ротации, потом общие настройки режима
            List<Object> list = new ArrayList<>();
            list.add("hdr:" + Rotations.NAMES[rotSel.i()] + (m.rotParams(md).isEmpty() ? " (no settings)" : " settings"));
            list.addAll(m.rotParams(md));
            list.add("hdr:" + (md == 0 ? "Legit" : "HVH") + " settings");
            list.addAll(m.general(md));
            int ly = cy0 + ((Rotations.NAMES.length + cols - 1) / cols) * 19 + 6, lh = y + h - ly - 8, content = list.size() * RH;
            maxScroll = Math.max(0, content - lh); scroll = Math.max(0, Math.min(maxScroll, scroll));
            int cy = ly - scroll;
            for (Object o : list) {
                if (cy >= ly - RH + 2 && cy < ly + lh) {
                    if (o instanceof String hd) {
                        if (cy >= ly) Draw.text(g, hd.substring(4), x + 12, cy + 4, acc);
                    } else {
                        Setting s = (Setting) o;
                        boolean hov = Draw.in(mx, my, x + 8, cy, W - 16, RH - 2);
                        Draw.rr(g, x + 8, cy, W - 16, RH - 2, 4, hov ? HOV : SUB);
                        Draw.text(g, s.name, x + 14, cy + 4, DIM);
                        String v = s.text();
                        Draw.text(g, v, x + W - 14 - Draw.tw(v), cy + 4, s.type == Setting.Type.BOOL && !s.on ? DIM : TXT);
                        if (s.type == Setting.Type.NUM) {
                            int tx = x + 12, tww = W - 24; double f = (s.val - s.min) / (s.max - s.min);
                            g.fill(tx, cy + RH - 4, tx + tww, cy + RH - 3, LINE); g.fill(tx, cy + RH - 4, tx + (int) (tww * f), cy + RH - 3, acc);
                        }
                        if (cy >= ly) hits.add(new Object[]{new int[]{x + 8, cy, W - 16, RH - 2}, s});
                    }
                }
                cy += RH;
            }
            if (maxScroll > 0) { int bh = Math.max(16, lh * lh / content); int by = ly + (lh - bh) * scroll / maxScroll; Draw.rr(g, x + W - 5, by, 2, bh, 1, acc); }
            String hint = "Esc / click outside - close    wheel - scroll";
            Draw.text(g, hint, x + W / 2 - Draw.tw(hint) / 2, y + h + 6, DIM);
        }

        boolean click(double mx, double my, int b) {
            for (Object[] hit : hits) {
                int[] r = (int[]) hit[0];
                if (!Draw.in(mx, my, r[0], r[1], r[2], r[3])) continue;
                Object w = hit[1];
                if (w instanceof String str) {
                    if (str.equals("toggle")) m.toggle();
                    else if (str.startsWith("rot")) { m.rotSel(m.mode.i()).idx = Integer.parseInt(str.substring(3)); scroll = 0; }
                    else { m.mode.idx = str.equals("mode0") ? 0 : 1; scroll = 0; }
                } else if (w instanceof Setting s) {
                    switch (s.type) {
                        case BOOL -> s.on = !s.on;
                        case MODE -> s.idx = (s.idx + (b == 1 ? s.opts.length - 1 : 1)) % s.opts.length;
                        case NUM -> { dragS = s; dX = r[0] + 4; dW = r[2] - 8; setNum(s, mx, dX, dW); }
                    }
                }
                return true;
            }
            return inside(mx, my);
        }
        boolean drag(double mx) { if (dragS != null) { setNum(dragS, mx, dX, dW); return true; } return false; }
        void release() { dragS = null; }
        void scroll(double sy) { scroll -= (int) (sy * 14); }
    }
}
