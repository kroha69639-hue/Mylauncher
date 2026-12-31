package com.dulik;

import org.lwjgl.glfw.GLFW;

import java.util.Locale;
import java.util.Map;

/** Команды чата с точкой: .help .toggle .bind .unbind .set .modules .nick .panic (и .cfg из Config, .mah из шахмат). */
final class Commands {
    private Commands() {}

    private static Module find(String n) { for (Module m : ModuleManager.ALL) if (m.name.equalsIgnoreCase(n)) return m; return null; }

    static int keyOf(String k) {
        k = k.toUpperCase(Locale.ROOT);
        if (k.length() == 1 && k.charAt(0) >= 'A' && k.charAt(0) <= 'Z') return GLFW.GLFW_KEY_A + (k.charAt(0) - 'A');
        if (k.length() == 1 && k.charAt(0) >= '0' && k.charAt(0) <= '9') return GLFW.GLFW_KEY_0 + (k.charAt(0) - '0');
        if (k.matches("F([1-9]|1[0-2])")) return GLFW.GLFW_KEY_F1 + Integer.parseInt(k.substring(1)) - 1;
        return switch (k) {
            case "SPACE" -> GLFW.GLFW_KEY_SPACE; case "TAB" -> GLFW.GLFW_KEY_TAB; case "LSHIFT" -> GLFW.GLFW_KEY_LEFT_SHIFT; case "RSHIFT" -> GLFW.GLFW_KEY_RIGHT_SHIFT;
            case "LCTRL" -> GLFW.GLFW_KEY_LEFT_CONTROL; case "RCTRL" -> GLFW.GLFW_KEY_RIGHT_CONTROL; case "LALT" -> GLFW.GLFW_KEY_LEFT_ALT; case "RALT" -> GLFW.GLFW_KEY_RIGHT_ALT;
            case "UP" -> GLFW.GLFW_KEY_UP; case "DOWN" -> GLFW.GLFW_KEY_DOWN; case "LEFT" -> GLFW.GLFW_KEY_LEFT; case "RIGHT" -> GLFW.GLFW_KEY_RIGHT;
            case "INSERT" -> GLFW.GLFW_KEY_INSERT; case "DELETE" -> GLFW.GLFW_KEY_DELETE; case "HOME" -> GLFW.GLFW_KEY_HOME; case "END" -> GLFW.GLFW_KEY_END;
            case "NONE", "-" -> -1; default -> -2;
        };
    }

