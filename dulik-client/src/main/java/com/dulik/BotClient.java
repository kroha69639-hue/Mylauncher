package com.dulik;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.lwjgl.glfw.GLFW;

import java.io.*;
import java.net.InetAddress;
import java.net.Socket;

/** Сторона бота: если игра запущена как бот (-Ddulik.master=порт), подключаемся к хозяину и выполняем его команды, шлём кадры экрана. */
final class BotClient {
    private BotClient() {}
    static boolean active() { return System.getProperty("dulik.master") != null; }

    private static DataOutputStream out; private static volatile boolean connected;
    private static volatile int fw = 512, fh = 288; private static volatile boolean busy;
    private static int ticks, inWorldTicks; private static boolean hidden;

    static void init() {
        Thread t = new Thread(BotClient::connect, "dulik-bot-link"); t.setDaemon(true); t.start();
        ClientTickEvents.END_CLIENT_TICK.register(BotClient::tick);
        ClientReceiveMessageEvents.ALLOW_GAME.register((m, overlay) -> { if (!overlay) line(3, m.getString()); return true; });
        ClientReceiveMessageEvents.ALLOW_CHAT.register((m, signed, sender, params, ts) -> { line(3, m.getString()); return true; });
    }

    private static void connect() {
        try {
            Socket s = new Socket(InetAddress.getLoopbackAddress(), Integer.parseInt(System.getProperty("dulik.master")));
            s.setTcpNoDelay(true);
            out = new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));
            synchronized (out) { out.writeUTF(System.getProperty("dulik.token", "")); out.flush(); }
            connected = true;
            DataInputStream in = new DataInputStream(new BufferedInputStream(s.getInputStream()));
            while (true) { String l = in.readUTF(); Minecraft.getInstance().execute(() -> handle(l)); }
        } catch (Exception e) {
            connected = false;
            try { Thread.sleep(2500); } catch (InterruptedException ignored) {}
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().stop());   // хозяин ушёл — закрываемся
        }
    }

    private static void line(int type, String s) {
        if (!connected || out == null) return;
        synchronized (out) { try { out.writeByte(type); out.writeUTF(s.length() > 500 ? s.substring(0, 500) : s); out.flush(); } catch (IOException ignored) {} }
    }

    private static void tick(Minecraft mc) {
        if (!connected) return; ticks++;
        boolean inWorld = mc.level != null && mc.player != null;
        if (inWorld) { inWorldTicks++; if (inWorldTicks == 60 && !hidden && System.getProperty("dulik.botshow") == null) { hidden = true; try { GLFW.glfwIconifyWindow(mc.getWindow().handle()); } catch (Throwable ignored) {} } }
        else inWorldTicks = 0;
        if (ticks % 20 == 0) {
            StringBuilder mods = new StringBuilder(); for (Module m : ModuleManager.ALL) if (m.on) mods.append(mods.length() > 0 ? "," : "").append(m.name);
            LocalPlayer p = mc.player;
            line(2, Account.name() + "|" + (inWorld ? p.getX() : 0) + "|" + (inWorld ? p.getY() : 0) + "|" + (inWorld ? p.getZ() : 0) + "|" + (inWorld ? p.getHealth() : 0) + "|" + (mc.getCurrentServer() != null ? mc.getCurrentServer().ip : "") + "|" + mods + "|" + (inWorld ? "1" : "0"));
        }
        if (ticks % 4 == 0 && inWorld) capture(mc);
    }

    private static void capture(Minecraft mc) {
        if (busy) return; busy = true;
        try {
            RenderTarget rt = mc.getMainRenderTarget();
            int f = Math.max(1, Math.min(rt.width / Math.max(1, fw), rt.height / Math.max(1, fh)));
            final int W = fw;
            Screenshot.takeScreenshot(rt, f, img -> {
                try {
                    int iw = img.getWidth(), ih = img.getHeight(), ow = Math.min(W, iw), oh = Math.max(1, ow * ih / iw);
                    byte[] d = new byte[ow * oh * 3]; int k = 0;
                    for (int y = 0; y < oh; y++) { int sy = y * ih / oh; for (int x = 0; x < ow; x++) { int px = img.getPixel(x * iw / ow, sy); d[k++] = (byte) (px >> 16); d[k++] = (byte) (px >> 8); d[k++] = (byte) px; } }
                    if (connected && out != null) synchronized (out) { out.writeByte(1); out.writeInt(ow); out.writeInt(oh); out.write(d); out.flush(); }
                } catch (Exception ignored) {} finally { img.close(); busy = false; }
            });
        } catch (Throwable t) { busy = false; }
    }

    private static KeyMapping key(Minecraft mc, String n) {
        return switch (n) { case "w" -> mc.options.keyUp; case "s" -> mc.options.keyDown; case "a" -> mc.options.keyLeft; case "d" -> mc.options.keyRight;
            case "jump" -> mc.options.keyJump; case "sneak" -> mc.options.keyShift; case "sprint" -> mc.options.keySprint; default -> null; };
    }

    private static void handle(String l) {
        Minecraft mc = Minecraft.getInstance(); String[] a = l.split(" ", 2); String arg = a.length > 1 ? a[1] : "";
        LocalPlayer p = mc.player;
        try {
            switch (a[0]) {
                case "size" -> { String[] s = arg.split(" "); fw = Mth.clamp(Integer.parseInt(s[0]), 160, 1600); fh = Mth.clamp(Integer.parseInt(s[1]), 90, 900); }
                case "chat" -> {
                    if (p == null || p.connection == null) return;
                    if (arg.startsWith(".")) { if (!(Commands.handle(arg) || Config.command(arg) || ChessMod.command(arg))) p.connection.sendChat(arg); }
                    else if (arg.startsWith("/")) p.connection.sendCommand(arg.substring(1));
                    else p.connection.sendChat(arg);
                }
                case "key" -> { String[] s = arg.split(" "); KeyMapping k = key(mc, s[0]); if (k != null) k.setDown(s[1].equals("1")); }
                case "releaseall" -> { for (String n : new String[]{"w", "a", "s", "d", "jump", "sneak", "sprint"}) key(mc, n).setDown(false); }
                case "look" -> { if (p == null) return; String[] s = arg.split(" "); p.setYRot(p.getYRot() + Float.parseFloat(s[0])); p.setXRot(Mth.clamp(p.getXRot() + Float.parseFloat(s[1]), -90f, 90f)); }
                case "attack" -> {
                    if (p == null || mc.gameMode == null) return; HitResult hr = mc.hitResult;
                    if (hr instanceof EntityHitResult eh) mc.gameMode.attack(p, eh.getEntity());
                    else if (hr instanceof BlockHitResult bh && bh.getType() == HitResult.Type.BLOCK) mc.gameMode.startDestroyBlock(bh.getBlockPos(), bh.getDirection());
                    p.swing(InteractionHand.MAIN_HAND);
                }
                case "use" -> {
                    if (p == null || mc.gameMode == null) return; HitResult hr = mc.hitResult;
                    if (hr instanceof BlockHitResult bh && bh.getType() == HitResult.Type.BLOCK) mc.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, bh); else mc.gameMode.useItem(p, InteractionHand.MAIN_HAND);
                    p.swing(InteractionHand.MAIN_HAND);
                }
                case "show" -> { try { GLFW.glfwRestoreWindow(mc.getWindow().handle()); GLFW.glfwFocusWindow(mc.getWindow().handle()); } catch (Throwable ignored) {} }
                case "hide" -> { try { GLFW.glfwIconifyWindow(mc.getWindow().handle()); } catch (Throwable ignored) {} }
                case "quit" -> mc.stop();
                default -> {}
            }
        } catch (Exception ignored) {}
    }
}
