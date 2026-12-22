package com.dulik;

import net.minecraft.util.Mth;

import java.util.List;

/**
 * Все ротации KillAura — отдельные алгоритмы со своими настройками. Legit и HVH выбирают ротацию независимо
 * и хранят свои значения настроек каждой ротации. step() получает ошибку наведения (dy, dp) и возвращает, на сколько
 * градусов повернуть в этот тик (null — не крутить). Подгонку под шаг мыши, лимит ускорения и дрейф делает KillAura.applyStep().
 */
final class Rotations {
    static final String[] NAMES = {"Smooth", "Inertia", "Burst", "Steps", "Spring", "Arc", "Fitts", "Owepor", "FOV", "Snap", "Ease", "Human", "Obhod", "Track"};
    static final int SMOOTH = 0, INERTIA = 1, BURST = 2, STEPS = 3, SPRING = 4, ARC = 5, FITTS = 6, OWEPOR = 7, FOV = 8, SNAP = 9, EASE = 10, HUMAN = 11, OBHOD = 12, TRACK = 13;
    private Rotations() {}

    /** Состояние ротации между тиками. */
    static final class State {
        float velY, velP, arcSign = 1f, lastKy, lastKp; double ph;
        /** Для Obhod: дельта до камеры игрока, готовность к удару, флаг «без лимита ускорения». */
        float cdy, cdp; boolean ready, noAccel; int ft;
        void reset() { velY = 0; velP = 0; lastKy = 0; lastKp = 0; arcSign = Util.RND.nextBoolean() ? 1f : -1f; ph = Util.RND.nextDouble() * 6.28; }
    }

    /** Свои настройки каждой ротации (новый набор на каждый режим KillAura). */
    static List<Setting> create(int id) {
        return switch (id) {
            case SMOOTH -> List.of(Setting.num("Min step", 0.5, 5, 2.0, 0.5), Setting.num("Fraction", 0.1, 0.8, 0.35, 0.05));
            case INERTIA -> List.of(Setting.num("Damping", 0.3, 0.9, 0.62, 0.02), Setting.num("Gain", 0.05, 0.5, 0.22, 0.01));
            case STEPS -> List.of(Setting.num("Every N ticks", 2, 6, 3, 1), Setting.num("Step %", 30, 100, 90, 5));
            case SPRING -> List.of(Setting.num("Damping", 0.3, 0.8, 0.55, 0.01), Setting.num("Stiffness", 0.05, 0.4, 0.16, 0.01));
            case ARC -> List.of(Setting.num("Curve", 0, 0.6, 0.25, 0.05), Setting.num("Step fraction", 0.1, 0.6, 0.26, 0.02));
            case FITTS -> List.of(Setting.num("Far fraction", 0.2, 0.7, 0.38, 0.02), Setting.num("Near fraction", 0.1, 0.5, 0.22, 0.02));
            case OWEPOR -> List.of(Setting.num("Softness", 0.1, 0.4, 0.2, 0.01), Setting.num("Hold margin", 0, 0.3, 0, 0.05));
            case FOV -> List.of(Setting.num("Rotation FOV", 5, 90, 25, 1), Setting.num("Stiffness", 0.05, 0.4, 0.16, 0.01));
            case EASE -> List.of(Setting.num("Factor", 0.2, 1.0, 0.55, 0.05));
            case HUMAN -> List.of(Setting.num("Min speed %", 30, 90, 60, 5), Setting.num("Jitter", 0, 1, 0.3, 0.05));
            case OBHOD -> List.of(Setting.num("Flick speed %", 40, 100, 85, 5), Setting.num("Release %", 20, 90, 55, 5), Setting.num("Pre ticks", 0, 4, 2, 1));
            case TRACK -> List.of(Setting.num("Stiffness", 0.15, 0.7, 0.4, 0.01), Setting.num("Damping", 0.3, 0.8, 0.58, 0.01), Setting.num("Aim noise", 0, 1.5, 0.35, 0.05));
            default -> List.of();      // Burst, Snap — без настроек
        };
    }

    private static float v(List<Setting> p, int i) { return (float) p.get(i).d(); }

