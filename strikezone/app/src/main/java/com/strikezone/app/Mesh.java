package com.strikezone.app;

/** Накопитель треугольников: x y z nx ny nz r g b a, со стеком преобразований. */
final class Mesh {
    static final int STRIDE = 10;
    float[] v = new float[1 << 16];
    int n = 0;                                    // число float
    private float[] m = new float[12];            // 3x4: строки
    private final float[][] stack = new float[32][12];
    private int sp = 0;

    Mesh() { ident(); }

    /** текущая матрица как 4x4 (column-major) */
    float[] mat16() {
        return new float[]{m[0], m[4], m[8], 0, m[1], m[5], m[9], 0, m[2], m[6], m[10], 0, m[3], m[7], m[11], 1};
    }
    void mat16Into(float[] t) { t[0] = m[0]; t[1] = m[4]; t[2] = m[8]; t[3] = 0; t[4] = m[1]; t[5] = m[5]; t[6] = m[9]; t[7] = 0; t[8] = m[2]; t[9] = m[6]; t[10] = m[10]; t[11] = 0; t[12] = m[3]; t[13] = m[7]; t[14] = m[11]; t[15] = 1; }
    /** добавить индексированную модель с текущим преобразованием (для стенда проверки) */
    void addIndexed(float[] src, short[] idx) {
        for (short ix : idx) { int o = (ix & 0xffff) * STRIDE; vert(src[o], src[o + 1], src[o + 2], src[o + 3], src[o + 4], src[o + 5], src[o + 6], src[o + 7], src[o + 8], src[o + 9]); }
    }

    /** заменить вращательную часть матрицы (3x3) на вращение из column-major 4x4; перенос не трогаем */
    void setRot(float[] t) { m[0] = t[0]; m[4] = t[1]; m[8] = t[2]; m[1] = t[4]; m[5] = t[5]; m[9] = t[6]; m[2] = t[8]; m[6] = t[9]; m[10] = t[10]; }

    void reset() { n = 0; sp = 0; ident(); }
    int vertexCount() { return n / STRIDE; }
    void ident() { for (int i = 0; i < 12; i++) m[i] = 0; m[0] = m[5] = m[10] = 1; }
    void push() { System.arraycopy(m, 0, stack[sp++], 0, 12); }
    void pop() { System.arraycopy(stack[--sp], 0, m, 0, 12); }

    /** m = m * T(x,y,z) */
    void translate(float x, float y, float z) {
        m[3] += m[0] * x + m[1] * y + m[2] * z;
        m[7] += m[4] * x + m[5] * y + m[6] * z;
        m[11] += m[8] * x + m[9] * y + m[10] * z;
    }
    void rotY(float deg) {
        float c = (float) Math.cos(Math.toRadians(deg)), s = (float) Math.sin(Math.toRadians(deg));
        for (int r = 0; r < 3; r++) {
            float a = m[r * 4], b = m[r * 4 + 2];
            m[r * 4] = a * c + b * s; m[r * 4 + 2] = -a * s + b * c;
        }
    }
    void rotX(float deg) {
        float c = (float) Math.cos(Math.toRadians(deg)), s = (float) Math.sin(Math.toRadians(deg));
        for (int r = 0; r < 3; r++) {
            float a = m[r * 4 + 1], b = m[r * 4 + 2];
            m[r * 4 + 1] = a * c + b * s; m[r * 4 + 2] = -a * s + b * c;
        }
    }
    void rotZ(float deg) {
        float c = (float) Math.cos(Math.toRadians(deg)), s = (float) Math.sin(Math.toRadians(deg));
        for (int r = 0; r < 3; r++) {
            float a = m[r * 4], b = m[r * 4 + 1];
            m[r * 4] = a * c + b * s; m[r * 4 + 1] = -a * s + b * c;
        }
    }

    private void vert(float x, float y, float z, float nx, float ny, float nz, float r, float g, float b, float a) {
        if (n + STRIDE > v.length) v = java.util.Arrays.copyOf(v, v.length * 2);
        v[n] = m[0] * x + m[1] * y + m[2] * z + m[3];
        v[n + 1] = m[4] * x + m[5] * y + m[6] * z + m[7];
        v[n + 2] = m[8] * x + m[9] * y + m[10] * z + m[11];
        v[n + 3] = m[0] * nx + m[1] * ny + m[2] * nz;
        v[n + 4] = m[4] * nx + m[5] * ny + m[6] * nz;
        v[n + 5] = m[8] * nx + m[9] * ny + m[10] * nz;
        v[n + 6] = r; v[n + 7] = g; v[n + 8] = b; v[n + 9] = a;
        n += STRIDE;
    }

