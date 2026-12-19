package com.strikezone.app;

import java.util.ArrayList;
import java.util.Random;

/** Логика матча 5 на 5: раунды, экономика, боты, стрельба. */
final class Game {
    static final int PH_BUY = 0, PH_LIVE = 1, PH_END = 2, PH_OVER = 3;
    static final float BUY_TIME = 7f, LIVE_TIME = 100f, END_TIME = 4.5f;
    static final int WIN_SCORE = 5;
    static final int EV_SHOT = 0, EV_HIT = 1, EV_KILL = 2, EV_HURT = 3, EV_RELOAD = 4, EV_ROUND = 5, EV_WIN = 6, EV_LOSE = 7, EV_EMPTY = 8, EV_SWITCH = 9, EV_STEP = 10;

    static final class Input {
        float mx, mz, lookX, lookY;
        boolean fire, jump, reload, scopeToggle;
        int switchTo = -1;
        boolean buyArmor; int buyWeapon = -1;
    }
    static final class Tracer { float x0, y0, z0, x1, y1, z1, life; int color; }
    static final class Particle { float x, y, z, vx, vy, vz, life; int color; float size; }
    static final class Feed { String text; float life; int color; }

    final GameMap map; final Actor player; final ArrayList<Actor> all = new ArrayList<>();
    final Random rnd = new Random();
    int phase = PH_BUY; float phaseT = BUY_TIME; int round = 1; final int[] score = new int[2]; int lastWinner = -1;
    final ArrayList<Tracer> tracers = new ArrayList<>(); final ArrayList<Particle> parts = new ArrayList<>(); final ArrayList<Feed> feed = new ArrayList<>();
    final ArrayList<int[]> events = new ArrayList<>();
    float hitMark, hurtFlash, shake, vmKick, vmBob, scopeT; float sens = 1f;
    int difficulty; boolean playerScoped;
    Actor killer; float matchRewardCoins; boolean matchWon;
    int playerStartKills;

    Game(int mapId, int difficulty, int[] skins) {
        this.map = GameMap.build(mapId); this.difficulty = difficulty;
        player = new Actor(); player.player = true; player.team = 0; player.name = "Вы";
        System.arraycopy(skins, 0, player.skin, 0, Weapons.COUNT);
        all.add(player);
        String[] n0 = {"Макс", "Ворон", "Шторм", "Лис"}, n1 = {"Каин", "Рэй", "Зевс", "Вольт", "Тень"};
        for (int i = 0; i < 4; i++) all.add(makeBot(0, n0[i]));
        for (int i = 0; i < 5; i++) all.add(makeBot(1, n1[i]));
        startRound(true);
    }

    private Actor makeBot(int team, String name) {
        Actor b = new Actor(); b.team = team; b.name = name;
        float base = difficulty == 0 ? 0.25f : difficulty == 1 ? 0.5f : 0.8f;
        b.skill = Math.max(0.1f, Math.min(0.95f, base + (rnd.nextFloat() - 0.5f) * 0.2f));
        for (int w = 0; w < Weapons.COUNT; w++) b.skin[w] = rnd.nextInt(Weapons.SKIN.length);
        return b;
    }

    // ------------------------------------------------------------------ раунды
    void startRound(boolean first) {
        int i0 = 0, i1 = 0;
        for (Actor a : all) {
            boolean wasAlive = a.alive;
            a.alive = true; a.hp = 100; a.vy = 0; a.vx = a.vz = 0; a.ground = true; a.deadT = 0; a.target = null; a.hasLast = false; a.path = null;
            a.reloading = false; a.reloadT = 0; a.scoped = false; a.cd = 0;
            if (first) { a.money = 800; a.resetLoadout(); a.kills = 0; a.deaths = 0; }
            else if (!wasAlive) a.resetLoadout();
            // позиция
            float[] sp = a.team == 0 ? map.spawn0[(a.player ? 0 : (i0 > 0 ? i0 : 1)) % 5] : map.spawn1[i1 % 5];
            if (a.team == 0) { if (!a.player) i0++; else if (i0 == 0) i0 = 1; } else i1++;
            a.x = sp[0]; a.z = sp[1]; a.y = 0;
            a.yaw = a.team == 0 ? (float) Math.PI / 2 : -(float) Math.PI / 2; a.pitch = 0;
            for (int w = 0; w < Weapons.COUNT; w++) { if (a.wep[0] != w && a.wep[1] != w) continue; a.mag[w] = Math.max(a.mag[w], Math.min(Weapons.MAG[w], 1)); }
            a.cur = a.wep[0] >= 0 ? 0 : 1;
        }
        phase = PH_BUY; phaseT = BUY_TIME; tracers.clear(); parts.clear(); killer = null;
        for (Actor a : all) if (!a.player) botBuy(a);
        events.add(new int[]{EV_ROUND, 0, 0});
    }

