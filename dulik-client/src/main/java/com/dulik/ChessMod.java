package com.dulik;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Модуль Chess: правый клик по нему в меню открывает доску. Партия с игроком идёт личными сообщениями (/msg). */
final class ChessMod extends Module {
    static final String TAG = "~dc~";
    static ChessMod I; static ChessGame game;
    static String inFrom, inGid; static boolean inChallengerWhite; static long inAt;
    static String outTo, outGid; static boolean outChallengerWhite; static long outAt;
    static String notice = ""; static long noticeAt;

    final Setting cmd = add(Setting.mode("Whisper cmd", 0, "msg", "w", "tell", "m"));
    final Setting magnusTime = add(Setting.num("Magnus think (s)", 1, 10, 2, 1));
    private boolean wasY, wasN;

    ChessMod() { super("Chess", "Visuals", "Chess: vs Magnus Carlsen, a beginner bot, or a player with the client. Right click opens the board"); I = this; }

    static void note(String s) { notice = s; noticeAt = System.currentTimeMillis(); Minecraft mc = Minecraft.getInstance(); if (mc.player != null) mc.player.displayClientMessage(Component.literal("[Chess] " + s), false); }

    static void startGame(int mode, boolean humanWhite, String opp, String gid) { game = new ChessGame(mode, humanWhite, opp, gid); }

    static String me() { return Minecraft.getInstance().getUser().getName(); }

    static void send(String to, String gid, String type, String payload) {
        Minecraft mc = Minecraft.getInstance(); if (mc.player == null || I == null) return;
        mc.player.connection.sendCommand(I.cmd.text() + " " + to + " " + TAG + gid + "~" + me() + "~" + type + "~" + payload);
    }

    /** Пригласить игрока. whiteMe: каким цветом играет приглашающий. */
    static void invite(String nick, boolean whiteMe) {
        if (nick == null || !nick.matches("[A-Za-z0-9_]{1,16}")) { note("Type a valid nickname"); return; }
        outTo = nick; outGid = Integer.toHexString((int) (System.nanoTime() & 0xFFFFFF)); outChallengerWhite = whiteMe; outAt = System.currentTimeMillis();
        send(nick, outGid, "I", whiteMe ? "w" : "b");
        note("Invite sent to " + nick + ". Waiting for an answer...");
    }

    /** Входящее сообщение. true — это наш служебный пакет, в чат не показываем. */
    static boolean onText(String text) {
        int i = text.indexOf(TAG); if (i < 0 || I == null || !I.on) return false;
        String[] p = text.substring(i + TAG.length()).trim().split("~");
        if (p.length < 3) return true;
        final String gid = p[0], from = p[1], type = p[2], pay = p.length > 3 ? p[3] : "";
        if (from.equalsIgnoreCase(me())) return true;
        Minecraft.getInstance().execute(() -> handle(gid, from, type, pay));
        return true;
    }

    private static void handle(String gid, String from, String type, String pay) {
        switch (type) {
            case "I" -> {
                if (game != null && !game.over() && game.mode == ChessGame.ONLINE) { send(from, gid, "D", "busy"); return; }
                inFrom = from; inGid = gid; inChallengerWhite = pay.equals("w"); inAt = System.currentTimeMillis();
                note(from + " invites you to chess. Press Y to accept, N to decline");
            }
            case "A" -> {
                if (outTo == null || !gid.equals(outGid) || !from.equalsIgnoreCase(outTo)) return;
                startGame(ChessGame.ONLINE, outChallengerWhite, from, gid); outTo = null;
                note(from + " accepted. You play " + (outChallengerWhite ? "white" : "black"));
                Minecraft mc = Minecraft.getInstance(); if (mc.screen == null) mc.setScreen(new ChessScreen());
            }
            case "D" -> { if (outTo != null && gid.equals(outGid)) { outTo = null; note(from + " declined" + (pay.equals("busy") ? " (busy)" : "")); } }
            case "M" -> {
                if (game == null || game.mode != ChessGame.ONLINE || !gid.equals(game.gid) || !from.equalsIgnoreCase(game.opp) || game.pos.white == game.humanWhite) return;
                try { game.apply(ChessEngine.parse(pay)); } catch (RuntimeException ignored) {}
            }
            case "R" -> { if (game != null && game.mode == ChessGame.ONLINE && gid.equals(game.gid) && from.equalsIgnoreCase(game.opp)) { game.resign(false); note(from + " resigned"); } }
            default -> {}
        }
    }

    @Override protected void onEnable(Minecraft mc) { wasY = true; wasN = true; }

    @Override public void tick(Minecraft mc) {
        long now = System.currentTimeMillis();
        if (game != null) game.update(mc, (long) (magnusTime.d() * 1000));
        if (inFrom != null && now - inAt > 60000) { inFrom = null; note("Invite expired"); }
        if (outTo != null && now - outAt > 60000) { note("No answer from " + outTo); outTo = null; }
        long h = mc.getWindow().handle();
        boolean y = GLFW.glfwGetKey(h, GLFW.GLFW_KEY_Y) == GLFW.GLFW_PRESS, n = GLFW.glfwGetKey(h, GLFW.GLFW_KEY_N) == GLFW.GLFW_PRESS;
        if (inFrom != null && mc.screen == null) {
            if (y && !wasY) {
                send(inFrom, inGid, "A", ""); startGame(ChessGame.ONLINE, !inChallengerWhite, inFrom, inGid);
                note("You play " + (!inChallengerWhite ? "white" : "black") + " against " + inFrom); inFrom = null; mc.setScreen(new ChessScreen());
            } else if (n && !wasN) { send(inFrom, inGid, "D", ""); note("Declined"); inFrom = null; }
        }
        wasY = y; wasN = n;
    }

    /** Подсказки на HUD: приглашение, ожидание, чей ход. */
    static void hud(GuiGraphics g, Minecraft mc, int acc) {
        if (I == null || !I.on || mc.screen != null) return;
        int w = mc.getWindow().getGuiScaledWidth(); String s = null;
        if (inFrom != null) s = inFrom + " invites you to chess.   [Y] accept    [N] decline";
        else if (outTo != null) s = "Chess: waiting for " + outTo + "...";
        else if (System.currentTimeMillis() - noticeAt < 4000 && !notice.isEmpty()) s = notice;
        else if (game != null && !game.over() && game.humanTurn() && game.mode == ChessGame.ONLINE) s = "Chess: your move vs " + game.opp;
        if (s == null) return;
        int tw = Draw.tw(s) + 16, x = w / 2 - tw / 2, y = 28;
        Draw.rr(g, x, y, tw, 16, 5, 0xDD0D0D11); g.fill(x + 3, y + 3, x + 5, y + 13, acc);
        Draw.text(g, s, x + 10, y + 4, 0xFFE9E9F2);
    }
}
