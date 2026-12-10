package com.mylauncher.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Загружает официальный список версий Minecraft Java Edition с серверов Mojang
 * и кэширует его, чтобы лаунчер работал и без интернета.
 */
public class VersionManager {

    public static final String MANIFEST_URL =
            "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";

    public static class Version {
        public final String id;
        public final String type;   // release, snapshot, old_beta, old_alpha
        public final String url;    // ссылка на JSON этой версии
        public final String sha1;

        Version(String id, String type, String url, String sha1) {
            this.id = id;
            this.type = type;
            this.url = url;
            this.sha1 = sha1;
        }

        @Override
        public String toString() {
            if ("release".equals(type)) return id;
            if ("snapshot".equals(type)) return id + "  (снапшот)";
            return id + "  (" + type + ")";
        }
    }

    private final File cacheFile;

    public VersionManager(File gameDir) {
        this.cacheFile = new File(gameDir, "version_manifest_v2.json");
    }

    /** Скачать свежий список (вызывать НЕ в главном потоке). */
    public List<Version> loadOnline() throws Exception {
        String json = Net.getText(MANIFEST_URL);
        FileUtil.writeText(cacheFile, json);
        return parse(json);
    }

    /** Список из кэша, если интернета нет. */
    public List<Version> loadCached() {
        try {
            if (!cacheFile.exists()) return new ArrayList<>();
            return parse(FileUtil.readText(cacheFile));
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private List<Version> parse(String json) throws Exception {
        JSONObject root = new JSONObject(json);
        JSONArray arr = root.getJSONArray("versions");
        List<Version> list = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject v = arr.getJSONObject(i);
            list.add(new Version(
                    v.getString("id"),
                    v.getString("type"),
                    v.getString("url"),
                    v.optString("sha1", null)));
        }
        return list;
    }

    public static List<Version> filter(List<Version> all, boolean snapshots) {
        List<Version> out = new ArrayList<>();
        for (Version v : all) {
            if ("release".equals(v.type) || (snapshots && "snapshot".equals(v.type))) {
                out.add(v);
            }
        }
        return out;
    }
}
