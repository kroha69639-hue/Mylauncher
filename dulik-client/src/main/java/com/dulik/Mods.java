package com.dulik;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Все остальные модули. Каждый — рабочая функция для проверки античита. */
final class Mods {
    private Mods() {}

    // =================================================================== COMBAT
    static final class TriggerBot extends Module {
        final Setting strength = add(Setting.num("Min strength", 0.5, 1.0, 0.9, 0.05));
        final Setting pl = add(Setting.bool("Players", true));
        final Setting mobs = add(Setting.bool("Mobs", false));
        TriggerBot() { super("TriggerBot", "Combat", "Hits whatever is under the crosshair"); }
        @Override public void tick(Minecraft mc) {
            LocalPlayer p = mc.player;
            if (mc.screen != null || p.isUsingItem() || !(mc.hitResult instanceof EntityHitResult er)) return;
            Entity e = er.getEntity();
            if (!(e instanceof LivingEntity le) || !le.isAlive()) return;
            if (e instanceof Player ? !pl.b() : !mobs.b()) return;
            if (p.getAttackStrengthScale(0.5f) < strength.d()) return;
            mc.gameMode.attack(p, e); p.swing(InteractionHand.MAIN_HAND); Patrick.hit(e);
        }
    }

    static final class Criticals extends Module {
        Criticals() { super("Criticals", "Combat", "Jumps when you hit something, so the hit is a crit"); }
        @Override public void pre(Minecraft mc) {
            LocalPlayer p = mc.player;
            if (mc.screen != null || !mc.options.keyAttack.isDown() || !(mc.hitResult instanceof EntityHitResult)) return;
            if (p.onGround() && !p.isInWater()) { Vec3 m = p.getDeltaMovement(); p.setDeltaMovement(m.x, 0.42, m.z); }
        }
    }

    static final class AutoWeapon extends Module {
        final Setting axes = add(Setting.bool("Allow axes", true));
        AutoWeapon() { super("AutoWeapon", "Combat", "Selects the best weapon when you attack"); }
        @Override public void tick(Minecraft mc) {
            LocalPlayer p = mc.player;
            boolean hitting = mc.hitResult instanceof EntityHitResult || KillAura.current != null;
            if (mc.screen != null || !hitting) return;
            int best = -1;
            for (int i = 0; i < 9; i++) {
                ItemStack s = p.getInventory().getItem(i);
                if (s.is(ItemTags.SWORDS) || (axes.b() && s.is(ItemTags.AXES))) { best = i; if (s.is(ItemTags.SWORDS)) break; }
            }
            if (best >= 0 && p.getInventory().getSelectedSlot() != best) p.getInventory().setSelectedSlot(best);
        }
    }

    // =================================================================== MOVEMENT
    static final class Sprint extends Module {
        final Setting omni = add(Setting.bool("All directions", false));
        Sprint() { super("Sprint", "Movement", "Always sprints"); }
        @Override public void tick(Minecraft mc) {
            LocalPlayer p = mc.player;
            boolean mv = omni.b() ? Util.moving(mc) : mc.options.keyUp.isDown();
            if (mv && !p.horizontalCollision && !p.isUsingItem() && p.getFoodData().getFoodLevel() > 6) p.setSprinting(true);
        }
    }

