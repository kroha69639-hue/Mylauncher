package com.dulik;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * KillAura с двумя режимами. Настройки открываются правой кнопкой мыши по модулю в меню.
 * Legit: человеческая ротация (плавная, с шумом), дальность до 3.0, проверка луча, кулдаун.
 * HVH: мгновенный снап, большая дальность, мульти-цель, быстрые удары, криты.
 * Ротация тихая: камера не двигается, поворот уходит только на сервер (миксин в sendPosition).
 */
final class KillAura extends Module {
    /** Текущая цель (для TargetHUD и других модулей). */
    static Entity current;

    final Setting mode = Setting.mode("Mode", 0, "Legit", "HVH");

    // общие
    final Setting players = Setting.bool("Players", true);
    final Setting mobs = Setting.bool("Mobs", true);
    final Setting walls = Setting.bool("Through walls", false);
    final Setting noSwing = Setting.bool("No swing", false);
    final List<Setting> common = List.of(players, mobs, walls, noSwing);

    // Legit
    final Setting lRange = Setting.num("Range", 2.5, 3.0, 2.9, 0.1);
    final Setting lRot = Setting.mode("Visibility", 0, "Silent", "Visible");
    final Setting lRotation = Setting.mode("Rotation", Rotations.SPRING, Rotations.NAMES);
    final Setting lSpeed = Setting.num("Turn speed", 10, 180, 70, 1);
    final Setting lPrio = Setting.mode("Priority", 0, "Distance", "Health", "Angle");
    final Setting lFov = Setting.num("FOV", 30, 360, 140, 5);
    final Setting lPredict = Setting.bool("Predict", true);
    final Setting lRand = Setting.num("Randomness", 0, 100, 50, 5);
    final Setting lTiming = Setting.mode("Timing", 0, "Cooldown", "CPS");
    final Setting lCps = Setting.num("CPS", 4, 20, 10, 1);
    final Setting lMaxCps = Setting.num("Max CPS", 1, 20, 6, 1);
    final Setting lExtra = Setting.num("Extra delay", 0, 10, 2, 1);
    final Setting lSwitch = Setting.num("Switch delay", 0, 20, 4, 1);
    final Setting lHbox = Setting.num("Hitbox +", 0, 0.5, 0, 0.05);
    final Setting lCritOnly = Setting.bool("Only crits", false);
    final Setting lSprint = Setting.bool("Sprint reset", false);
    final Setting lAim = Setting.mode("Aim point", 0, "Dynamic", "Chest", "Head");
    final Setting lChance = Setting.num("Hit chance", 60, 100, 94, 1);
    final Setting lOver = Setting.bool("Overshoot", true);
    final Setting lAccel = Setting.num("Accel limit", 0, 60, 28, 2);
    final Setting lDrift = Setting.bool("Micro drift", true);
    final List<Setting> legit = List.of(lRange, lRot, lSpeed, lAccel, lDrift, lAim, lPrio, lFov, lPredict, lRand, lOver, lTiming, lCps, lMaxCps, lChance, lExtra, lSwitch, lHbox, lCritOnly, lSprint);

    // HVH
    final Setting hRange = Setting.num("Range", 3.0, 6.0, 3.1, 0.1);
    final Setting hRotation = Setting.mode("Rotation", Rotations.SNAP, Rotations.NAMES);
    final Setting hSilent = Setting.bool("Silent", true);
    final Setting hSpeed = Setting.num("Turn speed", 30, 180, 120, 5);
    final Setting hAim = Setting.mode("Aim point", 0, "Closest", "Center", "Head");
    final Setting hPrio = Setting.mode("Priority", 0, "Distance", "Health", "Angle");
    final Setting hFov = Setting.num("FOV", 30, 360, 360, 10);
    final Setting hMulti = Setting.bool("Multi target", false);
    final Setting hTiming = Setting.mode("Timing", 1, "Cooldown", "CPS");
    final Setting hCps = Setting.num("CPS", 1, 20, 14, 1);
    final Setting hCrit = Setting.mode("Crits", 0, "Off", "Falling", "Auto jump");
    final Setting hRay = Setting.bool("Ray check", false);
    final Setting hPredict = Setting.bool("Predict", true);
    final Setting hHbox = Setting.num("Hitbox +", 0, 0.5, 0.1, 0.05);
    final Setting hSprint = Setting.bool("Sprint reset", true);
    final Setting hAccel = Setting.num("Accel limit", 0, 90, 0, 2);
    final Setting hDrift = Setting.bool("Micro drift", false);
    final Setting hStrafe = Setting.mode("Orbit", 1, "Off", "Orbit", "Orbit + jump");
    final Setting hStrafeSpd = Setting.num("Orbit speed", 0.1, 1.0, 0.45, 0.05);
    final Setting hStrafeR = Setting.num("Orbit radius", 1.5, 5.0, 3.0, 0.1);
    final List<Setting> hvh = List.of(hRange, hSilent, hSpeed, hAccel, hDrift, hAim, hStrafe, hStrafeSpd, hStrafeR, hPrio, hFov, hMulti, hTiming, hCps, hCrit, hRay, hPredict, hHbox, hSprint);

