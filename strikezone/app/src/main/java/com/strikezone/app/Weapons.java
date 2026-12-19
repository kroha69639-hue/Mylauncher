package com.strikezone.app;

/** Данные об оружии, скинах и 3D-модели оружия из коробок. */
final class Weapons {
    static final int KNIFE = 0, P9 = 1, HAWK = 2, VECTOR = 3, AR7 = 4, RIFT = 5, LONGSHOT = 6, BREAKER = 7, COUNT = 8;
    static final String[] NAME = {"Нож «Рейд»", "P-9", "Hawk", "Vector", "AR-7", "Rift", "Longshot", "Breaker"};
    static final String[] KIND = {"Нож", "Пистолет", "Тяжёлый пистолет", "Пистолет-пулемёт", "Штурмовая винтовка", "Карабин", "Снайперская винтовка", "Дробовик"};
    //                                  нож   P9    Hawk  Vector AR7   Rift  Long  Breaker
    static final float[] DMG    = {  55,   24,   52,   20,    30,   27,   105,  12};
    static final float[] RATE   = {  0.55f, 0.16f, 0.42f, 0.075f, 0.10f, 0.085f, 1.35f, 0.85f};
    static final int[]   MAG    = {   0,   15,    7,    30,    30,   30,    5,    6};
    static final int[]   RES    = {   0,   60,   28,   120,    90,   90,   20,   24};
    static final float[] RELOAD = {   0,  1.5f, 2.0f, 1.9f,  2.3f, 2.1f, 3.0f, 2.8f};
    static final float[] SPREAD = {   0,  1.1f, 0.7f, 2.6f,  1.7f, 1.3f, 0.08f, 4.5f};   // градусов
    static final float[] RECOIL = {   0,  1.1f, 3.6f, 0.8f,  1.5f, 1.2f, 6.0f, 5.5f};
    static final float[] RANGE  = {  2.2f, 60,   70,   55,    90,   85,   200,  28};
    static final float[] SPEED  = { 1.10f, 1.0f, 0.96f, 0.98f, 0.9f, 0.93f, 0.8f, 0.92f};
    static final int[]   PRICE  = {   0,    0,   700,  1200,  2700,  3100,  4750, 1800};
    static final int[]   PELLET = {   1,    1,    1,     1,     1,    1,     1,    9};
    static final boolean[] AUTO = {false, false, false, true, true, true, false, false};
    static final int[] SLOT     = {   2,    1,    1,     0,     0,    0,     0,    0};   // 0 основное, 1 пистолет, 2 нож
    static final float[] ZOOM   = {   1,    1,    1,     1,   1.25f, 1.3f,  3.0f,  1};

    // скины: корпус, тёмные детали, акцент, дерево/приклад
    static final String[] SKIN_NAME = {"Стандарт", "Пустыня", "Неон", "Золото", "Лёд"};
    static final int[] SKIN_PRICE = {0, 300, 700, 1500, 1000};
    static final int[][] SKIN = {
            {0x3b3f47, 0x22242a, 0x9aa0ab, 0x6b4a2f},
            {0xb59a6a, 0x6f5a3a, 0xd8c59a, 0x8a6a3c},
            {0x14141b, 0x0a0a0f, 0x19e0ff, 0x14141b},
            {0xd4a72c, 0x8c6a12, 0xffe08a, 0xb88a1e},
            {0x9fc7e8, 0x4a6f93, 0xeaf6ff, 0x6f9cc4}};

    /** позиция дула в координатах модели (для вспышки/трассера) и хваты рук */
    static final float[][] MUZZLE = {{0, 0, -0.3f}, {0, 0.036f, -0.128f}, {0, 0.012f, -0.15f}, {0, 0.03f, -0.46f}, {0, 0.04f, -0.78f}, {0, 0.04f, -0.7f}, {0, 0.05f, -1.0f}, {0, 0.04f, -0.8f}};
    static final float[][] HAND_R = {{0, -0.02f, 0.02f}, {0, -0.06f, 0.03f}, {0, -0.07f, 0.04f}, {0, -0.07f, 0.05f}, {0, -0.075f, 0.06f}, {0, -0.075f, 0.06f}, {0, -0.07f, 0.07f}, {0, -0.07f, 0.06f}};
    static final float[][] HAND_L = {null, {0.0f, -0.045f, -0.08f}, {0.0f, -0.05f, -0.10f}, {0.0f, -0.07f, -0.26f}, {0, -0.03f, -0.42f}, {0, -0.03f, -0.38f}, {0, -0.03f, -0.46f}, {0, -0.04f, -0.46f}};