    static final class Speed extends Module {
        final Setting mode = add(Setting.mode("Mode", 1, "Basic", "Hop", "Burst", "LowHop"));
        final Setting spd = add(Setting.num("Speed", 0.15, 1.0, 0.35, 0.05));
        final Setting hop = add(Setting.bool("Bunny hop", true));
        final Setting boost = add(Setting.num("Boost %", 0, 40, 6, 1));
        final Setting strafe = add(Setting.bool("Air strafe", true));
        final Setting jit = add(Setting.num("Jitter %", 0, 50, 20, 5));
        final Setting burstOn = add(Setting.num("Burst ticks", 2, 20, 6, 1));
        final Setting burstOff = add(Setting.num("Rest ticks", 2, 40, 14, 1));
        final Setting burstMul = add(Setting.num("Burst boost %", 0, 60, 18, 1));
        private int ph, left; private boolean bursting;
        Speed() { super("Speed", "Movement", "Faster movement. Hop = vanilla jump + small boost, Burst = short boosts with rests"); }
        @Override public void pre(Minecraft mc) {
            LocalPlayer p = mc.player;
            double yaw = Util.moveYaw(mc, p);
            if (Double.isNaN(yaw) || p.isInWater() || p.onClimbable()) return;
            if (mode.i() == 0) {
                if (hop.b() && p.onGround()) { Vec3 m = p.getDeltaMovement(); p.setDeltaMovement(m.x, 0.42, m.z); }
                Util.setHSpeed(p, yaw, spd.d()); return;
            }
            Vec3 m = p.getDeltaMovement(); double hs = Math.hypot(m.x, m.z);
            double j = 1 + (Util.RND.nextDouble() * 2 - 1) * jit.d() / 100.0;
            double base = p.isSprinting() ? 0.2873 : 0.2246;
            if (mode.i() == 2) {   // чередуем короткий «burst» и паузу без вмешательства
                if (--left <= 0) { bursting = !bursting; left = (int) Math.max(1, Math.round((bursting ? burstOn.d() : burstOff.d()) * (0.8 + Util.RND.nextDouble() * 0.4))); }
            } else bursting = true;
            double pct = mode.i() == 2 ? burstMul.d() : boost.d();
            if (p.onGround()) {
                if (hop.b()) { double target = base * (1 + (bursting ? pct : 0) / 100.0 * j); p.setDeltaMovement(m.x, mode.i() == 3 ? 0.31 * (0.99 + 0.02 * Util.RND.nextDouble()) : 0.42, m.z); Util.setHSpeed(p, yaw, Math.max(hs, target)); }
            } else if (strafe.b() && hs > 0.05) {
                Util.setHSpeed(p, yaw, hs * (bursting && mode.i() == 2 ? 1.004 : 1.0));   // меняем только направление, скорость берём из ванильной физики
            }
        }
    }