    /** Свои настройки каждой ротации: отдельно для Legit и для HVH. */
    final List<List<Setting>> legitRotP = new java.util.ArrayList<>(), hvhRotP = new java.util.ArrayList<>();
    { for (int i = 0; i < Rotations.NAMES.length; i++) { legitRotP.add(Rotations.create(i)); hvhRotP.add(Rotations.create(i)); } }
    Setting rotSel(int mode) { return mode == 0 ? lRotation : hRotation; }
    List<Setting> rotParams(int mode) { return (mode == 0 ? legitRotP : hvhRotP).get(rotSel(mode).i()); }
    List<Setting> general(int mode) { List<Setting> l = new java.util.ArrayList<>(mode == 0 ? legit : hvh); l.addAll(common); return l; }

    private Entity target, lastHvh;
    private float sY, sP; private boolean init;
    private int cd, reaction, ticks, multiIdx; private double thr = 0.95, ph1, ph2, ph3;
    private final Rotations.State rs = new Rotations.State(); private int strafeDir = 1; private int away, awayDir = 1; private double cpsAcc; private int lastHit = -100, gap;

    KillAura() { super("KillAura", "Combat", "Auto attack. Right click: Legit / HVH settings"); }

    @Override protected void onEnable(Minecraft mc) { init = false; target = null; rs.reset(); RotStats.reset(); }
    @Override protected void onDisable(Minecraft mc) { SilentRot.active = false; target = null; current = null; init = false; }

    private boolean hvh() { return mode.i() == 1; }

    // ------------------------------------------------------------------ начало тика: цель и поворот
    @Override public void pre(Minecraft mc) {
        LocalPlayer p = mc.player; ticks++; if (cd > 0) cd--;
        if (mc.screen != null || p.isSpectator() || !p.isAlive()) { SilentRot.active = false; init = false; return; }
        if (hvh()) preHvh(mc, p); else preLegit(mc, p);
        current = target;
    }

    private void apply(LocalPlayer p, boolean silent) {
        if (silent && SilentRot.active) { SilentRot.yaw = sY; SilentRot.pitch = sP; }
        else if (!silent) { p.setYRot(sY); p.setXRot(sP); SilentRot.active = false; }
    }

    // ================================================================== LEGIT
    private void preLegit(Minecraft mc, LocalPlayer p) {
        boolean silent = lRot.i() == 0;
        if (!init || !silent) { sY = p.getYRot(); sP = p.getXRot(); init = true; }
        double scan = Math.min(lRange.d(), 3.0) + 1.0;
        if (target == null || !valid(p, target, scan)) {
            Entity n = pick(mc, p, scan, lFov.d(), lPrio.i());
            if (n != target) {
                target = n;
                if (n != null) { reaction = 2 + Util.RND.nextInt(5) + (int) lSwitch.d(); ph1 = Util.RND.nextDouble() * 6.28; ph2 = Util.RND.nextDouble() * 6.28; ph3 = Util.RND.nextDouble() * 6.28; rs.reset(); }
            }
        }
        if (target != null && reaction > 0) reaction--;
        else if (target != null) aimLegit(mc, p, silent);
        else if (silent) easeBack(mc, p);
        if (lRotation.i() == Rotations.FOV && silent) clampFov(p, (float) legitRotP.get(Rotations.FOV).get(0).d());
        apply(p, silent);
    }

