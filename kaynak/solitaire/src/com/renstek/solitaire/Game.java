package com.renstek.solitaire;

/** Bir oyunun durumu: dağıtım, hamle geçmişi, skor, kayıt. Android'den bağımsız. */
final class Game {
    final Board board;
    final int variant, deal;
    /** Günlük destede tarih (20270101), yoksa boş. */
    String day = "";
    int time, hints, undos;
    boolean done;
    // Taşımalar sırayla; at'ten sonrası ileri alınabilir
    private int[] log = new int[256];
    private int size, at;

    Game(int variant, int deal) {
        this.variant = variant;
        this.deal = deal;
        board = new Board(variant);
        board.deal(deal);
    }

    /** Kurala uygunsa oynar. */
    boolean play(int from, int k, int to) {
        if (!board.can(from, k, to)) return false;
        board.play(from, k, to);
        keep(false);
        return true;
    }

    /** Sıradaki kartı toplar, yığınını döndürür; yoksa -1. join: önceki hamleyle birlikte geri alınır. */
    int collect(boolean all, boolean join) {
        int p = board.collect(all);
        if (p < 0) return -1;
        board.play(p, 1, board.found + board.suit(board.top(p)));
        keep(join && at > 0);
        return p;
    }

    boolean draw() {
        if (!board.canDraw()) return false;
        board.draw();
        keep(false);
        return true;
    }

    private void keep(boolean join) {
        if (at + board.opCount > log.length) {
            int[] n = new int[log.length * 2];
            System.arraycopy(log, 0, n, 0, at);
            log = n;
        }
        for (int i = 0; i < board.opCount; i++) log[at++] = join ? board.ops[i] & ~Board.FIRST : board.ops[i];
        size = at;
        done = board.won();
    }

    boolean canUndo() {
        return at > 0 && !done;
    }

    boolean canRedo() {
        return at < size;
    }

    void undo() {
        if (!canUndo()) return;
        int op;
        do board.undo(op = log[--at]); while ((op & Board.FIRST) == 0);
        undos++;
    }

    void redo() {
        if (!canRedo()) return;
        do board.redo(log[at++]); while (at < size && (log[at] & Board.FIRST) == 0);
        done = board.won();
    }

    void restart() {
        board.deal(deal);
        at = size = time = hints = undos = 0;
        done = false;
    }

    int moves() {
        int m = 0;
        for (int i = 0; i < at; i++) if ((log[i] & Board.FIRST) != 0) m++;
        return m;
    }

    /** Geçmişten hesaplanır; geri alınca puan da eski haline döner. */
    int score() {
        int s = board.kind == Board.SPIDER ? 500 : 0;
        for (int i = 0; i < at; i++) {
            int op = log[i], from = op & 31, to = op >> 5 & 31;
            if (board.kind == Board.SPIDER) s += board.foundation(to) ? 100 : (op & Board.FIRST) != 0 ? -1 : 0;
            else {
                if (board.foundation(to) && !board.foundation(from)) s += 10;
                if (board.foundation(from) && !board.foundation(to)) s -= 15;
                if (board.kind == Board.KLONDIKE) {
                    if (from == board.waste && to < board.cols) s += 5;
                    if ((op & Board.FLIPPED) != 0) s += 5;
                    if (to == board.stock) s -= variant == Board.KLONDIKE1 ? 100 : 20;
                }
            }
            if (s < 0) s = 0;
        }
        return s;
    }

    /** Dokunulan karta en iyi yer: toplama, aynı takım, dolu sütun, boş sütun, boş hücre. Yoksa -1. */
    int target(int from, int k) {
        Board b = board;
        int best = -1, mark = 0, card = b.n[from] >= k ? b.c[from][b.n[from] - k] : -1;
        if (card < 0) return -1;
        for (int p = 0; p < b.piles; p++) {
            if (!b.can(from, k, p)) continue;
            int m;
            if (b.foundation(p)) m = 100;
            else if (b.freeCell(p)) m = b.freeCell(from) ? 0 : 1;
            else if (b.n[p] == 0) m = k == b.n[from] && b.column(from) ? 0 : 2;
            else m = b.kind == Board.SPIDER && b.suit(b.top(p)) == b.suit(card) ? 50 + b.run(p) : 20;
            if (m > mark) {
                mark = m;
                best = p;
            }
        }
        return best;
    }

