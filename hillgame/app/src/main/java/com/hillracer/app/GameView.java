package com.hillracer.app;

import android.content.Context;
import android.os.Build;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Matrix;
import android.graphics.Canvas;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

public class GameView extends SurfaceView implements SurfaceHolder.Callback, Runnable {
    // ---------------------------------------------------------------- мир
    static float terrain(float x) {
        if (x <= 0) return 0;
        float ramp = Math.min(1f, x / 25f);
        ramp = ramp * ramp * (3 - 2 * ramp);
        float a = 0.35f + Math.min(1.9f, x / 450f);
        float v = (float) (Math.sin(x * 0.15) * 1.0 + Math.sin(x * 0.37 + 1.3) * 0.45 + Math.sin(x * 0.071 + 0.4) * 1.6);
        return ramp * a * (v - 0.55f * 0f);
    }

    static float slope(float x) { return (terrain(x + 0.06f) - terrain(x - 0.06f)) / 0.12f; }

    // ---------------------------------------------------------------- состояние
    float px, py, vx, vy, ang, om;
    float spinR, spinF;
    float fuel = 100f, distance;
    int runCoins;
    boolean crashed, over, started;
    String overReason = "";
    float stillTime;
    final HashSet<Long> taken = new HashSet<>();
    float camX, camY;
    boolean gas, brake, nitroOn;

    // меню
    boolean menu;
    float scroll;
    int sliderRow = -1;
    float downX, downY, lastY;
    boolean moved;
    int downRow = -1;

    float d; // density
    int W, H;
    float ppm;

    Thread thread;
    volatile boolean running;
    final SurfaceHolder holder;

    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path path = new Path();
    final RectF rf = new RectF();
    final RectF gasR = new RectF(), brakeR = new RectF(), nitroR = new RectF(), modR = new RectF();

    // ---------------------------------------------------------------- меню: строки
    interface Get { float get(); }
    interface Set { void set(float v); }
    interface Act { void run(); }

    static final int SLIDER = 0, TOGGLE = 1, BUTTON = 2, CAR = 3;

    static class Row {
        String label; int type; float min, max; Get get; Set set; Act act;
        Row(String l, int t) { label = l; type = t; }
    }

    final List<Row> rows = new ArrayList<>();

    Row slider(String l, float min, float max, Get g, Set s) {
        Row r = new Row(l, SLIDER); r.min = min; r.max = max; r.get = g; r.set = s; rows.add(r); return r;
    }
    Row toggle(String l, Get g, Set s) { Row r = new Row(l, TOGGLE); r.get = g; r.set = s; rows.add(r); return r; }
    Row button(String l, Act a) { Row r = new Row(l, BUTTON); r.act = a; rows.add(r); return r; }

    static final float S = 240f;
    static final float[][] CAR_ORG = {{-1.7f,1.25f},{-1.55f,1.7f},{-1.9f,1.25f},{-1.9f,1.05f},{-2.15f,1.45f},{-2.0f,1.0f}};
    static final String[] CAR_FILES = {"jeep", "buggy", "monster", "sport", "truck", "rocket"};
    final Bitmap[] carBmp = new Bitmap[6], wheelBmp = new Bitmap[6];
    final Bitmap[] tuft = new Bitmap[3];
    Bitmap dirt, pine, oak, bush, rock, sign, coin, fuelB, cloud1, cloud2, mount, hillsB;
    BitmapShader dirtSh;
    final Matrix mx = new Matrix();
    final Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