    /** четырёхугольник по 4 точкам (против часовой стрелки при взгляде на лицевую сторону) */
    void quad(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz,
              float nx, float ny, float nz, float r, float g, float b, float a) {
        vert(ax, ay, az, nx, ny, nz, r, g, b, a); vert(bx, by, bz, nx, ny, nz, r, g, b, a); vert(cx, cy, cz, nx, ny, nz, r, g, b, a);
        vert(ax, ay, az, nx, ny, nz, r, g, b, a); vert(cx, cy, cz, nx, ny, nz, r, g, b, a); vert(dx, dy, dz, nx, ny, nz, r, g, b, a);
    }

    static final int F_PX = 1, F_NX = 2, F_PY = 4, F_NY = 8, F_PZ = 16, F_NZ = 32, F_ALL = 63;

    /** параллелепипед по углам, grade — множитель яркости по граням (для объёма) */
    void boxMM(float x0, float y0, float z0, float x1, float y1, float z1, float r, float g, float b, float a, int faces) {
        if ((faces & F_PX) != 0) quad(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1, 0, 0, r, g, b, a);
        if ((faces & F_NX) != 0) quad(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0, r, g, b, a);
        if ((faces & F_PY) != 0) quad(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0, 1, 0, r, g, b, a);
        if ((faces & F_NY) != 0) quad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0, r, g, b, a);
        if ((faces & F_PZ) != 0) quad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1, r, g, b, a);
        if ((faces & F_NZ) != 0) quad(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0, 0, -1, r, g, b, a);
    }
    void box(float cx, float cy, float cz, float sx, float sy, float sz, float r, float g, float b) {
        boxMM(cx - sx / 2, cy - sy / 2, cz - sz / 2, cx + sx / 2, cy + sy / 2, cz + sz / 2, r, g, b, 1f, F_ALL);
    }
    void box(float cx, float cy, float cz, float sx, float sy, float sz, int rgb) {
        box(cx, cy, cz, sx, sy, sz, ((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f);
    }
    /** ящик с центром в основании по Y (удобно для ног/тел) */
    void boxB(float cx, float y0, float cz, float sx, float sy, float sz, int rgb) {
        box(cx, y0 + sy / 2, cz, sx, sy, sz, rgb);
    }
    /** цилиндр вдоль оси Z (для стволов) */
    void cylZ(float cx, float cy, float z0, float z1, float rad, int rgb, int seg) {
        float r = ((rgb >> 16) & 255) / 255f, g = ((rgb >> 8) & 255) / 255f, b = (rgb & 255) / 255f;
        for (int i = 0; i < seg; i++) {
            double a0 = Math.PI * 2 * i / seg, a1 = Math.PI * 2 * (i + 1) / seg;
            float x0 = (float) Math.cos(a0), y0 = (float) Math.sin(a0), x1 = (float) Math.cos(a1), y1 = (float) Math.sin(a1);
            float nx = (x0 + x1) / 2, ny = (y0 + y1) / 2;
            quad(cx + x0 * rad, cy + y0 * rad, z1, cx + x0 * rad, cy + y0 * rad, z0, cx + x1 * rad, cy + y1 * rad, z0, cx + x1 * rad, cy + y1 * rad, z1, nx, ny, 0, r, g, b, 1f);
            // торцы
            vert(cx, cy, z0, 0, 0, -1, r, g, b, 1f); vert(cx + x1 * rad, cy + y1 * rad, z0, 0, 0, -1, r, g, b, 1f); vert(cx + x0 * rad, cy + y0 * rad, z0, 0, 0, -1, r, g, b, 1f);
            vert(cx, cy, z1, 0, 0, 1, r, g, b, 1f); vert(cx + x0 * rad, cy + y0 * rad, z1, 0, 0, 1, r, g, b, 1f); vert(cx + x1 * rad, cy + y1 * rad, z1, 0, 0, 1, r, g, b, 1f);
        }
    }
}
