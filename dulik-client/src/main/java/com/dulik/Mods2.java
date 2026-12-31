package com.dulik;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

/** Вторая пачка базовых функций: боевые, движение, игрок, прочее и визуалы. */
final class Mods2 {
    private Mods2() {}

    // =================================================================== COMBAT
    static final class Velocity extends Module {
        final Setting h = add(Setting.num("Horizontal %", 0, 100, 0, 5));
        final Setting v = add(Setting.num("Vertical %", 0, 100, 100, 5));
        private boolean done;
        Velocity() { super("Velocity", "Combat", "Reduces knockback after you are hit"); }
        @Override public void pre(Minecraft mc) {
            LocalPlayer p = mc.player;
            if (p.hurtTime == 0) { done = false; return; }
            if (!done && p.hurtTime >= p.hurtDuration - 1) {
                Vec3 m = p.getDeltaMovement();
                p.setDeltaMovement(m.x * h.d() / 100.0, m.y * v.d() / 100.0, m.z * h.d() / 100.0);
                done = true;
            }
        }
    }

    static final class AutoClicker extends Module {
        final Setting cps = add(Setting.num("CPS", 1, 20, 10, 1));
        final Setting jit = add(Setting.num("Jitter %", 0, 50, 20, 5));
        private double acc;
        AutoClicker() { super("AutoClicker", "Combat", "Attacks while you hold the attack button"); }
        @Override public void tick(Minecraft mc) {
            LocalPlayer p = mc.player;
            if (mc.screen != null || !mc.options.keyAttack.isDown() || p.isUsingItem()) { acc = 0; return; }
            acc += cps.d() * (1 + (Util.RND.nextDouble() - 0.5) * jit.d() / 50.0) / 20.0;
            if (acc < 1) return; acc -= 1;
            if (mc.hitResult instanceof EntityHitResult er) {
                mc.gameMode.attack(p, er.getEntity()); p.swing(InteractionHand.MAIN_HAND); Patrick.hit(er.getEntity());
            }
        }
    }

    static final class Reach extends Module {
        final Setting dist = add(Setting.num("Distance", 3, 6, 3.6, 0.1));
        Reach() { super("Reach", "Combat", "Longer attack distance (client side)"); }
        @Override public void pre(Minecraft mc) {
            AttributeInstance a = mc.player.getAttribute(Attributes.ENTITY_INTERACTION_RANGE);
            if (a != null && Math.abs(a.getBaseValue() - dist.d()) > 1e-6) a.setBaseValue(dist.d());
        }
        @Override protected void onDisable(Minecraft mc) {
            if (mc.player == null) return;
            AttributeInstance a = mc.player.getAttribute(Attributes.ENTITY_INTERACTION_RANGE);
            if (a != null) a.setBaseValue(3.0);
        }
    }

    static final class AutoTotem extends Module {
        final Setting delay = add(Setting.num("Delay (ticks)", 0, 10, 2, 1));
        private int wait;
        AutoTotem() { super("AutoTotem", "Combat", "Keeps a totem of undying in your off hand"); }
        @Override public void tick(Minecraft mc) {
            LocalPlayer p = mc.player;
            if (wait > 0) { wait--; return; }
            if (p.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) return;
            for (int i = 9; i <= 44; i++) {
                if (p.inventoryMenu.getSlot(i).getItem().is(Items.TOTEM_OF_UNDYING)) {
                    mc.gameMode.handleInventoryMouseClick(p.inventoryMenu.containerId, i, 40, ClickType.SWAP, p);
                    wait = (int) delay.d() + 1; return;
                }
            }
        }
    }

