package com.strikezone.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.opengl.GLES30;
import android.opengl.GLSurfaceView;
import android.view.MotionEvent;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** Экран, ввод, меню, HUD и отрисовка. */
public class GameView extends GLSurfaceView implements GLSurfaceView.Renderer {
    static final int MENU = 0, LOBBY = 1, INV = 2, SETTINGS = 3, GAME = 4, RESULT = 5, LOADING = 6;
    volatile int screen = LOADING; int afterLoad = MENU, loadStep = 0; float loadT = 0; boolean sfxReady = false;

    final Context ctx; final SharedPreferences prefs; Sfx sfx; final Gfx g = new Gfx();
    final Mesh dyn = new Mesh(), tmp = new Mesh(), mapMesh = new Mesh(), fxMesh = new Mesh();
    final Models.InstList botI = new Models.InstList(), vmI = new Models.InstList();
    int w, h; float S = 1, W, H; long last; float time;
    GameMap viewMap; int viewMapId = -1; int radarTex = -1;
    Game game; Game.Input in = new Game.Input();
    int selMap = 0, selDiff = 1, invWeapon = 4; boolean paused, shopOpen, rewardGiven;
    int menuShadowMap = -2; boolean shDirty = true; int coins; float sens = 1f; boolean soundOn = true;
    // графика: «Оптимизация FPS» вкл — выбор качества и лимита; выкл — ULTRA без ограничений
    boolean optOn = true, showFps = false; int quality = 2, fpsCap = 60; float fpsAvg = 60f; int frameNo = 0;
    static final String[] QN = {"Низкая", "Средняя", "Высокая", "ULTRA"};
    static final float[] RS = {0.62f, 0.8f, 1f, 1f};           // масштаб рендера
    static final int[] SHS = {1024, 1536, 2048, 3072};          // размер карты теней
    static final int[] SHE = {3, 2, 1, 1};                      // тени обновляются раз в N кадров
    static final float[] SHR = {45f, 70f, 130f, 1000f};        // радиус теней вокруг камеры
    static final float[] FAR = {75f, 110f, 190f, 300f};         // дальность прорисовки карты
    int degrade = 0;   // аварийное снижение качества на очень слабых телефонах
    int q() { return Math.max(0, (optOn ? quality : 3) - degrade); }
    int[] own = new int[Weapons.COUNT], eq = new int[Weapons.COUNT];
    float tapX, tapY; boolean tapPending;
    // касания
    final int[] role = new int[32]; final float[] lx = new float[32], ly = new float[32];
    float joyOX, joyOY, joyX, joyY; boolean joyOn; boolean fireDown;
    static final int R_NONE = 0, R_MOVE = 1, R_LOOK = 2, R_FIRE = 3;

    public GameView(Context c) {
        super(c); ctx = c;
        setEGLContextClientVersion(3); setEGLConfigChooser(8, 8, 8, 8, 16, 0);
        prefs = c.getSharedPreferences("sz", Context.MODE_PRIVATE);
        coins = prefs.getInt("coins", 1000); sens = prefs.getFloat("sens", 1f); soundOn = prefs.getBoolean("sound", true);
        optOn = prefs.getBoolean("optOn", true); showFps = prefs.getBoolean("showFps", false); quality = prefs.getInt("quality", 2); fpsCap = prefs.getInt("fpsCap", 60);
        for (int i = 0; i < Weapons.COUNT; i++) { own[i] = prefs.getInt("own" + i, 1) | 1; eq[i] = prefs.getInt("eq" + i, 0); }
        setRenderer(this); setPreserveEGLContextOnPause(true);
    }

    void save() {
        SharedPreferences.Editor e = prefs.edit(); e.putInt("coins", coins).putFloat("sens", sens).putBoolean("sound", soundOn).putBoolean("optOn", optOn).putBoolean("showFps", showFps).putInt("quality", quality).putInt("fpsCap", fpsCap);
        for (int i = 0; i < Weapons.COUNT; i++) e.putInt("own" + i, own[i]).putInt("eq" + i, eq[i]);
        e.apply();
    }

    // ------------------------------------------------------------------ ввод
    @Override public boolean onTouchEvent(MotionEvent e) {
        final int act = e.getActionMasked(), ai = e.getActionIndex(), n = Math.min(e.getPointerCount(), 10);
        final int[] id = new int[n]; final float[] x = new float[n], y = new float[n];
        final float kx = w > 0 && getWidth() > 0 ? (float) w / getWidth() : 1f, ky = h > 0 && getHeight() > 0 ? (float) h / getHeight() : 1f;
        for (int i = 0; i < n; i++) { id[i] = e.getPointerId(i); x[i] = e.getX(i) * kx; y[i] = e.getY(i) * ky; }
        queueEvent(() -> touch(act, ai, id, x, y));
        return true;
    }
    boolean back() {
        if (screen == MENU) return false;
        queueEvent(() -> {
            if (screen == GAME) { if (shopOpen) shopOpen = false; else paused = !paused; }
            else if (screen == RESULT) screen = MENU; else screen = MENU;
        });
        return true;
    }
    @Override protected void onSizeChanged(int nw, int nh, int ow, int oh) { super.onSizeChanged(nw, nh, ow, oh); applyScale(); }
    /** масштаб рендера: поверхность меньше экрана на низких настройках (в потоке UI) */
    float dynRes = 1f, dynT = 0f;
    /** адаптивное разрешение: если FPS ниже цели, плавно снижаем масштаб; если запас - возвращаем */
    void adaptRes(float dt) {
        if (screen != GAME || paused) { dynT = 0; return; }
        dynT += dt; if (dynT < 2.0f) return; dynT = 0;
        float target = optOn ? (fpsCap > 0 ? fpsCap : 60f) : 20f;     // на ULTRA хотя бы ~20, иначе снижаем
        float floor = optOn ? 0.6f : 0.4f, nd = dynRes;
        if (fpsAvg < target * 0.82f) {
            if (dynRes > floor + 0.001f) nd = Math.max(floor, dynRes - 0.12f);
            else if (degrade < 3 && fpsAvg < 16f) { degrade++; dynT = -2f; }   // совсем слабое устройство: понижаем пресет
        } else if (fpsAvg > (optOn ? target * 0.97f : 28f)) {
            if (degrade > 0) { degrade--; dynT = -4f; } else if (dynRes < 1f) nd = Math.min(1f, dynRes + 0.06f);
        }
        if (nd != dynRes) { dynRes = nd; applyScale(); }
    }
    void applyScale() {
        final float sc = RS[q()] * dynRes;
        post(() -> { int vw = getWidth(), vh = getHeight(); if (vw <= 0 || vh <= 0) return;
            if (sc >= 0.999f) getHolder().setSizeFromLayout(); else getHolder().setFixedSize(Math.round(vw * sc), Math.round(vh * sc)); });
    }
    void applyQuality() { menuShadowMap = -2; shDirty = true; g.qual = q(); g.setShadowSize(SHS[q()]); applyScale(); }
    void pauseGame() { if (screen == GAME) paused = true; save(); }

