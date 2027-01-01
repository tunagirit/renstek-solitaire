package com.renstek.solitaire;

import java.util.*;

public class GameTest {
    static void is(boolean ok, String s) { if (!ok) throw new AssertionError(s); }

    /** Hiçbir kart kaybolmaz, çoğalmaz; kapalı kart sayısı tutarlıdır. */
    static void whole(Board b) {
        boolean[] seen = new boolean[b.cards];
        int k = 0;
        for (int p = 0; p < b.piles; p++) {
            for (int i = 0; i < b.n[p]; i++) { int x = b.c[p][i]; is(!seen[x], "çift kart"); seen[x] = true; k++; }
            is(b.down[p] >= 0 && (b.down[p] < b.n[p] || b.n[p] == 0 && b.down[p] == 0), "kapalı " + b.down[p] + "/" + b.n[p]);
        }
        is(k == b.cards, "eksik kart");
    }

    static void set(Board b, int p, int down, int... cards) {
        b.n[p] = cards.length; b.down[p] = down;
        for (int i = 0; i < cards.length; i++) b.c[p][i] = (byte) cards[i];
    }

    static int card(int suit, int rank) { return suit * 13 + rank - 1; }

    public static void main(String[] a) {
        // Rastgele oyunlar: her hamle geri ve ileri alınır, kayıt aynı yere döner
        for (int v = 0; v < 6; v++) for (int seed = 0; seed < 150; seed++) {
            Game g = new Game(v, seed);
            Random r = new Random(seed);
            byte[] first = Solver.pack(g.board);
            whole(g.board);
            for (int m = 0; m < 120 && !g.done; m++) {
                byte[] was = Solver.pack(g.board);
                int score = g.score();
                boolean moved = false;
                for (int t = 0; t < 200 && !moved; t++) moved = r.nextInt(12) == 0 ? g.draw() : g.play(r.nextInt(g.board.piles), 1 + r.nextInt(4) * r.nextInt(2), r.nextInt(g.board.piles));
                if (!moved) { int s = g.simple(); is(s == -1 || (s >> 6 & 63) == 0 || g.board.can((s >> 6 & 63) - 1, s >> 12 & 127, s >> 19), "ipucu kural dışı"); break; }
                whole(g.board);
                byte[] now = Solver.pack(g.board);
                g.undo();
                is(Arrays.equals(was, Solver.pack(g.board)) && g.score() == score, "geri al");
                g.redo();
                is(Arrays.equals(now, Solver.pack(g.board)), "ileri al");
                int s = g.simple();
                if (s >= 0 && (s >> 6 & 63) > 0) is(g.board.can((s >> 6 & 63) - 1, s >> 12 & 127, s >> 19), "ipucu kural dışı");
                if (g.stuck()) is(s < 0 || v < 2, "bitti denen yerde hamle var " + v);
            }
            if (g.canUndo()) g.undo();
            Game h = Game.load(g.save());
            is(h != null && h.save().equals(g.save()) && Arrays.equals(Solver.pack(h.board), Solver.pack(g.board)) && h.canRedo() == g.canRedo(), "kayıt");
            g.restart();
            is(Arrays.equals(first, Solver.pack(g.board)) && g.moves() == 0, "yeniden başlat");
        }
        for (String s : new String[] {"", "x", "1 9 1 - 0 0 0 0", "1 0 1 - 0 0 0 5", "1 0 1 - 0 0 0 1 99999999", "2 0 1 - 0 0 0 0"}) is(Game.load(s) == null, "bozuk kayıt: " + s);

        // Klondike
        Board b = new Board(Board.KLONDIKE3);
        set(b, 0, 0, card(0, 13), card(1, 12));
        set(b, 1, 1, card(3, 2), card(0, 11), card(2, 10));
        set(b, 2, 0);
        set(b, 3, 0, card(1, 1));
        is(b.can(1, 2, 0), "sıra taşınır"); is(!b.can(1, 1, 0), "J'siz 10, Q üstüne gitmez"); is(!b.can(1, 2, 2), "boş sütuna yalnızca papaz");
        is(b.can(0, 2, 2), "papaz boşa"); is(b.can(3, 1, b.found + 1) && !b.can(3, 1, b.found), "as kendi yerine");
        is(!b.can(1, 3, 2), "kapalı kart taşınmaz");
        b.play(1, 2, 0); is(b.down[1] == 0 && b.n[0] == 4, "alttaki açılır");
        set(b, b.stock, 0, 20, 21, 22, 23);
        b.draw(); is(b.n[b.waste] == 3 && b.top(b.waste) == 21, "üç kart");
        b.draw(); is(b.top(b.waste) == 20, "kalan kart");
        b.draw(); is(b.n[b.stock] == 4 && b.top(b.stock) == 23 && b.n[b.waste] == 0, "deste aynı sırayla döner");

        // Spider: tamamlanan takım kalkar, altındaki açılır, tek geri al hepsini döndürür
        Board s = new Board(Board.SPIDER4);
        int[] k = new int[13]; k[0] = 60; for (int i = 1; i < 13; i++) k[i] = card(0, 14 - i);
        set(s, 0, 1, k); set(s, 1, 0, card(0, 1)); set(s, 2, 0, card(1, 9), card(0, 8)); set(s, 3, 0, card(3, 10));
        is(!s.can(2, 2, 3), "karışık takım birlikte taşınmaz"); is(s.can(2, 1, 4) && s.can(1, 1, 0), "tek kart");
        s.play(1, 1, 0);
        is(s.n[s.found] == 13 && s.n[0] == 1 && s.down[0] == 0 && Board.rank(s.top(s.found)) == 12 && s.opCount == 2, "takım kalkar");

        // FreeCell: boş yer kadar kart
        Board f = new Board(Board.FREECELL);
        set(f, 0, 0, card(0, 9), card(1, 8), card(0, 7), card(1, 6), card(0, 5)); set(f, 1, 0, card(1, 10));
        for (int i = 2; i < 8; i++) set(f, i, 0, card(3, i));
        is(f.can(0, 5, 1), "dört boş hücreyle beş kart");
        f.n[f.cell] = 1; f.c[f.cell][0] = (byte) card(2, 13);
        is(!f.can(0, 5, 1), "üç boş hücreyle beş kart olmaz"); f.n[2] = 0; is(f.can(0, 5, 1), "boş sütun iki katına çıkarır"); is(!f.can(0, 5, 2), "boş sütuna giderken o sütun sayılmaz");

        // Paketteki desteler gerçekten çözülür
        if (a.length > 0) try {
            byte[] d = java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(a[0]));
            int per = d.length / 6;
            for (int v = 0; v < 6; v++) { int c = 0, ok = 0; for (int i = 0; i < per * 8; i++) if ((d[v * per + i / 8] >> i % 8 & 1) != 0) { c++; if (i % 97 == 0) { is(Desteler.solve(v, i), "çözülmeyen deste " + v + " " + i); ok++; } } System.out.println("tür " + v + ": " + c + " deste, " + ok + " tanesi yeniden çözüldü"); is(c > per * 4, "az deste"); }
        } catch (java.io.IOException e) { throw new Error(e); }
        System.out.println("solitaire kuralları temiz");
    }
}
