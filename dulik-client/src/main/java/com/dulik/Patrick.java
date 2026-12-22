package com.dulik;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.entity.player.Player;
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
        r.px = r.x; r.py = r.y; r.pz = r.z; r.hx = -Math.cos(a); r.hz = -Math.sin(a); RUNS.add(r);
    }

    /** Рисует зайцев (вызывается из HUD до чата): свои кубики, проекция по камере игрока. */
    static void drawWorld(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (RUNS.isEmpty() || mc.player == null || mc.level == null || !mc.options.getCameraType().isFirstPerson()) return;
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 eye = mc.player.getEyePosition(pt);
        double yaw = mc.player.getViewYRot(pt), pitch = mc.player.getViewXRot(pt);
        int s = Draw.gs(); double W = g.guiWidth() * (double) s, H = g.guiHeight() * (double) s;
        double fov = mc.options.fov().get();
        for (Run r : RUNS) {
            double x = r.px + (r.x - r.px) * pt, y = r.py + (r.y - r.py) * pt, z = r.pz + (r.z - r.pz) * pt;
            Vec3 c = new Vec3(x, y + 0.5, z);
            if (mc.level.clip(new ClipContext(eye, c, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player)).getType() != HitResult.Type.MISS) continue;
            java.util.List<PatrickModel.Poly> ps = PatrickModel.build(x, y, z, r.hx, r.hz, r.t + pt, r.moving, 1.6, eye.x, eye.y, eye.z, yaw, pitch, W, H, fov);
            g.pose().pushMatrix(); g.pose().scale(1f / s, 1f / s);
            for (PatrickModel.Poly p : ps) Draw.polyAA(g, p.x, p.y, p.color);
            g.pose().popMatrix();
        }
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
        double x, y, z, px, py, pz, hx, hz, fx, fz; int phase, t, stayT; boolean moving;

        boolean update(Minecraft mc, double v, int stay) {
            t++; px = x; py = y; pz = z;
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
            x += mx; z += mz; moving = mx != 0 || mz != 0;
            y = groundY(mc.level, x, pp.y, z);
            double hl = moving ? Math.hypot(mx, mz) : Math.max(0.001, d);
            double tx = moving ? mx / hl : dx / hl, tz = moving ? mz / hl : dz / hl;
            hx += (tx - hx) * 0.35; hz += (tz - hz) * 0.35; double n = Math.max(1e-6, Math.hypot(hx, hz)); hx /= n; hz /= n;
            return true;
        }
        void remove(ClientLevel lv) {}
    }
}