    /** İpucu: çözücü bulamazsa kurala uyan en iyi hamle. Solver.step kodu; hiç hamle yoksa -1. */
    int simple() {
        Board b = board;
        int p = b.collect(true);
        if (p >= 0) return Solver.step(0, p, 1, b.found + b.suit(b.top(p)));
        int best = -1, mark = 0;
        for (int i = 0; i < b.piles; i++) {
            if (i == b.stock || b.foundation(i) || b.n[i] == 0) continue;
            for (int k = b.run(i); k > 0; k--) for (int j = 0; j < b.cols; j++) {
                if (!b.can(i, k, j)) continue;
                boolean whole = b.column(i) && k == b.n[i], flips = b.column(i) && b.down[i] > 0 && k == b.n[i] - b.down[i];
                if (b.n[j] == 0 && whole) continue;
                int m = flips ? 50 + b.down[i] : i == b.waste ? 30 : whole ? 25 : b.freeCell(i) ? 24 : b.n[j] == 0 ? 3 : k == b.run(i) ? 5 : 2;
                if (b.kind == Board.SPIDER && b.n[j] > 0 && b.suit(b.top(j)) == b.suit(b.c[i][b.n[i] - k])) m += 15;
                if (m > mark) {
                    mark = m;
                    best = Solver.step(0, i, k, j);
                }
            }
        }
        if (mark > 5 || mark > 0 && !b.canDraw()) return best;
        if (b.canDraw()) return Solver.step(1, -1, 0, 0);
        if (b.kind == Board.CELLS) for (int j = b.cell; j < b.piles; j++) if (b.n[j] == 0)
            for (int i = 0; i < b.cols; i++) if (b.n[i] > 0) return Solver.step(0, i, 1, j);
        return best;
    }

    /** Desteden açılabilecekler de denenince yapılacak hiçbir şey kalmadı. */
    boolean stuck() {
        Board b = board;
        if (b.kind == Board.SPIDER && b.n[b.stock] > 0) return false;
        for (int i = 0; i < b.piles; i++) {
            if (i == b.stock || b.foundation(i)) continue;
            for (int k = b.run(i); k > 0; k--) for (int j = 0; j < b.piles; j++)
                if (b.can(i, k, j) && !(b.column(i) && k == b.n[i] && b.column(j) && b.n[j] == 0)) return false;
        }
        if (b.kind != Board.KLONDIKE) return true;
        byte[] keep = Solver.pack(b);
        boolean any = false;
        for (int d = b.n[b.stock] + b.n[b.waste] + 2; d > 0 && b.canDraw() && !any; d--) {
            b.draw();
            for (int j = 0; j < b.stock; j++) if (b.n[b.waste] > 0 && b.can(b.waste, 1, j)) any = true;
        }
        Solver.unpack(b, keep);
        return !any;
    }

    String save() {
        StringBuffer s = new StringBuffer("1 ");
        s.append(variant).append(' ').append(deal).append(' ').append(day.length() == 0 ? "-" : day).append(' ').append(time).append(' ')
                .append(hints).append(' ').append(undos).append(' ').append(at);
        for (int i = 0; i < size; i++) s.append(' ').append(log[i]);
        return s.toString();
    }

    /** Bozuk kayıtta null. */
    static Game load(String s) {
        try {
            String[] p = s.split(" ");
            if (!p[0].equals("1") || Integer.parseInt(p[1]) >= Board.VARIANTS) return null;
            Game g = new Game(Integer.parseInt(p[1]), Integer.parseInt(p[2]));
            g.day = p[3].equals("-") ? "" : p[3];
            g.time = Integer.parseInt(p[4]);
            g.hints = Integer.parseInt(p[5]);
            g.undos = Integer.parseInt(p[6]);
            g.at = Integer.parseInt(p[7]);
            g.size = p.length - 8;
            if (g.at < 0 || g.at > g.size) return null;
            g.log = new int[Math.max(256, g.size)];
            for (int i = 0; i < g.size; i++) g.log[i] = Integer.parseInt(p[i + 8]);
            for (int i = 0; i < g.at; i++) g.board.redo(g.log[i]);
            g.done = g.board.won();
            return g;
        } catch (RuntimeException e) {
            return null;
        }
    }
}