    private void botBuy(Actor b) {
        int m = b.money;
        if (b.wep[0] < 0) {
            int[] pool;
            if (m >= 4750 && rnd.nextInt(4) == 0) pool = new int[]{Weapons.LONGSHOT};
            else if (m >= 2700) pool = new int[]{Weapons.AR7, Weapons.RIFT, Weapons.AR7};
            else if (m >= 1800) pool = new int[]{Weapons.BREAKER, Weapons.VECTOR};
            else if (m >= 1200) pool = new int[]{Weapons.VECTOR};
            else pool = new int[0];
            if (pool.length > 0) { int w = pool[rnd.nextInt(pool.length)]; b.giveWeapon(w); b.money -= Weapons.PRICE[w]; }
        }
        if (b.wep[0] < 0 && b.money >= 700 && b.wep[1] == Weapons.P9) { b.giveWeapon(Weapons.HAWK); b.money -= 700; }
        if (b.armor <= 0 && b.money >= 650) { b.armor = 100; b.money -= 650; }
        b.cur = b.wep[0] >= 0 ? 0 : 1; b.switchT = 0;
    }

    boolean buy(Actor a, int w) {
        if (phase != PH_BUY || !a.alive) return false;
        int p = Weapons.PRICE[w];
        if (a.wep[Weapons.SLOT[w]] == w || a.money < p) return false;
        a.money -= p; a.giveWeapon(w); return true;
    }
    boolean buyArmor(Actor a) {
        if (phase != PH_BUY || !a.alive || a.armor >= 100 || a.money < 650) return false;
        a.money -= 650; a.armor = 100; return true;
    }

    int alive(int team) { int c = 0; for (Actor a : all) if (a.team == team && a.alive) c++; return c; }

    // ------------------------------------------------------------------ обновление
    void update(float dt, Input in) {
        if (dt > 0.05f) dt = 0.05f;
        phaseT -= dt;
        hitMark = Math.max(0, hitMark - dt * 3); hurtFlash = Math.max(0, hurtFlash - dt * 2.2f); shake = Math.max(0, shake - dt * 6);
        vmKick = Math.max(0, vmKick - dt * 9);
        for (int i = tracers.size() - 1; i >= 0; i--) { Tracer t = tracers.get(i); t.life -= dt; if (t.life <= 0) tracers.remove(i); }
        for (int i = parts.size() - 1; i >= 0; i--) {
            Particle p = parts.get(i); p.life -= dt; if (p.life <= 0) { parts.remove(i); continue; }
            p.vy -= 12 * dt; p.x += p.vx * dt; p.y += p.vy * dt; p.z += p.vz * dt; if (p.y < 0.02f) { p.y = 0.02f; p.vy = 0; p.vx *= 0.5f; p.vz *= 0.5f; }
        }
        for (int i = feed.size() - 1; i >= 0; i--) { Feed f = feed.get(i); f.life -= dt; if (f.life <= 0) feed.remove(i); }

        boolean frozen = phase == PH_BUY;
        if (phase == PH_BUY && phaseT <= 0) { phase = PH_LIVE; phaseT = LIVE_TIME; events.add(new int[]{EV_ROUND, 1, 0}); }
        if (phase == PH_LIVE) {
            int a0 = alive(0), a1 = alive(1);
            if (a0 == 0 || a1 == 0 || phaseT <= 0) {
                int win;
                if (a1 == 0 && a0 > 0) win = 0; else if (a0 == 0 && a1 > 0) win = 1;
                else if (a0 == 0 && a1 == 0) win = 1;
                else win = a0 > a1 ? 0 : 1;
                endRound(win);
            }
        } else if (phase == PH_END && phaseT <= 0) {
            if (score[0] >= WIN_SCORE || score[1] >= WIN_SCORE) {
                phase = PH_OVER; matchWon = score[0] > score[1];
                int k = player.kills;
                matchRewardCoins = (matchWon ? 400 : 150) + k * 15;
            } else { round++; startRound(false); }
        }

        // игрок
        updatePlayer(dt, in, frozen);
        for (Actor a : all) {
            if (a.player) continue;
            if (!a.alive) { a.deadT += dt; continue; }
            updateBot(a, dt, frozen);
        }
        if (!player.alive) player.deadT += dt;
        separate();
    }

