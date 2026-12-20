package com.actest;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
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
        private int cd; private Entity target;
        KillAura() { super("KillAura", "Бой", "Бьёт ближайшую цель", "Дальность", 3, 6, 4.2); }
        @Override public void tick(Minecraft mc) {
            LocalPlayer p = mc.player; if (mc.screen != null || p.isSpectator() || !p.isAlive()) return;
            if (cd > 0) cd--;
            target = pick(mc, p);
            if (target == null) return;
            Vec3 aim = closest(target.getBoundingBox(), p.getEyePosition());
            float left = Util.rotate(mc, p, Util.anglesTo(p, aim), smart, 38f);
            if (smart) {
                if (left > 7f || cd > 0 || p.getAttackStrengthScale(0.5f) < 0.94f || Util.RND.nextInt(12) == 0) return;
                if (!Criticals.allow(mc, p)) return;
                attack(mc, p, target); cd = Util.RND.nextInt(3);
            } else {
                if (cd > 0) return;
                Criticals.allow(mc, p); attack(mc, p, target); cd = 2;
            }
        }
        private Entity pick(Minecraft mc, LocalPlayer p) {
            Entity best = null; double bd = val * val; Vec3 eye = p.getEyePosition();
            for (Entity e : mc.level.entitiesForRendering()) {
                if (e == p || !(e instanceof LivingEntity le) || e instanceof ArmorStand || !le.isAlive() || e.isSpectator()) continue;
                double d = closest(e.getBoundingBox(), eye).distanceToSqr(eye);
                if (d > bd) continue;
                if (smart && !p.hasLineOfSight(e)) continue;
                bd = d; best = e;
            }
            return best;
        }
    }

    static Vec3 closest(AABB b, Vec3 v) {
        return new Vec3(Math.max(b.minX, Math.min(v.x, b.maxX)), Math.max(b.minY, Math.min(v.y, b.maxY)), Math.max(b.minZ, Math.min(v.z, b.maxZ)));
    }

    static final class Criticals extends Module {
        Criticals() { super("Criticals", "Бой", "Умный: прыжок и удар на падении. Грубый: пакеты-подскоки", "—", 0, 1, 0); }
        static boolean allow(Minecraft mc, LocalPlayer p) {
            Criticals c = ModuleManager.get(Criticals.class);
            if (c == null || !c.on) return true;
            if (c.smart) {
                if (p.onGround()) { Vec3 m = p.getDeltaMovement(); p.setDeltaMovement(m.x, 0.42, m.z); return false; }
                return p.getDeltaMovement().y < 0 && p.fallDistance > 0;
            }
            if (p.onGround()) {
                double x = p.getX(), y = p.getY(), z = p.getZ();
                send(mc, new ServerboundMovePlayerPacket.Pos(x, y + 0.11, z, false, false));
                send(mc, new ServerboundMovePlayerPacket.Pos(x, y + 0.1100013579, z, false, false));
                send(mc, new ServerboundMovePlayerPacket.Pos(x, y + 0.0000013579, z, false, false));
            }
            return true;
        }
    }

    static final class Reach extends Module {
        Reach() { super("Reach", "Бой", "Увеличивает дальность удара и установки блоков", "Дальность", 3, 6, 4.5); }
        private void apply(Minecraft mc, double v) {
            LocalPlayer p = mc.player; if (p == null) return;
            AttributeInstance a = p.getAttribute(Attributes.ENTITY_INTERACTION_RANGE); if (a != null) a.setBaseValue(v);
            AttributeInstance b = p.getAttribute(Attributes.BLOCK_INTERACTION_RANGE); if (b != null) b.setBaseValue(v + 1.5);
        }
        @Override public void tick(Minecraft mc) { apply(mc, smart ? Math.min(val, 3.6) : val); }
        @Override protected void onDisable(Minecraft mc) { apply(mc, 3.0); LocalPlayer p = mc.player; if (p != null) { AttributeInstance b = p.getAttribute(Attributes.BLOCK_INTERACTION_RANGE); if (b != null) b.setBaseValue(4.5); } }
    }

    static final class AutoClicker extends Module {
        private double acc;
        AutoClicker() { super("AutoClicker", "Бой", "Автоматически бьёт, пока зажата ЛКМ и цель в прицеле", "CPS", 4, 20, 10); }
        @Override public void tick(Minecraft mc) {
            if (mc.screen != null || !mc.options.keyAttack.isDown()) return;
            if (!(mc.hitResult instanceof EntityHitResult r)) return;
            double cps = smart ? val * (0.8 + Util.RND.nextDouble() * 0.4) : val;
            acc += cps / 20.0;
            if (acc >= 1) { acc -= 1; attack(mc, mc.player, r.getEntity()); }
        }
    }

    // ============================================================ ДВИЖЕНИЕ
    static final class Fly extends Module {
        private int t;
        Fly() { super("Fly", "Движение", "Умный: зависание с «дрожью» и подделкой земли. Грубый: свободный полёт", "Скорость", 0.1, 2, 0.6); }
        @Override public void tick(Minecraft mc) {
            LocalPlayer p = mc.player; t++;
            double yaw = Util.moveYaw(mc, p);
            if (!smart) {
                double up = mc.options.keyJump.isDown() ? val : mc.options.keyShift.isDown() ? -val : 0;
                p.setDeltaMovement(0, up, 0);
                if (!Double.isNaN(yaw)) Util.setHSpeed(p, yaw, val);
                return;
            }
            Vec3 m = p.getDeltaMovement();
            double vy = (t % 10 < 8) ? -0.0156 : 0.0312;                 // почти ровное зависание, небольшая вертикальная дрожь
            if (mc.options.keyJump.isDown()) vy = 0.12 * Math.min(1, val);
            if (mc.options.keyShift.isDown()) vy = -0.2;
            p.setDeltaMovement(m.x, vy, m.z);
            if (!Double.isNaN(yaw)) Util.setHSpeed(p, yaw, Math.min(val, 1.0) * 0.26);
            if (t % 9 == 0) send(mc, new ServerboundMovePlayerPacket.StatusOnly(true, false));   // кратковременная подделка земли
        }
    }

    static final class Speed extends Module {
        Speed() { super("Speed", "Движение", "Bhop. Умный: скорость около предела ванили. Грубый: константа", "Сила", 0, 1, 0.4); }
        @Override public void tick(Minecraft mc) {
            LocalPlayer p = mc.player; double yaw = Util.moveYaw(mc, p);
            if (Double.isNaN(yaw) || p.isInWater() || p.isInLava() || p.onClimbable() || p.isFallFlying()) return;
            Vec3 m = p.getDeltaMovement();
            if (!smart) {
                if (p.onGround()) p.setDeltaMovement(m.x, 0.42, m.z);
                Util.setHSpeed(p, yaw, 0.28 + val * 0.45);
                return;
            }
            if (p.onGround()) {
                p.setDeltaMovement(m.x, 0.42, m.z);
                Util.setHSpeed(p, yaw, 0.33 + val * 0.05);                     // как прыжок в спринте, чуть выше
            } else {
                double s = Math.max(0.24, Util.hSpeed(p) * 0.991);              // плавное затухание в воздухе
                Util.setHSpeed(p, yaw, s);                                      // поворот вектора без прироста
            }
        }
    }

    static final class Step extends Module {
        Step() { super("Step", "Движение", "Подъём на блоки без прыжка", "Высота", 1, 3, 1.0); }
        private void apply(Minecraft mc, double v) {
            LocalPlayer p = mc.player; if (p == null) return;
            AttributeInstance a = p.getAttribute(Attributes.STEP_HEIGHT); if (a != null) a.setBaseValue(v);
        }
        @Override public void tick(Minecraft mc) { apply(mc, smart ? Math.min(val, 1.0) : val + 0.5); }
        @Override protected void onDisable(Minecraft mc) { apply(mc, 0.6); }
    }

    static final class Sprint extends Module {
        Sprint() { super("Sprint", "Движение", "Бежит во все стороны (грубый) или только вперёд (умный)", "—", 0, 1, 0); }
        @Override public void tick(Minecraft mc) {
            LocalPlayer p = mc.player; if (p.isShiftKeyDown() || p.getFoodData().getFoodLevel() <= 6) return;
            boolean fwd = mc.options.keyUp.isDown();
            if (smart ? fwd : Util.moving(mc)) p.setSprinting(true);
        }
    }

    static final class NoFall extends Module {
        NoFall() { super("NoFall", "Движение", "Отменяет урон от падения подделкой onGround", "—", 0, 1, 0); }
        @Override public void tick(Minecraft mc) {
            LocalPlayer p = mc.player; if (p.isFallFlying() || p.getAbilities().flying) return;
            if (smart) { if (p.fallDistance > 2.5 && !p.onGround()) send(mc, new ServerboundMovePlayerPacket.StatusOnly(true, false)); }
            else if (p.fallDistance > 0) { send(mc, new ServerboundMovePlayerPacket.StatusOnly(true, false)); p.resetFallDistance(); }
        }
    }

    // ============================================================ МИР
    static final class Scaffold extends Module {
        private int delay;
        Scaffold() { super("Scaffold", "Мир", "Ставит блоки под ногами", "Задержка", 0, 5, 1); }
        @Override public void tick(Minecraft mc) {
            LocalPlayer p = mc.player; if (mc.screen != null) return;
            if (delay > 0) { delay--; return; }
            BlockPos below = BlockPos.containing(p.getX(), p.getY() - 0.5, p.getZ());
            if (!mc.level.getBlockState(below).canBeReplaced()) return;
            int slot = -1;
            for (int i = 0; i < 9; i++) if (p.getInventory().getItem(i).getItem() instanceof BlockItem) { slot = i; break; }
            if (slot < 0) return;
            for (Direction d : Direction.values()) {
                BlockPos nb = below.relative(d);
                if (mc.level.getBlockState(nb).isAir() || mc.level.getBlockState(nb).canBeReplaced()) continue;
                Direction face = d.getOpposite();
                Vec3 hit = Vec3.atCenterOf(nb).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
                if (smart) { if (Util.rotate(mc, p, Util.anglesTo(p, hit), true, 60f) > 12f) return; }
                if (p.getInventory().getSelectedSlot() != slot) { p.getInventory().setSelectedSlot(slot); send(mc, new ServerboundSetCarriedItemPacket(slot)); }
                mc.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, new BlockHitResult(hit, face, nb, false));
                p.swing(InteractionHand.MAIN_HAND);
                delay = smart ? (int) Math.round(val) + Util.RND.nextInt(2) : (int) Math.round(val) / 2;
                return;
            }
        }
    }
}
