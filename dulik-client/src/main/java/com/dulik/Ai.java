package com.dulik;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.*;
import java.util.function.Consumer;

/**
 * ИИ-помощник: пишешь, что сделать («настрой киллауру под обход», «включи ESP красным»), он выполняет команды клиента.
 * С ключом API (.ai key ...) отвечает настоящая модель Claude через api.anthropic.com, без ключа работает простой офлайн-помощник по словам.
 * Выполнять можно только команды самого клиента (.toggle .set .cfg load/save .bind .unbind .panic), ничего другого.
 */
final class Ai {
    private Ai() {}
    static final List<String[]> HIST = new ArrayList<>();   // {роль, текст} для экрана
    private static final List<String[]> CONV = new ArrayList<>();
    static volatile boolean busy;

    private static Path file() { return FabricLoader.getInstance().getGameDir().resolve("dulik").resolve("ai.txt"); }
    private static String cfg(String k, String def) {
        try { for (String l : Files.readAllLines(file(), StandardCharsets.UTF_8)) if (l.startsWith(k + "=")) return l.substring(k.length() + 1).trim(); } catch (Exception ignored) {}
        return def;
    }
    static String key() { return cfg("key", ""); }
    static String model() { return cfg("model", "claude-sonnet-5-5"); }
    static boolean online() { return !key().isEmpty(); }
    static void setKey(String k) {
        try { Files.createDirectories(file().getParent()); Files.writeString(file(), "key=" + k.trim() + "\nmodel=" + model() + "\n", StandardCharsets.UTF_8); } catch (Exception ignored) {}
    }

    static final class Plan { String say = ""; final List<String> cmds = new ArrayList<>(); }

    /** Спросить: ответ придёт в основном потоке (reply получает строки для показа). */
    static void ask(String text, Consumer<List<String>> reply) {
        HIST.add(new String[]{"you", text}); busy = true;
        Minecraft mc = Minecraft.getInstance();
        String sys = online() ? system() : null;
        Thread t = new Thread(() -> {
            Plan p; String err = null;
            try { p = sys != null ? remote(sys, text) : local(text); }
            catch (Exception e) { p = null; err = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage(); }
            final Plan fp = p; final String fe = err;
            mc.execute(() -> {
                List<String> out = new ArrayList<>();
                if (fp == null) out.add("Ошибка: " + fe);
                else {
                    if (!fp.say.isEmpty()) out.add(fp.say);
                    for (String c : fp.cmds) { if (allowed(c)) { boolean ok = Commands.handle(c) || Config.command(c); out.add((ok ? "> " : "x ") + c); } else out.add("x запрещено: " + c); }
                }
                for (String l : out) HIST.add(new String[]{"ai", l});
                busy = false; if (reply != null) reply.accept(out);
            });
        }, "dulik-ai"); t.setDaemon(true); t.start();
    }

    static boolean allowed(String c) {
        String l = c.trim().toLowerCase(Locale.ROOT);
        return l.startsWith(".toggle ") || l.startsWith(".t ") || l.startsWith(".set ") || l.startsWith(".cfg load ") || l.startsWith(".cfg save ") || l.startsWith(".bind ") || l.startsWith(".unbind ") || l.equals(".panic");
    }

