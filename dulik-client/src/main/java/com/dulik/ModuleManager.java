package com.dulik;

import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;

public final class ModuleManager {
    public static final List<Module> ALL = new ArrayList<>();
    static {
        // Combat
        ALL.add(new KillAura()); ALL.add(new Mods.TriggerBot()); ALL.add(new Mods.Criticals()); ALL.add(new Mods.AutoWeapon());
        ALL.add(new Mods2.Velocity()); ALL.add(new Mods2.AutoClicker()); ALL.add(new Mods2.Reach()); ALL.add(new Mods2.AutoTotem());
        // Movement
        ALL.add(new Mods.Sprint()); ALL.add(new Mods.Speed()); ALL.add(new Mods.Fly()); ALL.add(new Mods.Step()); ALL.add(new Mods.Spider()); ALL.add(new Mods.Jesus()); ALL.add(new Mods.NoClip());
        ALL.add(new Mods2.HighJump()); ALL.add(new Mods2.Glide()); ALL.add(new Mods2.AutoWalk()); ALL.add(new Mods2.Sneak());
        // Player
        ALL.add(new Mods.NoFall()); ALL.add(new Mods.Scaffold()); ALL.add(new Mods.AutoRespawn()); ALL.add(new Mods.AntiAFK());
        ALL.add(new Mods2.AutoEat()); ALL.add(new Mods2.AutoArmor());
        // Misc
        ALL.add(new Mods.Nuker()); ALL.add(new Mods.AutoTool()); ALL.add(new Mods.Spinbot()); ALL.add(new Mods.Spammer()); ALL.add(new Mods2.Panic());
        // Visuals
        ALL.add(new Patrick()); ALL.add(new Esp()); ALL.add(new Mods.Fullbright()); ALL.add(new Mods.HudMod()); ALL.add(new Mods.TargetHud()); ALL.add(new Mods.ArmorHud());
        ALL.add(new Mods2.Zoom()); ALL.add(new Mods2.NoBob()); ALL.add(new Mods2.Keystrokes()); ALL.add(new Mods2.Radar()); ALL.add(new Mods2.PotionHud()); ALL.add(new Winter()); ALL.add(new Target()); ALL.add(new Swing()); ALL.add(new Mods2.Crosshair()); ALL.add(new Mods2.RotDebug()); ALL.add(new ChessMod()); ALL.add(new BotMod()); ALL.add(new Fps()); ALL.add(new Vis.Tracers()); ALL.add(new Vis.StorageESP()); ALL.add(new Vis.Breadcrumbs()); ALL.add(new Vis.JumpCircles()); ALL.add(new Vis.DamageNumbers()); ALL.add(new Vis.HitParticles()); ALL.add(new Vis.Trails()); ALL.add(new Vis.NoWeather());
    }
    private ModuleManager() {}

    @SuppressWarnings("unchecked")
    static <T extends Module> T get(Class<T> c) { for (Module m : ALL) if (c.isInstance(m)) return (T) m; return null; }

    public static void pre(Minecraft mc) {
        if (mc.player == null || mc.level == null) { SilentRot.active = false; SilentRot.spoofGround = false; return; }
        for (Module m : ALL) if (m.on) m.pre(mc);
    }
    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) return;
        for (Module m : ALL) if (m.on) m.tick(mc);
    }
}
