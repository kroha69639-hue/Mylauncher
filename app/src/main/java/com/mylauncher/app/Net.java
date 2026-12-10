package com.mylauncher.app;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Простые сетевые функции без внешних библиотек. */
public final class Net {

    public interface Progress {
        /** done/total в байтах; total может быть -1, если размер неизвестен. */
        void onProgress(long done, long total);
    }

    private Net() {}

    private static HttpURLConnection open(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", "MyLauncher/0.1 (Android)");
        int code = c.getResponseCode();
        if (code != 200) {
            c.disconnect();
            throw new Exception("Сервер ответил кодом " + code + " для " + url);
        }
        return c;
    }

    public static String getText(String url) throws Exception {
        HttpURLConnection c = open(url);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] b = new byte[16384];
            int n;
            while ((n = in.read(b)) != -1) buf.write(b, 0, n);
            return buf.toString(StandardCharsets.UTF_8.name());
        } finally {
            c.disconnect();
        }
    }

    /** Скачать файл; пишет во временный файл и переименовывает в конце. */
    public static void download(String url, File target, Progress progress) throws Exception {
        File parent = target.getParentFile();
        if (parent != null) parent.mkdirs();
        File tmp = new File(target.getPath() + ".part");

        HttpURLConnection c = open(url);
        long total = c.getContentLengthLong();
        try (InputStream in = c.getInputStream();
             OutputStream out = new FileOutputStream(tmp)) {
            byte[] b = new byte[65536];
            long done = 0;
            int n;
            while ((n = in.read(b)) != -1) {
                out.write(b, 0, n);
                done += n;
                if (progress != null) progress.onProgress(done, total);
            }
        } finally {
            c.disconnect();
        }
        if (target.exists()) target.delete();
        if (!tmp.renameTo(target)) {
            throw new Exception("Не удалось сохранить файл " + target.getName());
        }
    }
}
