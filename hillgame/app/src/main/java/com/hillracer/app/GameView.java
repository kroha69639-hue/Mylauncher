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
            if (!menu) { update(dt); particles(dt); }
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
        if (skyShader == null) skyShader = new LinearGradient(0, 0, 0, H, new int[]{0xFF2196F3, 0xFF64B5F6, 0xFFBBDEFB, 0xFFFFF3E0}, new float[]{0f, 0.35f, 0.7f, 1f}, Shader.TileMode.CLAMP);
        p.setShader(skyShader);
        c.drawRect(0, 0, W, H, p);
        p.setShader(null);
        // солнце
        p.setColor(0x33FFF59D); c.drawCircle(W * 0.82f, H * 0.2f, 70 * d, p);
        p.setColor(0x55FFF59D); c.drawCircle(W * 0.82f, H * 0.2f, 52 * d, p);
        p.setColor(0xFFFFEE58); c.drawCircle(W * 0.82f, H * 0.2f, 36 * d, p);
        drawClouds(c);
        drawRidge(c, 0.3f, 0.60f, 90, 0xFF90A4AE, 0.11f, 0.27f);
        drawRidge(c, 0.5f, 0.68f, 60, 0xFF66BB6A, 0.17f, 0.41f);
        drawRidge(c, 0.7f, 0.76f, 38, 0xFF43A047, 0.23f, 0.57f);

        drawTerrain(c);
        drawDecor(c);
        drawItems(c);
        drawShadowAndCar(c);
        drawParticles(c);
        drawHud(c);
        if (menu) drawMenu(c);
    }

    void drawClouds(Canvas c) {
        p.setColor(0xCCFFFFFF);
        float span = W + 400 * d;
        for (int i = 0; i < 6; i++) {
            float base = i * 260 * d - camX * (5 + i) * d - System.currentTimeMillis() % 400000 * 0.004f * d;
            float cx = ((base % span) + span) % span - 200 * d;
            float cy = (40 + (i * 37) % 90) * d;
            float r = (20 + (i * 7) % 14) * d;
            c.drawCircle(cx, cy, r, p);
            c.drawCircle(cx + r * 1.1f, cy + r * 0.15f, r * 0.85f, p);
            c.drawCircle(cx - r * 1.1f, cy + r * 0.2f, r * 0.75f, p);
            c.drawCircle(cx + r * 0.2f, cy - r * 0.45f, r * 0.8f, p);
            rf.set(cx - r * 1.8f, cy + r * 0.2f, cx + r * 1.9f, cy + r * 0.95f);
            c.drawRoundRect(rf, r * 0.4f, r * 0.4f, p);
        }
    }

    void drawRidge(Canvas c, float par, float baseY, float amp, int col, float f1, float f2) {
        p.setColor(col);
        path.reset(); path.moveTo(0, H);
        for (int x = 0; x <= W + 20; x += 14) {
            float wx = camX * par + (x - W * 0.3f) / ppm * par;
            float y = H * baseY - (float) (Math.sin(wx * f1) * 0.5 + 0.5 + Math.sin(wx * f2 + 2) * 0.3) * amp * d * 0.9f;
            path.lineTo(x, y);
        }
        path.lineTo(W + 20, H); path.close();
        c.drawPath(path, p);
    }

    Shader dirtShader;

    void drawTerrain(Canvas c) {
        float topY = H * 0.62f - 6 * ppm;
        path.reset();
        path.moveTo(0, H + 4);
        for (int x = 0; x <= W + 8; x += 6) {
            float wx = camX + (x - W * 0.3f) / ppm;
            path.lineTo(x, sy(terrain(wx)));
        }
        path.lineTo(W + 8, H + 4); path.close();
        if (dirtShader == null) dirtShader = new LinearGradient(0, 0, 0, H, new int[]{0xFF9B6B43, 0xFF7B4F2E, 0xFF4E2F1B}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
        p.setShader(dirtShader);
        c.drawPath(path, p);
        p.setShader(null);
        // камни и текстура земли
        for (int x = -40; x <= W + 40; x += 22) {
            long k = (long) Math.floor((camX + (x - W * 0.3f) / ppm) / 1.2f);
            float r1 = hash(k * 7 + 1), r2 = hash(k * 7 + 2), r3 = hash(k * 7 + 3);
            float wx = k * 1.2f + r1;
            float depth = (0.8f + r2 * 4.5f);
            float X = sx(wx), Y = sy(terrain(wx) - depth);
            if (Y > H + 10) continue;
            if (r3 > 0.55f) {
                p.setColor(0xFF8D8D8D);
                rf.set(X - 7 * d * (0.6f + r1), Y - 5 * d, X + 7 * d * (0.6f + r1), Y + 5 * d);
                c.drawOval(rf, p);
                p.setColor(0xFFB0B0B0);
                rf.set(X - 5 * d * (0.6f + r1), Y - 4 * d, X + 2 * d, Y);
                c.drawOval(rf, p);
            } else {
                p.setColor(0x33000000);
                c.drawCircle(X, Y, (2 + 3 * r2) * d, p);
            }
        }
        // тёмный край под травой
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(20 * d);
        p.setColor(0xFF6D4C2A);
        path.reset();
        for (int x = 0; x <= W + 8; x += 6) {
            float wx = camX + (x - W * 0.3f) / ppm;
            float yy = sy(terrain(wx)) + 8 * d;
            if (x == 0) path.moveTo(x, yy); else path.lineTo(x, yy);
        }
        c.drawPath(path, p);
        // трава
        p.setStrokeWidth(15 * d);
        p.setColor(0xFF2E9E3F);
        path.reset();
        for (int x = 0; x <= W + 8; x += 6) {
            float wx = camX + (x - W * 0.3f) / ppm;
            float yy = sy(terrain(wx)) + 2 * d;
            if (x == 0) path.moveTo(x, yy); else path.lineTo(x, yy);
        }
        c.drawPath(path, p);
        p.setStrokeWidth(8 * d);
        p.setColor(0xFF6FD66B);
        path.reset();
        for (int x = 0; x <= W + 8; x += 6) {
            float wx = camX + (x - W * 0.3f) / ppm;
            float yy = sy(terrain(wx)) - 1.5f * d;
            if (x == 0) path.moveTo(x, yy); else path.lineTo(x, yy);
        }
        c.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);
        // травинки
        p.setColor(0xFF2E9E3F);
        for (int x = -20; x <= W + 20; x += 15) {
            long k = (long) Math.floor((camX + (x - W * 0.3f) / ppm) / 0.7f);
            float r = hash(k * 13 + 5);
            if (r < 0.4f) continue;
            float wx = k * 0.7f + r * 0.5f;
            float X = sx(wx), Y = sy(terrain(wx)) - 5 * d;
            path.reset(); path.moveTo(X - 2 * d, Y + 6 * d); path.lineTo(X + (r - 0.7f) * 5 * d, Y - 5 * d * r - 2 * d); path.lineTo(X + 2 * d, Y + 6 * d); path.close();
            c.drawPath(path, p);
        }
    }

    void drawDecor(Canvas c) {
        float x0 = camX - W * 0.3f / ppm - 3, x1 = camX + W * 0.7f / ppm + 3;
        for (int k = (int) Math.floor(x0 / 7f); k <= (int) Math.ceil(x1 / 7f); k++) {
            if (k < 3) continue;
            float r = hash(k * 31L + 9);
            if (r < 0.35f) continue;
            float wx = k * 7f + r * 5f;
            float X = sx(wx), Y = sy(terrain(wx)) - 3 * d;
            int kind = (int) (hash(k * 17L + 4) * 4);
            if (kind <= 1) { // ёлка
                float h = (1.6f + r * 1.2f) * ppm;
                p.setColor(0xFF5D4037); rf.set(X - 0.12f * ppm, Y - 0.5f * ppm, X + 0.12f * ppm, Y + 3 * d); c.drawRect(rf, p);
                for (int l = 0; l < 3; l++) {
                    p.setColor(l % 2 == 0 ? 0xFF1B7A3A : 0xFF23943F);
                    float w2 = (0.75f - l * 0.16f) * ppm, yb = Y - 0.35f * ppm - l * h * 0.28f;
                    path.reset(); path.moveTo(X - w2, yb); path.lineTo(X, yb - h * 0.45f); path.lineTo(X + w2, yb); path.close();
                    c.drawPath(path, p);
                }
            } else if (kind == 2) { // куст
                p.setColor(0xFF2E7D32); c.drawCircle(X, Y - 0.25f * ppm, 0.45f * ppm, p);
                p.setColor(0xFF388E3C); c.drawCircle(X + 0.4f * ppm, Y - 0.2f * ppm, 0.35f * ppm, p);
                c.drawCircle(X - 0.4f * ppm, Y - 0.2f * ppm, 0.33f * ppm, p);
                p.setColor(0xFFE53935); c.drawCircle(X + 0.1f * ppm, Y - 0.3f * ppm, 3 * d, p);
            } else { // знак
                p.setColor(0xFF6D4C41); rf.set(X - 2 * d, Y - 1.1f * ppm, X + 2 * d, Y + 2 * d); c.drawRect(rf, p);
                p.setColor(0xFFFFCA28); rf.set(X - 0.5f * ppm, Y - 1.6f * ppm, X + 0.5f * ppm, Y - 0.95f * ppm); c.drawRoundRect(rf, 4 * d, 4 * d, p);
                text(c, ((int) wx / 10 * 10) + "", X, Y - 1.17f * ppm, 11, 0xFF3E2723, Paint.Align.CENTER);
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
                p.setColor(0x33FFEB3B); c.drawCircle(X, Y, 0.8f * ppm, p);
                p.setColor(0xFFC62828);
                rf.set(X - 0.38f * ppm, Y - 0.48f * ppm, X + 0.38f * ppm, Y + 0.48f * ppm); c.drawRoundRect(rf, 6 * d, 6 * d, p);
                p.setColor(0xFFEF5350);
                rf.set(X - 0.32f * ppm, Y - 0.42f * ppm, X + 0.1f * ppm, Y + 0.42f * ppm); c.drawRoundRect(rf, 5 * d, 5 * d, p);
                p.setColor(0xFFFFEB3B);
                rf.set(X - 0.18f * ppm, Y - 0.12f * ppm, X + 0.18f * ppm, Y + 0.2f * ppm); c.drawRoundRect(rf, 3 * d, 3 * d, p);
                p.setColor(0xFF424242);
                rf.set(X + 0.02f * ppm, Y - 0.62f * ppm, X + 0.28f * ppm, Y - 0.46f * ppm); c.drawRect(rf, p);
            } else {
                float w = Math.max(0.2f, (float) Math.abs(Math.cos(t * Math.PI * 2 + x * 0.7)));
                float R = 0.34f * ppm;
                p.setColor(0xFFFF8F00);
                rf.set(X - R * w, Y - R, X + R * w, Y + R); c.drawOval(rf, p);
                p.setColor(0xFFFFCA28);
                rf.set(X - R * w * 0.82f, Y - R * 0.82f, X + R * w * 0.82f, Y + R * 0.82f); c.drawOval(rf, p);
                p.setColor(0xFFFFF59D);
                rf.set(X - R * w * 0.45f, Y - R * 0.5f, X - R * w * 0.05f, Y); c.drawOval(rf, p);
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
        float wr = car.wr * Mods.wheel;
        float cs = (float) Math.cos(ang), sn = (float) Math.sin(ang);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setColor(0xFF1A1A1A);

        // колёса сзади корпуса (подвеска)
        for (int w = 0; w < 2; w++) {
            float lx = (w == 0 ? -car.wb : car.wb) * 0.5f, ly = -car.wOff;
            float wx = px + lx * cs - ly * sn, wy = py + lx * sn + ly * cs;
            float X = sx(wx), Y = sy(wy), R = wr * ppm;
            // стойка подвески
            float bx = sx(px + lx * cs - (-0.1f) * sn), by = sy(py + lx * sn + (-0.1f) * cs);
            line.setStrokeWidth(Math.max(3f, R * 0.14f));
            line.setColor(0xFF37474F);
            c.drawLine(bx, by, X, Y, line);
            // шина
            p.setColor(0xFF1F1F1F); c.drawCircle(X, Y, R, p);
            // протектор
            float spin = w == 0 ? spinR : spinF;
            p.setColor(0xFF2E2E2E);
            for (int s = 0; s < 14; s++) {
                float a = -spin + s * (float) (Math.PI * 2 / 14);
                float x1 = X + (float) Math.cos(a) * R * 0.86f, y1 = Y + (float) Math.sin(a) * R * 0.86f;
                c.drawCircle(x1, y1, R * 0.08f, p);
            }
            // диск
            p.setColor(0xFFB0BEC5); c.drawCircle(X, Y, R * 0.58f, p);
            p.setColor(0xFFECEFF1); c.drawCircle(X, Y, R * 0.47f, p);
            line.setColor(0xFF78909C);
            line.setStrokeWidth(Math.max(2f, R * 0.1f));
            for (int s = 0; s < 5; s++) {
                float a = -spin + s * (float) (Math.PI * 2 / 5);
                c.drawLine(X, Y, X + (float) Math.cos(a) * R * 0.5f, Y + (float) Math.sin(a) * R * 0.5f, line);
            }
            p.setColor(0xFF455A64); c.drawCircle(X, Y, R * 0.13f, p);
        }

        // корпус
        c.save();
        c.translate(sx(px), sy(py));
        c.rotate(-(float) Math.toDegrees(ang));
        c.scale(ppm, -ppm);
        float L = car.len, cl = L * 0.5f, cb = 0.5f, ct = 0.5f + car.cabH;
        line.setStrokeWidth(0.07f);
        line.setColor(0xFF1A1A1A);

        // нижняя часть кузова
        path.reset();
        path.moveTo(-L, -0.2f); path.lineTo(L, -0.2f); path.lineTo(L + 0.08f, 0.2f); path.lineTo(L - 0.1f, 0.42f);
        path.lineTo(L * 0.35f, 0.5f); path.lineTo(-L + 0.1f, 0.5f); path.lineTo(-L - 0.08f, 0.2f); path.close();
        p.setColor(car.color); c.drawPath(path, p);
        c.drawPath(path, line);
        // нижняя тёмная полоса
        p.setColor(car.color2);
        rf.set(-L + 0.02f, -0.2f, L - 0.02f, -0.02f); c.drawRect(rf, p);
        // блик
        p.setColor(0x44FFFFFF);
        rf.set(-L + 0.2f, 0.28f, L - 0.3f, 0.38f); c.drawRoundRect(rf, 0.05f, 0.05f, p);

        // кабина
        path.reset();
        path.moveTo(-cl - 0.35f, cb); path.lineTo(-cl + 0.02f, ct); path.lineTo(cl * 0.55f, ct); path.lineTo(cl + 0.55f, cb); path.close();
        p.setColor(car.color); c.drawPath(path, p);
        c.drawPath(path, line);
        // окно
        path.reset();
        path.moveTo(-cl - 0.18f, cb + 0.06f); path.lineTo(-cl + 0.08f, ct - 0.07f); path.lineTo(cl * 0.55f - 0.05f, ct - 0.07f); path.lineTo(cl + 0.33f, cb + 0.06f); path.close();
        p.setShader(new LinearGradient(0, ct, 0, cb, 0xFFE1F5FE, 0xFF4FC3F7, Shader.TileMode.CLAMP));
        c.drawPath(path, p);
        p.setShader(null);
        // водитель
        float hx = -cl * 0.05f, hy = cb + car.cabH * 0.5f;
        p.setColor(0xFFFFCC80); c.drawCircle(hx, hy, 0.2f, p);
        p.setColor(0xFF1A1A1A); c.drawCircle(hx + 0.07f, hy + 0.04f, 0.035f, p);
        p.setColor(0xFFD32F2F);
        rf.set(hx - 0.22f, hy + 0.1f, hx + 0.2f, hy + 0.26f); c.drawRoundRect(rf, 0.08f, 0.08f, p);
        rf.set(hx + 0.1f, hy + 0.1f, hx + 0.36f, hy + 0.17f); c.drawRect(rf, p);
        // бамперы
        p.setColor(0xFF90A4AE);
        rf.set(L - 0.02f, -0.2f, L + 0.14f, 0.12f); c.drawRoundRect(rf, 0.05f, 0.05f, p);
        rf.set(-L - 0.14f, -0.2f, -L + 0.02f, 0.12f); c.drawRoundRect(rf, 0.05f, 0.05f, p);
        // фары
        p.setColor(0x33FFF59D);
        path.reset(); path.moveTo(L, 0.3f); path.lineTo(L + 2.2f, 0.7f); path.lineTo(L + 2.2f, -0.1f); path.close();
        c.drawPath(path, p);
        p.setColor(0xFFFFF59D); c.drawCircle(L - 0.12f, 0.3f, 0.12f, p);
        p.setColor(0xFFD32F2F); c.drawCircle(-L + 0.12f, 0.3f, 0.09f, p);
        // выхлоп
        p.setColor(0xFF455A64);
        rf.set(-L - 0.2f, -0.12f, -L + 0.02f, -0.04f); c.drawRect(rf, p);
        c.restore();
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
