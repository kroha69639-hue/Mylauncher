package com.dulik;

import com.dulik.mixin.MinecraftAccessor;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.core.UUIDUtil;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Смена ника (офлайн-аккаунт) для своего сервера. Список ников и последний выбранный хранятся в config/dulik-accounts.txt. */
final class Account {
    static final List<String> SAVED = new ArrayList<>();
    static String current = null; private static boolean loaded;
    private Account() {}
    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("dulik-accounts.txt"); }

    static void load() {
        if (loaded) return; loaded = true;
        try {
            for (String l : Files.readAllLines(file())) {
                l = l.trim(); if (l.startsWith("*")) { current = l.substring(1); l = current; }
                if (valid(l) && !SAVED.contains(l)) SAVED.add(l);
            }
        } catch (Exception ignored) {}
        if (current != null) { try { set(current, false); } catch (Throwable ignored) {} }
    }
    static boolean valid(String n) { return n != null && n.matches("[A-Za-z0-9_]{3,16}"); }
    static String name() { return Minecraft.getInstance().getUser().getName(); }

    static boolean set(String n, boolean save) {
        if (!valid(n)) return false;
        Minecraft mc = Minecraft.getInstance();
        ((MinecraftAccessor) mc).dulik$setUser(new User(n, UUIDUtil.createOfflinePlayerUUID(n), "0", Optional.empty(), Optional.empty()));
        current = n; if (!SAVED.contains(n)) SAVED.add(n);
        if (save) save();
        return true;
    }
    static void remove(String n) { SAVED.remove(n); if (n.equals(current)) current = null; save(); }
    static void save() {
        try {
            List<String> out = new ArrayList<>();
            for (String s : SAVED) out.add((s.equals(current) ? "*" : "") + s);
            Files.write(file(), out);
        } catch (Exception ignored) {}
    }
}