    private boolean inCircle(float x, float y, float cx, float cy, float r) { float dx = x - cx, dy = y - cy; return dx * dx + dy * dy <= r * r; }
    private float[] fireBtn() { return new float[]{W - 150, 540, 85}; }
    private float[] jumpBtn() { return new float[]{W - 130, 370, 50}; }
    private float[] reloadBtn() { return new float[]{W - 300, 630, 46}; }
    private float[] scopeBtn() { return new float[]{W - 300, 470, 46}; }

    void touch(int act, int ai, int[] id, float[] x, float[] y) {
        boolean overlay = screen != GAME || paused || shopOpen;
        if (overlay) {
            if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_POINTER_UP) { tapX = x[ai] / S; tapY = y[ai] / S; tapPending = true; }
            if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) { java.util.Arrays.fill(role, 0); fireDown = false; joyOn = false; in.mx = in.mz = 0; }
            return;
        }
        if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_POINTER_DOWN) {
            int pid = id[ai]; float px = x[ai] / S, py = y[ai] / S; if (pid >= 32) return;
            lx[pid] = x[ai]; ly[pid] = y[ai]; role[pid] = R_NONE;
            Actor p = game.player;
            float[] f = fireBtn(), j = jumpBtn(), r = reloadBtn(), s = scopeBtn();
            if (px > W - 80 && py < 80) { paused = true; return; }
            if (game.phase == Game.PH_BUY && px > W / 2 - 110 && px < W / 2 + 110 && py > 100 && py < 150) { shopOpen = true; return; }
            for (int k = 0; k < 3; k++) {
                float bx = W / 2 - 190 + k * 130;
                if (px > bx && px < bx + 120 && py > 655 && py < 705) { in.switchTo = k; return; }
            }
            if (inCircle(px, py, f[0], f[1], f[2] + 20)) { role[pid] = R_FIRE; fireDown = true; return; }
            if (inCircle(px, py, j[0], j[1], j[2] + 15)) { in.jump = true; return; }
            if (inCircle(px, py, r[0], r[1], r[2] + 15)) { in.reload = true; return; }
            if (Weapons.ZOOM[p.curW()] > 1 && inCircle(px, py, s[0], s[1], s[2] + 15)) { in.scopeToggle = true; return; }
            if (px < W * 0.42f && !joyOn) { role[pid] = R_MOVE; joyOn = true; joyOX = joyX = px; joyOY = joyY = py; return; }
            role[pid] = R_LOOK; return;
        }
        if (act == MotionEvent.ACTION_MOVE) {
            for (int i = 0; i < id.length; i++) {
                int pid = id[i]; if (pid >= 32) continue;
                if (role[pid] == R_MOVE) {
                    joyX = x[i] / S; joyY = y[i] / S;
                    float dx = (joyX - joyOX) / 70f, dy = (joyY - joyOY) / 70f, l = (float) Math.sqrt(dx * dx + dy * dy);
                    if (l > 1) { dx /= l; dy /= l; }
                    in.mx = dx; in.mz = -dy;
                } else if (role[pid] == R_LOOK || role[pid] == R_FIRE) {
                    float k = 0.0034f * sens / (game.player.scoped ? Math.max(1f, Weapons.ZOOM[game.player.curW()]) : 1f);
                    in.lookX += (x[i] - lx[pid]) * k; in.lookY += (y[i] - ly[pid]) * k; lx[pid] = x[i]; ly[pid] = y[i];
                }
            }
            return;
        }
        if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_POINTER_UP || act == MotionEvent.ACTION_CANCEL) {
            int pid = id[ai]; if (pid >= 32) return;
            if (role[pid] == R_FIRE) fireDown = false;
            if (role[pid] == R_MOVE) { joyOn = false; in.mx = in.mz = 0; }
            role[pid] = R_NONE;
            if (act != MotionEvent.ACTION_POINTER_UP) { java.util.Arrays.fill(role, 0); fireDown = false; joyOn = false; in.mx = in.mz = 0; }
        }
    }

    // ------------------------------------------------------------------ GL
    @Override public void onSurfaceCreated(GL10 gl, EGLConfig c) {
        g.SH = SHS[q()]; g.init(); g.qual = q(); menuShadowMap = -2; shDirty = true; sfx = null; sfxReady = false; last = System.nanoTime(); viewMapId = -1; radarTex = -1;
        afterLoad = screen == GAME ? GAME : MENU; screen = LOADING; loadStep = 0; loadT = 0;
    }
    @Override public void onSurfaceChanged(GL10 gl, int ww, int hh) { w = ww; h = hh; S = hh / 720f; W = ww / S; H = 720; GLES30.glViewport(0, 0, ww, hh); }

    void loadMap(int id) {
        if (viewMapId == id) return;
        viewMapId = id; viewMap = GameMap.build(id); mapMesh.reset(); viewMap.buildMesh(mapMesh); g.uploadStatic(mapMesh);
        Bitmap bm = Bitmap.createBitmap(viewMap.W, viewMap.H, Bitmap.Config.ARGB_8888);
        for (int z = 0; z < viewMap.H; z++) for (int x = 0; x < viewMap.W; x++) bm.setPixel(x, z, viewMap.h(x, z) > 0.6f ? 0xffc8d0da : 0x66101820);
        radarTex = g.makeTexture(bm, true); bm.recycle();
    }

    @Override public void onDrawFrame(GL10 gl) {
        long now = System.nanoTime(); float dt = Math.min(0.05f, (now - last) / 1e9f); last = now; time += dt; frameNo++;
        if (dt > 0.0005f) fpsAvg += (1f / Math.max(dt, 0.0005f) - fpsAvg) * 0.05f;
        if (g.qual != q()) applyQuality();
        adaptRes(dt);
        if (screen == LOADING) { drawLoading(dt); return; }
        if (screen != GAME) loadMap(screen == MENU ? 0 : selMap);
        GLES30.glClearColor(0, 0, 0, 1); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT | GLES30.GL_DEPTH_BUFFER_BIT);
        if (screen == GAME && game != null) drawGame(dt); else drawMenuScene();
        if (showFps) { g.begin2D(w, h); txt("FPS " + Math.round(fpsAvg) + "  " + QN[q()], 14, 8, 24, 0xff7dff9a, 0); g.flush(); }
        if (sfx != null) sfx.on = soundOn;
        tapPending = false;
        if (optOn && fpsCap > 0) {                      // лимит FPS (экономит батарею и нагрев)
            long target = 1000000000L / fpsCap, el = System.nanoTime() - now;
            if (el < target - 1500000L) { try { Thread.sleep((target - el) / 1000000L - 1); } catch (InterruptedException ignored) { } }
        }
    }

    static final String[] TIPS = {"Попадание в голову наносит намного больше урона", "Броня поглощает половину урона", "Нож убивает за два удара и приносит больше денег",
            "Снайперка точна только с прицелом, нажмите кнопку ПРИЦЕЛ", "Покупайте оружие в начале раунда, пока идёт закупка", "Двигайтесь и стреляйте с укрытия: боты хорошо целятся"};
    void loadProps() {
        if (Models.loaded) { if (!g.uploaded) g.uploadProps(); return; }
        try {
            java.io.InputStream is = ctx.getAssets().open("models.bin");
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream(1 << 20); byte[] buf = new byte[65536]; int n;
            while ((n = is.read(buf)) > 0) bo.write(buf, 0, n);
            is.close(); Models.loadProps(bo.toByteArray(), 0);
            is = ctx.getAssets().open("bodies.bin"); bo.reset(); while ((n = is.read(buf)) > 0) bo.write(buf, 0, n); is.close(); Models.loadProps(bo.toByteArray(), Models.P_BODY); g.uploadProps();
            is = ctx.getAssets().open("guns.bin"); bo.reset(); while ((n = is.read(buf)) > 0) bo.write(buf, 0, n); is.close(); Weapons.loadGuns(bo.toByteArray());
        } catch (Exception e) { android.util.Log.e("SZ", "models", e); }
    }
    void drawLoading(float dt) {
        loadT += dt;
        String what = "Подготовка";
        switch (loadStep) {
            case 0: what = "Шрифты и интерфейс"; break;
            case 1: what = "Звуки"; if (frameOK()) { sfx = new Sfx(ctx); sfx.on = soundOn; sfxReady = true; } break;
            case 2: what = "Карты"; loadMap(0); break;
            case 3: what = "Шейдеры и тени"; if (g.shadowBegin(viewMap)) { g.drawStatic(); g.shadowEnd(w, h); } GLES30.glViewport(0, 0, w, h); g.drawSky(viewMap, 0, 0, 65, (float) w / h, 0); g.begin3D(Gfx.mul(Gfx.perspective(65, (float) w / h, 0.2f, 300f), Gfx.view(5, 5, 5, 0, -0.3f)), viewMap, 5, 5, 5, 0.008f, 0.8f, false); g.drawStatic(); break;
            case 4: what = "Оружие и персонажи"; loadProps(); tmp.reset(); for (int i = 0; i < Weapons.COUNT; i++) Weapons.model(tmp, i, 0); break;
            default: what = "Готово"; break;
        }
        loadStep++;
        float prog = Math.min(1f, Math.max(loadStep / 6f, 0f) * 0.7f + Math.min(1f, loadT / 2.2f) * 0.3f);
        if (loadStep >= 6 && loadT > 2.0f) { screen = afterLoad; return; }
        GLES30.glClearColor(0.03f, 0.04f, 0.07f, 1); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT | GLES30.GL_DEPTH_BUFFER_BIT);
        g.begin2D(w, h);
        g.gradV(0, 0, w, h, 0xff0b1020, 0xff1d2a45);
        for (int i = 0; i < 9; i++) { float k = (i * 0.13f + time * 0.03f) % 1f; g.line((k * W - 120) * S, h, (k * W + 220) * S, 0, 2 * S, 0x10ffffff); }
        txt("STRIKE", W / 2 - 18, 190, 120, 0xffffffff, 2); txt("ZONE", W / 2 + 18, 190, 120, 0xffff8a2a, 0);
        g.rect((W / 2 - 230) * S, 330 * S, 460 * S, 4 * S, 0xffff8a2a);
        txt("Тактический шутер 5 на 5", W / 2, 345, 30, 0xffb8d0ff, 1);
        float bw = 560, bx = W / 2 - bw / 2, by = 560;
        g.rect(bx * S, by * S, bw * S, 18 * S, 0x66000000); g.rect(bx * S, by * S, bw * prog * S, 18 * S, 0xffff8a2a); g.rect(bx * S, by * S, bw * prog * S, 6 * S, 0x66ffffff);
        g.frame(bx * S, by * S, bw * S, 18 * S, 2 * S, 0x66ffffff);
        txt(what + "...  " + (int) (prog * 100) + "%", W / 2, 586, 26, 0xffffffff, 1);
        txt(TIPS[((int) (loadT / 2.2f) + 1) % TIPS.length], W / 2, 650, 24, 0xccb8d0ff, 1);
        g.flush();
    }
    private boolean frameOK() { return true; }

    // ---------- 3D-сцена меню
    void drawMenuScene() {
        float a = time * 0.12f, cx = viewMap.W / 2f, cz = viewMap.H / 2f, rr = Math.min(viewMap.W, viewMap.H) * 0.5f;
        float ex = cx + (float) Math.sin(a) * rr, ez = cz - (float) Math.cos(a) * rr, ey = 7f + (float) Math.sin(time * 0.1f) * 1.5f;
        float yaw = (float) Math.atan2(cx - ex, -(cz - ez)) + 0.25f, pit = -0.22f, asp = (float) w / h;
        if (menuShadowMap != viewMapId && g.shadowBegin(viewMap)) { g.drawStatic(); g.shadowEnd(w, h); menuShadowMap = viewMapId; shDirty = true; }
        GLES30.glViewport(0, 0, w, h);
        g.drawSky(viewMap, yaw, pit, 65, asp, time);
        float[] vp = Gfx.mul(Gfx.perspective(65, asp, 0.2f, 300f), Gfx.view(ex, ey, ez, yaw, pit));
        g.begin3D(vp, viewMap, ex, ey, ez, 0.008f, 0.8f, false); g.drawStatic();
        if (screen == INV || screen == MENU) drawPreview();
        g.begin2D(w, h);
        if (screen == MENU || screen == LOBBY || screen == INV || screen == SETTINGS || screen == RESULT) { g.gradV(0, 0, w, h * 0.45f, 0x55000000, 0x00000000); g.gradV(0, h * 0.55f, w, h * 0.45f, 0x00000000, 0x99000000); }
        if (screen == MENU) uiMenu(); else if (screen == LOBBY) uiLobby(); else if (screen == INV) uiInv(); else if (screen == SETTINGS) uiSettings(); else if (screen == RESULT) uiResult();
        g.flush();
    }

    void drawPreview() {
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT);
        int pw = screen == MENU ? Weapons.AR7 : invWeapon;
        dyn.reset(); dyn.translate(screen == MENU ? 0.55f : 0.45f, -0.05f, screen == MENU ? -1.55f : -1.75f); dyn.rotY(time * 35 % 360 - 20); dyn.rotX(10);
        Weapons.model(dyn, pw, eq[pw]);
        float[] vp = Gfx.perspective(45, (float) w / h, 0.05f, 20f);
        g.begin3D(vp, viewMap, 0, 0, 0, 0f, 0.6f, true); g.drawDyn(dyn);
    }

    // ---------- UI-кирпичики
    int tint(int c) { return c; }
    boolean button(float x, float y, float bw, float bh, String label, int col) { return button(x, y, bw, bh, label, col, 30); }
    static int shade(int c, float k) {
        int r = Math.min(255, (int) (((c >> 16) & 255) * k)), gg = Math.min(255, (int) (((c >> 8) & 255) * k)), b = Math.min(255, (int) ((c & 255) * k));
        return (c & 0xff000000) | (r << 16) | (gg << 8) | b;
    }
    boolean button(float x, float y, float bw, float bh, String label, int col, float size) {
        boolean hit = tapPending && tapX >= x && tapX <= x + bw && tapY >= y && tapY <= y + bh;
        g.gradV(x * S, y * S, bw * S, bh * S, shade(col, 1.25f), shade(col, 0.78f));
        g.rect(x * S, y * S, bw * S, 2 * S, 0x66ffffff); g.rect(x * S, (y + bh - 3) * S, bw * S, 3 * S, 0x55000000); g.rect(x * S, y * S, 5 * S, bh * S, 0xffff8a2a);
        g.frame(x * S, y * S, bw * S, bh * S, 1.5f * S, 0x44ffffff);
        g.text(label, (x + bw / 2 + 2) * S, (y + bh / 2 - size / 2) * S, size * S, 0xffffffff, 1);
        if (hit) { tapPending = false; if (sfx != null) sfx.play(Sfx.CLICK, 0.6f); }
        return hit;
    }
    void panel(float x, float y, float pw, float ph) { g.gradV(x * S, y * S, pw * S, ph * S, 0xcc141c2c, 0xcc0a0f18); g.rect(x * S, y * S, pw * S, 3 * S, 0xffff8a2a); g.frame(x * S, y * S, pw * S, ph * S, 1.5f * S, 0x44ffffff); }
    void txt(String s, float x, float y, float size, int col, int al) { g.text(s, x * S, y * S, size * S, col, al); }
    void coinsBar() { panel(W - 230, 16, 214, 50); txt("Монеты: " + coins, W - 123, 26, 30, 0xffffd24a, 1); }

    void uiMenu() {
        g.gradV(0, 0, 560 * S, h, 0xdd070b14, 0xaa0b1424);
        g.rect(560 * S, 0, 3 * S, h, 0x55ff8a2a);
        txt("STRIKE", 60, 70, 100, 0xffffffff, 0); txt("ZONE", 60, 160, 100, 0xffff8a2a, 0);
        g.rect(64 * S, 275 * S, 200 * S, 4 * S, 0xffff8a2a);
        txt("Тактический шутер 5 на 5", 64, 290, 26, 0xffb8d0ff, 0);
        coinsBar();
        if (button(60, 360, 420, 82, "ИГРАТЬ", 0xff2d7ad6, 40)) screen = LOBBY;
        if (button(60, 458, 420, 66, "ИНВЕНТАРЬ", 0xff33415a, 30)) screen = INV;
        if (button(60, 540, 420, 66, "НАСТРОЙКИ", 0xff33415a, 30)) screen = SETTINGS;
        txt("Версия 1.1  |  оригинальная игра", 64, 665, 20, 0x99ffffff, 0);
        txt(Weapons.NAME[Weapons.AR7], W - 60, 600, 40, 0xffffffff, 2); txt(Weapons.KIND[Weapons.AR7] + "  |  скин: " + Weapons.SKIN_NAME[eq[Weapons.AR7]], W - 60, 650, 22, 0xffb8d0ff, 2);
    }

    static final String[] DIFF = {"Лёгкая", "Средняя", "Сложная"};
    void uiLobby() {
        coinsBar(); txt("ЛОББИ", 60, 30, 54, 0xffffffff, 0);
        txt("Карта", 60, 110, 30, 0xffb8d0ff, 0);
        for (int i = 0; i < GameMap.COUNT; i++) {
            if (button(60, 150 + i * 92, 380, 80, GameMap.NAME[i], i == selMap ? 0xdd2d7ad6 : 0xcc33415a, 30)) selMap = i;
        }
        panel(60, 430, 380, 80); txt(GameMap.INFO[selMap], 70, 440, 21, 0xddffffff, 0);
        txt("Сложность ботов", 480, 110, 30, 0xffb8d0ff, 0);
        for (int i = 0; i < 3; i++) if (button(480 + i * 150, 150, 140, 60, DIFF[i], i == selDiff ? 0xdd2d7ad6 : 0xcc33415a, 26)) selDiff = i;
        panel(480, 240, 220, 270); panel(720, 240, 220, 270);
        txt("АЛЬФА", 590, 250, 30, 0xff6fb1ff, 1); txt("БРАВО", 830, 250, 30, 0xffff8a6a, 1);
        String[] a = {"Вы", "Макс", "Ворон", "Шторм", "Лис"}, b = {"Каин", "Рэй", "Зевс", "Вольт", "Тень"};
        for (int i = 0; i < 5; i++) { txt(a[i], 590, 295 + i * 42, 28, i == 0 ? 0xffffe27a : 0xffffffff, 1); txt(b[i], 830, 295 + i * 42, 28, 0xffffffff, 1); }
        txt("Первый до " + Game.WIN_SCORE + " побед в раундах", 480, 520, 24, 0xccffffff, 0);
        if (button(60, 580, 260, 80, "В БОЙ", 0xdd2fa84a, 40)) startMatch();
        if (button(340, 580, 160, 80, "Назад", 0xcc33415a, 30)) screen = MENU;
    }

    void startMatch() {
        game = new Game(selMap, selDiff, eq.clone()); loadMap(selMap); screen = GAME; paused = false; shopOpen = true; rewardGiven = false;
        in = new Game.Input(); fireDown = false; joyOn = false; java.util.Arrays.fill(role, 0);
    }

    void uiInv() {
        coinsBar(); txt("ИНВЕНТАРЬ", 40, 24, 50, 0xffffffff, 0);
        for (int i = 0; i < Weapons.COUNT; i++) {
            int col = i < 4 ? 40 : 40; float y = 100 + i * 66;
            if (button(col, y, 300, 58, Weapons.NAME[i], i == invWeapon ? 0xdd2d7ad6 : 0xcc33415a, 28)) invWeapon = i;
        }
        int wp = invWeapon;
        txt(Weapons.KIND[wp], 560, 110, 28, 0xffb8d0ff, 1);
        panel(380, 470, 400, 220);
        String[] st = {"Урон", "Темп", "Магазин", "Дальность"};
        String[] vv = {wp == Weapons.BREAKER ? (int) Weapons.DMG[wp] + " x" + Weapons.PELLET[wp] : "" + (int) Weapons.DMG[wp], (int) (1f / Weapons.RATE[wp] * 60) + " в мин", Weapons.MAG[wp] == 0 ? "-" : Weapons.MAG[wp] + "/" + Weapons.RES[wp], (int) Weapons.RANGE[wp] + " м"};
        for (int i = 0; i < 4; i++) { txt(st[i], 400, 485 + i * 48, 28, 0xffb8d0ff, 0); txt(vv[i], 760, 485 + i * 48, 28, 0xffffffff, 2); }
        panel(800, 90, 440, 520); txt("Скины", 1020, 100, 34, 0xffffffff, 1);
        for (int s = 0; s < Weapons.SKIN.length; s++) {
            float y = 150 + s * 88; boolean owned = (own[wp] & (1 << s)) != 0, eqd = eq[wp] == s;
            int sw = 0xff000000 | Weapons.SKIN[s][0]; g.rect(820 * S, (y + 6) * S, 40 * S, 62 * S, sw);
            String lab = Weapons.SKIN_NAME[s] + (eqd ? "  (выбран)" : owned ? "" : "  " + Weapons.SKIN_PRICE[s]);
            if (button(870, y, 350, 74, lab, eqd ? 0xdd2fa84a : owned ? 0xcc33415a : (coins >= Weapons.SKIN_PRICE[s] ? 0xcc8a6a1a : 0xcc3a2a2a), 28)) {
                if (owned) eq[wp] = s;
                else if (coins >= Weapons.SKIN_PRICE[s]) { coins -= Weapons.SKIN_PRICE[s]; own[wp] |= 1 << s; eq[wp] = s; }
                save();
            }
        }
        if (button(40, 640, 300, 60, "Назад", 0xcc33415a, 28)) screen = MENU;
    }

    void uiSettings() {
        coinsBar(); txt("НАСТРОЙКИ", 60, 30, 54, 0xffffffff, 0);
        int B = 0xcc33415a, ON = 0xcc2f8f4e;
        txt("Чувствительность: " + String.format(java.util.Locale.US, "%.1f", sens), 60, 120, 32, 0xffffffff, 0);
        if (button(560, 112, 70, 54, "-", B, 34)) { sens = Math.max(0.4f, sens - 0.1f); save(); }
        if (button(650, 112, 70, 54, "+", B, 34)) { sens = Math.min(3f, sens + 0.1f); save(); }
        txt("Звук: " + (soundOn ? "вкл" : "выкл"), 60, 190, 32, 0xffffffff, 0);
        if (button(560, 182, 160, 54, soundOn ? "Выключить" : "Включить", B, 24)) { soundOn = !soundOn; save(); }
        txt("Оптимизация FPS: " + (optOn ? "вкл" : "выкл"), 60, 260, 32, 0xffffffff, 0);
        if (button(560, 252, 220, 54, optOn ? "Выключить" : "Включить", optOn ? ON : B, 24)) { optOn = !optOn; save(); }
        if (optOn) {
            txt("Графика:", 60, 330, 32, 0xffffffff, 0);
            for (int i = 0; i < 3; i++) if (button(560 + i * 175, 322, 165, 54, QN[i], quality == i ? ON : B, 24)) { quality = i; save(); }
            txt("Лимит FPS:", 60, 400, 32, 0xffffffff, 0);
            int[] caps = {30, 60};
            for (int i = 0; i < 2; i++) if (button(560 + i * 175, 392, 165, 54, caps[i] + " FPS", fpsCap == caps[i] ? ON : B, 24)) { fpsCap = caps[i]; save(); }
        } else {
            txt("Режим ULTRA: лучшие тени, текстуры и дальность,", 60, 330, 28, 0xffffd24a, 0);
            txt("без лимита FPS. Включите оптимизацию, если игра тормозит.", 60, 368, 28, 0xffffd24a, 0);
        }
        txt("Показывать FPS: " + (showFps ? "вкл" : "выкл"), 60, 470, 32, 0xffffffff, 0);
        if (button(560, 462, 160, 54, showFps ? "Выключить" : "Включить", B, 24)) { showFps = !showFps; save(); }
        txt("Управление: левый стик - движение, правая часть - обзор, большая кнопка - огонь.", 60, 545, 24, 0xccffffff, 0);
        if (button(60, 610, 260, 70, "Назад", B, 30)) screen = MENU;
    }

    void uiResult() {
        Game gm = game; if (gm == null) { screen = MENU; return; }
        boolean win = gm.matchWon;
        txt(win ? "ПОБЕДА" : "ПОРАЖЕНИЕ", W / 2, 20, 80, win ? 0xff6aff8a : 0xffff6a6a, 1);
        txt(gm.score[0] + " : " + gm.score[1], W / 2, 110, 56, 0xffffffff, 1);
        txt("Награда: +" + (int) gm.matchRewardCoins + " монет", W / 2, 180, 32, 0xffffd24a, 1);
        panel(W / 2 - 400, 230, 800, 340);
        txt("Игрок", W / 2 - 380, 238, 26, 0xffb8d0ff, 0); txt("У", W / 2 + 150, 238, 26, 0xffb8d0ff, 1); txt("С", W / 2 + 250, 238, 26, 0xffb8d0ff, 1);
        int row = 0;
        for (int t = 0; t < 2; t++) {
            java.util.ArrayList<Actor> l = new java.util.ArrayList<>(); for (Actor a : gm.all) if (a.team == t) l.add(a);
            l.sort((p, q) -> q.kills - p.kills);
            for (Actor a : l) {
                float y = 275 + row * 29; int col = a.player ? 0xffffe27a : t == 0 ? 0xff9fd0ff : 0xffffa890;
                txt((t == 0 ? "А " : "Б ") + a.name, W / 2 - 380, y, 24, col, 0); txt("" + a.kills, W / 2 + 150, y, 24, col, 1); txt("" + a.deaths, W / 2 + 250, y, 24, col, 1); row++;
            }
        }
        if (button(W / 2 - 330, 600, 300, 76, "В меню", 0xcc33415a, 32)) screen = MENU;
        if (button(W / 2 + 30, 600, 300, 76, "Ещё раз", 0xdd2fa84a, 32)) startMatch();
    }

    // ------------------------------------------------------------------ игра
    void drawGame(float dt) {
        Game gm = game; Actor p = gm.player;
        if (!paused) { in.fire = fireDown && !shopOpen; gm.sens = sens; gm.update(dt, in); in.jump = false; }
        handleEvents(gm);
        if (gm.phase == Game.PH_OVER && !rewardGiven) {
            rewardGiven = true; coins += (int) gm.matchRewardCoins; save(); screen = RESULT; return;
        }
        if (gm.phase == Game.PH_BUY && gm.phaseT > Game.BUY_TIME - 0.05f) shopOpen = p.alive;
        Actor va = gm.viewActor();
        float fov = 70f; if (va == p && gm.scopeT > 0.01f) fov = 70f / (1f + (Weapons.ZOOM[p.curW()] - 1f) * gm.scopeT);
        float sh = gm.shake * 0.02f, yaw = va.yaw + (float) Math.sin(time * 53) * sh, pit = va.pitch + (float) Math.cos(time * 61) * sh;
        float ex = va.x, ey = va.y + 1.6f, ez = va.z;
        if (va.alive && va.player) ey += (float) Math.abs(Math.sin(gm.vmBob)) * 0.025f;
        GameMap m = gm.map;
        dyn.reset(); botI.clear(); drawActors(gm, va); fxMesh.reset(); Models.fx(fxMesh, gm);
        float asp = (float) w / h;
        if ((shDirty || frameNo % SHE[q()] == 0) && g.shadowBegin(m)) { shDirty = false; menuShadowMap = -2; g.drawStaticNear(ex, ez, SHR[q()]); g.drawDyn(dyn); g.drawProps(botI, true); g.shadowEnd(w, h); }
        GLES30.glViewport(0, 0, w, h);
        g.drawSky(m, yaw, pit, fov, asp, time);
        float[] vp = Gfx.mul(Gfx.perspective(fov, asp, 0.08f, FAR[q()] + 20f), Gfx.view(ex, ey, ez, yaw, pit));
        g.begin3D(vp, m, ex, ey, ez, 0.008f, 0.8f, false); g.drawStaticView(ex, ez, yaw, fov, asp, FAR[q()]);
        g.setMode(2, true); g.drawDyn(dyn); g.drawProps(botI, false); g.setMode(0, false); g.drawDyn(fxMesh);
        if (va == p && p.alive && gm.scopeT < 0.6f) drawViewmodel(gm, p);
        g.begin2D(w, h); hud(gm, va); g.flush();
    }

    void handleEvents(Game gm) {
        Actor p = gm.player;
        for (int[] ev : gm.events) {
            switch (ev[0]) {
                case Game.EV_SHOT: {
                    int wp = ev[1]; int snd = wp == Weapons.KNIFE ? Sfx.KNIFE : wp == Weapons.P9 || wp == Weapons.HAWK ? Sfx.PISTOL : wp == Weapons.VECTOR ? Sfx.SMG : wp == Weapons.LONGSHOT ? Sfx.SNIPER : wp == Weapons.BREAKER ? Sfx.SHOTGUN : Sfx.RIFLE;
                    float vol = ev[2] == 0 ? 1f : 1f / (1f + (ev[2] - 1) * 0.09f); sfx.play(snd, vol * 0.9f); break; }
                case Game.EV_HIT: sfx.play(ev[1] == 1 ? Sfx.HEAD : Sfx.HIT, 0.8f); break;
                case Game.EV_KILL: sfx.play(Sfx.KILL, 0.9f); break;
                case Game.EV_HURT: sfx.play(Sfx.HURT, 0.9f); break;
                case Game.EV_RELOAD: sfx.play(Sfx.RELOAD, 0.8f); break;
                case Game.EV_ROUND: sfx.play(Sfx.ROUND, 0.6f); break;
                case Game.EV_WIN: sfx.play(Sfx.WIN, 0.8f); break;
                case Game.EV_LOSE: sfx.play(Sfx.LOSE, 0.8f); break;
                case Game.EV_EMPTY: sfx.play(Sfx.EMPTY, 0.7f); break;
                case Game.EV_SWITCH: sfx.play(Sfx.SWITCH, 0.7f); break;
                default: break;
            }
        }
        gm.events.clear();
    }

    void drawActors(Game gm, Actor va) {
        for (Actor a : gm.all) {
            if (a == va && a.player) continue;
            if (a == va && !a.alive) continue;
            float ddx = a.x - va.x, ddz = a.z - va.z, dd2 = ddx * ddx + ddz * ddz;
            if (dd2 > 625f) { float fwd = ddx * (float) Math.sin(va.yaw) - ddz * (float) Math.cos(va.yaw); if (fwd < 0) continue; }   // далеко и позади — не рисуем
            if (dd2 > FAR[q()] * FAR[q()]) continue;
            Models.bot(dyn, botI, a, va.team, a == va);
        }
    }

    void drawViewmodel(Game gm, Actor p) {
        Mesh m = tmp; m.reset();
        vmI.clear(); Models.viewmodel(m, vmI, p, gm.vmBob, gm.vmKick);
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT);
        g.begin3D(Gfx.perspective(60, (float) w / h, 0.02f, 5f), gm.map, 0, 0, 0, 0f, 0.6f, true); g.drawDyn(m); g.drawProps(vmI, false);
    }

    // ------------------------------------------------------------------ HUD
    void hud(Game gm, Actor va) {
        Actor p = gm.player;
        float cx = W / 2;
        // перекрестие / прицел
        if (va == p && p.alive) {
            if (gm.scopeT > 0.6f) {
                float side = (W - H) / 2f; g.rect(0, 0, side * S, h, 0xff000000); g.rect((W - side) * S, 0, side * S, h, 0xff000000);
                g.rect(side * S, (H / 2 - 1) * S, H * S, 2 * S, 0xcc000000); g.rect((cx - 1) * S, 0, 2 * S, h, 0xcc000000);
            } else {
                int c = 0xddffffff; float gap = 6 + (gm.vmKick * 6);
                g.rect((cx - gap - 12) * S, (H / 2 - 1) * S, 12 * S, 2 * S, c); g.rect((cx + gap) * S, (H / 2 - 1) * S, 12 * S, 2 * S, c);
                g.rect((cx - 1) * S, (H / 2 - gap - 12) * S, 2 * S, 12 * S, c); g.rect((cx - 1) * S, (H / 2 + gap) * S, 2 * S, 12 * S, c);
            }
            if (gm.hitMark > 0) { int c = ((int) (gm.hitMark * 255) << 24) | 0xff4040; float d = 10; g.line((cx - d - 6) * S, (H / 2 - d - 6) * S, (cx - d) * S, (H / 2 - d) * S, 3 * S, c); g.line((cx + d + 6) * S, (H / 2 - d - 6) * S, (cx + d) * S, (H / 2 - d) * S, 3 * S, c); g.line((cx - d - 6) * S, (H / 2 + d + 6) * S, (cx - d) * S, (H / 2 + d) * S, 3 * S, c); g.line((cx + d + 6) * S, (H / 2 + d + 6) * S, (cx + d) * S, (H / 2 + d) * S, 3 * S, c); }
        }
        if (gm.hurtFlash > 0) { int a = (int) (gm.hurtFlash * 110); g.rect(0, 0, w, h, (a << 24) | 0xff0000); }
        // радар
        float rw = 190, rh = rw * gm.map.H / gm.map.W;
        g.rect(16 * S, 16 * S, rw * S, rh * S, 0x88000000); g.tex(radarTex, 16 * S, 16 * S, rw * S, rh * S, 0xffffffff);
        for (Actor a : gm.all) {
            if (!a.alive) continue; boolean ally = a.team == va.team; boolean vis = ally;
            if (!ally) { for (Actor b : gm.all) if (b.alive && b.team == va.team && !b.player && b.sees && b.target == a) vis = true; if (gm.map.los(va.x, va.y + 1.6f, va.z, a.x, a.y + 1.3f, a.z)) vis = true; }
            if (!vis) continue;
            float rx = 16 + a.x / gm.map.W * rw, ry = 16 + a.z / gm.map.H * rh;
            g.disc(rx * S, ry * S, (a == va ? 5 : 3.5f) * S, a == va ? 0xffffe040 : ally ? 0xff4aa3ff : 0xffff4040);
            if (a == va) g.line(rx * S, ry * S, (rx + (float) Math.sin(a.yaw) * 12) * S, (ry - (float) Math.cos(a.yaw) * 12) * S, 2 * S, 0xffffe040);
        }
        // верхняя плашка
        panel(cx - 190, 10, 380, 72);
        txt("" + gm.score[0], cx - 120, 14, 46, 0xff6fb1ff, 1); txt("" + gm.score[1], cx + 120, 14, 46, 0xffff8a6a, 1);
        int secs = Math.max(0, (int) Math.ceil(gm.phaseT)); txt(secs / 60 + ":" + (secs % 60 < 10 ? "0" : "") + secs % 60, cx, 10, 42, 0xffffffff, 1);
        txt("Раунд " + gm.round + "  |  " + gm.alive(0) + " vs " + gm.alive(1), cx, 56, 22, 0xccffffff, 1);
        // фраги
        for (int i = 0; i < gm.feed.size(); i++) { Game.Feed f = gm.feed.get(i); txt(f.text, W - 100, 90 + i * 28, 22, 0xff000000 | f.color, 2); }
        // пауза
        g.rect((W - 70) * S, 14 * S, 54 * S, 54 * S, 0x88000000); g.rect((W - 56) * S, 28 * S, 8 * S, 26 * S, 0xffffffff); g.rect((W - 38) * S, 28 * S, 8 * S, 26 * S, 0xffffffff);
        // здоровье
        panel(16, 600, 270, 104);
        txt("HP", 28, 606, 30, 0xffffffff, 0); g.rect(84 * S, 612 * S, 190 * S, 18 * S, 0x66000000); g.rect(84 * S, 612 * S, 190 * S * Math.max(0, va.hp) / 100f, 18 * S, va.hp > 35 ? 0xff3fcf5a : 0xffe04040);
        txt((int) Math.ceil(va.hp) + "", 28, 640, 30, 0xffffffff, 0);
        txt("БР", 100, 640, 26, 0xffb8d0ff, 0); g.rect(150 * S, 650 * S, 124 * S, 14 * S, 0x66000000); g.rect(150 * S, 650 * S, 124 * S * Math.max(0, va.armor) / 100f, 14 * S, 0xff4aa3ff);
        txt("$ " + va.money, 28, 672, 22, 0xffffd24a, 0);
        // оружие и патроны
        int cw = va.curW();
        txt(Weapons.NAME[cw], W - 30, 646, 24, 0xffffffff, 2);
        if (Weapons.MAG[cw] > 0) txt(va.mag[cw] + " / " + va.res[cw], W - 30, 668, 34, va.mag[cw] == 0 ? 0xffff5050 : 0xffffffff, 2); else txt("нож", W - 30, 672, 28, 0xffffffff, 2);
        if (va.reloading) txt("Перезарядка...", cx, 560, 30, 0xffffe27a, 1);
        // слоты
        for (int k = 0; k < 3; k++) {
            float bx = cx - 190 + k * 130; int wp = va.wep[k] >= 0 ? va.wep[k] : -1; boolean cur = va.cur == k;
            g.rect(bx * S, 655 * S, 120 * S, 50 * S, cur ? 0xaa2d7ad6 : 0x88000000); g.frame(bx * S, 655 * S, 120 * S, 50 * S, 2 * S, cur ? 0xffffffff : 0x44ffffff);
            txt(wp >= 0 ? Weapons.NAME[wp] : "-", bx + 60, 666, wp >= 0 && Weapons.NAME[wp].length() > 8 ? 17 : 22, 0xffffffff, 1);
        }
        // кнопки
        if (va == p) {
            float[] f = fireBtn(), j = jumpBtn(), r = reloadBtn(), s = scopeBtn();
            g.disc(f[0] * S, f[1] * S, f[2] * S, fireDown ? 0xaaff5a3c : 0x66ff5a3c); g.ring(f[0] * S, f[1] * S, f[2] * S, 3 * S, 0xaaffffff); txt("ОГОНЬ", f[0], f[1] - 14, 28, 0xffffffff, 1);
            g.disc(j[0] * S, j[1] * S, j[2] * S, 0x55ffffff); g.ring(j[0] * S, j[1] * S, j[2] * S, 2 * S, 0x99ffffff); txt("ПРЫЖ", j[0], j[1] - 10, 20, 0xffffffff, 1);
            g.disc(r[0] * S, r[1] * S, r[2] * S, 0x55ffffff); g.ring(r[0] * S, r[1] * S, r[2] * S, 2 * S, 0x99ffffff); txt("ПЕРЕЗ", r[0], r[1] - 10, 20, 0xffffffff, 1);
            if (Weapons.ZOOM[cw] > 1) { g.disc(s[0] * S, s[1] * S, s[2] * S, 0x55ffffff); g.ring(s[0] * S, s[1] * S, s[2] * S, 2 * S, 0x99ffffff); txt("ПРИЦЕЛ", s[0], s[1] - 10, 18, 0xffffffff, 1); }
            float jx = joyOn ? joyOX : 150, jy = joyOn ? joyOY : 560;
            g.disc(jx * S, jy * S, 70 * S, 0x33ffffff); g.ring(jx * S, jy * S, 70 * S, 2 * S, 0x66ffffff);
            float kx = joyOn ? Math.max(-70, Math.min(70, joyX - joyOX)) : 0, ky = joyOn ? Math.max(-70, Math.min(70, joyY - joyOY)) : 0;
            g.disc((jx + kx * 0.8f) * S, (jy + ky * 0.8f) * S, 32 * S, 0x88ffffff);
        } else {
            txt("Вы убиты. Наблюдение: " + va.name, cx, 600, 28, 0xffffffff, 1);
        }
        // фазы
        if (gm.phase == Game.PH_BUY) {
            txt("ЗАКУПКА", cx, 100, 34, 0xffffe27a, 1);
            if (p.alive && !shopOpen) button(cx - 110, 150, 220, 54, "МАГАЗИН", 0xcc8a6a1a, 28);
        } else if (gm.phase == Game.PH_END) {
            boolean won = gm.lastWinner == 0; txt(won ? "РАУНД ВЫИГРАН" : "РАУНД ПРОИГРАН", cx, 200, 56, won ? 0xff6aff8a : 0xffff6a6a, 1);
        }
        if (shopOpen && p.alive && gm.phase == Game.PH_BUY) shop(gm);
        if (paused) {
            g.rect(0, 0, w, h, 0xaa000000); txt("ПАУЗА", cx, 190, 70, 0xffffffff, 1);
            if (button(cx - 170, 300, 340, 72, "Продолжить", 0xdd2fa84a, 32)) paused = false;
            if (button(cx - 170, 390, 340, 72, "Выйти в меню", 0xcc8a2a2a, 32)) { paused = false; screen = MENU; }
        }
    }

    void shop(Game gm) {
        Actor p = gm.player; float cx = W / 2;
        g.rect(0, 0, w, h, 0x99000000); panel(cx - 470, 100, 940, 520);
        txt("МАГАЗИН", cx - 450, 108, 40, 0xffffffff, 0); txt("$ " + p.money, cx + 450, 112, 36, 0xffffd24a, 2);
        int[] items = {Weapons.HAWK, Weapons.VECTOR, Weapons.BREAKER, Weapons.AR7, Weapons.RIFT, Weapons.LONGSHOT};
        for (int i = 0; i < items.length; i++) {
            int wp = items[i]; boolean owned = p.wep[Weapons.SLOT[wp]] == wp, can = p.money >= Weapons.PRICE[wp];
            float x = cx - 450 + (i % 3) * 300, y = 170 + (i / 3) * 150;
            if (button(x, y, 290, 140, "", owned ? 0xcc2a5a34 : can ? 0xcc33415a : 0xcc2a2a30)) { if (!owned && gm.buy(p, wp)) sfx.play(Sfx.RELOAD, 0.8f); }
            txt(Weapons.NAME[wp], x + 145, y + 12, 32, 0xffffffff, 1); txt(Weapons.KIND[wp], x + 145, y + 54, 20, 0xffb8d0ff, 1);
            txt(owned ? "Куплено" : "$ " + Weapons.PRICE[wp], x + 145, y + 90, 30, owned ? 0xff8affa0 : can ? 0xffffd24a : 0xffff7070, 1);
        }
        if (button(cx - 450, 480, 290, 120, "Броня  $650" + (p.armor >= 100 ? " (есть)" : ""), p.armor >= 100 ? 0xcc2a5a34 : p.money >= 650 ? 0xcc33415a : 0xcc2a2a30, 28)) gm.buyArmor(p);
        if (button(cx + 150, 480, 300, 120, "ГОТОВО", 0xdd2fa84a, 36)) shopOpen = false;
        txt("Оружие, купленное в раунде, остаётся пока вы живы", cx - 150, 520, 20, 0xaaffffff, 0);
    }
}
