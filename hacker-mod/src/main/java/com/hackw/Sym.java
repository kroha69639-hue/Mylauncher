package com.hackw;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;

import java.util.*;

/** Floating green text (text_display entities) summoned through vanilla commands. */
final class Sym {
    static final Random R = new Random();
    static final String CH = "01ABCDEF#$%&@+<>/|{}[]=*ΩΣΔπ░▒▓█アイウエオカキクケコサシスセソ";
    /** uuid -> tick when it must be removed (Integer.MAX_VALUE = manual) */
    static final Map<UUID, Integer> live = new HashMap<>();

    static String rnd(int n) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) b.append(CH.charAt(R.nextInt(CH.length())));
        return b.toString();
    }

    static String esc(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
    }

    private static String uuidNbt(UUID u) {
        long m = u.getMostSignificantBits(), l = u.getLeastSignificantBits();
        return "[I;" + (int) (m >> 32) + "," + (int) m + "," + (int) (l >> 32) + "," + (int) l + "]";
    }

    static void cmd(ServerLevel level, String c) {
        MinecraftServer s = level.getServer();
        try {
            s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withLevel(level).withSuppressedOutput(), c);
        } catch (Exception e) {
            HackerWorld.LOG.warn("cmd failed: " + c, e);
        }
    }

    /** billboard text; life in ticks (0 = manual removal). */
    static UUID spawn(ServerLevel level, double x, double y, double z, String text, float scale, int life, String color) {
        UUID id = UUID.randomUUID();
        live.put(id, life <= 0 ? Integer.MAX_VALUE : level.getServer().getTickCount() + life);
        String nbt = String.format(Locale.ROOT,
            "{UUID:%s,Tags:[\"hw_sym\"],billboard:\"center\",background:0,shadow:0b,see_through:0b,line_width:600,view_range:4.0f,"
                + "alignment:\"center\",brightness:{block:15,sky:15},text:{text:\"%s\",color:\"%s\"},"
                + "transformation:{left_rotation:[0.0f,0.0f,0.0f,1.0f],right_rotation:[0.0f,0.0f,0.0f,1.0f],scale:[%.2ff,%.2ff,%.2ff],translation:[0.0f,0.0f,0.0f]}}",
            uuidNbt(id), esc(text), color, scale, scale, scale);
        cmd(level, String.format(Locale.ROOT, "summon text_display %.2f %.2f %.2f %s", x, y, z, nbt));
        return id;
    }

    /** fixed (non-billboard) screen facing yaw. */
    static UUID screen(ServerLevel level, double x, double y, double z, float yaw, String text, float scale) {
        UUID id = UUID.randomUUID();
        live.put(id, Integer.MAX_VALUE);
        String nbt = String.format(Locale.ROOT,
            "{UUID:%s,Tags:[\"hw_sym\"],billboard:\"fixed\",Rotation:[%.1ff,0.0f],background:-16777216,shadow:0b,see_through:0b,line_width:400,view_range:4.0f,"
                + "alignment:\"left\",brightness:{block:15,sky:15},text:{text:\"%s\",color:\"#00ff41\"},"
                + "transformation:{left_rotation:[0.0f,0.0f,0.0f,1.0f],right_rotation:[0.0f,0.0f,0.0f,1.0f],scale:[%.2ff,%.2ff,%.2ff],translation:[0.0f,0.0f,0.0f]}}",
            uuidNbt(id), yaw, esc(text), scale, scale, scale);
        cmd(level, String.format(Locale.ROOT, "summon text_display %.3f %.3f %.3f %s", x, y, z, nbt));
        return id;
    }

    static void setText(ServerLevel level, UUID id, String text, String color) {
        cmd(level, "data merge entity " + id + " {text:{text:\"" + esc(text) + "\",color:\"" + color + "\"}}");
    }

    static void remove(ServerLevel level, UUID id) {
        live.remove(id);
        level.getEntities(EntityTypeTest.forClass(Display.TextDisplay.class), e -> e.getUUID().equals(id)).forEach(Entity::discard);
    }

    static void tick(MinecraftServer server) {
        int now = server.getTickCount();
        if (now % 5 != 0 || live.isEmpty()) return;
        Set<UUID> dead = new HashSet<>();
        for (Map.Entry<UUID, Integer> e : live.entrySet()) if (e.getValue() <= now) dead.add(e.getKey());
        if (dead.isEmpty()) return;
        for (ServerLevel lv : server.getAllLevels()) {
            lv.getEntities(EntityTypeTest.forClass(Display.TextDisplay.class), e -> dead.contains(e.getUUID())).forEach(Entity::discard);
        }
        dead.forEach(live::remove);
    }

    static void clearAll(MinecraftServer server) {
        for (ServerLevel lv : server.getAllLevels()) {
            lv.getEntities(EntityTypeTest.forClass(Display.TextDisplay.class), e -> e.getTags().contains("hw_sym")).forEach(Entity::discard);
        }
        live.clear();
    }

    /** orphans left by a crash are removed when they load */
    static void onLoad(Entity e) {
        if (e instanceof Display.TextDisplay && e.getTags().contains("hw_sym") && !live.containsKey(e.getUUID())) e.discard();
    }
}
