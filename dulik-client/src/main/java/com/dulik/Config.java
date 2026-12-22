package com.dulik;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Конфиги .cfg: папка .minecraft/dulik/configs. Сохраняют включённость, клавишу и все настройки всех модулей. */
final class Config {
    private Config() {}
    static String last = "";

    static Path dir() { Path d = FabricLoader.getInstance().getGameDir().resolve("dulik").resolve("configs"); try { Files.createDirectories(d); } catch (Exception ignored) {} return d; }

    /** Кладёт встроенный конфиг bypass.cfg, если его ещё нет. */
    static void init() {
        try {
            for (String n : new String[]{"bypass", "video"}) {
                Path f = dir().resolve(n + ".json");
                // встроенные конфиги (с пометкой builtin) обновляются при запуске; твои собственные не трогаем
                if (Files.exists(f) && !Files.readString(f).contains("\"builtin\": true")) continue;
                try (InputStream in = Config.class.getResourceAsStream("/assets/dulik/" + n + ".json")) { if (in != null) Files.write(f, in.readAllBytes()); }
            }
        } catch (Exception ignored) {}
    }

    /** Файл конфига: сначала .json, потом старый .cfg. */
    static Path file(String name) { Path j = dir().resolve(name + ".json"); return Files.exists(j) ? j : dir().resolve(name + ".cfg"); }

    static List<String> list() {
        List<String> out = new ArrayList<>();
        try (var st = Files.list(dir())) { st.filter(p -> p.getFileName().toString().endsWith(".cfg") || p.getFileName().toString().endsWith(".json")).forEach(p -> { String n = p.getFileName().toString(); n = n.substring(0, n.lastIndexOf('.')); if (!out.contains(n)) out.add(n); }); } catch (Exception ignored) {}
        java.util.Collections.sort(out); return out;
    }
    static String clean(String n) { return n == null ? "" : n.trim().replaceAll("[^A-Za-z0-9_\\-]", ""); }

    /** Все настройки модуля с ключами для файла. */
    static Map<String, Setting> entries(Module m) {
        Map<String, Setting> e = new LinkedHashMap<>();
        if (m instanceof KillAura k) {
            e.put("Mode", k.mode); e.put("L.Rotation", k.lRotation); e.put("H.Rotation", k.hRotation);
            for (Setting s : k.legit) e.put("L." + s.name, s);
            for (Setting s : k.hvh) e.put("H." + s.name, s);
            for (Setting s : k.common) e.put("C." + s.name, s);
            for (int i = 0; i < Rotations.NAMES.length; i++) {
                for (Setting s : k.legitRotP.get(i)) e.put("LR." + Rotations.NAMES[i] + "." + s.name, s);
                for (Setting s : k.hvhRotP.get(i)) e.put("HR." + Rotations.NAMES[i] + "." + s.name, s);
            }
        } else for (Setting s : m.settings) { String key = s.name; int n = 2; while (e.containsKey(key)) key = s.name + "#" + n++; e.put(key, s); }
        return e;
    }

    static String value(Setting s) {
        return switch (s.type) { case NUM -> String.format(Locale.ROOT, s.step >= 1 ? "%.0f" : "%.2f", s.val); case MODE -> s.opts[s.idx]; case BOOL -> String.valueOf(s.on); };
    }
    static void apply(Setting s, String v) {
        try {
            switch (s.type) {
                case NUM -> { double d = Double.parseDouble(v.trim().replace(',', '.')); d = Math.max(s.min, Math.min(s.max, d)); s.val = s.step > 0 ? Math.round(d / s.step) * s.step : d; s.val = Math.max(s.min, Math.min(s.max, s.val)); }
                case BOOL -> s.on = v.trim().equalsIgnoreCase("true") || v.trim().equals("1") || v.trim().equalsIgnoreCase("on");
                case MODE -> { for (int i = 0; i < s.opts.length; i++) if (s.opts[i].equalsIgnoreCase(v.trim())) { s.idx = i; return; } int i = Integer.parseInt(v.trim()); if (i >= 0 && i < s.opts.length) s.idx = i; }
            }
        } catch (Exception ignored) {}
    }

