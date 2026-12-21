package com.dulik;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Модуль Chess: ПКМ по нему в меню открывает доску, заявки на дуэль и друзей.
 * Дуэль с игроком идёт личными сообщениями (/msg). Чат-команды: .mah ник, .mah add ник, .mah remove ник, .mah list, .mah yes, .mah no.
 */
final class ChessMod extends Module {
    static final String TAG = "~dc~";
    static ChessMod I; static ChessGame game;
    static final class Invite { final String from, gid; final boolean challengerWhite; final long at = System.currentTimeMillis(); Invite(String f, String g, boolean w) { from = f; gid = g; challengerWhite = w; } }
    static final List<Invite> invites = new ArrayList<>();
    static final List<String> friends = new ArrayList<>();
    static String outTo, outGid; static boolean outChallengerWhite; static long outAt;
    static String notice = ""; static long noticeAt;

    final Setting cmd = add(Setting.mode("Whisper cmd", 0, "msg", "w", "tell", "m"));
    final Setting magnusTime = add(Setting.num("Magnus think (s)", 0.2, 10, 0.8, 0.2));
    private boolean wasY, wasN;

    ChessMod() { super("Chess", "Visuals", "Chess: bots, or a duel with a player who has the client. Right click: board, requests, friends"); I = this; loadFriends(); }

    // ------------------------------------------------------------------ друзья
    private static Path friendsFile() { return FabricLoader.getInstance().getConfigDir().resolve("dulik-friends.txt"); }
    private static void loadFriends() {
        try { Path p = friendsFile(); if (Files.exists(p)) for (String l : Files.readAllLines(p)) { l = l.trim(); if (l.matches("[A-Za-z0-9_]{1,16}") && !friends.contains(l)) friends.add(l); } } catch (Exception ignored) {}
    }
    private static void saveFriends() { try { Files.write(friendsFile(), friends); } catch (Exception ignored) {} }
    static void addFriend(String nick) {
        if (nick == null || !nick.matches("[A-Za-z0-9_]{1,16}")) { note("Type a valid nickname"); return; }
        for (String f : friends) if (f.equalsIgnoreCase(nick)) { note(nick + " is already a friend"); return; }
        friends.add(nick); saveFriends(); note(nick + " added to friends");
    }
    static void removeFriend(int i) { if (i >= 0 && i < friends.size()) { String n = friends.remove(i); saveFriends(); note(n + " removed from friends"); } }
    static boolean online(String nick) {
        var cl = Minecraft.getInstance().getConnection(); if (cl == null) return false;
        for (PlayerInfo pi : cl.getOnlinePlayers()) if (pi.getProfile().name().equalsIgnoreCase(nick)) return true;
        return false;
    }

    // ------------------------------------------------------------------ сообщения
    static void note(String s) { notice = s; noticeAt = System.currentTimeMillis(); Minecraft mc = Minecraft.getInstance(); if (mc.player != null) mc.player.displayClientMessage(Component.literal("[Chess] " + s), false); }
    static void startGame(int mode, boolean humanWhite, String opp, String gid) { game = new ChessGame(mode, humanWhite, opp, gid); }
    static String me() { return Minecraft.getInstance().getUser().getName(); }

    static void send(String to, String gid, String type, String payload) {
        Minecraft mc = Minecraft.getInstance(); if (mc.player == null || I == null) return;
        mc.player.connection.sendCommand(I.cmd.text() + " " + to + " " + TAG + gid + "~" + me() + "~" + type + "~" + payload);
    }

    /** Кинуть дуэль игроку. whiteMe: каким цветом играет тот, кто бросает вызов. */
    static void invite(String nick, boolean whiteMe) {
        if (nick == null || !nick.matches("[A-Za-z0-9_]{1,16}")) { note("Type a valid nickname"); return; }
        if (nick.equalsIgnoreCase(me())) { note("You cannot duel yourself"); return; }
        outTo = nick; outGid = Integer.toHexString((int) (System.nanoTime() & 0xFFFFFF)); outChallengerWhite = whiteMe; outAt = System.currentTimeMillis();
        send(nick, outGid, "I", whiteMe ? "w" : "b");
        note("Duel sent to " + nick + ". Waiting for an answer...");
    }

