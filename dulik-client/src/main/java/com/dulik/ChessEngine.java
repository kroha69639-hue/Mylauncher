package com.dulik;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Шахматы: правила, генерация ходов и поиск (альфа-бета, углубление по времени).
 * Клетка = rank*8+file, rank 0 — первая горизонталь (белые). Фигуры: 1 пешка, 2 конь, 3 слон, 4 ладья, 5 ферзь, 6 король; чёрные — отрицательные.
 * Ход кодируется числом: from | to<<6 | promo<<12 (promo: 2 конь, 3 слон, 4 ладья, 5 ферзь).
 */
public final class ChessEngine {
    private ChessEngine() {}

    public static final class Pos {
        public final byte[] b = new byte[64];
        public boolean white = true;
        public int castle = 15;      // 1 K, 2 Q, 4 k, 8 q
        public int ep = -1;          // клетка, «через» которую прошла пешка
        public int half = 0, full = 1;
        public Pos copy() { Pos p = new Pos(); System.arraycopy(b, 0, p.b, 0, 64); p.white = white; p.castle = castle; p.ep = ep; p.half = half; p.full = full; return p; }
    }

    public static Pos start() {
        Pos p = new Pos();
        int[] back = {4, 2, 3, 5, 6, 3, 2, 4};
        for (int f = 0; f < 8; f++) { p.b[f] = (byte) back[f]; p.b[8 + f] = 1; p.b[48 + f] = -1; p.b[56 + f] = (byte) -back[f]; }
        return p;
    }

    public static Pos fromFen(String fen) {
        Pos p = new Pos(); String[] t = fen.split(" "); int r = 7, f = 0;
        for (char c : t[0].toCharArray()) {
            if (c == '/') { r--; f = 0; }
            else if (Character.isDigit(c)) f += c - '0';
            else { int v = "pnbrqk".indexOf(Character.toLowerCase(c)) + 1; p.b[r * 8 + f++] = (byte) (Character.isUpperCase(c) ? v : -v); }
        }
        p.white = t[1].equals("w"); p.castle = 0;
        for (char c : t[2].toCharArray()) p.castle |= c == 'K' ? 1 : c == 'Q' ? 2 : c == 'k' ? 4 : c == 'q' ? 8 : 0;
        p.ep = t[3].equals("-") ? -1 : (t[3].charAt(1) - '1') * 8 + (t[3].charAt(0) - 'a');
        if (t.length > 4) { p.half = Integer.parseInt(t[4]); p.full = Integer.parseInt(t[5]); }
        return p;
    }

    public static int from(int m) { return m & 63; }
    public static int to(int m) { return (m >> 6) & 63; }
    public static int promo(int m) { return (m >> 12) & 7; }
    public static int mv(int f, int t, int pr) { return f | t << 6 | pr << 12; }
    public static String name(int sq) { return "" + (char) ('a' + sq % 8) + (char) ('1' + sq / 8); }
    public static String uci(int m) { return name(from(m)) + name(to(m)) + (promo(m) > 0 ? "  nbrq".charAt(promo(m)) + "" : ""); }
    public static int parse(String s) {
        int f = (s.charAt(1) - '1') * 8 + (s.charAt(0) - 'a'), t = (s.charAt(3) - '1') * 8 + (s.charAt(2) - 'a'), pr = 0;
        if (s.length() > 4) pr = "  nbrq".indexOf(s.charAt(4));
        return mv(f, t, pr);
    }

    private static final int[] KN = {17, 15, 10, 6, -6, -10, -15, -17}, KD = {1, -1, 8, -8, 9, 7, -7, -9}, BD = {9, 7, -7, -9}, RD = {1, -1, 8, -8};

    private static boolean ok(int sq, int d) {           // шаг d от sq не выходит за доску и не «заворачивает» через край
        int t = sq + d; if (t < 0 || t > 63) return false;
        return Math.abs(sq % 8 - t % 8) <= 2 && Math.abs(sq / 8 - t / 8) <= 2;
    }

