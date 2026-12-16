package com.hillracer.app;

import android.content.Context;
import android.graphics.Canvas;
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

    public GameView(Context c) {
        super(c);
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

    void layout(int w, int h) {
        W = w; H = h;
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
            if (!menu) update(dt);
            Canvas c = null;
            try {
                c = holder.lockCanvas();
                if (c != null) { if (W == 0) layout(c.getWidth(), c.getHeight()); render(c); }
            } catch (Exception ignored) {
            } finally {
                if (c != null) try { holder.unlockCanvasAndPost(c); } catch (Exception ignored) {}
            }
            try { Thread.sleep(4); } catch (InterruptedException ignored) {}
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
        float[][] pts = {
            {-c.len, 0.0f}, {c.len, 0.0f}, {0f, -c.wOff * 0.2f - 0.25f},
            {-c.len * 0.25f, 0.5f + c.cabH}, {c.len * 0.1f, 0.5f + c.cabH}
        };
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

    // ---------------------------------------------------------------- рисование
    float sx(float wx) { return W * 0.3f + (wx - camX) * ppm; }
    float sy(float wy) { return H * 0.62f - (wy - camY) * ppm; }

    void render(Canvas c) {
        // небо
        p.setShader(new LinearGradient(0, 0, 0, H, 0xFF4FC3F7, 0xFFE1F5FE, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, H, p);
        p.setShader(null);
        // облака / дальние холмы
        p.setColor(0xFF81C784);
        path.reset(); path.moveTo(0, H);
        for (int x = 0; x <= W; x += 16) {
            float wx = camX * 0.3f + (x - W * 0.3f) / ppm * 0.5f;
            path.lineTo(x, H * 0.72f - (float) (Math.sin(wx * 0.13) * 40 + Math.sin(wx * 0.31) * 15) * d * 0.9f);
        }
        path.lineTo(W, H); path.close();
        c.drawPath(path, p);
        p.setColor(0xFFFFFFFF);
        for (int i = 0; i < 5; i++) {
            float cx = ((i * 330 * d - camX * 6 * d) % (W + 300 * d) + (W + 300 * d)) % (W + 300 * d) - 150 * d;
            c.drawCircle(cx, 70 * d + i * 18 * d, 26 * d, p);
            c.drawCircle(cx + 28 * d, 78 * d + i * 18 * d, 20 * d, p);
            c.drawCircle(cx - 26 * d, 80 * d + i * 18 * d, 18 * d, p);
        }

        drawTerrain(c);
        drawItems(c);
        drawCar(c);
        drawHud(c);
        if (menu) drawMenu(c);
    }

    void drawTerrain(Canvas c) {
        path.reset();
        path.moveTo(0, H + 4);
        for (int x = 0; x <= W + 8; x += 6) {
            float wx = camX + (x - W * 0.3f) / ppm;
            path.lineTo(x, sy(terrain(wx)));
        }
        path.lineTo(W + 8, H + 4); path.close();
        p.setShader(new LinearGradient(0, H * 0.4f, 0, H, 0xFF8D6E63, 0xFF4E342E, Shader.TileMode.CLAMP));
        c.drawPath(path, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(10 * d);
        p.setColor(0xFF4CAF50);
        path.reset();
        for (int x = 0; x <= W + 8; x += 6) {
            float wx = camX + (x - W * 0.3f) / ppm;
            float yy = sy(terrain(wx)) + 2 * d;
            if (x == 0) path.moveTo(x, yy); else path.lineTo(x, yy);
        }
        c.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);
    }

    void drawItems(Canvas c) {
        float x0 = camX - W * 0.3f / ppm - 2, x1 = camX + W * 0.7f / ppm + 2;
        items(x0, x1, (id, x, y, fuelCan) -> {
            if (taken.contains(id)) return;
            float X = sx(x), Y = sy(y);
            if (fuelCan) {
                p.setColor(0xFFD32F2F);
                rf.set(X - 0.4f * ppm, Y - 0.5f * ppm, X + 0.4f * ppm, Y + 0.5f * ppm);
                c.drawRoundRect(rf, 5 * d, 5 * d, p);
                p.setColor(0xFFFFFFFF);
                rf.set(X - 0.2f * ppm, Y - 0.25f * ppm, X + 0.2f * ppm, Y + 0.1f * ppm);
                c.drawRect(rf, p);
            } else {
                float w = (float) Math.abs(Math.cos((System.currentTimeMillis() % 1200) / 1200.0 * Math.PI * 2 + x));
                p.setColor(0xFFFFB300);
                rf.set(X - 0.32f * ppm * Math.max(0.25f, w), Y - 0.32f * ppm, X + 0.32f * ppm * Math.max(0.25f, w), Y + 0.32f * ppm);
                c.drawOval(rf, p);
                p.setColor(0xFFFFE082);
                rf.inset(0.08f * ppm * Math.max(0.25f, w), 0.08f * ppm);
                c.drawOval(rf, p);
            }
        });
    }

    void drawCar(Canvas c) {
        Cars car = Cars.ALL[Mods.car];
        float wr = car.wr * Mods.wheel;
        float cs = (float) Math.cos(ang), sn = (float) Math.sin(ang);
        // корпус
        c.save();
        c.translate(sx(px), sy(py));
        c.rotate(-(float) Math.toDegrees(ang));
        c.scale(ppm, -ppm);
        p.setColor(car.color);
        rf.set(-car.len, -0.22f, car.len, 0.5f);
        c.drawRoundRect(rf, 0.2f, 0.2f, p);
        p.setColor(car.color2);
        rf.set(-car.len, -0.22f, car.len, -0.02f);
        c.drawRoundRect(rf, 0.15f, 0.15f, p);
        // кабина
        p.setColor(car.color);
        path.reset();
        float cl = car.len * 0.5f;
        path.moveTo(-cl - 0.25f, 0.5f); path.lineTo(-cl, 0.5f + car.cabH); path.lineTo(cl * 0.5f, 0.5f + car.cabH);
        path.lineTo(cl + 0.35f, 0.5f); path.close();
        c.drawPath(path, p);
        p.setColor(0xFFB3E5FC);
        path.reset();
        path.moveTo(-cl - 0.05f, 0.56f); path.lineTo(-cl + 0.08f, 0.5f + car.cabH - 0.06f); path.lineTo(cl * 0.5f - 0.05f, 0.5f + car.cabH - 0.06f);
        path.lineTo(cl + 0.15f, 0.56f); path.close();
        c.drawPath(path, p);
        // водитель
        p.setColor(0xFFFFCC80);
        c.drawCircle(-cl * 0.1f, 0.5f + car.cabH * 0.55f, 0.17f, p);
        // фара
        p.setColor(0xFFFFF59D);
        c.drawCircle(car.len - 0.1f, 0.25f, 0.12f, p);
        p.setColor(0xFFEF5350);
        c.drawCircle(-car.len + 0.1f, 0.25f, 0.09f, p);
        c.restore();

        // колёса
        for (int w = 0; w < 2; w++) {
            float lx = (w == 0 ? -car.wb : car.wb) * 0.5f, ly = -car.wOff;
            float wx = px + lx * cs - ly * sn, wy = py + lx * sn + ly * cs;
            float X = sx(wx), Y = sy(wy), R = wr * ppm;
            p.setColor(0xFF212121);
            c.drawCircle(X, Y, R, p);
            p.setColor(0xFF757575);
            c.drawCircle(X, Y, R * 0.55f, p);
            float spin = w == 0 ? spinR : spinF;
            p.setColor(0xFFBDBDBD);
            p.setStrokeWidth(Math.max(2f, R * 0.12f));
            for (int s = 0; s < 4; s++) {
                float a = -spin + s * (float) Math.PI / 2;
                c.drawLine(X, Y, X + (float) Math.cos(a) * R * 0.5f, Y + (float) Math.sin(a) * R * 0.5f, p);
            }
            p.setColor(0xFF424242);
            c.drawCircle(X, Y, R * 0.12f, p);
        }
    }

    void text(Canvas c, String s, float x, float y, float size, int color, Paint.Align al) {
        tp.setTextSize(size * d); tp.setColor(color); tp.setTextAlign(al);
        c.drawText(s, x, y, tp);
    }

    void pedal(Canvas c, RectF r, String label, boolean on, int col) {
        p.setColor(on ? col : (col & 0x00FFFFFF) | 0xAA000000);
        c.drawRoundRect(r, 16 * d, 16 * d, p);
        p.setColor(0x33FFFFFF);
        rf.set(r.left + 4 * d, r.top + 4 * d, r.right - 4 * d, r.top + r.height() * 0.45f);
        c.drawRoundRect(rf, 12 * d, 12 * d, p);
        text(c, label, r.centerX(), r.centerY() + 7 * d, 20, 0xFFFFFFFF, Paint.Align.CENTER);
    }

    void drawHud(Canvas c) {
        // топливо
        float bx = 16 * d, by = 16 * d, bw = 180 * d, bh = 18 * d;
        p.setColor(0x88000000);
        rf.set(bx, by, bx + bw, by + bh); c.drawRoundRect(rf, 8 * d, 8 * d, p);
        float f = Mods.infFuel ? 1f : fuel / 100f;
        p.setColor(f > 0.25f ? 0xFFFFA000 : 0xFFE53935);
        rf.set(bx + 2 * d, by + 2 * d, bx + 2 * d + (bw - 4 * d) * f, by + bh - 2 * d); c.drawRoundRect(rf, 6 * d, 6 * d, p);
        text(c, Mods.infFuel ? "ТОПЛИВО ∞" : "ТОПЛИВО", bx + bw + 8 * d, by + 15 * d, 14, 0xFF263238, Paint.Align.LEFT);
        text(c, (int) distance + " м", 16 * d, 64 * d, 26, 0xFF263238, Paint.Align.LEFT);
        text(c, "Монеты: " + Mods.coins + "   Рекорд: " + (int) Mods.best + " м", 16 * d, 90 * d, 15, 0xFF263238, Paint.Align.LEFT);
        text(c, (int) (Math.hypot(vx, vy) * 3.6f) + " км/ч", W * 0.5f, 34 * d, 20, 0xFF263238, Paint.Align.CENTER);

        // кнопка MOD
        p.setColor(0xCC6A1B9A);
        c.drawRoundRect(modR, 14 * d, 14 * d, p);
        text(c, menu ? "ЗАКРЫТЬ" : "МОД МЕНЮ", modR.centerX(), modR.centerY() + 6 * d, 15, 0xFFFFFFFF, Paint.Align.CENTER);

        if (!menu) {
            pedal(c, gasR, "ГАЗ", gas || Mods.autoGas, 0xFF2E7D32);
            pedal(c, brakeR, "ТОРМОЗ", brake, 0xFFC62828);
            if (Mods.nitro) pedal(c, nitroR, "НИТРО", nitroOn, 0xFF1565C0);
        }
        if (!started && !menu) {
            text(c, "Нажми ГАЗ, чтобы ехать", W * 0.5f, H * 0.3f, 28, 0xFF263238, Paint.Align.CENTER);
            text(c, Cars.ALL[Mods.car].name + "  •  машины и скорость в МОД МЕНЮ", W * 0.5f, H * 0.3f + 34 * d, 16, 0xFF37474F, Paint.Align.CENTER);
        }
        if (over && !menu) {
            p.setColor(0xAA000000);
            rf.set(W * 0.25f, H * 0.2f, W * 0.75f, H * 0.62f);
            c.drawRoundRect(rf, 20 * d, 20 * d, p);
            text(c, overReason, W * 0.5f, H * 0.2f + 48 * d, 30, 0xFFFFFFFF, Paint.Align.CENTER);
            text(c, "Дистанция: " + (int) distance + " м", W * 0.5f, H * 0.2f + 86 * d, 20, 0xFFFFFFFF, Paint.Align.CENTER);
            text(c, "Монет за заезд: " + runCoins, W * 0.5f, H * 0.2f + 114 * d, 20, 0xFFFFD54F, Paint.Align.CENTER);
            text(c, "Тапни, чтобы заново", W * 0.5f, H * 0.2f + 150 * d, 18, 0xFFB0BEC5, Paint.Align.CENTER);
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
