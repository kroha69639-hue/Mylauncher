package com.dulik;

import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.server.level.ParticleStatus;

/**
 * FPS: оптимизация игры. Пресеты (Balanced / Max FPS / Potato) или ручная настройка.
 * Исходные настройки запоминаются при включении и возвращаются при выключении.
 */
final class Fps extends Module {
    final Setting preset = add(Setting.mode("Preset", 1, "Custom", "Balanced", "Max FPS", "Potato"));
    final Setting rd = add(Setting.num("Render distance", 2, 32, 10, 1));
    final Setting sim = add(Setting.num("Simulation distance", 5, 32, 8, 1));
    final Setting particles = add(Setting.mode("Particles", 1, "All", "Decreased", "Minimal"));
    final Setting clouds = add(Setting.mode("Clouds", 1, "Off", "Fast", "Fancy"));
    final Setting shadows = add(Setting.bool("Entity shadows", false));
    final Setting ao = add(Setting.bool("Smooth lighting", true));
    final Setting blend = add(Setting.num("Biome blend", 0, 7, 2, 1));
    final Setting ents = add(Setting.num("Entity distance", 0.5, 5, 1.0, 0.25));
    final Setting mips = add(Setting.num("Mipmaps", 0, 4, 2, 1));
    final Setting vsync = add(Setting.bool("VSync", false));

    // пресеты: rd, sim, particles, clouds, shadows, ao, blend, ents, mips
    private static final double[][] P = {
        {}, {10, 8, 1, 1, 0, 1, 2, 1.0, 2}, {6, 5, 2, 0, 0, 0, 0, 0.75, 0}, {4, 5, 2, 0, 0, 0, 0, 0.5, 0}};

    private int lastPreset = -1; private long sig; private boolean saved;
    private int oRd, oSim, oBlend, oMips; private double oEnts; private ParticleStatus oPart; private CloudStatus oCl; private boolean oSh, oAo, oVs;

    Fps() { super("FPS", "Visuals", "Optimization: presets or manual graphics tuning. Ask the AI: «подними фпс»"); }

    private void fill(int p) {
        double[] v = P[p]; if (v.length == 0) return;
        rd.val = v[0]; sim.val = v[1]; particles.idx = (int) v[2]; clouds.idx = (int) v[3]; shadows.on = v[4] > 0; ao.on = v[5] > 0; blend.val = v[6]; ents.val = v[7]; mips.val = v[8];
    }
    private long signature() {
        return Double.hashCode(rd.val) * 31L + Double.hashCode(sim.val) * 17 + particles.idx * 7 + clouds.idx * 13 + (shadows.on ? 3 : 0) + (ao.on ? 5 : 0) + Double.hashCode(blend.val) * 11 + Double.hashCode(ents.val) * 19 + Double.hashCode(mips.val) * 23 + (vsync.on ? 29 : 0);
    }

    @Override protected void onEnable(Minecraft mc) {
        var o = mc.options;
        oRd = o.renderDistance().get(); oSim = o.simulationDistance().get(); oPart = o.particles().get(); oCl = o.cloudStatus().get(); oSh = o.entityShadows().get(); oAo = o.ambientOcclusion().get();
        oBlend = o.biomeBlendRadius().get(); oEnts = o.entityDistanceScaling().get(); oMips = o.mipmapLevels().get(); oVs = o.enableVsync().get(); saved = true;
        lastPreset = -1; sig = 0;
    }
    @Override protected void onDisable(Minecraft mc) {
        if (!saved) return; var o = mc.options;
        set(o.renderDistance(), oRd); set(o.simulationDistance(), oSim); set(o.particles(), oPart); set(o.cloudStatus(), oCl); set(o.entityShadows(), oSh); set(o.ambientOcclusion(), oAo);
        set(o.biomeBlendRadius(), oBlend); set(o.entityDistanceScaling(), oEnts); set(o.mipmapLevels(), oMips); set(o.enableVsync(), oVs); saved = false; o.save();
    }
    private static <T> void set(OptionInstance<T> oi, T v) { try { if (!oi.get().equals(v)) oi.set(v); } catch (Throwable ignored) {} }

    @Override public void tick(Minecraft mc) {
        if (mc.options == null) return;
        if (preset.i() != lastPreset) { lastPreset = preset.i(); fill(lastPreset); sig = 0; }
        long s = signature(); if (s == sig) return;
        // ручная правка при выбранном пресете -> Custom
        if (sig != 0 && preset.i() != 0) { preset.idx = 0; lastPreset = 0; }
        sig = s; var o = mc.options;
        set(o.renderDistance(), (int) rd.val); set(o.simulationDistance(), (int) sim.val);
        set(o.particles(), ParticleStatus.values()[particles.idx]); set(o.cloudStatus(), new CloudStatus[]{CloudStatus.OFF, CloudStatus.FAST, CloudStatus.FANCY}[clouds.idx]);
        set(o.entityShadows(), shadows.on); set(o.ambientOcclusion(), ao.on); set(o.biomeBlendRadius(), (int) blend.val);
        set(o.entityDistanceScaling(), ents.val); set(o.mipmapLevels(), (int) mips.val); set(o.enableVsync(), vsync.on);
        o.save();
    }
}
