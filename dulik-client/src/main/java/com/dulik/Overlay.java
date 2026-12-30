package com.dulik;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Общая проекция мира на экран (физические пиксели) и цвета для ESP и Target. Рисуется в HUD, поэтому работает всегда, без шейдеров. */
public final class Overlay {
    private Overlay() {}
    static void draw(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance(); if (mc.player == null || mc.level == null) return;
        int acc = Theme.acc();
        Esp e = ModuleManager.get(Esp.class); if (e != null && e.on) e.draw(g, mc, acc);
        Target t = ModuleManager.get(Target.class); if (t != null && t.on) t.draw(g, mc, acc);
        Cam c = null; float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        for (Module m : ModuleManager.ALL) if (m.on && m instanceof Vis v) {
            if (c == null) { c = cam(g); if (c == null) break; g.pose().pushMatrix(); g.pose().scale(1f / c.s, 1f / c.s); }
            try { v.draw(g, mc, c, acc, pt); } catch (Throwable ignored) {}
        }
        if (c != null) g.pose().popMatrix();
    }

    public static volatile float worldFov = 0;
    static final String[] COLORS = {"Theme", "Red", "Green", "Blue", "Purple", "Pink", "Yellow", "Cyan", "Orange", "White", "Rainbow"};
    private static final int[] RGB = {0, 0xFF4D5E, 0x3DDC84, 0x4F8CFF, 0xA96BFF, 0xFF6BC8, 0xFFD84D, 0x4DE1F0, 0xFF9A3D, 0xFFFFFF};

    static int color(int idx, int acc, double phase) {
        if (idx == 0) return acc | 0xFF000000;
        if (idx >= 10) return java.awt.Color.HSBtoRGB((float) ((System.currentTimeMillis() / 2500.0 + phase) % 1.0), 0.7f, 1f) | 0xFF000000;
        return RGB[idx] | 0xFF000000;
    }

    /** Камера игрока: проекция точек мира. */
    static final class Cam {
        double ex, ey, ez, W, H, F0; double[] f, r, u; int s;
        /** @return {x, y, глубина} в физических пикселях или null, если точка за камерой. */
        double[] p(double x, double y, double z) {
            double vx = x - ex, vy = y - ey, vz = z - ez, zc = vx * f[0] + vy * f[1] + vz * f[2];
            if (zc < 0.08) return null;
            return new double[]{W / 2 + (vx * r[0] + vy * r[1] + vz * r[2]) / zc * F0, H / 2 - (vx * u[0] + vy * u[1] + vz * u[2]) / zc * F0, zc};
        }
    }

    static Cam cam(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !mc.options.getCameraType().isFirstPerson()) return null;
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 eye = mc.player.getEyePosition(pt);
        double yr = Math.toRadians(mc.player.getViewYRot(pt)), pr = Math.toRadians(mc.player.getViewXRot(pt));
        Cam c = new Cam(); c.s = Draw.gs(); c.W = g.guiWidth() * (double) c.s; c.H = g.guiHeight() * (double) c.s;
        c.ex = eye.x; c.ey = eye.y; c.ez = eye.z;
        c.f = new double[]{-Math.sin(yr) * Math.cos(pr), -Math.sin(pr), Math.cos(yr) * Math.cos(pr)}; c.r = new double[]{-Math.cos(yr), 0, -Math.sin(yr)};
        c.u = new double[]{c.r[1] * c.f[2] - c.r[2] * c.f[1], c.r[2] * c.f[0] - c.r[0] * c.f[2], c.r[0] * c.f[1] - c.r[1] * c.f[0]};
        c.F0 = (c.H / 2) / Math.tan(Math.toRadians(worldFov > 1 ? worldFov : mc.options.fov().get()) / 2);
        return c;
    }

    /** Рамка сущности (с интерполяцией) в экранных пикселях: {x0, y0, x1, y1, глубина} или null. */
    static double[] box(Cam c, Entity e, float pt) {
        double ix = e.xo + (e.getX() - e.xo) * pt, iy = e.yo + (e.getY() - e.yo) * pt, iz = e.zo + (e.getZ() - e.zo) * pt;
        AABB b = e.getBoundingBox().move(ix - e.getX(), iy - e.getY(), iz - e.getZ());
        double x0 = 1e9, y0 = 1e9, x1 = -1e9, y1 = -1e9, z = 0;
        for (int i = 0; i < 8; i++) {
            double[] q = c.p((i & 1) == 0 ? b.minX : b.maxX, (i & 2) == 0 ? b.minY : b.maxY, (i & 4) == 0 ? b.minZ : b.maxZ);
            if (q == null) return null;
            x0 = Math.min(x0, q[0]); y0 = Math.min(y0, q[1]); x1 = Math.max(x1, q[0]); y1 = Math.max(y1, q[1]); z += q[2] / 8;
        }
        return new double[]{x0, y0, x1, y1, z};
    }

    // ---- примитивы в физических пикселях (pose уже уменьшен на 1/gs)
    static void frame(GuiGraphics g, int x0, int y0, int x1, int y1, int th, int col) {
        g.fill(x0, y0, x1, y0 + th, col); g.fill(x0, y1 - th, x1, y1, col); g.fill(x0, y0 + th, x0 + th, y1 - th, col); g.fill(x1 - th, y0 + th, x1, y1 - th, col);
    }
    static void corners(GuiGraphics g, int x0, int y0, int x1, int y1, int th, int col) {
        int lw = Math.max(th * 3, (x1 - x0) / 4), lh = Math.max(th * 3, (y1 - y0) / 4);
        g.fill(x0, y0, x0 + lw, y0 + th, col); g.fill(x0, y0, x0 + th, y0 + lh, col);
        g.fill(x1 - lw, y0, x1, y0 + th, col); g.fill(x1 - th, y0, x1, y0 + lh, col);
        g.fill(x0, y1 - th, x0 + lw, y1, col); g.fill(x0, y1 - lh, x0 + th, y1, col);
        g.fill(x1 - lw, y1 - th, x1, y1, col); g.fill(x1 - th, y1 - lh, x1, y1, col);
    }
    static void strokePoly(GuiGraphics g, double[] px, double[] py, double th, int col) {
        int n = px.length;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n; double dx = px[j] - px[i], dy = py[j] - py[i], l = Math.max(1e-6, Math.hypot(dx, dy)), nx = -dy / l * th / 2, ny = dx / l * th / 2;
            Draw.polyAA(g, new double[]{px[i] + nx, px[j] + nx, px[j] - nx, px[i] - nx}, new double[]{py[i] + ny, py[j] + ny, py[j] - ny, py[i] - ny}, col);
        }
    }
}