    public static boolean attacked(Pos p, int sq, boolean byWhite) {
        int s = byWhite ? 1 : -1, r = sq / 8, f = sq % 8;
        int pr = byWhite ? r - 1 : r + 1;
        if (pr >= 0 && pr < 8) { if (f > 0 && p.b[pr * 8 + f - 1] == s) return true; if (f < 7 && p.b[pr * 8 + f + 1] == s) return true; }
        for (int d : KN) if (ok(sq, d) && p.b[sq + d] == 2 * s) return true;
        for (int d : KD) if (ok(sq, d) && Math.abs(sq % 8 - (sq + d) % 8) <= 1 && p.b[sq + d] == 6 * s) return true;
        for (int d : BD) { int c = sq; while (stepOk(c, d)) { c += d; int v = p.b[c]; if (v != 0) { if (v == 3 * s || v == 5 * s) return true; break; } } }
        for (int d : RD) { int c = sq; while (stepOk(c, d)) { c += d; int v = p.b[c]; if (v != 0) { if (v == 4 * s || v == 5 * s) return true; break; } } }
        return false;
    }
    private static boolean stepOk(int c, int d) { int t = c + d; return t >= 0 && t < 64 && Math.abs(c % 8 - t % 8) <= 1; }

    public static boolean inCheck(Pos p, boolean white) {
        int k = white ? 6 : -6;
        for (int i = 0; i < 64; i++) if (p.b[i] == k) return attacked(p, i, !white);
        return false;
    }

    /** Все псевдозаконные ходы (caps — только взятия и превращения). */
    static int gen(Pos p, int[] out, boolean caps) {
        int n = 0, s = p.white ? 1 : -1;
        for (int sq = 0; sq < 64; sq++) {
            int v = p.b[sq] * s; if (v <= 0) continue;
            int r = sq / 8, f = sq % 8;
            if (v == 1) {
                int dir = p.white ? 8 : -8, last = p.white ? 7 : 0, startR = p.white ? 1 : 6, one = sq + dir;
                if (one >= 0 && one < 64 && p.b[one] == 0) {
                    if (one / 8 == last) { for (int pr = 5; pr >= 2; pr--) out[n++] = mv(sq, one, pr); }
                    else if (!caps) { out[n++] = mv(sq, one, 0); if (r == startR && p.b[one + dir] == 0) out[n++] = mv(sq, one + dir, 0); }
                }
                for (int df = -1; df <= 1; df += 2) {
                    int nf = f + df; if (nf < 0 || nf > 7) continue; int t = one + df;
                    if (t < 0 || t > 63) continue;
                    int tv = p.b[t] * s;
                    if (tv < 0) { if (t / 8 == last) { for (int pr = 5; pr >= 2; pr--) out[n++] = mv(sq, t, pr); } else out[n++] = mv(sq, t, 0); }
                    else if (t == p.ep) out[n++] = mv(sq, t, 0);
                }
            } else if (v == 2) {
                for (int d : KN) if (ok(sq, d)) { int t = sq + d, tv = p.b[t] * s; if (tv < 0 || (tv == 0 && !caps)) out[n++] = mv(sq, t, 0); }
            } else if (v == 6) {
                for (int d : KD) if (stepOk(sq, d)) { int t = sq + d, tv = p.b[t] * s; if (tv < 0 || (tv == 0 && !caps)) out[n++] = mv(sq, t, 0); }
                if (!caps) {
                    int base = p.white ? 0 : 56, kr = p.white ? 1 : 4, qr = p.white ? 2 : 8;
                    if (sq == base + 4 && !attacked(p, sq, !p.white)) {
                        if ((p.castle & kr) != 0 && p.b[base + 5] == 0 && p.b[base + 6] == 0 && p.b[base + 7] == 4 * s && !attacked(p, base + 5, !p.white) && !attacked(p, base + 6, !p.white)) out[n++] = mv(sq, base + 6, 0);
                        if ((p.castle & qr) != 0 && p.b[base + 3] == 0 && p.b[base + 2] == 0 && p.b[base + 1] == 0 && p.b[base] == 4 * s && !attacked(p, base + 3, !p.white) && !attacked(p, base + 2, !p.white)) out[n++] = mv(sq, base + 2, 0);
                    }
                }
            } else {
                int[] ds = v == 3 ? BD : v == 4 ? RD : null;
                for (int k = 0; k < (v == 5 ? 2 : 1); k++) {
                    int[] dd = v == 5 ? (k == 0 ? BD : RD) : ds;
                    for (int d : dd) { int c = sq; while (stepOk(c, d)) { c += d; int tv = p.b[c] * s; if (tv > 0) break; if (tv < 0) { out[n++] = mv(sq, c, 0); break; } if (!caps) out[n++] = mv(sq, c, 0); } }
                }
            }
        }
        return n;
    }