    /** true — команда распознана и не уходит на сервер. */
    static String godMode = "cmd", godCmd = "god";
    static boolean handle(String msg) {
        if (!msg.startsWith(".") || msg.length() < 2) return false;
        String[] a = msg.substring(1).trim().split("\\s+");
        String c = a[0].toLowerCase(Locale.ROOT);
        switch (c) {
            case "help", "h" -> { Config.say(".toggle <модуль> | .bind <модуль> <клавиша> | .unbind <модуль> | .set <модуль> <настройка> <значение>"); Config.say(".modules | .settings <модуль> | .nick <ник> | .panic | .cfg save/load/delete/list <имя> | .mah <ник> | .god / .god clear | .ai <что сделать> | .ai key <ключ>"); return true; }
            case "toggle", "t" -> {
                Module m = a.length > 1 ? find(a[1]) : null; if (m == null) { Config.say("нет такого модуля (.modules)"); return true; }
                m.toggle(); Config.say(m.name + ": " + (m.on ? "§aвкл" : "§cвыкл")); return true;
            }
            case "bind" -> {
                Module m = a.length > 2 ? find(a[1]) : null; if (m == null) { Config.say(".bind <модуль> <клавиша>"); return true; }
                int k = keyOf(a[2]); if (k == -2) { Config.say("не знаю такую клавишу: " + a[2]); return true; }
                m.key = k; Config.say(m.name + (k < 0 ? ": клавиша снята" : ": клавиша " + a[2].toUpperCase(Locale.ROOT))); return true;
            }
            case "unbind" -> { Module m = a.length > 1 ? find(a[1]) : null; if (m == null) { Config.say(".unbind <модуль>"); return true; } m.key = -1; Config.say(m.name + ": клавиша снята"); return true; }
            case "modules", "m" -> {
                StringBuilder sb = new StringBuilder(); for (Module m : ModuleManager.ALL) sb.append(m.on ? "§a" : "§7").append(m.name).append("§r ");
                Config.say(sb.toString()); return true;
            }
            case "settings", "s" -> {
                Module m = a.length > 1 ? find(a[1]) : null; if (m == null) { Config.say(".settings <модуль>"); return true; }
                StringBuilder sb = new StringBuilder(m.name + ": ");
                for (Map.Entry<String, Setting> e : Config.entries(m).entrySet()) if (!(m instanceof KillAura) || !e.getKey().contains(".")) sb.append(e.getKey()).append('=').append(Config.value(e.getValue())).append("; ");
                Config.say(sb.toString()); return true;
            }
            case "set" -> {
                if (a.length < 4) { Config.say(".set <модуль> <настройка> <значение> (пробелы в имени настройки заменяй на _)"); return true; }
                Module m = find(a[1]); if (m == null) { Config.say("нет такого модуля"); return true; }
                String want = a[2].replace('_', ' '); StringBuilder v = new StringBuilder(); for (int i = 3; i < a.length; i++) v.append(i > 3 ? " " : "").append(a[i]);
                for (Map.Entry<String, Setting> e : Config.entries(m).entrySet()) if (e.getKey().equalsIgnoreCase(want)) { Config.apply(e.getValue(), v.toString()); Config.say(m.name + "." + e.getKey() + " = " + Config.value(e.getValue())); return true; }
                Config.say("нет такой настройки (.settings " + m.name + ")"); return true;
            }
            case "nick" -> { if (a.length < 2) { Config.say("ник сейчас: " + Account.name()); return true; } Config.say(Account.set(a[1], true) ? "ник: " + a[1] + " (вступит в силу при следующем входе на сервер)" : "ник: 3-16 символов, A-Z a-z 0-9 _"); return true; }
            case "god" -> {
                net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
                if (mc.player == null || mc.getConnection() == null) { Config.say("зайди на сервер"); return true; }
                var cn = mc.player.connection;
                if (a.length > 1 && a[1].equalsIgnoreCase("mode") && a.length > 2) { godMode = a[2].toLowerCase(); Config.say(".god режим: " + godMode + " (effect — эффекты, creative — режим создателя, cmd — своя команда сервера)"); return true; }
                if (a.length > 1 && a[1].equalsIgnoreCase("cmd") && a.length > 2) { godCmd = msg.substring(msg.toLowerCase().indexOf("cmd") + 4).trim().replaceFirst("^/", ""); godMode = "cmd"; Config.say(".god будет выполнять /" + godCmd + " (повторный .god / .god clear — тоже /" + godCmd + ", команды вроде /god переключаются)"); return true; }
                boolean off = a.length > 1 && (a[1].equalsIgnoreCase("clear") || a[1].equalsIgnoreCase("off"));
                switch (godMode) {
                    case "creative" -> { cn.sendCommand(off ? "gamemode survival" : "gamemode creative"); }
                    case "cmd" -> cn.sendCommand(godCmd);
                    default -> {
                        if (off) { cn.sendCommand("effect clear @s minecraft:resistance"); cn.sendCommand("effect clear @s minecraft:regeneration"); cn.sendCommand("effect clear @s minecraft:saturation"); }
                        else { cn.sendCommand("effect give @s minecraft:resistance infinite 4 true"); cn.sendCommand("effect give @s minecraft:regeneration infinite 4 true"); cn.sendCommand("effect give @s minecraft:saturation infinite 0 true"); }
                    }
                }
                Config.say(off ? "§c.god выключен" : "§a.god включён§r (режим: " + godMode + ")"); return true;
            }
            case "panic" -> { for (Module m : ModuleManager.ALL) if (m.on && !(m instanceof Mods.HudMod)) m.setOn(false); Config.say("все модули выключены"); return true; }
            case "ai" -> {
                if (a.length < 2) { net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance(); mc.execute(() -> mc.setScreen(new AiScreen(null))); return true; }
                if (a[1].equalsIgnoreCase("key") && a.length > 2) { Ai.setKey(a[2]); Config.say("ключ ИИ сохранён в dulik/ai.txt (хранится открытым текстом, запросы идут только на api.anthropic.com)"); return true; }
                String q = msg.substring(msg.indexOf(' ') + 1); Ai.ask(q, out -> { for (String l : out) Config.say("§b[AI]§r " + l); }); return true;
            }
            case "cfg", "config", "mah" -> { return false; }
            default -> { if (!a[0].matches("[A-Za-z]+")) return false; Config.say("неизвестная команда ." + a[0] + " — список: .help"); return true; }
        }
    }
}
