package com.renstek.solitaire;

import java.util.Arrays;
import java.util.Random;

/**
 * Işın araması: her adımda en umutlu konumlar tutulur. Kapalı kartları da bilir.
 * Bilgisayarda kazanılabilir desteleri seçer (test/Desteler), telefonda ipucu verir.
 */
final class Solver {
    /** Adım: önce kaç kez desteden açılacağı, sonra taşıma. from -1 ise yalnızca deste. */
    static int step(int draws, int from, int k, int to) {
        return draws | (from + 1) << 6 | k << 12 | to << 19;
    }

    private final Board b;
    private final Random noise;
    private final int[] steps = new int[400];
    private int count;
    /** Bulunan çözümün adımları; yoksa null. */
    int[] answer;
    volatile boolean stop;

    Solver(int variant, long seed) {
        b = new Board(variant);
        noise = new Random(seed);
    }

    static byte[] pack(Board b) {
        int s = 0;
        for (int i = 0; i < b.piles; i++) s += b.n[i] + 2;
        byte[] r = new byte[s];
        s = 0;
        for (int i = 0; i < b.piles; i++) {
            r[s++] = (byte) b.n[i];
            r[s++] = (byte) b.down[i];
            System.arraycopy(b.c[i], 0, r, s, b.n[i]);
            s += b.n[i];
        }
        return r;
    }

    static void unpack(Board b, byte[] r) {
        int s = 0;
        for (int i = 0; i < b.piles; i++) {
            b.n[i] = r[s++];
            b.down[i] = r[s++];
            System.arraycopy(r, s, b.c[i], 0, b.n[i]);
            s += b.n[i];
        }
    }

    static void perform(Board b, int step) {
        for (int i = step & 63; i > 0; i--) b.draw();
        int from = (step >> 6 & 63) - 1;
        if (from >= 0) b.play(from, step >> 12 & 127, step >> 19);
    }

    private void add(int d, int from, int k, int to) {
        if (count < steps.length) steps[count++] = step(d, from, k, to);
    }

    /** Konumdaki işe yarar adımlar. */
    private void moves() {
        count = 0;
        // Zararsız toplama tek seçenektir
        int p = b.collect(false);
        if (p >= 0) {
            add(0, p, 1, b.found + b.suit(b.top(p)));
            return;
        }
        int empty = -1;
        for (int i = 0; i < b.cols; i++) if (b.n[i] == 0) empty = i;
        if (b.kind == Board.SPIDER) {
            for (int i = 0; i < 10; i++) {
                int r = b.run(i);
                if (r == 0) continue;
                for (int j = 0; j < 10; j++) {
                    if (j == i || b.n[j] == 0) continue;
                    int t = b.top(j), k = Board.rank(t) - Board.rank(b.top(i));
                    if (k < 1 || k > r) continue;
                    // Sırayı bölmek yalnızca aynı takımda daha uzun bir sıra kuruyorsa
                    if (k == r || b.suit(t) == b.suit(b.top(i)) && b.run(j) + k > r) add(0, i, k, j);
                }
                if (empty >= 0 && r < b.n[i]) add(0, i, r, empty);
            }
            if (b.n[b.stock] > 0) add(1, -1, 0, 0);
            return;
        }
        for (int i = 0; i < b.piles; i++) {
            if (b.n[i] == 0 || i == b.stock || i == b.waste) continue;
            int f = b.found + b.suit(b.top(i));
            if (b.can(i, 1, f)) add(0, i, 1, f);
            if (b.foundation(i) && b.kind == Board.CELLS) continue;
            int r = b.run(i);
            for (int j = 0; j < b.cols; j++) {
                if (j == i || b.n[j] == 0) continue;
                int k = Board.rank(b.top(j)) - Board.rank(b.top(i));
                if (k < 1 || k > r || !b.can(i, k, j)) continue;
                if (b.kind == Board.KLONDIKE && i < b.cols && k < r) {
                    // Sırayı bölmek, altındaki kart toplanacaksa işe yarar
                    int x = b.c[i][b.n[i] - k - 1];
                    if (b.n[b.found + b.suit(x)] != Board.rank(x)) continue;
                }
                add(0, i, k, j);
            }
            if (b.kind == Board.CELLS) {
                if (empty >= 0) {
                    int most = Math.min(r, b.room(empty));
                    if (i >= b.cols || most < b.n[i]) add(0, i, most, empty);
                    if (most > 1) add(0, i, 1, empty);
                }
                if (i < b.cols) for (int j = b.cell; j < b.piles; j++) if (b.n[j] == 0) {
                    add(0, i, 1, j);
                    break;
                }
            } else if (empty >= 0 && i < b.cols && b.down[i] > 0 && Board.rank(b.c[i][b.down[i]]) == 12) add(0, i, b.n[i] - b.down[i], empty);
        }
        if (b.kind == Board.KLONDIKE) {
            // Destede ulaşılabilen her kart için: kaç kez açılacağı ve gideceği yer
            byte[] keep = pack(b);
            long seen = 0;
            int all = b.n[b.stock] + b.n[b.waste], turns = b.variant == Board.KLONDIKE3 ? 2 * ((all + 2) / 3 + 1) : all + 1;
            for (int d = 0; d <= turns && d < 64; d++) {
                if (d > 0) {
                    if (!b.canDraw()) break;
                    b.draw();
                }
                int t = b.top(b.waste);
                if (t < 0 || (seen >> t & 1) != 0) continue;
                seen |= 1L << t;
                int f = b.found + b.suit(t);
                if (b.can(b.waste, 1, f)) add(d, b.waste, 1, f);
                for (int j = 0; j < 7; j++) if (b.can(b.waste, 1, j)) {
                    add(d, b.waste, 1, j);
                    if (b.n[j] == 0) break;
                }
            }
            unpack(b, keep);
        }
    }

