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
    static final int MENU = 0, LOBBY = 1, INV = 2, SETTINGS = 3, GAME = 4, RESULT = 5;
    volatile int screen = MENU;

    final Context ctx; final SharedPreferences prefs; Sfx sfx; final Gfx g = new Gfx();
    final Mesh dyn = new Mesh(), tmp = new Mesh(), mapMesh = new Mesh();
    int w, h; float S = 1, W, H; long last; float time;
    GameMap viewMap; int viewMapId = -1; int radarTex = -1;
    Game game; Game.Input in = new Game.Input();
    int selMap = 0, selDiff = 1, invWeapon = 4; boolean paused, shopOpen, rewardGiven;
    int coins; float sens = 1f; boolean soundOn = true;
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
        for (int i = 0; i < Weapons.COUNT; i++) { own[i] = prefs.getInt("own" + i, 1) | 1; eq[i] = prefs.getInt("eq" + i, 0); }
        setRenderer(this); setPreserveEGLContextOnPause(true);
    }

    void save() {
        SharedPreferences.Editor e = prefs.edit(); e.putInt("coins", coins).putFloat("sens", sens).putBoolean("sound", soundOn);
        for (int i = 0; i < Weapons.COUNT; i++) e.putInt("own" + i, own[i]).putInt("eq" + i, eq[i]);
        e.apply();
    }

    // ------------------------------------------------------------------ ввод
    @Override public boolean onTouchEvent(MotionEvent e) {
        final int act = e.getActionMasked(), ai = e.getActionIndex(), n = Math.min(e.getPointerCount(), 10);
        final int[] id = new int[n]; final float[] x = new float[n], y = new float[n];
        for (int i = 0; i < n; i++) { id[i] = e.getPointerId(i); x[i] = e.getX(i); y[i] = e.getY(i); }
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
        g.init(); sfx = new Sfx(ctx); sfx.on = soundOn; last = System.nanoTime(); viewMapId = -1; radarTex = -1;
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
        long now = System.nanoTime(); float dt = Math.min(0.05f, (now - last) / 1e9f); last = now; time += dt;
        if (screen != GAME) loadMap(screen == MENU ? 0 : selMap);
        GLES30.glClearColor(0, 0, 0, 1); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT | GLES30.GL_DEPTH_BUFFER_BIT);
        if (screen == GAME && game != null) drawGame(dt); else drawMenuScene();
        sfx.on = soundOn;
        tapPending = false;
    }

    // ---------- 3D-сцена меню
    void drawMenuScene() {
        g.begin2D(w, h); g.gradV(0, 0, w, h, 0xff000000 | viewMap.skyTop, 0xff000000 | viewMap.skyBottom); g.flush();
        float a = time * 0.12f, cx = viewMap.W / 2f, cz = viewMap.H / 2f, rr = Math.min(viewMap.W, viewMap.H) * 0.55f;
        float ex = cx + (float) Math.sin(a) * rr, ez = cz - (float) Math.cos(a) * rr, ey = 11f;
        float yaw = (float) Math.atan2(cx - ex, -(cz - ez)), pit = -0.32f;
        float[] vp = Gfx.mul(Gfx.perspective(65, (float) w / h, 0.2f, 300f), Gfx.view(ex, ey, ez, yaw, pit));
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT);
        g.begin3D(vp, viewMap, ex, ey, ez, 0.012f, 0.55f, false); g.drawStatic();
        if (screen == INV) drawPreview();
        g.begin2D(w, h);
        if (screen == MENU) uiMenu(); else if (screen == LOBBY) uiLobby(); else if (screen == INV) uiInv(); else if (screen == SETTINGS) uiSettings(); else if (screen == RESULT) uiResult();
        g.flush();
    }

    void drawPreview() {
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT);
        dyn.reset(); dyn.translate(0.55f, 0.02f, -1.7f); dyn.rotY(time * 40 % 360 - 20); dyn.rotX(8);
        Weapons.model(dyn, invWeapon, eq[invWeapon]);
        float[] vp = Gfx.perspective(45, (float) w / h, 0.05f, 20f);
        g.begin3D(vp, viewMap, 0, 0, 0, 0f, 0.55f, true); g.drawDyn(dyn);
    }

    // ---------- UI-кирпичики
    int tint(int c) { return c; }
    boolean button(float x, float y, float bw, float bh, String label, int col) { return button(x, y, bw, bh, label, col, 30); }
    boolean button(float x, float y, float bw, float bh, String label, int col, float size) {
        boolean hit = tapPending && tapX >= x && tapX <= x + bw && tapY >= y && tapY <= y + bh;
        g.rect(x * S, y * S, bw * S, bh * S, col); g.rect(x * S, y * S, bw * S, 3 * S, 0x44ffffff); g.frame(x * S, y * S, bw * S, bh * S, 2 * S, 0x55ffffff);
        g.text(label, (x + bw / 2) * S, (y + bh / 2 - size / 2) * S, size * S, 0xffffffff, 1);
        if (hit) { tapPending = false; sfx.play(Sfx.CLICK, 0.6f); }
        return hit;
    }
    void panel(float x, float y, float pw, float ph) { g.rect(x * S, y * S, pw * S, ph * S, 0xaa0a0f18); g.frame(x * S, y * S, pw * S, ph * S, 2 * S, 0x66ffffff); }
    void txt(String s, float x, float y, float size, int col, int al) { g.text(s, x * S, y * S, size * S, col, al); }
    void coinsBar() { panel(W - 230, 16, 214, 50); txt("Монеты: " + coins, W - 123, 26, 30, 0xffffd24a, 1); }

    void uiMenu() {
        txt("STRIKE ZONE", 90, 120, 110, 0xffffffff, 0); txt("Тактический шутер 5 на 5", 98, 245, 38, 0xffb8d0ff, 0);
        coinsBar();
        if (button(100, 340, 340, 74, "ИГРАТЬ", 0xdd2d7ad6, 38)) screen = LOBBY;
        if (button(100, 430, 340, 62, "ИНВЕНТАРЬ", 0xcc33415a)) screen = INV;
        if (button(100, 508, 340, 62, "НАСТРОЙКИ", 0xcc33415a)) screen = SETTINGS;
        txt("Оригинальная игра. Версия 1.0", 100, 660, 24, 0x99ffffff, 0);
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
        txt("Чувствительность: " + String.format(java.util.Locale.US, "%.1f", sens), 60, 150, 34, 0xffffffff, 0);
        if (button(520, 140, 70, 60, "-", 0xcc33415a, 36)) { sens = Math.max(0.4f, sens - 0.1f); save(); }
        if (button(610, 140, 70, 60, "+", 0xcc33415a, 36)) { sens = Math.min(3f, sens + 0.1f); save(); }
        txt("Звук: " + (soundOn ? "вкл" : "выкл"), 60, 250, 34, 0xffffffff, 0);
        if (button(520, 240, 160, 60, soundOn ? "Выключить" : "Включить", 0xcc33415a, 26)) { soundOn = !soundOn; save(); }
        txt("Управление: левый стик - движение, правая часть - обзор,", 60, 380, 26, 0xccffffff, 0);
        txt("большая кнопка - огонь. Головой урон выше. Нож убивает за 2 удара.", 60, 420, 26, 0xccffffff, 0);
        if (button(60, 600, 260, 70, "Назад", 0xcc33415a, 30)) screen = MENU;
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
        g.begin2D(w, h); g.gradV(0, 0, w, h, 0xff000000 | m.skyTop, 0xff000000 | m.skyBottom); g.flush();
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT);
        float[] vp = Gfx.mul(Gfx.perspective(fov, (float) w / h, 0.08f, 300f), Gfx.view(ex, ey, ez, yaw, pit));
        g.begin3D(vp, m, ex, ey, ez, 0.011f, 0.55f, false); g.drawStatic();
        dyn.reset(); drawActors(gm, va); drawFx(gm); g.drawDyn(dyn);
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

    static float deg(float r) { return (float) Math.toDegrees(r); }

    void drawActors(Game gm, Actor va) {
        for (Actor a : gm.all) {
            if (a == va && a.player) continue;
            if (a == va && !a.alive) continue;
            drawBot(gm, a, va);
        }
    }
    void drawBot(Game gm, Actor a, Actor va) {
        Mesh m = dyn; int shirt = a.team == 0 ? 0x2d5fa8 : 0xb8452c, pants = 0x2a2d35, skinc = 0xd9a98a, helm = a.team == 0 ? 0x1f3f70 : 0x6a2a1c;
        m.push(); m.translate(a.x, a.y, a.z); m.rotY(deg(a.yaw));
        if (!a.alive) { float f = Math.min(1f, a.deadT * 3f); m.rotX(90 * f); }
        float sw = a.alive ? (float) Math.sin(a.walk * 2.2f) * 32f * Math.min(1f, (float) Math.sqrt(a.vx * a.vx + a.vz * a.vz) + (a.alive && !a.player ? 1f : 0f)) : 0;
        if (a.alive && !a.player && Math.abs(a.vx) + Math.abs(a.vz) < 0.01f && a.target != null) sw *= 0.3f;
        for (int s = -1; s <= 1; s += 2) { m.push(); m.translate(s * 0.11f, 0.85f, 0); m.rotX(sw * s); m.boxB(0, -0.85f, 0, 0.17f, 0.85f, 0.2f, pants); m.box(0, -0.8f, -0.03f, 0.18f, 0.12f, 0.26f, 0x15161a); m.pop(); }
        m.box(0, 1.12f, 0, 0.46f, 0.58f, 0.25f, shirt); m.box(0, 1.14f, -0.02f, 0.4f, 0.4f, 0.26f, 0x2b2f38);
        m.box(0, 1.62f, 0, 0.22f, 0.24f, 0.22f, skinc); m.box(0, 1.72f, 0, 0.27f, 0.13f, 0.27f, helm); m.box(0, 1.6f, -0.12f, 0.2f, 0.05f, 0.03f, 0x15161a);
        m.box(0.19f, 1.22f, -0.17f, 0.09f, 0.09f, 0.4f, shirt); m.box(-0.1f, 1.2f, -0.3f, 0.09f, 0.09f, 0.4f, shirt);
        if (a.alive) {
            int w = a.curW();
            m.push(); m.translate(0.1f, 1.17f, -0.12f); m.rotX(deg(a.pitch)); Weapons.model(m, w, a.skin[w]);
            if (a.cd > Weapons.RATE[w] - 0.045f && w != Weapons.KNIFE) { float[] mz = Weapons.MUZZLE[w]; m.boxMM(mz[0] - 0.04f, mz[1] - 0.04f, mz[2] - 0.12f, mz[0] + 0.04f, mz[1] + 0.04f, mz[2], 1f, 0.85f, 0.4f, 0.5f, Mesh.F_ALL); }
            m.pop();
            if (a.team == va.team && a != va) m.boxMM(-0.06f, 2.05f, -0.06f, 0.06f, 2.17f, 0.06f, 0.3f, 0.7f, 1f, 0.5f, Mesh.F_ALL);
        }
        m.pop();
    }

    void drawFx(Game gm) {
        Mesh m = dyn;
        for (Game.Tracer t : gm.tracers) {
            float dx = t.x1 - t.x0, dy = t.y1 - t.y0, dz = t.z1 - t.z0, l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz); if (l < 0.5f) continue;
            int n = Math.min(40, (int) (l / 1.4f) + 1);
            for (int i = 0; i < n; i++) { float k = (i + 0.5f) / n; float x = t.x0 + dx * k, y = t.y0 + dy * k, z = t.z0 + dz * k; m.boxMM(x - 0.018f, y - 0.018f, z - 0.018f, x + 0.018f, y + 0.018f, z + 0.018f, 1f, 0.9f, 0.5f, 0.5f, Mesh.F_ALL); }
        }
        for (Game.Particle p : gm.parts) {
            float r = (((p.color >> 16) & 255) / 255f), gg = (((p.color >> 8) & 255) / 255f), b = ((p.color & 255) / 255f), s = p.size;
            m.boxMM(p.x - s, p.y - s, p.z - s, p.x + s, p.y + s, p.z + s, r, gg, b, 1f, Mesh.F_ALL);
        }
    }

    void drawViewmodel(Game gm, Actor p) {
        Mesh m = tmp; m.reset(); int w = p.curW();
        float bob = gm.vmBob, bx = (float) Math.sin(bob) * 0.008f, by = -(float) Math.abs(Math.cos(bob)) * 0.006f;
        float kick = gm.vmKick, dip = 0;
        if (p.switchT > 0) dip += p.switchT / 0.45f * 0.3f;
        if (p.reloading) { float pr = 1f - p.reloadT / Math.max(0.1f, Weapons.RELOAD[w]); dip += (float) Math.sin(Math.PI * pr) * 0.2f; }
        m.translate(0.15f + bx, -0.16f + by - dip, -0.32f + kick * 0.05f);
        m.rotX(kick * (w == Weapons.KNIFE ? -40f : 4f) + dip * 40f);
        if (w == Weapons.KNIFE) m.rotY(-kick * 25f);
        Weapons.model(m, w, p.skin[w]);
        int glove = 0x26292f, sleeve = 0x2d5fa8;
        float[] hr = Weapons.HAND_R[w], hl = Weapons.HAND_L[w];
        m.push(); m.translate(hr[0], hr[1], hr[2]); m.box(0, 0, 0, 0.07f, 0.075f, 0.1f, glove); m.push(); m.translate(0.01f, -0.04f, 0.14f); m.rotX(-20); m.box(0, 0, 0, 0.085f, 0.085f, 0.3f, sleeve); m.pop(); m.pop();
        if (hl != null) { m.push(); m.translate(hl[0], hl[1], hl[2]); m.box(0, 0, 0, 0.075f, 0.07f, 0.11f, glove); m.push(); m.translate(-0.04f, -0.07f, 0.16f); m.rotX(-35); m.rotY(-20); m.box(0, 0, 0, 0.085f, 0.085f, 0.3f, sleeve); m.pop(); m.pop(); }
        if (kick > 0.65f && w != Weapons.KNIFE) { float[] mz = Weapons.MUZZLE[w]; m.boxMM(mz[0] - 0.035f, mz[1] - 0.035f, mz[2] - 0.1f, mz[0] + 0.035f, mz[1] + 0.035f, mz[2], 1f, 0.85f, 0.4f, 0.5f, Mesh.F_ALL); }
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT);
        g.begin3D(Gfx.perspective(60, (float) w() / h, 0.02f, 5f), gm.map, 0, 0, 0, 0f, 0.55f, true); g.drawDyn(m);
    }
    float w() { return w; }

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