    /** Общий конец любого шага ротации: лимит ускорения, подгонка под шаг мыши, микро-дрейф, применение. */
    private void applyStep(Minecraft mc, float ky, float kp, double accel, boolean drift) {
        if (accel > 0 && !rs.noAccel) { float a = (float) accel; ky = Mth.clamp(ky, rs.lastKy - a, rs.lastKy + a); kp = Mth.clamp(kp, rs.lastKp - a * 0.7f, rs.lastKp + a * 0.7f); }
        ky = Util.snapGcd(mc, ky); kp = Util.snapGcd(mc, kp);
        if (drift && ky == 0 && kp == 0 && Util.RND.nextInt(8) == 0) {   // живая рука не стоит абсолютно неподвижно
            float g = (float) Util.gcd(mc), sg = Util.RND.nextBoolean() ? g : -g;
            if (Util.RND.nextInt(3) != 0) ky = sg; else kp = sg;
        }
        rs.lastKy = ky; rs.lastKp = kp;
        sY += ky; sP = Mth.clamp(sP + kp, -90f, 90f);
    }

    /** Данные для Obhod: насколько серверный поворот отстоит от камеры и пора ли готовиться к удару. */
    private void feed(LocalPlayer p, boolean hvhMode) {
        rs.cdy = Mth.wrapDegrees(p.getYRot() - sY); rs.cdp = p.getXRot() - sP;
        int pre = (int) (hvhMode ? hvhRotP : legitRotP).get(Rotations.OBHOD).get(2).d();
        if (hvhMode) rs.ready = hTiming.i() == 1 ? cpsAcc + pre * hCps.d() / 20.0 >= 1 : p.getAttackStrengthScale(pre) >= 0.94;
        else rs.ready = reaction <= 0 && cd <= pre && ticks - lastHit + pre >= gap && (lTiming.i() == 1 ? cpsAcc + pre * lCps.d() / 20.0 >= 1 : p.getAttackStrengthScale(pre) >= thr);
    }
    private float[] feedStep(LocalPlayer p, int id, float dy, float dp) {
        feed(p, true);
        return Rotations.step(id, rs, dy, dp, (float) hSpeed.d(), ticks, hvhRotP.get(id));
    }

    private void aimLegit(Minecraft mc, LocalPlayer p, boolean silent) {
        int id = lRotation.i();
        if (id == Rotations.OWEPOR && rayHits(p, target, Math.min(lRange.d(), 3.0) + 0.2, sY, sP, legitRotP.get(Rotations.OWEPOR).get(1).d())) {
            rs.velY = 0; rs.velP = 0; applyStep(mc, 0, 0, lAccel.d(), lDrift.b()); SilentRot.active = silent; return;
        }
        AABB bb = target.getBoundingBox();
        double w = bb.getXsize(), h = bb.getYsize(), t = ticks, k = lRand.d() / 50.0;
        double fy = 0.62 + 0.14 * k * Math.sin(t * 0.07 + ph2);
        double ox = 0.16 * k * w * Math.sin(t * 0.11 + ph1), oz = 0.16 * k * w * Math.sin(t * 0.09 + ph3);
        Vec3 aim;
        if (lAim.i() == 0 || id == Rotations.OWEPOR) {
            // ближайшая к перекрестию точка хитбокса: если уже наведён, почти не крутится (как живая рука)
            Vec3 eye = p.getEyePosition();
            double yr = Math.toRadians(sY), pr = Math.toRadians(sP), cp = Math.cos(pr);
            Vec3 look = new Vec3(-Math.sin(yr) * cp, -Math.sin(pr), Math.cos(yr) * cp);
            Vec3 ray = eye.add(look.scale(eye.distanceTo(bb.getCenter())));
            AABB in = bb.deflate(w * 0.18, h * 0.12, w * 0.18);
            aim = Modules2.closest(in, ray).add(ox * 0.3, (fy - 0.62) * h * 0.3, oz * 0.3);
        } else if (lAim.i() == 2) aim = new Vec3(bb.getCenter().x + ox, bb.maxY - 0.18 + 0.05 * Math.sin(t * 0.09 + ph2), bb.getCenter().z + oz);
        else aim = new Vec3(bb.getCenter().x + ox, bb.minY + h * fy, bb.getCenter().z + oz);
        if (lPredict.b()) { Vec3 v = target.getDeltaMovement(); aim = aim.add(v.x * 1.5, 0, v.z * 1.5); }
        float[] to = Util.anglesTo(p, aim);
        if (away > 0) { to[0] += awayDir * (9f + Util.RND.nextFloat() * 6f); to[1] += (Util.RND.nextFloat() - 0.3f) * 5f; away--; }
        float dy = Mth.wrapDegrees(to[0] - sY), dp = to[1] - sP;
        float dist = (float) Math.hypot(dy, dp);
        if (dist < 0.001f && id != Rotations.OBHOD) return;
        feed(p, false);
        float[] r = Rotations.step(id, rs, dy, dp, (float) lSpeed.d(), ticks, legitRotP.get(id));
        if (r == null) return;
        float ky = r[0], kp = r[1], rk = (float) k;
        if (lOver.b() && dist < 3.5f && Math.abs(dy) < 2.5f && Util.RND.nextInt(40) == 0) { ky += Math.signum(dy) * (0.8f + Util.RND.nextFloat() * 1.6f); kp += (Util.RND.nextFloat() - 0.5f) * 1.2f; }
        ky += (Util.RND.nextFloat() - 0.5f) * 0.15f * rk; kp += (Util.RND.nextFloat() - 0.5f) * 0.10f * rk;
        applyStep(mc, ky, kp, lAccel.d(), lDrift.b());
        SilentRot.active = silent;
    }