    private void endRound(int win) {
        phase = PH_END; phaseT = END_TIME; lastWinner = win; score[win]++;
        for (Actor a : all) a.money = Math.min(16000, a.money + (a.team == win ? 2600 : 1800));
        events.add(new int[]{win == 0 ? EV_WIN : EV_LOSE, 0, 0});
        addFeed(win == 0 ? "Раунд выигран: Альфа" : "Раунд проигран: Браво", win == 0 ? 0xffe08a : 0xff8080);
    }

    private void separate() {
        for (int i = 0; i < all.size(); i++) {
            Actor a = all.get(i); if (!a.alive) continue;
            for (int j = i + 1; j < all.size(); j++) {
                Actor b = all.get(j); if (!b.alive) continue;
                float dx = b.x - a.x, dz = b.z - a.z, d2 = dx * dx + dz * dz;
                if (d2 < 0.5f * 0.5f && d2 > 1e-6f && Math.abs(a.y - b.y) < 1.5f) {
                    float d = (float) Math.sqrt(d2), push = (0.5f - d) * 0.5f;
                    float ax = dx / d * push, az = dz / d * push;
                    if (!blocked(b.x + ax, b.z + az, b.y)) { b.x += ax; b.z += az; }
                    if (!blocked(a.x - ax, a.z - az, a.y)) { a.x -= ax; a.z -= az; }
                }
            }
        }
    }

    // ------------------------------------------------------------------ движение
    boolean blocked(float x, float z, float y) {
        float r = 0.3f, lim = y + 0.55f;
        return map.hAt(x - r, z - r) > lim || map.hAt(x + r, z - r) > lim || map.hAt(x - r, z + r) > lim || map.hAt(x + r, z + r) > lim;
    }
    float groundAt(float x, float z, float y) {
        float r = 0.3f, lim = y + 0.55f, g = 0;
        float[] hs = {map.hAt(x - r, z - r), map.hAt(x + r, z - r), map.hAt(x - r, z + r), map.hAt(x + r, z + r)};
        for (float h : hs) if (h <= lim && h > g) g = h;
        return g;
    }
    void moveActor(Actor a, float dx, float dz, float dt, boolean jump) {
        float ox = a.x, oz = a.z;
        float nx = a.x + dx, nz = a.z + dz;
        if (!blocked(nx, a.z, a.y)) a.x = nx;
        if (!blocked(a.x, nz, a.y)) a.z = nz;
        float g = groundAt(a.x, a.z, a.y);
        if (jump && a.ground) { a.vy = 6.0f; a.ground = false; }
        a.vy -= 14f * dt; a.y += a.vy * dt;
        if (a.y <= g) { if (!a.ground && a.vy < -3) shake = Math.max(shake, a.player ? 0.25f : 0); a.y = g; a.vy = 0; a.ground = true; }
        else if (a.y > g + 0.02f) a.ground = false;
        a.spd = dt > 0 ? (float) Math.sqrt((a.x - ox) * (a.x - ox) + (a.z - oz) * (a.z - oz)) / dt : 0;
    }

