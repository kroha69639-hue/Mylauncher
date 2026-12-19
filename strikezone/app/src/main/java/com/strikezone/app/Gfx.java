package com.strikezone.app;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.opengl.GLES30;
import android.opengl.GLUtils;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/** Тонкий слой над GLES 3.0: 3D-шейдер с туманом, 2D-пакетная отрисовка, атлас шрифта. */
final class Gfx {
    int p3, p2, vboStatic, vboDyn, staticVerts;
    int u3VP, u3LVP, u3Sun, u3SunCol, u3Cam, u3Fog, u3Top, u3Gnd, u3FogK, u3Amb, u3Mode, u3Shadow, u3Texel, u3Sh, u2Res, u2Tex;
    int u3Model, u3Team, uSModel; int[] propVbo = new int[Models.P_COUNT], propIbo = new int[Models.P_COUNT]; static final float[] IDENT = {1,0,0,0,0,1,0,0,0,0,1,0,0,0,0,1};
    int pS, pK, uSLVP, shTex, shFbo; boolean shadowOk; float[] lvp = new float[16]; int SH = 2048, qual = 2, u3Q;
    static int loc(int p, String n) { return GLES30.glGetUniformLocation(p, n); }
    int fontTex, radarTex = 0, curTex;
    float screenW, screenH;
    private FloatBuffer dynBuf = ByteBuffer.allocateDirect(1 << 20).order(ByteOrder.nativeOrder()).asFloatBuffer();

