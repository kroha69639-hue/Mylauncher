package com.actest;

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

/**
 * KillAura.
 * Тихая ротация: камера игрока не двигается, поворот уходит только на сервер (через миксин в sendPosition).
 * Поворот идёт с ограничением скорости, замедлением у цели, плавным «дрожанием» точки прицеливания и шагом, кратным шагу мыши.
 * Удар — в конце тика, уже после того как сервер получил поворот, и только если луч взгляда попадает в цель.
 */
final class KillAura extends Module {
    final Setting mode = add(Setting.mode("Режим", 0, "Legit", "Умный", "Грубый"));
    final Setting range = add(Setting.num("Дальность", 2.5, 6, 3.0, 0.1));
    final Setting rot = add(Setting.mode("Ротация", 0, "Тихая", "Видимая"));
    final Setting speed = add(Setting.num("Скорость поворота", 10, 180, 70, 1));
    final Setting prio = add(Setting.mode("Приоритет", 0, "Дистанция", "Здоровье", "Угол"));
    final Setting fov = add(Setting.num("Поле зрения", 30, 360, 140, 5));
    final Setting walls = add(Setting.bool("Сквозь стены", false));
    final Setting predict = add(Setting.bool("Предсказание", true));
    final Setting style = add(Setting.mode("Стиль поворота", 0, "Плавный", "Инерция", "Рывок", "Ступени"));
    final Setting rand = add(Setting.num("Случайность", 0, 100, 50, 5));
    final Setting timing = add(Setting.mode("Тайминг", 0, "Кулдаун", "CPS"));
    final Setting cps = add(Setting.num("CPS", 4, 20, 10, 1));
    final Setting maxCps = add(Setting.num("Макс. CPS", 1, 20, 6, 1));
    final Setting extra = add(Setting.num("Доп. задержка", 0, 10, 2, 1));
    final Setting swDelay = add(Setting.num("Смена цели", 0, 20, 4, 1));
    final Setting hbox = add(Setting.num("Хитбокс +", 0, 0.5, 0, 0.05));
    final Setting critOnly = add(Setting.bool("Только криты", false));
    final Setting sprintReset = add(Setting.bool("Сброс спринта", false));
    final Setting noSwing = add(Setting.bool("Без взмаха", false));
    final Setting players = add(Setting.bool("Игроки", true));
    final Setting mobs = add(Setting.bool("Мобы", true));

    private Entity target;
    private float sY, sP; private boolean init;
    private int cd, reaction, ticks; private double thr = 0.95, ph1, ph2, ph3;
    private int lastId = -1, away, awayDir = 1, switchCd; private float velY, velP; private double cpsAcc; private int lastHit = -100, gap;

    KillAura() { super("KillAura", "Бой", "Автоудар: тихая ротация, приоритет цели, проверка луча"); }

    @Override protected void onEnable(Minecraft mc) { init = false; target = null; }
    @Override protected void onDisable(Minecraft mc) { SilentRot.active = false; target = null; init = false; }

    private double reach() { return mode.i() == 0 ? Math.min(range.d(), 3.0) : range.d(); }

    // ------------------------------------------------------------------ начало тика: цель и поворот
    @Override public void pre(Minecraft mc) {
        LocalPlayer p = mc.player; ticks++; if (cd > 0) cd--;
        boolean silent = rot.i() == 0;
        if (mc.screen != null || p.isSpectator() || !p.isAlive()) { SilentRot.active = false; init = false; return; }
        if (!init || !silent) { sY = p.getYRot(); sP = p.getXRot(); init = true; }
        double r = reach();
        double scan = mode.i() == 0 ? r + 1.0 : r + 0.5;
        if (target == null || !valid(mc, p, target, scan)) {
            Entity n = pick(mc, p, scan);
            if (n != target) {
                target = n;
                if (n != null) { reaction = (mode.i() == 0 ? 2 + Util.RND.nextInt(5) : 0) + (int) swDelay.d(); ph1 = Util.RND.nextDouble() * 6.28; ph2 = Util.RND.nextDouble() * 6.28; ph3 = Util.RND.nextDouble() * 6.28; }
            }
        }
        if (target != null && reaction > 0) { reaction--; }
        else if (target != null) aimAt(mc, p);
        else if (silent) easeBack(mc, p);
        if (silent && SilentRot.active) { SilentRot.yaw = sY; SilentRot.pitch = sP; }
        else if (!silent) { p.setYRot(sY); p.setXRot(sP); SilentRot.active = false; }
    }