    /** Конфиг — файл .json (читается и старый .cfg). */
    static boolean save(String name) {
        name = clean(name); if (name.isEmpty()) return false;
        com.google.gson.JsonObject root = new com.google.gson.JsonObject(), mods = new com.google.gson.JsonObject();
        root.addProperty("name", name); root.addProperty("author", "Dulik"); root.addProperty("version", 1);
        for (Module m : ModuleManager.ALL) {
            com.google.gson.JsonObject mo = new com.google.gson.JsonObject(), st = new com.google.gson.JsonObject();
            mo.addProperty("enabled", m.on); mo.addProperty("key", m.key);
            for (Map.Entry<String, Setting> en : entries(m).entrySet()) {
                Setting s = en.getValue();
                switch (s.type) { case NUM -> st.addProperty(en.getKey(), Math.round(s.val * 1000.0) / 1000.0); case BOOL -> st.addProperty(en.getKey(), s.on); case MODE -> st.addProperty(en.getKey(), s.opts[s.idx]); }
            }
            mo.add("settings", st); mods.add(m.name, mo);
        }
        root.add("modules", mods);
        try { Files.writeString(dir().resolve(name + ".json"), new com.google.gson.GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(root), StandardCharsets.UTF_8); last = name; return true; } catch (Exception e) { return false; }
    }

    static boolean load(String name) {
        name = clean(name); Path f = file(name); if (name.isEmpty() || !Files.exists(f)) return false;
        try {
            String txt = Files.readString(f, StandardCharsets.UTF_8);
            if (!txt.stripLeading().startsWith("{")) return loadIni(name, txt);
            com.google.gson.JsonObject mods = com.google.gson.JsonParser.parseString(txt).getAsJsonObject().getAsJsonObject("modules");
            for (Module m : ModuleManager.ALL) {
                if (mods == null || !mods.has(m.name)) continue;
                com.google.gson.JsonObject mo = mods.getAsJsonObject(m.name);
                if (mo.has("key")) m.key = mo.get("key").getAsInt();
                if (mo.has("settings")) { Map<String, Setting> en = entries(m); for (Map.Entry<String, com.google.gson.JsonElement> e : mo.getAsJsonObject("settings").entrySet()) { Setting s = en.get(e.getKey()); if (s != null) apply(s, e.getValue().getAsString()); } }
                if (mo.has("enabled")) m.setOn(mo.get("enabled").getAsBoolean());
            }
            last = name; return true;
        } catch (Exception e) { return false; }
    }

    /** Старый текстовый формат [Модуль] / ключ=значение. */
    private static boolean loadIni(String name, String txt) {
        Module cur = null; Map<String, Setting> en = null;
        for (String raw : txt.split("\r?\n")) {
            String l = raw.strip(); if (l.isEmpty() || l.startsWith("#")) continue;
            if (l.startsWith("[") && l.endsWith("]")) { String mn = l.substring(1, l.length() - 1); cur = null; en = null; for (Module m : ModuleManager.ALL) if (m.name.equalsIgnoreCase(mn)) { cur = m; en = entries(m); } continue; }
            int eq = l.indexOf('='); if (eq < 0 || cur == null) continue;
            String k = l.substring(0, eq).strip(), v = l.substring(eq + 1);
            if (k.equals("enabled")) cur.setOn(v.trim().equalsIgnoreCase("true"));
            else if (k.equals("key")) { try { cur.key = Integer.parseInt(v.trim()); } catch (Exception ignored) {} }
            else { Setting s = en.get(k); if (s != null) apply(s, v); }
        }
        last = name; return true;
    }
    static boolean delete(String name) { try { String n = clean(name); boolean a = Files.deleteIfExists(dir().resolve(n + ".json")), b = Files.deleteIfExists(dir().resolve(n + ".cfg")); return a || b; } catch (Exception e) { return false; } }

    static void say(String s) { Minecraft mc = Minecraft.getInstance(); if (mc.player != null) mc.player.displayClientMessage(Component.literal("§d[Dulik]§r " + s), false); }

    /** Команды чата: .cfg save|load|list|delete <имя>, .cfg — окно конфигов. true — сообщение не отправлять на сервер. */
    static boolean command(String msg) {
        if (!(msg.equals(".cfg") || msg.startsWith(".cfg "))) return false;
        String[] a = msg.trim().split("\\s+");
        Minecraft mc = Minecraft.getInstance();
        if (a.length == 1) { mc.execute(() -> mc.setScreen(new ConfigScreen(null))); return true; }
        String arg = a.length > 2 ? a[2] : "";
        switch (a[1].toLowerCase(Locale.ROOT)) {
            case "save" -> say(save(arg) ? "сохранён конфиг " + clean(arg) : "имя: буквы, цифры, _ и -");
            case "load" -> say(load(arg) ? "загружен конфиг " + clean(arg) : "нет такого конфига");
            case "delete" -> say(delete(arg) ? "удалён " + clean(arg) : "нет такого конфига");
            case "list" -> say("конфиги: " + String.join(", ", list()));
            default -> say(".cfg save|load|delete <имя>, .cfg list, .cfg — окно");
        }
        return true;
    }
}
