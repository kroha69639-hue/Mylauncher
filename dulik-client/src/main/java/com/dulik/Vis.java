package com.dulik;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;

import java.util.*;

/** Новые визуальные модули. Всё рисуется в HUD по собственной проекции (без шейдеров) или клиентскими частицами. */
abstract class Vis extends Module {
    Vis(String n, String d) { super(n, "Visuals", d); }
    /** Рисование поверх мира; pose уже уменьшен до физических пикселей. */
    void draw(GuiGraphics g, Minecraft mc, Overlay.Cam c, int acc, float pt) {}

    static void line(GuiGraphics g, double x0, double y0, double x1, double y1, double th, int col) {
        double dx = x1 - x0, dy = y1 - y0, l = Math.max(1e-6, Math.hypot(dx, dy)), nx = -dy / l * th / 2, ny = dx / l * th / 2;
        Draw.polyAA(g, new double[]{x0 + nx, x1 + nx, x1 - nx, x0 - nx}, new double[]{y0 + ny, y1 + ny, y1 - ny, y0 - ny}, col);
    }

    /** Линии от нижнего центра (или прицела) к игрокам/мобам. */
    static final class Tracers extends Vis {
        final Setting color = add(Setting.mode("Color", 0, Overlay.COLORS));
        final Setting from = add(Setting.mode("From", 0, "Bottom", "Crosshair"));
        final Setting pl = add(Setting.bool("Players", true));
        final Setting mobs = add(Setting.bool("Mobs", false));
        final Setting thick = add(Setting.num("Thickness", 0.5, 3, 1.0, 0.25));
        final Setting range = add(Setting.num("Range", 16, 128, 64, 8));
        Tracers() { super("Tracers", "Lines from the screen to players through walls"); }
        @Override void draw(GuiGraphics g, Minecraft mc, Overlay.Cam c, int acc, float pt) {
            double sx = c.W / 2, sy = from.i() == 0 ? c.H : c.H / 2; int n = 0; double r2 = range.d() * range.d();
            for (Entity e : mc.level.entitiesForRendering()) {
                if (e == mc.player || e.isRemoved() || !(e instanceof LivingEntity) || (e instanceof Player ? !pl.b() : !mobs.b()) || e.distanceToSqr(mc.player) > r2) continue;
                double ix = e.xo + (e.getX() - e.xo) * pt, iy = e.yo + (e.getY() - e.yo) * pt + e.getBbHeight() * 0.5, iz = e.zo + (e.getZ() - e.zo) * pt;
                double[] q = c.p(ix, iy, iz); if (q == null) continue;
                int col = Overlay.color(color.i(), acc, n++ * 0.13); double fade = Math.max(0.35, 1 - Math.sqrt(e.distanceToSqr(mc.player)) / (range.d() * 1.2));
                line(g, sx, sy, q[0], q[1], thick.d() * c.s, Draw.mulA(col, fade));
            }
        }
    }

    /** Подсвечивает сундуки, бочки, шалкеры и эндер-сундуки. */
    static final class StorageESP extends Vis {
        final Setting color = add(Setting.mode("Color", 0, Overlay.COLORS));
        final Setting fill = add(Setting.bool("Fill", true));
        final Setting range = add(Setting.num("Range (chunks)", 1, 8, 4, 1));
        StorageESP() { super("StorageESP", "Highlights chests, barrels, shulkers and ender chests"); }
        @Override void draw(GuiGraphics g, Minecraft mc, Overlay.Cam c, int acc, float pt) {
            int pcx = mc.player.blockPosition().getX() >> 4, pcz = mc.player.blockPosition().getZ() >> 4, R = (int) range.d(), n = 0, th = Math.max(1, c.s);
            for (int cx = pcx - R; cx <= pcx + R; cx++) for (int cz = pcz - R; cz <= pcz + R; cz++) {
                LevelChunk ch = mc.level.getChunkSource().getChunkNow(cx, cz); if (ch == null) continue;
                for (BlockEntity be : ch.getBlockEntities().values()) {
                    boolean ok = be instanceof ChestBlockEntity || be instanceof BarrelBlockEntity || be instanceof ShulkerBoxBlockEntity || be instanceof EnderChestBlockEntity;
                    if (!ok) continue;
                    BlockPos p = be.getBlockPos(); double x0 = 1e9, y0 = 1e9, x1 = -1e9, y1 = -1e9; boolean vis = true;
                    for (int i = 0; i < 8 && vis; i++) {
                        double[] q = c.p(p.getX() + (i & 1), p.getY() + ((i >> 1) & 1), p.getZ() + ((i >> 2) & 1)); if (q == null) { vis = false; break; }
                        x0 = Math.min(x0, q[0]); y0 = Math.min(y0, q[1]); x1 = Math.max(x1, q[0]); y1 = Math.max(y1, q[1]);
                    }
                    if (!vis || x1 < 0 || y1 < 0 || x0 > c.W || y0 > c.H) continue;
                    int base = be instanceof EnderChestBlockEntity ? 0xFFA96BFF : be instanceof ShulkerBoxBlockEntity ? 0xFFFF6BC8 : be instanceof BarrelBlockEntity ? 0xFFFF9A3D : Overlay.color(color.i(), acc, n++ * 0.1);
                    if (fill.b()) g.fill((int) x0, (int) y0, (int) x1, (int) y1, Draw.mulA(base, 0.2));
                    Overlay.frame(g, (int) x0, (int) y0, (int) x1, (int) y1, th, base);
                }
            }
        }
    }

