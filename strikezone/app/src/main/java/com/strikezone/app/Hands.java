package com.strikezone.app;

/** Руки в тактических перчатках, обхватывающие рукоять (по тем же координатам, что и модель оружия). */
final class Hands {
    private static final int GLOVE = 0x2b2e34, PLATE = 0x3b3f48, PAD = 0x17181b, SKIN = 0xc99a7e;
    // {z, y, tilt, ширина, глубина, длина} рукояти (совпадает с Weapons.model)
    private static final float[][] GRIP = {
            null, {0.03f, 0.022f, 12, 0.03f, 0.048f, 0.1f}, {0.04f, 0.022f, 12, 0.036f, 0.052f, 0.115f}, {0.065f, -0.005f, 16, 0.034f, 0.05f, 0.1f},
            {0.095f, -0.002f, 16, 0.036f, 0.052f, 0.1f}, {0.085f, -0.002f, 16, 0.034f, 0.05f, 0.105f}, {0.1f, 0.0f, 15, 0.034f, 0.05f, 0.11f}, {0.07f, 0.0f, 14, 0.034f, 0.05f, 0.1f}};
    // цевьё для хвата левой рукой: {z, y центра, ширина, высота}
    private static final float[][] FORE = {null, null, null, null, {-0.41f, 0.03f, 0.052f, 0.062f}, {-0.36f, 0.03f, 0.046f, 0.058f}, {-0.4f, 0.04f, 0.04f, 0.05f}, {-0.48f, -0.008f, 0.054f, 0.05f}};

    static void draw(Mesh m, int w, int sleeve) {
        if (w == Weapons.KNIFE) { knifeHand(m, sleeve); return; }
        float[] g = GRIP[w];
        boolean pistol = w == Weapons.P9 || w == Weapons.HAWK;
        gripHand(m, g, false, pistol ? new float[]{-0.012f, -0.03f, -0.048f} : new float[]{-0.014f, -0.032f, -0.05f, -0.068f}, sleeve);
        if (pistol) gripHand(m, g, true, new float[]{-0.066f, -0.084f}, sleeve);
        else if (w == Weapons.VECTOR) { float[] fg = {-0.2f, -0.015f, 0, 0.026f, 0.03f, 0.05f}; gripHand(m, fg, true, new float[]{-0.012f, -0.028f, -0.044f}, sleeve); }
        else clampHand(m, FORE[w], sleeve);
    }