    Bitmap bmp(Context c, String n) {
        try (java.io.InputStream in = c.getAssets().open(n + ".png")) {
            return BitmapFactory.decodeStream(in);
        } catch (Exception e) { return Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888); }
    }

    void loadArt(Context c) {
        for (int i = 0; i < 6; i++) { carBmp[i] = bmp(c, "car_" + CAR_FILES[i]); wheelBmp[i] = bmp(c, "wheel_" + CAR_FILES[i]); }
        for (int i = 0; i < 3; i++) tuft[i] = bmp(c, "tuft" + i);
        dirt = bmp(c, "dirt"); pine = bmp(c, "tree_pine"); oak = bmp(c, "tree_oak"); bush = bmp(c, "bush");
        rock = bmp(c, "rock"); sign = bmp(c, "sign"); coin = bmp(c, "coin"); fuelB = bmp(c, "fuel");
        cloud1 = bmp(c, "cloud1"); cloud2 = bmp(c, "cloud2"); mount = bmp(c, "mountains"); hillsB = bmp(c, "hills");
        dirtSh = new BitmapShader(dirt, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
    }

    /** рисует картинку: низ-центр в точке (x,y), высота h пикселей */
    void sprite(Canvas c, Bitmap b, float x, float y, float h, boolean flip, float rotDeg) {
        float k = h / b.getHeight();
        c.save();
        c.translate(x, y);
        if (rotDeg != 0) c.rotate(rotDeg);
        c.scale(flip ? -k : k, k);
        c.drawBitmap(b, -b.getWidth() / 2f, -b.getHeight(), bp);
        c.restore();
    }

    public GameView(Context c) {
        super(c);
        loadArt(c);
        Mods.load(c);
        d = c.getResources().getDisplayMetrics().density;
        holder = getHolder();
        holder.addCallback(this);
        setFocusable(true);
        tp.setTypeface(Typeface.DEFAULT_BOLD);
        buildRows();
        reset();
    }

    void buildRows() {
        Row car = new Row("Машина", CAR); rows.add(car);
        slider("Скорость", 0.3f, 6f, () -> Mods.speed, v -> Mods.speed = v);
        slider("Мощность двигателя", 0.3f, 8f, () -> Mods.power, v -> Mods.power = v);
        slider("Гравитация", 0.1f, 2.5f, () -> Mods.gravity, v -> Mods.gravity = v);
        slider("Сцепление", 0.4f, 5f, () -> Mods.grip, v -> Mods.grip = v);
        slider("Жёсткость подвески", 0.4f, 3f, () -> Mods.susp, v -> Mods.susp = v);
        slider("Размер колёс", 0.6f, 2.2f, () -> Mods.wheel, v -> Mods.wheel = v);
        slider("Множитель монет", 1f, 100f, () -> Mods.coinMult, v -> Mods.coinMult = Math.round(v));
        toggle("Бесконечное топливо", () -> Mods.infFuel ? 1 : 0, v -> Mods.infFuel = v > 0.5f);
        toggle("Бессмертие (не разбиться)", () -> Mods.god ? 1 : 0, v -> Mods.god = v > 0.5f);
        toggle("Нитро-кнопка", () -> Mods.nitro ? 1 : 0, v -> Mods.nitro = v > 0.5f);
        toggle("Авто-газ", () -> Mods.autoGas ? 1 : 0, v -> Mods.autoGas = v > 0.5f);
        button("+10 000 монет", () -> Mods.coins += 10000);
        button("Телепорт вперёд +300 м", this::teleport);
        button("Заправить и починить", () -> { fuel = 100f; crashed = false; over = false; stillTime = 0; });
        button("Сбросить настройки", Mods::reset);
        button("Закрыть меню", () -> menu = false);
    }

    void teleport() {
        px += 300f;
        py = terrain(px) + 3f;
        vy = 0; ang = 0; om = 0;
        crashed = false; over = false;
    }

    void reset() {
        Cars c = Cars.ALL[Mods.car];
        px = 0;
        float wr = c.wr * Mods.wheel;
        py = terrain(0) + wr + c.wOff + 0.1f;
        vx = vy = ang = om = 0;
        fuel = 100f;
        distance = 0; runCoins = 0;
        crashed = over = false; started = false;
        stillTime = 0;
        taken.clear();
        camX = px; camY = py;
    }

    // ---------------------------------------------------------------- поток
    @Override public void surfaceCreated(SurfaceHolder h) { resumeGame(); }
    @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int hh) { layout(w, hh); }
    @Override public void surfaceDestroyed(SurfaceHolder h) { pauseGame(); }

    Shader shadeSh;

    void layout(int w, int h) {
        W = w; H = h;
        skyShader = null;
        shadeSh = new LinearGradient(0, h * 0.55f, 0, h, 0x00000000, 0x99000000, Shader.TileMode.CLAMP);
        ppm = h / 11f;
        float m = 18 * d, pw = 120 * d, ph = 90 * d;
        gasR.set(w - m - pw, h - m - ph, w - m, h - m);
        brakeR.set(m, h - m - ph, m + pw, h - m);
        nitroR.set(w - m - pw, h - m - ph * 2 - 12 * d, w - m, h - m - ph - 12 * d);
        modR.set(w - 96 * d - m, m, w - m, m + 44 * d);
    }

    public void resumeGame() {
        if (running || !holder.getSurface().isValid()) return;
        running = true;
        thread = new Thread(this);
        thread.start();
    }

    public void pauseGame() {
        running = false;
        Mods.save();
        if (thread != null) {
            try { thread.join(500); } catch (InterruptedException ignored) {}
            thread = null;
        }
    }

    @Override public void run() {
        long last = System.nanoTime();
        while (running) {
            long now = System.nanoTime();
            float dt = Math.min(0.05f, (now - last) / 1e9f);
            last = now;
            if (!menu) { update(dt); particles(dt); }
            Canvas c = null;
            try {
                c = Build.VERSION.SDK_INT >= 26 ? holder.getSurface().lockHardwareCanvas() : holder.lockCanvas();
                if (c != null) { if (W == 0) layout(c.getWidth(), c.getHeight()); render(c); }
            } catch (Exception ignored) {
            } finally {
                if (c != null) try { holder.unlockCanvasAndPost(c); } catch (Exception ignored) {}
            }
            if (Build.VERSION.SDK_INT < 26) try { Thread.sleep(6); } catch (InterruptedException ignored) {}
        }
    }

    // ---------------------------------------------------------------- физика
    void update(float dt) {
        if (W == 0) return;
        boolean g = gas || Mods.autoGas;
        if (!started) {
            if (g || brake) started = true;
            else { camTo(dt); return; }
        }
        if (!over) {
            int n = Math.max(1, (int) Math.ceil(dt / (1f / 240f)));
            float h = dt / n;
            for (int i = 0; i < n; i++) step(h, g, brake, nitroOn && Mods.nitro);
            if (!Mods.infFuel) fuel -= (g ? 1.6f : 0.25f) * dt;
            if (fuel < 0) fuel = 0;
            distance = Math.max(distance, px);
            if (distance > Mods.best) Mods.best = distance;
            collect();
            if (fuel <= 0 && !Mods.infFuel) {
                if (Math.abs(vx) < 0.4f) stillTime += dt; else stillTime = 0;
                if (stillTime > 1.5f) endRun("Кончилось топливо");
            }
            if (crashed) endRun("Разбился!");
        }
        camTo(dt);
    }

    void endRun(String why) {
        over = true; overReason = why;
        Mods.coins += 0;
        Mods.save();
    }

    void camTo(float dt) {
        float tx = px + Math.max(-2f, Math.min(6f, vx * 0.25f));
        float k = Math.min(1f, dt * 4f);
        camX += (tx - camX) * k;
        camY += (py - camY) * Math.min(1f, dt * 3f);
    }

    final float[][] ptsBuf = new float[5][2];

    void step(float dt, boolean gasOn, boolean brakeOn, boolean nitroNow) {
        Cars c = Cars.ALL[Mods.car];
        float wr = c.wr * Mods.wheel;
        float gr = 9.8f * Mods.gravity;
        float cs = (float) Math.cos(ang), sn = (float) Math.sin(ang);
        float fx = 0, fy = -gr, tq = 0;
        float k = 60f * c.susp * Mods.susp;
        float cd = 9f * (float) Math.sqrt(c.susp * Mods.susp);
        float vmax = c.vmax * Mods.speed;
        float eng = 5.5f * c.power * Mods.power * (c.awd ? 0.62f : 1.0f);
        boolean canGas = gasOn && (fuel > 0 || Mods.infFuel);
        int contacts = 0;
        contR = contF = false;
        float I = 0.55f * c.inertia;

        for (int w = 0; w < 2; w++) {
            float lx = (w == 0 ? -c.wb : c.wb) * 0.5f, ly = -c.wOff;
            float rx = lx * cs - ly * sn, ry = lx * sn + ly * cs;
            float wx = px + rx, wy = py + ry;
            float sl = slope(wx);
            float inv = 1f / (float) Math.sqrt(1 + sl * sl);
            float nx = -sl * inv, ny = inv, tx = inv, ty = sl * inv;
            float pen = (terrain(wx) - (wy - wr)) * inv;
            float vwx = vx - om * ry, vwy = vy + om * rx;
            boolean drive = c.awd || w == 0;
            if (pen > 0) {
                contacts++;
                if (w == 0) contR = true; else contF = true;
                float vn = vwx * nx + vwy * ny, vt = vwx * tx + vwy * ty;
                float fn = k * Math.min(pen, wr) - cd * vn;
                if (fn < 0) fn = 0;
                float ft = 0;
                if (canGas && drive) {
                    float f = 1f - Math.max(0f, vt) / vmax;
                    ft += eng * Math.max(0f, f);
                }
                if (brakeOn) {
                    if (vt > 0.6f) ft -= 10f * Math.min(1f, vt) * (c.awd ? 0.7f : 0.5f);
                    else if (drive && vt > -vmax * 0.35f) ft -= eng * 0.7f;
                }
                if (!gasOn && !brakeOn) ft -= 0.25f * vt;
                float lim = c.grip * Mods.grip * Math.max(1f, Mods.speed) * fn + 0.4f;
                if (ft > lim) ft = lim; else if (ft < -lim) ft = -lim;
                float Fx = fn * nx + ft * tx, Fy = fn * ny + ft * ty;
                fx += Fx; fy += Fy;
                tq += rx * Fy - ry * Fx;
                float spin = vt / wr;
                if (w == 0) spinR += spin * dt; else spinF += spin * dt;
            } else {
                float sp = (canGas && drive ? 18f : 0f) * dt;
                if (w == 0) spinR += sp; else spinF += sp;
            }
        }

        // точки корпуса: нос, корма, низ, голова
        final float[][] pts = ptsBuf;
        pts[0][0] = -c.len; pts[0][1] = 0f; pts[1][0] = c.len; pts[1][1] = 0f; pts[2][0] = 0f; pts[2][1] = -c.wOff * 0.2f - 0.25f;
        pts[3][0] = -c.len * 0.25f; pts[3][1] = 0.5f + c.cabH; pts[4][0] = c.len * 0.1f; pts[4][1] = 0.5f + c.cabH;
        for (int i = 0; i < pts.length; i++) {
            float lx = pts[i][0], ly = pts[i][1];
            float rx = lx * cs - ly * sn, ry = lx * sn + ly * cs;
            float bx = px + rx, by = py + ry;
            float pen = terrain(bx) - by + 0.02f;
            if (pen > 0) {
                boolean head = i >= 3;
                if (head && !Mods.god && pen > 0.03f) { crashed = true; }
                float vwx = vx - om * ry, vwy = vy + om * rx;
                float sl = slope(bx);
                float inv = 1f / (float) Math.sqrt(1 + sl * sl);
                float nx = -sl * inv, ny = inv;
                float vn = vwx * nx + vwy * ny;
                float fn = 120f * pen - 6f * vn;
                if (fn < 0) fn = 0;
                float vt = vwx * inv + vwy * sl * inv;
                float Fx = fn * nx - 1.5f * vt * inv, Fy = fn * ny - 1.5f * vt * sl * inv;
                fx += Fx; fy += Fy;
                tq += rx * Fy - ry * Fx;
            }
        }

        if (contacts == 0) {
            float a = 0;
            if (canGas) a += 1; else if (gasOn) a += 0.3f;
            if (brakeOn) a -= 1;
            tq += a * 7f * c.inertia;
            tq -= 0.35f * om;
        } else {
            tq -= 0.6f * om;
        }
        if (nitroNow) {
            float F = 9f * Mods.power * c.power;
            fx += F * cs; fy += F * sn;
        }
        float sp = (float) Math.sqrt(vx * vx + vy * vy);
        fx -= 0.012f * vx * sp; fy -= 0.012f * vy * sp;

        vx += fx * dt; vy += fy * dt; om += tq / I * dt;
        if (om > 12f) om = 12f; else if (om < -12f) om = -12f;
        px += vx * dt; py += vy * dt; ang += om * dt;
        if (py < terrain(px) - 8f) { py = terrain(px) + 3f; vy = 0; }
    }

    // ---------------------------------------------------------------- предметы
    static float hash(long k) {
        long x = k * 0x9E3779B97F4A7C15L;
        x ^= (x >>> 29); x *= 0xBF58476D1CE4E5B9L; x ^= (x >>> 32);
        return ((x & 0xFFFFFF) / (float) 0x1000000);
    }

    interface Item { void at(long id, float x, float y, boolean fuelCan); }

    void items(float x0, float x1, Item it) {
        int k0 = (int) Math.floor(x0 / 40f) - 1, k1 = (int) Math.floor(x1 / 40f) + 1;
        for (int k = Math.max(1, k0); k <= k1; k++) {
            float r = hash(k);
            float bx = k * 40f + 8f + r * 14f;
            if (k % 3 == 0) {
                long id = k * 100L + 99;
                it.at(id, bx + 14f, terrain(bx + 14f) + 0.9f, true);
            }
            int n = 3 + (int) (r * 4);
            for (int i = 0; i < n; i++) {
                float x = bx + i * 1.6f;
                float hgt = 0.9f + (float) Math.sin(i * 0.8 + k) * 0.5f + 0.5f;
                it.at(k * 100L + i, x, terrain(x) + hgt, false);
            }
        }
    }

    void collect() {
        float cx = px, cy = py + 0.3f;
        items(px - 3, px + 3, (id, x, y, fuelCan) -> {
            if (taken.contains(id)) return;
            float dx = x - cx, dy = y - cy;
            if (dx * dx + dy * dy < 1.6f * 1.6f) {
                taken.add(id);
                if (fuelCan) fuel = Math.min(100f, fuel + 60f);
                else { int v = (int) Mods.coinMult; runCoins += v; Mods.coins += v; }
            }
        });
    }

    // ---------------------------------------------------------------- ввод
    @Override public boolean onTouchEvent(MotionEvent e) {
        if (W == 0) return true;
        int a = e.getActionMasked();
        if (menu) return touchMenu(e, a);
        int up = (a == MotionEvent.ACTION_POINTER_UP) ? e.getActionIndex() : (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL ? -2 : -1);
        boolean g = false, b = false, n = false;
        for (int i = 0; i < e.getPointerCount(); i++) {
            if (up == -2 || i == up) continue;
            float x = e.getX(i), y = e.getY(i);
            if (gasR.contains(x, y)) g = true;
            else if (brakeR.contains(x, y)) b = true;
            else if (Mods.nitro && nitroR.contains(x, y)) n = true;
        }
        gas = g; brake = b; nitroOn = n;
        if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_POINTER_DOWN) {
            int i = e.getActionIndex();
            float x = e.getX(i), y = e.getY(i);
            if (modR.contains(x, y)) { menu = true; gas = brake = nitroOn = false; scroll = 0; return true; }
            if (over && !gasR.contains(x, y) && !brakeR.contains(x, y)) { reset(); }
        }
        return true;
    }

    float rowH() { return 54 * d; }
    float panelTop() { return 64 * d; }

    int rowAt(float y) {
        float yy = y - panelTop() - scroll;
        if (yy < 0) return -1;
        int i = (int) (yy / rowH());
        return i >= 0 && i < rows.size() ? i : -1;
    }

    float panelLeft() { return W * 0.12f; }
    float panelRight() { return W * 0.88f; }

    void sliderTo(Row r, float x) {
        float l = panelLeft() + (panelRight() - panelLeft()) * 0.48f, rr = panelRight() - 24 * d;
        float t = Math.max(0f, Math.min(1f, (x - l) / (rr - l)));
        float v = r.min + (r.max - r.min) * t;
        if (r.max - r.min > 20) v = Math.round(v); else v = Math.round(v * 20f) / 20f;
        r.set.set(v);
    }

    boolean touchMenu(MotionEvent e, int a) {
        float x = e.getX(), y = e.getY();
        if (a == MotionEvent.ACTION_DOWN) {
            downX = x; downY = y; lastY = y; moved = false;
            downRow = rowAt(y);
            sliderRow = -1;
            if (downRow >= 0 && rows.get(downRow).type == SLIDER && x > panelLeft() + (panelRight() - panelLeft()) * 0.4f && x < panelRight()) {
                sliderRow = downRow; sliderTo(rows.get(downRow), x);
            }
            if (modR.contains(x, y)) { menu = false; sliderRow = -1; downRow = -1; }
        } else if (a == MotionEvent.ACTION_MOVE) {
            if (sliderRow >= 0) sliderTo(rows.get(sliderRow), x);
            else {
                if (Math.abs(y - downY) > 10 * d) moved = true;
                if (moved) {
                    scroll += y - lastY;
                    float max = Math.max(0, rows.size() * rowH() - (H - panelTop() - 12 * d));
                    scroll = Math.max(-max, Math.min(0, scroll));
                }
            }
            lastY = y;
        } else if (a == MotionEvent.ACTION_UP) {
            if (sliderRow < 0 && !moved && downRow >= 0) {
                Row r = rows.get(downRow);
                if (r.type == TOGGLE) { r.set.set(r.get.get() > 0.5f ? 0 : 1); }
                else if (r.type == BUTTON) r.act.run();
                else if (r.type == CAR) {
                    float mid = (panelLeft() + panelRight()) * 0.5f;
                    int n = Cars.ALL.length;
                    if (x < mid + (panelRight() - mid) * 0.0f && x < panelLeft() + (panelRight() - panelLeft()) * 0.62f)
                        Mods.car = (Mods.car + n - 1) % n;
                    else Mods.car = (Mods.car + 1) % n;
                    float keepX = px;
                    reset(); px = keepX; py = terrain(px) + Cars.ALL[Mods.car].wr * Mods.wheel + Cars.ALL[Mods.car].wOff + 0.1f;
                    camX = px; camY = py; started = true;
                }
            }
            sliderRow = -1; downRow = -1;
            Mods.save();
        }
        return true;
    }

    // ---------------------------------------------------------------- частицы
    final ArrayList<float[]> parts = new ArrayList<>(); // x,y,vx,vy,life,maxLife,size,type(0 пыль,1 дым,2 искра)
    boolean contR, contF;
    float emit;

    void particles(float dt) {
        Cars car = Cars.ALL[Mods.car];
        float wr = car.wr * Mods.wheel;
        boolean g = (gas || Mods.autoGas) && !over;
        emit += dt;
        float sp = (float) Math.hypot(vx, vy);
        if (emit > 0.025f && !over) {
            emit = 0;
            float cs = (float) Math.cos(ang), sn = (float) Math.sin(ang);
            for (int w = 0; w < 2; w++) {
                boolean ct = w == 0 ? contR : contF;
                if (!ct || sp < 2.5f) continue;
                if (w == 1 && !car.awd && !brake) continue;
                float lx = (w == 0 ? -car.wb : car.wb) * 0.5f, ly = -car.wOff;
                float wx = px + lx * cs - ly * sn, wy = py + lx * sn + ly * cs;
                float gy = terrain(wx);
                parts.add(new float[]{wx, gy + 0.05f, -vx * 0.15f + (float) (Math.random() - 0.5) * 1.2f,
                    0.8f + (float) Math.random() * 1.4f, 0.7f, 0.7f, 0.18f + (float) Math.random() * 0.18f, 0});
            }
            if (g && fuel > 0) {
                float lx = -car.len - 0.05f, ly = 0.0f;
                float ex = px + lx * cs - ly * sn, ey = py + lx * sn + ly * cs;
                parts.add(new float[]{ex, ey, -vx * 0.1f - 0.6f, 0.4f + (float) Math.random() * 0.5f, 0.6f, 0.6f, 0.12f, 1});
            }
            if (nitroOn && Mods.nitro) {
                float lx = -car.len - 0.1f;
                float ex = px + lx * cs, ey = py + lx * sn;
                parts.add(new float[]{ex, ey, -vx * 0.1f - 3f * cs, -3f * sn + (float) (Math.random() - 0.5), 0.35f, 0.35f, 0.22f, 2});
            }
        }
        for (int i = parts.size() - 1; i >= 0; i--) {
            float[] q = parts.get(i);
            q[0] += q[2] * dt; q[1] += q[3] * dt; q[4] -= dt;
            q[3] += (q[7] == 0 ? -1.5f : 0.8f) * dt;
            if (q[4] <= 0) parts.remove(i);
        }
        if (parts.size() > 160) parts.subList(0, parts.size() - 160).clear();
    }

    // ---------------------------------------------------------------- рисование
    float sx(float wx) { return W * 0.3f + (wx - camX) * ppm; }
    float sy(float wy) { return H * 0.62f - (wy - camY) * ppm; }

    Shader skyShader;

    void render(Canvas c) {
        c.drawColor(0xFF64B5F6);
        if (skyShader == null) skyShader = new LinearGradient(0, 0, 0, H, new int[]{0xFF2196F3, 0xFF64B5F6, 0xFFBBDEFB, 0xFFFFF3E0}, new float[]{0f, 0.35f, 0.7f, 1f}, Shader.TileMode.CLAMP);
        p.setShader(skyShader);
        c.drawRect(0, 0, W, H, p);
        p.setShader(null);
        p.setColor(0x33FFF59D); c.drawCircle(W * 0.82f, H * 0.2f, 70 * d, p);
        p.setColor(0x66FFF59D); c.drawCircle(W * 0.82f, H * 0.2f, 50 * d, p);
        p.setColor(0xFFFFF176); c.drawCircle(W * 0.82f, H * 0.2f, 34 * d, p);
        drawBackground(c);

        drawTerrain(c);
        drawDecor(c);
        drawItems(c);
        drawShadowAndCar(c);
        drawParticles(c);
        drawHud(c);
        if (menu) drawMenu(c);
    }

    void drawBackground(Canvas c) {
        // горы
        tileLayer(c, mount, 0.05f, H * 0.64f, H * 0.62f, 0xFFFFFFFF);
        // облака
        float span = W + 500 * d;
        for (int i = 0; i < 6; i++) {
            Bitmap cb = i % 2 == 0 ? cloud1 : cloud2;
            float base = i * 300 * d - camX * (4 + i) * d - (System.currentTimeMillis() % 600000) * 0.006f * d;
            float cx = ((base % span) + span) % span - 250 * d;
            float cy = (20 + (i * 41) % 80) * d;
            float h = (50 + (i * 13) % 30) * d;
            float k = h / cb.getHeight();
            c.save(); c.translate(cx, cy); c.scale(k, k); bp.setAlpha(230);
            c.drawBitmap(cb, 0, 0, bp); bp.setAlpha(255); c.restore();
        }
        tileLayer(c, hillsB, 0.18f, H * 0.80f, H * 0.34f, 0xFFBFD8E6);
        tileLayer(c, hillsB, 0.32f, H * 0.90f, H * 0.36f, 0xFFFFFFFF);
    }

    /** повторяющийся слой с параллаксом; низ слоя на уровне bottom */
    PorterDuffColorFilter tintF; int tintC;

    void tileLayer(Canvas c, Bitmap b, float par, float bottom, float height, int tint) {
        float k = height / b.getHeight();
        float tw = b.getWidth() * k;
        float off = -((camX * par * ppm) % tw);
        if (off > 0) off -= tw;
        if (tint != 0xFFFFFFFF) { if (tintF == null || tintC != tint) { tintF = new PorterDuffColorFilter(tint, PorterDuff.Mode.MULTIPLY); tintC = tint; } bp.setColorFilter(tintF); }
        for (float x = off; x < W; x += tw - 1) {
            c.save(); c.translate(x, bottom - height); c.scale(k, k);
            c.drawBitmap(b, 0, 0, bp);
            c.restore();
        }
        bp.setColorFilter(null);
        // дозаливка под слоем
        p.setColor(tint == 0xFFFFFFFF ? 0xFF2F8F4A : 0xFF7FB6A0);
    }

    void drawTerrain(Canvas c) {
        path.reset();
        path.moveTo(0, H + 4);
        for (int x = 0; x <= W + 8; x += 10) {
            float wx = camX + (x - W * 0.3f) / ppm;
            path.lineTo(x, sy(terrain(wx)));
        }
        path.lineTo(W + 8, H + 4); path.close();
        float tile = 6.5f * ppm;
        mx.reset();
        mx.postScale(tile / dirt.getWidth(), tile / dirt.getWidth());
        mx.postTranslate(sx(0), sy(0));
        dirtSh.setLocalMatrix(mx);
        p.setShader(dirtSh);
        c.drawPath(path, p);
        p.setShader(null);
        // затемнение вглубь
        p.setShader(shadeSh);
        c.drawPath(path, p);
        p.setShader(null);
        // тёмная кромка под травой
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeWidth(26 * d);
        p.setColor(0xFF5B3A1E);
        path.reset();
        for (int x = 0; x <= W + 8; x += 10) {
            float wx = camX + (x - W * 0.3f) / ppm;
            float yy = sy(terrain(wx)) + 10 * d;
            if (x == 0) path.moveTo(x, yy); else path.lineTo(x, yy);
        }
        c.drawPath(path, p);
        // трава: контур, основа, свет
        float[] widths = {19 * d, 15 * d, 7 * d};
        int[] cols = {0xFF14501E, 0xFF2FA043, 0xFF7BDC6C};
        float[] offs = {2 * d, 0, -3 * d};
        for (int l = 0; l < 3; l++) {
            p.setStrokeWidth(widths[l]);
            p.setColor(cols[l]);
            path.reset();
            for (int x = 0; x <= W + 8; x += 10) {
                float wx = camX + (x - W * 0.3f) / ppm;
                float yy = sy(terrain(wx)) + offs[l] + 3 * d;
                if (x == 0) path.moveTo(x, yy); else path.lineTo(x, yy);
            }
            c.drawPath(path, p);
        }
        p.setStyle(Paint.Style.FILL);
        // пучки травы по склону
        float step = 0.42f;
        int k0 = (int) Math.floor((camX - W * 0.3f / ppm) / step) - 1, k1 = (int) Math.ceil((camX + W * 0.7f / ppm) / step) + 1;
        for (int k = k0; k <= k1; k++) {
            float r = hash(k * 5L + 77);
            float wx = k * step + r * 0.2f;
            if (wx < 0) continue;
            float X = sx(wx), Y = sy(terrain(wx)) + 4 * d;
            float rot = -(float) Math.toDegrees(Math.atan(slope(wx)));
            sprite(c, tuft[(int) (r * 3) % 3], X, Y, (0.35f + r * 0.3f) * ppm, r > 0.5f, rot);
        }
    }

    void drawDecor(Canvas c) {
        float x0 = camX - W * 0.3f / ppm - 4, x1 = camX + W * 0.7f / ppm + 4;
        for (int k = (int) Math.floor(x0 / 6f); k <= (int) Math.ceil(x1 / 6f); k++) {
            if (k < 2) continue;
            float r = hash(k * 31L + 9);
            if (r < 0.3f) continue;
            float wx = k * 6f + r * 4f;
            float X = sx(wx), Y = sy(terrain(wx)) + 3 * d;
            int kind = (int) (hash(k * 17L + 4) * 6);
            float rot = -(float) Math.toDegrees(Math.atan(slope(wx))) * 0.6f;
            if (kind <= 1) sprite(c, pine, X, Y, (3.2f + r * 1.6f) * ppm, r > 0.6f, rot * 0.3f);
            else if (kind == 2) sprite(c, oak, X, Y, (3.0f + r * 1.0f) * ppm, r > 0.5f, rot * 0.3f);
            else if (kind == 3) sprite(c, bush, X, Y + 2 * d, (0.9f + r * 0.4f) * ppm, r > 0.5f, rot);
            else if (kind == 4) sprite(c, rock, X, Y + 4 * d, (0.7f + r * 0.5f) * ppm, r > 0.5f, rot);
            else {
                float hh = 1.7f * ppm;
                sprite(c, sign, X, Y, hh, false, rot * 0.2f);
                text(c, ((int) wx / 10 * 10) + "", X - 1 * d, Y - hh * 0.66f, 12, 0xFF3E2723, Paint.Align.CENTER);
            }
        }
    }

    void drawItems(Canvas c) {
        float x0 = camX - W * 0.3f / ppm - 2, x1 = camX + W * 0.7f / ppm + 2;
        final float t = (System.currentTimeMillis() % 1400) / 1400f;
        items(x0, x1, (id, x, y, fuelCan) -> {
            if (taken.contains(id)) return;
            float bob = (float) Math.sin(t * Math.PI * 2 + x) * 0.08f * ppm;
            float X = sx(x), Y = sy(y) + bob;
            if (fuelCan) {
                p.setColor(0x33FFEB3B); c.drawCircle(X, Y, 0.85f * ppm, p);
                sprite(c, fuelB, X, Y + 0.55f * ppm, 1.1f * ppm, false, 0);
            } else {
                float w = Math.max(0.15f, (float) Math.abs(Math.cos(t * Math.PI * 2 + x * 0.7)));
                float h = 0.75f * ppm, k = h / coin.getHeight();
                c.save(); c.translate(X, Y); c.scale(k * w, k);
                c.drawBitmap(coin, -coin.getWidth() / 2f, -coin.getHeight() / 2f, bp);
                c.restore();
            }
        });
    }

    void drawParticles(Canvas c) {
        for (float[] q : parts) {
            float a = Math.max(0f, q[4] / q[5]);
            float X = sx(q[0]), Y = sy(q[1]);
            float r = q[6] * ppm * (q[7] == 2 ? a : (1.6f - a * 0.8f));
            int type = (int) q[7];
            int col = type == 0 ? 0xC7A97B : type == 1 ? 0x757575 : 0xFFB300;
            p.setColor(((int) (a * (type == 2 ? 230 : 150)) << 24) | col);
            c.drawCircle(X, Y, r, p);
        }
    }

    final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);

    void drawShadowAndCar(Canvas c) {
        Cars car = Cars.ALL[Mods.car];
        // тень на земле
        float gy = terrain(px);
        float hgt = Math.max(0f, py - gy);
        float sa = Math.max(0f, 1f - hgt / 4f);
        p.setColor((int) (sa * 70) << 24);
        rf.set(sx(px) - car.len * ppm * 1.05f, sy(gy) - 3 * d, sx(px) + car.len * ppm * 1.05f, sy(gy) + 4 * d);
        c.drawOval(rf, p);
        drawCar(c, car);
    }

    void drawCar(Canvas c, Cars car) {
        int ci = Mods.car;
        float wr = car.wr * Mods.wheel;
        float cs = (float) Math.cos(ang), sn = (float) Math.sin(ang);
        // корпус
        Bitmap body = carBmp[ci];
        c.save();
        c.translate(sx(px), sy(py));
        c.rotate(-(float) Math.toDegrees(ang));
        c.scale(ppm / S, ppm / S);
        c.drawBitmap(body, CAR_ORG[ci][0] * S, -CAR_ORG[ci][1] * S, bp);
        c.restore();
        // колёса
        Bitmap wb = wheelBmp[ci];
        for (int w = 0; w < 2; w++) {
            float lx = (w == 0 ? -car.wb : car.wb) * 0.5f, ly = -car.wOff;
            float wx = px + lx * cs - ly * sn, wy = py + lx * sn + ly * cs;
            float X = sx(wx), Y = sy(wy);
            float side = (wb.getWidth() / S) * Mods.wheel * ppm;
            float spin = w == 0 ? spinR : spinF;
            c.save();
            c.translate(X, Y);
            c.rotate(-(float) Math.toDegrees(spin));
            float k = side / wb.getWidth();
            c.scale(k, k);
            c.drawBitmap(wb, -wb.getWidth() / 2f, -wb.getHeight() / 2f, bp);
            c.restore();
        }
    }

    void text(Canvas c, String s, float x, float y, float size, int color, Paint.Align al) {
        tp.setTextSize(size * d); tp.setColor(color); tp.setTextAlign(al);
        c.drawText(s, x, y, tp);
    }

    void pedal(Canvas c, RectF r, String label, boolean on, int col, boolean right) {
        p.setColor(0x55000000);
        rf.set(r.left, r.top + 5 * d, r.right, r.bottom + 5 * d); c.drawRoundRect(rf, 20 * d, 20 * d, p);
        p.setColor(on ? col : ((col & 0x00FFFFFF) | 0xDD000000));
        c.drawRoundRect(r, 20 * d, 20 * d, p);
        p.setColor(on ? 0x22000000 : 0x33FFFFFF);
        rf.set(r.left + 5 * d, r.top + 5 * d, r.right - 5 * d, r.top + r.height() * 0.45f);
        c.drawRoundRect(rf, 15 * d, 15 * d, p);
        p.setColor(0xFFFFFFFF);
        float cx = r.centerX(), cy = r.centerY() - 8 * d;
        path.reset();
        if (label.equals("ГАЗ")) { path.moveTo(cx - 14 * d, cy + 8 * d); path.lineTo(cx, cy - 10 * d); path.lineTo(cx + 14 * d, cy + 8 * d); }
        else if (label.equals("ТОРМОЗ")) { path.moveTo(cx - 14 * d, cy - 8 * d); path.lineTo(cx, cy + 10 * d); path.lineTo(cx + 14 * d, cy - 8 * d); }
        else { path.moveTo(cx - 12 * d, cy + 10 * d); path.lineTo(cx + 2 * d, cy - 12 * d); path.lineTo(cx + 2 * d, cy - 2 * d); path.lineTo(cx + 12 * d, cy - 2 * d); path.lineTo(cx - 2 * d, cy + 20 * d); path.lineTo(cx - 2 * d, cy + 10 * d); }
        path.close();
        c.drawPath(path, p);
        text(c, label, cx, r.bottom - 14 * d, 15, 0xFFFFFFFF, Paint.Align.CENTER);
    }

    void panel(Canvas c, float l, float t, float r, float b) {
        p.setColor(0x66000000);
        rf.set(l, t + 3 * d, r, b + 3 * d); c.drawRoundRect(rf, 14 * d, 14 * d, p);
        p.setColor(0xCC263238);
        rf.set(l, t, r, b); c.drawRoundRect(rf, 14 * d, 14 * d, p);
        p.setColor(0x22FFFFFF);
        rf.set(l + 3 * d, t + 3 * d, r - 3 * d, t + (b - t) * 0.45f); c.drawRoundRect(rf, 11 * d, 11 * d, p);
    }

    void drawHud(Canvas c) {
        float bx = 14 * d, by = 14 * d;
        panel(c, bx, by, bx + 230 * d, by + 82 * d);
        // топливо
        text(c, "ТОПЛ", bx + 6 * d, by + 26 * d, 11, 0xFFFFFFFF, Paint.Align.LEFT);
        float f = Mods.infFuel ? 1f : fuel / 100f;
        p.setColor(0xFF455A64);
        rf.set(bx + 40 * d, by + 12 * d, bx + 218 * d, by + 28 * d); c.drawRoundRect(rf, 8 * d, 8 * d, p);
        p.setColor(f > 0.25f ? 0xFFFFB300 : 0xFFE53935);
        rf.set(bx + 42 * d, by + 14 * d, bx + 42 * d + 174 * d * f, by + 26 * d); c.drawRoundRect(rf, 6 * d, 6 * d, p);
        if (Mods.infFuel) text(c, "∞", bx + 129 * d, by + 26 * d, 15, 0xFF263238, Paint.Align.CENTER);
        text(c, (int) distance + " м", bx + 12 * d, by + 58 * d, 24, 0xFFFFFFFF, Paint.Align.LEFT);
        p.setColor(0xFFFFB300); c.drawCircle(bx + 130 * d, by + 52 * d, 8 * d, p);
        p.setColor(0xFFFFF59D); c.drawCircle(bx + 130 * d, by + 52 * d, 4.5f * d, p);
        text(c, "" + Mods.coins, bx + 144 * d, by + 58 * d, 17, 0xFFFFE082, Paint.Align.LEFT);
        text(c, "рекорд " + (int) Mods.best + " м    +" + runCoins + " за заезд", bx + 12 * d, by + 76 * d, 11, 0xFFB0BEC5, Paint.Align.LEFT);

        // спидометр
        float sxc = W * 0.5f, syc = 14 * d;
        panel(c, sxc - 60 * d, syc, sxc + 60 * d, syc + 38 * d);
        text(c, (int) (Math.hypot(vx, vy) * 3.6f) + " км/ч", sxc, syc + 26 * d, 19, 0xFFFFFFFF, Paint.Align.CENTER);

        // кнопка MOD
        p.setColor(0xFF8E24AA);
        c.drawRoundRect(modR, 14 * d, 14 * d, p);
        p.setColor(0x33FFFFFF);
        rf.set(modR.left + 3 * d, modR.top + 3 * d, modR.right - 3 * d, modR.centerY()); c.drawRoundRect(rf, 11 * d, 11 * d, p);
        text(c, menu ? "ЗАКРЫТЬ" : "МОД МЕНЮ", modR.centerX(), modR.centerY() + 6 * d, 15, 0xFFFFFFFF, Paint.Align.CENTER);

        if (!menu) {
            pedal(c, gasR, "ГАЗ", gas || Mods.autoGas, 0xFF2E7D32, true);
            pedal(c, brakeR, "ТОРМОЗ", brake, 0xFFC62828, false);
            if (Mods.nitro) pedal(c, nitroR, "НИТРО", nitroOn, 0xFF1565C0, true);
        }
        if (!started && !menu) {
            panel(c, W * 0.5f - 190 * d, H * 0.24f, W * 0.5f + 190 * d, H * 0.24f + 86 * d);
            text(c, "Нажми ГАЗ, чтобы ехать", W * 0.5f, H * 0.24f + 38 * d, 24, 0xFFFFFFFF, Paint.Align.CENTER);
            text(c, Cars.ALL[Mods.car].name + "  •  машины и скорость в МОД МЕНЮ", W * 0.5f, H * 0.24f + 66 * d, 14, 0xFFCFD8DC, Paint.Align.CENTER);
        }
        if (over && !menu) {
            panel(c, W * 0.5f - 200 * d, H * 0.18f, W * 0.5f + 200 * d, H * 0.18f + 200 * d);
            text(c, overReason, W * 0.5f, H * 0.18f + 48 * d, 30, 0xFFFFFFFF, Paint.Align.CENTER);
            text(c, "Дистанция: " + (int) distance + " м", W * 0.5f, H * 0.18f + 90 * d, 20, 0xFFFFFFFF, Paint.Align.CENTER);
            text(c, "Монет за заезд: " + runCoins, W * 0.5f, H * 0.18f + 120 * d, 20, 0xFFFFD54F, Paint.Align.CENTER);
            text(c, "Тапни, чтобы заново", W * 0.5f, H * 0.18f + 164 * d, 18, 0xFFB0BEC5, Paint.Align.CENTER);
        }
    }

    void drawMenu(Canvas c) {
        p.setColor(0xDD101018);
        c.drawRect(0, 0, W, H, p);
        text(c, "МОД МЕНЮ", W * 0.5f, 44 * d, 26, 0xFFCE93D8, Paint.Align.CENTER);
        float L = panelLeft(), R = panelRight(), top = panelTop();
        c.save();
        c.clipRect(0, top - 6 * d, W, H);
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            float y0 = top + scroll + i * rowH();
            if (y0 > H || y0 + rowH() < top - 10 * d) continue;
            p.setColor(i % 2 == 0 ? 0x33FFFFFF : 0x22FFFFFF);
            rf.set(L, y0 + 3 * d, R, y0 + rowH() - 3 * d);
            c.drawRoundRect(rf, 10 * d, 10 * d, p);
            float cy = y0 + rowH() * 0.5f + 6 * d;
            text(c, r.label, L + 14 * d, cy, 17, 0xFFFFFFFF, Paint.Align.LEFT);
            float cl = L + (R - L) * 0.48f, cr = R - 24 * d;
            if (r.type == SLIDER) {
                float v = r.get.get();
                float t = (v - r.min) / (r.max - r.min);
                p.setColor(0xFF455A64);
                rf.set(cl, y0 + rowH() * 0.5f - 3 * d, cr, y0 + rowH() * 0.5f + 3 * d);
                c.drawRoundRect(rf, 3 * d, 3 * d, p);
                p.setColor(0xFFAB47BC);
                rf.set(cl, y0 + rowH() * 0.5f - 3 * d, cl + (cr - cl) * t, y0 + rowH() * 0.5f + 3 * d);
                c.drawRoundRect(rf, 3 * d, 3 * d, p);
                c.drawCircle(cl + (cr - cl) * t, y0 + rowH() * 0.5f, 11 * d, p);
                String s = (r.max - r.min > 20) ? "x" + (int) v : "x" + (Math.round(v * 100f) / 100f);
                text(c, s, R - 8 * d, cy - 14 * d, 13, 0xFFE1BEE7, Paint.Align.RIGHT);
            } else if (r.type == TOGGLE) {
                boolean on = r.get.get() > 0.5f;
                p.setColor(on ? 0xFF43A047 : 0xFF616161);
                rf.set(R - 78 * d, y0 + rowH() * 0.5f - 14 * d, R - 14 * d, y0 + rowH() * 0.5f + 14 * d);
                c.drawRoundRect(rf, 14 * d, 14 * d, p);
                p.setColor(0xFFFFFFFF);
                c.drawCircle(on ? R - 28 * d : R - 64 * d, y0 + rowH() * 0.5f, 10 * d, p);
            } else if (r.type == BUTTON) {
                p.setColor(0xFF6A1B9A);
                rf.set(R - 110 * d, y0 + rowH() * 0.5f - 15 * d, R - 14 * d, y0 + rowH() * 0.5f + 15 * d);
                c.drawRoundRect(rf, 12 * d, 12 * d, p);
                text(c, "OK", R - 62 * d, cy - 1 * d, 15, 0xFFFFFFFF, Paint.Align.CENTER);
            } else if (r.type == CAR) {
                Cars car = Cars.ALL[Mods.car];
                text(c, "◀", cl + 8 * d, cy, 20, 0xFFFFFFFF, Paint.Align.LEFT);
                text(c, car.name, (cl + cr) * 0.5f, cy, 19, car.color | 0xFF000000, Paint.Align.CENTER);
                text(c, "▶", cr, cy, 20, 0xFFFFFFFF, Paint.Align.RIGHT);
            }
        }
        c.restore();
    }
}
