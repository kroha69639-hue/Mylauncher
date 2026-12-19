import java.io.*;
import java.nio.*;
import java.util.*;

/** Выпекает гладкие модели (кисти рук и бойцы) из полей расстояний в assets/models.bin. Запуск: java Bake.java <out>. */
public class Bake {
    // ---------- векторы ----------
    static final class V { double x, y, z; V(double x, double y, double z) { this.x = x; this.y = y; this.z = z; }
        V add(V o) { return new V(x + o.x, y + o.y, z + o.z); } V sub(V o) { return new V(x - o.x, y - o.y, z - o.z); } V mul(double k) { return new V(x * k, y * k, z * k); }
        double dot(V o) { return x * o.x + y * o.y + z * o.z; } double len() { return Math.sqrt(dot(this)); } V norm() { double l = len(); return l < 1e-12 ? this : mul(1 / l); }
        V lerp(V o, double t) { return new V(x + (o.x - x) * t, y + (o.y - y) * t, z + (o.z - z) * t); } }
    static V P(double x, double y, double z) { return new V(x, y, z); }

    static double sdRC(V p, V a, V b, double r1, double r2) {
        V ba = b.sub(a); double l2 = ba.dot(ba), rr = r1 - r2, a2 = l2 - rr * rr, il2 = 1.0 / l2;
        V pa = p.sub(a); double y = pa.dot(ba), z = y - l2;
        V t = pa.mul(l2).sub(ba.mul(y)); double x2 = t.dot(t), y2 = y * y * l2, z2 = z * z * l2;
        double k = Math.signum(rr == 0 ? 1 : rr) * rr * rr * x2;
        if (Math.signum(z == 0 ? 1 : z) * a2 * z2 > k) return Math.sqrt(x2 + z2) * il2 - r2;
        if (Math.signum(y == 0 ? 1 : y) * a2 * y2 < k) return Math.sqrt(x2 + y2) * il2 - r1;
        return (Math.sqrt(x2 * a2 * il2) + y * rr) * il2 - r1;
    }
    static double smin(double a, double b, double k) { double h = Math.max(k - Math.abs(a - b), 0) / k; return Math.min(a, b) - h * h * k * 0.25; }
    static double sdRBox(V p, V c, V he, double r) {
        double qx = Math.abs(p.x - c.x) - he.x, qy = Math.abs(p.y - c.y) - he.y, qz = Math.abs(p.z - c.z) - he.z;
        return Math.sqrt(Math.pow(Math.max(qx, 0), 2) + Math.pow(Math.max(qy, 0), 2) + Math.pow(Math.max(qz, 0), 2)) + Math.min(Math.max(qx, Math.max(qy, qz)), 0) - r;
    }
    static double sdEll(V p, V c, double rx, double ry, double rz) {
        double x = (p.x - c.x), y = (p.y - c.y), z = (p.z - c.z);
        double k0 = Math.sqrt(x * x / (rx * rx) + y * y / (ry * ry) + z * z / (rz * rz));
        double k1 = Math.sqrt(x * x / Math.pow(rx, 4) + y * y / Math.pow(ry, 4) + z * z / Math.pow(rz, 4));
        return k1 < 1e-9 ? -Math.min(rx, Math.min(ry, rz)) : k0 * (k0 - 1.0) / k1;
    }
    static double hh(int x, int y, int z) { int h = x * 73856093 ^ y * 19349663 ^ z * 83492791; h = (h ^ (h >>> 13)) * 1274126177; return ((h ^ (h >>> 16)) & 0xffff) / 65535.0; }
    static double vnz(V p) {
        int ix = (int) Math.floor(p.x), iy = (int) Math.floor(p.y), iz = (int) Math.floor(p.z); double fx = p.x - ix, fy = p.y - iy, fz = p.z - iz;
        fx = fx * fx * (3 - 2 * fx); fy = fy * fy * (3 - 2 * fy); fz = fz * fz * (3 - 2 * fz);
        double a = L(L(hh(ix, iy, iz), hh(ix + 1, iy, iz), fx), L(hh(ix, iy + 1, iz), hh(ix + 1, iy + 1, iz), fx), fy), b = L(L(hh(ix, iy, iz + 1), hh(ix + 1, iy, iz + 1), fx), L(hh(ix, iy + 1, iz + 1), hh(ix + 1, iy + 1, iz + 1), fx), fy);
        return L(a, b, fz);
    }
    static double L(double a, double b, double t) { return a + (b - a) * t; }