    /** След из позиций за игроком, рисуется линией в мире. */
    static final class Breadcrumbs extends Vis {
        final Setting color = add(Setting.mode("Color", 0, Overlay.COLORS));
        final Setting len = add(Setting.num("Length", 20, 400, 160, 10));
        final Setting thick = add(Setting.num("Thickness", 0.5, 4, 1.5, 0.25));
        private final ArrayDeque<double[]> pts = new ArrayDeque<>();
        Breadcrumbs() { super("Breadcrumbs", "A glowing line showing the path you walked"); }
        @Override protected void onDisable(Minecraft mc) { pts.clear(); }
        @Override public void tick(Minecraft mc) {
            if (mc.player == null) return; double[] l = pts.peekLast();
            if (l == null || Math.hypot(Math.hypot(l[0] - mc.player.getX(), l[1] - mc.player.getY()), l[2] - mc.player.getZ()) > 0.35) pts.addLast(new double[]{mc.player.getX(), mc.player.getY() + 0.05, mc.player.getZ()});
            while (pts.size() > len.d()) pts.pollFirst();
        }
        @Override void draw(GuiGraphics g, Minecraft mc, Overlay.Cam c, int acc, float pt) {
            double[] prev = null; int i = 0, n = pts.size();
            for (double[] w : pts) {
                double[] q = c.p(w[0], w[1], w[2]); i++;
                if (q != null && prev != null) line(g, prev[0], prev[1], q[0], q[1], thick.d() * c.s, Draw.mulA(Overlay.color(color.i(), acc, i * 0.01), 0.15 + 0.85 * i / (double) n));
                prev = q;
            }
        }
    }

    /** Кольцо, расходящееся от места прыжка. */
    static final class JumpCircles extends Vis {
        final Setting color = add(Setting.mode("Color", 0, Overlay.COLORS));
        final Setting size = add(Setting.num("Size", 0.5, 3, 1.4, 0.1));
        final Setting life = add(Setting.num("Lifetime", 10, 60, 30, 2));
        private final List<double[]> rings = new ArrayList<>(); private boolean was = true;
        JumpCircles() { super("JumpCircles", "A ring spreads out where you jumped"); }
        @Override protected void onDisable(Minecraft mc) { rings.clear(); }
        @Override public void tick(Minecraft mc) {
            boolean g = mc.player.onGround(); if (was && !g && mc.player.getDeltaMovement().y > 0.1) rings.add(new double[]{mc.player.getX(), mc.player.getY() + 0.02, mc.player.getZ(), 0}); was = g;
            for (Iterator<double[]> it = rings.iterator(); it.hasNext(); ) { double[] r = it.next(); r[3]++; if (r[3] > life.d()) it.remove(); }
        }
        @Override void draw(GuiGraphics g, Minecraft mc, Overlay.Cam c, int acc, float pt) {
            for (double[] r : rings) {
                double f = (r[3] + pt) / life.d(), rad = size.d() * (0.2 + 0.8 * (1 - (1 - f) * (1 - f))); int col = Draw.mulA(Overlay.color(color.i(), acc, f), 1 - f);
                double[] px = new double[28], py = new double[28]; boolean ok = true;
                for (int i = 0; i < 28 && ok; i++) { double a = i * Math.PI * 2 / 28; double[] q = c.p(r[0] + Math.cos(a) * rad, r[1], r[2] + Math.sin(a) * rad); if (q == null) ok = false; else { px[i] = q[0]; py[i] = q[1]; } }
                if (ok) Overlay.strokePoly(g, px, py, 1.6 * c.s, col);
            }
        }
    }