    private void updatePlayer(float dt, Input in, boolean frozen) {
        Actor p = player;
        if (!p.alive) { in.fire = false; return; }
        p.yaw += in.lookX; p.pitch = Math.max(-1.45f, Math.min(1.45f, p.pitch - in.lookY));
        in.lookX = in.lookY = 0;
        float wsp = Weapons.SPEED[p.curW()] * 5.2f * (p.scoped ? 0.6f : 1f);
        float fx = (float) Math.sin(p.yaw), fz = -(float) Math.cos(p.yaw), rx = (float) Math.cos(p.yaw), rz = (float) Math.sin(p.yaw);
        float wx = fx * in.mz + rx * in.mx, wz = fz * in.mz + rz * in.mx;
        float l = (float) Math.sqrt(wx * wx + wz * wz); if (l > 1) { wx /= l; wz /= l; }
        if (frozen) { wx = wz = 0; }
        p.vx += (wx * wsp - p.vx) * Math.min(1, dt * 12); p.vz += (wz * wsp - p.vz) * Math.min(1, dt * 12);
        float spd = (float) Math.sqrt(p.vx * p.vx + p.vz * p.vz);
        moveActor(p, p.vx * dt, p.vz * dt, dt, in.jump && !frozen);
        if (spd > 0.5f && p.ground) { p.walk += dt * spd * 1.5f; vmBob += dt * spd * 1.6f; }
        // оружие
        if (in.switchTo >= 0 && in.switchTo != p.cur && (in.switchTo == 2 || p.wep[in.switchTo] >= 0)) { p.cur = in.switchTo; p.reloading = false; p.switchT = 0.45f; p.scoped = false; events.add(new int[]{EV_SWITCH, 0, 0}); }
        in.switchTo = -1;
        if (in.scopeToggle) { if (Weapons.ZOOM[p.curW()] > 1 && !p.reloading) p.scoped = !p.scoped; in.scopeToggle = false; }
        if (Weapons.ZOOM[p.curW()] <= 1) p.scoped = false;
        scopeT += ((p.scoped ? 1 : 0) - scopeT) * Math.min(1, dt * 12);
        weaponTick(p, dt);
        if (in.reload) { startReload(p); in.reload = false; }
        if (in.fire && !frozen) tryFire(p, true);
        else if (!in.fire) p.burstT = 0;
    }

    private void weaponTick(Actor a, float dt) {
        a.cd = Math.max(0, a.cd - dt); a.switchT = Math.max(0, a.switchT - dt);
        if (a.reloading) {
            a.reloadT -= dt;
            if (a.reloadT <= 0) {
                int w = a.curW(); int need = Weapons.MAG[w] - a.mag[w]; int take = Math.min(need, a.res[w]);
                a.mag[w] += take; a.res[w] -= take; a.reloading = false;
            }
        }
    }
    void startReload(Actor a) {
        int w = a.curW(); if (Weapons.MAG[w] == 0 || a.reloading || a.mag[w] >= Weapons.MAG[w] || a.res[w] <= 0) return;
        a.reloading = true; a.reloadT = Weapons.RELOAD[w]; a.scoped = false;
        if (a.player) events.add(new int[]{EV_RELOAD, w, 0});
    }

    /** выстрел из текущего оружия; aimErr — доп. разброс в радианах (боты) */
    private boolean tryFire(Actor a, boolean semiRepeat) {
        int w = a.curW();
        if (a.cd > 0 || a.switchT > 0 || a.reloading || !a.alive) return false;
        if (w == Weapons.KNIFE) { a.cd = Weapons.RATE[w]; knifeSwing(a); return true; }
        if (a.mag[w] <= 0) { if (a.res[w] > 0) startReload(a); else if (a.player) events.add(new int[]{EV_EMPTY, 0, 0}); a.cd = 0.25f; return false; }
        if (!Weapons.AUTO[w] && a.burstT > 0 && a.player) return false;
        a.cd = Weapons.RATE[w]; a.mag[w]--; if (!Weapons.AUTO[w]) a.burstT = 1;
        shoot(a, w, 0f);
        return true;
    }
    boolean botFire(Actor a, float aimErr) {
        int w = a.curW();
        if (a.cd > 0 || a.switchT > 0 || a.reloading || !a.alive) return false;
        if (w == Weapons.KNIFE) { a.cd = Weapons.RATE[w]; knifeSwing(a); return true; }
        if (a.mag[w] <= 0) { if (a.res[w] > 0) startReload(a); else if (a.wep[1] != w && a.cur != 1) { a.cur = 1; a.switchT = 0.4f; } a.cd = 0.3f; return false; }
        a.cd = Weapons.RATE[w] * (Weapons.AUTO[w] ? 1.15f : 1.0f); a.mag[w]--;
        shoot(a, w, aimErr);
        return true;
    }