    // ================================================================== HVH
    private void preHvh(Minecraft mc, LocalPlayer p) {
        boolean silent = hSilent.b();
        if (!init || !silent) { sY = p.getYRot(); sP = p.getXRot(); init = true; }
        double scan = hRange.d() + 0.2;
        List<Entity> cand = candidates(mc, p, scan, hFov.d(), hPrio.i());
        if (cand.isEmpty()) { target = null; if (silent) easeBack(mc, p); apply(p, silent); return; }
        if (hMulti.b()) target = cand.get(multiIdx % cand.size());
        else if (target == null || !cand.contains(target)) target = cand.get(0);

        if (target != lastHvh) { rs.reset(); lastHvh = target; }
        AABB bb = target.getBoundingBox(); Vec3 eye = p.getEyePosition();
        Vec3 aim = switch (hAim.i()) {
            case 1 -> bb.getCenter();
            case 2 -> new Vec3(bb.getCenter().x, bb.maxY - 0.2, bb.getCenter().z);
            default -> Modules2.closest(bb, eye);
        };
        if (hPredict.b()) { Vec3 v = target.getDeltaMovement(); aim = aim.add(v.x * 1.2, 0, v.z * 1.2); }
        float[] to = Util.anglesTo(p, aim);
        float dy = Mth.wrapDegrees(to[0] - sY), dp = to[1] - sP, dist = (float) Math.hypot(dy, dp);
        if (dist > 0.001f || hRotation.i() == Rotations.OBHOD) {
            int id = hRotation.i();
            float[] r = (id == Rotations.OWEPOR && rayHits(p, target, hRange.d() + 0.3, sY, sP, hHbox.d() + hvhRotP.get(Rotations.OWEPOR).get(1).d())) ? new float[]{0f, 0f}
                    : feedStep(p, id, dy, dp);
            if (r != null) applyStep(mc, r[0], r[1], hAccel.d(), hDrift.b());
        }
        SilentRot.active = silent;
        orbit(mc, p, bb);
        // авто-прыжок для критов: прыгаем, когда цель в радиусе
        if (hCrit.i() == 2 && p.onGround() && !p.isInWater() && Modules2.closest(bb, eye).distanceToSqr(eye) <= hRange.d() * hRange.d()) {
            Vec3 m = p.getDeltaMovement(); p.setDeltaMovement(m.x, 0.42, m.z);
        }
        if (hRotation.i() == Rotations.FOV && silent) clampFov(p, (float) hvhRotP.get(Rotations.FOV).get(0).d());
        apply(p, silent);
    }

    /** Серверный поворот не уходит от камеры игрока дальше лимита (конус «FOV»): yaw ±лимит, pitch ±70% лимита. */
    private void clampFov(LocalPlayer p, float lim) {
        float cy = p.getYRot(), cp = p.getXRot();
        sY = cy + Mth.clamp(Mth.wrapDegrees(sY - cy), -lim, lim);
        sP = Mth.clamp(Mth.clamp(sP, cp - lim * 0.7f, cp + lim * 0.7f), -90f, 90f);
    }

