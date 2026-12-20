package com.dulik;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Patrick: когда мы убиваем игрока, к нам прибегает заяц с капустой во рту, стоит рядом и убегает.
 * Заяц и капуста существуют только на клиенте (сервер о них не знает).
 */
final class Patrick extends Module {
    /** id игрока -> тик последнего удара по нему. */
    private static final Map<Integer, Long> HITS = new ConcurrentHashMap<>();
    private static final Map<Integer, Float> HP = new ConcurrentHashMap<>();
    private static final List<Run> RUNS = new ArrayList<>();
    private static long clock; private static int nextId = -1_000_000; private static ClientLevel lastLevel;
    /** Последняя цель удара (для TargetHUD). */
    static int lastHitId = Integer.MIN_VALUE; static long lastHitTick = -1000;

    final Setting speed = add(Setting.num("Run speed", 0.3, 1.0, 0.55, 0.05));
    final Setting stay = add(Setting.num("Stay ticks", 0, 100, 30, 5));
    final Setting dist = add(Setting.num("Start distance", 8, 24, 14, 1));
    final Setting chat = add(Setting.bool("Chat message", false));

    Patrick() { super("Patrick", "Visuals", "Kill a player: a rabbit with a cabbage runs to you"); }

    static void hit(Entity e) {
        if (!(e instanceof Player)) return;
        HITS.put(e.getId(), clock); lastHitId = e.getId(); lastHitTick = clock;
    }
    static long now() { return clock; }

    @Override protected void onDisable(Minecraft mc) { clear(mc); }

    private static void clear(Minecraft mc) {
        if (mc.level != null) for (Run r : RUNS) r.remove(mc.level);
        RUNS.clear(); HITS.clear(); HP.clear();
    }

    @Override public void tick(Minecraft mc) {
        clock++;
        ClientLevel lv = mc.level;
        if (lv != lastLevel) { RUNS.clear(); HITS.clear(); HP.clear(); lastLevel = lv; return; }
        // поиск убитых игроков
        Iterator<Map.Entry<Integer, Long>> it = HITS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Long> en = it.next();
            if (clock - en.getValue() > 300) { it.remove(); HP.remove(en.getKey()); continue; }
            Entity e = lv.getEntity(en.getKey());
            boolean dead;
            if (e instanceof LivingEntity le) {
                dead = le.isDeadOrDying() || le.getHealth() <= 0;
                HP.put(en.getKey(), le.getHealth());
            } else {
                dead = e == null && HP.getOrDefault(en.getKey(), 20f) <= 6f;
            }
            if (dead) { it.remove(); HP.remove(en.getKey()); spawn(mc); if (chat.b()) mc.player.displayClientMessage(Component.literal("Patrick is coming"), false); }
        }
        // движение зайцев
        Iterator<Run> ri = RUNS.iterator();
        while (ri.hasNext()) { Run r = ri.next(); if (!r.update(mc, speed.d(), (int) stay.d())) { r.remove(lv); ri.remove(); } }
    }

    private void spawn(Minecraft mc) {
        Vec3 pp = mc.player.position(); double a = Util.RND.nextDouble() * Math.PI * 2, d = dist.d();
        Run r = new Run(); r.x = pp.x + Math.cos(a) * d; r.z = pp.z + Math.sin(a) * d; r.y = groundY(mc.level, r.x, pp.y, r.z);
        Rabbit rb = new Rabbit(EntityType.RABBIT, mc.level);
        rb.setId(nextId--); rb.setNoAi(true); rb.setNoGravity(true); rb.noPhysics = true; rb.setSilent(true);
        rb.setCustomName(Component.literal("Patrick")); rb.setCustomNameVisible(true);
        rb.setPos(r.x, r.y, r.z);
        ItemEntity cab = new ItemEntity(mc.level, r.x, r.y, r.z, new ItemStack(Items.MOSS_BLOCK));
        cab.setId(nextId--); cab.setNoGravity(true); cab.setNeverPickUp(); cab.noPhysics = true;
        mc.level.addEntity(rb); mc.level.addEntity(cab);
        r.rabbit = rb; r.cabbage = cab; RUNS.add(r);
    }

    private static double groundY(ClientLevel lv, double x, double py, double z) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        for (int y = (int) Math.floor(py) + 3; y > (int) Math.floor(py) - 12; y--) {
            BlockPos bp = new BlockPos(bx, y, bz);
            if (!lv.getBlockState(bp).getCollisionShape(lv, bp).isEmpty()) return y + 1.0;
        }
        return py;
    }

    /** Один бегущий заяц. */
    private static final class Run {
        Rabbit rabbit; ItemEntity cabbage; double x, y, z; int phase, t, stayT; double fx, fz;

        boolean update(Minecraft mc, double v, int stay) {
            t++;
            Vec3 pp = mc.player.position();
            double dx = pp.x - x, dz = pp.z - z, d = Math.hypot(dx, dz);
            double mx = 0, mz = 0;
            if (phase == 0) {
                if (d < 1.8) { phase = 1; stayT = stay; }
                else { mx = dx / d * v; mz = dz / d * v; }
            } else if (phase == 1) {
                if (--stayT <= 0) { phase = 2; double L = Math.max(0.001, d); fx = -dx / L; fz = -dz / L; }
            } else {
                mx = fx * v * 1.15; mz = fz * v * 1.15;
                if (d > 26 || t > 400) return false;
            }
            if (t > 600) return false;
            x += mx; z += mz;
            double gy = groundY(mc.level, x, pp.y, z);
            double hop = (mx != 0 || mz != 0) ? Math.abs(Math.sin(t * 0.5)) * 0.4 : 0;
            y = gy + hop;
            float yaw = (mx != 0 || mz != 0) ? (float) (Math.toDegrees(Math.atan2(mz, mx)) - 90.0) : (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
            place(rabbit, x, y, z, yaw);
            double yr = Math.toRadians(yaw);
            place(cabbage, x - Math.sin(yr) * 0.42, y + 0.28, z + Math.cos(yr) * 0.42, yaw);
            return true;
        }

        private static void place(Entity e, double nx, double ny, double nz, float yaw) {
            e.xo = e.getX(); e.yo = e.getY(); e.zo = e.getZ();
            e.setPos(nx, ny, nz);
            e.setDeltaMovement(Vec3.ZERO);
            if (e instanceof LivingEntity le) {
                e.yRotO = yaw; e.setYRot(yaw); le.yBodyRotO = yaw; le.yBodyRot = yaw; le.yHeadRotO = yaw; le.yHeadRot = yaw;
            }
        }

        void remove(ClientLevel lv) {
            if (rabbit != null) lv.removeEntity(rabbit.getId(), Entity.RemovalReason.DISCARDED);
            if (cabbage != null) lv.removeEntity(cabbage.getId(), Entity.RemovalReason.DISCARDED);
        }
    }
}