    private void knifeSwing(Actor a) {
        if (a.player) { vmKick = 1f; events.add(new int[]{EV_SHOT, Weapons.KNIFE, 0}); }
        float fx = (float) Math.sin(a.yaw), fz = -(float) Math.cos(a.yaw);
        for (Actor e : all) {
            if (!e.alive || e.team == a.team) continue;
            float dx = e.x - a.x, dz = e.z - a.z, d = (float) Math.sqrt(dx * dx + dz * dz);
            if (d < Weapons.RANGE[Weapons.KNIFE] && d > 0.001f && (dx * fx + dz * fz) / d > 0.55f && Math.abs(e.y - a.y) < 1.2f) { damage(e, a, Weapons.DMG[Weapons.KNIFE], false, Weapons.KNIFE); break; }
        }
    }

    private void shoot(Actor a, int w, float aimErr) {
        int pellets = Weapons.PELLET[w];
        float spread = Weapons.SPREAD[w] * (float) Math.PI / 180f;
        float spd = (float) Math.sqrt(a.vx * a.vx + a.vz * a.vz);
        if (a.scoped) spread *= 0.15f; else if (w == Weapons.LONGSHOT) spread = 0.06f;
        if (!a.ground) spread *= 3f; else spread *= 1f + Math.min(1.5f, spd / 4f);
        if (a.player) {
            vmKick = 1f; shake = Math.max(shake, 0.12f * Weapons.RECOIL[w] * 0.3f);
            a.pitch += Weapons.RECOIL[w] * 0.0105f * (a.scoped ? 0.6f : 1f); a.yaw += (rnd.nextFloat() - 0.5f) * Weapons.RECOIL[w] * 0.006f;
        }
        float ox = a.x, oy = a.eyeY(), oz = a.z;
        for (int pi = 0; pi < pellets; pi++) {
            float yaw = a.yaw + (rnd.nextFloat() - 0.5f) * 2 * (spread + aimErr);
            float pit = a.pitch + (rnd.nextFloat() - 0.5f) * 2 * (spread + aimErr);
            float cp = (float) Math.cos(pit);
            float dx = (float) Math.sin(yaw) * cp, dy = (float) Math.sin(pit), dz = -(float) Math.cos(yaw) * cp;
            fireRay(a, w, ox, oy, oz, dx, dy, dz, pi == 0);
        }
        // события и «слух»
        events.add(new int[]{EV_SHOT, w, a.player ? 0 : 1});
        if (!a.player) {
            float dx = a.x - player.x, dz = a.z - player.z; float d = (float) Math.sqrt(dx * dx + dz * dz);
            events.set(events.size() - 1, new int[]{EV_SHOT, w, 1 + (int) Math.min(80, d)});
        }
        for (Actor b : all) {
            if (b.player || !b.alive || b.team == a.team || b.target != null) continue;
            float dx = b.x - a.x, dz = b.z - a.z;
            if (dx * dx + dz * dz < 40 * 40) { b.hasLast = true; b.lastSeenX = a.x; b.lastSeenZ = a.z; b.path = null; }
        }
    }

