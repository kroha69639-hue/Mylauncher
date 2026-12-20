package com.dulik;

import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;

public final class ModuleManager {
    public static final List<Module> ALL = new ArrayList<>();
    static {
        // Combat
        ALL.add(new KillAura()); ALL.add(new Mods.TriggerBot()); ALL.add(new Mods.Criticals()); ALL.add(new Mods.AutoWeapon());
        // Movement
        ALL.add(new Mods.Sprint()); ALL.add(new Mods.Speed()); ALL.add(new Mods.Fly()); ALL.add(new Mods.Step()); ALL.add(new Mods.Spider()); ALL.add(new Mods.Jesus());
        // Player
        ALL.add(new Mods.NoFall()); ALL.add(new Mods.Scaffold()); ALL.add(new Mods.AutoRespawn()); ALL.add(new Mods.AntiAFK());
        // Misc
        ALL.add(new Mods.Nuker()); ALL.add(new Mods.AutoTool()); ALL.add(new Mods.Spinbot()); ALL.add(new Mods.Spammer());
        // Visuals
        ALL.add(new Patrick()); ALL.add(new Mods.Esp()); ALL.add(new Mods.Fullbright()); ALL.add(new Mods.HudMod()); ALL.add(new Mods.TargetHud()); ALL.add(new Mods.ArmorHud());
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
