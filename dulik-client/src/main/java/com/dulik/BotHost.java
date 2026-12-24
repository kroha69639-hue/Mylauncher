package com.dulik;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.UUIDUtil;

import java.io.*;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Боты: каждый бот — отдельный запуск этой же игры (с этим же модом, поэтому читы у бота работают) под своим ником,
 * который сам заходит на сервер. Связь с ботом — локальный сокет (только 127.0.0.1, с секретным токеном):
 * бот присылает картинку своего экрана, статус и чат, а мы шлём команды (чат, клавиши, поворот, читы).
 * Работает на серверах с offline-режимом (online-mode=false) — например, на твоём тестовом.
 */
final class BotHost {
    static int maxBots() {
        long free = 4L << 30;
        try { var os = (com.sun.management.OperatingSystemMXBean) java.lang.management.ManagementFactory.getOperatingSystemMXBean(); free = os.getFreeMemorySize(); } catch (Throwable ignored) {}
        return (int) Math.max(1, Math.min(8, free / (1100L << 20)));
    }
    private BotHost() {}

    static final class Bot {
        final String nick; Process proc; volatile DataOutputStream out; volatile boolean connected, dead;
        volatile byte[] frame; volatile int fw, fh; volatile boolean fresh;
        volatile String status = "запуск…"; volatile double x, y, z; volatile float hp; volatile boolean inWorld; volatile String server = "";
        volatile Set<String> mods = Set.of(); final List<String> chat = new CopyOnWriteArrayList<>();
        Object view;   // текстура кадра (создаётся в окне)
        int wantW, wantH;
        Bot(String n) { nick = n; }
    }
    static final List<Bot> BOTS = new CopyOnWriteArrayList<>();
    private static boolean hook;

    private static final Set<String> VALUE_FLAGS = Set.of("--username", "--uuid", "--accessToken", "--xuid", "--clientId", "--userType", "--gameDir",
            "--quickPlayMultiplayer", "--quickPlaySingleplayer", "--quickPlayRealms", "--quickPlayPath", "--server", "--port");

    static Bot get(String nick) { for (Bot b : BOTS) if (b.nick.equalsIgnoreCase(nick)) return b; return null; }
    static int alive() { int n = 0; for (Bot b : BOTS) if (!b.dead) n++; return n; }