    private void aimAt(Minecraft mc, LocalPlayer p) {
        AABB bb = target.getBoundingBox();
        double w = bb.getXsize(), h = bb.getYsize();
        double t = ticks;
        Vec3 aim;
        if (mode.i() == 0) {
            // плавно «плавающая» точка внутри хитбокса, обычно грудь-голова
            double fy = 0.62 + 0.14 * (rand.d() / 50.0) * Math.sin(t * 0.07 + ph2);
            double k = rand.d() / 50.0; double ox = 0.16 * k * w * Math.sin(t * 0.11 + ph1), oz = 0.16 * k * w * Math.sin(t * 0.09 + ph3);
            aim = new Vec3(bb.getCenter().x + ox, bb.minY + h * fy, bb.getCenter().z + oz);
        } else {
            aim = Modules2.closest(bb, p.getEyePosition());
        }
        if (predict.b()) { Vec3 v = target.getDeltaMovement(); aim = aim.add(v.x * 1.5, 0, v.z * 1.5); }
        float[] to = Util.anglesTo(p, aim);
        if (away > 0) { to[0] += awayDir * (9f + Util.RND.nextFloat() * 6f); to[1] += (Util.RND.nextFloat() - 0.3f) * 5f; away--; }
        float dy = Mth.wrapDegrees(to[0] - sY), dp = to[1] - sP;
        float dist = (float) Math.hypot(dy, dp);
        if (dist < 0.001f) return;
        float max = (float) speed.d(), ky, kp, rk = (float) (rand.d() / 50.0);
        int st = mode.i() == 0 || mode.i() == 1 ? style.i() : 0;
        if (st == 1) {                                  // инерция: скорость нарастает и гасится
            velY = Mth.clamp(velY * 0.62f + dy * 0.22f, -max, max); velP = Mth.clamp(velP * 0.62f + dp * 0.22f, -max * 0.6f, max * 0.6f);
            ky = velY; kp = velP;
        } else if (st == 3) {                           // ступени: короткие шаги раз в несколько тиков
            if (ticks % 3 != 0) return;
            float step = Math.min(dist, max * 0.9f); ky = dy * step / dist; kp = dp * step / dist;
        } else {
            float step;
            if (mode.i() == 0) step = Math.min(dist, Math.min(max, Math.max(2.0f, dist * (0.28f + Util.RND.nextFloat() * 0.14f))));
            else if (mode.i() == 1) step = Math.min(dist, max * (0.7f + Util.RND.nextFloat() * 0.3f));
            else step = dist;
            if (st == 2) step = Math.min(dist, max);   // рывок: полная скорость до цели
            ky = dy * step / dist; kp = dp * step / dist;
        }
        if (mode.i() != 2) {
            if (mode.i() == 0) { ky += (Util.RND.nextFloat() - 0.5f) * 0.15f * rk; kp += (Util.RND.nextFloat() - 0.5f) * 0.10f * rk; }
            ky = Util.snapGcd(mc, ky); kp = Util.snapGcd(mc, kp);
        }
        sY += ky; sP = Mth.clamp(sP + kp, -90f, 90f);
        SilentRot.active = rot.i() == 0;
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
        if (target == null || mc.screen != null || reaction > 0 || cd > 0 || p.isUsingItem() || p.isSpectator()) return;
        double r = reach();
        int m = mode.i();
        if (ticks - lastHit < gap) return;
        float yaw = rot.i() == 0 ? sY : p.getYRot(), pitch = rot.i() == 0 ? sP : p.getXRot();
        if (m != 2 && !rayHits(p, target, r, yaw, pitch, hbox.d())) return;
        if (m == 2 && Modules2.closest(target.getBoundingBox(), p.getEyePosition()).distanceToSqr(p.getEyePosition()) > r * r) return;
        if (m != 2 && timing.i() == 1) {
            cpsAcc += cps.d() * (1 + (Util.RND.nextDouble() - 0.5) * 0.4 * rand.d() / 50.0) / 20.0;
            if (cpsAcc < 1) return; cpsAcc -= 1;
        } else if (m != 2) {
            if (p.getAttackStrengthScale(0.5f) < thr) return;
            if (m == 0 && Util.RND.nextInt(25) == 0) { cd = 1 + Util.RND.nextInt(3); return; }
        }
        if (critOnly.b() && (p.onGround() || p.fallDistance <= 0 || p.getDeltaMovement().y >= 0)) return;
        if (sprintReset.b()) p.setSprinting(false);
        mc.gameMode.attack(p, target); if (!noSwing.b()) p.swing(InteractionHand.MAIN_HAND);
        lastHit = ticks; gap = (int) Math.ceil(20.0 / Math.max(1, maxCps.d())) + Util.RND.nextInt((int) extra.d() + 1);
        if (style.i() == 2 && m < 2) { away = 2 + Util.RND.nextInt(3); awayDir = Util.RND.nextBoolean() ? 1 : -1; }
        thr = m == 0 ? 0.90 + Util.RND.nextDouble() * 0.10 : 0.94;
        cd = m == 2 ? 2 : Util.RND.nextInt(m == 0 ? 3 : 2);
    }