    static final class Fly extends Module {
        final Setting md = add(Setting.mode("Mode", 0, "Motion", "Creative", "Phantom", "Drift", "Chain", "Spoof", "Glide"));
        final Setting glSink = add(Setting.num("Glide sink", 0.02, 0.15, 0.07, 0.01));
        final Setting glTicks = add(Setting.num("Glide ticks", 10, 80, 30, 2));
        final Setting glBreak = add(Setting.num("Glide break", 4, 20, 8, 1));
        private int glT, glB;
        final Setting spGap = add(Setting.num("Spoof gap", 3, 12, 5, 1));
        final Setting spMax = add(Setting.num("Spoof max hops", 1, 20, 6, 1));
        final Setting spRest = add(Setting.num("Spoof rest", 6, 60, 24, 1));
        private int spN, spSince, spPause; private boolean spOn;
        final Setting airHops = add(Setting.num("Chain air hops", 1, 8, 3, 1));
        final Setting airPow = add(Setting.num("Chain hop power", 0.25, 0.42, 0.40, 0.01));
        final Setting airFat = add(Setting.num("Chain fatigue %", 0, 20, 8, 1));
        final Setting airGap = add(Setting.num("Chain min gap", 4, 14, 7, 1));
        final Setting airHs = add(Setting.num("Chain h-speed", 0.5, 1.2, 0.95, 0.05));
        private int hopN, sinceHop;
        final Setting spd = add(Setting.num("Speed", 0.05, 1.5, 0.4, 0.05));
        final Setting lift = add(Setting.num("Phantom lift/tick", 0.01, 0.12, 0.035, 0.005));
        final Setting budget = add(Setting.num("Phantom budget", 0.1, 1.5, 0.45, 0.05));
        final Setting rest = add(Setting.num("Phantom rest", 2, 30, 10, 1));
        final Setting hspd = add(Setting.num("Phantom h-speed", 0.5, 1.5, 1.0, 0.05));
        final Setting sink = add(Setting.num("Drift sink", 0.0, 0.1, 0.03, 0.005));
        private double spent; private int resting;
        Fly() { super("Fly", "Movement", "Flight"); }
        @Override protected void onDisable(Minecraft mc) {
            LocalPlayer p = mc.player; if (spOn) { SilentRot.spoofGround = false; spOn = false; }
            if (p != null && !p.isCreative() && !p.isSpectator()) { p.getAbilities().mayfly = false; p.getAbilities().flying = false; }
        }
        @Override public void pre(Minecraft mc) {
            LocalPlayer p = mc.player;
            if (md.i() == 1) { p.getAbilities().mayfly = true; p.getAbilities().flying = true; return; }
            if (md.i() == 6) {
                // Glide: замедленное падение окнами; после окна — пара тиков обычного падения (как будто «подхватило»), горизонталь ≤ спринт-прыжка
                Vec3 m = p.getDeltaMovement(); double vy = m.y;
                if (p.onGround()) { glT = 0; glB = 0; }
                else if (glB > 0) glB--;
                else if (vy < 0 && mc.options.keyJump.isDown()) { vy = Math.max(vy, -glSink.d() * (0.9 + 0.2 * Util.RND.nextDouble())); if (++glT >= (int) glTicks.d()) { glT = 0; glB = (int) glBreak.d(); } }
                double hx = m.x, hz = m.z, cap = 0.2873, sp = Math.hypot(hx, hz); if (sp > cap) { hx *= cap / sp; hz *= cap / sp; }
                p.setDeltaMovement(hx, vy, hz); return;
            }
            if (md.i() == 5) {
                // Spoof: серверу на один тик уходит onGround=true, и «прыжок» с земли с vy 0.42 для него выглядит законным. Серии с паузой, горизонталь ≤ спринт-прыжка.
                Vec3 m = p.getDeltaMovement(); double vy = m.y; spSince++;
                boolean fire = false;
                if (spOn) { SilentRot.spoofGround = false; spOn = false; }
                if (p.onGround()) { spN = 0; spSince = 0; spPause = 0; }
                else if (spPause > 0) spPause--;
                else if (mc.options.keyJump.isDown() && vy < 0.0 && spSince >= (int) spGap.d() + Util.RND.nextInt(3)) {
                    if (spN >= (int) spMax.d()) { spPause = (int) spRest.d(); spN = 0; }
                    else { fire = true; spN++; spSince = 0; }
                }
                if (fire) { vy = 0.42 * (0.97 + Util.RND.nextDouble() * 0.03); SilentRot.spoofGround = true; spOn = true; }
                double hx = m.x, hz = m.z, cap = 0.2873, sp = Math.hypot(hx, hz); if (sp > cap) { hx *= cap / sp; hz *= cap / sp; }
                p.setDeltaMovement(hx, vy, hz); p.fallDistance = 0; return;
            }
            if (md.i() == 4) {
                // Chain: воздушные прыжки той же дуги, что у обычного прыжка (≤0.42), с усталостью, случайными паузами и потолком горизонтальной скорости.
                Vec3 m = p.getDeltaMovement(); double vy = m.y; sinceHop++;
                if (p.onGround()) { hopN = 0; sinceHop = 0; }
                else if (mc.options.keyJump.isDown() && hopN < (int) airHops.d() && vy < 0.0 && vy > -0.38 && sinceHop >= (int) airGap.d() + Util.RND.nextInt(3)) {
                    double pw = airPow.d() * (1 - airFat.d() / 100.0 * hopN) * (0.96 + Util.RND.nextDouble() * 0.04);
                    vy = pw; hopN++; sinceHop = 0;
                }
                double hx = m.x, hz = m.z, cap = 0.2873 * airHs.d(), sp = Math.hypot(hx, hz); if (sp > cap) { hx *= cap / sp; hz *= cap / sp; }
                p.setDeltaMovement(hx, vy, hz); p.fallDistance = 0; return;
            }
            if (md.i() == 2 || md.i() == 3) {
                // Phantom: короткие подъёмы в пределах допуска, потом пауза с обычным падением. Drift: медленное планирование.
                Vec3 m = p.getDeltaMovement(); double vy = m.y;
                if (md.i() == 2) {
                    if (resting > 0) { resting--; if (resting == 0) spent = 0; }
                    else if (mc.options.keyJump.isDown() && !p.onGround()) {
                        if (spent < budget.d()) { vy = Math.max(vy, lift.d()); spent += lift.d(); } else resting = (int) rest.d();
                    } else if (p.onGround()) spent = 0;
                    double hx = m.x, hz = m.z, cap = 0.2873 * hspd.d(), sp = Math.hypot(hx, hz); if (sp > cap) { hx *= cap / sp; hz *= cap / sp; }
                    p.setDeltaMovement(hx, vy, hz);
                } else if (!p.onGround() && vy < -sink.d()) p.setDeltaMovement(m.x, -sink.d(), m.z);
                p.fallDistance = 0; return;
            }
            double y = mc.options.keyJump.isDown() ? spd.d() : mc.options.keyShift.isDown() ? -spd.d() : 0;
            double yaw = Util.moveYaw(mc, p);
            Vec3 m = p.getDeltaMovement();
            if (Double.isNaN(yaw)) p.setDeltaMovement(0, y, 0);
            else p.setDeltaMovement(-Math.sin(yaw) * spd.d(), y, Math.cos(yaw) * spd.d());
            p.fallDistance = 0;
        }
    }

