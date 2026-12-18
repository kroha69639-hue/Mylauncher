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
    static final float[][] MUZZLE = {{0, 0, -0.3f}, {0, 0.03f, -0.19f}, {0, 0.04f, -0.26f}, {0, 0.03f, -0.46f}, {0, 0.04f, -0.78f}, {0, 0.04f, -0.7f}, {0, 0.05f, -1.0f}, {0, 0.04f, -0.8f}};
    static final float[][] HAND_R = {{0, -0.02f, 0.02f}, {0, -0.06f, 0.03f}, {0, -0.07f, 0.04f}, {0, -0.07f, 0.05f}, {0, -0.075f, 0.06f}, {0, -0.075f, 0.06f}, {0, -0.07f, 0.07f}, {0, -0.07f, 0.06f}};
    static final float[][] HAND_L = {null, {0.0f, -0.045f, -0.08f}, {0.0f, -0.05f, -0.10f}, {0.0f, -0.07f, -0.26f}, {0, -0.03f, -0.42f}, {0, -0.03f, -0.38f}, {0, -0.03f, -0.46f}, {0, -0.04f, -0.46f}};

    static void model(Mesh m, int w, int skin) {
        int body = SKIN[skin][0], dark = SKIN[skin][1], acc = SKIN[skin][2], wood = SKIN[skin][3];
        int steel = 0x8d939c, black = 0x16171a;
        switch (w) {
            case KNIFE:
                m.push(); m.rotX(-8);
                m.boxB(0, -0.02f, -0.02f, 0.026f, 0.1f, 0.03f, 0x1d1e22);           // рукоять
                m.boxB(0, 0.075f, -0.025f, 0.05f, 0.012f, 0.026f, acc == 0x19e0ff ? acc : steel);   // гарда
                m.box(0, 0.085f, -0.15f, 0.008f, 0.045f, 0.24f, 0xc9ced6);            // клинок
                m.box(0, 0.105f, -0.27f, 0.006f, 0.02f, 0.05f, 0xe6eaf0);
                m.box(0, 0.063f, -0.15f, 0.007f, 0.008f, 0.20f, 0x9aa0a8);
                m.pop();
                break;
            case P9:
                m.box(0, 0.035f, -0.075f, 0.03f, 0.036f, 0.19f, body);              // затвор
                m.box(0, 0.058f, -0.075f, 0.012f, 0.008f, 0.19f, dark);
                m.box(0, 0.0f, -0.07f, 0.028f, 0.03f, 0.15f, dark);                 // рамка
                m.push(); m.translate(0, -0.03f, 0.03f); m.rotX(14); m.boxB(0, -0.07f, 0, 0.032f, 0.11f, 0.045f, dark); m.pop();   // рукоять
                m.box(0, -0.017f, -0.045f, 0.01f, 0.008f, 0.05f, black);
                m.box(0, 0.03f, -0.18f, 0.011f, 0.011f, 0.03f, steel);
                m.box(0, 0.056f, -0.02f, 0.012f, 0.012f, 0.012f, acc);
                m.box(0, 0.056f, -0.15f, 0.006f, 0.012f, 0.008f, acc);
                break;
            case HAWK:
                m.box(0, 0.04f, -0.095f, 0.036f, 0.046f, 0.25f, body);
                m.box(0, 0.068f, -0.095f, 0.016f, 0.01f, 0.23f, acc);
                m.box(0, 0.003f, -0.09f, 0.034f, 0.036f, 0.2f, dark);
                m.push(); m.translate(0, -0.035f, 0.04f); m.rotX(13); m.boxB(0, -0.075f, 0, 0.036f, 0.12f, 0.05f, wood); m.pop();
                m.box(0, -0.02f, -0.05f, 0.01f, 0.01f, 0.07f, black);
                m.box(0, 0.04f, -0.245f, 0.016f, 0.016f, 0.04f, steel);
                m.box(0, 0.07f, -0.03f, 0.012f, 0.014f, 0.014f, dark); m.box(0, 0.07f, -0.2f, 0.007f, 0.014f, 0.01f, acc);
                break;
            case VECTOR:
                m.box(0, 0.03f, -0.1f, 0.046f, 0.075f, 0.34f, body);
                m.box(0, 0.075f, -0.1f, 0.026f, 0.012f, 0.3f, dark);
                m.box(0, 0.03f, -0.33f, 0.03f, 0.05f, 0.12f, dark);
                m.cylZ(0, 0.03f, -0.46f, -0.39f, 0.012f, steel, 8);
                m.push(); m.translate(0, 0, 0.0f); m.rotX(8); m.boxB(0, -0.15f, -0.02f, 0.03f, 0.15f, 0.045f, dark); m.pop();   // магазин
                m.push(); m.translate(0, -0.03f, 0.05f); m.rotX(14); m.boxB(0, -0.08f, 0, 0.034f, 0.1f, 0.045f, dark); m.pop();
                m.box(0, 0.025f, 0.22f, 0.03f, 0.04f, 0.14f, dark); m.box(0, 0.0f, 0.3f, 0.04f, 0.07f, 0.02f, acc);
                m.box(0, 0.09f, -0.12f, 0.014f, 0.018f, 0.05f, acc);
                break;
            case AR7:
                m.box(0, 0.03f, -0.07f, 0.048f, 0.085f, 0.36f, body);              // ствольная коробка
                m.box(0, 0.082f, -0.07f, 0.024f, 0.014f, 0.34f, dark);
                m.box(0, 0.03f, -0.42f, 0.052f, 0.06f, 0.30f, dark);               // цевьё
                m.box(0, 0.03f, -0.42f, 0.056f, 0.012f, 0.30f, acc);
                m.cylZ(0, 0.04f, -0.74f, -0.57f, 0.011f, steel, 8);                  // ствол
                m.cylZ(0, 0.04f, -0.8f, -0.74f, 0.017f, black, 8);                   // пламегаситель
                m.box(0, 0.075f, -0.58f, 0.012f, 0.05f, 0.012f, dark);               // мушка
                m.push(); m.translate(0, 0, -0.05f); m.rotX(-8); m.boxB(0, -0.175f, 0, 0.034f, 0.17f, 0.06f, dark); m.pop();   // магазин
                m.push(); m.translate(0, -0.03f, 0.09f); m.rotX(16); m.boxB(0, -0.08f, 0, 0.036f, 0.11f, 0.05f, wood); m.pop();
                m.box(0, 0.0f, 0.34f, 0.045f, 0.11f, 0.3f, wood);                    // приклад
                m.box(0, -0.01f, 0.5f, 0.05f, 0.13f, 0.02f, black);
                m.box(0, 0.105f, -0.1f, 0.016f, 0.03f, 0.1f, black);
                break;
            case RIFT:
                m.box(0, 0.03f, -0.06f, 0.046f, 0.08f, 0.32f, body);
                m.box(0, 0.078f, -0.06f, 0.022f, 0.012f, 0.3f, dark);
                m.box(0, 0.03f, -0.36f, 0.046f, 0.056f, 0.26f, dark);
                m.cylZ(0, 0.036f, -0.7f, -0.5f, 0.0105f, steel, 8);
                m.cylZ(0, 0.036f, -0.74f, -0.7f, 0.016f, black, 8);
                m.push(); m.translate(0, 0, -0.04f); m.rotX(-6); m.boxB(0, -0.15f, 0, 0.032f, 0.15f, 0.055f, acc); m.pop();
                m.push(); m.translate(0, -0.03f, 0.08f); m.rotX(16); m.boxB(0, -0.08f, 0, 0.034f, 0.11f, 0.048f, dark); m.pop();
                m.box(0, 0.015f, 0.28f, 0.04f, 0.09f, 0.2f, dark);
                m.box(0, 0.0f, 0.39f, 0.046f, 0.11f, 0.02f, acc);
                m.box(0, 0.1f, -0.06f, 0.03f, 0.04f, 0.14f, black); m.box(0, 0.1f, -0.131f, 0.022f, 0.03f, 0.004f, 0x4fc3ff);
                break;
            case LONGSHOT:
                m.box(0, 0.03f, -0.04f, 0.044f, 0.075f, 0.36f, wood);
                m.box(0, 0.045f, -0.4f, 0.04f, 0.05f, 0.4f, dark);
                m.cylZ(0, 0.05f, -1.08f, -0.6f, 0.0115f, steel, 8);
                m.cylZ(0, 0.05f, -1.14f, -1.08f, 0.018f, black, 8);
                m.box(0, 0.0f, 0.3f, 0.05f, 0.12f, 0.3f, wood);
                m.box(0, -0.01f, 0.46f, 0.055f, 0.13f, 0.02f, black);
                m.cylZ(0, 0.115f, -0.2f, 0.08f, 0.026f, black, 10);               // оптика
                m.cylZ(0, 0.115f, -0.25f, -0.2f, 0.034f, dark, 10);
                m.cylZ(0, 0.115f, 0.08f, 0.13f, 0.034f, dark, 10);
                m.box(0, 0.085f, -0.12f, 0.02f, 0.03f, 0.03f, dark);
                m.box(0.045f, 0.07f, 0.0f, 0.012f, 0.03f, 0.05f, steel); m.box(0.058f, 0.07f, 0.0f, 0.03f, 0.014f, 0.014f, steel);   // рукоять затвора
                m.push(); m.translate(0, -0.03f, 0.1f); m.rotX(15); m.boxB(0, -0.08f, 0, 0.034f, 0.1f, 0.045f, wood); m.pop();
                m.box(0, -0.06f, -0.05f, 0.03f, 0.05f, 0.06f, dark);
                break;
            case BREAKER:
                m.box(0, 0.025f, -0.03f, 0.05f, 0.075f, 0.24f, dark);
                m.cylZ(0, 0.048f, -0.86f, -0.14f, 0.017f, steel, 10);
                m.cylZ(0, 0.01f, -0.76f, -0.2f, 0.016f, dark, 10);
                m.box(0, -0.005f, -0.48f, 0.05f, 0.05f, 0.2f, wood);                  // цевьё
                m.box(0, 0.0f, 0.32f, 0.05f, 0.1f, 0.34f, wood);
                m.box(0, -0.01f, 0.5f, 0.055f, 0.12f, 0.02f, black);
                m.push(); m.translate(0, -0.03f, 0.06f); m.rotX(14); m.boxB(0, -0.075f, 0, 0.034f, 0.1f, 0.046f, wood); m.pop();
                m.box(0, 0.075f, -0.8f, 0.01f, 0.022f, 0.01f, acc);
                m.box(0, 0.082f, -0.05f, 0.016f, 0.012f, 0.1f, acc);
                break;
        }
    }
}
