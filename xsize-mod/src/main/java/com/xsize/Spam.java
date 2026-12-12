package com.xsize;

import net.minecraft.client.Minecraft;

/** Повторяет сообщение в чат с заданным интервалом. Права оператора не нужны. */
public final class Spam {

    public static boolean running = false;
    public static String text = "";
    public static int intervalSec = 2;       // не меньше 1 с: чаще сервер обычно кикает
    public static int limit = 50;            // 0 = пока не остановишь
    public static int sent = 0;

    private static int cooldown = 0;

    private Spam() {}

    public static boolean start() {
        if (text.isBlank()) return false;
        running = true;
        sent = 0;
        cooldown = 0;
        return true;
    }

    public static void stop() {
        running = false;
    }

    /** Вызывается каждый тик клиента (20 раз в секунду). */
    public static void tick(Minecraft mc) {
        if (!running) return;
        var conn = mc.getConnection();
        if (conn == null || mc.player == null) { running = false; return; }   // вышли с сервера
        if (--cooldown > 0) return;
        cooldown = Math.max(1, intervalSec) * 20;

        String msg = text.trim();
        if (msg.startsWith("/")) conn.sendCommand(msg.substring(1));
        else conn.sendChat(msg);
        sent++;
        if (limit > 0 && sent >= limit) running = false;
    }
}