    static final class Step extends Module {
        final Setting h = add(Setting.num("Height", 1, 5, 2, 1));
        Step() { super("Step", "Movement", "Walk up blocks without jumping"); }
        @Override public void pre(Minecraft mc) { set(mc.player, h.d()); }
        @Override protected void onDisable(Minecraft mc) { if (mc.player != null) set(mc.player, 0.6); }
        private static void set(LocalPlayer p, double v) {
            AttributeInstance a = p.getAttribute(Attributes.STEP_HEIGHT);
            if (a != null && a.getBaseValue() != v) a.setBaseValue(v);
        }
    }

    /**
     * Spider с несколькими режимами для проверки античита. Ladder / WallHop / Pulse / Crawl / Stairs двигают игрока «нечестно»,
     * Phantom — самый тихий: микроскопический подъём в пределах допусков, с бюджетом и паузами (подбирай параметры под свой античит).
     */
    static final class Spider extends Module {
        final Setting mode = add(Setting.mode("Mode", 5, "Ladder", "WallHop", "Pulse", "Crawl", "Stairs", "Phantom", "Spoof", "Mixed", "Cling"));
        final Setting speed = add(Setting.num("Speed", 0.05, 0.30, 0.15, 0.01));
        final Setting jitter = add(Setting.num("Jitter %", 0, 40, 12, 1));
        final Setting fwd = add(Setting.bool("Need forward key", true));
        final Setting ground = add(Setting.bool("Ground spoof on hop", false));
        final Setting gap = add(Setting.num("Hop gap (ticks)", 2, 12, 5, 1));
        final Setting burst = add(Setting.num("Burst ticks", 1, 10, 3, 1));
        final Setting rest = add(Setting.num("Rest ticks", 1, 12, 4, 1));
        final Setting lift = add(Setting.num("Phantom lift/tick", 0.01, 0.15, 0.035, 0.005));
        final Setting budget = add(Setting.num("Phantom budget", 0.1, 1.5, 0.5, 0.05));
        final Setting prest = add(Setting.num("Phantom rest", 4, 40, 12, 1));
        final Setting hopPow = add(Setting.num("Hop power", 0.25, 0.42, 0.40, 0.01));
        final Setting hopMax = add(Setting.num("Hops in chain", 1, 8, 3, 1));
        final Setting hopRest = add(Setting.num("Chain rest (ticks)", 4, 40, 16, 1));
        final Setting hopFade = add(Setting.num("Hop fatigue %", 0, 15, 5, 1));
        private int tick, phase, wait, prestLeft, chain, chainRest; private double used; private boolean spoofed;
        Spider() { super("Spider", "Movement", "Climb walls (several modes)"); }

        private double j() { double k = jitter.d() / 100.0; return 1 + (Util.RND.nextDouble() * 2 - 1) * k; }
        @Override protected void onDisable(Minecraft mc) { if (spoofed) { SilentRot.spoofGround = false; spoofed = false; } used = 0; prestLeft = 0; }