    private void fireRay(Actor a, int w, float ox, float oy, float oz, float dx, float dy, float dz, boolean first) {
        float range = Weapons.RANGE[w];
        float wd = map.ray(ox, oy, oz, dx, dy, dz, range);
        Actor hit = null; float ht = wd; boolean head = false;
        for (Actor e : all) {
            if (!e.alive || e.team == a.team) continue;
            // ближайшая точка оси цилиндра к лучу в плоскости XZ
            float rx = e.x - ox, rz = e.z - oz; float h2 = dx * dx + dz * dz; if (h2 < 1e-6f) continue;
            float t = (rx * dx + rz * dz) / h2; if (t <= 0 || t > ht) continue;
            float cx = ox + dx * t - e.x, cz = oz + dz * t - e.z; float dist2 = cx * cx + cz * cz;
            float rad = 0.34f;
            if (dist2 > rad * rad) continue;
            float y = oy + dy * t - e.y; if (y < 0 || y > 1.85f) continue;
            // t посчитан в единицах «длины XZ-проекции»; сравниваем с дальностью
            float real = t * (float) Math.sqrt(h2 == 0 ? 1 : 1) ;
            float tt = t / (float) Math.sqrt(h2) * 1f; // h2<=1: t — это параметр вдоль единичного луча / h2
            if (t < ht) { ht = t; hit = e; head = y > 1.45f; }
        }
        float ex = ox + dx * ht, ey = oy + dy * ht, ez = oz + dz * ht;
        if (first || Weapons.PELLET[w] == 1) {
            Tracer tr = new Tracer(); float[] mz = Weapons.MUZZLE[w];
            float fx = (float) Math.sin(a.yaw), fz = -(float) Math.cos(a.yaw), rx = (float) Math.cos(a.yaw), rz = (float) Math.sin(a.yaw);
            tr.x0 = ox + fx * 0.6f + rx * 0.18f; tr.y0 = oy - 0.12f; tr.z0 = oz + fz * 0.6f + rz * 0.18f;
            tr.x1 = ex; tr.y1 = ey; tr.z1 = ez; tr.life = 0.06f; tr.color = 0xffe9a0;
            if (!a.player || true) tracers.add(tr);
        }
        if (hit != null) {
            float dmg = Weapons.DMG[w];
            float fall = 1f - 0.4f * Math.min(1f, ht / Math.max(1f, range));
            if (Weapons.PELLET[w] > 1) fall = 1f - 0.85f * Math.min(1f, ht / range);
            dmg *= fall; if (head) dmg *= (w == Weapons.LONGSHOT ? 4f : 2.4f);
            damage(hit, a, dmg, head, w);
            for (int i = 0; i < 4; i++) spawnPart(ex, ey, ez, 0xb01818, 0.05f);
        } else {
            for (int i = 0; i < 3; i++) spawnPart(ex, ey, ez, 0xd8c8a0, 0.04f);
        }
    }

    private void spawnPart(float x, float y, float z, int color, float size) {
        if (parts.size() > 200) return;
        Particle p = new Particle(); p.x = x; p.y = y; p.z = z; p.vx = (rnd.nextFloat() - 0.5f) * 3; p.vy = rnd.nextFloat() * 3; p.vz = (rnd.nextFloat() - 0.5f) * 3;
        p.life = 0.5f + rnd.nextFloat() * 0.3f; p.color = color; p.size = size; parts.add(p);
    }

    void damage(Actor v, Actor a, float dmg, boolean head, int w) {
        if (!v.alive) return;
        float real = dmg;
        if (v.armor > 0) { float ab = Math.min(v.armor, dmg * 0.5f); v.armor -= ab; real = dmg - ab * 1f; real = Math.max(real, dmg * 0.5f); }
        v.hp -= real; v.flash = 0.15f;
        if (a.player) { hitMark = 1; events.add(new int[]{EV_HIT, head ? 1 : 0, 0}); }
        if (v.player) { hurtFlash = 1; shake = Math.max(shake, 0.3f); events.add(new int[]{EV_HURT, 0, 0}); }
        if (!v.player && v.target == null) { v.target = a; v.react = 0.2f; }
        if (v.hp <= 0) {
            v.hp = 0; v.alive = false; v.deaths++; v.deadT = 0; v.scoped = false; a.kills++;
            int rew = w == Weapons.KNIFE ? 1500 : w == Weapons.BREAKER ? 900 : w == Weapons.VECTOR ? 600 : w == Weapons.LONGSHOT ? 100 : 300;
            a.money = Math.min(16000, a.money + rew);
            addFeed(a.name + "  [" + Weapons.NAME[w] + (head ? ", в голову" : "") + "]  " + v.name, a.team == 0 ? 0x9fd6ff : 0xffa0a0);
            if (a.player) events.add(new int[]{EV_KILL, 0, 0});
            if (v.player) killer = a;
        }
    }

    void addFeed(String t, int c) { Feed f = new Feed(); f.text = t; f.color = c; f.life = 5f; feed.add(f); if (feed.size() > 5) feed.remove(0); }

