package com.dulik;

import net.minecraft.client.player.LocalPlayer;

/** Что видит сервер: поворот (active) и флаг onGround (spoofGround). Камера и физика клиента остаются прежними. */
public final class SilentRot {
    public static boolean active, spoofGround;
    public static float yaw, pitch;
    private static float rY, rP; private static boolean swapped, rG, gSwapped;
    private SilentRot() {}
    public static void begin(LocalPlayer p) {
        if (active) { rY = p.getYRot(); rP = p.getXRot(); swapped = true; p.setYRot(yaw); p.setXRot(pitch); }
        if (spoofGround) { rG = p.onGround(); gSwapped = true; p.setOnGround(true); }
    }
    public static void end(LocalPlayer p) {
        if (swapped) { swapped = false; p.setYRot(rY); p.setXRot(rP); }
        if (gSwapped) { gSwapped = false; p.setOnGround(rG); }
    }
}