        @Override public void pre(Minecraft mc) {
            LocalPlayer p = mc.player;
            boolean spoof = false;
            boolean want = p.horizontalCollision && !p.onGround() && !p.isInWater() && !p.isInLava() && (!fwd.b() || mc.options.keyUp.isDown());
            boolean wallGround = p.horizontalCollision && p.onGround() && (!fwd.b() || mc.options.keyUp.isDown());
            Vec3 m = p.getDeltaMovement();
            if (!p.horizontalCollision) { tick = 0; phase = 0; wait = 0; if (p.onGround()) { chain = 0; chainRest = 0; } else if (chainRest > 0) chainRest--; if (prestLeft > 0) prestLeft--; else used = Math.max(0, used - 0.02); }
            else {
                tick++;
                switch (mode.idx) {
                    case 0 -> { // как на лестнице: потолок скорости по x/z и фиксированный подъём
                        if (want || wallGround) p.setDeltaMovement(Math.max(-0.15, Math.min(0.15, m.x)), Math.min(0.2, speed.d() + 0.05) * j(), Math.max(-0.15, Math.min(0.15, m.z)));
                    }
                    case 1 -> { // WallHop: цепочка «прыжков» от стены, каждый — обычная дуга прыжка (не выше ванильной), только от апекса, с усталостью и паузой
                        if (wait > 0) wait--;
                        if (chainRest > 0) { chainRest--; }
                        else if ((want || wallGround) && wait <= 0 && m.y <= 0.04) {
                            double pw = hopPow.d() * (1 - hopFade.d() / 100.0 * chain) * (0.985 + 0.03 * Util.RND.nextDouble());
                            p.setDeltaMovement(m.x * 0.92, pw, m.z * 0.92); chain++;
                            wait = Math.max(2, (int) Math.round(gap.d() * j())); spoof = ground.b();
                            if (chain >= (int) hopMax.d()) { chain = 0; chainRest = (int) Math.max(2, Math.round(hopRest.d() * j())); }
                        }
                    }
                    case 2 -> { // рывками: подъём burst тиков, пауза rest тиков
                        if (phase == 0) { if (want || wallGround) { p.setDeltaMovement(m.x, speed.d() * 1.4 * j(), m.z); } if (--wait <= 0) { phase = 1; wait = (int) Math.max(1, Math.round(rest.d() * j())); } }
                        else if (--wait <= 0) { phase = 0; wait = (int) Math.max(1, Math.round(burst.d() * j())); }
                    }
                    case 3 -> { // ползком
                        if (want || wallGround) p.setDeltaMovement(m.x, Math.max(m.y, speed.d() * 0.55 * j()), m.z);
                    }
                    case 4 -> { // «ступеньки»
                        if ((want || wallGround) && tick % 2 == 0) p.setDeltaMovement(m.x, 0.3 * j(), m.z);
                    }
                    case 6, 7 -> { // Spoof: серверу на тик уходит onGround=true, поэтому «прыжок от стены» выглядит как обычный прыжок с земли (0.42). Mixed: в паузе между цепочками — крошечный подъём как Phantom
                        if (wait > 0) wait--;
                        if (chainRest > 0) { chainRest--; if (mode.idx == 7 && want) { double l = lift.d() * 0.6 * j(); if (m.y < l) p.setDeltaMovement(m.x, l, m.z); } }
                        else if ((want || wallGround) && wait <= 0 && m.y <= 0.0) {
                            double pw = 0.42 * (1 - hopFade.d() / 100.0 * chain) * (0.985 + 0.015 * Util.RND.nextDouble());
                            p.setDeltaMovement(m.x * 0.9, pw, m.z * 0.9); chain++; spoof = true;
                            wait = Math.max(3, (int) Math.round((gap.d() + 1) * j()));
                            if (chain >= (int) hopMax.d()) { chain = 0; chainRest = (int) Math.max(4, Math.round(hopRest.d() * j())); }
                        }
                    }
                    case 8 -> { // Cling: повисли на стене (почти не падаем), вверх — короткими малыми шагами с паузами
                        if (want) { boolean up = mc.options.keyJump.isDown() && tick % 6 < 3; double v = up ? 0.07 * j() : -0.018; if (m.y < v) p.setDeltaMovement(m.x, v, m.z); else if (!up && m.y < 0) p.setDeltaMovement(m.x, Math.max(m.y, -0.018), m.z); }
                    }
                    default -> { // Phantom: крошечный подъём в пределах допусков; бюджет подъёма, затем пауза, пока всё «остынет»
                        if (prestLeft > 0) { prestLeft--; }
                        else if (want) {
                            double l = lift.d() * j();
                            if (m.y < l) { p.setDeltaMovement(m.x, l, m.z); used += l; }
                            if (used >= budget.d()) { prestLeft = (int) Math.max(1, Math.round(prest.d() * j())); used = 0; }
                        }
                    }
                }
            }
            if (spoof != spoofed) { SilentRot.spoofGround = spoof; spoofed = spoof; }
        }
    }