    static void accept(Invite iv) {
        if (iv == null) return;
        send(iv.from, iv.gid, "A", "");
        for (Invite o : invites) if (o != iv) send(o.from, o.gid, "D", "busy");
        invites.clear();
        startGame(ChessGame.ONLINE, !iv.challengerWhite, iv.from, iv.gid);
        note("Duel with " + iv.from + ". You play " + (!iv.challengerWhite ? "white" : "black"));
    }
    static void decline(Invite iv) { if (iv == null) return; send(iv.from, iv.gid, "D", ""); invites.remove(iv); note("Declined " + iv.from); }

    /** Чат-команда .mah. true — сообщение не отправлять на сервер. */
    static boolean command(String raw) {
        String m = raw.trim(); if (!m.toLowerCase().startsWith(".mah") || I == null) return false;
        if (m.length() > 4 && !Character.isWhitespace(m.charAt(4))) return false;
        if (!I.on) I.setOn(true);
        String[] a = m.length() > 4 ? m.substring(4).trim().split("\\s+") : new String[0];
        Minecraft mc = Minecraft.getInstance();
        if (a.length == 0) { mc.execute(() -> mc.setScreen(new ChessScreen())); return true; }
        String c = a[0].toLowerCase();
        if ((c.equals("add") || c.equals("friend")) && a.length > 1) addFriend(a[1]);
        else if ((c.equals("remove") || c.equals("del")) && a.length > 1) { for (int i = 0; i < friends.size(); i++) if (friends.get(i).equalsIgnoreCase(a[1])) { removeFriend(i); return true; } note(a[1] + " is not in your friends"); }
        else if (c.equals("list")) { StringBuilder sb = new StringBuilder(); for (String f : friends) sb.append(f).append(online(f) ? " (online)" : "").append(", "); note(friends.isEmpty() ? "No friends yet. Use .mah add <nick>" : "Friends: " + sb.substring(0, sb.length() - 2)); }
        else if (c.equals("yes") || c.equals("accept")) { if (invites.isEmpty()) note("No duel requests"); else { accept(invites.get(0)); mc.execute(() -> mc.setScreen(new ChessScreen())); } }
        else if (c.equals("no") || c.equals("decline")) { if (invites.isEmpty()) note("No duel requests"); else decline(invites.get(0)); }
        else invite(a[0], Math.random() < 0.5);
        return true;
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
                invites.removeIf(o -> o.from.equalsIgnoreCase(from));
                invites.add(new Invite(from, gid, pay.equals("w")));
                note(from + " challenges you to chess! Y accept, N decline, or right click Chess in the menu");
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
        invites.removeIf(iv -> now - iv.at > 60000);
        if (outTo != null && now - outAt > 60000) { note("No answer from " + outTo); outTo = null; }
        long h = mc.getWindow().handle();
        boolean y = GLFW.glfwGetKey(h, GLFW.GLFW_KEY_Y) == GLFW.GLFW_PRESS, n = GLFW.glfwGetKey(h, GLFW.GLFW_KEY_N) == GLFW.GLFW_PRESS;
        if (!invites.isEmpty() && mc.screen == null) {
            if (y && !wasY) { accept(invites.get(0)); mc.setScreen(new ChessScreen()); }
            else if (n && !wasN) decline(invites.get(0));
        }
        wasY = y; wasN = n;
    }

    /** Подсказки на HUD: заявка, ожидание, чей ход. */
    static void hud(GuiGraphics g, Minecraft mc, int acc) {
        if (I == null || !I.on || mc.screen != null) return;
        int w = mc.getWindow().getGuiScaledWidth(); String s = null;
        if (!invites.isEmpty()) s = invites.get(0).from + " challenges you to chess.   [Y] accept    [N] decline" + (invites.size() > 1 ? "   (+" + (invites.size() - 1) + ")" : "");
        else if (outTo != null) s = "Chess: waiting for " + outTo + "...";
        else if (System.currentTimeMillis() - noticeAt < 4000 && !notice.isEmpty()) s = notice;
        else if (game != null && !game.over() && game.humanTurn() && game.mode == ChessGame.ONLINE) s = "Chess: your move vs " + game.opp;
        if (s == null) return;
        int tw = Draw.tw(s) + 16, x = w / 2 - tw / 2, y = 28;
        Draw.rr(g, x, y, tw, 16, 5, 0xDD0D0D11); g.fill(x + 3, y + 3, x + 5, y + 13, acc);
        Draw.text(g, s, x + 10, y + 4, 0xFFE9E9F2);
    }
}
