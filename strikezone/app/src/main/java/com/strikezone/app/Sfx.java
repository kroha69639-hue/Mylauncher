package com.strikezone.app;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Random;

/** Звуки генерируются в коде и грузятся в SoundPool. */
final class Sfx {
    static final int PISTOL = 0, SMG = 1, RIFLE = 2, SNIPER = 3, SHOTGUN = 4, KNIFE = 5, HIT = 6, HEAD = 7, KILL = 8, RELOAD = 9,
            CLICK = 10, HURT = 11, ROUND = 12, WIN = 13, LOSE = 14, EMPTY = 15, SWITCH = 16, N = 17;
    private SoundPool sp; private final int[] ids = new int[N]; boolean on = true;
    private final Random rnd = new Random(7);

    Sfx(Context c) {
        try {
            sp = new SoundPool.Builder().setMaxStreams(12).setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
            load(c, PISTOL, burst(0.16f, 700, 0.6f, 22)); load(c, SMG, burst(0.11f, 520, 0.65f, 30));
            load(c, RIFLE, burst(0.22f, 300, 0.7f, 16)); load(c, SNIPER, burst(0.55f, 140, 0.75f, 7));
            load(c, SHOTGUN, burst(0.4f, 200, 0.9f, 9)); load(c, KNIFE, burst(0.14f, 2400, 0.95f, 20));
            load(c, HIT, tone(0.07f, 1500, 0, 40)); load(c, HEAD, tone(0.12f, 2200, 0, 25)); load(c, KILL, tone(0.25f, 900, 600, 9));
            load(c, RELOAD, burst(0.09f, 1800, 0.5f, 30)); load(c, CLICK, tone(0.04f, 1100, 0, 70)); load(c, HURT, tone(0.15f, 160, -60, 14));
            load(c, ROUND, tone(0.3f, 660, 330, 6)); load(c, WIN, tone(0.6f, 520, 780, 3)); load(c, LOSE, tone(0.6f, 330, -150, 3));
            load(c, EMPTY, tone(0.05f, 700, 0, 60)); load(c, SWITCH, burst(0.07f, 1300, 0.6f, 40));
        } catch (Throwable t) { sp = null; }
    }

    private short[] burst(float dur, float f, float noise, float decay) {
        int n = (int) (dur * 22050); short[] s = new short[n]; float lp = 0;
        for (int i = 0; i < n; i++) {
            float t = i / 22050f; float nz = rnd.nextFloat() * 2 - 1; lp += (nz - lp) * Math.min(1f, f / 3000f + 0.05f);
            float tone = (float) Math.sin(2 * Math.PI * f * 0.3f * t * Math.exp(-t * 6));
            float v = (lp * noise + tone * (1 - noise)) * (float) Math.exp(-t * decay) * 1.3f;
            s[i] = (short) (Math.max(-1f, Math.min(1f, v)) * 28000);
        }
        return s;
    }
    private short[] tone(float dur, float f, float slide, float decay) {
        int n = (int) (dur * 22050); short[] s = new short[n]; double ph = 0;
        for (int i = 0; i < n; i++) {
            float t = i / 22050f; ph += 2 * Math.PI * (f + slide * t / dur) / 22050;
            float v = (float) Math.sin(ph) * (float) Math.exp(-t * decay) * 0.8f;
            s[i] = (short) (v * 26000);
        }
        return s;
    }
    private void load(Context c, int id, short[] pcm) throws Exception {
        File f = new File(c.getCacheDir(), "sz" + id + ".wav");
        int len = pcm.length * 2;
        java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(44 + len).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(36 + len).put("WAVE".getBytes()).put("fmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1)
                .putInt(22050).putInt(44100).putShort((short) 2).putShort((short) 16).put("data".getBytes()).putInt(len);
        for (short v : pcm) b.putShort(v);
        FileOutputStream o = new FileOutputStream(f); o.write(b.array()); o.close();
        ids[id] = sp.load(f.getAbsolutePath(), 1);
    }
    void play(int id, float vol) {
        if (sp == null || !on || vol <= 0.01f) return;
        sp.play(ids[id], Math.min(1f, vol), Math.min(1f, vol), 1, 0, 1f);
    }
    void release() { if (sp != null) sp.release(); }
}
