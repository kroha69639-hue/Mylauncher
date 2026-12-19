package com.strikezone.app;

/** Руки: гладкие выпеченные кисти (Models.PV) + рукава. Кисть ставится по хвату каждого оружия. */
final class Hands {
    private static final int SLEEVE_DARK = 0x1a2233;
    // {z, y, tilt, ширина, глубина, длина} рукояти (совпадает с Weapons.model)
    static final float[][] GRIP = {
            {0.05f, 0.0f, 8, 0.03f, 0.04f, 0.1f},
            {0.0123f, 0.0168f, -20.7f, 0.034f, 0.045f, 0.1f}, {0.0081f, 0.0149f, -26f, 0.03f, 0.045f, 0.1f}, {0.065f, -0.005f, 16, 0.034f, 0.05f, 0.1f},
            {0.095f, -0.002f, 16, 0.036f, 0.052f, 0.1f}, {0.085f, -0.002f, 16, 0.034f, 0.05f, 0.105f}, {0.1f, 0.0f, 15, 0.034f, 0.05f, 0.11f}, {0.07f, 0.0f, 14, 0.034f, 0.05f, 0.1f}};
    // цевьё для хвата левой рукой: {z, y центра}
    private static final float[][] FORE = {null, null, null, null, {-0.41f, 0.03f}, {-0.36f, 0.03f}, {-0.4f, 0.04f}, {-0.48f, -0.008f}};

    /** m стоит в начале координат оружия; кисти уходят в il, рукава — в m */
    static void draw(Mesh m, Models.InstList il, int w, int sleeve) {
        if (w == Weapons.KNIFE) {
            m.push(); m.rotX(8); m.rotZ(253f); m.rotX(-90);
            hand(m, il, Models.P_HAND_R_SMALL, 0.026f, 0, false, sleeve);
            m.pop(); return;
        }
        float[] g = GRIP[w];
        boolean pistol = w == Weapons.P9 || w == Weapons.HAWK;
        m.push(); m.translate(0, g[1], g[0]); m.rotX(g[2]); m.translate(0, -0.42f * g[5], 0);
        hand(m, il, pistol ? Models.P_HAND_R_SMALL : Models.P_HAND_R, pistol ? 0.026f : 0.030f, 0, false, sleeve);
        m.pop();
        if (w == Weapons.VECTOR) {
            m.push(); m.translate(0, -0.065f, -0.2f);
            hand(m, il, Models.P_HAND_L, 0.030f, 0, true, sleeve);
            m.pop();
        } else if (!pistol) {
            float[] f = FORE[w];
            m.push(); m.translate(0, f[1], f[0]);
            hand(m, il, Models.P_HAND_L_CLAMP, 0.034f, 1, true, sleeve);
            m.pop();
        }
    }

    /** ставит кисть в текущей системе и рисует рукав от запястья */
    private static void hand(Mesh m, Models.InstList il, int prop, float R, int mode, boolean left, int sleeve) {
        il.add(prop, -1, m);
        float s = left ? -1f : 1f;
        float hx, hy, hz;
        if (mode == 0) { hx = R + 0.010f; hy = -0.004f; hz = 0.036f; } else { hx = 0.008f; hy = -(R + 0.014f); hz = 0.02f; }
        float wx = s * (hx + 0.028f * (mode == 0 ? 1 : 1)), wy = hy - 0.034f, wz = hz + 0.05f;
        if (mode == 1) wx = hx * s + s * 0.028f;
        float dx = s * 0.26f, dy = -0.40f, dz = 0.42f, l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz); dx /= l; dy /= l; dz /= l;
        sleeveCyl(m, wx + dx * 0.02f, wy + dy * 0.02f, wz + dz * 0.02f, dx, dy, dz, 0.034f, 0.026f, 0.02f, SLEEVE_DARK);
        sleeveCyl(m, wx + dx * 0.04f, wy + dy * 0.04f, wz + dz * 0.04f, dx, dy, dz, 0.044f, 0.05f, 0.34f, sleeve);
    }

    /** цилиндр от точки в заданном направлении (r0 у начала, r1 дальше — просто средний радиус) */
    private static void sleeveCyl(Mesh m, float x, float y, float z, float dx, float dy, float dz, float r0, float r1, float len, int c) {
        float hl = (float) Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) Math.toDegrees(Math.atan2(dx, -dz)), pit = (float) Math.toDegrees(Math.atan2(dy, hl));
        m.push(); m.translate(x, y, z); m.rotY(yaw); m.rotX(pit);
        m.cylZ(0, 0, -len, 0, (r0 + r1) / 2f, c, 14);
        m.pop();
    }
}
