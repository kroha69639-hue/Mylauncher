package com.hillracer.app;

/** Машины. Все параметры в метрах и условных единицах физики. */
final class Cars {
    final String name;
    final int color, color2;
    final float wb;      // колёсная база
    final float wr;      // радиус колеса
    final float wOff;    // насколько колёса ниже центра корпуса
    final float power;   // сила двигателя
    final float grip;    // сцепление
    final float vmax;    // макс. скорость м/с
    final float susp;    // жёсткость подвески
    final boolean awd;   // полный привод
    final float len;     // половина длины корпуса
    final float cabH;    // высота кабины
    final float inertia; // инерция вращения

    Cars(String name, int color, int color2, float wb, float wr, float wOff, float power, float grip,
         float vmax, float susp, boolean awd, float len, float cabH, float inertia) {
        this.name = name; this.color = color; this.color2 = color2; this.wb = wb; this.wr = wr; this.wOff = wOff;
        this.power = power; this.grip = grip; this.vmax = vmax; this.susp = susp; this.awd = awd;
        this.len = len; this.cabH = cabH; this.inertia = inertia;
    }

    static final Cars[] ALL = {
        new Cars("Джип",        0xFF2E7D32, 0xFF1B5E20, 2.1f, 0.50f, 0.28f, 1.0f, 1.0f, 20f, 1.0f, true, 1.25f, 0.55f, 1.0f),
        new Cars("Багги",       0xFFFF9800, 0xFFE65100, 1.9f, 0.45f, 0.25f, 1.1f, 1.1f, 24f, 0.8f, false, 1.10f, 0.30f, 0.8f),
        new Cars("Монстр-трак", 0xFF1565C0, 0xFF0D47A1, 2.4f, 0.85f, 0.10f, 1.2f, 1.3f, 18f, 0.9f, true, 1.45f, 0.55f, 1.4f),
        new Cars("Спорткар",    0xFFD32F2F, 0xFF8E0000, 2.4f, 0.40f, 0.15f, 1.4f, 0.9f, 34f, 1.3f, false, 1.45f, 0.35f, 1.0f),
        new Cars("Грузовик",    0xFF6D4C41, 0xFF3E2723, 2.8f, 0.60f, 0.25f, 1.0f, 1.2f, 16f, 1.1f, true, 1.70f, 0.75f, 1.8f),
        new Cars("Ракета",      0xFFAB47BC, 0xFF6A1B9A, 2.6f, 0.45f, 0.20f, 2.5f, 1.3f, 45f, 1.2f, true, 1.55f, 0.30f, 1.1f),
    };
}