    interface Field { double d(V p); }
    interface Colorer { double[] c(V p, V n); }
    static final class Raw { float[] v; int[] idx; int nv; }

    // ---------- surface nets ----------
    static Raw mesh(Field f, V lo, V hi, double h, Colorer col, int maxVerts) {
        for (int attempt = 0; attempt < 5; attempt++) {
            Raw r = meshTry(f, lo, hi, h, col);
            if (r.nv < maxVerts) return r;
            h *= 1.2;
        }
        throw new RuntimeException("too many verts");
    }
    static Raw meshTry(Field f, V lo, V hi, double h, Colorer col) {
        int nx = (int) ((hi.x - lo.x) / h) + 2, ny = (int) ((hi.y - lo.y) / h) + 2, nz = (int) ((hi.z - lo.z) / h) + 2;
        float[] val = new float[nx * ny * nz];
        int cnx = (nx - 1) / 4 + 2, cny = (ny - 1) / 4 + 2, cnz = (nz - 1) / 4 + 2;
        float[] cv = new float[cnx * cny * cnz];
        for (int k = 0; k < cnz; k++) for (int j = 0; j < cny; j++) for (int i = 0; i < cnx; i++) cv[(k * cny + j) * cnx + i] = (float) f.d(P(lo.x + i * 4 * h, lo.y + j * 4 * h, lo.z + k * 4 * h));
        for (int k = 0; k < nz; k++) for (int j = 0; j < ny; j++) for (int i = 0; i < nx; i++) val[(k * ny + j) * nx + i] = cv[((k / 4) * cny + (j / 4)) * cnx + (i / 4)];
        boolean[] done = new boolean[nx * ny * nz];
        for (int ck = 0; ck < cnz - 1; ck++) for (int cj = 0; cj < cny - 1; cj++) for (int ci = 0; ci < cnx - 1; ci++) {
            double mn = 1e9;
            for (int q = 0; q < 8; q++) mn = Math.min(mn, Math.abs(cv[((ck + (q >> 2)) * cny + (cj + ((q >> 1) & 1))) * cnx + (ci + (q & 1))]));
            if (mn > 7.6 * h) continue;
            for (int k = ck * 4; k <= ck * 4 + 4 && k < nz; k++) for (int j = cj * 4; j <= cj * 4 + 4 && j < ny; j++) for (int i = ci * 4; i <= ci * 4 + 4 && i < nx; i++) {
                int id = (k * ny + j) * nx + i; if (done[id]) continue; done[id] = true;
                val[id] = (float) f.d(P(lo.x + i * h, lo.y + j * h, lo.z + k * h));
            }
        }
        int[] cid = new int[(nx - 1) * (ny - 1) * (nz - 1)]; Arrays.fill(cid, -1);
        ArrayList<double[]> pos = new ArrayList<>();
        int[][] ce = {{0,1},{2,3},{4,5},{6,7},{0,2},{1,3},{4,6},{5,7},{0,4},{1,5},{2,6},{3,7}};
        for (int k = 0; k < nz - 1; k++) for (int j = 0; j < ny - 1; j++) for (int i = 0; i < nx - 1; i++) {
            float[] c = new float[8]; int mask = 0;
            for (int q = 0; q < 8; q++) { c[q] = val[((k + ((q >> 2) & 1)) * ny + (j + ((q >> 1) & 1))) * nx + (i + (q & 1))]; if (c[q] < 0) mask |= 1 << q; }
            if (mask == 0 || mask == 255) continue;
            double ax = 0, ay = 0, az = 0; int cnt = 0;
            for (int e = 0; e < 12; e++) {
                int a = ce[e][0], b = ce[e][1]; if ((c[a] < 0) == (c[b] < 0)) continue;
                double t = c[a] / (double) (c[a] - c[b]);
                ax += L(a & 1, b & 1, t); ay += L((a >> 1) & 1, (b >> 1) & 1, t); az += L((a >> 2) & 1, (b >> 2) & 1, t); cnt++;
            }
            cid[(k * (ny - 1) + j) * (nx - 1) + i] = pos.size();
            pos.add(new double[]{lo.x + (i + ax / cnt) * h, lo.y + (j + ay / cnt) * h, lo.z + (k + az / cnt) * h});
        }
        ArrayList<Integer> idx = new ArrayList<>();
        for (int k = 0; k < nz; k++) for (int j = 0; j < ny; j++) for (int i = 0; i < nx; i++) {
            float v0 = val[(k * ny + j) * nx + i];
            for (int ax = 0; ax < 3; ax++) {
                int i2 = i + (ax == 0 ? 1 : 0), j2 = j + (ax == 1 ? 1 : 0), k2 = k + (ax == 2 ? 1 : 0);
                if (i2 >= nx || j2 >= ny || k2 >= nz) continue;
                float v1 = val[(k2 * ny + j2) * nx + i2]; if ((v0 < 0) == (v1 < 0)) continue;
                int u = (ax + 1) % 3, w = (ax + 2) % 3; int[] q = new int[4]; boolean ok = true; int[] base = {i, j, k};
                for (int m = 0; m < 4; m++) {
                    int[] cc = {base[0], base[1], base[2]}; cc[u] -= (m & 1); cc[w] -= (m >> 1);
                    if (cc[0] < 0 || cc[1] < 0 || cc[2] < 0 || cc[0] >= nx - 1 || cc[1] >= ny - 1 || cc[2] >= nz - 1) { ok = false; break; }
                    q[m] = cid[(cc[2] * (ny - 1) + cc[1]) * (nx - 1) + cc[0]]; if (q[m] < 0) { ok = false; break; }
                }
                if (!ok) continue;
                boolean flip = v0 < 0; // ориентация наружу
                if (!flip) { idx.add(q[0]); idx.add(q[1]); idx.add(q[3]); idx.add(q[0]); idx.add(q[3]); idx.add(q[2]); }
                else { idx.add(q[0]); idx.add(q[3]); idx.add(q[1]); idx.add(q[0]); idx.add(q[2]); idx.add(q[3]); }
            }
        }
        Raw r = new Raw(); r.nv = pos.size(); r.v = new float[r.nv * 10]; r.idx = new int[idx.size()];
        for (int i = 0; i < idx.size(); i++) r.idx[i] = idx.get(i);
        double e = h * 0.4;
        for (int i = 0; i < r.nv; i++) {
            double[] pp = pos.get(i); V p = P(pp[0], pp[1], pp[2]);
            V g = P(f.d(P(p.x + e, p.y, p.z)) - f.d(P(p.x - e, p.y, p.z)), f.d(P(p.x, p.y + e, p.z)) - f.d(P(p.x, p.y - e, p.z)), f.d(P(p.x, p.y, p.z + e)) - f.d(P(p.x, p.y, p.z - e))).norm();
            double[] c = col.c(p, g);
            r.v[i * 10] = (float) p.x; r.v[i * 10 + 1] = (float) p.y; r.v[i * 10 + 2] = (float) p.z; r.v[i * 10 + 3] = (float) g.x; r.v[i * 10 + 4] = (float) g.y; r.v[i * 10 + 5] = (float) g.z;
            r.v[i * 10 + 6] = (float) c[0]; r.v[i * 10 + 7] = (float) c[1]; r.v[i * 10 + 8] = (float) c[2]; r.v[i * 10 + 9] = (float) c[3];
        }
        // сглаживание нормалей: лёгкая релаксация положений убирает «лесенку»
        return r;
    }