    // =================================================================== MOVEMENT
    static final class HighJump extends Module {
        final Setting mode = add(Setting.mode("Mode", 1, "Multiplier", "Level", "Split"));
        final Setting mul = add(Setting.num("Multiplier", 1, 3, 1.6, 0.1));
        final Setting lvl = add(Setting.num("Jump boost level", 1, 5, 2, 1));
        final Setting gap = add(Setting.num("Split gap", 3, 12, 6, 1));
        final Setting parts = add(Setting.num("Split pulses", 2, 5, 3, 1));
        final Setting jit = add(Setting.num("Jitter %", 0, 5, 1, 1));
        final Setting nofall = add(Setting.bool("No fall damage", true));
        final Setting safe = add(Setting.num("Safe height", 1, 3, 2, 0.5));
        private int pulses, since; private boolean armed, spoofing;
        @Override protected void onDisable(Minecraft mc) { if (spoofing) { SilentRot.spoofGround = false; spoofing = false; } }
        HighJump() { super("HighJump", "Movement", "Jump higher. Level = same velocity as the Jump Boost potion effect, Split = several vanilla-size pulses"); }
        @Override public void pre(Minecraft mc) {
            LocalPlayer p = mc.player; if (mc.screen != null || p.isInWater()) return;
            Vec3 m = p.getDeltaMovement(); double j = 1 + (Util.RND.nextDouble() * 2 - 1) * jit.d() / 100.0;
            boolean jump = mc.options.keyJump.isDown();
            // без урона от падения после высокого прыжка: пока падение выше безопасной высоты, серверу уходит onGround=true; у земли флаг снимается сам
            if (nofall.b() && !p.onGround() && p.fallDistance > safe.d() && !p.isFallFlying()) { SilentRot.spoofGround = true; spoofing = true; }
            else if (spoofing) { SilentRot.spoofGround = false; spoofing = false; }
            if (p.onGround()) { pulses = 0; since = 0; armed = true; }
            switch (mode.i()) {
                case 0 -> { if (jump && p.onGround()) p.setDeltaMovement(m.x, 0.42 * mul.d() * j, m.z); }
                case 1 -> { if (jump && p.onGround()) p.setDeltaMovement(m.x, (0.42 + 0.1 * lvl.d()) * j, m.z); }   // скорость как у эффекта «Прыгучесть» N уровня
                default -> { // Split: серия обычных толчков 0.42 в воздухе у апекса, с паузой
                    since++;
                    if (jump && p.onGround()) { p.setDeltaMovement(m.x, 0.42 * j, m.z); pulses = 1; since = 0; }
                    else if (jump && !p.onGround() && armed && pulses > 0 && pulses < (int) parts.d() && m.y <= 0.05 && since >= (int) gap.d()) { p.setDeltaMovement(m.x, 0.42 * j * (1 - 0.06 * pulses), m.z); pulses++; since = 0; }
                }
            }
        }
    }

    static final class Glide extends Module {
        final Setting fall = add(Setting.num("Fall speed", 0.02, 0.3, 0.08, 0.01));
        Glide() { super("Glide", "Movement", "Fall slowly"); }
        @Override public void pre(Minecraft mc) {
            LocalPlayer p = mc.player; Vec3 m = p.getDeltaMovement();
            if (!p.onGround() && m.y < -fall.d() && !p.isInWater() && !p.isFallFlying()) { p.setDeltaMovement(m.x, -fall.d(), m.z); p.fallDistance = 0; }
        }
    }

    static final class AutoWalk extends Module {
        AutoWalk() { super("AutoWalk", "Movement", "Holds the forward key for you"); }
        @Override public void tick(Minecraft mc) { if (mc.screen == null) mc.options.keyUp.setDown(true); }
        @Override protected void onDisable(Minecraft mc) { mc.options.keyUp.setDown(false); }
    }

    static final class Sneak extends Module {
        Sneak() { super("Sneak", "Movement", "Always sneak"); }
        @Override public void tick(Minecraft mc) { if (mc.screen == null) mc.options.keyShift.setDown(true); }
        @Override protected void onDisable(Minecraft mc) { mc.options.keyShift.setDown(false); }
    }

    // =================================================================== PLAYER
    static final class AutoEat extends Module {
        final Setting thr = add(Setting.num("Eat below", 6, 19, 14, 1));
        private boolean eating; private int prev = -1;
        AutoEat() { super("AutoEat", "Player", "Eats food from your hotbar when hungry"); }
        @Override protected void onDisable(Minecraft mc) { stop(mc); }
        private void stop(Minecraft mc) {
            if (!eating) return; eating = false; mc.options.keyUse.setDown(false);
            if (mc.player != null && prev >= 0) mc.player.getInventory().setSelectedSlot(prev); prev = -1;
        }
        @Override public void tick(Minecraft mc) {
            LocalPlayer p = mc.player;
            if (mc.screen != null) { stop(mc); return; }
            int food = p.getFoodData().getFoodLevel();
            if (eating && food > thr.d()) { stop(mc); return; }
            if (food > thr.d()) return;
            int slot = -1;
            for (int i = 0; i < 9; i++) { ItemStack s = p.getInventory().getItem(i); if (s.has(DataComponents.FOOD) && !s.is(Items.GOLDEN_APPLE) && !s.is(Items.ENCHANTED_GOLDEN_APPLE)) { slot = i; break; } }
            if (slot < 0) { stop(mc); return; }
            if (!eating) { prev = p.getInventory().getSelectedSlot(); eating = true; }
            p.getInventory().setSelectedSlot(slot); mc.options.keyUse.setDown(true);
        }
    }

