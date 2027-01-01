package com.renstek.solitaire;

import java.util.Random;

/**
 * Kartlar ve kurallar; Android'den bağımsız. Kart numarası 0-103, her kart tektir: numara % 13 değeri (0 as, 12 papaz) verir.
 * Yığınlar sırayla sütunlar, toplama yerleri, sonra Klondike'ta deste ve açılanlar, Spider'da deste, FreeCell'de boş hücreler.
 */
final class Board {
    static final int KLONDIKE1 = 0, KLONDIKE3 = 1, SPIDER1 = 2, SPIDER2 = 3, SPIDER4 = 4, FREECELL = 5, VARIANTS = 6;
    static final int KLONDIKE = 0, SPIDER = 1, CELLS = 2;
    static final int SPADE = 0, HEART = 1, DIAMOND = 2, CLUB = 3;
    /** Tek kart taşımasının kodundaki bayraklar: sıra ters döner, altındaki kart açılır, hamlenin ilki. */
    static final int REVERSED = 1 << 17, FLIPPED = 1 << 18, FIRST = 1 << 19;

    final int variant, kind, cols, found, founds, stock, waste, cell, piles, cards;
    final byte[][] c;
    final int[] n, down;
    /** Son hamlenin taşımaları. */
    final int[] ops = new int[16];
    int opCount;

    Board(int variant) {
        this.variant = variant;
        kind = variant < 2 ? KLONDIKE : variant < 5 ? SPIDER : CELLS;
        cols = kind == KLONDIKE ? 7 : kind == SPIDER ? 10 : 8;
        founds = kind == SPIDER ? 8 : 4;
        found = cols;
        stock = kind == CELLS ? -1 : found + founds;
        waste = kind == KLONDIKE ? stock + 1 : -1;
        cell = kind == CELLS ? found + founds : -1;
        piles = kind == KLONDIKE ? 13 : kind == SPIDER ? 19 : 16;
        cards = kind == SPIDER ? 104 : 52;
        c = new byte[piles][];
        for (int i = 0; i < piles; i++) c[i] = new byte[i < cols || i == stock || i == waste ? cards : 13];
        n = new int[piles];
        down = new int[piles];
    }

    /** Numarası aynı olan deste her telefonda aynı dağıtılır. */
    void deal(int seed) {
        byte[] d = new byte[cards];
        for (int i = 0; i < cards; i++) d[i] = (byte) i;
        Random r = new Random(seed * 1000003L + variant * 7919L + 17);
        for (int i = cards - 1; i > 0; i--) {
            int j = r.nextInt(i + 1);
            byte t = d[i];
            d[i] = d[j];
            d[j] = t;
        }
        for (int i = 0; i < piles; i++) n[i] = down[i] = 0;
        int k = 0;
        if (kind == KLONDIKE) for (int i = 0; i < 7; i++) {
            for (int j = 0; j <= i; j++) c[i][n[i]++] = d[k++];
            down[i] = i;
        }
        else for (int m = kind == SPIDER ? 54 : 52; k < m; k++) c[k % cols][n[k % cols]++] = d[k];
        if (kind == SPIDER) for (int i = 0; i < 10; i++) down[i] = n[i] - 1;
        while (k < cards) c[stock][n[stock]++] = d[k++];
    }

    static int rank(int card) {
        return card % 13;
    }

    int suit(int card) {
        int s = card / 13;
        return kind != SPIDER ? s : variant == SPIDER1 ? 0 : variant == SPIDER2 ? s & 1 : s & 3;
    }

    static boolean red(int suit) {
        return suit == HEART || suit == DIAMOND;
    }

    int top(int pile) {
        return n[pile] == 0 ? -1 : c[pile][n[pile] - 1];
    }

    boolean column(int p) {
        return p < cols;
    }

    boolean foundation(int p) {
        return p >= found && p < found + founds;
    }

    boolean freeCell(int p) {
        return cell >= 0 && p >= cell;
    }

    boolean up(int pile, int i) {
        return pile != stock && (pile >= cols || i >= down[pile]);
    }

    /** Alttaki kartın üstüne sütunda konabilir mi? */
    private boolean fits(int card, int under) {
        return rank(under) == rank(card) + 1 && (kind == SPIDER || red(suit(under)) != red(suit(card)));
    }

    /** Sütunun üstünden birlikte taşınabilecek en uzun sıra. */
    int run(int p) {
        if (n[p] == 0) return 0;
        if (p >= cols) return 1;
        int k = 1;
        while (k < n[p] - down[p]) {
            int a = c[p][n[p] - k], b = c[p][n[p] - k - 1];
            if (!fits(a, b) || kind == SPIDER && suit(a) != suit(b)) break;
            k++;
        }
        return k;
    }