    /** Всплывающие числа урона над сущностями. */
    static final class DamageNumbers extends Vis {
        final Setting scale = add(Setting.num("Scale", 0.8, 2.0, 1.1, 0.1));
        final Setting life = add(Setting.num("Lifetime", 12, 50, 26, 2));
        private final Map<Integer, Float> hp = new HashMap<>(); private final List<double[]> pops = new ArrayList<>(); private final List<String> txt = new ArrayList<>();
        DamageNumbers() { super("DamageNumbers", "Floating damage numbers above hit entities"); }
        @Override protected void onDisable(Minecraft mc) { hp.clear(); pops.clear(); txt.clear(); }
        @Override public void tick(Minecraft mc) {
            for (Entity e : mc.level.entitiesForRendering()) {
                if (!(e instanceof LivingEntity le) || e == mc.player) continue;
                Float old = hp.put(e.getId(), le.getHealth());
                if (old != null && old - le.getHealth() > 0.05f) { pops.add(new double[]{e.getX() + (Util.RND.nextDouble() - 0.5) * 0.5, e.getY() + e.getBbHeight() + 0.1, e.getZ() + (Util.RND.nextDouble() - 0.5) * 0.5, 0}); txt.add(String.format("-%.1f", old - le.getHealth())); }
            }
            if (hp.size() > 600) hp.clear();
            for (int i = pops.size() - 1; i >= 0; i--) { if (++pops.get(i)[3] > life.d()) { pops.remove(i); txt.remove(i); } }
        }
        @Override void draw(GuiGraphics g, Minecraft mc, Overlay.Cam c, int acc, float pt) {
            for (int i = 0; i < pops.size(); i++) {
                double[] w = pops.get(i); double f = (w[3] + pt) / life.d(); double[] q = c.p(w[0], w[1] + f * 0.9, w[2]); if (q == null) continue;
                g.pose().pushMatrix(); float k = (float) (c.s * scale.d()); g.pose().translate((float) q[0], (float) q[1]); g.pose().scale(k, k);
                String s = txt.get(i); Draw.text(g, s, -Draw.tw(s) / 2, -4, Draw.mulA(f < 0.5 ? 0xFFFF5470 : 0xFFFFB347, Math.min(1, 2 * (1 - f)))); g.pose().popMatrix();
            }
        }
    }

    /** Частицы при ударе по сущности. */
    static final class HitParticles extends Vis {
        final Setting type = add(Setting.mode("Type", 0, "Crit", "Heart", "Flame", "Totem", "Soul", "End rod", "Note"));
        final Setting amount = add(Setting.num("Amount", 3, 40, 14, 1));
        private final Map<Integer, Integer> last = new HashMap<>();
        HitParticles() { super("HitParticles", "Client-side particles on every hit"); }
        @Override protected void onDisable(Minecraft mc) { last.clear(); }
        @Override public void tick(Minecraft mc) {
            ParticleOptions pt = switch (type.i()) { case 1 -> ParticleTypes.HEART; case 2 -> ParticleTypes.FLAME; case 3 -> ParticleTypes.TOTEM_OF_UNDYING; case 4 -> ParticleTypes.SOUL_FIRE_FLAME; case 5 -> ParticleTypes.END_ROD; case 6 -> ParticleTypes.NOTE; default -> ParticleTypes.CRIT; };
            for (Entity e : mc.level.entitiesForRendering()) {
                if (!(e instanceof LivingEntity le) || e == mc.player) continue;
                Integer old = last.put(e.getId(), le.hurtTime);
                if (le.hurtTime > 0 && (old == null || old == 0) && e.distanceToSqr(mc.player) < 100) {
                    for (int i = 0; i < (int) amount.d(); i++) mc.level.addParticle(pt, e.getX() + (Util.RND.nextDouble() - 0.5) * e.getBbWidth(), e.getY() + Util.RND.nextDouble() * e.getBbHeight(), e.getZ() + (Util.RND.nextDouble() - 0.5) * e.getBbWidth(), (Util.RND.nextDouble() - 0.5) * 0.4, 0.15 + Util.RND.nextDouble() * 0.25, (Util.RND.nextDouble() - 0.5) * 0.4);
                }
            }
            if (last.size() > 600) last.clear();
        }
    }

    /** Частицы за игроком при движении. */
    static final class Trails extends Vis {
        final Setting type = add(Setting.mode("Type", 0, "End rod", "Flame", "Cloud", "Heart", "Note", "Soul", "Glow"));
        final Setting amount = add(Setting.num("Amount", 1, 6, 2, 1));
        Trails() { super("Trails", "Particles that follow you while you move"); }
        @Override public void tick(Minecraft mc) {
            var p = mc.player; if (p.getDeltaMovement().horizontalDistanceSqr() < 0.0004 && p.onGround()) return;
            ParticleOptions pt = switch (type.i()) { case 1 -> ParticleTypes.FLAME; case 2 -> ParticleTypes.CLOUD; case 3 -> ParticleTypes.HEART; case 4 -> ParticleTypes.NOTE; case 5 -> ParticleTypes.SOUL_FIRE_FLAME; case 6 -> ParticleTypes.GLOW; default -> ParticleTypes.END_ROD; };
            for (int i = 0; i < (int) amount.d(); i++) mc.level.addParticle(pt, p.getX() + (Util.RND.nextDouble() - 0.5) * 0.5, p.getY() + 0.1 + Util.RND.nextDouble() * 0.3, p.getZ() + (Util.RND.nextDouble() - 0.5) * 0.5, 0, 0.01, 0);
        }
    }

    /** Убирает дождь и грозу на клиенте. */
    static final class NoWeather extends Vis {
        NoWeather() { super("NoWeather", "Clear sky: no rain or thunder on your screen"); }
        @Override public void tick(Minecraft mc) { mc.level.setRainLevel(0f); mc.level.setThunderLevel(0f); }
    }
}