    static final class AutoArmor extends Module {
        final Setting delay = add(Setting.num("Delay (ticks)", 0, 10, 3, 1));
        private int wait;
        AutoArmor() { super("AutoArmor", "Player", "Wears armor from your inventory into empty slots"); }
        @Override public void tick(Minecraft mc) {
            LocalPlayer p = mc.player;
            if (wait > 0) { wait--; return; }
            for (int i = 9; i <= 44; i++) {
                ItemStack s = p.inventoryMenu.getSlot(i).getItem();
                Equippable eq = s.get(DataComponents.EQUIPPABLE);
                if (eq == null || eq.slot().getType() != EquipmentSlot.Type.HUMANOID_ARMOR) continue;
                if (!p.getItemBySlot(eq.slot()).isEmpty()) continue;
                mc.gameMode.handleInventoryMouseClick(p.inventoryMenu.containerId, i, 0, ClickType.QUICK_MOVE, p);
                wait = (int) delay.d() + 1; return;
            }
        }
    }

    // =================================================================== MISC
    static final class Panic extends Module {
        Panic() { super("Panic", "Misc", "Turns every module off at once"); }
        @Override public void tick(Minecraft mc) {
            for (Module m : ModuleManager.ALL) if (m != this && m.on) m.setOn(false);
            setOn(false);
        }
    }

    // =================================================================== VISUALS
    static final class Zoom extends Module {
        final Setting fov = add(Setting.num("FOV", 15, 60, 30, 1));
        private int prev = 70;
        Zoom() { super("Zoom", "Visuals", "Zooms the camera in"); }
        @Override protected void onEnable(Minecraft mc) { prev = mc.options.fov().get(); }
        @Override public void tick(Minecraft mc) { mc.options.fov().set((int) fov.d()); }
        @Override protected void onDisable(Minecraft mc) { mc.options.fov().set(prev); }
    }

    static final class NoBob extends Module {
        private boolean prev = true;
        NoBob() { super("NoBob", "Visuals", "Turns off view bobbing"); }
        @Override protected void onEnable(Minecraft mc) { prev = mc.options.bobView().get(); mc.options.bobView().set(false); }
        @Override protected void onDisable(Minecraft mc) { mc.options.bobView().set(prev); }
    }

    static final class Keystrokes extends Module {
        Keystrokes() { super("Keystrokes", "Visuals", "Shows pressed movement keys"); }
        void draw(GuiGraphics g, Minecraft mc, int acc) {
            int x = 8, y = mc.getWindow().getGuiScaledHeight() - 80, s = 18;
            key(g, "W", x + s + 2, y, s, mc.options.keyUp.isDown(), acc);
            key(g, "A", x, y + s + 2, s, mc.options.keyLeft.isDown(), acc);
            key(g, "S", x + s + 2, y + s + 2, s, mc.options.keyDown.isDown(), acc);
            key(g, "D", x + 2 * (s + 2), y + s + 2, s, mc.options.keyRight.isDown(), acc);
            int w = 3 * s + 4; boolean j = mc.options.keyJump.isDown();
            Draw.rr(g, x, y + 2 * (s + 2), w, 10, 3, j ? acc : 0xCC0D0D11);
        }
        private static void key(GuiGraphics g, String t, int x, int y, int s, boolean down, int acc) {
            Draw.rr(g, x, y, s, s, 4, down ? acc : 0xCC0D0D11);
            Draw.text(g, t, x + s / 2 - Draw.tw(t) / 2, y + 5, down ? 0xFF0A0A0E : 0xFFE9E9F2);
        }
    }

