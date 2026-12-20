package com.actest;

import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;

public final class ModuleManager {
    public static final List<Module> ALL = new ArrayList<>();
    static {
        ALL.add(new Modules.KillAura()); ALL.add(new Modules.Criticals()); ALL.add(new Modules.Reach()); ALL.add(new Modules.AutoClicker());
        ALL.add(new Modules.Fly()); ALL.add(new Modules.Speed()); ALL.add(new Modules.Step()); ALL.add(new Modules.Sprint());
        ALL.add(new Modules.NoFall()); ALL.add(new Modules.Scaffold());
    }
    private ModuleManager() {}
    public static <T extends Module> T get(Class<T> c) { for (Module m : ALL) if (c.isInstance(m)) return c.cast(m); return null; }
    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) return;
        for (Module m : ALL) if (m.on) m.tick(mc);
    }
}
