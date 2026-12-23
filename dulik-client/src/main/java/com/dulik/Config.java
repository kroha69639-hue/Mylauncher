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
    static String stripExt(String n) { String l = n.toLowerCase(Locale.ROOT); return l.endsWith(".json") || l.endsWith(".cfg") ? n.substring(0, n.lastIndexOf('.')) : n; }
    /** Имя для сохранения: любые буквы и цифры, пробел -> _, запрещённые для файла символы -> _. */
    static String clean(String n) {
        if (n == null) return "";
        n = stripExt(n.trim().replaceAll("^[\"'`]+|[\"'`]+$", "")).replaceAll("[\\\\/:*?\"<>|\\s]+", "_").replaceAll("^[._]+", "");
        return n.length() > 40 ? n.substring(0, 40) : n;
    }
    /** Найти существующий конфиг по тому, что ввёл игрок (регистр и расширение не важны). null — не найден. */
    static String find(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String c = clean(raw), t = stripExt(raw.trim().replaceAll("^[\"'`]+|[\"'`]+$", ""));
        List<String> all = list();
        for (String x : all) if (x.equals(t) || x.equals(c)) return x;
        for (String x : all) if (x.equalsIgnoreCase(t) || x.equalsIgnoreCase(c) || x.equalsIgnoreCase(t.replace(' ', '_'))) return x;
        return null;
    }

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

    static String lastError = "";
    /** Загружает конфиг; возвращает число применённых значений или -1 (причина в lastError). */
    static int load(String name) {
        name = find(name); if (name == null) { lastError = "нет такого файла"; return -1; }
        Path f = file(name); int n = 0;
        try {
            String txt = Files.readString(f, StandardCharsets.UTF_8);
            if (txt.startsWith("\uFEFF")) txt = txt.substring(1);
            if (!txt.stripLeading().startsWith("{")) return loadIni(name, txt);
            com.google.gson.JsonObject mods = com.google.gson.JsonParser.parseString(txt).getAsJsonObject().getAsJsonObject("modules");
            if (mods == null) { lastError = "в файле нет раздела modules"; return -1; }
            for (Module m : ModuleManager.ALL) {
                com.google.gson.JsonElement me = null; for (String k : mods.keySet()) if (k.equalsIgnoreCase(m.name)) me = mods.get(k);
                if (me == null || !me.isJsonObject()) continue;
                com.google.gson.JsonObject mo = me.getAsJsonObject();
                if (mo.has("key")) { m.key = mo.get("key").getAsInt(); n++; }
                if (mo.has("settings")) { Map<String, Setting> en = entries(m); for (Map.Entry<String, com.google.gson.JsonElement> e : mo.getAsJsonObject("settings").entrySet()) { Setting s = en.get(e.getKey()); if (s != null) { apply(s, e.getValue().getAsString()); n++; } } }
                if (mo.has("enabled")) { m.setOn(mo.get("enabled").getAsBoolean()); n++; }
            }
            last = name; return n;
        } catch (Exception e) { lastError = "файл повреждён: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()); return -1; }
    }

    /** Старый текстовый формат [Модуль] / ключ=значение. */
    private static int loadIni(String name, String txt) {
        int n = 0;
        Module cur = null; Map<String, Setting> en = null;
        for (String raw : txt.split("\r?\n")) {
            String l = raw.strip(); if (l.isEmpty() || l.startsWith("#")) continue;
            if (l.startsWith("[") && l.endsWith("]")) { String mn = l.substring(1, l.length() - 1); cur = null; en = null; for (Module m : ModuleManager.ALL) if (m.name.equalsIgnoreCase(mn)) { cur = m; en = entries(m); } continue; }
            int eq = l.indexOf('='); if (eq < 0 || cur == null) continue;
            String k = l.substring(0, eq).strip(), v = l.substring(eq + 1);
            if (k.equals("enabled")) { cur.setOn(v.trim().equalsIgnoreCase("true")); n++; }
            else if (k.equals("key")) { try { cur.key = Integer.parseInt(v.trim()); n++; } catch (Exception ignored) {} }
            else { Setting s = en.get(k); if (s != null) { apply(s, v); n++; } }
        }
        last = name; return n;
    }
    static boolean delete(String name) { try { String n = find(name); if (n == null) return false; boolean a = Files.deleteIfExists(dir().resolve(n + ".json")), b = Files.deleteIfExists(dir().resolve(n + ".cfg")); return a || b; } catch (Exception e) { return false; } }

    static void say(String s) { Minecraft mc = Minecraft.getInstance(); if (mc.player != null) mc.player.displayClientMessage(Component.literal("§d[Dulik]§r " + s), false); }

    private static String have() { List<String> l = list(); return l.isEmpty() ? "папка пуста" : String.join(", ", l); }
    static String loadMsg(String raw) {
        if (raw == null || raw.isBlank()) return "укажи имя: .cfg load <имя>. Есть: " + have();
        int n = load(raw);
        if (n >= 0) return "загружен «" + last + "»: применено значений — " + n;
        return lastError.equals("нет такого файла") ? "нет конфига «" + raw.trim() + "». Есть: " + have() + ". Папка: " + dir() : lastError;
    }
    static String saveMsg(String raw) {
        String n = clean(raw); if (n.isEmpty()) return "укажи имя: .cfg save <имя>";
        return save(n) ? "сохранён «" + n + "» (" + dir().resolve(n + ".json") + ")" : "не удалось записать файл в " + dir();
    }
    static String deleteMsg(String raw) {
        if (raw == null || raw.isBlank()) return "укажи имя: .cfg delete <имя>. Есть: " + have();
        String n = find(raw); if (n == null) return "нет конфига «" + raw.trim() + "». Есть: " + have();
        return delete(n) ? "удалён «" + n + "»" : "не удалось удалить «" + n + "»";
    }

    /** Открывает папку конфигов в проводнике системы. */
    static String openDir() {
        Path d = dir();
        try {
            String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            String[] cmd = os.contains("win") ? new String[]{"explorer", d.toString()} : os.contains("mac") ? new String[]{"open", d.toString()} : new String[]{"xdg-open", d.toString()};
            new ProcessBuilder(cmd).start();
            return "открываю папку конфигов";
        } catch (Exception e) { return "не удалось открыть папку, она тут: " + d; }
    }

    /** Команды чата: .cfg save|load|delete|list|folder <имя>, .cfg — окно конфигов. true — сообщение не отправлять на сервер. */
    static boolean command(String msg) {
        String t = msg.trim();
        if (!(t.equalsIgnoreCase(".cfg") || t.toLowerCase(Locale.ROOT).startsWith(".cfg ") || t.equalsIgnoreCase(".config") || t.toLowerCase(Locale.ROOT).startsWith(".config "))) return false;
        String[] a = t.split("\\s+", 3);
        Minecraft mc = Minecraft.getInstance();
        if (a.length == 1) { mc.execute(() -> mc.setScreen(new ConfigScreen(null))); return true; }
        String arg = a.length > 2 ? a[2].trim() : "";
        switch (a[1].toLowerCase(Locale.ROOT)) {
            case "save", "s" -> say(saveMsg(arg));
            case "load", "l" -> say(loadMsg(arg));
            case "delete", "del", "remove" -> say(deleteMsg(arg));
            case "list" -> say("конфиги: " + have());
            case "folder", "dir", "path", "open" -> say(openDir());
            default -> { String guess = find(a[1] + (arg.isEmpty() ? "" : " " + arg)); say(guess != null ? "загрузить? .cfg load " + guess : "команды: .cfg save|load|delete|list|folder <имя>, .cfg — окно"); }
        }
        return true;
    }
}