    public static Pos make(Pos p, int m) {
        Pos q = p.copy(); int f = from(m), t = to(m), pc = q.b[f], ab = Math.abs(pc), cap = q.b[t];
        q.b[t] = (byte) pc; q.b[f] = 0;
        if (ab == 1 && t == p.ep) q.b[p.white ? t - 8 : t + 8] = 0;
        if (promo(m) > 0) q.b[t] = (byte) (pc > 0 ? promo(m) : -promo(m));
        if (ab == 6 && Math.abs(t - f) == 2) { if (t > f) { q.b[t - 1] = q.b[t + 1]; q.b[t + 1] = 0; } else { q.b[t + 1] = q.b[t - 2]; q.b[t - 2] = 0; } }
        q.ep = (ab == 1 && Math.abs(t - f) == 16) ? (f + t) / 2 : -1;
        if (ab == 6) q.castle &= p.white ? ~3 : ~12;
        if (f == 0 || t == 0) q.castle &= ~2; if (f == 7 || t == 7) q.castle &= ~1;
        if (f == 56 || t == 56) q.castle &= ~8; if (f == 63 || t == 63) q.castle &= ~4;
        q.half = (ab == 1 || cap != 0) ? 0 : p.half + 1;
        if (!p.white) q.full++;
        q.white = !p.white;
        return q;
    }

    public static List<Integer> legal(Pos p) {
        int[] buf = new int[256]; int n = gen(p, buf, false); List<Integer> out = new ArrayList<>();
        for (int i = 0; i < n; i++) if (!inCheck(make(p, buf[i]), p.white)) out.add(buf[i]);
        return out;
    }

    public static long perft(Pos p, int depth) {
        if (depth == 0) return 1;
        int[] buf = new int[256]; int n = gen(p, buf, false); long c = 0;
        for (int i = 0; i < n; i++) { Pos q = make(p, buf[i]); if (!inCheck(q, p.white)) c += perft(q, depth - 1); }
        return c;
    }

    /** Ничья из-за нехватки материала (K, K+слон/конь, K+слоны одного цвета упрощённо — только простые случаи). */
    public static boolean insufficient(Pos p) {
        int minor = 0;
        for (int i = 0; i < 64; i++) { int v = Math.abs(p.b[i]); if (v == 1 || v == 4 || v == 5) return false; if (v == 2 || v == 3) minor++; }
        return minor <= 1;
    }

    public static long key(Pos p) {
        long h = 1469598103934665603L;
        for (int i = 0; i < 64; i++) h = (h ^ (p.b[i] + 8)) * 1099511628211L;
        h = (h ^ (p.white ? 1 : 2)) * 1099511628211L; h = (h ^ (p.castle + 16)) * 1099511628211L; h = (h ^ (p.ep + 2)) * 1099511628211L;
        return h;
    }