    static final class NoClip extends Module {
        final Setting mode = add(Setting.mode("Mode", 0, "Phase", "Dig"));
        final Setting spd = add(Setting.num("Speed", 0.05, 0.6, 0.2, 0.05));
        final Setting vspd = add(Setting.num("Vertical speed", 0.05, 0.5, 0.15, 0.05));
        final Setting tall = add(Setting.num("Dig height", 1, 3, 2, 1));
        final Setting swing = add(Setting.bool("Swing", true));
        private BlockPos digging;
        NoClip() { super("NoClip", "Movement", "Phase: move through blocks. Dig: really mine the blocks in your way with the held tool and walk through the tunnel"); }
        @Override public void pre(Minecraft mc) {
            LocalPlayer p = mc.player;
            if (mode.i() == 1) { p.noPhysics = false; return; }
            p.noPhysics = true; p.fallDistance = 0;
            double yaw = Util.moveYaw(mc, p), vy = (mc.options.keyJump.isDown() ? vspd.d() : 0) - (mc.options.keyShift.isDown() ? vspd.d() : 0);
            double hx = 0, hz = 0; if (!Double.isNaN(yaw)) { hx = -Math.sin(yaw) * spd.d(); hz = Math.cos(yaw) * spd.d(); }
            p.setDeltaMovement(hx, vy, hz);
        }
        /** Dig: копаем блоки, в которые упёрлись, обычным добыванием (скорость зависит от инструмента, мгновенного слома нет). */
        @Override public void tick(Minecraft mc) {
            if (mode.i() != 1 || mc.gameMode == null || mc.level == null || mc.screen != null) return;
            LocalPlayer p = mc.player; double yaw = Util.moveYaw(mc, p);
            if (Double.isNaN(yaw)) { stop(mc); return; }
            Direction d = Direction.getApproximateNearest(-Math.sin(yaw), 0, Math.cos(yaw));
            BlockPos base = p.blockPosition().relative(d); BlockPos target = null;
            for (int i = 0; i < (int) tall.d() && target == null; i++) { BlockPos q = base.above(i); var st = mc.level.getBlockState(q); if (!st.isAir() && st.getFluidState().isEmpty() && st.getDestroySpeed(mc.level, q) >= 0) target = q; }
            if (target == null) { stop(mc); return; }
            if (!target.equals(digging)) { digging = target; mc.gameMode.startDestroyBlock(target, d.getOpposite()); }
            else mc.gameMode.continueDestroyBlock(target, d.getOpposite());
            if (swing.b()) p.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        }
        private void stop(Minecraft mc) { if (digging != null) { mc.gameMode.stopDestroyBlock(); digging = null; } }
        @Override protected void onDisable(Minecraft mc) { if (mc.player != null) mc.player.noPhysics = false; if (mc.gameMode != null) stop(mc); }
    }

    static final class Jesus extends Module {
        Jesus() { super("Jesus", "Movement", "Walk on water"); }
        @Override public void pre(Minecraft mc) {
            LocalPlayer p = mc.player;
            if (p.isInWater() && !mc.options.keyShift.isDown()) { Vec3 m = p.getDeltaMovement(); p.setDeltaMovement(m.x, 0.12, m.z); }
        }
    }

