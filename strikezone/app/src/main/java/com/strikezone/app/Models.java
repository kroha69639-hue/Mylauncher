package com.strikezone.app;

import java.nio.ByteBuffer;
import java.util.ArrayList;

/** Построение мешей персонажей, рук от первого лица и эффектов (чистая Java, без Android). */
final class Models {
    static float deg(float r) { return (float) Math.toDegrees(r); }

    // ---- выпеченные модели (assets/models.bin) ----
    static final int P_HAND_R_SMALL = 0, P_HAND_R = 1, P_HAND_L = 2, P_HAND_L_CLAMP = 3, P_BODY = 4, P_COUNT = 40;
    static float[][] PV = new float[P_COUNT][]; static short[][] PI = new short[P_COUNT][]; static boolean loaded;

    static void loadProps(byte[] data, int base) {
        ByteBuffer b = ByteBuffer.wrap(data); b.getInt(); int n = b.getInt();
        for (int m0 = 0; m0 < n && base + m0 < P_COUNT; m0++) { int m = base + m0;
            int nv = b.getInt(), ni = b.getInt();
            float[] v = new float[nv * Mesh.STRIDE]; b.asFloatBuffer().get(v); b.position(b.position() + v.length * 4);
            short[] idx = new short[ni]; b.asShortBuffer().get(idx); b.position(b.position() + ni * 2);
            PV[m] = v; PI[m] = idx;
        }
        if (base > 0) loaded = true;
    }

    static final class Inst { int prop, team; final float[] m = new float[16]; }
    static final class InstList {
        final ArrayList<Inst> a = new ArrayList<>(); int n;
        void clear() { n = 0; }
        void add(int prop, int team, Mesh src) { Inst i; if (n < a.size()) i = a.get(n); else { i = new Inst(); a.add(i); } i.prop = prop; i.team = team; src.mat16Into(i.m); n++; }
    }
    /** для стенда проверки: разворачивает экземпляры в обычный меш */
    static void flatten(Mesh dst, InstList il) {
        for (int i = 0; i < il.n; i++) {
            Inst in = il.a.get(i); if (PV[in.prop] == null) continue;
            float[] t = in.m; dst.push(); dst.ident(); dst.translate(t[12], t[13], t[14]);
            // вращение берём из матрицы через временный меш
            dst.setRot(t); dst.addIndexed(PV[in.prop], PI[in.prop]); dst.pop();
        }
    }

    static int weaponClass(int w) {
        switch (w) { case Weapons.P9: case Weapons.HAWK: return 0; case Weapons.VECTOR: return 1; case Weapons.KNIFE: return 3; default: return 2; }
    }
    /** где у бойца правая ладонь для каждого класса хвата (совпадает с tools: build.py) */
    static final float[][] PR = {{0.07f, 1.36f, -0.38f}, {0.13f, 1.25f, -0.10f}, {0.13f, 1.25f, -0.10f}, {0.17f, 1.20f, -0.25f}};

    static void bot(Mesh m, InstList il, Actor a, int viewTeam, boolean isView) {
        m.push(); m.translate(a.x, a.y, a.z); m.rotY(deg(a.yaw));
        int w = a.curW(); int cls = a.alive ? weaponClass(w) : 2;
        if (!a.alive) { float f = Math.min(1f, a.deadT * 3f); m.rotX(90 * f); }
        float cyc = (a.walk * 2.2f / (float) (2 * Math.PI)); cyc -= Math.floor(cyc);
        int frame = a.alive && a.spd > 0.4f ? Math.min(7, (int) (cyc * 8)) : 8;
        il.add(P_BODY + cls * 9 + frame, a.team, m);
        if (a.alive) {
            m.push();
            float[] pr = PR[cls];
            if (w == Weapons.KNIFE) m.translate(pr[0] - 0.02f, pr[1], pr[2]);
            else {
                float[] g = Hands.GRIP[w]; float t = (float) Math.toRadians(g[2]);
                float gy = g[1] - 0.42f * g[5] * (float) Math.cos(t), gz = g[0] - 0.42f * g[5] * (float) Math.sin(t);
                m.translate(pr[0] - 0.03f, pr[1] - gy, pr[2] - gz);
            }
            Weapons.model(m, w, a.skin[w]);
            if (a.cd > Weapons.RATE[w] - 0.045f && w != Weapons.KNIFE) { float[] mz = Weapons.MUZZLE[w]; m.boxMM(mz[0] - 0.04f, mz[1] - 0.04f, mz[2] - 0.12f, mz[0] + 0.04f, mz[1] + 0.04f, mz[2], 1f, 0.85f, 0.4f, 0.5f, Mesh.F_ALL); }
            m.pop();
        }
        if (a.alive && a.team == viewTeam && !isView) m.boxMM(-0.06f, 2.05f, -0.06f, 0.06f, 2.17f, 0.06f, 0.3f, 0.7f, 1f, 0.5f, Mesh.F_ALL);
        m.pop();
    }

    /** оружие и руки от первого лица; координаты — пространство камеры */
    static void viewmodel(Mesh m, InstList il, Actor p, float bob, float kick) {
        int w = p.curW();
        float bx = (float) Math.sin(bob) * 0.008f, by = -(float) Math.abs(Math.cos(bob)) * 0.006f;
        float dip = 0;
        if (p.switchT > 0) dip += p.switchT / 0.45f * 0.3f;
        if (p.reloading) { float pr = 1f - p.reloadT / Math.max(0.1f, Weapons.RELOAD[w]); dip += (float) Math.sin(Math.PI * pr) * 0.2f; }
        m.translate(0.15f + bx, -0.16f + by - dip, -0.32f + kick * 0.05f);
        m.rotX(kick * (w == Weapons.KNIFE ? -40f : 4f) + dip * 40f);
        if (w == Weapons.KNIFE) m.rotY(-kick * 25f);
        Weapons.model(m, w, p.skin[w]);
        Hands.draw(m, il, w, 0x2a3b55);
        if (kick > 0.65f && w != Weapons.KNIFE) { float[] mz = Weapons.MUZZLE[w]; m.boxMM(mz[0] - 0.035f, mz[1] - 0.035f, mz[2] - 0.1f, mz[0] + 0.035f, mz[1] + 0.035f, mz[2], 1f, 0.85f, 0.4f, 0.5f, Mesh.F_ALL); }
    }

    static void fx(Mesh m, Game gm) {
        for (Game.Tracer t : gm.tracers) {
            float dx = t.x1 - t.x0, dy = t.y1 - t.y0, dz = t.z1 - t.z0, l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz); if (l < 0.5f) continue;
            int n = Math.min(40, (int) (l / 1.4f) + 1);
            for (int i = 0; i < n; i++) { float k = (i + 0.5f) / n; float x = t.x0 + dx * k, y = t.y0 + dy * k, z = t.z0 + dz * k; m.boxMM(x - 0.018f, y - 0.018f, z - 0.018f, x + 0.018f, y + 0.018f, z + 0.018f, 1f, 0.9f, 0.5f, 0.5f, Mesh.F_ALL); }
        }
        for (Game.Particle p : gm.parts) {
            float r = (((p.color >> 16) & 255) / 255f), g = (((p.color >> 8) & 255) / 255f), b = ((p.color & 255) / 255f), s = p.size;
            m.boxMM(p.x - s, p.y - s, p.z - s, p.x + s, p.y + s, p.z + s, r, g, b, 1f, Mesh.F_ALL);
        }
    }
}
