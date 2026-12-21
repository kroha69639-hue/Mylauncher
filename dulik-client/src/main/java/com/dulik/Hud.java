package com.dulik;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Рисует HUD: ватермарк, список модулей, координаты/скорость, TargetHUD, ArmorHUD. */
final class Hud {
    private Hud() {}

    static void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.screen instanceof DulikScreen) return;
        int acc = Theme.acc();
        Mods.HudMod hud = ModuleManager.get(Mods.HudMod.class);
        if (hud != null && hud.on) {
            if (hud.mark.b()) {
                String s = "Dulik Client | " + mc.getFps() + " fps";
                Draw.rr(g, 4, 4, Draw.tw(s) + 12, 15, 4, 0xCC0D0D11); g.fill(4, 8, 6, 15, acc);
                Draw.text(g, s, 10, 8, 0xFFE9E9F2);
            }
            if (hud.list.b()) {
                List<Module> act = new ArrayList<>();
                for (Module m : ModuleManager.ALL) if (m.on && m != hud) act.add(m);
                act.sort(Comparator.comparingInt((Module m) -> -Draw.tw(m.name)));
                int y = 4, w = mc.getWindow().getGuiScaledWidth();
                for (Module m : act) {
                    int tw = Draw.tw(m.name);
                    g.fill(w - tw - 10, y, w - 4, y + 12, 0xAA0D0D11); g.fill(w - 5, y, w - 3, y + 12, acc);
                    Draw.text(g, m.name, w - tw - 7, y + 2, acc); y += 12;
                }
            }
            if (hud.info.b()) {
                double bps = Math.hypot(mc.player.getX() - mc.player.xo, mc.player.getZ() - mc.player.zo) * 20;
                String s = String.format(Locale.ROOT, "x: %d  y: %d  z: %d   %.1f b/s", (int) mc.player.getX(), (int) mc.player.getY(), (int) mc.player.getZ(), bps);
                Draw.text(g, s, 6, mc.getWindow().getGuiScaledHeight() - 12, 0xFFE9E9F2);
            }
        }
        Mods.TargetHud th = ModuleManager.get(Mods.TargetHud.class);
        if (th != null && th.on) {
            Entity t = KillAura.current;
            if (t == null && Patrick.now() - Patrick.lastHitTick < 100 && mc.level != null) t = mc.level.getEntity(Patrick.lastHitId);
            if (t instanceof LivingEntity le && le.isAlive()) {
                int x = mc.getWindow().getGuiScaledWidth() / 2 + 20, y = mc.getWindow().getGuiScaledHeight() / 2 + 20, w = 110;
                Draw.rr(g, x, y, w, 30, 5, 0xCC0D0D11);
                String n = le.getName().getString(); if (n.length() > 14) n = n.substring(0, 14);
                Draw.text(g, n, x + 6, y + 4, 0xFFE9E9F2);
                float f = Math.max(0, Math.min(1, le.getHealth() / Math.max(1f, le.getMaxHealth())));
                g.fill(x + 6, y + 19, x + w - 6, y + 23, 0xFF24242E);
                g.fill(x + 6, y + 19, x + 6 + (int) ((w - 12) * f), y + 23, f > 0.5f ? 0xFF3DDC84 : f > 0.25f ? 0xFFFFB347 : 0xFFFF5470);
                String hp = String.format(Locale.ROOT, "%.1f", le.getHealth()); Draw.text(g, hp, x + w - 6 - Draw.tw(hp), y + 4, acc);
            }
        }
        Mods2.Keystrokes ks = ModuleManager.get(Mods2.Keystrokes.class); if (ks != null && ks.on) ks.draw(g, mc, acc);
        Mods2.Radar rd = ModuleManager.get(Mods2.Radar.class); if (rd != null && rd.on) rd.draw(g, mc, acc);
        Mods2.PotionHud ph = ModuleManager.get(Mods2.PotionHud.class); if (ph != null && ph.on) ph.draw(g, mc, acc);
        Mods2.Crosshair ch = ModuleManager.get(Mods2.Crosshair.class); if (ch != null && ch.on) ch.draw(g, mc, acc);
        Mods2.RotDebug rdb = ModuleManager.get(Mods2.RotDebug.class); if (rdb != null && rdb.on) rdb.draw(g, mc, acc);
        ChessMod.hud(g, mc, acc);
        Mods.ArmorHud ah = ModuleManager.get(Mods.ArmorHud.class);
        if (ah != null && ah.on) {
            EquipmentSlot[] sl = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
            int x = mc.getWindow().getGuiScaledWidth() / 2 + 94, y = mc.getWindow().getGuiScaledHeight() - 20;
            for (int i = 0; i < 4; i++) {
                ItemStack s = mc.player.getItemBySlot(sl[i]);
                if (s.isEmpty()) continue;
                g.renderItem(s, x + i * 18, y); g.renderItemDecorations(mc.font, s, x + i * 18, y);
            }
        }
    }
}
