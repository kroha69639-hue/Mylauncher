package com.dulik;

import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;

/** Одна партия: позиция, история, конец игры, ход бота в отдельном потоке. */
final class ChessGame {
    static final int DUMB = 0, MAGNUS = 1, ONLINE = 2;
    final int mode; final boolean humanWhite; final String opp, gid;
    ChessEngine.Pos pos = ChessEngine.start();
    final List<String> log = new ArrayList<>();
    private final List<Long> keys = new ArrayList<>();
    int lastFrom = -1, lastTo = -1; String result;
    private volatile int botMove = -1; private boolean thinking; private long thinkAt;

    ChessGame(int mode, boolean humanWhite, String opp, String gid) {
        this.mode = mode; this.humanWhite = humanWhite; this.opp = opp; this.gid = gid; keys.add(ChessEngine.key(pos));
    }

    boolean humanTurn() { return result == null && pos.white == humanWhite; }
    boolean over() { return result != null; }
    String oppName() { return mode == MAGNUS ? "Magnus Carlsen (engine)" : mode == DUMB ? "Beginner bot" : opp; }

    List<Integer> movesFrom(int sq) {
        List<Integer> out = new ArrayList<>();
        for (int m : ChessEngine.legal(pos)) if (ChessEngine.from(m) == sq) out.add(m);
        return out;
    }

    /** Применить ход, если он законный. */
    boolean apply(int m) {
        if (result != null) return false;
        int use = -1;
        for (int c : ChessEngine.legal(pos)) if (ChessEngine.from(c) == ChessEngine.from(m) && ChessEngine.to(c) == ChessEngine.to(m) && ChessEngine.promo(c) == ChessEngine.promo(m)) { use = c; break; }
        if (use < 0) return false;
        log.add(ChessEngine.uci(use));
        pos = ChessEngine.make(pos, use); lastFrom = ChessEngine.from(use); lastTo = ChessEngine.to(use);
        keys.add(ChessEngine.key(pos)); checkEnd();
        return true;
    }

    private void checkEnd() {
        boolean chk = ChessEngine.inCheck(pos, pos.white);
        if (ChessEngine.legal(pos).isEmpty()) result = chk ? "Checkmate. " + (pos.white ? "Black" : "White") + " wins" : "Stalemate. Draw";
        else if (pos.half >= 100) result = "Draw: 50 move rule";
        else if (ChessEngine.insufficient(pos)) result = "Draw: not enough pieces";
        else { long k = keys.get(keys.size() - 1); int n = 0; for (long x : keys) if (x == k) n++; if (n >= 3) result = "Draw: threefold repetition"; }
    }

    void resign(boolean me) { if (result == null) result = (me ? "You resigned. " : opp + " resigned. ") + (me == humanWhite ? "Black" : "White") + " wins"; }
    String status() {
        if (result != null) return result;
        String side = pos.white ? "White" : "Black";
        return side + " to move" + (ChessEngine.inCheck(pos, pos.white) ? " (check)" : "") + (humanTurn() ? "" : thinking ? "  thinking..." : "");
    }

    /** Раз в тик: ход бота. */
    void update(Minecraft mc, long magnusMs) {
        if (result != null || mode == ONLINE || pos.white == humanWhite) return;
        if (!thinking) {
            thinking = true; botMove = -1; thinkAt = System.currentTimeMillis(); final ChessEngine.Pos snap = pos;
            Thread t = new Thread(() -> { int m = mode == MAGNUS ? ChessEngine.best(snap, magnusMs, 9) : ChessEngine.dumb(snap); botMove = m; }, "dulik-chess");
            t.setDaemon(true); t.start();
        } else if (botMove >= 0 && System.currentTimeMillis() - thinkAt >= (mode == DUMB ? 120 : 0)) {
            int m = botMove; thinking = false; botMove = -1;
            if (m == 0 || !apply(m)) { if (result == null) checkEnd(); }
        }
    }
}