    static float[] step(int id, State s, float dy, float dp, float max, int ticks, List<Setting> p) {
        float dist = (float) Math.hypot(dy, dp);
        s.noAccel = false;
        if (dist < 0.001f && !(id == OBHOD && !s.ready)) return new float[]{0f, 0f};
        float step;
        switch (id) {
            case INERTIA -> {
                s.velY = Mth.clamp(s.velY * v(p, 0) + dy * v(p, 1), -max, max); s.velP = Mth.clamp(s.velP * v(p, 0) + dp * v(p, 1), -max * 0.6f, max * 0.6f);
                return new float[]{s.velY, s.velP};
            }
            case SPRING, FOV -> {        // пружина: колоколообразная скорость, как у живой руки
                float damp = id == SPRING ? v(p, 0) : 0.55f, k = id == SPRING ? v(p, 1) : v(p, 1);
                s.velY = Mth.clamp(s.velY * damp + dy * k, -max, max); s.velP = Mth.clamp(s.velP * damp + dp * k * 0.7f, -max * 0.6f, max * 0.6f);
                return new float[]{s.velY, s.velP};
            }
            case OWEPOR -> {             // редкие мягкие подводки (KillAura не зовёт её, пока прицел и так на цели)
                float k = v(p, 0);
                s.velY = Mth.clamp(s.velY * 0.5f + dy * k, -max * 0.55f, max * 0.55f); s.velP = Mth.clamp(s.velP * 0.5f + dp * k * 0.7f, -max * 0.35f, max * 0.35f);
                return new float[]{s.velY, s.velP};
            }
            case ARC -> {                // путь слегка изогнут, а не прямая линия
                step = Math.min(dist, Math.min(max, Math.max(1.6f, dist * v(p, 1))));
                float ux = dy / dist, uy = dp / dist;
                float bend = Math.min(1f, dist / 25f) * s.arcSign * (v(p, 0) + 0.1f * (float) Math.sin(ticks * 0.2 + s.ph));
                return new float[]{(ux - uy * bend) * step, (uy + ux * bend) * step * 0.8f};
            }
            case FITTS -> {              // закон Фиттса: быстро издалека, у цели мелкие поправки
                step = dist > 12f ? Math.min(max, dist * v(p, 0)) : Math.max(0.5f, dist * v(p, 1));
                step = Math.min(dist, step * (0.85f + Util.RND.nextFloat() * 0.3f));
                return new float[]{dy * step / dist, dp * step / dist};
            }
            case STEPS -> {              // короткие шаги раз в N тиков
                if (ticks % Math.max(1, (int) v(p, 0)) != 0) return null;
                step = Math.min(dist, max * v(p, 1) / 100f);
                return new float[]{dy * step / dist, dp * step / dist};
            }
            case BURST -> { step = Math.min(dist, max); return new float[]{dy * step / dist, dp * step / dist}; }
            case SNAP -> { return new float[]{dy, dp}; }
            case EASE -> { return new float[]{dy * v(p, 0), dp * v(p, 0)}; }
            case OBHOD -> {              // рывок на цель только перед ударом, между ударами серверный поворот идёт за камерой
                s.noAccel = true;
                if (s.ready) {
                    s.ft++;
                    if (dist < 1.2f) return new float[]{dy * 0.5f, dp * 0.5f};
                    float fr = s.ft <= 1 ? 0.45f : s.ft == 2 ? 0.8f : 1f;     // колоколообразный рывок: разгон, основной ход, добор
                    float cap = max * v(p, 0) / 100f * (0.85f + Util.RND.nextFloat() * 0.3f);
                    step = Math.min(dist, Math.max(cap * fr, dist * 0.6f * fr));
                    return new float[]{dy * step / dist, dp * step / dist};
                }
                s.ft = 0;
                float cd = (float) Math.hypot(s.cdy, s.cdp);
                if (cd < 0.7f) return new float[]{0f, 0f};
                float f = Math.min(1f, v(p, 1) / 100f * (0.8f + Util.RND.nextFloat() * 0.4f));
                return new float[]{s.cdy * f, s.cdp * f};
            }
            case TRACK -> {              // видимое плавное «залипание»: цель держится у перекрестия, лёгкий шум в наведении
                float k = v(p, 0), dmp = v(p, 1), nz = v(p, 2);
                s.velY = Mth.clamp(s.velY * dmp + dy * k, -max, max); s.velP = Mth.clamp(s.velP * dmp + dp * k * 0.8f, -max * 0.7f, max * 0.7f);
                float wob = (float) Math.sin(ticks * 0.21 + s.ph) * nz * 0.5f;
                return new float[]{s.velY + wob + (Util.RND.nextFloat() - 0.5f) * nz * 0.3f, s.velP + wob * 0.5f + (Util.RND.nextFloat() - 0.5f) * nz * 0.2f};
            }
            case HUMAN -> {              // быстро, но шаг каждый раз разный, с лёгким шумом
                float lo = v(p, 0) / 100f, j = v(p, 1);
                step = Math.min(dist, max * (lo + Util.RND.nextFloat() * (1f - lo))); step = Math.max(step, dist * 0.45f);
                return new float[]{dy * step / dist + (Util.RND.nextFloat() - 0.5f) * j, dp * step / dist + (Util.RND.nextFloat() - 0.5f) * j * 0.66f};
            }
            default -> {                 // SMOOTH: доля остатка со случайным множителем
                step = Math.min(dist, Math.min(max, Math.max(v(p, 0), dist * v(p, 1) * (0.8f + Util.RND.nextFloat() * 0.4f))));
                return new float[]{dy * step / dist, dp * step / dist};
            }
        }
    }
}