    // ---------- кисть ----------
    static final double[] FRK = {1.0, 0.95, 0.88, 0.80, 0.74};
    static final class Hand { V[][] f = new V[4][5]; double[] fr = new double[4]; V[] th = new V[4]; double[] thr = new double[4]; V pc, he, hl, wr, wr2, dors; int mode; double R; }
    static Hand pose(int mode, double R) {
        Hand H = new Hand(); H.mode = mode; H.R = R;
        double[] lenK = {1.0, 1.08, 0.98, 0.80}, r0 = {0.0092, 0.0097, 0.0090, 0.0074};
        for (int i = 0; i < 4; i++) H.fr[i] = r0[i];
        double sc = R / 0.030;
        if (mode == 0) {
            H.pc = P(R + 0.006, 0, 0.022); H.he = P(0.0045, 0.036, 0.022); H.hl = P(R + 0.010, -0.004, 0.036); H.dors = P(0.8, 0.1, 0.6).norm();
            for (int i = 0; i < 4; i++) {
                double y = 0.039 - i * 0.0255, a0 = 6, a1 = 6 + 205 * lenK[i];
                for (int k = 0; k < 5; k++) { double a = Math.toRadians(a0 + (a1 - a0) * k / 4.0), RR = R * (1 - 0.02 * k) + 0.0; H.f[i][k] = P(RR * Math.cos(a), y + (k == 4 ? -0.002 : 0), -RR * Math.sin(a) + (k == 4 ? 0.004 : 0)); }
            }
            H.th[0] = P(R + 0.012, 0.034, 0.020); H.th[1] = P(0.008, 0.064, 0.026); H.th[2] = P(-0.020, 0.066, 0.026); H.th[3] = P(-R - 0.010, 0.056, 0.006);
        } else {
            H.pc = P(-0.012, -(R + 0.010), 0.0); H.he = P(0.022, 0.0045, 0.036); H.hl = P(-0.012 + 0.020, -(R + 0.014), 0.020); H.dors = P(0, -1, 0);
            for (int i = 0; i < 4; i++) {
                double z = 0.039 - i * 0.0255, a0 = -125, a1 = -125 + 215 * lenK[i];
                for (int k = 0; k < 5; k++) { double a = Math.toRadians(a0 + (a1 - a0) * k / 4.0), RR = R * (1 - 0.02 * k); H.f[i][k] = P(RR * Math.cos(a), RR * Math.sin(a), z); }
            }
            H.th[0] = P(-0.042, -0.042, 0.030); H.th[1] = P(-0.030, 0.008, -0.030); H.th[2] = P(-0.026, 0.026, -0.056); H.th[3] = P(-0.008, 0.040, -0.066);
        }
        double[] tr = {0.0128, 0.0118, 0.0108, 0.0098}; System.arraycopy(tr, 0, H.thr, 0, 4);
        H.wr = H.hl.add(P(0.028, -0.034, 0.050));
        V el = H.wr.add(P(0.26, -0.40, 0.42));
        H.wr2 = H.wr.lerp(el, 0.14);
        return H;
    }
    static double handSDF(Hand H, V p) {
        double palm = sdRBox(p, H.pc, H.he, 0.0085);
        double fore = Math.min(sdRC(p, H.hl, H.wr, 0.020, 0.0225), sdRC(p, H.wr, H.wr2, 0.0225, 0.027));
        double d = smin(palm, fore, 0.012);
        for (int i = 0; i < 4; i++) { V kn = H.f[i][0].add(H.dors.mul(0.002)); d = smin(d, p.sub(kn).len() - 0.0076, 0.006); }
        for (int i = 0; i < 4; i++) { V a = H.f[i][0].add(H.dors.mul(0.0045)); V bq = H.hl.lerp(H.wr, 0.35).add(H.dors.mul(0.013)); d = smin(d, sdRC(p, a, bq, 0.0034, 0.0046), 0.0045); }
        d = smin(d, p.sub(H.hl.lerp(H.wr, 0.55).add(H.dors.mul(0.010))).len() - 0.0125, 0.008);
        double res = d;
        { V c = H.th[0].add(H.th[3]).mul(0.5);
          if (p.sub(c).len() < 0.12) {
            double td = sdRC(p, H.th[0], H.th[1], H.thr[0] + 0.004, H.thr[1]); td = Math.min(td, sdRC(p, H.th[1], H.th[2], H.thr[1], H.thr[2])); td = Math.min(td, sdRC(p, H.th[2], H.th[3], H.thr[2], H.thr[3]));
            res = Math.min(res, smin(d, td, 0.010)); } }
        for (int i = 0; i < 4; i++) {
            V c = H.f[i][0].add(H.f[i][4]).mul(0.5); if (p.sub(c).len() > 0.09) continue;
            double fd = 1e9; for (int k = 0; k < 4; k++) fd = Math.min(fd, sdRC(p, H.f[i][k], H.f[i][k + 1], H.fr[i] * FRK[k], H.fr[i] * FRK[k + 1]));
            fd = smin(fd, p.sub(H.f[i][1].add(H.dors.mul(0.0015))).len() - H.fr[i] * FRK[1] * 1.12, 0.003);
            fd = smin(fd, p.sub(H.f[i][2]).len() - H.fr[i] * FRK[2] * 1.07, 0.003);
            res = Math.min(res, smin(d, fd, 0.007));
        }
        res = smin(res, plateD(H, p), 0.0035);
        res -= 0.0017;                                                                            // толщина перчатки
        res += 0.0016 * (vnz(p.mul(95)) - 0.5) + 0.0007 * (vnz(p.mul(240)) - 0.5);               // грубая фактура ткани
        return res;
    }
    /** жёсткие накладки на костяшки и пальцы (сверху) */
    static double plateD(Hand H, V p) {
        double d = 1e9;
        for (int i = 0; i < 4; i++) {
            V a = H.f[i][0].add(H.dors.mul(0.0075)), b = H.f[i][1].add(H.dors.mul(0.0068)), c = H.f[i][2].add(H.dors.mul(0.006));
            d = Math.min(d, sdRC(p, a, b, 0.0082, 0.0074)); d = Math.min(d, sdRC(p, b, c, 0.0072, 0.0066));
        }
        return d;
    }
    static Raw bakeHand(int mode, double R, boolean mirror) {
        Hand H = pose(mode, R);
        V lo = H.pc, hi = H.pc; V[] ex = new V[40]; int n = 0;
        for (int i = 0; i < 4; i++) for (int k = 0; k < 5; k++) ex[n++] = H.f[i][k];
        for (int k = 0; k < 4; k++) ex[n++] = H.th[k]; ex[n++] = H.hl; ex[n++] = H.wr2; ex[n++] = H.pc.add(P(.05, .05, .05)); ex[n++] = H.pc.sub(P(.05, .05, .05));
        for (int i = 0; i < n; i++) { V v = ex[i]; lo = P(Math.min(lo.x, v.x), Math.min(lo.y, v.y), Math.min(lo.z, v.z)); hi = P(Math.max(hi.x, v.x), Math.max(hi.y, v.y), Math.max(hi.z, v.z)); }
        lo = lo.sub(P(.03, .03, .03)); hi = hi.add(P(.03, .03, .03));
        Field f = p -> handSDF(H, p);
        Colorer col = (p, nn) -> {
            double cr = 0;
            for (int i = 0; i < 4; i++) for (int k = 1; k < 4; k++) { double rj = H.fr[i] * FRK[k]; double dd = p.sub(H.f[i][k]).len() - rj - 0.0017; cr = Math.max(cr, Math.exp(-Math.pow(dd / 0.0011, 2))); }
            for (int k = 1; k < 3; k++) { double dd = p.sub(H.th[k]).len() - H.thr[k] - 0.0017; cr = Math.max(cr, Math.exp(-Math.pow(dd / 0.0011, 2))); }
            double d1 = handSDF(H, p.add(nn.mul(0.004))), d2 = handSDF(H, p.add(nn.mul(0.012)));
            double ao = 0.5 * (Math.min(1, Math.max(0, d1 / 0.004)) + Math.min(1, Math.max(0, d2 / 0.012)));
            double k = (0.55 + 0.45 * ao) * (0.94 + 0.12 * vnz(p.mul(310)));
            boolean dorsal = nn.dot(H.dors) > -0.05 && p.sub(H.pc).dot(H.dors) > -0.004;
            double[] c = dorsal ? new double[]{0.16, 0.165, 0.15} : new double[]{0.22, 0.2, 0.18};   // тыл — ткань, ладонь — кожзам
            double alpha = 0.73;
            double plate = plateD(H, p) + 0.0017 * 0;
            if (plate < 0.0025 && nn.dot(H.dors) > 0.25) { c = new double[]{0.055, 0.057, 0.06}; alpha = 0.72; }       // жёсткие накладки
            // подушечки пальцев на ладони светлее
            for (int i = 0; i < 4; i++) if (!dorsal && p.sub(H.f[i][4]).len() < 0.012) { c = new double[]{0.24, 0.225, 0.2}; }
            // манжета с липучкой
            V ax = H.wr.sub(H.hl); double t = p.sub(H.hl).dot(ax) / ax.dot(ax);
            if (t > 0.45) { double band = Math.exp(-Math.pow((t - 0.95) / 0.28, 2)); c = new double[]{0.075 + 0.02 * band, 0.08 + 0.02 * band, 0.085 + 0.02 * band}; alpha = 0.73; }
            if (t > 1.15) { c = new double[]{0.09, 0.12, 0.19}; }
            double dk = 1 - cr * 0.55;
            return new double[]{c[0] * k * dk, c[1] * k * dk, c[2] * k * dk, alpha};
        };
        Raw r = mesh(f, lo, hi, 0.0028, col, 30000);
        if (mirror) { for (int i = 0; i < r.nv; i++) { r.v[i * 10] = -r.v[i * 10]; r.v[i * 10 + 3] = -r.v[i * 10 + 3]; } for (int i = 0; i < r.idx.length; i += 3) { int t = r.idx[i + 1]; r.idx[i + 1] = r.idx[i + 2]; r.idx[i + 2] = t; } }
        return r;
    }

