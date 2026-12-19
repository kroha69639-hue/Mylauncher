package com.strikezone.app;

/** Построение мешей персонажей, рук от первого лица и эффектов (чистая Java, без Android). */
final class Models {
    static float deg(float r) { return (float) Math.toDegrees(r); }

    static void bot(Mesh m, Actor a, int viewTeam, boolean isView) {
        int shirt = a.team == 0 ? 0x2d5fa8 : 0xb8452c, pants = 0x2a2d35, skinc = 0xd9a98a, helm = a.team == 0 ? 0x1f3f70 : 0x6a2a1c;
        m.push(); m.translate(a.x, a.y, a.z); m.rotY(deg(a.yaw));
        if (!a.alive) { float f = Math.min(1f, a.deadT * 3f); m.rotX(90 * f); }
        float sp = (float) Math.sqrt(a.vx * a.vx + a.vz * a.vz) + (a.alive && !a.player ? 1f : 0f);
        float sw = a.alive ? (float) Math.sin(a.walk * 2.2f) * 32f * Math.min(1f, sp) : 0;
        if (a.alive && !a.player && Math.abs(a.vx) + Math.abs(a.vz) < 0.01f && a.target != null) sw *= 0.3f;
        for (int s = -1; s <= 1; s += 2) { m.push(); m.translate(s * 0.11f, 0.85f, 0); m.rotX(sw * s); m.boxB(0, -0.85f, 0, 0.17f, 0.85f, 0.2f, pants); m.box(0, -0.8f, -0.03f, 0.18f, 0.12f, 0.26f, 0x15161a); m.box(0, -0.45f, -0.09f, 0.15f, 0.16f, 0.05f, 0x23262d); m.pop(); }
        m.box(0, 1.12f, 0, 0.46f, 0.58f, 0.25f, shirt); m.box(0, 1.14f, -0.02f, 0.4f, 0.4f, 0.26f, 0x2b2f38);
        m.box(0, 1.62f, 0, 0.22f, 0.24f, 0.22f, skinc); m.box(0, 1.72f, 0, 0.27f, 0.13f, 0.27f, helm); m.box(0, 1.6f, -0.12f, 0.2f, 0.05f, 0.03f, 0x15161a);
        m.box(0.19f, 1.22f, -0.17f, 0.09f, 0.09f, 0.4f, shirt); m.box(-0.1f, 1.2f, -0.3f, 0.09f, 0.09f, 0.4f, shirt);
        m.box(0.19f, 1.22f, -0.4f, 0.075f, 0.075f, 0.08f, 0x23262b); m.box(-0.1f, 1.2f, -0.5f, 0.075f, 0.075f, 0.08f, 0x23262b);
        if (a.alive) {
            int w = a.curW();
            m.push(); m.translate(0.1f, 1.17f, -0.12f); m.rotX(deg(a.pitch)); Weapons.model(m, w, a.skin[w]);
            if (a.cd > Weapons.RATE[w] - 0.045f && w != Weapons.KNIFE) { float[] mz = Weapons.MUZZLE[w]; m.boxMM(mz[0] - 0.04f, mz[1] - 0.04f, mz[2] - 0.12f, mz[0] + 0.04f, mz[1] + 0.04f, mz[2], 1f, 0.85f, 0.4f, 0.5f, Mesh.F_ALL); }
            m.pop();
            if (a.team == viewTeam && !isView) m.boxMM(-0.06f, 2.05f, -0.06f, 0.06f, 2.17f, 0.06f, 0.3f, 0.7f, 1f, 0.5f, Mesh.F_ALL);
        }
        m.pop();
    }

    /** оружие и руки от первого лица; координаты — пространство камеры */
    static void viewmodel(Mesh m, Actor p, float bob, float kick) {
        int w = p.curW();
        float bx = (float) Math.sin(bob) * 0.008f, by = -(float) Math.abs(Math.cos(bob)) * 0.006f;
        float dip = 0;
        if (p.switchT > 0) dip += p.switchT / 0.45f * 0.3f;
        if (p.reloading) { float pr = 1f - p.reloadT / Math.max(0.1f, Weapons.RELOAD[w]); dip += (float) Math.sin(Math.PI * pr) * 0.2f; }
        m.translate(0.15f + bx, -0.16f + by - dip, -0.32f + kick * 0.05f);
        m.rotX(kick * (w == Weapons.KNIFE ? -40f : 4f) + dip * 40f);
        if (w == Weapons.KNIFE) m.rotY(-kick * 25f);
        Weapons.model(m, w, p.skin[w]);
        Hands.draw(m, w, 0x2a3b55);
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
