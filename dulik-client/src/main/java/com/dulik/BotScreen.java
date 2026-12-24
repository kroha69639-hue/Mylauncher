package com.dulik;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.List;

/** Окно ботов: создать по нику, смотреть экран, играть за бота (WASD/мышь), чат, переключатели читов. */
public class BotScreen extends Screen {
    private final Screen parent;
    private EditBox nick, server, chat, count;
    private static String lastNick = "", lastServer = "";
    private static String sel; private String msg = "";
    private boolean control; private boolean dragging; private double lx, ly;
    private final java.util.Set<String> held = new java.util.HashSet<>();
    private static final String[] CHEATS = {"KillAura", "Spider", "Speed", "Fly", "Velocity", "AutoClicker"};
    private int vx, vy, vw, vh;
    private static final class Tex { Identifier id; DynamicTexture t; NativeImage img; int w, h; }
    private static final java.util.Map<String, Tex> TEX = new java.util.HashMap<>();
    private static int counter;

    public BotScreen(Screen parent) { super(Component.literal("bots")); this.parent = parent; }

    @Override protected void init() {
        int x = 10, y = 24;
        nick = new EditBox(font, x, y, 90, 16, Component.literal("nick")); nick.setMaxLength(16); nick.setHint(Component.literal("ник бота")); nick.setValue(lastNick);
        server = new EditBox(font, x + 96, y, 120, 16, Component.literal("server")); server.setMaxLength(64);
        String def = minecraft.getCurrentServer() != null ? minecraft.getCurrentServer().ip : "";
        server.setValue(lastServer.isEmpty() ? def : lastServer);
        count = new EditBox(font, x + 222, y, 34, 16, Component.literal("count")); count.setMaxLength(2); count.setValue("1"); count.setHint(Component.literal("шт"));
        chat = new EditBox(font, 10, height - 24, Math.max(100, width - 230), 16, Component.literal("chat")); chat.setMaxLength(256); chat.setHint(Component.literal("чат / команда боту (/cmd, .cheat)"));
        addRenderableWidget(nick); addRenderableWidget(server); addRenderableWidget(count); addRenderableWidget(chat);
        vw = width - 20; vh = Math.max(60, height - 24 - 46 - 34); vy = 62; vx = 10;
        for (BotHost.Bot b : BotHost.BOTS) { b.wantW = Math.min(1600, vw * Draw.gs()); b.wantH = vh * Draw.gs(); BotHost.send(b, "size " + b.wantW + " " + b.wantH); }
    }

    private void create() {
        lastNick = nick.getValue().trim(); lastServer = server.getValue().trim();
        int n = 1; try { n = Integer.parseInt(count.getValue().trim()); } catch (Exception ignored) {}
        int cap = BotHost.maxBots() - BotHost.alive();
        if (n < 1) n = 1;
        if (n > cap) { msg = "памяти хватит ещё на " + Math.max(0, cap) + " (каждый бот — копия игры, ~1 ГБ)"; if (cap <= 0) return; n = cap; }
        final int cnt = n; final String base = lastNick, addr = lastServer;
        if (cnt == 1) {
            String err = BotHost.spawn(base, addr); msg = err == null ? "запускаю " + base + "… (30-90 сек, окно бота свернётся само)" : err;
            if (err == null) { sel = base; nick.setValue(""); }
            return;
        }
        msg = "запускаю " + cnt + " ботов по очереди (по одному раз в 8 сек)…"; sel = base + "1";
        Thread t = new Thread(() -> {
            for (int i = 1; i <= cnt; i++) {
                String nm = (base.length() > 14 ? base.substring(0, 14) : base) + i;
                String err = BotHost.spawn(nm, addr); if (err != null) { msg = nm + ": " + err; break; }
                try { Thread.sleep(8000); } catch (InterruptedException e) { break; }
            }
        }, "dulik-bot-spawn"); t.setDaemon(true); t.start();
    }

    private BotHost.Bot cur() { BotHost.Bot b = sel == null ? null : BotHost.get(sel); if (b == null && !BotHost.BOTS.isEmpty()) { b = BotHost.BOTS.get(0); sel = b.nick; } return b; }

    private void releaseAll() { held.clear(); BotHost.Bot b = cur(); if (b != null) BotHost.send(b, "releaseall"); }

