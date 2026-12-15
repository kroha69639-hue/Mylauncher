package com.hackw;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Persistent mod state, stored as a text file in the world folder. */
final class State {
    static boolean collapsed = false;
    static int story = 0;
    static final Set<UUID> introDone = new HashSet<>();
    static final Map<UUID, Integer> progress = new HashMap<>();
    private static Path file;

    static void load(MinecraftServer s) {
        collapsed = false;
        story = 0;
        House.built = false;
        House.laoaBuilt = false;
        introDone.clear();
        progress.clear();
        file = s.getWorldPath(LevelResource.ROOT).resolve("hackerworld.txt");
        try {
            if (Files.exists(file)) {
                for (String line : Files.readAllLines(file)) {
                    line = line.trim();
                    if (line.equals("collapsed=true")) collapsed = true;
                    else if (line.startsWith("story=")) story = Integer.parseInt(line.substring(6));
                    else if (line.startsWith("intro=")) introDone.add(UUID.fromString(line.substring(6)));
                    else if (line.startsWith("p=")) {
                        String[] a = line.substring(2).split(":");
                        progress.put(UUID.fromString(a[0]), Integer.parseInt(a[1]));
                    }
                }
            }
        } catch (Exception e) {
            HackerWorld.LOG.warn("hackerworld state load failed", e);
        }
    }

    static void save() {
        if (file == null) return;
        try {
            List<String> out = new ArrayList<>();
            if (collapsed) out.add("collapsed=true");
            if (story > 0) out.add("story=" + story);
            for (UUID u : introDone) out.add("intro=" + u);
            for (Map.Entry<UUID, Integer> e : progress.entrySet()) out.add("p=" + e.getKey() + ":" + e.getValue());
            Files.write(file, out);
        } catch (Exception e) {
            HackerWorld.LOG.warn("hackerworld state save failed", e);
        }
    }

    static void reset() {
        collapsed = false;
        story = 0;
        introDone.clear();
        progress.clear();
        save();
    }
}