    // ------------------------------------------------------------------ ИИ ботов
    private void updateBot(Actor b, float dt, boolean frozen) {
        weaponTick(b, dt); b.flash = Math.max(0, b.flash - dt);
        if (frozen) return;
        b.think -= dt; b.react -= dt; b.strafeT -= dt; b.repathT -= dt; b.seenT += dt;
        float eyeX = b.x, eyeY = b.eyeY(), eyeZ = b.z;
        if (b.think <= 0) {
            b.think = 0.12f + rnd.nextFloat() * 0.1f;
            Actor best = null; float bd = 1e9f;
            for (Actor e : all) {
                if (!e.alive || e.team == b.team) continue;
                float dx = e.x - b.x, dz = e.z - b.z, d = (float) Math.sqrt(dx * dx + dz * dz);
                if (d > 75) continue;
                if (d > 5) {
                    float fx = (float) Math.sin(b.yaw), fz = -(float) Math.cos(b.yaw);
                    if ((dx * fx + dz * fz) / d < 0.35f) continue;
                }
                if (!map.los(eyeX, eyeY, eyeZ, e.x, e.y + 1.35f, e.z)) continue;
                if (d < bd) { bd = d; best = e; }
            }
            if (best != null) {
                if (b.target != best) { b.react = (0.55f - 0.4f * b.skill) * (0.7f + rnd.nextFloat() * 0.6f); }
                b.target = best; b.seenT = 0; b.sees = true; b.hasLast = true; b.lastSeenX = best.x; b.lastSeenZ = best.z;
            } else {
                b.sees = false;
                if (b.target != null && (b.seenT > 2.5f || !b.target.alive)) b.target = null;
            }
            // оружие по ситуации
            if (b.cur != 0 && b.wep[0] >= 0 && !b.reloading) { b.cur = 0; b.switchT = 0.4f; }
            if (!b.sees && !b.reloading && b.mag[b.curW()] < Weapons.MAG[b.curW()] * 0.4f && b.res[b.curW()] > 0 && b.seenT > 1.5f) startReload(b);
        }
        if (b.sees && b.target != null && b.target.alive) {
            Actor t = b.target;
            float dx = t.x - b.x, dz = t.z - b.z, d = (float) Math.sqrt(dx * dx + dz * dz);
            float aimY = t.y + (rnd.nextFloat() < 0.15f + 0.3f * b.skill ? 1.62f : 1.2f);
            float wantYaw = (float) Math.atan2(dx, -dz), wantPit = (float) Math.atan2(aimY - b.eyeY(), Math.max(0.5f, d));
            float turn = (3.5f + 5f * b.skill) * dt;
            b.yaw += clampAngle(wantYaw - b.yaw, turn); b.pitch += Math.max(-turn, Math.min(turn, wantPit - b.pitch));
            // движение: стрейф и сближение
            if (b.strafeT <= 0) { b.strafeT = 0.4f + rnd.nextFloat() * 0.9f; b.strafeDir = rnd.nextBoolean() ? 1 : -1; if (rnd.nextFloat() < 0.15f) b.strafeDir = 0; }
            float fx = (float) Math.sin(b.yaw), fz = -(float) Math.cos(b.yaw), rx = -fz, rz = fx;
            float adv = 0; int w = b.curW();
            if (d > Weapons.RANGE[w] * 0.5f && w != Weapons.LONGSHOT) adv = 0.7f; else if (d < 7 && w == Weapons.LONGSHOT) adv = -0.6f; else if (d < 4 && w != Weapons.BREAKER) adv = -0.3f;
            float sp = Weapons.SPEED[w] * 5.2f * 0.55f;
            moveActor(b, (fx * adv + rx * b.strafeDir * 0.7f) * sp * dt, (fz * adv + rz * b.strafeDir * 0.7f) * sp * dt, dt, false);
            b.walk += dt * sp * 1.5f;
            // огонь
            if (b.react <= 0 && Math.abs(angDiff(wantYaw, b.yaw)) < 0.25f) {
                float err = (1f - b.skill) * 0.045f + 0.004f + (b.strafeDir != 0 ? 0.01f * (1 - b.skill) : 0);
                if (w == Weapons.LONGSHOT) err *= 0.4f;
                if (b.burstT > 0) { b.burstT -= dt; }
                else {
                    if (botFire(b, err)) { if (!Weapons.AUTO[w]) b.burstT = Weapons.RATE[w] * (1f + rnd.nextFloat()); else if (rnd.nextFloat() < 0.08f) b.burstT = 0.2f + rnd.nextFloat() * 0.4f * (1 - b.skill); }
                }
            }
            return;
        }
        // маршрут
        if (b.path == null || b.pi >= b.path.length || b.repathT <= 0) {
            b.repathT = 3f + rnd.nextFloat() * 2f; chooseGoal(b);
            b.path = map.path((int) b.x, (int) b.z, (int) b.goalX, (int) b.goalZ); b.pi = 0;
            if (b.path != null && b.path.length > 1) b.pi = 1;
        }
        if (b.path != null && b.pi < b.path.length) {
            int c = b.path[b.pi]; float tx = c % map.W + 0.5f, tz = c / map.W + 0.5f;
            // сглаживание: пропуск узлов, если прямая видимость
            for (int k = Math.min(b.path.length - 1, b.pi + 4); k > b.pi; k--) {
                int c2 = b.path[k]; float x2 = c2 % map.W + 0.5f, z2 = c2 / map.W + 0.5f;
                if (map.los(b.x, 0.35f, b.z, x2, 0.35f, z2) && map.los(b.x + 0.3f, 0.35f, b.z, x2 + 0.3f, 0.35f, z2) && map.los(b.x - 0.3f, 0.35f, b.z, x2 - 0.3f, 0.35f, z2)) { b.pi = k; tx = x2; tz = z2; break; }
            }
            float dx = tx - b.x, dz = tz - b.z, d = (float) Math.sqrt(dx * dx + dz * dz);
            if (d < 0.45f) b.pi++;
            else {
                float wantYaw = (float) Math.atan2(dx, -dz);
                b.yaw += clampAngle(wantYaw - b.yaw, 6f * dt); b.pitch *= 0.9f;
                float sp = Weapons.SPEED[b.curW()] * 5.2f * 0.85f;
                moveActor(b, dx / d * sp * dt, dz / d * sp * dt, dt, false);
                b.walk += dt * sp * 1.5f;
            }
        }
        // застревание
        b.stuckT += dt;
        if (b.stuckT > 0.8f) {
            float mx = b.x - b.lastX, mz = b.z - b.lastZ;
            if (mx * mx + mz * mz < 0.04f) { b.repathT = 0; b.hasLast = false; b.goalX = -1; }
            b.lastX = b.x; b.lastZ = b.z; b.stuckT = 0;
        }
    }

