package com.xphys;

import net.minecraft.server.MinecraftServer;

/** Пока идёт цунами или поток из ведра, выключаем превращение текущей воды в источники, иначе вода будет расти бесконечно. */
public final class Flow {
    private Flow() {}
    static int users = 0;

    static void run(MinecraftServer s, String value) {
        for (String name : new String[]{"water_source_conversion", "waterSourceConversion"}) {
            try {
                s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(), "gamerule " + name + " " + value);
            } catch (Exception ignored) {}
        }
    }

    public static void acquire(MinecraftServer s) { if (users++ == 0) run(s, "false"); }
    public static void release(MinecraftServer s) { if (users > 0 && --users == 0) run(s, "true"); }
}
