package com.actest;

import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;

public final class ModuleManager {
    public static final List<Module> ALL = new ArrayList<>();
    static { ALL.add(new KillAura()); }
    private ModuleManager() {}
    public static void pre(Minecraft mc) {
        if (mc.player == null || mc.level == null) { SilentRot.active = false; return; }
        for (Module m : ALL) if (m.on) m.pre(mc);
    }
    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) return;
        for (Module m : ALL) if (m.on) m.tick(mc);
    }
}