    private static boolean rayHits(LocalPlayer p, Entity t, double reach, float yaw, float pitch, double ex) {
        double yr = Math.toRadians(yaw), pr = Math.toRadians(pitch), cp = Math.cos(pr);
        Vec3 look = new Vec3(-Math.sin(yr) * cp, -Math.sin(pr), Math.cos(yr) * cp), eye = p.getEyePosition();
        return t.getBoundingBox().inflate(t.getPickRadius() + ex).clip(eye, eye.add(look.scale(reach))).isPresent();
    }

    // ------------------------------------------------------------------ выбор цели
    private boolean ok(Entity e, LocalPlayer p) {
        if (e == p || !(e instanceof LivingEntity le) || e instanceof ArmorStand || !le.isAlive() || e.isSpectator() || e.isRemoved()) return false;
        return e instanceof Player ? players.b() : mobs.b();
    }
    private boolean valid(Minecraft mc, LocalPlayer p, Entity e, double scan) {
        if (!ok(e, p)) return false;
        Vec3 eye = p.getEyePosition();
        if (Modules2.closest(e.getBoundingBox(), eye).distanceToSqr(eye) > scan * scan) return false;
        return walls.b() || p.hasLineOfSight(e);
    }
    private Entity pick(Minecraft mc, LocalPlayer p, double scan) {
        Entity best = null; double bs = Double.MAX_VALUE; Vec3 eye = p.getEyePosition();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!ok(e, p)) continue;
            Vec3 c = Modules2.closest(e.getBoundingBox(), eye); double d = c.distanceToSqr(eye);
            if (d > scan * scan) continue;
            float[] a = Util.anglesTo(p, e.getBoundingBox().getCenter());
            float ang = (float) Math.hypot(Mth.wrapDegrees(a[0] - p.getYRot()), a[1] - p.getXRot());
            if (ang > fov.d() / 2.0 && fov.d() < 360) continue;
            if (!walls.b() && !p.hasLineOfSight(e)) continue;
            double s = switch (prio.i()) { case 1 -> ((LivingEntity) e).getHealth(); case 2 -> ang; default -> d; };
            if (s < bs) { bs = s; best = e; }
        }
        return best;
    }
}
