package com.actest;

import net.minecraft.client.player.LocalPlayer;

/** Поворот, который видит сервер. Пока active, пакет позиции уходит с ним, а камера остаётся прежней. */
public final class SilentRot {
    public static boolean active;
    public static float yaw, pitch;
    private static float rY, rP; private static boolean swapped;
    private SilentRot() {}
    public static void begin(LocalPlayer p) {
        if (!active) return;
        rY = p.getYRot(); rP = p.getXRot(); swapped = true;
        p.setYRot(yaw); p.setXRot(pitch);
    }
    public static void end(LocalPlayer p) {
        if (!swapped) return; swapped = false;
        p.setYRot(rY); p.setXRot(rP);
    }
}