    // ----------------------------------------------------------------- Claude API
    private static String system() {
        StringBuilder sb = new StringBuilder("Ты — помощник чит-клиента Dulik Client (Minecraft 1.21.11), который игрок использует для проверки СВОЕГО античита на СВОЁМ сервере. ")
            .append("Игрок пишет по-русски, что настроить. Отвечай ТОЛЬКО JSON без пояснений вокруг: {\"say\":\"короткий ответ по-русски\",\"commands\":[\"...\"]}. ")
            .append("Разрешённые команды: `.toggle <Модуль>` (переключает!), `.set <Модуль> <Настройка_с_подчёркиваниями> <значение>`, `.cfg load <имя>`, `.cfg save <имя>`, `.bind <Модуль> <КЛАВИША>`, `.unbind <Модуль>`, `.panic`. ")
            .append("Для вкл/выкл смотри текущее состояние (on=true/false) и делай .toggle только если оно отличается от нужного. Значения MODE пиши точно как в списке опций. Для чисел держись в диапазоне. ")
            .append("Не обещай, что что-то обойдёт конкретный античит: ты не знаешь его правил, предлагай разумные пресеты и говори, что результат нужно проверить по логам античита. ")
            .append("Если запрос неясен — спроси одним вопросом, commands оставь пустым. Встроенные конфиги: bypass (тихий Legit KillAura Obhod + Spider Phantom), video (видимый Track).\nМодули:\n");
        for (Module m : ModuleManager.ALL) {
            sb.append("- ").append(m.name).append(" [").append(m.category).append("] on=").append(m.on).append(": ");
            for (Map.Entry<String, Setting> e : Config.entries(m).entrySet()) {
                String k = e.getKey(); if (m instanceof KillAura && (k.startsWith("LR.") || k.startsWith("HR."))) continue;
                Setting s = e.getValue(); sb.append(k.replace(' ', '_')).append('=').append(Config.value(s));
                if (s.type == Setting.Type.MODE) sb.append("{").append(String.join("|", s.opts)).append("}"); else if (s.type == Setting.Type.NUM) sb.append("(").append(s.min).append("..").append(s.max).append(")");
                sb.append("; ");
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    private static Plan remote(String sys, String text) throws Exception {
        CONV.add(new String[]{"user", text}); while (CONV.size() > 8) CONV.remove(0);
        JsonObject body = new JsonObject(); body.addProperty("model", model()); body.addProperty("max_tokens", 1024); body.addProperty("system", sys);
        JsonArray msgs = new JsonArray(); for (String[] c : CONV) { JsonObject o = new JsonObject(); o.addProperty("role", c[0]); o.addProperty("content", c[1]); msgs.add(o); } body.add("messages", msgs);
        HttpRequest rq = HttpRequest.newBuilder(URI.create("https://api.anthropic.com/v1/messages")).timeout(Duration.ofSeconds(60))
            .header("x-api-key", key()).header("anthropic-version", "2023-06-01").header("content-type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
        HttpResponse<String> rs = HttpClient.newHttpClient().send(rq, HttpResponse.BodyHandlers.ofString());
        JsonObject j = JsonParser.parseString(rs.body()).getAsJsonObject();
        if (rs.statusCode() != 200) { String m = j.has("error") ? j.getAsJsonObject("error").get("message").getAsString() : rs.body(); throw new Exception("API " + rs.statusCode() + ": " + m); }
        String txt = j.getAsJsonArray("content").get(0).getAsJsonObject().get("text").getAsString();
        CONV.add(new String[]{"assistant", txt});
        int a = txt.indexOf('{'), b = txt.lastIndexOf('}'); Plan p = new Plan();
        if (a < 0 || b < a) { p.say = txt.trim(); return p; }
        JsonObject o = JsonParser.parseString(txt.substring(a, b + 1)).getAsJsonObject();
        if (o.has("say")) p.say = o.get("say").getAsString();
        if (o.has("commands")) for (JsonElement e : o.getAsJsonArray("commands")) p.cmds.add(e.getAsString());
        return p;
    }

    // ----------------------------------------------------------------- офлайн-помощник
    private static final String[][] ALIAS = {
        {"FPS", "fps", "фпс", "оптимиз", "лаг", "тормоз", "подними ф", "производит"}, {"KillAura", "killaura", "киллаур", "килаур", "килк", "кила", "аур"}, {"Spider", "spider", "спайдер", "паук", "по стен", "лаз"}, {"Fly", "fly", "флай", "полёт", "полет", "летат"},
        {"Speed", "speed", "спид", "скорост"}, {"ESP", "esp", "есп", "эсп"}, {"Target", "target", "таргет", "метк"}, {"Swing", "swing", "свинг", "замах"},
        {"Winter", "winter", "зим", "снег"}, {"Velocity", "velocity", "велосити", "отбрас"}, {"Scaffold", "scaffold", "скаффолд"}, {"Patrick", "patrick", "патрик", "заяц"}};
    private static final String[][] COLOR = {{"Red", "красн", "red"}, {"Green", "зелен", "зелён", "green"}, {"Blue", "син", "blue"}, {"Purple", "фиолет", "purple"}, {"Pink", "роз", "pink"}, {"Yellow", "желт", "жёлт", "yellow"},
        {"Cyan", "голуб", "циан", "cyan"}, {"Orange", "оранж", "orange"}, {"White", "бел", "white"}, {"Rainbow", "радуг", "rainbow"}, {"Theme", "тем", "theme"}};
    private static final String[][] SHAPE = {{"Diamond", "ромб", "diamond"}, {"Square", "квадрат", "square"}, {"Circle", "круг", "circle"}, {"Triangle", "треуг", "triangle"}, {"Cross", "крест", "cross"}, {"Ring", "кольц", "ring"}, {"Star", "звезд", "звёзд", "star"}, {"Hexagon", "шестиуг", "hexagon"}};

    private static boolean has(String s, String... w) { for (String x : w) if (s.contains(x)) return true; return false; }
    private static String pick(String s, String[][] tbl) { for (String[] r : tbl) for (int i = 1; i < r.length; i++) if (s.contains(r[i])) return r[0]; return null; }

    static Plan local(String text) {
        String s = text.toLowerCase(Locale.ROOT); Plan p = new Plan();
        if (has(s, "выключи все", "выруби все", "панику", "паник", "всё выключ", "все выключ")) { p.say = "Выключаю все модули."; p.cmds.add(".panic"); return p; }
        java.util.regex.Matcher cm = java.util.regex.Pattern.compile("(загрузи|load|сохрани|save)\\s+(?:конфиг\\s+|config\\s+|cfg\\s+)?([\\p{L}0-9_.\\-]+)").matcher(s);
        if (cm.find()) { boolean ld = cm.group(1).startsWith("загр") || cm.group(1).startsWith("load"); p.say = ld ? "Загружаю конфиг." : "Сохраняю конфиг."; p.cmds.add(".cfg " + (ld ? "load " : "save ") + cm.group(2)); return p; }
        Module mod = null; for (String[] a : ALIAS) if (has(s, java.util.Arrays.copyOfRange(a, 1, a.length))) { mod = find(a[0]); break; }
        if (mod == null) for (Module m : ModuleManager.ALL) if (s.contains(m.name.toLowerCase(Locale.ROOT))) { mod = m; break; }
        if (mod == null) { p.say = "Не поняла, о каком модуле речь. Примеры: «настрой киллауру под обход», «включи ESP красным», «Target круг размер 20», «загрузи конфиг bypass». Для умного режима вставь ключ: .ai key <ключ API>"; return p; }
        String n = mod.name;
        boolean cfgWord = has(s, "настрой", "подбери", "сделай", "setup", "конфиг");
        if (mod instanceof KillAura k) {
            if (has(s, "видео", "video", "track", "плавн", "видим")) { p.say = "Ставлю видимую плавную наводку (конфиг video)."; p.cmds.add(".cfg load video"); return p; }
            if (has(s, "hvh", "хвх", "пвп", "pvp", "дуэл", "сильн", "быстр", "агрессив")) {
                p.say = "Режим HVH: большая дальность, быстрые удары."; p.cmds.add(".set KillAura Mode HVH"); p.cmds.add(".set KillAura H.CPS 14"); p.cmds.add(".set KillAura H.Range 4.5"); p.cmds.add(".set KillAura H.Rotation Snap"); return p; }
            if (has(s, "обход", "bypass", "legit", "легит", "тих", "незаметн", "античит", "спокой", "человеч")) {
                p.say = "Тихий Legit: ротация Obhod, средний CPS, шанс попадания ниже 100. Проверь по логам античита."; p.cmds.add(".set KillAura Mode Legit"); p.cmds.add(".set KillAura L.Rotation Obhod");
                p.cmds.add(".set KillAura L.CPS 9"); p.cmds.add(".set KillAura L.Range 3.0"); p.cmds.add(".set KillAura L.Hit_chance 92"); p.cmds.add(".set KillAura L.Randomness 60"); p.cmds.add(".set KillAura L.Micro_drift on"); return p; }
            if (cfgWord) { p.say = "Под что настроить KillAura: «обход» (тихий Legit), «hvh» (сильный) или «видео» (видимая плавная наводка)?"; return p; }
        }
        if (mod.name.equals("Spider") && has(s, "обход", "bypass", "стен", "незаметн", "античит", "настрой")) {
            p.say = "Spider в режиме Mixed: цепочки прыжков со ground-spoof и тихий подъём в паузах."; p.cmds.add(".set Spider Mode Mixed"); p.cmds.add(".set Spider Hops_in_chain 3"); p.cmds.add(".set Spider Hop_power 0.40"); p.cmds.add(".set Spider Chain_rest_(ticks) 16"); return p; }
        if (mod.name.equals("Fly") && has(s, "обход", "bypass", "незаметн", "античит", "настрой")) { p.say = "Fly в режиме Chain: воздушные прыжки обычной дуги с усталостью и паузами (держи пробел)."; p.cmds.add(".set Fly Mode Chain"); if (!mod.on) p.cmds.add(".toggle Fly"); return p; }
        if (mod instanceof Fps) {
            String pr = has(s, "карто", "potato", "очень слаб", "самый слаб") ? "Potato" : has(s, "макс", "max", "лаги", "лагает", "тормоз", "слаб", "подними", "больше") ? "Max_FPS" : has(s, "баланс", "balanced", "норм", "красив", "качеств") ? "Balanced" : "Balanced";
            p.say = "Включаю оптимизацию: пресет " + pr.replace('_', ' ') + ". Выключишь модуль — настройки вернутся как были."; if (!mod.on) p.cmds.add(".toggle FPS"); p.cmds.add(".set FPS Preset " + pr);
            java.util.regex.Matcher rm = java.util.regex.Pattern.compile("(?:дистанци\\p{L}*|render|прорисовк\\p{L}*)\\s*([0-9]+)").matcher(s);
            if (rm.find()) p.cmds.add(".set FPS Render_distance " + rm.group(1));
            return p; }
        boolean did = false;
        String col = pick(s, COLOR), shp = pick(s, SHAPE);
        if (col != null && (mod.name.equals("ESP") || mod.name.equals("Target"))) { p.cmds.add(".set " + n + " Color " + col); did = true; }
        if (shp != null && mod.name.equals("Target")) { p.cmds.add(".set Target Shape " + shp); did = true; }
        java.util.regex.Matcher sz = java.util.regex.Pattern.compile("(?:размер|size)\\s*([0-9]+(?:[.,][0-9]+)?)").matcher(s);
        if (sz.find() && Config.entries(mod).containsKey("Size")) { p.cmds.add(".set " + n + " Size " + sz.group(1).replace(',', '.')); did = true; }
        boolean off = has(s, "выключ", "выруб", "отключ", "off", "disable"), on = has(s, "включ", "вруби", "запусти", "enable", " on");
        if ((on || off) && mod.on == off) { p.cmds.add(".toggle " + n); did = true; }
        else if (!did && (on || off)) { p.say = n + " уже " + (mod.on ? "включён" : "выключен") + "."; return p; }
        else if (!did && cfgWord) { p.say = "Что именно в " + n + " настроить? Для умного подбора вставь ключ API: .ai key <ключ>"; return p; }
        if (did) p.say = "Готово."; else p.say = "Не поняла, что сделать с " + n + ". Скажи: включи/выключи, цвет, форму, размер.";
        return p;
    }
    private static Module find(String n) { for (Module m : ModuleManager.ALL) if (m.name.equalsIgnoreCase(n)) return m; return null; }
}