    /** FreeCell'de boş yerlerin yettiği kart sayısı. */
    int room(int to) {
        int free = 1, empty = 0;
        for (int i = cell; i < piles; i++) if (n[i] == 0) free++;
        for (int i = 0; i < cols; i++) if (n[i] == 0 && i != to) empty++;
        return free << empty;
    }

    boolean can(int from, int k, int to) {
        if (from == to || from == stock || to == stock || to == waste || k < 1 || n[from] < k) return false;
        if (foundation(from) && kind == SPIDER) return false;
        if (k > 1 && run(from) < k) return false;
        int card = c[from][n[from] - k];
        if (column(from) && !up(from, n[from] - k)) return false;
        if (foundation(to)) return kind != SPIDER && k == 1 && to == found + suit(card) && n[to] == rank(card);
        if (freeCell(to)) return k == 1 && n[to] == 0;
        if (kind == CELLS && k > 1 && k > room(to)) return false;
        if (n[to] == 0) return kind != KLONDIKE || rank(card) == 12;
        return fits(card, top(to));
    }

    /** Kartları taşır, gerekirse alttakini açar; geri alınabilir kodunu döndürür. */
    int shift(int from, int to, int k, boolean reversed) {
        for (int i = 0; i < k; i++) c[to][n[to] + i] = c[from][reversed ? n[from] - 1 - i : n[from] - k + i];
        n[from] -= k;
        n[to] += k;
        int op = from | to << 5 | k << 10 | (reversed ? REVERSED : 0);
        if (from < cols && n[from] > 0 && down[from] == n[from]) {
            down[from]--;
            op |= FLIPPED;
        }
        return op;
    }

    void redo(int op) {
        shift(op & 31, op >> 5 & 31, op >> 10 & 127, (op & REVERSED) != 0);
    }

    void undo(int op) {
        int from = op & 31, to = op >> 5 & 31, k = op >> 10 & 127;
        if ((op & FLIPPED) != 0) down[from]++;
        boolean r = (op & REVERSED) != 0;
        for (int i = 0; i < k; i++) c[from][n[from] + i] = c[to][r ? n[to] - 1 - i : n[to] - k + i];
        n[to] -= k;
        n[from] += k;
    }

    private void note(int op) {
        ops[opCount++] = opCount == 1 ? op | FIRST : op;
    }

    /** Kurala uygunluğu çağıran denetler. Spider'da tamamlanan takım kendiliğinden kalkar. */
    void play(int from, int k, int to) {
        opCount = 0;
        note(shift(from, to, k, false));
        complete(to);
    }

    private void complete(int p) {
        if (kind != SPIDER || p >= cols || n[p] < 13 || rank(top(p)) != 0 || run(p) < 13) return;
        for (int f = found; f < found + 8; f++) if (n[f] == 0) {
            // Papaz üstte görünsün
            note(shift(p, f, 13, true));
            return;
        }
    }

    boolean canDraw() {
        return stock >= 0 && (n[stock] > 0 || waste >= 0 && n[waste] > 0);
    }

    /** Desteden açar ya da dağıtır; Klondike'ta deste bitince açılanları çevirir. */
    void draw() {
        opCount = 0;
        if (kind == SPIDER) {
            for (int i = 0; i < 10 && n[stock] > 0; i++) note(shift(stock, i, 1, false));
            for (int i = 0; i < 10 && opCount < ops.length; i++) complete(i);
        } else if (n[stock] > 0) note(shift(stock, waste, Math.min(n[stock], variant == KLONDIKE3 ? 3 : 1), true));
        else note(shift(waste, stock, n[waste], true));
    }

    int home() {
        int s = 0;
        for (int i = found; i < found + founds; i++) s += n[i];
        return s;
    }

    boolean won() {
        return home() == cards;
    }

    /** Kart artık sütunlarda işe yaramaz, toplamak zarar vermez. */
    boolean safe(int card) {
        int s = suit(card), r = rank(card);
        if (r < 2) return true;
        for (int i = 0; i < 4; i++) if (red(i) != red(s) && n[found + i] < r - 1) return false;
        return true;
    }

    /** Toplama yerine gidebilecek sıradaki yığın; yoksa -1. */
    int collect(boolean all) {
        if (kind == SPIDER) return -1;
        for (int p = 0; p < piles; p++) {
            if (foundation(p) || p == stock || n[p] == 0) continue;
            int card = top(p);
            if (can(p, 1, found + suit(card)) && (all || safe(card))) return p;
        }
        return -1;
    }

    /** Kapalı kart ve deste kalmadı: bütün kartlar sırayla toplanabilir. */
    boolean open() {
        if (kind != KLONDIKE || n[stock] + n[waste] > 0) return false;
        for (int i = 0; i < cols; i++) if (down[i] > 0) return false;
        return true;
    }
}