    // ---- примитивы для деталей ----
    private static void tube(Mesh m, float cx, float cy, float z0, float z1, float r, int c) { m.cylZ(cx, cy, z0, z1, r, c, 14); }
    private static void rail(Mesh m, float x, float y, float z0, float z1, int base, int teeth) {
        m.box(x, y, (z0 + z1) / 2, 0.022f, 0.008f, z1 - z0, base);
        for (float z = z0 + 0.008f; z < z1 - 0.004f; z += 0.014f) m.box(x, y + 0.0075f, z, 0.022f, 0.006f, 0.006f, teeth);
    }
    private static void ribsZ(Mesh m, float cx, float cy, float sx, float sy, float z0, float z1, int n, int c) {
        for (int i = 0; i < n; i++) { float z = z0 + (z1 - z0) * i / Math.max(1, n - 1); m.box(cx, cy, z, sx, sy, 0.0045f, c); }
    }
    private static void guard(Mesh m, float z0, float z1, float y, int c) {
        m.box(0, y - 0.022f, z1, 0.008f, 0.03f, 0.007f, c); m.box(0, y - 0.037f, (z0 + z1) / 2, 0.008f, 0.007f, z1 - z0, c); m.box(0, y - 0.022f, z0, 0.008f, 0.03f, 0.007f, c);
        m.push(); m.translate(0, y - 0.01f, (z0 + z1) / 2 + 0.005f); m.rotX(-12); m.boxB(0, -0.026f, 0, 0.007f, 0.028f, 0.008f, 0x0c0c0e); m.pop();   // спуск
    }
    private static void grip(Mesh m, float z, float y, float len, float w, float d, float tilt, int c, int panel) {
        m.push(); m.translate(0, y, z); m.rotX(tilt); m.boxB(0, -len, 0, w, len, d, c);
        for (int i = 0; i < 5; i++) { float yy = -len * 0.2f - i * len * 0.15f; m.box(0, yy, -d / 2 - 0.001f, w * 0.8f, len * 0.07f, 0.004f, panel); m.box(0, yy, d / 2 + 0.001f, w * 0.8f, len * 0.07f, 0.004f, panel); }
        m.box(w / 2 + 0.001f, -len * 0.5f, 0, 0.004f, len * 0.7f, d * 0.8f, panel); m.box(-w / 2 - 0.001f, -len * 0.5f, 0, 0.004f, len * 0.7f, d * 0.8f, panel);
        m.pop();
    }
    private static void magz(Mesh m, float z, float y, float tilt, float len, float w, float d, int c, int plate, int ribs) {
        m.push(); m.translate(0, y, z); m.rotX(tilt); m.boxB(0, -len, 0, w, len, d, c);
        m.box(0, -len - 0.006f, 0.003f, w + 0.006f, 0.014f, d + 0.012f, plate);
        for (int i = 0; i < 4; i++) m.box(w / 2 + 0.001f, -len * (0.25f + i * 0.17f), 0, 0.003f, 0.006f, d * 0.8f, ribs);
        m.pop();
    }
    private static void muzzle(Mesh m, float cx, float cy, float z, float r, int c) {
        tube(m, cx, cy, z - 0.07f, z, r, c);
        for (int i = 0; i < 3; i++) m.box(cx, cy, z - 0.016f - i * 0.018f, r * 2.15f, r * 0.55f, 0.007f, 0x0a0a0c);
        tube(m, cx, cy, z - 0.002f, z + 0.0f, r * 0.55f, 0x050506);
    }