    // 2D-пакет
    private float[] ub = new float[8 * 6 * 2048]; private int un = 0;
    private FloatBuffer ubBuf = ByteBuffer.allocateDirect(8 * 6 * 2048 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
    private int vbo2;

    static final String CH = " !\"#$%&'()*+,-./0123456789:;<=>?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]^_`abcdefghijklmnopqrstuvwxyz{|}~«»"
            + "АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯабвгдеёжзийклмнопрстуфхцчшщъыьэюя";
    private final int[] cmap = new int[1280];
    private final float[] adv = new float[256];

    static int compile(int type, String src) {
        int s = GLES30.glCreateShader(type);
        GLES30.glShaderSource(s, src); GLES30.glCompileShader(s);
        int[] ok = new int[1]; GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) throw new RuntimeException("shader: " + GLES30.glGetShaderInfoLog(s));
        return s;
    }
    static int program(String vs, String fs) {
        int p = GLES30.glCreateProgram();
        GLES30.glAttachShader(p, compile(GLES30.GL_VERTEX_SHADER, vs)); GLES30.glAttachShader(p, compile(GLES30.GL_FRAGMENT_SHADER, fs));
        GLES30.glLinkProgram(p);
        int[] ok = new int[1]; GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0);
        if (ok[0] == 0) throw new RuntimeException("link: " + GLES30.glGetProgramInfoLog(p));
        return p;
    }

    void init() {
        p3 = program(Shaders.WORLD_VS, Shaders.WORLD_FS);
        u3VP = loc(p3, "uVP"); u3LVP = loc(p3, "uLVP"); u3Sun = loc(p3, "uSun"); u3SunCol = loc(p3, "uSunCol"); u3Cam = loc(p3, "uCam"); u3Fog = loc(p3, "uFog");
        u3Top = loc(p3, "uSkyTop"); u3Gnd = loc(p3, "uGround"); u3FogK = loc(p3, "uFogK"); u3Amb = loc(p3, "uAmb"); u3Mode = loc(p3, "uMode");
        u3Model = loc(p3, "uModel"); u3Team = loc(p3, "uTeam"); u3Q = loc(p3, "uQ"); u3Shadow = loc(p3, "uShadow"); u3Texel = loc(p3, "uTexel"); u3Sh = loc(p3, "uSh");
        pS = program(Shaders.SHADOW_VS, Shaders.SHADOW_FS); uSLVP = loc(pS, "uLVP"); uSModel = loc(pS, "uModel");
        pK = program(Shaders.SKY_VS, Shaders.SKY_FS);
        makeNoise(); GLES30.glUseProgram(p3); GLES30.glUniform1i(loc(p3, "uNz"), 2); GLES30.glUseProgram(pK); GLES30.glUniform1i(loc(pK, "uNz"), 2);
        initShadow();
        p2 = program(
            "#version 300 es\nlayout(location=0) in vec2 aP; layout(location=1) in vec2 aT; layout(location=2) in vec4 aC;\n"
            + "uniform vec2 uRes; out vec2 vT; out vec4 vC;\n"
            + "void main(){ vT=aT; vC=aC; gl_Position=vec4(aP.x/uRes.x*2.0-1.0, 1.0-aP.y/uRes.y*2.0, 0.0, 1.0); }",
            "#version 300 es\nprecision mediump float; in vec2 vT; in vec4 vC; uniform sampler2D uTex; out vec4 o;\n"
            + "void main(){ o=texture(uTex,vT)*vC; }");
        u2Res = GLES30.glGetUniformLocation(p2, "uRes"); u2Tex = GLES30.glGetUniformLocation(p2, "uTex");
        int[] b = new int[3]; GLES30.glGenBuffers(3, b, 0); vboStatic = b[0]; vboDyn = b[1]; vbo2 = b[2];
        buildFont();
    }

    private void buildFont() {
        Bitmap bm = Bitmap.createBitmap(1024, 1024, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bm);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(0xffffffff); p.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)); p.setTextSize(44);
        java.util.Arrays.fill(cmap, -1);
        for (int i = 0; i < CH.length(); i++) {
            char ch = CH.charAt(i); cmap[ch] = i;
            int col = i % 16, row = i / 16;
            c.drawText(String.valueOf(ch), col * 64 + 4, row * 64 + 48, p);
            adv[i] = p.measureText(String.valueOf(ch));
        }
        Paint w = new Paint(); w.setColor(0xffffffff); c.drawRect(960, 960, 1024, 1024, w);
        int[] t = new int[1]; GLES30.glGenTextures(1, t, 0); fontTex = t[0];
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fontTex);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE);
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bm, 0); bm.recycle();
        curTex = fontTex;
    }

    int makeTexture(Bitmap bm, boolean nearest) {
        int[] t = new int[1]; GLES30.glGenTextures(1, t, 0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, t[0]);
        int f = nearest ? GLES30.GL_NEAREST : GLES30.GL_LINEAR;
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, f);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, f);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE);
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bm, 0);
        return t[0];
    }

    // ------------------------------------------------------------------ 3D
    // статичная карта разбита на куски по сетке: невидимые не рисуем
    static final float CS = 12f; int nCh; int[] chStart, chCount; float[] chCx, chCz, chR;
    void uploadStatic(Mesh m) {
        final int ST = Mesh.STRIDE, tris = m.n / (ST * 3);
        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE; int[] key = new int[tris * 2];
        for (int t = 0; t < tris; t++) {
            float cx = 0, cz = 0; for (int k = 0; k < 3; k++) { cx += m.v[(t * 3 + k) * ST]; cz += m.v[(t * 3 + k) * ST + 2]; }
            int gx = (int) Math.floor(cx / 3 / CS), gz = (int) Math.floor(cz / 3 / CS); key[t * 2] = gx; key[t * 2 + 1] = gz;
            minX = Math.min(minX, gx); maxX = Math.max(maxX, gx); minZ = Math.min(minZ, gz); maxZ = Math.max(maxZ, gz);
        }
        if (tris == 0) { staticVerts = 0; nCh = 0; return; }
        int gw = maxX - minX + 1, gh = maxZ - minZ + 1, cells = gw * gh; int[] cnt = new int[cells + 1];
        for (int t = 0; t < tris; t++) cnt[(key[t * 2 + 1] - minZ) * gw + (key[t * 2] - minX) + 1]++;
        for (int i = 0; i < cells; i++) cnt[i + 1] += cnt[i];
        float[] out = new float[m.n]; int[] pos = new int[cells]; float[] bx0 = new float[cells], bx1 = new float[cells], bz0 = new float[cells], bz1 = new float[cells];
        java.util.Arrays.fill(bx0, 1e9f); java.util.Arrays.fill(bz0, 1e9f); java.util.Arrays.fill(bx1, -1e9f); java.util.Arrays.fill(bz1, -1e9f);
        for (int t = 0; t < tris; t++) {
            int c = (key[t * 2 + 1] - minZ) * gw + (key[t * 2] - minX); int d = (cnt[c] + pos[c]++) * 3 * ST;
            System.arraycopy(m.v, t * 3 * ST, out, d, 3 * ST);
            for (int k = 0; k < 3; k++) { float x = m.v[(t * 3 + k) * ST], z = m.v[(t * 3 + k) * ST + 2]; bx0[c] = Math.min(bx0[c], x); bx1[c] = Math.max(bx1[c], x); bz0[c] = Math.min(bz0[c], z); bz1[c] = Math.max(bz1[c], z); }
        }
        int ne = 0; for (int c = 0; c < cells; c++) if (pos[c] > 0) ne++;
        nCh = ne; chStart = new int[ne]; chCount = new int[ne]; chCx = new float[ne]; chCz = new float[ne]; chR = new float[ne]; int q = 0;
        for (int c = 0; c < cells; c++) if (pos[c] > 0) {
            chStart[q] = cnt[c] * 3; chCount[q] = pos[c] * 3; chCx[q] = (bx0[c] + bx1[c]) / 2; chCz[q] = (bz0[c] + bz1[c]) / 2;
            chR[q] = 0.5f * (float) Math.hypot(bx1[c] - bx0[c], bz1[c] - bz0[c]) + 0.5f; q++;
        }
        FloatBuffer fb = ByteBuffer.allocateDirect(m.n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        fb.put(out, 0, m.n); fb.position(0);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboStatic);
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, m.n * 4, fb, GLES30.GL_STATIC_DRAW);
        staticVerts = m.n / Mesh.STRIDE;
    }
    int lastStaticDraw;
    /** рисует только кусочки карты в конусе обзора (по XZ) и ближе far */
    void drawStaticView(float ex, float ez, float yaw, float fov, float aspect, float far) {
        if (staticVerts == 0) return; if (nCh == 0) { drawStatic(); return; }
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboStatic); attribs();
        float fx = (float) Math.sin(yaw), fz = -(float) Math.cos(yaw), rx = -fz, rz = fx;
        float th = (float) Math.tan(Math.toRadians(fov) / 2) * aspect * 1.35f + 0.2f; int runS = -1, runC = 0, drawn = 0;
        for (int i = 0; i < nCh; i++) {
            float dx = chCx[i] - ex, dz = chCz[i] - ez, r = chR[i], fw = dx * fx + dz * fz, lat = Math.abs(dx * rx + dz * rz);
            boolean vis = fw > -r && fw - r < far && lat < fw * th + r * 1.5f + 3f;
            if (vis) { if (runS < 0) { runS = chStart[i]; runC = chCount[i]; } else if (runS + runC == chStart[i]) runC += chCount[i]; else { GLES30.glDrawArrays(GLES30.GL_TRIANGLES, runS, runC); drawn += runC; runS = chStart[i]; runC = chCount[i]; } }
        }
        if (runS >= 0) { GLES30.glDrawArrays(GLES30.GL_TRIANGLES, runS, runC); drawn += runC; }
        lastStaticDraw = drawn;
    }
    /** для теней: куски в радиусе range вокруг камеры */
    void drawStaticNear(float ex, float ez, float range) {
        if (staticVerts == 0) return; if (nCh == 0 || range <= 0) { drawStatic(); return; }
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboStatic); attribs(); int runS = -1, runC = 0;
        for (int i = 0; i < nCh; i++) {
            float dx = chCx[i] - ex, dz = chCz[i] - ez; float rr = range + chR[i]; boolean vis = dx * dx + dz * dz < rr * rr;
            if (vis) { if (runS < 0) { runS = chStart[i]; runC = chCount[i]; } else if (runS + runC == chStart[i]) runC += chCount[i]; else { GLES30.glDrawArrays(GLES30.GL_TRIANGLES, runS, runC); runS = chStart[i]; runC = chCount[i]; } }
        }
        if (runS >= 0) GLES30.glDrawArrays(GLES30.GL_TRIANGLES, runS, runC);
    }

    /** меняет размер карты теней (пересоздаёт хранилище глубины) */
    void setShadowSize(int sz) {
        if (sz == SH || shTex == 0) return; SH = sz;
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shTex);
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT24, SH, SH, 0, GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, null);
    }
    void initShadow() {
        int[] t = new int[1]; GLES30.glGenTextures(1, t, 0); shTex = t[0];
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shTex);
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT24, SH, SH, 0, GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, null);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_MODE, GLES30.GL_COMPARE_REF_TO_TEXTURE);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_FUNC, GLES30.GL_LEQUAL);
        int[] f = new int[1]; GLES30.glGenFramebuffers(1, f, 0); shFbo = f[0];
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shFbo);
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, shTex, 0);
        GLES30.glDrawBuffers(1, new int[]{GLES30.GL_NONE}, 0); GLES30.glReadBuffer(GLES30.GL_NONE);
        shadowOk = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE;
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0);
    }

    static float[] ortho(float l, float r, float b, float t, float n, float f) {
        float[] m = new float[16]; m[0] = 2 / (r - l); m[5] = 2 / (t - b); m[10] = -2 / (f - n); m[12] = -(r + l) / (r - l); m[13] = -(t + b) / (t - b); m[14] = -(f + n) / (f - n); m[15] = 1; return m;
    }
    static float[] lookAt(float ex, float ey, float ez, float tx, float ty, float tz) {
        float fx = tx - ex, fy = ty - ey, fz = tz - ez, l = (float) Math.sqrt(fx * fx + fy * fy + fz * fz); fx /= l; fy /= l; fz /= l;
        float rx = fy * 0 - fz * 1, ry = fz * 0 - fx * 0, rz = fx * 1 - fy * 0;             // f x (0,1,0)
        l = (float) Math.sqrt(rx * rx + ry * ry + rz * rz); rx /= l; ry /= l; rz /= l;
        float ux = ry * fz - rz * fy, uy = rz * fx - rx * fz, uz = rx * fy - ry * fx;
        float[] m = new float[16];
        m[0] = rx; m[4] = ry; m[8] = rz; m[12] = -(rx * ex + ry * ey + rz * ez);
        m[1] = ux; m[5] = uy; m[9] = uz; m[13] = -(ux * ex + uy * ey + uz * ez);
        m[2] = -fx; m[6] = -fy; m[10] = -fz; m[14] = fx * ex + fy * ey + fz * ez; m[15] = 1; return m;
    }

    /** проход теней: потом рисуем drawStatic()/drawDyn() и вызываем shadowEnd() */
    boolean shadowBegin(GameMap map) {
        if (!shadowOk) return false;
        float cx = map.W / 2f, cz = map.H / 2f, R = 0.5f * (float) Math.sqrt(map.W * map.W + map.H * map.H) + 4f;
        float sl = (float) Math.sqrt(map.sunX * map.sunX + map.sunY * map.sunY + map.sunZ * map.sunZ), d = R + 20f;
        lvp = mul(ortho(-R, R, -R, R, 1, 2 * R + 40), lookAt(cx + map.sunX / sl * d, map.sunY / sl * d, cz + map.sunZ / sl * d, cx, 0, cz));
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shFbo); GLES30.glViewport(0, 0, SH, SH);
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT); GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDisable(GLES30.GL_BLEND);
        GLES30.glUseProgram(pS); GLES30.glUniformMatrix4fv(uSLVP, 1, false, lvp, 0); GLES30.glUniformMatrix4fv(uSModel, 1, false, IDENT, 0);
        GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL); GLES30.glPolygonOffset(2f, 4f);
        return true;
    }
    void shadowEnd(int w, int h) {
        GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0); GLES30.glViewport(0, 0, w, h);
    }

    private int kF = -1, kR, kU, kTan, kSun, kTop, kBot, kFog, kSunCol, kTime;
    void drawSky(GameMap map, float yaw, float pit, float fov, float aspect, float time) {
        GLES30.glDisable(GLES30.GL_DEPTH_TEST); GLES30.glUseProgram(pK);
        float sy = (float) Math.sin(yaw), cy = (float) Math.cos(yaw), sp = (float) Math.sin(pit), cp = (float) Math.cos(pit);
        float fx = sy * cp, fy = sp, fz = -cy * cp, rx = cy, rz = sy, ux = -rz * fy, uy = rz * fx - rx * fz, uz = rx * fy;
        float th = (float) Math.tan(Math.toRadians(fov) / 2);
        if (kF < 0) { kF = loc(pK, "uF"); kR = loc(pK, "uR"); kU = loc(pK, "uU"); kTan = loc(pK, "uTan"); kSun = loc(pK, "uSun"); kTop = loc(pK, "uTop"); kBot = loc(pK, "uBot"); kFog = loc(pK, "uFog"); kSunCol = loc(pK, "uSunCol"); kTime = loc(pK, "uTime"); }
        GLES30.glUniform3f(kF, fx, fy, fz); GLES30.glUniform3f(kR, rx, 0, rz); GLES30.glUniform3f(kU, ux, uy, uz);
        GLES30.glUniform2f(kTan, th * aspect, th);
        GLES30.glUniform3f(kSun, map.sunX, map.sunY, map.sunZ); rgbU(kTop, map.skyTop); rgbU(kBot, map.skyBottom);
        rgbU(kFog, map.fog); rgbU(kSunCol, map.sunCol); GLES30.glUniform1f(kTime, time);
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3);
        GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT);
    }
    private void rgbU(int l, int c) { GLES30.glUniform3f(l, ((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f); }

    /** sun: направление на солнце (в мировых или видовых координатах) */
    void begin3D(float[] vp, GameMap map, float cx, float cy, float cz, float fogK, float amb, boolean viewSpaceLight) {
        GLES30.glUseProgram(p3);
        GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDisable(GLES30.GL_BLEND); GLES30.glDisable(GLES30.GL_CULL_FACE);
        GLES30.glUniformMatrix4fv(u3VP, 1, false, vp, 0); GLES30.glUniformMatrix4fv(u3Model, 1, false, IDENT, 0); GLES30.glUniform3f(u3Team, 0.3f, 0.3f, 0.3f); GLES30.glUniformMatrix4fv(u3LVP, 1, false, lvp, 0);
        if (viewSpaceLight) GLES30.glUniform3f(u3Sun, 0.3f, 0.8f, 0.5f); else GLES30.glUniform3f(u3Sun, map.sunX, map.sunY, map.sunZ);
        rgbU(u3SunCol, map.sunCol); GLES30.glUniform3f(u3Cam, cx, cy, cz); rgbU(u3Fog, map.fog); rgbU(u3Top, map.skyTop); rgbU(u3Gnd, map.floorA);
        GLES30.glUniform1f(u3FogK, fogK); GLES30.glUniform1f(u3Amb, amb); GLES30.glUniform1f(u3Texel, 1f / SH); GLES30.glUniform1i(u3Q, qual);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shTex); GLES30.glUniform1i(u3Sh, 1); GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        setMode(viewSpaceLight ? 1 : 0, !viewSpaceLight);
    }
    /** 0 мир, 1 оружие, 2 персонаж */
    void setMode(int mode, boolean shadow) { GLES30.glUniform1i(u3Mode, mode); GLES30.glUniform1f(u3Shadow, shadow && shadowOk ? 1f : 0f); }

    /** загрузка выпеченных моделей в GPU (после Models.loadProps) */
    int noiseTex;
    static short f2h(float f) { int b = Float.floatToIntBits(f), s = (b >>> 16) & 0x8000, e = ((b >>> 23) & 0xff) - 112, m = b & 0x7fffff; if (e <= 0) return (short) s; return (short) (s | (e << 10) | (m >> 13)); }
    /** текстура значений шума 256x256 (RG16F): заменяет дорогие хеши в шейдере одним чтением */
    void makeNoise() {
        float[] r = new float[65536]; java.util.Random rnd = new java.util.Random(7);
        for (int i = 0; i < r.length; i++) r[i] = rnd.nextFloat();
        java.nio.ShortBuffer sb = ByteBuffer.allocateDirect(65536 * 4).order(ByteOrder.nativeOrder()).asShortBuffer();
        for (int y = 0; y < 256; y++) for (int x = 0; x < 256; x++) { sb.put(f2h(r[y * 256 + x])); sb.put(f2h(r[((y + 17) & 255) * 256 + ((x + 37) & 255)])); }
        sb.position(0);
        int[] t = new int[1]; GLES30.glGenTextures(1, t, 0); noiseTex = t[0];
        GLES30.glActiveTexture(GLES30.GL_TEXTURE2); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, noiseTex);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT);
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RG16F, 256, 256, 0, GLES30.GL_RG, GLES30.GL_HALF_FLOAT, sb);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
    }
    void uploadProps() {
        GLES30.glGenBuffers(Models.P_COUNT, propVbo, 0); GLES30.glGenBuffers(Models.P_COUNT, propIbo, 0);
        for (int i = 0; i < Models.P_COUNT; i++) {
            if (Models.PV[i] == null) continue;
            float[] v = Models.PV[i]; short[] ix = Models.PI[i];
            FloatBuffer fb = ByteBuffer.allocateDirect(v.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer(); fb.put(v); fb.position(0);
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, propVbo[i]); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, v.length * 4, fb, GLES30.GL_STATIC_DRAW);
            java.nio.ShortBuffer sb = ByteBuffer.allocateDirect(ix.length * 2).order(ByteOrder.nativeOrder()).asShortBuffer(); sb.put(ix); sb.position(0);
            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, propIbo[i]); GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, ix.length * 2, sb, GLES30.GL_STATIC_DRAW);
        }
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0); GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0); uploaded = true;
    }
    static final float[][] TEAMCOL = {{0.17f, 0.30f, 0.52f}, {0.56f, 0.21f, 0.13f}};
    /** рисует экземпляры выпеченных моделей; shadow — в теневом проходе (программа pS уже активна) */
    void drawProps(Models.InstList il, boolean shadow) {
        if (!uploaded) return;
        int uM = shadow ? uSModel : u3Model, lastP = -1, lastTeam = -2;
        for (int i = 0; i < il.n; i++) {
            Models.Inst in = il.a.get(i); if (Models.PV[in.prop] == null) continue;
            GLES30.glUniformMatrix4fv(uM, 1, false, in.m, 0);
            if (!shadow && in.team >= 0 && in.team != lastTeam) { float[] c = TEAMCOL[in.team & 1]; GLES30.glUniform3f(u3Team, c[0], c[1], c[2]); lastTeam = in.team; }
            if (in.prop != lastP) { GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, propVbo[in.prop]); attribs(); GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, propIbo[in.prop]); lastP = in.prop; }
            GLES30.glDrawElements(GLES30.GL_TRIANGLES, Models.PI[in.prop].length, GLES30.GL_UNSIGNED_SHORT, 0);
        }
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0);
        GLES30.glUniformMatrix4fv(uM, 1, false, IDENT, 0);
    }
    boolean uploaded;

    private void attribs() {
        GLES30.glEnableVertexAttribArray(0); GLES30.glEnableVertexAttribArray(1); GLES30.glEnableVertexAttribArray(2);
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 40, 0);
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 40, 12);
        GLES30.glVertexAttribPointer(2, 4, GLES30.GL_FLOAT, false, 40, 24);
    }
    void drawStatic() {
        if (staticVerts == 0) return;
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboStatic); attribs();
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, staticVerts);
    }
    void drawDyn(Mesh m) {
        if (m.n == 0) return;
        if (dynBuf.capacity() < m.n) dynBuf = ByteBuffer.allocateDirect(m.n * 4 * 2).order(ByteOrder.nativeOrder()).asFloatBuffer();
        dynBuf.clear(); dynBuf.put(m.v, 0, m.n); dynBuf.position(0);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboDyn);
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, m.n * 4, dynBuf, GLES30.GL_STREAM_DRAW);
        attribs();
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, m.n / Mesh.STRIDE);
    }

    // ------------------------------------------------------------------ матрицы
    static float[] perspective(float fovDeg, float aspect, float n, float f) {
        float t = (float) (1.0 / Math.tan(Math.toRadians(fovDeg) / 2));
        float[] m = new float[16];
        m[0] = t / aspect; m[5] = t; m[10] = (f + n) / (n - f); m[11] = -1; m[14] = 2 * f * n / (n - f);
        return m;
    }
    static float[] view(float ex, float ey, float ez, float yaw, float pitch) {
        float sy = (float) Math.sin(yaw), cy = (float) Math.cos(yaw), sp = (float) Math.sin(pitch), cp = (float) Math.cos(pitch);
        float fx = sy * cp, fy = sp, fz = -cy * cp, rx = cy, ry = 0, rz = sy;
        float ux = ry * fz - rz * fy, uy = rz * fx - rx * fz, uz = rx * fy - ry * fx;
        float[] m = new float[16];
        m[0] = rx; m[4] = ry; m[8] = rz; m[12] = -(rx * ex + ry * ey + rz * ez);
        m[1] = ux; m[5] = uy; m[9] = uz; m[13] = -(ux * ex + uy * ey + uz * ez);
        m[2] = -fx; m[6] = -fy; m[10] = -fz; m[14] = (fx * ex + fy * ey + fz * ez);
        m[15] = 1; return m;
    }
    static float[] mul(float[] a, float[] b) {
        float[] r = new float[16];
        for (int c = 0; c < 4; c++) for (int rr = 0; rr < 4; rr++) {
            float s = 0; for (int k = 0; k < 4; k++) s += a[k * 4 + rr] * b[c * 4 + k]; r[c * 4 + rr] = s;
        }
        return r;
    }

    // ------------------------------------------------------------------ 2D
    void begin2D(float w, float h) {
        screenW = w; screenH = h; un = 0;
        GLES30.glUseProgram(p2); GLES30.glDisable(GLES30.GL_DEPTH_TEST); GLES30.glEnable(GLES30.GL_BLEND);
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA);
        GLES30.glUniform2f(u2Res, w, h); GLES30.glUniform1i(u2Tex, 0);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fontTex); curTex = fontTex;
    }
    void flush() {
        if (un == 0) return;
        if (ubBuf.capacity() < un) ubBuf = ByteBuffer.allocateDirect(ub.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        ubBuf.clear(); ubBuf.put(ub, 0, un); ubBuf.position(0);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo2);
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, un * 4, ubBuf, GLES30.GL_STREAM_DRAW);
        GLES30.glEnableVertexAttribArray(0); GLES30.glEnableVertexAttribArray(1); GLES30.glEnableVertexAttribArray(2);
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 32, 0);
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 32, 8);
        GLES30.glVertexAttribPointer(2, 4, GLES30.GL_FLOAT, false, 32, 16);
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, un / 8);
        un = 0;
    }
    void useTex(int tex) { if (tex == curTex) return; flush(); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex); curTex = tex; }
    private void v2(float x, float y, float u, float t, int c) {
        if (un + 8 > ub.length) { float[] n = new float[ub.length * 2]; System.arraycopy(ub, 0, n, 0, un); ub = n; }
        ub[un++] = x; ub[un++] = y; ub[un++] = u; ub[un++] = t;
        ub[un++] = ((c >> 16) & 255) / 255f; ub[un++] = ((c >> 8) & 255) / 255f; ub[un++] = (c & 255) / 255f; ub[un++] = ((c >>> 24) & 255) / 255f;
    }
    private void quad2(float x0, float y0, float x1, float y1, float u0, float t0, float u1, float t1, int c00, int c10, int c11, int c01) {
        v2(x0, y0, u0, t0, c00); v2(x1, y0, u1, t0, c10); v2(x1, y1, u1, t1, c11);
        v2(x0, y0, u0, t0, c00); v2(x1, y1, u1, t1, c11); v2(x0, y1, u0, t1, c01);
    }
    private static final float WU = 992f / 1024f;
    void rect(float x, float y, float w, float h, int c) { useTex(fontTex); quad2(x, y, x + w, y + h, WU, WU, WU, WU, c, c, c, c); }
    void gradV(float x, float y, float w, float h, int top, int bot) { useTex(fontTex); quad2(x, y, x + w, y + h, WU, WU, WU, WU, top, top, bot, bot); }
    void frame(float x, float y, float w, float h, float t, int c) { rect(x, y, w, t, c); rect(x, y + h - t, w, t, c); rect(x, y, t, h, c); rect(x + w - t, y, t, h, c); }
    void tex(int tex, float x, float y, float w, float h, int c) { useTex(tex); quad2(x, y, x + w, y + h, 0, 0, 1, 1, c, c, c, c); }
    /** линия толщиной t */
    void line(float x0, float y0, float x1, float y1, float t, int c) {
        useTex(fontTex);
        float dx = x1 - x0, dy = y1 - y0, l = (float) Math.sqrt(dx * dx + dy * dy); if (l < 1e-3f) return;
        float nx = -dy / l * t / 2, ny = dx / l * t / 2;
        v2(x0 + nx, y0 + ny, WU, WU, c); v2(x1 + nx, y1 + ny, WU, WU, c); v2(x1 - nx, y1 - ny, WU, WU, c);
        v2(x0 + nx, y0 + ny, WU, WU, c); v2(x1 - nx, y1 - ny, WU, WU, c); v2(x0 - nx, y0 - ny, WU, WU, c);
    }
    void disc(float cx, float cy, float r, int c) {
        useTex(fontTex); int seg = 28;
        for (int i = 0; i < seg; i++) {
            float a0 = (float) (i * 2 * Math.PI / seg), a1 = (float) ((i + 1) * 2 * Math.PI / seg);
            v2(cx, cy, WU, WU, c); v2(cx + (float) Math.cos(a0) * r, cy + (float) Math.sin(a0) * r, WU, WU, c); v2(cx + (float) Math.cos(a1) * r, cy + (float) Math.sin(a1) * r, WU, WU, c);
        }
    }
    void ring(float cx, float cy, float r, float t, int c) {
        int seg = 36;
        for (int i = 0; i < seg; i++) {
            float a0 = (float) (i * 2 * Math.PI / seg), a1 = (float) ((i + 1) * 2 * Math.PI / seg);
            line(cx + (float) Math.cos(a0) * r, cy + (float) Math.sin(a0) * r, cx + (float) Math.cos(a1) * r, cy + (float) Math.sin(a1) * r, t, c);
        }
    }

    float textWidth(String s, float size) {
        float k = size / 64f, w = 0;
        for (int i = 0; i < s.length(); i++) { char ch = s.charAt(i); int id = ch < 1280 ? cmap[ch] : -1; if (id < 0) id = cmap['?']; w += adv[id] * k; }
        return w;
    }
    /** align: 0 слева, 1 по центру, 2 справа; y — верх строки */
    void text(String s, float x, float y, float size, int color, int align) {
        text(s, x, y, size, color, align, true);
    }
    void text(String s, float x, float y, float size, int color, int align, boolean shadow) {
        float w = textWidth(s, size);
        if (align == 1) x -= w / 2; else if (align == 2) x -= w;
        if (shadow) drawStr(s, x + size * 0.04f, y + size * 0.05f, size, (color & 0xff000000) == 0 ? 0xcc000000 : ((color >>> 24) * 4 / 5) << 24);
        drawStr(s, x, y, size, color);
    }
    private void drawStr(String s, float x, float y, float size, int color) {
        useTex(fontTex); float k = size / 64f;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i); int id = ch < 1280 ? cmap[ch] : -1; if (id < 0) id = cmap['?'];
            int col = id % 16, row = id / 16;
            float u0 = (col * 64) / 1024f, t0 = (row * 64) / 1024f, u1 = (col * 64 + 64) / 1024f, t1 = (row * 64 + 64) / 1024f;
            quad2(x - 4 * k, y, x + 60 * k, y + size, u0, t0, u1, t1, color, color, color, color);
            x += adv[id] * k;
        }
    }
}