    /** Запускает бота. Возвращает текст ошибки или null. */
    static String spawn(String nick, String address) {
        if (BotClient.active()) return "это сам бот, он не создаёт ботов";
        nick = nick == null ? "" : nick.trim();
        if (!Account.valid(nick)) return "ник бота: 3-16 символов, A-Z a-z 0-9 _";
        if (nick.equalsIgnoreCase(Account.name())) return "ник бота совпадает с твоим";
        Bot old = get(nick); if (old != null && !old.dead) return "бот " + nick + " уже запущен";
        if (alive() >= maxBots()) return "хватит памяти максимум на " + maxBots() + " ботов одновременно: каждый — отдельная копия игры (~1 ГБ)";
        if (address == null || address.isBlank()) return "укажи адрес сервера";
        List<String> jvm; String javaBin, cp, mainClass = "net.fabricmc.loader.impl.launch.knot.KnotClient"; List<String> all;
        try {
            boolean win = System.getProperty("os.name", "").toLowerCase().contains("win");
            javaBin = Path.of(System.getProperty("java.home"), "bin", win ? "java.exe" : "java").toString();
            jvm = new ArrayList<>(java.lang.management.ManagementFactory.getRuntimeMXBean().getInputArguments());
            cp = System.getProperty("java.class.path", "");
            String[] la = FabricLoader.getInstance().getLaunchArguments(false);
            all = new ArrayList<>(Arrays.asList(la));
            String sc = System.getProperty("sun.java.command", ""); if (sc.contains("KnotClient")) mainClass = "net.fabricmc.loader.impl.launch.knot.KnotClient";
        } catch (Throwable e) { return "не удалось узнать, как запущена игра: " + e.getClass().getSimpleName(); }
        if (cp.isEmpty()) return "не удалось узнать classpath игры";
        try {
            Path gameDir = FabricLoader.getInstance().getGameDir();
            Path dir = gameDir.resolve("dulik").resolve("bots").resolve(nick); Files.createDirectories(dir);
            prepareDir(gameDir, dir);

            ServerSocket ss = new ServerSocket(0, 1, InetAddress.getLoopbackAddress()); ss.setSoTimeout(180_000);
            String token = Long.toHexString(new SecureRandom().nextLong()) + Long.toHexString(new SecureRandom().nextLong());
            List<String> cmd = new ArrayList<>(); cmd.add(javaBin);
            for (String t : jvm) { if (t.startsWith("-Dfabric.addMods=") || t.startsWith("-Ddulik.") || t.startsWith("-Xmx") || t.startsWith("-Xms") || t.startsWith("-Xmn") || t.startsWith("-javaagent") || (t.startsWith("-XX:") && (t.contains("GC") || t.contains("G1") || t.contains("Heap") || t.contains("Metaspace")))) continue; cmd.add(t); }
            cmd.addAll(List.of("-Xmx1G", "-Xms96M", "-XX:+UseSerialGC", "-XX:MaxMetaspaceSize=256m", "-Xss1M"));
            cmd.add("-Dfabric.addMods=" + gameDir.resolve("mods")); cmd.add("-Ddulik.master=" + ss.getLocalPort()); cmd.add("-Ddulik.token=" + token);
            cmd.add("-cp"); cmd.add(cp); cmd.add(mainClass);
            for (int i = 0; i < all.size(); i++) { String t = all.get(i); if (VALUE_FLAGS.contains(t)) { i++; continue; } cmd.add(t); }
            cmd.addAll(List.of("--username", nick, "--uuid", UUIDUtil.createOfflinePlayerUUID(nick).toString().replace("-", ""), "--accessToken", "0", "--userType", "legacy",
                    "--gameDir", dir.toString(), "--quickPlayPath", dir.resolve("quickplay.json").toString(), "--quickPlayMultiplayer", address.trim()));
            ProcessBuilder pb = new ProcessBuilder(cmd).directory(new File(System.getProperty("user.dir"))).redirectErrorStream(true).redirectOutput(dir.resolve("bot.log").toFile());
            Bot b = new Bot(nick); BOTS.removeIf(x -> x.nick.equalsIgnoreCase(b.nick) && x.dead); BOTS.add(b);
            b.proc = pb.start(); b.proc.onExit().thenRun(() -> { b.dead = true; b.connected = false; b.status = "завершён"; });
            if (!hook) { hook = true; Runtime.getRuntime().addShutdownHook(new Thread(BotHost::killAll)); }
            Thread t = new Thread(() -> serve(b, ss, token), "dulik-bot-" + nick); t.setDaemon(true); t.start();
            return null;
        } catch (Exception e) { return "не удалось запустить: " + e.getMessage(); }
    }

