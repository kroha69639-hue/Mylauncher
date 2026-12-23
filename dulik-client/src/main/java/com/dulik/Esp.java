package com.dulik;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;

/** ESP: рисуется поверх экрана по своей проекции (рамка, уголки, заливка, здоровье, ник). Цвет выбирается. */
final class Esp extends Module {
    final Setting style = add(Setting.mode("Style", 0, "Box", "Corners", "Box + fill"));
    final Setting color = add(Setting.mode("Color", 0, Overlay.COLORS));
    final Setting pl = add(Setting.bool("Players", true));
    final Setting mobs = add(Setting.bool("Mobs", false));
    final Setting items = add(Setting.bool("Items", false));
    final Setting names = add(Setting.bool("Names", true));
    final Setting health = add(Setting.bool("Health bar", true));
    final Setting dist = add(Setting.bool("Distance", false));
    final Setting thick = add(Setting.num("Thickness", 1, 4, 1.5, 0.5));
    final Setting range = add(Setting.num("Range", 16, 128, 64, 8));
    Esp() { super("ESP", "Visuals", "Boxes around entities through walls, choose color and style"); }

    void draw(GuiGraphics g, Minecraft mc, int acc) {
        Overlay.Cam c = Overlay.cam(g); if (c == null) return;
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false); double r2 = range.d() * range.d();
        int th = Math.max(1, (int) Math.round(thick.d() * c.s * 0.8)), n = 0;
        g.pose().pushMatrix(); g.pose().scale(1f / c.s, 1f / c.s);
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e == mc.player || e.getId() < 0 || e.isRemoved() || e.isInvisible() && !(e instanceof Player)) continue;
            boolean want = e instanceof Player ? pl.b() : e instanceof ItemEntity ? items.b() : e instanceof LivingEntity && mobs.b();
            if (!want || e.distanceToSqr(mc.player) > r2) continue;
            double[] b = Overlay.box(c, e, pt); if (b == null) continue;
            int x0 = (int) Math.round(b[0]), y0 = (int) Math.round(b[1]), x1 = (int) Math.round(b[2]), y1 = (int) Math.round(b[3]);
            if (x1 < 0 || y1 < 0 || x0 > c.W || y0 > c.H || x1 - x0 > c.W * 3) continue;
            int col = Overlay.color(color.i(), acc, n++ * 0.13);
            if (style.i() == 2) g.fill(x0, y0, x1, y1, Draw.mulA(col, 0.18));
            if (style.i() == 1) Overlay.corners(g, x0, y0, x1, y1, th, col); else Overlay.frame(g, x0, y0, x1, y1, th, col);
            if (health.b() && e instanceof LivingEntity le) {
                float f = Math.max(0, Math.min(1, le.getHealth() / Math.max(1f, le.getMaxHealth())));
                int bw = Math.max(2, c.s), bx = x0 - bw * 2 - th, h = y1 - y0;
                g.fill(bx - 1, y0 - 1, bx + bw + 1, y1 + 1, 0xAA000000);
                g.fill(bx, y1 - (int) (h * f), bx + bw, y1, f > 0.5f ? 0xFF3DDC84 : f > 0.25f ? 0xFFFFB347 : 0xFFFF5470);
            }
            String label = (names.b() ? e.getName().getString() : "") + (dist.b() ? (names.b() ? " " : "") + (int) Math.sqrt(e.distanceToSqr(mc.player)) + "m" : "");
            if (!label.isEmpty()) {
                g.pose().pushMatrix(); float k = (float) c.s; g.pose().scale(k, k);
                int tw = Draw.tw(label), tx = (int) ((x0 + x1) / 2.0 / c.s) - tw / 2, ty = (int) (y0 / (double) c.s) - 11;
                g.fill(tx - 2, ty - 1, tx + tw + 2, ty + 9, 0x88000000); Draw.text(g, label, tx, ty, 0xFFFFFFFF);
                g.pose().popMatrix();
            }
        }
        g.pose().popMatrix();
    }
}