    // ------------------------------------------------------------------------ оценка
    private static final int[] VAL = {0, 100, 320, 330, 500, 900, 0};
    private static final int[][] PST = {
        null,
        {0,0,0,0,0,0,0,0, 50,50,50,50,50,50,50,50, 10,10,20,30,30,20,10,10, 5,5,10,25,25,10,5,5, 0,0,0,20,20,0,0,0, 5,-5,-10,0,0,-10,-5,5, 5,10,10,-20,-20,10,10,5, 0,0,0,0,0,0,0,0},
        {-50,-40,-30,-30,-30,-30,-40,-50, -40,-20,0,0,0,0,-20,-40, -30,0,10,15,15,10,0,-30, -30,5,15,20,20,15,5,-30, -30,0,15,20,20,15,0,-30, -30,5,10,15,15,10,5,-30, -40,-20,0,5,5,0,-20,-40, -50,-40,-30,-30,-30,-30,-40,-50},
        {-20,-10,-10,-10,-10,-10,-10,-20, -10,0,0,0,0,0,0,-10, -10,0,5,10,10,5,0,-10, -10,5,5,10,10,5,5,-10, -10,0,10,10,10,10,0,-10, -10,10,10,10,10,10,10,-10, -10,5,0,0,0,0,5,-10, -20,-10,-10,-10,-10,-10,-10,-20},
        {0,0,0,0,0,0,0,0, 5,10,10,10,10,10,10,5, -5,0,0,0,0,0,0,-5, -5,0,0,0,0,0,0,-5, -5,0,0,0,0,0,0,-5, -5,0,0,0,0,0,0,-5, -5,0,0,0,0,0,0,-5, 0,0,0,5,5,0,0,0},
        {-20,-10,-10,-5,-5,-10,-10,-20, -10,0,0,0,0,0,0,-10, -10,0,5,5,5,5,0,-10, -5,0,5,5,5,5,0,-5, 0,0,5,5,5,5,0,-5, -10,5,5,5,5,5,0,-10, -10,0,5,0,0,0,0,-10, -20,-10,-10,-5,-5,-10,-10,-20},
        {-30,-40,-40,-50,-50,-40,-40,-30, -30,-40,-40,-50,-50,-40,-40,-30, -30,-40,-40,-50,-50,-40,-40,-30, -30,-40,-40,-50,-50,-40,-40,-30, -20,-30,-30,-40,-40,-30,-30,-20, -10,-20,-20,-20,-20,-20,-20,-10, 20,20,0,0,0,0,20,20, 20,30,10,0,0,10,30,20}
    };
    private static final int[] KING_END = {-50,-40,-30,-20,-20,-30,-40,-50, -30,-20,-10,0,0,-10,-20,-30, -30,-10,20,30,30,20,-10,-30, -30,-10,30,40,40,30,-10,-30, -30,-10,30,40,40,30,-10,-30, -30,-10,20,30,30,20,-10,-30, -30,-30,0,0,0,0,-30,-30, -50,-30,-30,-30,-30,-30,-30,-50};

    /** Оценка с точки зрения стороны, которая ходит. */
    static int eval(Pos p) {
        int score = 0, mat = 0, wb = 0, bb = 0;
        for (int i = 0; i < 64; i++) { int v = Math.abs(p.b[i]); if (v >= 2 && v <= 5) mat += VAL[v]; }
        boolean endgame = mat < 2600;
        for (int i = 0; i < 64; i++) {
            int pc = p.b[i]; if (pc == 0) continue;
            int a = Math.abs(pc), r = i / 8, f = i % 8, idx = pc > 0 ? (7 - r) * 8 + f : r * 8 + f;
            int sc = VAL[a] + (a == 6 && endgame ? KING_END[idx] : PST[a][idx]);
            if (a == 3) { if (pc > 0) wb++; else bb++; }
            score += pc > 0 ? sc : -sc;
        }
        if (wb >= 2) score += 30; if (bb >= 2) score -= 30;
        return p.white ? score : -score;
    }

