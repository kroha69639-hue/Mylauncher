package com.dulik;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

/** Цифры того, что реально уходит на сервер каждый тик (после подмены ротации): по ним видно, чем ротация «палится». */
public final class RotStats {
    static float dy, dp, acc, gridErr, std; static int snaps; static boolean has;
    private static float ly, lp, ldy, ldp; private static final float[] win = new float[20]; private static int wi, filled;
    private RotStats() {}

    public static void onSend(float yaw, float pitch) {
        if (!has) { ly = yaw; lp = pitch; has = true; return; }
        dy = Mth.wrapDegrees(yaw - ly); dp = pitch - lp; ly = yaw; lp = pitch;
        acc = (float) Math.hypot(dy - ldy, dp - ldp); ldy = dy; ldp = dp;
        double g = Util.gcd(Minecraft.getInstance());
        gridErr = (float) ((Math.abs(dy / g - Math.round(dy / g)) + Math.abs(dp / g - Math.round(dp / g))) * 0.5);
        float mag = (float) Math.hypot(dy, dp);
        if (mag > 35f) snaps++;
        win[wi++ % 20] = mag; filled = Math.min(20, filled + 1);
        float mean = 0; for (int i = 0; i < filled; i++) mean += win[i]; mean /= filled;
        float v = 0; for (int i = 0; i < filled; i++) v += (win[i] - mean) * (win[i] - mean);
        std = (float) Math.sqrt(v / filled);
    }
    static void reset() { has = false; snaps = 0; filled = 0; wi = 0; }
}