    private Tex tex(BotHost.Bot b) {
        byte[] d = b.frame; if (d == null) return TEX.get(b.nick);
        Tex t = TEX.get(b.nick);
        if (b.fresh) {
            b.fresh = false; int w = b.fw, h = b.fh;
            if (t == null || t.w != w || t.h != h) {
                if (t != null) minecraft.getTextureManager().release(t.id);
                t = new Tex(); t.w = w; t.h = h; t.id = Identifier.fromNamespaceAndPath("dulik", "bot" + (counter++));
                t.img = new NativeImage(w, h, false); final Identifier id = t.id; t.t = new DynamicTexture(() -> id.toString(), t.img);
                minecraft.getTextureManager().register(t.id, t.t); TEX.put(b.nick, t);
            }
            int k = 0; for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) { int r = d[k++] & 255, gg = d[k++] & 255, bb = d[k++] & 255; t.img.setPixel(x, y, 0xFF000000 | r << 16 | gg << 8 | bb); }
            t.t.upload();
        }
        return t;
    }

    @Override public void render(GuiGraphics g, int mx, int my, float dt) {
        final int s = Draw.gs(), acc = Theme.acc();
        g.fillGradient(0, 0, width, height, 0xCC2B2B30, 0xEE0A0A0C);
        Draw.text(g, "Боты", 10, 8, 0xFFE9E9F2);
        int bx = 272; boolean hov = Draw.in(mx, my, bx, 24, 54, 16);
        g.pose().pushMatrix(); g.pose().scale(1f / s, 1f / s);
        Draw.rrPx(g, bx * s, 24 * s, 54 * s, 16 * s, 4 * s, hov ? 0xFF3A3150 : 0xFF241F33);
        Draw.rrPx(g, vx * s - s, vy * s - s, (vw + 2) * s, (vh + 2) * s, 4 * s, control ? acc | 0xFF000000 : 0xFF2A2638);
        g.pose().popMatrix();
        Draw.text(g, "создать", bx + 27 - Draw.tw("создать") / 2, 28, 0xFFFFFFFF);
        // вкладки ботов
        int tx = 10; List<BotHost.Bot> bots = BotHost.BOTS; BotHost.Bot c = cur();
        for (BotHost.Bot b : bots) {
            int w = Draw.tw(b.nick) + 34; boolean on = b == c;
            g.pose().pushMatrix(); g.pose().scale(1f / s, 1f / s);
            Draw.rrPx(g, tx * s, 44 * s, w * s, 14 * s, 4 * s, on ? 0xFF3A3150 : 0xFF1B1824);
            Draw.discPx(g, (tx + 8) * s, 51 * s, 3 * s, b.dead ? 0xFFB04040 : b.inWorld ? 0xFF50C878 : 0xFFD9A441);
            g.pose().popMatrix();
            Draw.text(g, b.nick, tx + 16, 47, on ? 0xFFFFFFFF : 0xFFC4C0D2); Draw.text(g, "x", tx + w - 10, 47, 0xFF8F8BA3);
            tx += w + 4;
        }
        if (c != null) {
            Tex t = tex(c);
            if (t != null) {
                int iw = Math.min(vw * s, t.w), ih = (int) ((long) iw * t.h / t.w);
                g.pose().pushMatrix(); g.pose().scale(1f / s, 1f / s);
                g.blit(RenderPipelines.GUI_TEXTURED, t.id, vx * s, vy * s, 0f, 0f, t.w, t.h, t.w, t.h);
                g.pose().popMatrix();
            } else Draw.text(g, c.dead ? "бот остановлен (лог: dulik/bots/" + c.nick + "/bot.log)" : "ждём картинку бота… (" + c.status + ")", vx + 8, vy + 8, 0xFFA9A5BA);
            String st = c.nick + " · " + c.status + (c.inWorld ? String.format(" · %.0f %.0f %.0f · hp %.0f", c.x, c.y, c.z, c.hp) : "");
            Draw.text(g, st, vx + 4, vy + vh + 3, 0xFFA9A5BA);
            // чат бота (последние строки поверх картинки)
            int n = c.chat.size(), from = Math.max(0, n - 5);
            for (int i = from; i < n; i++) Draw.text(g, c.chat.get(i), vx + 4, vy + vh - 12 - (n - 1 - i) * 10, 0xFFE9E9F2);
            // читы
        }
        int hx = width - 210 + 0, hy = height - 24, ix = 0;
        for (String m : CHEATS) {
            int w = Draw.tw(m) + 10; if (hx + ix + w > width - 6) break;
            boolean on = c != null && c.mods.contains(m), h = Draw.in(mx, my, hx + ix, hy, w, 16);
            g.pose().pushMatrix(); g.pose().scale(1f / s, 1f / s);
            Draw.rrPx(g, (hx + ix) * s, hy * s, w * s, 16 * s, 4 * s, on ? (acc & 0x00FFFFFF | 0xDD000000) : h ? 0xFF2B2538 : 0xFF1B1824);
            g.pose().popMatrix();
            Draw.text(g, m, hx + ix + 5, hy + 4, 0xFFFFFFFF); ix += w + 3;
        }
        super.render(g, mx, my, dt);
        String hint = control ? "УПРАВЛЕНИЕ БОТОМ: WASD, Пробел, Shift, Ctrl; мышь — поворот; ЛКМ — удар, ПКМ — использовать; Esc — выйти из режима" : "клик по картинке — управлять ботом";
        Draw.text(g, hint, 10, height - 38 + 0, control ? acc : 0xFF8F8BA3);
        if (!msg.isEmpty()) Draw.text(g, msg, 250, 10, 0xFFD9A441);
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        double mx = e.x(), my = e.y(); int b = e.button();
        if (Draw.in(mx, my, 272, 24, 54, 16)) { create(); return true; }
        int tx = 10;
        for (BotHost.Bot bt : BotHost.BOTS) {
            int w = Draw.tw(bt.nick) + 34;
            if (Draw.in(mx, my, tx, 44, w, 14)) { if (mx > tx + w - 14) { BotHost.kill(bt); if (bt.nick.equals(sel)) sel = null; msg = "останавливаю " + bt.nick; } else { releaseAll(); sel = bt.nick; } return true; }
            tx += w + 4;
        }
        BotHost.Bot c = cur();
        int hx = width - 210, hy = height - 24, ix = 0;
        for (String m : CHEATS) {
            int w = Draw.tw(m) + 10; if (hx + ix + w > width - 6) break;
            if (Draw.in(mx, my, hx + ix, hy, w, 16)) { if (c != null) BotHost.send(c, "chat .t " + m); return true; }
            ix += w + 3;
        }
        if (c != null && Draw.in(mx, my, vx, vy, vw, vh)) {
            if (!control) { control = true; setFocused(null); return true; }
            dragging = true; lx = mx; ly = my;
            BotHost.send(c, b == 0 ? "attack" : "use");
            return true;
        }
        return super.mouseClicked(e, dbl);
    }
    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        BotHost.Bot c = cur();
        if (control && c != null) { BotHost.send(c, "look " + (float) (dx * 0.35) + " " + (float) (dy * 0.35)); return true; }
        return super.mouseDragged(e, dx, dy);
    }
    @Override public boolean mouseReleased(MouseButtonEvent e) { dragging = false; return super.mouseReleased(e); }

    private static String keyName(int k) {
        return switch (k) { case 87 -> "w"; case 65 -> "a"; case 83 -> "s"; case 68 -> "d"; case 32 -> "jump"; case 340, 344 -> "sneak"; case 341, 345 -> "sprint"; default -> null; };
    }
    @Override public boolean keyPressed(KeyEvent e) {
        BotHost.Bot c = cur();
        if (control) {
            if (e.key() == 256) { control = false; releaseAll(); return true; }
            String n = keyName(e.key());
            if (n != null && c != null) { if (held.add(n)) BotHost.send(c, "key " + n + " 1"); return true; }
            return true;
        }
        if ((e.key() == 257 || e.key() == 335) && chat.isFocused()) {
            String t = chat.getValue().trim();
            if (!t.isEmpty() && c != null) { BotHost.send(c, "chat " + t); chat.setValue(""); }
            return true;
        }
        if ((e.key() == 257 || e.key() == 335) && (nick.isFocused() || server.isFocused())) { create(); return true; }
        return super.keyPressed(e);
    }
    @Override public boolean keyReleased(KeyEvent e) {
        String n = keyName(e.key()); BotHost.Bot c = cur();
        if (control && n != null && c != null) { if (held.remove(n)) BotHost.send(c, "key " + n + " 0"); return true; }
        return super.keyReleased(e);
    }
    @Override public boolean charTyped(CharacterEvent e) { return !control && super.charTyped(e); }
    @Override public void removed() { releaseAll(); }
    @Override public void onClose() { releaseAll(); minecraft.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