    /** Бег по кругу вокруг цели: касательное движение + поправка на радиус. */
    private void orbit(Minecraft mc, LocalPlayer p, AABB bb) {
        if (hStrafe.i() == 0 || p.isInWater() || p.isFallFlying()) return;
        Vec3 c = bb.getCenter(); double dx = c.x - p.getX(), dz = c.z - p.getZ(), d = Math.hypot(dx, dz);
        if (d > hRange.d() + 3 || d < 0.05) return;
        if (p.horizontalCollision) strafeDir = -strafeDir;
        double a = Math.atan2(dz, dx);
        double tx = Math.cos(a + strafeDir * Math.PI / 2), tz = Math.sin(a + strafeDir * Math.PI / 2);
        double rad = Mth.clamp((d - hStrafeR.d()) * 0.9, -1, 1);
        double vx = tx + Math.cos(a) * rad, vz = tz + Math.sin(a) * rad, n = Math.hypot(vx, vz);
        double sp = hStrafeSpd.d();
        Vec3 m = p.getDeltaMovement();
        double y = m.y;
        if (hStrafe.i() == 2 && p.onGround()) y = 0.42;
        p.setDeltaMovement(vx / n * sp, y, vz / n * sp);
    }

    /** Нет цели: вернуть серверный поворот к камере плавно, без резкого щелчка. */
    private void easeBack(Minecraft mc, LocalPlayer p) {
        if (!SilentRot.active) { sY = p.getYRot(); sP = p.getXRot(); return; }
        float dy = Mth.wrapDegrees(p.getYRot() - sY), dp = p.getXRot() - sP, dist = (float) Math.hypot(dy, dp);
        if (dist < 0.6f) { SilentRot.active = false; sY = p.getYRot(); sP = p.getXRot(); return; }
        float step = Math.min(dist, Math.max(2.5f, dist * 0.3f));
        float ky = Util.snapGcd(mc, dy * step / dist), kp = Util.snapGcd(mc, dp * step / dist);
        sY += ky; sP = Mth.clamp(sP + kp, -90f, 90f);
    }