    /** Konum ne kadar umutlu; büyük iyidir. */
    private float value() {
        float v = 0;
        if (b.kind == Board.SPIDER) {
            for (int i = 0; i < 10; i++) {
                int n = b.n[i], d = b.down[i];
                if (n == 0) {
                    v += 25;
                    continue;
                }
                v -= 12 * d;
                for (int j = d + 1; j < n; j++) {
                    int x = b.c[i][j], y = b.c[i][j - 1];
                    if (Board.rank(y) != Board.rank(x) + 1) v -= 9;
                    else if (b.suit(x) == b.suit(y)) v += 5;
                    else v -= 3;
                }
                int r = b.run(i);
                v += r * r * .25f;
                if (d == 0 && Board.rank(b.c[i][0]) == 12) v += 6;
            }
            return v + b.home() / 13 * 130;
        }
        int home = b.home();
        v = home * (b.kind == Board.CELLS ? 9 : 10);
        int least = 13, most = 0;
        for (int i = 0; i < 4; i++) {
            least = Math.min(least, b.n[b.found + i]);
            most = Math.max(most, b.n[b.found + i]);
        }
        v -= (most - least) * 2;
        for (int i = 0; i < b.cols; i++) {
            int n = b.n[i];
            if (n == 0) {
                v += b.kind == Board.CELLS ? 9 : 4;
                continue;
            }
            if (b.kind == Board.KLONDIKE) v -= b.down[i] * (9 + b.down[i]);
            int[] low = {13, 13, 13, 13};
            for (int j = 0; j < n; j++) {
                int x = b.c[i][j], s = b.suit(x), r = Board.rank(x);
                // Üstünde durduğu aynı takımdan küçük kartı kilitler
                if (low[s] < r) v -= 4;
                low[s] = Math.min(low[s], r);
                if (b.kind == Board.CELLS) {
                    if (r - b.n[b.found + s] <= 1) v -= (n - 1 - j) * 1.6f;
                    if (j > 0) {
                        int y = b.c[i][j - 1];
                        if (Board.rank(y) != r + 1 || Board.red(b.suit(y)) == Board.red(s)) v -= 3.5f;
                    }
                }
            }
        }
        if (b.kind == Board.CELLS) {
            for (int i = b.cell; i < b.piles; i++) if (b.n[i] > 0) v -= 5;
        } else v -= 2.5f * (b.n[b.stock] + b.n[b.waste]);
        return v;
    }