    // ---------- тело ----------
    static double[][] PALETTE;   // по частям
    static final int SKIN = 0, SHIRT = 1, PANTS = 2, VEST = 3, HELM = 4, BOOT = 5, GLOVE = 6, STRAP = 7;
    static double[][] pal(int team) {
        double[][] c = new double[8][];
        c[SKIN] = new double[]{0.78, 0.60, 0.48}; c[PANTS] = new double[]{0.17, 0.19, 0.22}; c[VEST] = new double[]{0.17, 0.19, 0.17}; c[BOOT] = new double[]{0.07, 0.07, 0.08}; c[GLOVE] = new double[]{0.11, 0.11, 0.12}; c[STRAP] = new double[]{0.09, 0.09, 0.10};
        c[SHIRT] = new double[]{0.62, 0.62, 0.62}; c[HELM] = new double[]{0.42, 0.42, 0.42};      // серые: окрашиваются цветом команды в шейдере
        return c;
    }
    static double smax(double a, double b, double k) { return -smin(-a, -b, k); }
    /** возвращает расстояние; part[0] — ближайшая часть */
    static int CLS = 0;
    static double upperSDF(V p, int[] part) {
        double[] ds = new double[8]; Arrays.fill(ds, 1e9);
        V ps = P(p.x, p.y, p.z * 1.22);                                                         // туловище: глубже, чем раньше
        double pelvis = sdRC(ps, P(0, 0.90, 0), P(0, 1.02, 0), 0.165, 0.150);
        double waist = sdRC(ps, P(0, 1.02, 0), P(0, 1.18, 0), 0.150, 0.158);
        double chest = sdRC(ps, P(0, 1.18, 0), P(0, 1.40, 0), 0.158, 0.198);
        double shirt = smin(smin(pelvis, waist, 0.05), chest, 0.06);
        for (int s = -1; s <= 1; s += 2) shirt = smin(shirt, p.sub(P(s * 0.215, 1.405, 0.0)).len() - 0.066, 0.05);   // плечи
        shirt = smin(shirt, sdRC(p, P(-0.2, 1.43, 0), P(0.2, 1.43, 0), 0.058, 0.058), 0.07);                      // трапеции
        double neck = sdRC(p, P(0, 1.45, 0.005), P(0, 1.58, 0.0), 0.056, 0.049);
        double head = sdEll(p, P(0, 1.67, 0.0), 0.088, 0.115, 0.1);
        head = smin(head, sdEll(p, P(0, 1.60, -0.04), 0.062, 0.06, 0.062), 0.04);
        for (int s = -1; s <= 1; s += 2) head = smin(head, sdEll(p, P(s * 0.088, 1.655, 0.01), 0.012, 0.025, 0.018), 0.012);   // уши
        head = smin(head, p.sub(P(0, 1.655, -0.103)).len() - 0.015, 0.02);
        double skin = smin(neck, head, 0.03);
        double helm = Math.max(sdEll(p, P(0, 1.69, 0.008), 0.118, 0.105, 0.128), 1.645 - p.y);
        helm = Math.min(helm, Math.max(sdEll(p, P(0, 1.665, -0.02), 0.125, 0.04, 0.15), -(p.y - 1.655) - 0.0) );
        helm = Math.max(helm, -(sdEll(p, P(0, 1.645, -0.07), 0.078, 0.05, 0.08)));
        double vest = smax(sdRC(ps, P(0, 1.08, 0), P(0, 1.38, 0), 0.172, 0.21), Math.abs(p.y - 1.24) - 0.19, 0.03);
        double pouch = 1e9; for (int s = -1; s <= 1; s += 2) pouch = Math.min(pouch, sdRBox(p, P(s * 0.075, 1.1, -0.165), P(0.045, 0.05, 0.022), 0.012));
        pouch = Math.min(pouch, sdRBox(p, P(0, 1.3, -0.17), P(0.08, 0.05, 0.02), 0.01));
        vest = Math.min(vest, pouch);
        // руки: поза «держит оружие»
        double arms = 1e9, gloves = 1e9;
        double[] spans = {0.04, 0.27, 0.45, 0.52, 0};
        V lh = CLS == 0 ? P(0.07, 1.12, -0.12) : CLS == 4 ? P(-0.27, 0.93, -0.04) : P(0.1, 1.16, -0.05 - spans[CLS]);
        V le = CLS == 4 ? P(-0.29, 1.16, 0.03) : P(-0.19, 1.07, lh.z * 0.5 + 0.02);
        V[][] ra = {{P(0.215, 1.405, 0), P(0.225, 1.09, 0.11), P(0.1, 1.13, -0.05)}, {P(-0.215, 1.405, 0), le, lh}};
        for (V[] a : ra) {
            arms = Math.min(arms, sdRC(p, a[0], a[1], 0.054, 0.042)); arms = Math.min(arms, sdRC(p, a[1], a[2], 0.040, 0.031));
            gloves = Math.min(gloves, sdEll(p, a[2], 0.034, 0.038, 0.048));
        }
        gloves = Math.min(gloves, Math.max(sdRBox(p, P(0, 1.66, -0.092), P(0.088, 0.021, 0.026), 0.012), -(p.y - 1.64) * 0 - 0.0));   // очки
        arms = smin(arms, shirt, 0.04);
        ds[SKIN] = skin; ds[SHIRT] = Math.min(shirt, arms); ds[HELM] = helm; ds[VEST] = vest; ds[GLOVE] = gloves;
        double d = Math.min(Math.min(skin, helm), Math.min(Math.min(Math.min(shirt, arms), vest), gloves));
        d = Math.min(smin(Math.min(shirt, arms), skin, 0.03), Math.min(Math.min(helm, vest), gloves));
        int bi = 0; double bd = 1e9; for (int i = 0; i < 8; i++) if (ds[i] < bd) { bd = ds[i]; bi = i; }
        part[0] = bi; return d;
    }
    static double legsSDF(V p, int frame, int[] part) {
        double t = frame < 8 ? 2 * Math.PI * frame / 8.0 : 0; boolean walk = frame < 8; double d = 1e9; int pi = PANTS;
        for (int s = -1; s <= 1; s += 2) {
            double off = s > 0 ? 0 : Math.PI;
            double phi = walk ? 0.5 * Math.sin(t + off) : 0.0, bend = walk ? 0.9 * Math.max(0, Math.cos(t + off)) : 0.0;
            V hip = P(s * 0.098, 0.93, 0), knee = hip.add(P(0, -0.44 * Math.cos(phi), -0.44 * Math.sin(phi)));
            double psi = phi - bend; V ank = knee.add(P(0, -0.40 * Math.cos(psi), -0.40 * Math.sin(psi)));
            double th = sdRC(p, hip, knee, 0.096, 0.068), sh = sdRC(p, knee, ank, 0.068, 0.046);
            sh = smin(sh, p.sub(knee.add(P(0, -0.17 * Math.cos(psi), -0.17 * Math.sin(psi)))).len() - 0.066, 0.05);   // икра
            double leg = smin(th, sh, 0.03);
            double foot = sdEll(p, ank.add(P(0, -0.038, -0.065)), 0.052, 0.052, 0.14);
            double boot = Math.min(foot, sdRC(p, ank.add(P(0, 0.12, 0)), ank, 0.056, 0.058));
            if (boot < leg && boot < d) pi = BOOT; d = Math.min(d, Math.min(leg, boot));
            if (leg < boot && leg <= d + 1e-9) pi = PANTS;
        }
        part[0] = pi; return d;
    }
    static Raw bakeBody(boolean legs, int frame, int cls) {
        CLS = cls; double[][] pal = pal(0);
        Field f = legs ? (p -> legsSDF(p, frame, new int[1])) : (p -> upperSDF(p, new int[1]));
        V lo = legs ? P(-0.3, -0.02, -0.5) : P(-0.42, 0.86, -0.62), hi = legs ? P(0.3, 1.06, 0.3) : P(0.42, 1.86, 0.26);
        Colorer col = (p, nn) -> {
            int[] part = new int[1]; if (legs) legsSDF(p, frame, part); else upperSDF(p, part);
            double[] c = pal[part[0]]; int pt = part[0]; if (pt == SHIRT && p.y < 1.02) { c = pal[PANTS]; pt = PANTS; } double d1 = f.d(p.add(nn.mul(0.02))), d2 = f.d(p.add(nn.mul(0.06)));
            double ao = 0.5 * (Math.min(1, Math.max(0, d1 / 0.02)) + Math.min(1, Math.max(0, d2 / 0.06)));
            double k = (0.55 + 0.45 * ao) * (0.94 + 0.12 * vnz(p.mul(70)));
            if (!legs && pt == SKIN && p.y > 1.62 && p.z < -0.02) {
                if (p.y > 1.648 && p.y < 1.686 && p.z < -0.05 && Math.abs(p.x) < 0.095) c = new double[]{0.06, 0.07, 0.08};                       // тактические очки
                else if (p.y > 1.648 && p.y < 1.664 && p.z < -0.03 && Math.abs(p.x) < 0.1) c = new double[]{0.07, 0.07, 0.08};
                else if (Math.abs(p.x) < 0.028 && p.y > 1.58 && p.y < 1.60 && p.z < -0.08) c = new double[]{0.45, 0.3, 0.27};                  // рот
                else if (Math.abs(p.x) > 0.02 && p.y > 1.69 && p.y < 1.70) c = new double[]{0.30, 0.2, 0.15};                                   // брови
            }
            return new double[]{c[0] * k, c[1] * k, c[2] * k, (pt == SHIRT || pt == HELM) ? 0.99 : 1.0};
        };
        return mesh(f, lo, hi, legs ? 0.013 : 0.0125, col, 30000);
    }

