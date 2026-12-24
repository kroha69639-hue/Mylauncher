package com.dulik;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** Target: маркер на цели (ромбик, квадрат, круг, ...). Выбор цвета, формы, размера. */
final class Target extends Module {
    final Setting shape = add(Setting.mode("Shape", 0, "Diamond", "Square", "Circle", "Triangle", "Cross", "Ring", "Star", "Hexagon"));
    final Setting color = add(Setting.mode("Color", 0, Overlay.COLORS));
    final Setting size = add(Setting.num("Size", 4, 48, 14, 1));
    final Setting who = add(Setting.mode("Who", 0, "KillAura target", "All players"));
    final Setting place = add(Setting.mode("Place", 0, "Chest", "Above head", "Feet"));
    final Setting scale = add(Setting.bool("Scale with distance", true));
    final Setting fill = add(Setting.bool("Fill", true));
    final Setting outline = add(Setting.bool("Outline", true));
    final Setting spin = add(Setting.bool("Spin", false));
    final Setting pulse = add(Setting.bool("Pulse", true));
    Target() { super("Target", "Visuals", "Marker on the target: diamond, square, circle and others"); }

    void draw(GuiGraphics g, Minecraft mc, int acc) {
        Overlay.Cam c = Overlay.cam(g); if (c == null) return;
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        g.pose().pushMatrix(); g.pose().scale(1f / c.s, 1f / c.s);
        if (who.i() == 1) { int n = 0; for (Entity e : mc.level.entitiesForRendering()) if (e instanceof Player && e != mc.player && e.isAlive() && e.distanceToSqr(mc.player) < 64 * 64) mark(g, c, e, pt, acc, n++); }
        else {
            Entity t = KillAura.current;
            if (t == null && Patrick.now() - Patrick.lastHitTick < 60 && mc.level != null) t = mc.level.getEntity(Patrick.lastHitId);
            if (t instanceof LivingEntity && t.isAlive()) mark(g, c, t, pt, acc, 0);
        }
        g.pose().popMatrix();
    }

    private void mark(GuiGraphics g, Overlay.Cam c, Entity e, float pt, int acc, int n) {
        double ix = e.xo + (e.getX() - e.xo) * pt, iy = e.yo + (e.getY() - e.yo) * pt, iz = e.zo + (e.getZ() - e.zo) * pt;
        double h = e.getBbHeight(), y = place.i() == 1 ? iy + h + 0.35 : place.i() == 2 ? iy + 0.15 : iy + h * 0.62;
        double[] q = c.p(ix, y, iz); if (q == null) return;
        double tm = System.currentTimeMillis() / 1000.0, dist = q[2];
        double r = size.d() * c.s * 0.5 * (scale.b() ? Math.max(0.35, Math.min(2.2, 6.0 / Math.max(2.0, dist))) : 1) * (pulse.b() ? 1 + 0.08 * Math.sin(tm * 4) : 1);
        double rot = spin.b() ? tm * 2.2 : 0; int col = Overlay.color(color.i(), acc, n * 0.13);
        double bob = place.i() == 1 ? Math.sin(tm * 3) * r * 0.12 : 0; double cx = q[0], cy = q[1] + bob;
        switch (shape.i()) {
            case 0 -> poly(g, cx, cy, r * 0.8, r, 4, rot, col);
            case 1 -> poly(g, cx, cy, r * 0.85, r * 0.85, 4, Math.PI / 4 + rot, col);
            case 2 -> { if (fill.b()) Draw.discPx(g, cx, cy, r, Draw.mulA(col, 0.55)); if (outline.b()) ring(g, cx, cy, r, Math.max(1.5, r * 0.14), col); }
            case 3 -> poly(g, cx, cy, r, r, 3, -Math.PI / 2 + rot + Math.PI, col);
            case 4 -> { double w = r * 0.28; double[][] arms = {{0, 0}, {Math.PI / 2, 0}}; for (double[] a : arms) { double an = a[0] + rot; double dx = Math.cos(an) * r, dy = Math.sin(an) * r, nx = -Math.sin(an) * w, ny = Math.cos(an) * w; Draw.polyAA(g, new double[]{cx - dx + nx, cx + dx + nx, cx + dx - nx, cx - dx - nx}, new double[]{cy - dy + ny, cy + dy + ny, cy + dy - ny, cy - dy - ny}, col); } }
            case 5 -> { ring(g, cx, cy, r, Math.max(2, r * 0.22), col); }
            case 6 -> { double[] px = new double[10], py = new double[10]; for (int i = 0; i < 10; i++) { double a = -Math.PI / 2 + rot + i * Math.PI / 5, rr = i % 2 == 0 ? r : r * 0.45; px[i] = cx + Math.cos(a) * rr; py[i] = cy + Math.sin(a) * rr; } if (fill.b()) Draw.polyAA(g, px, py, Draw.mulA(col, 0.6)); if (outline.b()) Overlay.strokePoly(g, px, py, Math.max(1.5, r * 0.12), col); }
            default -> poly(g, cx, cy, r, r, 6, rot, col);
        }
    }

    private void poly(GuiGraphics g, double cx, double cy, double rx, double ry, int sides, double rot, int col) {
        double[] px = new double[sides], py = new double[sides];
        for (int i = 0; i < sides; i++) { double a = -Math.PI / 2 + rot + i * 2 * Math.PI / sides; px[i] = cx + Math.cos(a) * rx; py[i] = cy + Math.sin(a) * ry; }
        if (fill.b()) Draw.polyAA(g, px, py, Draw.mulA(col, 0.55));
        if (outline.b() || !fill.b()) Overlay.strokePoly(g, px, py, Math.max(1.5, Math.min(rx, ry) * 0.14), col);
    }
    private void ring(GuiGraphics g, double cx, double cy, double r, double th, int col) {
        int n = 40; double[] px = new double[n], py = new double[n];
        for (int i = 0; i < n; i++) { double a = i * 2 * Math.PI / n; px[i] = cx + Math.cos(a) * (r - th / 2); py[i] = cy + Math.sin(a) * (r - th / 2); }
        Overlay.strokePoly(g, px, py, th, col);
    }
}
