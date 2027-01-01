package com.renstek.solitaire;

/** Deneme kaydı yazar: tür deste kalan (çözümün sondan kaç adımı oynanmasın; -1 hiç oynanmamış) */
public class Kayit {
    public static void main(String[] a) {
        int v = Integer.parseInt(a[0]), seed = Integer.parseInt(a[1]), left = Integer.parseInt(a[2]);
        Game g = new Game(v, seed);
        Solver s = new Solver(v, 1);
        if (!s.solve(Solver.pack(g.board), 300, 0, 0)) throw new Error("çözülmedi");
        for (int i = 0; left >= 0 && i < s.answer.length - left; i++) {
            for (int k = s.answer[i] & 63; k > 0; k--) g.draw();
            int from = (s.answer[i] >> 6 & 63) - 1;
            if (from >= 0) g.play(from, s.answer[i] >> 12 & 127, s.answer[i] >> 19);
        }
        g.time = 83000;
        System.out.print(g.save());
    }
}
