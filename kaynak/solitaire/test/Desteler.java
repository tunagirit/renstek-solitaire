package com.renstek.solitaire;

import java.io.FileOutputStream;
import java.util.concurrent.atomic.*;

/** Kazanılabilir desteleri bulur: her oyun türü için deste başına bir bit. java ... Desteler <çıktı ya da -> <deste sayısı> [tür] */
public class Desteler {
    static final int[][] WIDTH = {{40, 300, 1500}, {40, 300, 1500}, {20, 100, 400}, {60, 400, 1500}, {150, 800}, {30, 200, 1000}};

    static boolean solve(int v, int seed) {
        Board b = new Board(v);
        b.deal(seed);
        byte[] start = Solver.pack(b);
        for (int w : WIDTH[v]) {
            Solver s = new Solver(v, seed);
            if (!s.solve(start, w, w > 50 ? 4 : 0, 0)) continue;
            // Çözüm oyunun kendi kurallarıyla baştan oynanır
            for (int st : s.answer) {
                for (int i = st & 63; i > 0; i--) { if (!b.canDraw()) throw new AssertionError("deste"); b.draw(); }
                int from = (st >> 6 & 63) - 1;
                if (from < 0) continue;
                if (!b.can(from, st >> 12 & 127, st >> 19)) throw new AssertionError("kural dışı " + v + " " + seed);
                b.play(from, st >> 12 & 127, st >> 19);
            }
            for (int p; (p = b.collect(true)) >= 0; ) b.play(p, 1, b.found + b.suit(b.top(p)));
            if (!b.won()) throw new AssertionError("bitmedi " + v + " " + seed);
            return true;
        }
        return false;
    }

    public static void main(String[] a) throws Exception {
        int n = Integer.parseInt(a[1]), only = a.length > 2 ? Integer.parseInt(a[2]) : -1;
        byte[] out = new byte[n / 8 * Board.VARIANTS];
        for (int v = 0; v < Board.VARIANTS; v++) {
            if (only >= 0 && v != only) continue;
            final int vv = v;
            final boolean[] ok = new boolean[n];
            final AtomicInteger next = new AtomicInteger();
            final AtomicReference<Throwable> bad = new AtomicReference<>();
            long t = System.nanoTime();
            Thread[] th = new Thread[Math.max(1, Runtime.getRuntime().availableProcessors() - 4)];
            for (int i = 0; i < th.length; i++) {
                th[i] = new Thread(() -> {
                    try { for (int s; (s = next.getAndIncrement()) < n; ) ok[s] = solve(vv, s); } catch (Throwable e) { bad.set(e); next.set(n); }
                });
                th[i].start();
            }
            for (Thread x : th) x.join();
            if (bad.get() != null) throw new Error(bad.get());
            int c = 0;
            for (int i = 0; i < n; i++) if (ok[i]) { c++; out[v * (n / 8) + i / 8] |= 1 << i % 8; }
            System.out.printf("tür %d: %d/%d, %.1f sn%n", v, c, n, (System.nanoTime() - t) / 1e9);
        }
        if (!a[0].equals("-")) try (FileOutputStream f = new FileOutputStream(a[0])) { f.write(out); }
    }
}
