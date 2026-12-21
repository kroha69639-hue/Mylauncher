package com.dulik;

import net.minecraft.util.Mth;

/**
 * Все ротации KillAura — отдельные алгоритмы в одном общем списке. Legit и HVH выбирают из него независимо.
 * step() получает ошибку наведения (dy, dp) и возвращает, на сколько градусов повернуть в этот тик.
 * null — в этот тик не крутить. Подгонка под шаг мыши, лимит ускорения и микро-дрейф делает KillAura.applyStep().
 */
final class Rotations {
    static final String[] NAMES = {"Smooth", "Inertia", "Burst", "Steps", "Spring", "Arc", "Fitts", "Owepor", "FOV", "Snap", "Ease", "Human"};
    static final int SMOOTH = 0, INERTIA = 1, BURST = 2, STEPS = 3, SPRING = 4, ARC = 5, FITTS = 6, OWEPOR = 7, FOV = 8, SNAP = 9, EASE = 10, HUMAN = 11;
    private Rotations() {}

    /** Состояние ротации между тиками. */
    static final class State {
        float velY, velP, arcSign = 1f, lastKy, lastKp; double ph;
        void reset() { velY = 0; velP = 0; lastKy = 0; lastKp = 0; arcSign = Util.RND.nextBoolean() ? 1f : -1f; ph = Util.RND.nextDouble() * 6.28; }
    }

    static float[] step(int id, State s, float dy, float dp, float max, int ticks) {
        float dist = (float) Math.hypot(dy, dp);
        if (dist < 0.001f) return new float[]{0f, 0f};
        float step;
        switch (id) {
            case INERTIA -> {            // скорость нарастает и гасится
                s.velY = Mth.clamp(s.velY * 0.62f + dy * 0.22f, -max, max); s.velP = Mth.clamp(s.velP * 0.62f + dp * 0.22f, -max * 0.6f, max * 0.6f);
                return new float[]{s.velY, s.velP};
            }
            case SPRING, FOV -> {        // пружина: колоколообразная скорость, как у живой руки
                s.velY = Mth.clamp(s.velY * 0.55f + dy * 0.16f, -max, max); s.velP = Mth.clamp(s.velP * 0.55f + dp * 0.11f, -max * 0.6f, max * 0.6f);
                return new float[]{s.velY, s.velP};
            }
            case OWEPOR -> {             // редкие мягкие подводки (KillAura не зовёт её, пока прицел и так на цели)
                s.velY = Mth.clamp(s.velY * 0.5f + dy * 0.2f, -max * 0.55f, max * 0.55f); s.velP = Mth.clamp(s.velP * 0.5f + dp * 0.14f, -max * 0.35f, max * 0.35f);
                return new float[]{s.velY, s.velP};
            }
            case ARC -> {                // путь слегка изогнут, а не прямая линия
                step = Math.min(dist, Math.min(max, Math.max(1.6f, dist * 0.26f)));
                float ux = dy / dist, uy = dp / dist;
                float bend = Math.min(1f, dist / 25f) * s.arcSign * (0.25f + 0.1f * (float) Math.sin(ticks * 0.2 + s.ph));
                return new float[]{(ux - uy * bend) * step, (uy + ux * bend) * step * 0.8f};
            }
            case FITTS -> {              // закон Фиттса: быстро издалека, у цели мелкие поправки
                step = dist > 12f ? Math.min(max, dist * 0.38f) : Math.max(0.5f, dist * 0.22f);
                step = Math.min(dist, step * (0.85f + Util.RND.nextFloat() * 0.3f));
                return new float[]{dy * step / dist, dp * step / dist};
            }
            case STEPS -> {              // короткие шаги раз в несколько тиков
                if (ticks % 3 != 0) return null;
                step = Math.min(dist, max * 0.9f);
                return new float[]{dy * step / dist, dp * step / dist};
            }
            case BURST -> { step = Math.min(dist, max); return new float[]{dy * step / dist, dp * step / dist}; }   // полная скорость до цели
            case SNAP -> { return new float[]{dy, dp}; }                                                              // мгновенно
            case EASE -> { return new float[]{dy * 0.55f, dp * 0.55f}; }                                              // половина остатка за тик
            case HUMAN -> {              // быстро, но шаг каждый раз разный, с лёгким шумом
                step = Math.min(dist, max * (0.6f + Util.RND.nextFloat() * 0.4f)); step = Math.max(step, dist * 0.45f);
                return new float[]{dy * step / dist + (Util.RND.nextFloat() - 0.5f) * 0.3f, dp * step / dist + (Util.RND.nextFloat() - 0.5f) * 0.2f};
            }
            default -> {                 // SMOOTH: доля остатка со случайным множителем
                step = Math.min(dist, Math.min(max, Math.max(2.0f, dist * (0.28f + Util.RND.nextFloat() * 0.14f))));
                return new float[]{dy * step / dist, dp * step / dist};
            }
        }
    }
}