    static final class Radar extends Module {
        final Setting range = add(Setting.num("Range", 16, 100, 50, 2));
        final Setting size = add(Setting.num("Size", 50, 120, 80, 5));
        Radar() { super("Radar", "Visuals", "Mini map of nearby players"); }
        void draw(GuiGraphics g, Minecraft mc, int acc) {
            int sz = (int) size.d(), x = mc.getWindow().getGuiScaledWidth() - sz - 6, y = mc.getWindow().getGuiScaledHeight() - sz - 6, c = sz / 2;
            Draw.rr(g, x, y, sz, sz, 6, 0xAA0D0D11);
            g.fill(x + c, y + 4, x + c + 1, y + sz - 4, 0x33FFFFFF); g.fill(x + 4, y + c, x + sz - 4, y + c + 1, 0x33FFFFFF);
            LocalPlayer p = mc.player; double yaw = Math.toRadians(p.getYRot()), sn = Math.sin(yaw), cs = Math.cos(yaw), sc = (c - 4) / range.d();
            for (Entity e : mc.level.entitiesForRendering()) {
                if (!(e instanceof Player) || e == p || e.getId() < 0) continue;
                double dx = e.getX() - p.getX(), dz = e.getZ() - p.getZ();
                double rx = -(dx * cs + dz * sn), ry = -(-dx * sn + dz * cs);
                double px = rx * sc, py = ry * sc, d = Math.hypot(px, py), max = c - 4;
                if (d > max) { px = px / d * max; py = py / d * max; }
                int ex = x + c + (int) px, ey = y + c + (int) py;
                g.fill(ex - 1, ey - 1, ex + 2, ey + 2, 0xFFFF5470);
            }
            g.fill(x + c - 1, y + c - 1, x + c + 2, y + c + 2, acc);
        }
    }

    static final class PotionHud extends Module {
        PotionHud() { super("PotionHUD", "Visuals", "Lists your active effects"); }
        void draw(GuiGraphics g, Minecraft mc, int acc) {
            int y = 30;
            for (MobEffectInstance e : mc.player.getActiveEffects()) {
                int sec = e.getDuration() / 20;
                String s = String.format(Locale.ROOT, "%s %d  %d:%02d", e.getEffect().value().getDisplayName().getString(), e.getAmplifier() + 1, sec / 60, sec % 60);
                Draw.rr(g, 4, y, Draw.tw(s) + 10, 13, 3, 0xAA0D0D11); g.fill(4, y + 2, 6, y + 11, acc);
                Draw.text(g, s, 10, y + 2, 0xFFE9E9F2); y += 15;
            }
        }
    }

    static final class Crosshair extends Module {
        final Setting len = add(Setting.num("Length", 2, 10, 4, 1));
        final Setting gap = add(Setting.num("Gap", 0, 8, 3, 1));
        Crosshair() { super("Crosshair", "Visuals", "Custom crosshair in the theme color"); }
        void draw(GuiGraphics g, Minecraft mc, int acc) {
            int cx = mc.getWindow().getGuiScaledWidth() / 2, cy = mc.getWindow().getGuiScaledHeight() / 2, l = (int) len.d(), gp = (int) gap.d() + (Util.moving(mc) ? 2 : 0);
            g.fill(cx - gp - l, cy, cx - gp, cy + 1, acc); g.fill(cx + gp + 1, cy, cx + gp + l + 1, cy + 1, acc);
            g.fill(cx, cy - gp - l, cx + 1, cy - gp, acc); g.fill(cx, cy + gp + 1, cx + 1, cy + gp + l + 1, acc);
        }
    }

    static final class RotDebug extends Module {
        RotDebug() { super("RotDebug", "Visuals", "Shows the rotation numbers that the server receives"); }
        void draw(GuiGraphics g, Minecraft mc, int acc) {
            int w = 150, x = mc.getWindow().getGuiScaledWidth() - w - 6, y = mc.getWindow().getGuiScaledHeight() / 2 - 40;
            Draw.rr(g, x, y, w, 76, 5, 0xAA0D0D11);
            Draw.text(g, "Rotation sent to server", x + 8, y + 5, acc);
            String[] l = {
                String.format(Locale.ROOT, "yaw %.2f   pitch %.2f", RotStats.dy, RotStats.dp),
                String.format(Locale.ROOT, "accel %.2f", RotStats.acc),
                String.format(Locale.ROOT, "mouse-grid error %.3f", RotStats.gridErr),
                String.format(Locale.ROOT, "spread (20 ticks) %.2f", RotStats.std),
                String.format(Locale.ROOT, "snaps over 35 deg: %d", RotStats.snaps)};
            for (int i = 0; i < l.length; i++) {
                int c = (i == 2 && RotStats.gridErr > 0.02f) ? 0xFFFF5470 : 0xFFE9E9F2;
                Draw.text(g, l[i], x + 8, y + 19 + i * 11, c);
            }
        }
    }
}
