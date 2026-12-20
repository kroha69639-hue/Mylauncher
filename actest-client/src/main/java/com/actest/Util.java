package com.actest;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

final class Util {
    static final Random RND = new Random();
    private Util() {}

    /** Шаг мыши в градусах: поворот кратен ему, как у настоящей мыши (против проверок GCD). */
    static double gcd(Minecraft mc) {
        double f = mc.options.sensitivity().get() * 0.6 + 0.2;
        return f * f * f * 8.0 * 0.15;
    }
    static float snapGcd(Minecraft mc, float delta) {
        double g = gcd(mc);
        return (float) (Math.round(delta / g) * g);
    }

    static float[] anglesTo(LocalPlayer p, Vec3 to) {
        Vec3 e = p.getEyePosition(); double dx = to.x - e.x, dy = to.y - e.y, dz = to.z - e.z, h = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0), pitch = (float) -Math.toDegrees(Math.atan2(dy, h));
        return new float[]{yaw, Mth.clamp(pitch, -90f, 90f)};
    }

    /** Повернуться к цели. smart: ограниченный шаг + GCD + небольшой шум; иначе мгновенно. Возвращает остаток угла. */
    static float rotate(Minecraft mc, LocalPlayer p, float[] to, boolean smart, float maxStep) {
        float dy = Mth.wrapDegrees(to[0] - p.getYRot()), dp = to[1] - p.getXRot();
        if (smart) {
            float step = maxStep * (0.6f + RND.nextFloat() * 0.4f);
            float n = (float) Math.hypot(dy, dp);
            if (n > step) { dy *= step / n; dp *= step / n; }
            dy += (RND.nextFloat() - 0.5f) * 0.25f; dp += (RND.nextFloat() - 0.5f) * 0.15f;
            dy = snapGcd(mc, dy); dp = snapGcd(mc, dp);
        }
        p.setYRot(p.getYRot() + dy); p.setXRot(Mth.clamp(p.getXRot() + dp, -90f, 90f));
        return (float) Math.hypot(Mth.wrapDegrees(to[0] - p.getYRot()), to[1] - p.getXRot());
    }

    static boolean moving(Minecraft mc) {
        return mc.options.keyUp.isDown() || mc.options.keyDown.isDown() || mc.options.keyLeft.isDown() || mc.options.keyRight.isDown();
    }
    /** Направление движения по нажатым клавишам (радианы мирового yaw) или NaN. */
    static double moveYaw(Minecraft mc, LocalPlayer p) {
        float f = (mc.options.keyUp.isDown() ? 1 : 0) - (mc.options.keyDown.isDown() ? 1 : 0);
        float s = (mc.options.keyLeft.isDown() ? 1 : 0) - (mc.options.keyRight.isDown() ? 1 : 0);
        if (f == 0 && s == 0) return Double.NaN;
        double yaw = Math.toRadians(p.getYRot());
        double a = Math.atan2(-s, f); // угол относительно взгляда
        return yaw + a;
    }
    static void setHSpeed(LocalPlayer p, double yawRad, double speed) {
        Vec3 m = p.getDeltaMovement();
        p.setDeltaMovement(-Math.sin(yawRad) * speed, m.y, Math.cos(yawRad) * speed);
    }
    static double hSpeed(LocalPlayer p) { Vec3 m = p.getDeltaMovement(); return Math.hypot(m.x, m.z); }
}
