package com.mylauncher.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Скачивает файлы выбранной версии в папку игры в том же порядке,
 * что и официальный лаунчер:
 *   versions/<id>/<id>.json и <id>.jar
 *   libraries/...
 *   assets/indexes/<index>.json и assets/objects/xx/<hash>
 */
public class GameDownloader {

    public interface Listener {
        void onStatus(String text);
        void onProgress(int percent);
    }

    private static final String RESOURCES_URL = "https://resources.download.minecraft.net/";

    private static class Task {
        final String url, sha1;
        final File file;
        final long size;
        Task(String url, File file, String sha1, long size) {
            this.url = url; this.file = file; this.sha1 = sha1; this.size = size;
        }
    }

    private final File gameDir;
    private volatile boolean cancelled = false;

    public GameDownloader(File gameDir) {
        this.gameDir = gameDir;
    }

    public void cancel() { cancelled = true; }

    /** Вызывать в фоновом потоке. */
    public void downloadVersion(VersionManager.Version v, Listener l) throws Exception {
        // 1. JSON версии
        l.onStatus("Получаю данные версии " + v.id + "…");
        File versionDir = new File(gameDir, "versions/" + v.id);
        File versionJson = new File(versionDir, v.id + ".json");
        if (!FileUtil.isValid(versionJson, v.sha1)) {
            Net.download(v.url, versionJson, null);
        }
        JSONObject json = new JSONObject(FileUtil.readText(versionJson));

        List<Task> tasks = new ArrayList<>();

        // 2. Клиент игры
        JSONObject client = json.getJSONObject("downloads").getJSONObject("client");
        tasks.add(new Task(client.getString("url"),
                new File(versionDir, v.id + ".jar"),
                client.optString("sha1"), client.optLong("size")));

        // 3. Библиотеки
        JSONArray libs = json.optJSONArray("libraries");
        if (libs != null) {
            for (int i = 0; i < libs.length(); i++) {
                JSONObject lib = libs.getJSONObject(i);
                if (!rulesAllow(lib.optJSONArray("rules"))) continue;
                JSONObject dl = lib.optJSONObject("downloads");
                if (dl == null) continue;
                JSONObject art = dl.optJSONObject("artifact");
                if (art == null || !art.has("url") || art.optString("url").isEmpty()) continue;
                tasks.add(new Task(art.getString("url"),
                        new File(gameDir, "libraries/" + art.getString("path")),
                        art.optString("sha1"), art.optLong("size")));
            }
        }

        // 4. Ресурсы (звуки, языки, текстуры интерфейса)
        JSONObject assetIndex = json.optJSONObject("assetIndex");
        if (assetIndex != null) {
            l.onStatus("Получаю список ресурсов…");
            File indexFile = new File(gameDir,
                    "assets/indexes/" + assetIndex.getString("id") + ".json");
            if (!FileUtil.isValid(indexFile, assetIndex.optString("sha1"))) {
                Net.download(assetIndex.getString("url"), indexFile, null);
            }
            JSONObject objects = new JSONObject(FileUtil.readText(indexFile))
                    .getJSONObject("objects");
            Iterator<String> keys = objects.keys();
            while (keys.hasNext()) {
                JSONObject o = objects.getJSONObject(keys.next());
                String hash = o.getString("hash");
                String sub = hash.substring(0, 2) + "/" + hash;
                tasks.add(new Task(RESOURCES_URL + sub,
                        new File(gameDir, "assets/objects/" + sub),
                        hash, o.optLong("size")));
            }
        }

        // 5. Качаем только то, чего нет или что повреждено
        int total = tasks.size();
        int done = 0;
        int downloaded = 0;
        for (Task t : tasks) {
            if (cancelled) throw new Exception("Загрузка отменена");
            boolean ok = t.file.exists() && t.file.length() == t.size
                    && (t.size > 0 || FileUtil.isValid(t.file, t.sha1));
            if (!ok) {
                l.onStatus("Скачиваю " + t.file.getName() + "  (" + (done + 1) + "/" + total + ")");
                downloadWithRetry(t);
                downloaded++;
            }
            done++;
            l.onProgress((int) (done * 100L / total));
        }

        l.onStatus("Готово: " + v.id + " (новых файлов: " + downloaded + ")");
    }

    private void downloadWithRetry(Task t) throws Exception {
        Exception last = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                Net.download(t.url, t.file, null);
                if (FileUtil.isValid(t.file, t.sha1)) return;
                last = new Exception("Файл повреждён: " + t.file.getName());
            } catch (Exception e) {
                last = e;
            }
        }
        throw last;
    }

    /** Правила Mojang: какие библиотеки нужны на какой ОС. Android ближе всего к Linux. */
    private static boolean rulesAllow(JSONArray rules) {
        if (rules == null || rules.length() == 0) return true;
        boolean allowed = false;
        for (int i = 0; i < rules.length(); i++) {
            JSONObject r = rules.optJSONObject(i);
            if (r == null) continue;
            JSONObject os = r.optJSONObject("os");
            boolean matches = os == null || "linux".equals(os.optString("name"));
            if (matches) allowed = "allow".equals(r.optString("action"));
        }
        return allowed;
    }

    public boolean isInstalled(String versionId) {
        return new File(gameDir, "versions/" + versionId + "/" + versionId + ".jar").exists();
    }
}