    // =================================================================== PLAYER
    static final class NoFall extends Module {
        final Setting dist = add(Setting.num("Fall distance", 1, 10, 2.5, 0.5));
        NoFall() { super("NoFall", "Player", "Tells the server you are on the ground"); }
        @Override public void pre(Minecraft mc) { SilentRot.spoofGround = mc.player.fallDistance > dist.d() && !mc.player.isFallFlying(); }
        @Override protected void onDisable(Minecraft mc) { SilentRot.spoofGround = false; }
    }

    static final class Scaffold extends Module {
        final Setting delay = add(Setting.num("Delay", 0, 10, 1, 1));
        final Setting auto = add(Setting.bool("Auto switch", true));
        final Setting swing = add(Setting.bool("Swing", true));
        private int wait;
        Scaffold() { super("Scaffold", "Player", "Places blocks under your feet"); }
        @Override public void tick(Minecraft mc) {
            LocalPlayer p = mc.player;
            if (mc.screen != null) return;
            if (wait > 0) { wait--; return; }
            BlockPos below = BlockPos.containing(p.getX(), p.getY() - 0.6, p.getZ());
            if (!mc.level.getBlockState(below).canBeReplaced()) return;
            if (!(p.getMainHandItem().getItem() instanceof BlockItem)) {
                if (!auto.b()) return;
                int slot = -1;
                for (int i = 0; i < 9; i++) if (p.getInventory().getItem(i).getItem() instanceof BlockItem) { slot = i; break; }
                if (slot < 0) return;
                p.getInventory().setSelectedSlot(slot);
            }
            for (Direction d : Direction.values()) {
                BlockPos nb = below.relative(d);
                if (mc.level.getBlockState(nb).canBeReplaced()) continue;
                Direction face = d.getOpposite();
                Vec3 loc = new Vec3(nb.getX() + 0.5 + face.getStepX() * 0.5, nb.getY() + 0.5 + face.getStepY() * 0.5, nb.getZ() + 0.5 + face.getStepZ() * 0.5);
                mc.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, new BlockHitResult(loc, face, nb, false));
                if (swing.b()) p.swing(InteractionHand.MAIN_HAND);
                wait = (int) delay.d();
                return;
            }
        }
    }

    static final class AutoRespawn extends Module {
        AutoRespawn() { super("AutoRespawn", "Player", "Respawns instantly after death"); }
        @Override public void pre(Minecraft mc) { if (!mc.player.isAlive()) mc.player.respawn(); }
    }

    static final class AntiAFK extends Module {
        final Setting every = add(Setting.num("Every (sec)", 2, 30, 8, 1));
        private int t;
        AntiAFK() { super("AntiAFK", "Player", "Small random actions so you are not kicked for AFK"); }
        @Override public void tick(Minecraft mc) {
            LocalPlayer p = mc.player;
            if (++t < every.d() * 20) return; t = 0;
            p.swing(InteractionHand.MAIN_HAND);
            p.setYRot(p.getYRot() + (Util.RND.nextFloat() - 0.5f) * 20f);
            if (p.onGround()) { Vec3 m = p.getDeltaMovement(); p.setDeltaMovement(m.x, 0.42, m.z); }
        }
    }

    // =================================================================== MISC
    static final class Nuker extends Module {
        final Setting range = add(Setting.num("Range", 1, 5, 4, 1));
        private BlockPos cur;
        Nuker() { super("Nuker", "Misc", "Breaks the nearest block around you"); }
        @Override protected void onDisable(Minecraft mc) { cur = null; }
        @Override public void tick(Minecraft mc) {
            LocalPlayer p = mc.player;
            if (mc.screen != null) return;
            if (cur != null) {
                BlockState st = mc.level.getBlockState(cur);
                if (st.isAir() || Vec3.atCenterOf(cur).distanceToSqr(p.getEyePosition()) > (range.d() + 1) * (range.d() + 1)) cur = null;
            }
            if (cur == null) {
                int r = (int) range.d(); double best = Double.MAX_VALUE; BlockPos bp = p.blockPosition();
                for (int x = -r; x <= r; x++) for (int y = -r; y <= r; y++) for (int z = -r; z <= r; z++) {
                    BlockPos q = bp.offset(x, y, z); BlockState st = mc.level.getBlockState(q);
                    if (st.isAir() || !st.getFluidState().isEmpty() || st.getDestroySpeed(mc.level, q) < 0) continue;
                    double d = Vec3.atCenterOf(q).distanceToSqr(p.getEyePosition());
                    if (d < best && d <= r * r) { best = d; cur = q; }
                }
                if (cur != null) { mc.gameMode.startDestroyBlock(cur, Direction.UP); p.swing(InteractionHand.MAIN_HAND); }
            } else {
                mc.gameMode.continueDestroyBlock(cur, Direction.UP); p.swing(InteractionHand.MAIN_HAND);
            }
        }
    }

    static final class AutoTool extends Module {
        AutoTool() { super("AutoTool", "Misc", "Selects the fastest tool for the block you mine"); }
        @Override public void tick(Minecraft mc) {
            LocalPlayer p = mc.player;
            if (mc.screen != null || !mc.options.keyAttack.isDown() || !(mc.hitResult instanceof BlockHitResult bhr) || bhr.getType() != HitResult.Type.BLOCK) return;
            BlockState st = mc.level.getBlockState(bhr.getBlockPos());
            int best = p.getInventory().getSelectedSlot(); float bs = p.getInventory().getItem(best).getDestroySpeed(st);
            for (int i = 0; i < 9; i++) { float s = p.getInventory().getItem(i).getDestroySpeed(st); if (s > bs) { bs = s; best = i; } }
            if (best != p.getInventory().getSelectedSlot()) p.getInventory().setSelectedSlot(best);
        }
    }

    static final class Spinbot extends Module {
        final Setting spd = add(Setting.num("Speed", 5, 90, 30, 5));
        final Setting pitch = add(Setting.mode("Pitch", 0, "Down", "Up", "Random", "Jitter"));
        private float yaw; private int t;
        Spinbot() { super("Spinbot", "Misc", "Spins your head on the server only"); }
        @Override protected void onDisable(Minecraft mc) { if (KillAura.current == null) SilentRot.active = false; }
        @Override public void pre(Minecraft mc) {
            if (KillAura.current != null) return;
            t++; yaw = Mth.wrapDegrees(yaw + (float) spd.d());
            float pt = switch (pitch.i()) { case 1 -> -90f; case 2 -> (Util.RND.nextFloat() - 0.5f) * 180f; case 3 -> (t % 2 == 0) ? 90f : -90f; default -> 90f; };
            SilentRot.yaw = yaw; SilentRot.pitch = pt; SilentRot.active = true;
        }
    }

    static final class Spammer extends Module {
        final Setting every = add(Setting.num("Delay (sec)", 1, 30, 5, 1));
        private int t, n;
        Spammer() { super("Spammer", "Misc", "Sends chat messages to test chat limits"); }
        @Override public void tick(Minecraft mc) {
            if (++t < every.d() * 20) return; t = 0;
            mc.player.connection.sendChat("Dulik Client test " + (++n));
        }
    }

    // =================================================================== VISUALS
    static final class Fullbright extends Module {
        Fullbright() { super("Fullbright", "Visuals", "Everything is bright (client-side night vision)"); }
        @Override public void tick(Minecraft mc) {
            LocalPlayer p = mc.player;
            if (!p.hasEffect(MobEffects.NIGHT_VISION)) p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 100000, 0, false, false));
        }
        @Override protected void onDisable(Minecraft mc) { if (mc.player != null) mc.player.removeEffect(MobEffects.NIGHT_VISION); }
    }

    static final class HudMod extends Module {
        final Setting mark = add(Setting.bool("Watermark", true));
        final Setting list = add(Setting.bool("Module list", true));
        final Setting info = add(Setting.bool("Coords & speed", true));
        HudMod() { super("HUD", "Visuals", "Watermark, module list and info"); on = true; }
    }

    static final class TargetHud extends Module {
        TargetHud() { super("TargetHUD", "Visuals", "Shows the health of your target"); on = true; }
    }

    static final class ArmorHud extends Module {
        ArmorHud() { super("ArmorHUD", "Visuals", "Shows your armor and durability"); on = true; }
    }
}
