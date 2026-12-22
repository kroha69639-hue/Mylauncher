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
        final Setting spd = add(Setting.num("Speed", 0.15, 1.0, 0.35, 0.05));
        final Setting hop = add(Setting.bool("Bunny hop", true));
        Speed() { super("Speed", "Movement", "Faster ground movement"); }
        @Override public void pre(Minecraft mc) {
            LocalPlayer p = mc.player;
            double yaw = Util.moveYaw(mc, p);
            if (Double.isNaN(yaw) || p.isInWater() || p.onClimbable()) return;
            if (hop.b() && p.onGround()) { Vec3 m = p.getDeltaMovement(); p.setDeltaMovement(m.x, 0.42, m.z); }
            Util.setHSpeed(p, yaw, spd.d());
        }
    }

    static final class Fly extends Module {
        final Setting md = add(Setting.mode("Mode", 0, "Motion", "Creative"));
        final Setting spd = add(Setting.num("Speed", 0.05, 1.5, 0.4, 0.05));
        Fly() { super("Fly", "Movement", "Flight"); }
        @Override protected void onDisable(Minecraft mc) {
            LocalPlayer p = mc.player;
            if (p != null && !p.isCreative() && !p.isSpectator()) { p.getAbilities().mayfly = false; p.getAbilities().flying = false; }
        }
        @Override public void pre(Minecraft mc) {
            LocalPlayer p = mc.player;
            if (md.i() == 1) { p.getAbilities().mayfly = true; p.getAbilities().flying = true; return; }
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
     * Spider с несколькими «обходами»: каждый режим повторяет движение, которое сервер уже видит от обычных игроков
     * (лестница, прыжок у стены), а не равномерный подъём. Для проверки своего античита.
     */
    static final class Spider extends Module {
        final Setting mode = add(Setting.mode("Mode", 0, "Ladder", "WallHop", "Pulse", "Crawl", "Stairs", "Blocks"));
        final Setting block = add(Setting.mode("Block (Blocks mode)", 0, "Any in hotbar", "Cobblestone", "Stone", "Dirt", "Planks", "Wool", "Glass", "Netherrack", "Scaffolding"));
        final Setting bdelay = add(Setting.num("Place delay", 0, 10, 2, 1));
        final Setting bswing = add(Setting.bool("Swing on place", true));
        private int bwait, oldSlot = -1;
        final Setting speed = add(Setting.num("Speed", 0.05, 0.30, 0.15, 0.01));
        final Setting jitter = add(Setting.num("Jitter %", 0, 40, 12, 1));
        final Setting fwd = add(Setting.bool("Need forward key", true));
        final Setting ground = add(Setting.bool("Ground spoof on hop", true));
        final Setting gap = add(Setting.num("Hop gap (ticks)", 1, 12, 4, 1));
        final Setting burst = add(Setting.num("Burst ticks", 1, 10, 3, 1));
        final Setting rest = add(Setting.num("Rest ticks", 1, 12, 4, 1));
        private int tick, phase, wait; private boolean spoofed;
        Spider() { super("Spider", "Movement", "Climb walls (several modes)"); }

        private double j() { double k = jitter.d() / 100.0; return 1 + (Util.RND.nextDouble() * 2 - 1) * k; }
        @Override protected void onDisable(Minecraft mc) { if (spoofed) { SilentRot.spoofGround = false; spoofed = false; } }

        @Override public void pre(Minecraft mc) {
            LocalPlayer p = mc.player;
            if (mode.idx == 5) { blocksPre(mc, p); return; }
            boolean spoof = false;
            boolean want = p.horizontalCollision && !p.onGround() && !p.isInWater() && !p.isInLava() && (!fwd.b() || mc.options.keyUp.isDown());
            boolean wallGround = p.horizontalCollision && p.onGround() && (!fwd.b() || mc.options.keyUp.isDown());
            Vec3 m = p.getDeltaMovement();
            if (!p.horizontalCollision) { tick = 0; phase = 0; wait = 0; }
            else {
                tick++;
                switch (mode.idx) {
                    case 0 -> { // как на лестнице: потолок скорости по x/z и фиксированный подъём
                        if (want || wallGround) p.setDeltaMovement(Math.max(-0.15, Math.min(0.15, m.x)), Math.min(0.2, speed.d() + 0.05) * j(), Math.max(-0.15, Math.min(0.15, m.z)));
                    }
                    case 1 -> { // «прыжки» по стене с интервалом: выглядят как серия обычных прыжков
                        if (--wait <= 0 && (want || wallGround)) { p.setDeltaMovement(m.x, 0.42 * j(), m.z); wait = Math.max(1, (int) Math.round(gap.d() * j())); spoof = ground.b(); }
                    }
                    case 2 -> { // рывками: подъём burst тиков, пауза rest тиков
                        if (phase == 0) { if (want || wallGround) { p.setDeltaMovement(m.x, speed.d() * 1.4 * j(), m.z); } if (--wait <= 0) { phase = 1; wait = (int) Math.max(1, Math.round(rest.d() * j())); } }
                        else if (--wait <= 0) { phase = 0; wait = (int) Math.max(1, Math.round(burst.d() * j())); }
                    }
                    case 3 -> { // ползком: низкая скорость с гравитационным «провисанием»
                        if (want || wallGround) p.setDeltaMovement(m.x, Math.max(m.y, speed.d() * 0.55 * j()), m.z);
                    }
                    case 5 -> { }
                    default -> { // «ступеньки»: микро-подпрыгивания высотой почти в блок-ступень, с каждым тиком по шагу
                        if ((want || wallGround) && tick % 2 == 0) p.setDeltaMovement(m.x, 0.3 * j(), m.z);
                    }
                }
            }
            if (spoof != spoofed) { SilentRot.spoofGround = spoof; spoofed = spoof; }
        }

        private boolean matches(ItemStack st) {
            if (!(st.getItem() instanceof BlockItem)) return false;
            String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).getPath();
            return switch (block.idx) {
                case 0 -> true; case 1 -> id.equals("cobblestone"); case 2 -> id.equals("stone"); case 3 -> id.equals("dirt");
                case 4 -> id.endsWith("_planks"); case 5 -> id.endsWith("_wool"); case 6 -> id.endsWith("glass"); case 7 -> id.equals("netherrack");
                default -> id.equals("scaffolding");
            };
        }

        private BlockPos pNb; private Direction pFace; private int pSlot = -1; private boolean rotMine;

        /** Режим Blocks, шаг 1 (начало тика): прыжок у стены, в верхней точке выбираем грань и поворачиваем серверный взгляд на неё. */
        private void blocksPre(Minecraft mc, LocalPlayer p) {
            if (spoofed) { SilentRot.spoofGround = false; spoofed = false; }
            pNb = null; pSlot = -1;
            if (bwait > 0) { bwait--; return; }
            if (mc.screen != null || !p.horizontalCollision || (fwd.b() && !mc.options.keyUp.isDown())) return;
            Vec3 m = p.getDeltaMovement();
            if (p.onGround()) { p.setDeltaMovement(m.x, 0.42, m.z); bwait = 1; return; }
            if (m.y > 0.12) return; // ставим у верхней точки прыжка
            BlockPos below = BlockPos.containing(p.getX(), p.getY() - 0.6, p.getZ());
            if (!mc.level.getBlockState(below).canBeReplaced()) return;
            Direction wall = null; Direction fc = p.getDirection();
            if (!mc.level.getBlockState(below.relative(fc)).canBeReplaced()) wall = fc;
            else for (Direction d : Direction.Plane.HORIZONTAL) if (!mc.level.getBlockState(below.relative(d)).canBeReplaced()) { wall = d; break; }
            if (wall == null) return;
            int slot = -1;
            for (int i = 0; i < 9; i++) if (matches(p.getInventory().getItem(i))) { slot = i; break; }
            if (slot < 0) return;
            BlockPos nb = below.relative(wall); Direction face = wall.getOpposite();
            Vec3 loc = new Vec3(nb.getX() + 0.5 + face.getStepX() * 0.5, nb.getY() + 0.5, nb.getZ() + 0.5 + face.getStepZ() * 0.5);
            pNb = nb; pFace = face; pSlot = slot;
            // как у живого игрока: перед установкой блока взгляд смотрит на грань (шаг подогнан под чувствительность мыши)
            float[] to = Util.anglesTo(p, loc); float cy = p.getYRot(), cp = p.getXRot();
            SilentRot.yaw = cy + Util.snapGcd(mc, Mth.wrapDegrees(to[0] - cy)); SilentRot.pitch = Mth.clamp(cp + Util.snapGcd(mc, to[1] - cp), -90f, 90f);
            SilentRot.active = true; rotMine = true;
        }

        /** Шаг 2 (конец тика, после отправки поворота): ставим блок и отпускаем поворот. */
        @Override public void tick(Minecraft mc) {
            LocalPlayer p = mc.player;
            if (oldSlot >= 0) { p.getInventory().setSelectedSlot(oldSlot); oldSlot = -1; }
            if (mode.idx != 5 || pNb == null || mc.screen != null) { if (rotMine) { SilentRot.active = false; rotMine = false; } pNb = null; return; }
            if (pSlot != p.getInventory().getSelectedSlot()) { oldSlot = p.getInventory().getSelectedSlot(); p.getInventory().setSelectedSlot(pSlot); }
            Vec3 loc = new Vec3(pNb.getX() + 0.5 + pFace.getStepX() * 0.5, pNb.getY() + 0.5, pNb.getZ() + 0.5 + pFace.getStepZ() * 0.5);
            mc.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, new BlockHitResult(loc, pFace, pNb, false));
            if (bswing.b()) p.swing(InteractionHand.MAIN_HAND);
            bwait = (int) Math.max(0, Math.round(bdelay.d() * j()));
            pNb = null; if (rotMine) { SilentRot.active = false; rotMine = false; }
        }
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
    static final class Esp extends Module {
        final Setting pl = add(Setting.bool("Players", true));
        final Setting mobs = add(Setting.bool("Mobs", false));
        final Setting items = add(Setting.bool("Items", false));
        final Setting range = add(Setting.num("Range", 16, 128, 64, 8));
        private final List<Entity> glowed = new ArrayList<>();
        Esp() { super("ESP", "Visuals", "Outlines entities through walls"); }
        @Override protected void onDisable(Minecraft mc) { for (Entity e : glowed) e.setGlowingTag(false); glowed.clear(); }
        @Override public void tick(Minecraft mc) {
            LocalPlayer p = mc.player; double r2 = range.d() * range.d();
            for (Entity e : mc.level.entitiesForRendering()) {
                if (e == p || e.getId() < 0 || e.isRemoved()) continue;
                boolean want = e.distanceToSqr(p) <= r2 && (e instanceof Player ? pl.b() : e instanceof ItemEntity ? items.b() : e instanceof LivingEntity && mobs.b());
                if (want) { e.setGlowingTag(true); if (!glowed.contains(e)) glowed.add(e); }
                else if (glowed.remove(e)) e.setGlowingTag(false);
            }
            glowed.removeIf(Entity::isRemoved);
        }
    }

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
