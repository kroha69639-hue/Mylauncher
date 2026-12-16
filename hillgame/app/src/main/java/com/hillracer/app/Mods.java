package com.hillracer.app;

import android.content.Context;
import android.content.SharedPreferences;

/** Настройки мод-меню + сохранение. */
final class Mods {
    static int car = 0;
    static float speed = 1f, power = 1f, gravity = 1f, grip = 1f, susp = 1f, wheel = 1f;
    static float coinMult = 1f;
    static boolean infFuel = false, god = false, nitro = false, autoGas = false;
    static long coins = 0;
    static float best = 0;

    static SharedPreferences sp;

    static void load(Context c) {
        sp = c.getSharedPreferences("hillracer", Context.MODE_PRIVATE);
        car = Math.max(0, Math.min(Cars.ALL.length - 1, sp.getInt("car", 0)));
        speed = sp.getFloat("speed", 1f); power = sp.getFloat("power", 1f);
        gravity = sp.getFloat("gravity", 1f); grip = sp.getFloat("grip", 1f);
        susp = sp.getFloat("susp", 1f); wheel = sp.getFloat("wheel", 1f);
        coinMult = sp.getFloat("coinMult", 1f);
        infFuel = sp.getBoolean("infFuel", false); god = sp.getBoolean("god", false);
        nitro = sp.getBoolean("nitro", false); autoGas = sp.getBoolean("autoGas", false);
        coins = sp.getLong("coins", 0); best = sp.getFloat("best", 0);
    }

    static void save() {
        if (sp == null) return;
        sp.edit().putInt("car", car).putFloat("speed", speed).putFloat("power", power)
            .putFloat("gravity", gravity).putFloat("grip", grip).putFloat("susp", susp).putFloat("wheel", wheel)
            .putFloat("coinMult", coinMult).putBoolean("infFuel", infFuel).putBoolean("god", god)
            .putBoolean("nitro", nitro).putBoolean("autoGas", autoGas)
            .putLong("coins", coins).putFloat("best", best).apply();
    }

    static void reset() {
        speed = power = gravity = grip = susp = wheel = 1f;
        coinMult = 1f;
        infFuel = god = nitro = autoGas = false;
    }
}
