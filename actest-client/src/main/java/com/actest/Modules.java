package com.actest;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Все модули. «Умный» режим повторяет поведение живого игрока, «грубый» — простая реализация без маскировки. */
final class Modules {
    private Modules() {}

    private static void send(Minecraft mc, net.minecraft.network.protocol.Packet<?> pk) {
        var c = mc.getConnection(); if (c != null) c.send(pk);
    }
    private static void attack(Minecraft mc, LocalPlayer p, Entity t) {
        mc.gameMode.attack(p, t); p.swing(InteractionHand.MAIN_HAND);
    }

    // ============================================================ БОЙ
    static final class KillAura extends Module {
        private int cd, reaction, offTimer, hold; private Entity target;
        private double offX, offY, offZ, thr = 0.93;
        KillAura() {
            super("KillAura", "Бой", "Legit — как живой игрок; Умный — быстрый с GCD; Грубый — без маскировки", "Дальность", 3, 6, 4.2);
            modes = new String[]{"Legit", "Умный", "Грубый"};
        }
        @Override protected void onDisable(Minecraft mc) { target = null; }

        @Override public void tick(Minecraft mc) {
            LocalPlayer p = mc.player; if (mc.screen != null || p.isSpectator() || !p.isAlive()) return;
            if (cd > 0) cd--;
            if (mode == 0) legit(mc, p); else fast(mc, p);
        }

        // ---------------------------------------------------------------- Умный / Грубый
        private void fast(Minecraft mc, LocalPlayer p) {
            boolean smart = mode == 1;
            Entity t = pick(mc, p, val, smart, null); target = t;
            if (t == null) return;
            Vec3 aim = closest(t.getBoundingBox(), p.getEyePosition());
            float left = Util.rotate(mc, p, Util.anglesTo(p, aim), smart, 38f);
            if (smart) {
                if (left > 7f || cd > 0 || p.getAttackStrengthScale(0.5f) < 0.94f || Util.RND.nextInt(12) == 0) return;
                attack(mc, p, t); cd = Util.RND.nextInt(3);
            } else {
                if (cd > 0) return;
                attack(mc, p, t); cd = 2;
            }
        }

        // ---------------------------------------------------------------- Legit
        private void legit(Minecraft mc, LocalPlayer p) {
            double reach = Math.min(val, 3.0);                       // реальная дистанция удара — как у обычного игрока
            if (p.isUsingItem()) return;
            // цель «липкая»: меняем только если старая невалидна; на новую реагируем с задержкой
            if (target == null || !valid(mc, p, target, reach + 1.2)) {
                Entity n = pick(mc, p, reach + 1.2, true, null);
                if (n != target) { target = n; reaction = 3 + Util.RND.nextInt(6); newOffset(); }
                if (target == null) return;
            }
            if (reaction > 0) { reaction--; return; }
            if (--offTimer <= 0) newOffset();
            AABB bb = target.getBoundingBox();
            Vec3 aim = new Vec3(bb.getCenter().x + offX * bb.getXsize(), bb.minY + bb.getYsize() * offY, bb.getCenter().z + offZ * bb.getZsize());
            float[] to = Util.anglesTo(p, aim);
            float dy = net.minecraft.util.Mth.wrapDegrees(to[0] - p.getYRot()), dp = to[1] - p.getXRot();
            float dist = (float) Math.hypot(dy, dp);
            // плавное замедление при приближении к цели (ease-out) + микро-дрожание, шаг кратен шагу мыши
            float step = Math.min(dist, Math.max(1.2f, dist * (0.22f + Util.RND.nextFloat() * 0.12f)));
            if (dist > 0.01f) {
                float ky = dy * step / dist + (Util.RND.nextFloat() - 0.5f) * 0.18f, kp = dp * step / dist + (Util.RND.nextFloat() - 0.5f) * 0.12f;
                ky = Util.snapGcd(mc, ky); kp = Util.snapGcd(mc, kp);
                p.setYRot(p.getYRot() + ky); p.setXRot(net.minecraft.util.Mth.clamp(p.getXRot() + kp, -90f, 90f));
            }
            // бьём только если луч из глаз по ТЕКУЩЕМУ взгляду реально попадает в цель (как прицел игрока)
            if (cd > 0 || !rayHits(p, target, reach)) return;
            if (p.getAttackStrengthScale(0.5f) < thr) return;
            if (Util.RND.nextInt(25) == 0) { cd = 1 + Util.RND.nextInt(3); return; }      // иногда «зевает»
            attack(mc, p, target);
            thr = 0.90 + Util.RND.nextDouble() * 0.10;                                    // порог кулдауна каждый раз новый
            cd = Util.RND.nextInt(3);
        }
        private void newOffset() {
            offX = (Util.RND.nextDouble() - 0.5) * 0.5; offZ = (Util.RND.nextDouble() - 0.5) * 0.5;
            offY = 0.55 + Util.RND.nextDouble() * 0.35; offTimer = 12 + Util.RND.nextInt(25);
        }
        private static boolean rayHits(LocalPlayer p, Entity t, double reach) {
            Vec3 eye = p.getEyePosition(), look = p.getViewVector(1.0f);
            return t.getBoundingBox().inflate(t.getPickRadius()).clip(eye, eye.add(look.scale(reach))).isPresent();
        }
        private boolean valid(Minecraft mc, LocalPlayer p, Entity e, double range) {
            if (!(e instanceof LivingEntity le) || !le.isAlive() || e.isSpectator() || e.isRemoved()) return false;
            Vec3 eye = p.getEyePosition();
            return closest(e.getBoundingBox(), eye).distanceToSqr(eye) <= range * range && p.hasLineOfSight(e);
        }
        private Entity pick(Minecraft mc, LocalPlayer p, double range, boolean los, Entity ignore) {
            Entity best = null; double bd = range * range; Vec3 eye = p.getEyePosition();
            for (Entity e : mc.level.entitiesForRendering()) {
                if (e == p || e == ignore || !(e instanceof LivingEntity le) || e instanceof ArmorStand || !le.isAlive() || e.isSpectator()) continue;
                double d = closest(e.getBoundingBox(), eye).distanceToSqr(eye);
                if (d > bd) continue;
                if (los && !p.hasLineOfSight(e)) continue;
                bd = d; best = e;
            }
            return best;
        }
    }

    static Vec3 closest(AABB b, Vec3 v) {
        return new Vec3(Math.max(b.minX, Math.min(v.x, b.maxX)), Math.max(b.minY, Math.min(v.y, b.maxY)), Math.max(b.minZ, Math.min(v.z, b.maxZ)));
    }
}