    // пистолеты из CC0-моделей (Quaternius), запечённых в assets/guns.bin; группы вершин: 0 тёмный, 1 корпус, 2 дерево, 3 акцент
    static float[][] GV = new float[2][]; static short[][] GI = new short[2][]; static final float[][][] GCACHE = new float[2][SKIN.length][];
    static void loadGuns(byte[] data) {
        java.nio.ByteBuffer b = java.nio.ByteBuffer.wrap(data); b.getInt(); int n = b.getInt();
        for (int g = 0; g < n && g < 2; g++) {
            int nv = b.getInt(), ni = b.getInt(); float[] v = new float[nv * Mesh.STRIDE]; b.asFloatBuffer().get(v); b.position(b.position() + v.length * 4);
            short[] ix = new short[ni]; b.asShortBuffer().get(ix); b.position(b.position() + ni * 2); GV[g] = v; GI[g] = ix;
        }
    }
    private static void addGun(Mesh m, int g, int skin) {
        float[] c = GCACHE[g][skin];
        if (c == null) {
            int[] pal = {SKIN[skin][1], SKIN[skin][0], SKIN[skin][3], SKIN[skin][2]}; float[] src = GV[g]; c = src.clone();
            for (int i = 0; i < c.length; i += Mesh.STRIDE) {
                int col = pal[Math.max(0, Math.min(3, Math.round(src[i + 6])))];
                c[i + 6] = ((col >> 16) & 255) / 255f; c[i + 7] = ((col >> 8) & 255) / 255f; c[i + 8] = (col & 255) / 255f; c[i + 9] = 1f;
            }
            GCACHE[g][skin] = c;
        }
        m.addIndexed(c, GI[g]);
    }
    static void model(Mesh m, int w, int skin) {
        if ((w == P9 || w == HAWK) && GV[w - P9] != null) { addGun(m, w - P9, skin); return; }
        int body = SKIN[skin][0], dark = SKIN[skin][1], acc = SKIN[skin][2], wood = SKIN[skin][3];
        int steel = 0x9aa1ab, black = 0x121316, lens = 0x4fc3ff;
        switch (w) {
            case KNIFE:
                m.push(); m.rotX(8);
                m.box(0, 0, 0.0f, 0.036f, 0.04f, 0.125f, 0x1b1c20);                          // рукоять вдоль оси
                for (int i = 0; i < 6; i++) m.box(0, 0, -0.045f + i * 0.019f, 0.039f, 0.043f, 0.006f, 0x2c2e34);
                m.box(0, 0, 0.069f, 0.034f, 0.038f, 0.014f, steel);                           // навершие
                m.box(0, 0, -0.068f, 0.03f, 0.056f, 0.012f, steel); m.box(0, 0, -0.0745f, 0.032f, 0.052f, 0.004f, acc);    // гарда
                m.box(0, 0.006f, -0.19f, 0.0095f, 0.044f, 0.235f, 0xc8ced6);                  // клинок
                m.box(0, -0.014f, -0.19f, 0.0098f, 0.012f, 0.235f, 0xeef2f7);                 // режущая кромка
                m.box(0, 0.03f, -0.19f, 0.0102f, 0.007f, 0.225f, 0x6e747d);                   // обух
                m.box(0, 0.008f, -0.16f, 0.0104f, 0.006f, 0.13f, 0x8a9099);                   // дол
                m.push(); m.translate(0, 0.014f, -0.315f); m.rotX(-34); m.box(0, 0, 0, 0.009f, 0.034f, 0.05f, 0xd5dae1); m.pop();   // остриё
                m.pop();
                break;
            case P9:
                m.box(0, 0.05f, -0.07f, 0.028f, 0.034f, 0.215f, body);                        // затвор
                tube(m, 0, 0.0645f, -0.175f, 0.035f, 0.0092f, body);                          // скругление верха затвора
                ribsZ(m, 0.0145f, 0.05f, 0.002f, 0.026f, 0.0f, 0.035f, 6, dark); ribsZ(m, -0.0145f, 0.05f, 0.002f, 0.026f, 0.0f, 0.035f, 6, dark);
                m.box(0.0145f, 0.055f, -0.085f, 0.002f, 0.014f, 0.05f, black);                // окно выброса
                m.box(0, 0.028f, -0.075f, 0.026f, 0.022f, 0.19f, dark);                       // рамка
                rail(m, 0, 0.0095f, -0.13f, -0.075f, dark, black);
                tube(m, 0, 0.05f, -0.196f, -0.168f, 0.0072f, steel);                          // дульный срез
                m.box(0, 0.0725f, -0.17f, 0.005f, 0.01f, 0.012f, acc); m.box(0, 0.0725f, 0.028f, 0.018f, 0.01f, 0.012f, black); m.box(0, 0.0725f, 0.026f, 0.007f, 0.011f, 0.013f, acc);
                guard(m, -0.06f, -0.01f, 0.02f, dark);
                grip(m, 0.03f, 0.022f, 0.1f, 0.03f, 0.048f, 12, dark, 0x2a2c32);
                m.box(0, 0.05f, 0.045f, 0.012f, 0.014f, 0.012f, black);                         // курок
                break;
            case HAWK:
                m.box(0, 0.052f, -0.095f, 0.036f, 0.042f, 0.26f, body);
                tube(m, 0, 0.073f, -0.215f, 0.02f, 0.0105f, body);
                ribsZ(m, 0.019f, 0.052f, 0.002f, 0.03f, 0.0f, 0.05f, 7, dark); ribsZ(m, -0.019f, 0.052f, 0.002f, 0.03f, 0.0f, 0.05f, 7, dark);
                m.box(0, 0.026f, -0.095f, 0.034f, 0.03f, 0.22f, dark);
                rail(m, 0, 0.007f, -0.185f, -0.085f, dark, black);
                tube(m, 0, 0.052f, -0.245f, -0.215f, 0.0105f, steel); tube(m, 0, 0.052f, -0.252f, -0.245f, 0.006f, 0x050506);
                m.box(0, 0.0795f, -0.205f, 0.006f, 0.012f, 0.014f, acc); m.box(0, 0.082f, 0.02f, 0.026f, 0.012f, 0.014f, black); m.box(0, 0.082f, 0.018f, 0.009f, 0.013f, 0.015f, acc);
                m.box(0.0185f, 0.05f, -0.115f, 0.002f, 0.016f, 0.06f, black);
                guard(m, -0.075f, -0.0f, 0.02f, dark);
                grip(m, 0.04f, 0.022f, 0.115f, 0.036f, 0.052f, 12, wood, 0x2a1d12);
                m.box(0, 0.065f, 0.046f, 0.012f, 0.016f, 0.014f, black);
                break;
            case VECTOR:
                m.box(0, 0.032f, -0.1f, 0.046f, 0.07f, 0.34f, body);
                m.box(0, 0.032f, -0.1f, 0.05f, 0.024f, 0.3f, dark);
                rail(m, 0, 0.073f, -0.24f, 0.04f, dark, black);
                m.box(0, 0.032f, -0.33f, 0.036f, 0.05f, 0.12f, dark);
                ribsZ(m, 0.0235f, 0.045f, 0.002f, 0.02f, -0.28f, -0.16f, 7, black); ribsZ(m, -0.0235f, 0.045f, 0.002f, 0.02f, -0.28f, -0.16f, 7, black);
                tube(m, 0, 0.032f, -0.5f, -0.39f, 0.0135f, 0x1a1b1f); muzzle(m, 0, 0.032f, -0.5f, 0.0145f, 0x2a2c31);
                magz(m, -0.0f, -0.0f, 6, 0.17f, 0.03f, 0.046f, dark, acc, 0x4a4d55);
                guard(m, -0.07f, 0.0f, 0.0f, dark);
                grip(m, 0.065f, -0.005f, 0.1f, 0.034f, 0.05f, 16, dark, 0x2c2e34);
                m.box(0, 0.03f, 0.22f, 0.032f, 0.04f, 0.14f, dark); m.box(0, 0.0f, 0.305f, 0.042f, 0.075f, 0.022f, acc);
                m.box(0, 0.032f, 0.13f, 0.02f, 0.02f, 0.06f, black);
                m.box(0, 0.083f, -0.2f, 0.01f, 0.02f, 0.015f, acc); m.box(0, 0.083f, 0.0f, 0.02f, 0.02f, 0.012f, black);
                m.push(); m.translate(0, -0.015f, -0.2f); m.boxB(0, -0.1f, 0, 0.038f, 0.1f, 0.04f, dark); m.box(0, -0.102f, 0, 0.042f, 0.008f, 0.044f, acc); m.pop();          // передняя рукоять
                break;
            case AR7:
                m.box(0, 0.03f, -0.06f, 0.048f, 0.082f, 0.36f, body);
                m.box(0, 0.03f, -0.06f, 0.052f, 0.03f, 0.34f, dark);
                rail(m, 0, 0.074f, -0.22f, 0.1f, dark, black);
                m.box(0.025f, 0.045f, -0.12f, 0.002f, 0.022f, 0.07f, black);                   // окно
                m.box(0.026f, 0.03f, -0.02f, 0.004f, 0.01f, 0.03f, acc);                       // селектор
                m.box(0, 0.03f, -0.41f, 0.052f, 0.062f, 0.3f, dark);                           // цевьё
                for (int i = 0; i < 5; i++) { m.box(0.0275f, 0.03f, -0.52f + i * 0.055f, 0.002f, 0.03f, 0.03f, black); m.box(-0.0275f, 0.03f, -0.52f + i * 0.055f, 0.002f, 0.03f, 0.03f, black); }
                rail(m, 0, 0.065f, -0.55f, -0.25f, body, black); m.box(0, -0.005f, -0.41f, 0.02f, 0.008f, 0.3f, acc);
                tube(m, 0, 0.042f, -0.66f, -0.56f, 0.011f, steel); tube(m, 0, 0.047f, -0.62f, -0.56f, 0.014f, black);
                muzzle(m, 0, 0.042f, -0.8f, 0.0165f, 0x1a1b1f); tube(m, 0, 0.042f, -0.74f, -0.66f, 0.011f, steel);
                m.box(0, 0.082f, -0.7f, 0.006f, 0.042f, 0.014f, black);
                m.box(0, 0.095f, 0.0f, 0.018f, 0.026f, 0.05f, black); m.box(0, 0.108f, 0.0f, 0.006f, 0.012f, 0.03f, acc);       // целик
                magz(m, -0.06f, -0.008f, -8, 0.175f, 0.036f, 0.064f, dark, black, 0x4a4d55);
                guard(m, -0.09f, 0.03f, 0.0f, dark);
                grip(m, 0.095f, -0.002f, 0.1f, 0.036f, 0.052f, 16, wood, 0x2a1d12);
                m.box(0, 0.0f, 0.2f, 0.04f, 0.08f, 0.12f, dark);                                // трубка приклада
                m.push(); m.translate(0, 0.012f, 0.4f); m.rotX(-4); m.box(0, 0, 0, 0.046f, 0.105f, 0.28f, wood); m.box(0, 0, 0.145f, 0.05f, 0.12f, 0.02f, black); m.pop();
                break;
            case RIFT:
                m.box(0, 0.03f, -0.06f, 0.046f, 0.08f, 0.32f, body);
                m.box(0, 0.03f, -0.06f, 0.05f, 0.026f, 0.3f, dark);
                rail(m, 0, 0.074f, -0.2f, 0.1f, dark, black);
                m.box(0, 0.03f, -0.36f, 0.046f, 0.058f, 0.27f, dark);
                for (int i = 0; i < 6; i++) m.box(0.0245f, 0.03f, -0.46f + i * 0.04f, 0.002f, 0.032f, 0.022f, black);
                tube(m, 0, 0.036f, -0.66f, -0.5f, 0.0105f, steel);
                m.push(); tube(m, 0, 0.036f, -0.76f, -0.66f, 0.019f, 0x1a1b1f); for (int i = 0; i < 4; i++) m.box(0, 0.036f, -0.68f - i * 0.022f, 0.043f, 0.043f, 0.006f, black); m.pop();
                magz(m, -0.04f, -0.004f, -6, 0.15f, 0.032f, 0.056f, acc, dark, 0x2a2c32);
                guard(m, -0.07f, 0.02f, 0.0f, dark);
                grip(m, 0.085f, -0.002f, 0.105f, 0.034f, 0.05f, 16, dark, 0x2c2e34);
                m.box(0, 0.016f, 0.27f, 0.04f, 0.088f, 0.2f, dark); m.box(0, 0.0f, 0.375f, 0.046f, 0.11f, 0.02f, acc);
                m.box(0, 0.1f, -0.06f, 0.034f, 0.044f, 0.14f, black); tube(m, 0, 0.1f, -0.13f, -0.126f, 0.016f, lens);        // коллиматор
                m.box(0, 0.085f, -0.06f, 0.012f, 0.02f, 0.04f, dark); m.box(0.0f, 0.12f, -0.06f, 0.026f, 0.004f, 0.12f, 0x1a1b1f);
                break;
            case LONGSHOT:
                m.box(0, 0.03f, -0.03f, 0.044f, 0.076f, 0.37f, wood);
                m.box(0, 0.052f, -0.06f, 0.042f, 0.034f, 0.3f, dark);
                m.box(0, 0.04f, -0.4f, 0.04f, 0.05f, 0.4f, wood); m.box(0, 0.016f, -0.4f, 0.044f, 0.012f, 0.38f, dark);
                tube(m, 0, 0.056f, -1.04f, -0.6f, 0.0118f, steel);
                tube(m, 0, 0.056f, -1.16f, -1.04f, 0.0185f, 0x1a1b1f); for (int i = 0; i < 4; i++) m.box(0, 0.056f, -1.06f - i * 0.027f, 0.042f, 0.042f, 0.008f, black);
                m.box(0, 0.0f, 0.3f, 0.05f, 0.12f, 0.3f, wood); m.box(0, -0.005f, 0.462f, 0.056f, 0.135f, 0.024f, black);
                m.box(0, 0.095f, 0.26f, 0.036f, 0.03f, 0.14f, wood);                              // щека
                tube(m, 0, 0.125f, -0.21f, 0.09f, 0.0235f, 0x17181c);                              // оптика
                tube(m, 0, 0.125f, -0.29f, -0.21f, 0.034f, dark); tube(m, 0, 0.125f, 0.09f, 0.14f, 0.032f, dark);
                tube(m, 0, 0.125f, -0.292f, -0.288f, 0.03f, lens);                                // линза
                m.box(0, 0.145f, -0.06f, 0.014f, 0.014f, 0.02f, black); m.box(0.03f, 0.125f, -0.06f, 0.014f, 0.014f, 0.02f, black);
                m.box(0, 0.088f, -0.15f, 0.024f, 0.034f, 0.026f, dark); m.box(0, 0.088f, 0.02f, 0.024f, 0.034f, 0.026f, dark);
                m.box(0.05f, 0.07f, 0.02f, 0.014f, 0.016f, 0.05f, steel); m.box(0.075f, 0.068f, 0.02f, 0.03f, 0.012f, 0.012f, steel); tube(m, 0.092f, 0.068f, 0.014f, 0.026f, 0.011f, black);  // рукоять затвора
                grip(m, 0.1f, 0.0f, 0.11f, 0.034f, 0.05f, 15, wood, 0x2a1d12);
                guard(m, -0.07f, 0.01f, 0.0f, dark);
                m.push(); m.translate(0, 0.02f, -0.7f); m.rotX(0); m.box(0.0f, -0.05f, 0, 0.012f, 0.1f, 0.012f, steel); m.box(0.02f, -0.11f, 0.0f, 0.012f, 0.012f, 0.02f, steel); m.pop();   // сошка
                break;
            case BREAKER:
                m.box(0, 0.028f, -0.03f, 0.052f, 0.08f, 0.26f, dark);
                m.box(0, 0.028f, -0.03f, 0.056f, 0.03f, 0.2f, body);
                ribsZ(m, 0.0285f, 0.04f, 0.002f, 0.03f, -0.12f, 0.04f, 7, black);
                m.box(0.0f, 0.075f, -0.04f, 0.016f, 0.014f, 0.2f, acc);
                tube(m, 0, 0.052f, -0.9f, -0.14f, 0.0172f, steel);
                tube(m, 0, 0.012f, -0.78f, -0.2f, 0.0165f, dark);                                   // трубчатый магазин
                m.box(0, 0.012f, -0.78f, 0.034f, 0.034f, 0.012f, steel);
                for (int i = 0; i < 3; i++) tube(m, 0, 0.052f, -0.3f - i * 0.18f, -0.28f - i * 0.18f, 0.0195f, 0x1a1b1f);
                m.box(0, -0.008f, -0.48f, 0.054f, 0.05f, 0.22f, wood);                              // цевьё
                for (int i = 0; i < 6; i++) { m.box(0.0275f, -0.008f, -0.56f + i * 0.032f, 0.002f, 0.03f, 0.012f, 0x2a1d12); m.box(-0.0275f, -0.008f, -0.56f + i * 0.032f, 0.002f, 0.03f, 0.012f, 0x2a1d12); }
                tube(m, 0, 0.052f, -0.93f, -0.9f, 0.012f, 0x050506);
                m.box(0, 0.082f, -0.88f, 0.008f, 0.024f, 0.008f, acc);
                m.box(0, 0.0f, 0.32f, 0.05f, 0.1f, 0.34f, wood); m.box(0, -0.01f, 0.495f, 0.056f, 0.125f, 0.024f, black);
                guard(m, -0.08f, 0.0f, 0.0f, dark);
                grip(m, 0.07f, 0.0f, 0.1f, 0.034f, 0.05f, 14, wood, 0x2a1d12);
                break;
        }
    }
}