    // ------------------------------------------------------------------------ поиск
    private static final int MATE = 100000;
    private static final class Search {
        long deadline; boolean stop; int nodes; int[][] killers = new int[64][2]; int[][] hist = new int[64][64];
        int score(Pos p, int m, int ply) {
            int t = to(m), cap = Math.abs(p.b[t]);
            if (cap != 0 || (Math.abs(p.b[from(m)]) == 1 && t == p.ep)) return 100000 + 10 * VAL[Math.max(cap, 1)] - VAL[Math.abs(p.b[from(m)])] / 10;
            if (promo(m) > 0) return 90000 + promo(m);
            if (m == killers[ply][0]) return 80000; if (m == killers[ply][1]) return 79000;
            return hist[from(m)][t];
        }
        int[] order(Pos p, int[] buf, int n, int ply, int first) {
            int[] sc = new int[n];
            for (int i = 0; i < n; i++) sc[i] = buf[i] == first ? 1_000_000 : score(p, buf[i], ply);
            for (int i = 0; i < n; i++) { int b = i; for (int j = i + 1; j < n; j++) if (sc[j] > sc[b]) b = j; int tm = buf[i]; buf[i] = buf[b]; buf[b] = tm; tm = sc[i]; sc[i] = sc[b]; sc[b] = tm; }
            return buf;
        }
        int quiesce(Pos p, int alpha, int beta, int ply) {
            if ((++nodes & 2047) == 0 && System.currentTimeMillis() > deadline) stop = true;
            if (stop) return 0;
            int stand = eval(p); if (stand >= beta) return beta; if (stand > alpha) alpha = stand;
            if (ply > 40) return stand;
            int[] buf = new int[128]; int n = gen(p, buf, true); order(p, buf, n, Math.min(ply, 63), 0);
            for (int i = 0; i < n; i++) {
                Pos q = make(p, buf[i]); if (inCheck(q, p.white)) continue;
                int s = -quiesce(q, -beta, -alpha, ply + 1);
                if (stop) return 0;
                if (s >= beta) return beta; if (s > alpha) alpha = s;
            }
            return alpha;
        }
        int negamax(Pos p, int depth, int alpha, int beta, int ply, int first) {
            if ((++nodes & 2047) == 0 && System.currentTimeMillis() > deadline) stop = true;
            if (stop) return 0;
            if (ply > 0 && p.half >= 100) return 0;
            boolean chk = inCheck(p, p.white); if (chk) depth++;
            if (depth <= 0) return quiesce(p, alpha, beta, ply);
            int[] buf = new int[256]; int n = gen(p, buf, false); order(p, buf, n, Math.min(ply, 63), first);
            int legalN = 0, best = -MATE - 1;
            for (int i = 0; i < n; i++) {
                Pos q = make(p, buf[i]); if (inCheck(q, p.white)) continue; legalN++;
                int s;
                boolean quiet = p.b[to(buf[i])] == 0 && promo(buf[i]) == 0;
                if (legalN > 4 && depth >= 3 && quiet && !chk) {          // позднее сокращение для тихих ходов
                    s = -negamax(q, depth - 2, -alpha - 1, -alpha, ply + 1, 0);
                    if (s > alpha && !stop) s = -negamax(q, depth - 1, -beta, -alpha, ply + 1, 0);
                } else s = -negamax(q, depth - 1, -beta, -alpha, ply + 1, 0);
                if (stop) return 0;
                if (s > best) best = s;
                if (s > alpha) { alpha = s; }
                if (alpha >= beta) { if (quiet && ply < 64) { if (killers[ply][0] != buf[i]) { killers[ply][1] = killers[ply][0]; killers[ply][0] = buf[i]; } hist[from(buf[i])][to(buf[i])] += depth * depth; } break; }
            }
            if (legalN == 0) return chk ? -MATE + ply : 0;
            return best;
        }
    }

    /** Сильный бот: углубление по времени. Возвращает лучший ход, 0 если ходов нет. */
    public static int best(Pos p, long millis, int maxDepth) {
        List<Integer> moves = legal(p); if (moves.isEmpty()) return 0; if (moves.size() == 1) return moves.get(0);
        Search se = new Search(); se.deadline = System.currentTimeMillis() + millis; int best = moves.get(0);
        for (int d = 1; d <= maxDepth; d++) {
            int bestHere = 0, alpha = -MATE - 1, beta = MATE + 1; int[] buf = new int[moves.size()];
            for (int i = 0; i < buf.length; i++) buf[i] = moves.get(i);
            se.order(p, buf, buf.length, 0, best);
            for (int m : buf) {
                int s = -se.negamax(make(p, m), d - 1, -beta, -alpha, 1, 0);
                if (se.stop) break;
                if (s > alpha) { alpha = s; bestHere = m; }
            }
            if (se.stop) { break; }
            if (bestHere != 0) best = bestHere;
            if (alpha > MATE - 100) break;
        }
        return best;
    }

    private static final Random RND = new Random();
    /** Слабый бот: случайные ходы, иногда берёт фигуру. */
    public static int dumb(Pos p) {
        List<Integer> moves = legal(p); if (moves.isEmpty()) return 0;
        if (RND.nextInt(100) < 30) {
            List<Integer> caps = new ArrayList<>();
            for (int m : moves) if (p.b[to(m)] != 0) caps.add(m);
            if (!caps.isEmpty()) return caps.get(RND.nextInt(caps.size()));
        }
        return moves.get(RND.nextInt(moves.size()));
    }
}