    // ---------- примитивы ----------
    /** брус между двумя точками */
    private static void seg(Mesh m, float x0, float y0, float z0, float x1, float y1, float z1, float th, int c) {
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0, hl = (float) Math.sqrt(dx * dx + dz * dz), L = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (L < 1e-4f) return;
        float yaw = (float) Math.toDegrees(Math.atan2(dx, -dz)), pit = (float) Math.toDegrees(Math.atan2(dy, hl));
        m.push(); m.translate(x0, y0, z0); m.rotY(yaw); m.rotX(pit); m.box(0, 0, -L / 2, th, th * 0.92f, L + th * 0.4f, c); m.pop();
    }
    private static void finger(Mesh m, float th, float[]... p) {
        for (int i = 0; i + 1 < p.length; i++) {
            int c = i == p.length - 2 ? PAD : i == 0 ? PLATE : GLOVE;
            seg(m, p[i][0], p[i][1], p[i][2], p[i + 1][0], p[i + 1][1], p[i + 1][2], i == p.length - 2 ? th * 0.92f : th, c);
        }
    }
    private static float[] P(float x, float y, float z) { return new float[]{x, y, z}; }
    private static void forearm(Mesh m, float x, float y, float z, float dx, float dy, float dz, int sleeve) {
        float l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz); dx /= l; dy /= l; dz /= l;
        seg(m, x, y, z, x + dx * 0.045f, y + dy * 0.045f, z + dz * 0.045f, 0.058f, PAD);                        // манжета перчатки
        seg(m, x + dx * 0.04f, y + dy * 0.04f, z + dz * 0.04f, x + dx * 0.065f, y + dy * 0.065f, z + dz * 0.065f, 0.05f, SKIN);   // запястье
        seg(m, x + dx * 0.06f, y + dy * 0.06f, z + dz * 0.06f, x + dx * 0.4f, y + dy * 0.4f, z + dz * 0.4f, 0.082f, sleeve);        // рукав
        seg(m, x + dx * 0.06f, y + dy * 0.06f, z + dz * 0.06f, x + dx * 0.075f, y + dy * 0.075f, z + dz * 0.075f, 0.088f, sleeve - 0x101010 > 0 ? sleeve - 0x101010 : sleeve);   // шов
    }

    /** хват за рукоять: ладонь сбоку, пальцы вокруг передней стенки, большой палец вдоль другой стороны */
    private static void gripHand(Mesh m, float[] g, boolean left, float[] ys, int sleeve) {
        float s = left ? -1f : 1f, hw = g[3] / 2, hd = g[4] / 2, th = 0.0185f;
        m.push(); m.translate(0, g[1], g[0]); m.rotX(g[2]);
        float top = ys[0], bot = ys[ys.length - 1];
        m.box(s * (hw + 0.022f), (top + bot) / 2 - 0.004f, hd * 0.25f, 0.026f, top - bot + 0.044f, g[4] * 1.1f, GLOVE);            // ладонь
        m.box(s * (hw + 0.036f), (top + bot) / 2 - 0.004f, hd * 0.25f, 0.004f, top - bot + 0.03f, g[4] * 0.8f, PLATE);              // защитная накладка
        for (float y : ys) finger(m, th, P(s * (hw + 0.016f), y, hd * 0.3f), P(s * (hw + 0.013f), y, -hd - 0.008f), P(s * hw * 0.3f, y, -hd - 0.016f), P(-s * (hw + 0.002f), y, -hd - 0.002f), P(-s * (hw + 0.004f), y, -hd + 0.014f));
        if (!left) m.box(0, top + 0.014f, hd + 0.008f, g[3] * 1.15f, 0.034f, 0.03f, GLOVE);                                          // перепонка за затыльником
        finger(m, 0.02f, P(-s * (hw + 0.013f), top + 0.002f, hd * 0.7f), P(-s * (hw + 0.017f), top + 0.01f, -0.02f), P(-s * (hw + 0.013f), top + 0.014f, -0.075f));   // большой палец
        forearm(m, s * (hw + 0.03f), bot + 0.012f, hd + 0.02f, s * 0.3f, -0.45f, 1.0f, sleeve);
        m.pop();
    }

    /** хват левой рукой снизу за цевьё: ладонь под, пальцы вокруг справа, большой слева */
    private static void clampHand(Mesh m, float[] f, int sleeve) {
        float cz = f[0], cy = f[1], hw = f[2] / 2, hh = f[3] / 2, th = 0.019f;
        m.push();
        m.box(0, cy - hh - 0.02f, cz + 0.004f, f[2] + 0.024f, 0.03f, 0.1f, GLOVE);
        m.box(0, cy - hh - 0.036f, cz + 0.004f, f[2] + 0.012f, 0.004f, 0.08f, PLATE);
        for (int i = 0; i < 4; i++) {
            float z = cz + 0.034f - i * 0.0215f;
            finger(m, th, P(-hw - 0.006f, cy - hh - 0.015f, z), P(hw + 0.014f, cy - hh - 0.012f, z), P(hw + 0.016f, cy + 0.002f, z), P(hw - 0.006f, cy + hh + 0.008f, z), P(-hw * 0.2f, cy + hh + 0.01f, z));
        }
        finger(m, 0.021f, P(-hw - 0.014f, cy - hh - 0.012f, cz + 0.03f), P(-hw - 0.016f, cy + hh * 0.2f, cz + 0.006f), P(-hw - 0.01f, cy + hh + 0.008f, cz - 0.018f));
        forearm(m, -0.02f, cy - hh - 0.03f, cz + 0.05f, -0.35f, -0.5f, 1.0f, sleeve);
        m.pop();
    }

    /** кулак вокруг рукояти ножа (рукоять идёт вдоль Z) */
    private static void knifeHand(Mesh m, int sleeve) {
        m.push(); m.rotX(8);
        m.box(0.022f, 0.02f, 0.045f, 0.044f, 0.032f, 0.092f, GLOVE); m.box(0.022f, 0.037f, 0.045f, 0.04f, 0.004f, 0.08f, PLATE);
        for (int i = 0; i < 4; i++) {
            float z = 0.044f - i * 0.0215f;
            finger(m, 0.0195f, P(0.026f, 0.012f, z), P(0.02f, -0.022f, z), P(-0.012f, -0.028f, z), P(-0.026f, -0.006f, z), P(-0.02f, 0.014f, z));
        }
        finger(m, 0.021f, P(0.008f, 0.032f, 0.05f), P(0.0f, 0.036f, 0.0f), P(-0.002f, 0.038f, -0.045f));
        forearm(m, 0.035f, 0.0f, 0.1f, 0.25f, -0.5f, 1.0f, sleeve);
        m.pop();
    }
}