    private static void prepareDir(Path gameDir, Path dir) throws IOException {
        // options.txt: копия твоих настроек + режим для бота (без паузы при потере фокуса, лёгкая графика, без звука)
        Map<String, String> over = new LinkedHashMap<>();
        over.put("pauseOnLostFocus", "false"); over.put("enableVsync", "false"); over.put("maxFps", "20"); over.put("fullscreen", "false");
        over.put("renderDistance", "4"); over.put("simulationDistance", "5"); over.put("mipmapLevels", "0"); over.put("biomeBlendRadius", "0"); over.put("entityDistanceScaling", "0.5"); over.put("particles", "2"); over.put("graphicsMode", "0"); over.put("entityShadows", "false"); over.put("ao", "false"); over.put("cloudRenderMode", "off"); over.put("onboardAccessibility", "false"); over.put("tutorialStep", "none");
        over.put("soundCategory_master", "0.0"); over.put("joinedFirstServer", "true");
        List<String> lines = new ArrayList<>(); Path src = gameDir.resolve("options.txt");
        if (Files.exists(src)) for (String l : Files.readAllLines(src, StandardCharsets.UTF_8)) { int c = l.indexOf(':'); if (c > 0 && over.containsKey(l.substring(0, c))) continue; lines.add(l); }
        for (Map.Entry<String, String> e : over.entrySet()) lines.add(e.getKey() + ":" + e.getValue());
        Files.write(dir.resolve("options.txt"), lines, StandardCharsets.UTF_8);
        // конфиги читов (чтобы у бота работал .cfg load)
        Path cfg = gameDir.resolve("dulik").resolve("configs"), dst = dir.resolve("dulik").resolve("configs"); Files.createDirectories(dst);
        if (Files.isDirectory(cfg)) try (var st = Files.list(cfg)) { for (Path p : (Iterable<Path>) st::iterator) if (Files.isRegularFile(p)) Files.copy(p, dst.resolve(p.getFileName()), java.nio.file.StandardCopyOption.REPLACE_EXISTING); }
    }

    private static void serve(Bot b, ServerSocket ss, String token) {
        try (ss) {
            Socket s = ss.accept(); s.setTcpNoDelay(true);
            DataInputStream in = new DataInputStream(new BufferedInputStream(s.getInputStream(), 1 << 16));
            if (!token.equals(in.readUTF())) { s.close(); b.status = "ошибка токена"; return; }
            b.out = new DataOutputStream(new BufferedOutputStream(s.getOutputStream())); b.connected = true; b.status = "подключён, заходит на сервер…";
            if (b.wantW > 0) send(b, "size " + b.wantW + " " + b.wantH);
            while (true) {
                int t = in.readUnsignedByte();
                switch (t) {
                    case 1 -> { int w = in.readInt(), h = in.readInt(); byte[] d = new byte[w * h * 3]; in.readFully(d); b.frame = d; b.fw = w; b.fh = h; b.fresh = true; }
                    case 2 -> parseStatus(b, in.readUTF());
                    case 3 -> { b.chat.add(in.readUTF()); while (b.chat.size() > 40) b.chat.remove(0); }
                    default -> { return; }
                }
            }
        } catch (Exception e) { if (!b.dead) b.status = b.proc != null && b.proc.isAlive() ? "нет связи: " + e.getClass().getSimpleName() : "завершён"; }
        finally { b.connected = false; }
    }

    private static void parseStatus(Bot b, String s) {
        String[] p = s.split("\\|", -1); if (p.length < 8) return;
        try { b.x = Double.parseDouble(p[1]); b.y = Double.parseDouble(p[2]); b.z = Double.parseDouble(p[3]); b.hp = Float.parseFloat(p[4]); } catch (Exception ignored) {}
        b.server = p[5]; b.mods = p[6].isEmpty() ? Set.of() : new HashSet<>(Arrays.asList(p[6].split(","))); b.inWorld = p[7].equals("1");
        b.status = b.inWorld ? "в игре" : "загрузка / меню";
    }

    static void send(Bot b, String line) {
        DataOutputStream o = b.out; if (o == null) return;
        synchronized (b) { try { o.writeUTF(line); o.flush(); } catch (IOException ignored) {} }
    }
    static void sendAll(String line) { for (Bot b : BOTS) if (!b.dead) send(b, line); }
    static void kill(Bot b) { send(b, "quit"); new Thread(() -> { try { Thread.sleep(2500); } catch (InterruptedException ignored) {} if (b.proc != null && b.proc.isAlive()) b.proc.destroy(); }).start(); b.dead = true; b.status = "останавливается…"; }
    static void killAll() { for (Bot b : BOTS) { if (b.proc != null && b.proc.isAlive()) b.proc.destroy(); } }

    private static final class SecureRandom { private final java.security.SecureRandom r = new java.security.SecureRandom(); long nextLong() { return r.nextLong(); } }
}