    private void chooseGoal(Actor b) {
        if (b.hasLast && rnd.nextFloat() < 0.85f) {
            b.goalX = b.lastSeenX + (rnd.nextFloat() - 0.5f) * 4; b.goalZ = b.lastSeenZ + (rnd.nextFloat() - 0.5f) * 4;
            if (Math.abs(b.goalX - b.x) < 2 && Math.abs(b.goalZ - b.z) < 2) b.hasLast = false;
        } else {
            Actor e = null; int n = 0;
            for (Actor o : all) if (o.alive && o.team != b.team && rnd.nextInt(++n) == 0) e = o;
            if (e != null && rnd.nextFloat() < 0.55f) { b.goalX = e.x + (rnd.nextFloat() - 0.5f) * 8; b.goalZ = e.z + (rnd.nextFloat() - 0.5f) * 8; }
            else { b.goalX = 3 + rnd.nextFloat() * (map.W - 6); b.goalZ = 3 + rnd.nextFloat() * (map.H - 6); }
        }
        // ближайшая проходимая клетка
        int gx = (int) b.goalX, gz = (int) b.goalZ;
        for (int r = 0; r < 8 && !map.walkable(gx, gz); r++) { gx = (int) b.goalX + rnd.nextInt(2 * r + 3) - r - 1; gz = (int) b.goalZ + rnd.nextInt(2 * r + 3) - r - 1; }
        if (!map.walkable(gx, gz)) { gx = (int) map.spawn0[0][0]; gz = (int) map.spawn0[0][1]; }
        b.goalX = gx + 0.5f; b.goalZ = gz + 0.5f;
    }

    static float angDiff(float a, float b) { float d = a - b; while (d > Math.PI) d -= 2 * Math.PI; while (d < -Math.PI) d += 2 * Math.PI; return d; }
    static float clampAngle(float d, float lim) { while (d > Math.PI) d -= 2 * Math.PI; while (d < -Math.PI) d += 2 * Math.PI; return Math.max(-lim, Math.min(lim, d)); }

    /** актёр, от лица которого смотрит камера */
    Actor viewActor() {
        if (player.alive) return player;
        for (Actor a : all) if (a.team == 0 && a.alive) return a;
        return killer != null ? killer : player;
    }
}