    private long hash() {
        long h = 0;
        for (int i = 0; i < b.piles; i++) {
            if (b.foundation(i) && b.kind == Board.SPIDER) continue;
            // Sütunların ve boş hücrelerin yeri önemsizdir
            long p = b.foundation(i) ? 1000 + i : i == b.stock ? 5000 : i == b.waste ? 6000 : i < b.cols ? 7 : 11;
            for (int j = 0; j < b.n[i]; j++) {
                int x = b.c[i][j];
                p = (p ^ (b.suit(x) * 13 + x % 13 + (b.up(i, j) ? 64 : 1))) * 0x9E3779B97F4A7C15L;
                p ^= p >>> 29;
            }
            h += p * 0xBF58476D1CE4E5B9L;
        }
        return h == 0 ? 1 : h;
    }

    // Görülen konumlar
    private long[] seen;
    private int filled;

    private boolean fresh(long h) {
        if (filled * 2 > seen.length) {
            long[] old = seen;
            seen = new long[old.length * 2];
            for (int i = 0; i < old.length; i++) if (old[i] != 0) put(old[i]);
        }
        if (!put(h)) return false;
        filled++;
        return true;
    }

    private boolean put(long h) {
        int m = seen.length - 1, i = (int) (h ^ h >>> 32) & m;
        while (seen[i] != 0) {
            if (seen[i] == h) return false;
            i = i + 1 & m;
        }
        seen[i] = h;
        return true;
    }

    private static final class Node {
        Node parent;
        int step;
        byte[] state;
        float value;
    }

    /** width konum genişliğinde arar; en çok ms milisaniye (0: sınırsız). */
    boolean solve(byte[] start, int width, float random, long ms) {
        long until = ms == 0 ? Long.MAX_VALUE : System.currentTimeMillis() + ms;
        answer = null;
        seen = new long[1 << 14];
        filled = 0;
        Node first = new Node();
        first.state = start;
        Node[] now = {first};
        for (int depth = 0; depth < 400 && now.length > 0; depth++) {
            Node[] next = new Node[now.length * 8 + 16];
            int m = 0;
            for (int a = 0; a < now.length; a++) {
                if (stop || (a & 15) == 0 && System.currentTimeMillis() > until) return false;
                unpack(b, now[a].state);
                moves();
                int k = count;
                int[] list = new int[k];
                System.arraycopy(steps, 0, list, 0, k);
                for (int i = 0; i < k; i++) {
                    unpack(b, now[a].state);
                    perform(b, list[i]);
                    if (!fresh(hash())) continue;
                    Node x = new Node();
                    x.parent = now[a];
                    x.step = list[i];
                    if (b.won() || b.open()) {
                        finish(x);
                        return true;
                    }
                    x.state = pack(b);
                    x.value = value() + (random > 0 ? noise.nextFloat() * random : 0);
                    if (m == next.length) {
                        Node[] more = new Node[m * 2];
                        System.arraycopy(next, 0, more, 0, m);
                        next = more;
                    }
                    next[m++] = x;
                }
            }
            int keep = Math.min(width, m);
            if (m > width) {
                float[] v = new float[m];
                for (int i = 0; i < m; i++) v[i] = next[i].value;
                Arrays.sort(v);
                float cut = v[m - width];
                int q = 0;
                for (int i = 0; i < m && q < width; i++) if (next[i].value >= cut) next[q++] = next[i];
                keep = q;
            }
            now = new Node[keep];
            System.arraycopy(next, 0, now, 0, keep);
        }
        return false;
    }

    private void finish(Node x) {
        int k = 0;
        for (Node i = x; i.parent != null; i = i.parent) k++;
        answer = new int[k];
        for (Node i = x; i.parent != null; i = i.parent) answer[--k] = i.step;
        seen = null;
    }
}