    static void write(DataOutputStream o, Raw r) throws IOException {
        o.writeInt(r.nv); o.writeInt(r.idx.length);
        ByteBuffer b = ByteBuffer.allocate(r.nv * 40 + r.idx.length * 2).order(ByteOrder.BIG_ENDIAN);
        for (float v : r.v) b.putFloat(v); for (int i : r.idx) b.putShort((short) i);
        o.write(b.array());
    }
    public static void main(String[] a) throws Exception {
        ArrayList<Raw> out = new ArrayList<>();
        out.add(bakeHand(0, 0.026, false));   // 0: правая, хват рукояти малый (пистолет)
        out.add(bakeHand(0, 0.030, false));   // 1: правая, обычная рукоять
        out.add(bakeHand(0, 0.030, true));    // 2: левая, зеркально (поддержка пистолета, передняя рукоять)
        out.add(bakeHand(1, 0.034, true));    // 3: левая снизу под цевьё
        for (int cls = 0; cls < 5; cls++) out.add(bakeBody(false, 0, cls));       // 4..8: верх тела по классу хвата
        for (int f = 0; f < 9; f++) out.add(bakeBody(true, f, 0));                // 9..17: ноги (8 кадров ходьбы + стойка)
        DataOutputStream o = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(a[0])));
        o.writeInt(0x535A4D31); o.writeInt(out.size());
        int tot = 0; for (Raw r : out) { write(o, r); tot += r.nv; System.out.println("mesh verts " + r.nv + " tris " + r.idx.length / 3); }
        o.close(); System.out.println("total verts " + tot);
    }
}