    // ------------------------------------------------------------------ конец тика: удар
    @Override public void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (target == null || mc.screen != null || p.isUsingItem() || p.isSpectator()) return;
        if (hvh()) tickHvh(mc, p); else tickLegit(mc, p);
    }

    private void tickLegit(Minecraft mc, LocalPlayer p) {
        if (reaction > 0 || cd > 0) return;
        double r = Math.min(lRange.d(), 3.0);
        if (ticks - lastHit < gap) return;
        float yaw = lRot.i() == 0 ? sY : p.getYRot(), pitch = lRot.i() == 0 ? sP : p.getXRot();
        { Vec3 e0 = p.getEyePosition(); if (Modules2.closest(target.getBoundingBox(), e0).distanceToSqr(e0) > 2.95 * 2.95) return; }
        if (!rayHits(p, target, r, yaw, pitch, Math.min(lHbox.d(), 0.05))) return;
        if (lTiming.i() == 1) {
            cpsAcc += lCps.d() * (1 + (Util.RND.nextDouble() - 0.5) * 0.4 * lRand.d() / 50.0) / 20.0;
            if (cpsAcc < 1) return; cpsAcc -= 1;
        } else {
            if (p.getAttackStrengthScale(0.5f) < thr) return;
            if (Util.RND.nextInt(25) == 0 || Util.RND.nextInt(100) >= lChance.d()) { cd = 1 + Util.RND.nextInt(3); return; }
        }
        if (lCritOnly.b() && (p.onGround() || p.fallDistance <= 0 || p.getDeltaMovement().y >= 0)) return;
        if (lSprint.b()) p.setSprinting(false);
        hit(mc, p, target);
        lastHit = ticks; gap = (int) Math.ceil(20.0 / Math.max(1, lMaxCps.d())) + Util.RND.nextInt((int) lExtra.d() + 1);
        if (lRotation.i() == Rotations.BURST) { away = 2 + Util.RND.nextInt(3); awayDir = Util.RND.nextBoolean() ? 1 : -1; }
        if (lRotation.i() == Rotations.OWEPOR) gap += Util.RND.nextInt(2);
        thr = 0.90 + Util.RND.nextDouble() * 0.10;
        cd = Util.RND.nextInt(3);
    }

    private void tickHvh(Minecraft mc, LocalPlayer p) {
        double r = hRange.d(); Vec3 eye = p.getEyePosition();
        if (Modules2.closest(target.getBoundingBox(), eye).distanceToSqr(eye) > r * r) return;
        {
            float yaw = hSilent.b() ? sY : p.getYRot(), pitch = hSilent.b() ? sP : p.getXRot();
            if (!rayHits(p, target, r, yaw, pitch, Math.min(hHbox.d(), 0.05))) return;
        }
        if (hTiming.i() == 1) {
            cpsAcc += hCps.d() / 20.0;
            if (cpsAcc < 1) return; cpsAcc -= 1; if (cpsAcc > 2) cpsAcc = 1;
        } else if (p.getAttackStrengthScale(0.5f) < 0.95) return;
        if (hCrit.i() != 0 && (p.onGround() || p.fallDistance <= 0 || p.getDeltaMovement().y >= 0)) { if (hTiming.i() == 1) cpsAcc += 1; return; }
        if (hSprint.b()) p.setSprinting(false);
        hit(mc, p, target);
        if (hMulti.b()) multiIdx++;
    }

    private void hit(Minecraft mc, LocalPlayer p, Entity e) {
        mc.gameMode.attack(p, e);
        if (!noSwing.b()) p.swing(InteractionHand.MAIN_HAND);
        Patrick.hit(e);
    }

    private static boolean rayHits(LocalPlayer p, Entity t, double reach, float yaw, float pitch, double ex) {
        double yr = Math.toRadians(yaw), pr = Math.toRadians(pitch), cp = Math.cos(pr);
        Vec3 look = new Vec3(-Math.sin(yr) * cp, -Math.sin(pr), Math.cos(yr) * cp), eye = p.getEyePosition();
        return t.getBoundingBox().inflate(t.getPickRadius() + ex).clip(eye, eye.add(look.scale(reach))).isPresent();
    }

    // ------------------------------------------------------------------ выбор цели
    private boolean ok(Entity e, LocalPlayer p) {
        if (e == p || e.getId() < 0 || !(e instanceof LivingEntity le) || e instanceof ArmorStand || !le.isAlive() || e.isSpectator() || e.isRemoved()) return false;
        return e instanceof Player ? players.b() : mobs.b();
    }
    private boolean valid(LocalPlayer p, Entity e, double scan) {
        if (!ok(e, p)) return false;
        Vec3 eye = p.getEyePosition();
        if (Modules2.closest(e.getBoundingBox(), eye).distanceToSqr(eye) > scan * scan) return false;
        return walls.b() || p.hasLineOfSight(e);
    }
    private Entity pick(Minecraft mc, LocalPlayer p, double scan, double fov, int prio) {
        List<Entity> l = candidates(mc, p, scan, fov, prio);
        return l.isEmpty() ? null : l.get(0);
    }
    /** Подходящие цели, отсортированные по приоритету. */
    private List<Entity> candidates(Minecraft mc, LocalPlayer p, double scan, double fov, int prio) {
        List<Entity> out = new ArrayList<>(); List<Double> sc = new ArrayList<>(); Vec3 eye = p.getEyePosition();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!ok(e, p)) continue;
            double d = Modules2.closest(e.getBoundingBox(), eye).distanceToSqr(eye);
            if (d > scan * scan) continue;
            float[] a = Util.anglesTo(p, e.getBoundingBox().getCenter());
            float ang = (float) Math.hypot(Mth.wrapDegrees(a[0] - p.getYRot()), a[1] - p.getXRot());
            if (fov < 360 && ang > fov / 2.0) continue;
            if (!walls.b() && !p.hasLineOfSight(e)) continue;
            double s = switch (prio) { case 1 -> ((LivingEntity) e).getHealth(); case 2 -> ang; default -> d; };
            int i = 0; while (i < sc.size() && sc.get(i) <= s) i++;
            sc.add(i, s); out.add(i, e);
        }
        return out;
    }
}
