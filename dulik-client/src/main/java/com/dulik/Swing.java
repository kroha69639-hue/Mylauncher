package com.dulik;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

/** Swing: размер меча (предмета) в руке, положение и вид замаха. Только картинка у тебя на экране. */
public final class Swing extends Module {
    final Setting size = add(Setting.num("Size", 0.4, 2.0, 1.0, 0.05));
    final Setting x = add(Setting.num("X", -0.6, 0.6, 0.0, 0.02));
    final Setting y = add(Setting.num("Y", -0.6, 0.6, 0.0, 0.02));
    final Setting z = add(Setting.num("Z", -0.8, 0.4, 0.0, 0.02));
    final Setting style = add(Setting.mode("Swing", 0, "Vanilla", "Chop", "Slash", "Poke", "Spin", "Smooth", "Down"));
    final Setting swell = add(Setting.bool("Grow on hit", false));
    final Setting tilt = add(Setting.num("Tilt", -45, 45, 0, 1));
    public Swing() { super("Swing", "Visuals", "Sword size, position and swing style (first person)"); }

    static Swing get() { Swing s = ModuleManager.get(Swing.class); return s != null && s.on ? s : null; }

    public static void place(PoseStack p, HumanoidArm arm) {
        Swing s = get(); if (s == null) return;
        int i = arm == HumanoidArm.RIGHT ? 1 : -1;
        p.translate((float) (s.x.d() * i), (float) s.y.d(), (float) s.z.d());
        if (s.tilt.d() != 0) p.mulPose(Axis.ZP.rotationDegrees((float) (s.tilt.d() * i)));
        float k = (float) s.size.d(); p.scale(k, k, k);
    }

    /** true — замах нарисован нами (ванильный отменяется). */
    public static boolean attack(PoseStack p, HumanoidArm arm, float sw) {
        Swing s = get(); if (s == null) return false;
        int i = arm == HumanoidArm.RIGHT ? 1 : -1; int st = s.style.i();
        if (s.swell.b() && sw > 0) { float g = 1 + 0.25f * Mth.sin(sw * (float) Math.PI); p.scale(g, g, g); }
        if (st == 0) return false;
        float a = Mth.sin(sw * (float) Math.PI), b = Mth.sin(Mth.sqrt(sw) * (float) Math.PI), e = (float) (1 - Math.pow(1 - sw, 3));
        switch (st) {
            case 1 -> { p.mulPose(Axis.YP.rotationDegrees(i * 40f)); p.mulPose(Axis.XP.rotationDegrees(-95f * a)); p.mulPose(Axis.YP.rotationDegrees(i * -40f)); p.translate(0, 0.05f * a, -0.1f * a); }
            case 2 -> { p.mulPose(Axis.YP.rotationDegrees(i * 50f)); p.mulPose(Axis.ZP.rotationDegrees(i * (-60f + 120f * e) * Mth.sin(sw * (float) Math.PI * 0.5f + 0.3f) * 0.9f)); p.mulPose(Axis.XP.rotationDegrees(-25f * a)); p.mulPose(Axis.YP.rotationDegrees(i * -50f)); }
            case 3 -> { p.translate(0, 0, -0.9f * a); p.mulPose(Axis.XP.rotationDegrees(-8f * a)); }
            case 4 -> { p.translate(0, 0, -0.15f * a); p.mulPose(Axis.ZP.rotationDegrees(360f * e * i)); }
            case 5 -> { p.translate(-0.12f * i * b, 0.05f * b, -0.2f * b); p.mulPose(Axis.XP.rotationDegrees(-55f * b)); p.mulPose(Axis.YP.rotationDegrees(i * -25f * b)); }
            default -> { p.translate(0, -0.25f * a, -0.35f * a); p.mulPose(Axis.XP.rotationDegrees(70f * a)); }
        }
        return true;
    }
}
