package com.renstek.solitaire;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import java.io.IOException;
import java.io.InputStream;
import java.util.Calendar;
import java.util.Random;
import java.util.TimeZone;
import renstek.core.Feel;
import renstek.core.Shell;

/** Solitaire'in ekranları (A Karo tasarımı). Kuralları Board ve Game bilir. */
final class App extends Shell {
    static final String VERSION = "0.1.0";
    private static final int TYPES = 10, DAILY = 11, STUCK = 12;
    private static final int VARIANT = 100, DEAL = 101, DAY = 102, RESUME = 103, TOOL = 104, RESTART = 105, CARD = 106, TAB = 107, TRY = 108, ITEM = 109, AGAIN = 110, REPLAY = 111;
    private static final int UNDO = 0, REDO = 1, HINT = 2, COLLECT = 3;
    /** CARD dokunuşunda kart yerine boş deste. */
    private static final int STOCK = 200;
    private static final String[] SLOT = {"oyun.txt", "gunluk0.txt", "gunluk1.txt"};
    private static final int TIMER = 5, LEFTY = 6, AUTO = 7, BLIND = 8;
    private static final String[] SETTING = {"mode", "dark", "language", "sound", "haptic", "timer", "left", "auto", "blind"};
    private static final int[] REWARD = {15, 25, 15, 35, 60, 30};
    private static final int FRONT = 0, REAR = 1, COLOR = 2, TABLE = 3, PARTY = 4;
    private static final String[] GOODS = {"front", "back", "accent", "table", "win"};
    private static final int[] DEAR = {0, 300, 300, 400, 400, 500, 500, 600, 600, 800, 1000, 1500}, FEW = {0, 500, 500, 800, 1000, 1500};
    private static final int[][] PRICE = {DEAR, DEAR, DEAR, FEW, FEW};
    private static final int[] FELT = {0, 0xFF1E5A46, 0xFF1E2A4A, 0xFF5A1F2B, 0xFF6B432A, 0xFFD9C9A8};
    private static final int BADGES = 10;
    private static final float PARTY_TIME = 3.4f;

    private final Path collect = path("M 12 15 L 12 3 M 7 8 L 12 3 L 17 8 M 4 15 L 4 20 L 20 20 L 20 15"), again = path("M 19 3.500 L 19 8 L 14.500 8 M 19 8 C 15 2 4 3 4 12 C 4 21 17 23 20 14"),
            card = path("M 6 3 L 18 3 L 18 21 L 6 21 Z M 12 9 L 14.500 12 L 12 15 L 9.500 12 Z"), pattern = path("M 6 3 L 18 3 L 18 21 L 6 21 Z M 6 9 L 12 3 M 6 15 L 18 3 M 6 21 L 18 9 M 12 21 L 18 15"),
            drop = path("M 12 3 C 16 8 19 11 19 15 C 19 24 5 24 5 15 C 5 11 8 8 12 3 Z"), desk = path("M 3 6 L 21 6 L 21 18 L 3 18 Z M 3 14 L 21 14"),
            spark = path("M 12 3 L 12 7 M 12 17 L 12 21 M 3 12 L 7 12 M 17 12 L 21 12 M 5.600 5.600 L 8.500 8.500 M 15.500 15.500 L 18.400 18.400 M 18.400 5.600 L 15.500 8.500 M 8.500 15.500 L 5.600 18.400");
    private final Path[] tabs = {card, pattern, drop, desk, spark};

    private final Cards cards;
    private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final int[] worn = new int[5], owned = new int[5];
    private int tab, tried;
    /** Oyun masasının rengi ve üstündeki yazılar. */
    private int felt, onFelt, dimFelt;
    private boolean darkFelt;
    private int plainStrip;

    private final Game[] slots = new Game[3];
    private int slot, variant;
    private Game game;
    private boolean dirty, told;
    private int wonCoins, wonBadges;
    private boolean wonBest;
    /** Kazanma gösterisinin süresi; oynamıyorsa 99. */
    private float party = 99, show = 99;

    // Masanın bu karedeki yeri
    private float cw, ch, step, left, topY, colY, bottom, downStep, upStep;
    // Kartların şimdiki yeri, çıktığı ve gideceği yer, ilerlemesi, beklemesi, açıklığı
    private final float[] cx = new float[104], cy = new float[104], sx = new float[104], sy = new float[104], tx = new float[104], ty = new float[104],
            at = new float[104], wait = new float[104], face = new float[104], shake = new float[104];
    private final boolean[] up = new boolean[104];
    private boolean snap = true;
    private String shape = "";

    // Parmak
    private boolean holding, dragging;
    private int grabPile, grabAt;
    private float downX, downY, fx, fy;

    // İpucu: çözücünün planı ve ondan sonra beklenen konum
    private int[] plan;
    private int planAt, thinking, hintStep = -1;
    private byte[] planState;
    private float hintTime;
    private boolean busy;

    private final Runnable saver = new Runnable() {
        public void run() {
            if (!dirty || game == null) return;
            dirty = false;
            store.later(SLOT[slot], game.save());
        }
    };

    App(Activity a) {
        super(a, "solitaire", VERSION, new int[] {R.raw.dugme, R.raw.kart, R.raw.not, R.raw.hata, R.raw.tamam, R.raw.bitti, R.raw.dagit}, SETTING,
                new int[] {0, 0, 0, 1, 1, 1, 0, 1, 0}, new int[] {3, 2, -1, 0, 0, 0, 0, 0, 5}, new int[] {3, 2, 4});
        cards = new Cards(a.getAssets(), bold, title);
        for (int i = 0; i < 5; i++) {
            worn[i] = store.num(GOODS[i], 0);
            owned[i] = store.num(GOODS[i] + "Own", 1);
        }
        for (int i = 0; i < 3; i++) slots[i] = Game.load(store.load(SLOT[i]));
        variant = store.num("variant", Board.KLONDIKE1);
        slot = store.num("slot", 0);
        style();
    }

    // --- görünüm ---

    protected int chosen() {
        return ACCENT[worn == null ? 0 : worn[COLOR]];
    }

    protected void style() {
        super.style();
        plainStrip = strip;
        dress(worn[FRONT], worn[REAR], accent, worn[TABLE]);
    }

    private static final int[] BLIND_RED = {0xFFCF1F2E, 0xFFD55E00, 0xFFD55E00, 0xFFC4162A, 0xFF7A7A82};

    private void dress(int front, int rear, int color, int table) {
        felt = table == 0 ? bg : FELT[table];
        darkFelt = table == 0 ? !light : lum(felt) < 128;
        onFelt = darkFelt ? 0xFFF1F1F3 : 0xFF1B1B1D;
        dimFelt = table == 0 ? muted : mix(felt, onFelt, .72f);
        cards.front = front;
        cards.back = rear;
        cards.accent = color;
        cards.tile = tile;
        cards.ink = ink;
        cards.red = BLIND_RED[set[BLIND]];
        cards.table = felt;
        cards.dark = !light;
        cards.darkTable = darkFelt;
        // Renkli masada çubuk masanın koyusudur
        boolean green = screen == GAME && table != 0;
        strip = green ? mix(felt, 0xFF000000, darkFelt ? .3f : .1f) : plainStrip;
        barInk = green ? onFelt : ink;
        bars(screen == GAME ? felt : bg, screen == GAME ? !darkFelt : light);
    }

    protected void shown() {
        dress(worn[FRONT], worn[REAR], accent, worn[TABLE]);
        endHint();
        holding = dragging = false;
        snap = true;
        party = show = 99;
        if (screen == SHOP) tried = worn[tab];
    }

    private static String family(int v) {
        return v < 2 ? "Klondike" : v < 5 ? "Spider" : "FreeCell";
    }

    private String option(int v) {
        return v == Board.FREECELL ? "" : t(v == 0 ? "draw1" : v == 1 ? "draw3" : v == 2 ? "suits1" : v == 3 ? "suits2" : "suits4");
    }

    private String name(int v) {
        return v == Board.FREECELL ? family(v) : family(v) + ", " + option(v);
    }

    private String badge(int i) {
        switch (i) {
            case 1: return t("badgeN", "10", "");
            case 2: return t("badgeN", "50", "");
            case 3: return t("badgeN", "100", "");
            case 5: return t("undo") + ": 0";
            case 6: return t("hint") + ": 0";
            case 7: return name(Board.SPIDER4);
            case 9: return "Klondike < 3:00";
            default: return t("badge" + i);
        }
    }

    // --- oyun akışı ---

    protected boolean ticking() {
        return game != null && !game.done;
    }

    protected int time() {
        return game.time;
    }

    protected void passed(long ms) {
        game.time += ms;
        dirty = true;
    }

    private void changed() {
        dirty = true;
        handler.removeCallbacks(saver);
        handler.postDelayed(saver, 250);
    }

    protected void save() {
        handler.removeCallbacks(saver);
        if (!dirty || game == null) return;
        dirty = false;
        store.save(SLOT[slot], game.save());
    }

    protected void discard() {
        handler.removeCallbacks(saver);
        dirty = false;
        store.save(SLOT[slot], "");
        slots[slot] = game = null;
        show(HOME);
    }

    private int resumable() {
        for (int k = 0; k < 3; k++) {
            int s = (slot + k) % 3;
            if (slots[s] != null && !slots[s].done) return s;
        }
        return -1;
    }

    private void enterGame(int s, Game g, boolean fresh) {
        save();
        stopClock();
        slot = s;
        slots[s] = game = g;
        store.put("slot", s);
        plan = null;
        told = false;
        changed();
        show(GAME);
        if (fresh) deal();
    }

    /** Dağıtma canlandırması: bütün kartlar destenin yerinden çıkar. */
    private void deal() {
        snap = false;
        shape = "";
        feel.play(Feel.DEAL);
        Board b = game.board;
        arrange();
        float x = b.stock >= 0 ? place(b.stock) : (x0 + x1 - cw) / 2, y = b.stock >= 0 ? topY : y1;
        int k = 0;
        for (int i = 0; i < b.cards; i++) {
            cx[i] = sx[i] = x;
            cy[i] = sy[i] = y;
            at[i] = 1;
            tx[i] = x;
            ty[i] = y;
            wait[i] = 0;
            face[i] = b.kind == Board.CELLS ? 1 : 0;
        }
        for (int row = 0; row < 8; row++) for (int p = 0; p < b.cols; p++) if (row < b.n[p]) wait[b.c[p][row]] = .1f + k++ * .016f;
    }

    /** Çözülebildiği bilgisayarda doğrulanmış destelerden birinin numarası. */
    private int solvable(int v, int pick) {
        try {
            InputStream in = activity.getAssets().open("desteler.bin");
            byte[] d = new byte[7500];
            int n = 0;
            for (int r; n < d.length && (r = in.read(d, n, d.length - n)) > 0; ) n += r;
            in.close();
            int per = d.length / Board.VARIANTS, all = per * 8;
            for (int i = 0; i < all; i++) {
                int k = (pick % all + all + i) % all;
                if ((d[v * per + k / 8] >> k % 8 & 1) != 0) return k;
            }
        } catch (IOException e) {
            // Paketin içinden okunur; olmaz
        }
        return 1;
    }

    private void fresh(int v) {
        Game g = new Game(v, solvable(v, new Random().nextInt(10000)));
        store.add("s" + v, 1);
        enterGame(0, g, true);
    }

    /** Günün kaçıncı olduğu; iki günlük deste buna göre seçilir. */
    private static int dayNumber() {
        Calendar c = Calendar.getInstance(), u = Calendar.getInstance(TimeZone.getTimeZone("GMT"));
        u.clear();
        u.set(c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
        return (int) (u.getTime().getTime() / 86400000L);
    }

    private static int daily(int i) {
        int d = dayNumber();
        return i == 0 ? d % 2 : d % 2 == 0 ? Board.FREECELL : Board.SPIDER2;
    }

    private void restart() {
        game.restart();
        plan = null;
        told = false;
        sheet = NONE;
        stopClock();
        endHint();
        changed();
        restartClock();
        deal();
    }

    /** Hamleden sonra: otomatik toplama, sesler, bitiş. */
    private void moved(boolean fromHome, boolean all) {
        Board b = game.board;
        boolean set = false;
        for (int i = 1; i < b.opCount; i++) if (b.foundation(b.ops[i] >> 5 & 31)) set = true;
        int k = 0;
        if (!fromHome && (all || this.set[AUTO] == 1)) {
            for (int p; ; k++) {
                int card = -1, q = b.collect(all || b.open());
                if (q >= 0) card = b.top(q);
                p = game.collect(all || b.open(), !all || k > 0);
                if (p < 0) break;
                wait[card] = (all ? 0 : .1f) + k * .06f;
            }
            if (all && k == 0) return;
        }
        changed();
        if (game.done) {
            win(k);
            return;
        }
        feel.play(set ? Feel.DONE : Feel.PLACE);
        if (!told && game.stuck()) {
            told = true;
            handler.postDelayed(new Runnable() {
                public void run() {
                    if (screen == GAME && sheet == NONE && game != null && !game.done && game.stuck()) open(STUCK);
                }
            }, 700);
        }
    }

    private void win(int late) {
        sync();
        feel.play(Feel.WIN);
        int v = game.variant;
        boolean day = game.day.length() > 0;
        wonCoins = REWARD[v] * (day ? 2 : 1);
        int best = store.num("b" + v, 0);
        wonBest = best == 0 || game.time < best;
        if (wonBest) store.put("b" + v, game.time);
        store.add("w" + v, 1);
        store.add("t" + v, game.time);
        if (day) {
            String last = store.text("lastDay");
            if (!last.equals(game.day) && game.day.equals(today(0))) {
                store.put("streak", last.equals(today(1)) ? store.num("streak", 0) + 1 : 1);
                store.text("lastDay", game.day);
            }
        }
        int all = 0;
        for (int i = 0; i < Board.VARIANTS; i++) all += store.num("w" + i, 0);
        boolean every = wins(0, 2) > 0 && wins(2, 5) > 0 && wins(5, 6) > 0;
        boolean[] got = {all >= 1, all >= 10, all >= 50, all >= 100, every, game.undos == 0, game.hints == 0, v == Board.SPIDER4,
                store.num("streak", 0) >= 7, v < 2 && game.time < 180000};
        int have = store.num("badges", 0);
        wonBadges = 0;
        for (int i = 0; i < BADGES; i++) if (got[i] && (have >> i & 1) == 0) wonBadges |= 1 << i;
        store.put("badges", have | wonBadges);
        wonCoins += 50 * bits(wonBadges);
        store.add("coins", wonCoins);
        dirty = true;
        save();
        restartClock();
        // Son kartlar yerine otursun, sonra gösteri başlasın
        party = -.45f - late * .06f;
    }

    private static int bits(int m) {
        int n = 0;
        for (; m != 0; m &= m - 1) n++;
        return n;
    }

    private int wins(int a, int b) {
        int w = 0;
        for (; a < b; a++) w += store.num("w" + a, 0);
        return w;
    }

    private void tool(int i) {
        if (game.done) return;
        endHint();
        if (i == HINT) hint();
        else if (i == COLLECT) moved(false, true);
        else if (i == UNDO ? game.canUndo() : game.canRedo()) {
            if (i == UNDO) game.undo();
            else game.redo();
            told = false;
            feel.play(Feel.NOTE);
            changed();
            if (game.done) win(0);
        }
    }

    // --- ipucu ---

    /** Çözücünün planı sürüyorsa sıradaki adım, yoksa yeni bir çözüm aranır. */
    private void hint() {
        feel.play(Feel.TICK);
        game.hints++;
        byte[] now = Solver.pack(game.board);
        if (plan != null && planAt < plan.length && java.util.Arrays.equals(now, planState)) {
            showPlan();
            return;
        }
        if (game.board.open()) {
            showHint(game.simple());
            return;
        }
        busy = true;
        final int token = ++thinking;
        final byte[] start = now;
        final int v = game.variant;
        Thread th = new Thread() {
            public void run() {
                final Solver s = new Solver(v, 1);
                boolean ok = s.solve(start, 40, 0, 400) || s.solve(start, 300, 3, 900);
                final int[] found = ok ? s.answer : null;
                handler.post(new Runnable() {
                    public void run() {
                        if (token != thinking) return;
                        busy = false;
                        if (screen != GAME || game == null || game.done || sheet != NONE) return;
                        if (found != null && found.length > 0) {
                            plan = atoms(found);
                            planAt = 0;
                            planState = start;
                            showPlan();
                        } else showHint(game.simple());
                    }
                });
            }
        };
        th.setPriority(Thread.NORM_PRIORITY - 1);
        th.start();
    }

    /** "Üç kez aç, sonra taşı" gibi adımları tek tek hamlelere böler. */
    private static int[] atoms(int[] s) {
        int n = 0;
        for (int i = 0; i < s.length; i++) n += (s[i] & 63) + ((s[i] >> 6 & 63) > 0 ? 1 : 0);
        int[] r = new int[n];
        n = 0;
        for (int i = 0; i < s.length; i++) {
            for (int k = s[i] & 63; k > 0; k--) r[n++] = Solver.step(1, -1, 0, 0);
            if ((s[i] >> 6 & 63) > 0) r[n++] = s[i] & ~63;
        }
        return r;
    }

    private void showPlan() {
        int s = plan[planAt++];
        Board b = new Board(game.variant);
        Solver.unpack(b, planState);
        Solver.perform(b, s);
        planState = Solver.pack(b);
        showHint(s);
    }

    private void showHint(int s) {
        if (s < 0) {
            open(STUCK);
            return;
        }
        hintStep = s;
        hintTime = 0;
        invalidate();
    }

    private void endHint() {
        hintStep = -1;
        thinking++;
        busy = false;
    }

    protected boolean undoStep() {
        if (party < PARTY_TIME) {
            endParty();
            return true;
        }
        if (hintStep < 0) return false;
        endHint();
        return true;
    }

    // --- masanın yerleşimi ---

    private boolean wide;
    private float panel, head, info;

    private void arrange() {
        float w = x1 - x0, h = y1 - y0;
        Board b = game.board;
        // Yatık telefonda yükseklik kartlara kalır, yazılar yana geçer; geniş ekranda hepsi tek satıra sığar
        wide = side;
        boolean small = !wide && h < 500 * dp, lefty = set[LEFTY] == 1;
        head = (small ? 38 : 52) * dp;
        info = w >= 600 * dp ? 0 : (small ? 20 : 28) * dp;
        panel = wide ? Math.max(112 * dp, Math.min(170 * dp, w * .19f)) : 0;
        float l = x0 + (wide && lefty ? panel : 0), r = x1 - (wide && !lefty ? panel : 0), t = y0 + (wide ? 10 * dp : head + info + 4 * dp);
        bottom = y1 - 8 * dp;
        float room = bottom - t;
        cw = Math.min((r - l - 10 * dp) / (b.cols * 1.076f), room * (w < h ? .185f : b.kind == Board.SPIDER ? .165f : .18f));
        // Uzayan sütunlarda rakamlar görünsün diye geniş ekranda kart küçülür
        if (b.kind != Board.KLONDIKE) cw = Math.min(cw, Math.max(56 * dp, room * .135f));
        cw = Math.round(cw);
        ch = Cards.height((int) cw);
        step = Math.min(cw * 1.16f, (r - l - 10 * dp - cw) / (b.cols - 1));
        left = (l + r - step * (b.cols - 1) - cw) / 2;
        topY = t;
        // Destenin altındaki sayı için yer
        colY = topY + ch + (b.kind == Board.CELLS ? .35f : .5f) * cw;
        if (b.kind != Board.CELLS) colY = Math.max(colY, topY + ch + 15 * dp);
        downStep = cw * (b.kind == Board.SPIDER ? .28f : .24f);
        upStep = cw * (b.kind == Board.KLONDIKE ? .65f : .73f);
        String s = left + "," + topY + "," + cw + "," + bottom + "," + step;
        if (!s.equals(shape)) {
            // Ekran döndü ya da katlandı: kartlar yeni yerlerinde belirir
            if (shape.length() > 0) snap = true;
            shape = s;
        }
    }

    /** Yığının sol kenarı. */
    private float place(int p) {
        Board b = game.board;
        int i = p;
        boolean lefty = set[LEFTY] == 1;
        if (p >= b.cols) {
            if (b.kind == Board.CELLS) i = b.freeCell(p) ? p - b.cell : 4 + p - b.found;
            else if (p == b.stock) i = b.cols - 1;
            else if (p == b.waste) i = 5;
            else i = p - b.found;
            if (lefty) i = b.cols - 1 - i;
        }
        return left + i * step;
    }

    /** Kartların gideceği yerleri hesaplar. */
    private void targets() {
        Board b = game.board;
        for (int p = 0; p < b.piles; p++) {
            float x = place(p), y = p < b.cols ? colY : topY;
            int n = b.n[p];
            if (p < b.cols) {
                int d = b.down[p];
                // Uzun sütunda önce kapalı kartlar sıkışır, yetmezse açıklar
                float room = bottom - colY - ch, ups = Math.max(0, n - d - 1) * upStep, low = d == 0 ? downStep : Math.max(downStep * .4f, Math.min(downStep, (room - ups) / d));
                float high = Math.min(upStep, (room - d * low) / Math.max(1, n - d - 1));
                for (int i = 0; i < n; i++) {
                    aim(b.c[p][i], x, y, i >= d);
                    y += i < d ? low : high;
                }
            } else if (p == b.waste) {
                // Açılan son üç kart yelpazelenir; en üstteki hep aynı yerde durur
                float base = set[LEFTY] == 1 ? x : x - cw;
                for (int i = 0; i < n; i++) aim(b.c[p][i], base + Math.max(0, 3 - n + i) * cw * .5f, y, true);
            } else for (int i = 0; i < n; i++) {
                float back = p == b.stock && b.kind == Board.SPIDER ? i / 10 * cw * .16f * (set[LEFTY] == 1 ? 1 : -1) : 0;
                aim(b.c[p][i], x + back, y, p != b.stock);
            }
        }
        snap = false;
    }

    private void aim(int c, float x, float y, boolean open) {
        up[c] = open;
        if (snap) {
            cx[c] = tx[c] = x;
            cy[c] = ty[c] = y;
            at[c] = 1;
            wait[c] = 0;
            face[c] = open ? 1 : 0;
            return;
        }
        if (Math.abs(tx[c] - x) < .5f && Math.abs(ty[c] - y) < .5f) return;
        tx[c] = x;
        ty[c] = y;
        send(c);
    }

    /** Kart bulunduğu yerden hedefine yürür. */
    private void send(int c) {
        sx[c] = cx[c];
        sy[c] = cy[c];
        at[c] = 0;
    }

    private void advance() {
        Board b = game.board;
        for (int c = 0; c < b.cards; c++) {
            if (shake[c] > 0) {
                shake[c] = Math.max(0, shake[c] - dt / .3f);
                more();
            }
            if (wait[c] > 0) {
                wait[c] -= dt;
                more();
                continue;
            }
            if (at[c] < 1) {
                at[c] = run(at[c], .2f);
                float e = ease(at[c]);
                cx[c] = sx[c] + (tx[c] - sx[c]) * e;
                cy[c] = sy[c] + (ty[c] - sy[c]) * e;
            }
            if (face[c] != (up[c] ? 1 : 0)) {
                face[c] = up[c] ? Math.min(1, face[c] + dt / .2f) : Math.max(0, face[c] - dt / .2f);
                more();
            }
        }
    }

    // --- dokunma ---

    protected boolean silent(int id) {
        return id == SWALLOW || id == TOOL || id == CARD || id == ITEM || id == DEAL || id == RESTART;
    }

    private boolean inGame() {
        return screen == GAME && sheet == NONE && game != null;
    }

    public boolean onTouchEvent(MotionEvent e) {
        int a = e.getAction();
        if (!holding) {
            if (a == MotionEvent.ACTION_DOWN && inGame()) {
                if (party < PARTY_TIME) {
                    if (party > .3f) endParty();
                    return true;
                }
                if (!game.done && find(e.getX(), e.getY())) {
                    feel.wake();
                    keys = false;
                    endHint();
                    holding = true;
                    dragging = false;
                    downX = fx = e.getX();
                    downY = fy = e.getY();
                    invalidate();
                    return true;
                }
                endHint();
            }
            return super.onTouchEvent(e);
        }
        if (!inGame()) {
            holding = dragging = false;
            return true;
        }
        Board b = game.board;
        if (a == MotionEvent.ACTION_MOVE || a == MotionEvent.ACTION_UP) {
            fx = e.getX();
            fy = e.getY();
            int k = b.n[grabPile] - grabAt;
            if (!dragging && Math.abs(fx - downX) + Math.abs(fy - downY) > 9 * dp && grabPile != b.stock && k > 0 && b.up(grabPile, grabAt) && b.run(grabPile) >= k
                    && !(b.foundation(grabPile) && b.kind == Board.SPIDER)) dragging = true;
            if (a == MotionEvent.ACTION_UP) {
                holding = false;
                if (dragging) release();
                else tap(grabPile, grabAt);
            }
            invalidate();
        } else if (a == MotionEvent.ACTION_CANCEL) {
            if (dragging) letGo();
            holding = dragging = false;
            invalidate();
        }
        return true;
    }

    /** Dokunulan kart; grabPile ve grabAt'e yazar. Boş deste de dokunulabilir. */
    private boolean find(float x, float y) {
        Board b = game.board;
        float gap = (step - cw) / 2 + 1;
        for (int p = 0; p < b.piles; p++) {
            if (p == b.stock) {
                float l = place(p), slack = b.kind == Board.SPIDER ? cw * .7f : gap;
                if (x < l - slack || x > l + cw + slack || y < topY - 6 * dp || y > topY + ch + 14 * dp) continue;
                grabPile = p;
                grabAt = b.n[p];
                return true;
            }
            for (int i = b.n[p] - 1; i >= 0 && (p < b.cols || p == b.waste && i >= b.n[p] - 3 || i == b.n[p] - 1); i--) {
                int c = b.c[p][i];
                if (x < tx[c] - gap || x > tx[c] + cw + gap || y < ty[c] || y > ty[c] + ch + (i == b.n[p] - 1 ? 10 * dp : 0)) continue;
                grabPile = p;
                // Açılanlarda yalnızca en üstteki oynar
                grabAt = p == b.waste ? b.n[p] - 1 : i;
                return true;
            }
        }
        return false;
    }

    private void tap(int p, int i) {
        Board b = game.board;
        if (p == b.stock) {
            drawStock();
            return;
        }
        if (b.foundation(p)) return;
        int k = b.n[p] - i, to = b.up(p, i) && k <= b.run(p) ? game.target(p, k) : -1;
        if (to < 0) {
            for (int j = i; j < b.n[p]; j++) shake[b.c[p][j]] = 1;
            feel.play(Feel.NOTE);
            return;
        }
        game.play(p, k, to);
        moved(false, false);
    }

    private void drawStock() {
        Board b = game.board;
        if (!b.canDraw()) return;
        boolean deal = b.kind == Board.SPIDER, turn = b.kind == Board.KLONDIKE && b.n[b.stock] == 0;
        game.draw();
        if (deal) for (int i = 0; i < 10; i++) if (b.n[i] > 0) wait[b.top(i)] = i * .035f;
        if (!deal && !turn) for (int i = 1; i <= 3 && i <= b.n[b.waste]; i++) if (game.variant == Board.KLONDIKE3) wait[b.c[b.waste][b.n[b.waste] - i]] = (3 - i) * .05f;
        if (deal) {
            boolean set = b.opCount > 10;
            moved(true, false);
            if (!set && !game.done) feel.play(Feel.DEAL);
        } else moved(true, false);
    }

    /** Sürüklenen kartları en çok örttüğü uygun yığına bırakır. */
    private void release() {
        Board b = game.board;
        int card = b.c[grabPile][grabAt], k = b.n[grabPile] - grabAt, best = -1;
        float x = tx[card] + fx - downX, y = ty[card] + fy - downY, most = cw * ch * .06f;
        for (int p = 0; p < b.piles; p++) {
            if (!b.can(grabPile, k, p)) continue;
            float px = place(p), py = p < b.cols ? colY : topY, pb = p < b.cols ? bottom : topY + ch;
            float w = Math.min(x, px) + cw - Math.max(x, px), h = Math.min(y + ch, pb) - Math.max(y, py);
            if (w > 0 && h > 0 && w * h > most) {
                most = w * h;
                best = p;
            }
        }
        letGo();
        if (best < 0) return;
        boolean home = b.foundation(grabPile);
        game.play(grabPile, k, best);
        moved(home, false);
    }

    private void letGo() {
        dragging = false;
        Board b = game.board;
        for (int i = grabAt; i < b.n[grabPile]; i++) send(b.c[grabPile][i]);
    }

    protected boolean key(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_BACK) return goBack();
        if (!inGame()) return false;
        if (party < PARTY_TIME) {
            endParty();
            return true;
        }
        switch (code) {
            case KeyEvent.KEYCODE_Z: tool(UNDO); return true;
            case KeyEvent.KEYCODE_Y: tool(REDO); return true;
            case KeyEvent.KEYCODE_H: tool(HINT); return true;
            case KeyEvent.KEYCODE_C: tool(COLLECT); return true;
            case KeyEvent.KEYCODE_SPACE:
                endHint();
                if (!game.done && game.board.stock >= 0) drawStock();
                return true;
            default: return false;
        }
    }

    protected void action(int id, int a) {
        switch (id) {
            case VARIANT:
                variant = a;
                store.put("variant", a);
                break;
            case DEAL: fresh(variant); break;
            case DAY: {
                Game g = slots[a + 1];
                String d = today(0);
                int v = daily(a);
                if (g != null && g.day.equals(d)) enterGame(a + 1, g, false);
                else {
                    g = new Game(v, solvable(v, dayNumber() * 7 + 31 * a));
                    g.day = d;
                    store.add("s" + v, 1);
                    enterGame(a + 1, g, true);
                }
                break;
            }
            case RESUME: enterGame(a, slots[a], false); break;
            case TOOL:
                if (sheet == STUCK) closeSheet();
                tool(a);
                break;
            case RESTART: restart(); break;
            case AGAIN:
                show(HOME);
                open(TYPES);
                break;
            case CARD:
                // Yalnızca klavyeden gelir
                if (game.done) break;
                endHint();
                if (a == STOCK) drawStock();
                else for (int p = 0; p < game.board.piles; p++) for (int i = 0; i < game.board.n[p]; i++) if (game.board.c[p][i] == a) {
                    tap(p, i);
                    return;
                }
                break;
            case TAB:
                tab = a;
                tried = worn[a];
                show = 99;
                resetScroll();
                break;
            case TRY: look(a); break;
            case REPLAY: show = 0; break;
            case ITEM: buy(a); break;
        }
    }

    private void look(int i) {
        tried = i;
        if (tab == PARTY) show = 0;
    }

    private void buy(int i) {
        if ((owned[tab] >> i & 1) == 0) {
            int coins = store.num("coins", 0);
            look(i);
            if (coins < PRICE[tab][i]) {
                feel.play(Feel.ERROR);
                return;
            }
            store.put("coins", coins - PRICE[tab][i]);
            owned[tab] |= 1 << i;
            store.put(GOODS[tab] + "Own", owned[tab]);
            feel.play(Feel.DONE);
        } else feel.play(Feel.TICK);
        worn[tab] = i;
        store.put(GOODS[tab], i);
        style();
        look(i);
    }

    // --- çizim ---

    protected void drawScreen(int s) {
        cards.fresh();
        if (s == HOME) home();
        else if (s == GAME) table();
        else if (s == STATS) stats();
        else if (s == SHOP) shop();
        else how();
    }

    /** Kartı ortasından döndürerek ve büyüterek çizer. */
    private void tilted(Bitmap b, float x, float y, float angle, float scale) {
        canvas.save();
        canvas.translate(x, y);
        canvas.rotate(angle);
        canvas.scale(scale, scale);
        canvas.drawBitmap(b, -b.getWidth() / 2f, -b.getHeight() / 2f, pen);
        canvas.restore();
    }

    private void home() {
        float w = x1 - x0, h = y1 - y0;
        boolean wide = w > h * 1.05f;
        float cw = Math.min(420 * dp, (wide ? w / 2 : w) - 40 * dp);
        float mid = wide ? x0 + w * .75f : x0 + w / 2, l = mid - cw / 2, r = mid + cw / 2;
        int res = resumable();
        float bh = Math.min(58 * dp, h * .1f + 14 * dp), step = bh + 10 * dp;
        float bottom = y1, top = bottom - (wide ? Math.max(12 * dp, (h - step * 3) / 2) : 20 * dp) - step * (res >= 0 ? 3 : 2) + 10 * dp;
        float ax = wide ? x0 + w * .27f : mid, ah = wide ? h : top - y0, u = Math.min(Math.min(96 * dp, ah / 3.1f), (wide ? w / 2 : w) / 4.2f);
        float ay = y0 + (ah - u * 2.45f) / 2;
        int[] fan = {Board.SPADE * 13 + 10, Board.HEART * 13 + 11, Board.CLUB * 13 + 12, Board.DIAMOND * 13};
        int z = Math.round(u);
        // Yelpaze ekran aynalansa da düz durur
        canvas.save();
        if (rtl) canvas.scale(-1, 1, ax, 0);
        for (int i = 0; i < 4; i++) {
            canvas.save();
            canvas.rotate(-24 + i * 16, ax, ay + u * 3.3f);
            canvas.drawBitmap(cards.get(fan[i], worn[FRONT], z, Cards.height(z)), ax - z / 2f, ay, pen);
            canvas.restore();
        }
        canvas.restore();
        text("Solitaire", ax, ay + u * 2.2f, Math.min(46 * dp, u * .55f), ink, CENTER, title, wide ? w / 2 - 40 * dp : cw);
        button(l, top, r, top + bh, t("play"), null, SHEET, TYPES, true);
        if (res >= 0) button(l, top + step, r, top + step + bh, t("resume"), (cw < 260 * dp ? "" : family(slots[res].variant) + ", ") + clock(slots[res].time), RESUME, res, false);
        float y = top + step * (res >= 0 ? 2 : 1);
        int n = 0;
        for (int i = 1; i < 3; i++) if (slots[i] != null && slots[i].done && slots[i].day.equals(today(0))) n++;
        button(l, y, r, y + bh, t("daily"), n + "/2", SHEET, DAILY, false);
    }

    private void table() {
        if (game == null) return;
        paint.setColor(felt);
        canvas.drawRect(-getWidth(), 0, 2 * getWidth(), getHeight(), paint);
        arrange();
        cards.begin((int) cw);
        targets();
        advance();
        Board b = game.board;
        header();
        slots(b);
        // Önce duranlar, sonra yürüyenler, en üstte parmaktakiler
        for (int pass = 0; pass < 2; pass++) for (int p = 0; p < b.piles; p++) {
            int from = p < b.cols ? 0 : p == b.waste ? Math.max(0, b.n[p] - 5) : p == b.stock && b.kind == Board.SPIDER ? 0 : Math.max(0, b.n[p] - 2);
            for (int i = pass == 0 ? from : 0; i < b.n[p]; i++) {
                int c = b.c[p][i];
                if (dragging && p == grabPile && i >= grabAt) continue;
                if ((at[c] >= 1 && wait[c] <= 0) == (pass == 0)) piece(c, cx[c], cy[c]);
            }
        }
        if (b.stock >= 0 && b.n[b.stock] > 0)
            text("" + (b.kind == Board.SPIDER ? b.n[b.stock] / 10 : b.n[b.stock]), place(b.stock) + cw / 2, topY + ch + 8 * dp, Math.min(13 * dp, cw * .3f), dimFelt, CENTER, normal, 0);
        if (hintStep >= 0) ghost(b);
        if (dragging) for (int pass = 0; pass < 2; pass++) for (int i = grabAt; i < b.n[grabPile]; i++) {
            int c = b.c[grabPile][i];
            cx[c] = tx[c] + fx - downX;
            cy[c] = ty[c] + fy - downY;
            if (pass == 0) box(cx[c] + 2 * dp, cy[c] + 4 * dp, cx[c] + cw + 2 * dp, cy[c] + ch + 4 * dp, cw * .15f, 0x22000000);
            else {
                piece(c, cx[c], cy[c]);
                frame(cx[c], cy[c], cx[c] + cw, cy[c] + ch, cw * .15f, Math.max(2 * dp, cw * .06f), accent);
            }
        }
        if (party < PARTY_TIME) {
            party += dt;
            more();
            if (party > 0) celebrate(party, x0, y0, x1, y1, cw, worn[PARTY], 52, game.variant);
            if (party >= PARTY_TIME) endParty();
        }
        spots(b);
    }

    private void endParty() {
        party = 99;
        open(WON);
    }

    /** Klavye ve trackball odağı için kartların yerleri; dokunma bunları kullanmaz. */
    private void spots(Board b) {
        for (int p = 0; p < b.piles; p++) {
            if (b.foundation(p)) continue;
            if (p == b.stock) {
                hit(place(p), topY, place(p) + cw, topY + ch, CARD, STOCK, false);
                continue;
            }
            for (int i = p < b.cols ? Math.max(b.down[p], b.n[p] - b.run(p)) : b.n[p] - 1; i >= 0 && i < b.n[p]; i++) {
                int c = b.c[p][i];
                hit(tx[c], ty[c], tx[c] + cw, i + 1 < b.n[p] ? ty[b.c[p][i + 1]] : ty[c] + ch, CARD, c, false);
            }
        }
    }

    private int kind(int c) {
        return game.board.suit(c) * 13 + c % 13;
    }

    private void piece(int c, float x, float y) {
        if (shake[c] > 0) x += Math.sin(shake[c] * 18) * shake[c] * 4 * dp;
        Bitmap b = cards.held(face[c] >= .5f ? kind(c) : 52);
        if (face[c] == 0 || face[c] == 1) {
            canvas.drawBitmap(b, x, y, pen);
            return;
        }
        canvas.save();
        canvas.scale(Math.max(.02f, Math.abs(1 - 2 * face[c])), 1, x + cw / 2, 0);
        canvas.drawBitmap(b, x, y, pen);
        canvas.restore();
    }

    private void slots(Board b) {
        int c = mix(felt, onFelt, .1f), sign = mix(felt, onFelt, .3f);
        for (int p = 0; p < b.piles; p++) {
            if (p == b.waste || b.n[p] > 1 || p == b.stock && b.n[p] > 0) continue;
            float x = place(p), y = p < b.cols ? colY : topY;
            box(x + 1, y + 1, x + cw - 1, y + ch - 1, cw * .14f, c);
            if (b.foundation(p) && b.kind != Board.SPIDER) pip(p - b.found, x + cw / 2, y + ch / 2, cw * .44f, sign);
            if (p == b.stock && b.canDraw()) icon(again, x + cw / 2, y + ch / 2, cw * .5f, dimFelt);
        }
    }

    private final android.graphics.Matrix grow = new android.graphics.Matrix();
    private final Path grown = new Path();

    private void pip(int s, float x, float y, float z, int c) {
        grow.setScale(z / 24, z / 24);
        grow.postTranslate(x - z / 2, y - z / 2);
        Cards.SUIT[s].transform(grow, grown);
        paint.setColor(c);
        canvas.drawPath(grown, paint);
    }

    /** İpucu: oynanacak kartlar ve gideceği yer çerçevelenir, kartların kopyası iki kez yolu gösterir. */
    private void ghost(Board b) {
        float w = Math.max(2.5f * dp, cw * .065f), r = cw * .15f;
        int from = (hintStep >> 6 & 63) - 1, k = hintStep >> 12 & 127, to = hintStep >> 19;
        if (from < 0) {
            float x = place(b.stock);
            frame(x, topY, x + cw, topY + ch, r, w, accent);
            return;
        }
        int first = b.n[from] - k;
        if (first < 0) return;
        int head = b.c[from][first], last = b.top(from);
        frame(tx[head], ty[head], tx[head] + cw, ty[last] + ch, r, w, accent);
        float x = place(to), y = to < b.cols ? colY : topY;
        if (b.n[to] > 0) {
            x = tx[b.top(to)];
            y = ty[b.top(to)];
        }
        frame(x, y, x + cw, y + ch, r, w, accent);
        if (hintTime >= 2) return;
        hintTime += dt / .8f;
        more();
        float u = Math.min(1, hintTime % 1 * 1.5f), e = u * u * (3 - 2 * u);
        if (b.n[to] > 0 && to < b.cols) y += upStep;
        pen.setAlpha(210);
        for (int i = first; i < b.n[from]; i++) {
            int c = b.c[from][i];
            canvas.drawBitmap(cards.held(kind(c)), tx[c] + (x - tx[head]) * e, ty[c] + (y - ty[head]) * e, pen);
        }
        pen.setAlpha(255);
    }

    private void header() {
        boolean lefty = set[LEFTY] == 1;
        sync();
        String score = t("score") + " " + game.score(), moves = t("moves") + " " + game.moves(), time = set[TIMER] == 1 ? clock(game.time) : "";
        if (wide) {
            float l = (lefty ? x0 : x1 - panel) + 14 * dp, r = l + panel - 20 * dp, y = y0 + 30 * dp;
            mirror((l + r) / 2);
            // Yer dar: türün seçeneği alt satıra iner
            text(family(game.variant), l, y, 20 * dp, onFelt, LEFT, bold, r - l);
            String[] s = {option(game.variant), score, moves, time};
            y += 34 * dp;
            for (int i = 0; i < 4; i++) if (s[i].length() > 0) {
                text(s[i], l, y, 15 * dp, i == 0 ? onFelt : dimFelt, LEFT, normal, r - l);
                y += 25 * dp;
            }
            unmirror();
            return;
        }
        // Yazılar ilk ve son sütunla aynı hizada başlar ve biter
        float a = Math.max(x0 + 14 * dp, Math.min(left, x0 + 40 * dp)), z = x0 + x1 - a, y = y0 + head * .56f, size = head > 45 * dp ? 21 * dp : 19 * dp;
        mirror((a + z) / 2);
        if (info == 0) {
            float w = (z - a) * .5f;
            text(name(game.variant), a, y, size, onFelt, LEFT, bold, w);
            text(score + "   " + moves + (time.length() > 0 ? "   " + time : ""), z, y, 16 * dp, dimFelt, RIGHT, normal, w - 16 * dp);
        } else {
            text(name(game.variant), a, y, size, onFelt, LEFT, bold, z - a);
            y = y0 + head + info / 2 - 3 * dp;
            float w = (z - a) / 3 - 6 * dp;
            text(score, a, y, 14 * dp, dimFelt, LEFT, normal, w);
            text(moves, (a + z) / 2, y, 14 * dp, dimFelt, CENTER, normal, w);
            text(time, z, y, 14 * dp, dimFelt, RIGHT, normal, w);
        }
        unmirror();
    }

    protected void tools() {
        boolean on = game != null && !game.done;
        // Spider'da takımlar kendiliğinden toplanır
        boolean gather = game != null && game.board.kind != Board.SPIDER;
        int n = gather ? 6 : 5;
        slot(1, n, undo, game != null && game.canUndo(), false, TOOL, UNDO);
        slot(2, n, redo, on && game.canRedo(), false, TOOL, REDO);
        slot(3, n, bulb, on, busy || hintStep >= 0, TOOL, HINT);
        if (gather) slot(4, n, collect, on && game.board.collect(true) >= 0, false, TOOL, COLLECT);
        slot(n - 1, n, dots, true, false, SHEET, MENU);
    }

    private static float part(float v) {
        return v - (float) Math.floor(v);
    }

    /** Kazanma gösterileri. t: geçen saniye; kartlar verilen alanın içinde uçar. */
    private void celebrate(float t, float l, float top, float r, float b, float w, int style, int n, int v) {
        float W = r - l, H = b - top, mx = (l + r) / 2, my = (top + b) / 2, h = w * 1.435f;
        int z = Math.round(w);
        for (int i = 0; i < n; i++) {
            float x, y, a = 0, s = 1, q = part(i * .618f), p = part(i * .7549f), f = (float) i / n;
            if (style == 0) {
                float u = t - f * 2;
                if (u < 0) continue;
                x = l + w / 2 + (W - w) * (.1f + .8f * (i % 4) / 3) + (i % 2 == 0 ? 1 : -1) * W * (.18f + .5f * q) * u;
                // Yere her değişinde biraz daha az zıplar
                float g = H * 3.2f, high = H - h * 1.2f, d = (float) Math.sqrt(2 * high / g);
                float drop;
                if (u < d) drop = high - g * u * u / 2;
                else {
                    u -= d;
                    float speed = g * d * .74f;
                    while (u > 2 * speed / g && speed > H * .05f) {
                        u -= 2 * speed / g;
                        speed *= .74f;
                    }
                    drop = Math.max(0, speed * u - g * u * u / 2);
                }
                y = b - h / 2 - drop;
            } else if (style == 1) {
                float o = ease(Math.min(1, t / 1.1f)), c = Math.max(0, (t - 2.6f) / .8f);
                a = (f - .5f + .5f / n) * 200 * o * (1 - c);
                double rad = Math.toRadians(a - 90);
                float R = Math.min(W * .42f, H * .3f);
                x = mx + (float) Math.cos(rad) * R * o;
                y = my + R * .5f + (float) Math.sin(rad) * R * o + c * c * H;
            } else if (style == 2) {
                float o = (float) Math.sin(Math.PI * Math.min(1, t / PARTY_TIME));
                double rad = i * .55 + t * 3.4;
                float R = Math.min(W, H) * .48f * (.12f + .88f * f) * o;
                x = mx + (float) Math.cos(rad) * R * Math.min(1.6f, Math.max(1, W / H));
                y = my + (float) Math.sin(rad) * R * Math.min(1.5f, Math.max(1, H / W));
                a = (float) Math.toDegrees(rad) + 90;
                s = .35f + .65f * o;
            } else if (style == 3) {
                float u = (t - p * 1.6f) / (1.1f + q * .6f);
                if (u < 0 || u > 1) continue;
                x = l + W * part(i * .618f + .1f) + (float) Math.sin(t * 2 + i) * w * .3f;
                y = top - h + (H + 2 * h) * u;
                a = (q - .5f) * 260 * u;
            } else if (style == 4) {
                int k = i % 4;
                float u = t - k * .6f, o = Math.min(1, u / 1.15f);
                if (u < 0 || u > 1.35f) continue;
                double rad = (i / 4) * 2 * Math.PI / (n / 4) + k;
                float R = Math.min(W, H) * .42f * ease(o) * (i / 4 % 2 == 0 ? 1 : .6f);
                x = l + W * (k == 0 ? .5f : k == 1 ? .28f : k == 2 ? .72f : .5f) + (float) Math.cos(rad) * R;
                y = top + H * (k == 0 ? .35f : k == 3 ? .5f : .42f) + (float) Math.sin(rad) * R + u * u * H * .12f;
                a = u * 200 * (q - .5f);
                s = u < 1 ? Math.min(1, .3f + u * 3) * .8f : Math.max(.01f, .8f * (1.35f - u) / .35f);
            } else {
                float u = t / PARTY_TIME * 2.1f - f;
                x = l - w + (W + 2 * w) * u;
                if (x < l - w || x > r + w) continue;
                y = my + (float) Math.sin(f * 12 + t * 2.6f) * H * .24f;
                a = (float) Math.cos(f * 12 + t * 2.6f) * 24;
            }
            int suit = v == Board.SPIDER1 ? 0 : v == Board.SPIDER2 ? i % 2 : i % 4;
            tilted(cards.get(suit * 13 + 12 - i / 4 % 13, cards.front, z, Cards.height(z)), x, y, a, s);
        }
    }

    // --- paneller ---

    /** Alçak ekranda türün adı ve seçenekleri aynı satırda durur. */
    private boolean tight(float full) {
        return full < 470 * dp;
    }

    protected float sheetHeight(float full) {
        switch (sheet) {
            case TYPES: return Math.min(full, (tight(full) ? 44 + 3 * 62 + 58 : 44 + 2 * 130 + 82 + 58) * dp);
            case MENU: return 44 * dp + rows(4, full - 44 * dp);
            case DAILY: return 44 * dp + rows(2, full - 44 * dp);
            case STUCK: return 44 * dp + rows(3, full - 44 * dp);
            default: {
                float extra = (166 + 26 * bits(wonBadges)) * dp;
                return extra + rows(2, full - extra);
            }
        }
    }

    protected void drawSheet(float l, float y, float r, float h) {
        float full = y1 - y0 - 60 * dp;
        if (sheet == TYPES) {
            types(l, y, r, h);
            return;
        }
        if (sheet == WON) {
            float extra = (166 + 26 * bits(wonBadges)) * dp, c = (l + r) / 2, bh = row(2, full - extra);
            text(t("won"), c, y + 18 * dp, 30 * dp, ink, CENTER, bold, r - l);
            text(t("score") + " " + game.score() + " · " + t("moves") + " " + game.moves(), c, y + 48 * dp, 15 * dp, muted, CENTER, normal, r - l);
            figures(new String[] {clock(game.time), clock(store.num("b" + game.variant, 0)), "+" + wonCoins}, new String[] {t("time"), t(wonBest ? "newBest" : "best"), t("coins")},
                    2, wonBest ? 1 : -1, l, y + 88 * dp, r);
            float yy = y + 146 * dp;
            for (int i = 0; i < BADGES; i++) if ((wonBadges >> i & 1) != 0) {
                text(t("badgeWon", badge(i), ""), c, yy, 16 * dp, mine, CENTER, normal, r - l);
                yy += 26 * dp;
            }
            y += extra;
            button(l, y, r, y + bh, t("again"), null, AGAIN, 0, true);
            button(l, y + bh + 10 * dp, r, y + 2 * bh + 10 * dp, t("home"), null, GO, HOME, false);
            return;
        }
        heading(t(sheet == MENU ? "menu" : sheet == DAILY ? "daily" : "stuck"), l, y, r);
        y += 44 * dp;
        int n = sheet == MENU ? 4 : sheet == DAILY ? 2 : 3;
        float bh = row(n, full - 44 * dp), step = bh + 10 * dp;
        if (sheet == MENU) {
            button(l, y, r, y + bh, t("again"), "", AGAIN, 0, false);
            button(l, y + step, r, y + step + bh, t("restart"), "", RESTART, 0, false);
            button(l, y + step * 2, r, y + step * 2 + bh, t("how"), "", GO, HOW, false);
            button(l, y + step * 3, r, y + step * 3 + bh, t("delete"), "", SHEET, SURE, false);
        } else if (sheet == STUCK) {
            button(l, y, r, y + bh, t("undo"), null, TOOL, UNDO, true);
            button(l, y + step, r, y + step + bh, t("restart"), null, RESTART, 0, false);
            button(l, y + step * 2, r, y + step * 2 + bh, t("again"), null, AGAIN, 0, false);
        } else for (int i = 0; i < 2; i++, y += step) {
            Game g = slots[i + 1];
            boolean now = g != null && g.day.equals(today(0)), over = now && g.done;
            button(l, y, r, y + bh, name(now ? g.variant : daily(i)), now ? clock(g.time) : "", over ? SWALLOW : DAY, i, false);
            if (over) icon(check, r - 84 * dp, y + bh / 2, 24 * dp, mine);
        }
    }

    private void types(float l, float y, float r, float h) {
        boolean tight = tight(y1 - y0 - 60 * dp);
        // Çok alçak ekranda her şey birlikte küçülür
        float z = tight ? Math.min(1, h / (288 * dp)) : 1, u = dp * z;
        text(t("types"), l + 4 * dp, y + 14 * u, 20 * u, ink, LEFT, bold, r - l);
        y += 44 * u;
        int[][] group = {{0, 1}, {2, 3, 4}, {5}};
        for (int g = 0; g < 3; g++) {
            int[] o = group[g];
            boolean here = false;
            for (int i = 0; i < o.length; i++) if (o[i] == variant) here = true;
            float b = y + (tight ? 54 : g == 2 ? 74 : 122) * u;
            box(l, y, r, b, 16 * u, tile);
            if (g == 2 && here) frame(l, y, r, b, 16 * u, 2.5f * u, accent);
            float cut = tight ? l + (r - l) * .36f : l + 16 * u;
            text(family(o[0]), l + 18 * u, tight ? (y + b) / 2 : y + 26 * u, 19 * u, ink, LEFT, bold, (tight ? cut : r) - l - 30 * u);
            if (!tight) text(t("sub" + g), l + 18 * u, y + 50 * u, 14 * u, muted, LEFT, normal, r - l - 36 * u);
            // FreeCell'in seçeneği yok: karonun kendisi seçilir
            if (g == 2) hit(l, y, r, b, VARIANT, 5, false);
            else for (int i = 0; i < o.length; i++) {
                float w = (r - 16 * u - cut + 8 * u) / o.length, a = cut + w * i, t = tight ? y + 7 * u : y + 70 * u;
                boolean on = o[i] == variant;
                box(a, t, a + w - 8 * u, t + 40 * u, 12 * u, on ? accent : pressed(VARIANT, o[i]) ? mix(bg, ink, .1f) : bg);
                text(option(o[i]), a + (w - 8 * u) / 2, t + 20 * u, 15 * u, on ? onAccent : ink, CENTER, on ? bold : normal, w - 20 * u);
                hit(a - 4 * u, t - 6 * u, a + w - 4 * u, t + 46 * u, VARIANT, o[i], false);
            }
            y = b + 8 * u;
        }
        button(l, y, r, y + 58 * u, t("deal"), null, DEAL, 0, true);
    }

    // --- sayfalar ---

    private void stats() {
        float l = column(520), rr = x0 + x1 - l, y = page(60 * dp), w = rr - l;
        int started = 0;
        for (int v = 0; v < Board.VARIANTS; v++) started += store.num("s" + v, 0);
        String last = store.text("lastDay");
        int streak = last.equals(today(0)) || last.equals(today(1)) ? store.num("streak", 0) : 0;
        box(l, y, rr, y + 84 * dp, 16 * dp, tile);
        figures(new String[] {"" + started, "" + wins(0, 6), "" + streak, "" + store.num("coins", 0)}, new String[] {t("played"), t("solved"), t("streak"), t("coins")}, 3, -1, l, y + 32 * dp, rr);
        y += 96 * dp;
        float rh = 46 * dp;
        box(l, y, rr, y + rh * 7, 16 * dp, tile);
        float[] col = {l + w * .58f, l + w * .775f, rr - 14 * dp};
        String[] head = {t("solved"), t("best"), t("average")};
        for (int i = 0; i < 3; i++) text(head[i], col[i], y + rh / 2, 13 * dp, muted, RIGHT, normal, w * .18f);
        for (int v = 0; v < Board.VARIANTS; v++) {
            float m = y + rh * (v + 1.5f);
            int c = store.num("w" + v, 0);
            rule(l, y + rh * (v + 1), rr);
            text(name(v), l + 16 * dp, m, 16 * dp, ink, LEFT, normal, w * .41f);
            text("" + c, col[0], m, 16 * dp, ink, RIGHT, normal, 0);
            text(c == 0 ? "-" : clock(store.num("b" + v, 0)), col[1], m, 16 * dp, ink, RIGHT, normal, 0);
            text(c == 0 ? "-" : clock(store.num("t" + v, 0) / c), col[2], m, 16 * dp, ink, RIGHT, normal, 0);
        }
        y += rh * 7 + 24 * dp;
        int have = store.num("badges", 0);
        text(t("badges"), l + 4 * dp, y, 20 * dp, ink, LEFT, bold, 0);
        text(bits(have) + "/" + BADGES, rr - 4 * dp, y, 15 * dp, muted, RIGHT, normal, 0);
        y += 20 * dp;
        box(l, y, rr, y + 46 * dp * BADGES, 16 * dp, tile);
        for (int i = 0; i < BADGES; i++, y += 46 * dp) {
            boolean got = (have >> i & 1) != 0;
            float m = y + 23 * dp;
            box(l + 14 * dp, m - 13 * dp, l + 40 * dp, m + 13 * dp, 8 * dp, got ? accent : mix(tile, line, .7f));
            if (got) icon(check, l + 27 * dp, m, 18 * dp, onAccent);
            text(badge(i), l + 54 * dp, m, 17 * dp, got ? ink : muted, LEFT, normal, w - 70 * dp);
        }
        endPage(y, t("stats"));
    }

    /** Denenen görünümle küçük bir masa. */
    private void preview(float l, float t, float r, float b) {
        int front = tab == FRONT ? tried : worn[FRONT], rear = tab == REAR ? tried : worn[REAR], color = tab == COLOR ? ACCENT[tried] : accent, desk = tab == TABLE ? tried : worn[TABLE];
        dress(front, rear, color, desk);
        cards.fresh();
        box(l, t, r, b, 16 * dp, desk == 0 ? mix(bg, tile, .5f) : felt);
        canvas.save();
        canvas.clipRect(l, t, r, b);
        float h = Math.min((b - t) * .72f, (r - l) / 5.6f * 1.435f);
        int z = Math.round(h / 1.435f);
        if (tab == PARTY && show < PARTY_TIME) {
            show += dt;
            more();
            canvas.save();
            if (rtl) canvas.scale(-1, 1, (l + r) / 2, 0);
            celebrate(show, l, t, r, b, h * .3f, tried, 32, 0);
            canvas.restore();
        } else {
            int[] k = {Board.SPADE * 13, Board.HEART * 13 + 11, Board.CLUB * 13 + 6, Board.DIAMOND * 13 + 9};
            float w = z * 1.1f, x = (l + r - w * 5 + w - z) / 2, y = (t + b - Cards.height(z)) / 2;
            canvas.save();
            if (rtl) canvas.scale(-1, 1, (l + r) / 2, 0);
            for (int i = 0; i < 5; i++) canvas.drawBitmap(cards.get(i < 4 ? k[i] : Cards.BACK, i < 4 ? front : rear, z, Cards.height(z)), x + i * w, y, pen);
            canvas.restore();
            if (tab == PARTY) {
                hit(l, t, r, b, REPLAY, 0, false);
            }
        }
        canvas.restore();
    }

    private void shop() {
        float l = column(520), rr = x0 + x1 - l, w = rr - l, ph = 132 * dp;
        // Yer varsa örnek masa yukarıda sabit kalır, liste altında kayar
        boolean stay = y1 - y0 > 520 * dp;
        float top = (stay ? 60 + 52 + 8 : 60) * dp + (stay ? ph : 0), y = page(top);
        int coins = store.num("coins", 0);
        if (!stay) {
            counter(l, y, rr, ph);
            y += ph + 60 * dp;
        }
        y += paragraph(t("earn"), l + 4 * dp, y + 4 * dp, w - 8 * dp, 14 * dp, muted, true) + 14 * dp;
        text(t(GOODS[tab]), l + 4 * dp, y + 10 * dp, 20 * dp, ink, LEFT, bold, w);
        y += 30 * dp;
        float rh = 62 * dp;
        int n = PRICE[tab].length, kept = accent;
        box(l, y, rr, y + rh * n, 16 * dp, tile);
        for (int i = 0; i < n; i++, y += rh) {
            float m = y + rh / 2, ix = l + 36 * dp;
            boolean own = (owned[tab] >> i & 1) != 0, on = worn[tab] == i, can = own || coins >= PRICE[tab][i];
            if (i == tried) box(l + 4 * dp, y + 3 * dp, rr - 4 * dp, y + rh - 3 * dp, 13 * dp, mix(tile, accent, .16f));
            int z = Math.round(33 * dp);
            canvas.save();
            if (rtl) canvas.scale(-1, 1, ix, 0);
            if (tab == FRONT) canvas.drawBitmap(cards.get(Board.HEART * 13 + 11, i, z, Cards.height(z)), ix - z / 2f, m - Cards.height(z) / 2f, pen);
            else if (tab == REAR) canvas.drawBitmap(cards.get(Cards.BACK, i, z, Cards.height(z)), ix - z / 2f, m - Cards.height(z) / 2f, pen);
            else if (tab == PARTY) icon(spark, ix, m, 28 * dp, i == tried ? mine : ink);
            else {
                box(ix - 19 * dp, m - 19 * dp, ix + 19 * dp, m + 19 * dp, 10 * dp, tab == COLOR ? ACCENT[i] : i == 0 ? bg : FELT[i]);
                if (tab == TABLE) frame(ix - 19 * dp, m - 19 * dp, ix + 19 * dp, m + 19 * dp, 10 * dp, dp, line);
            }
            canvas.restore();
            String s = on ? t("inUse") : own ? t("use") : "" + PRICE[tab][i];
            float mark = on || own ? 0 : 12 * dp, bw = Math.min(w * .42f, Math.max(92 * dp, width(s, 15 * dp, normal) + 26 * dp + mark * 2));
            hit(l, y, rr, y + rh, TRY, i, false);
            if (!on) {
                box(rr - 14 * dp - bw, m - 19 * dp, rr - 14 * dp, m + 19 * dp, 12 * dp, can ? own ? bg : kept : mix(tile, line, .5f));
                hit(rr - 18 * dp - bw, y, rr, y + rh, ITEM, i, false);
            }
            if (mark > 0) coin(rr - 14 * dp - bw / 2 - width(s, 15 * dp, normal) / 2, m, 20 * dp, can ? onAccent : muted, can ? accent : tile);
            text(s, rr - 14 * dp - bw / 2 + mark, m, 15 * dp, on ? mine : !can ? muted : own ? ink : onAccent, CENTER, normal, bw - 16 * dp);
            text(t(GOODS[tab] + i), l + 68 * dp, m, 17 * dp, ink, LEFT, normal, w - 92 * dp - bw);
        }
        endPage(y, top, t("shop"));
        String s = "" + coins;
        float cw = text(s, rr - 2 * dp, y0 + 32 * dp, 19 * dp, ink, RIGHT, bold, 0);
        coin(rr - cw - 17 * dp, y0 + 32 * dp, 23 * dp, ORANGE, ON_ORANGE);
        if (stay) counter(l, y0 + 60 * dp, rr, ph);
    }

    /** Örnek masa ve altındaki bölüm düğmeleri. */
    private void counter(float l, float y, float r, float h) {
        preview(l, y, r, y + h);
        dress(worn[FRONT], worn[REAR], accent, worn[TABLE]);
        y += h + 8 * dp;
        float w = (r - l) / 5;
        for (int i = 0; i < 5; i++) {
            if (i == tab) box(l + w * i + dp, y, l + w * (i + 1) - dp, y + 44 * dp, 12 * dp, accent);
            icon(tabs[i], l + w * (i + .5f), y + 22 * dp, 25 * dp, i == tab ? onAccent : ink);
            hit(l + w * i, y, l + w * (i + 1), y + 44 * dp, TAB, i, false);
        }
    }

    private void how() {
        float l = column(520), rr = x0 + x1 - l, y = page(60 * dp), w = rr - l - 32 * dp;
        int mine = variant < 2 ? 0 : variant < 5 ? 1 : 2;
        for (int i = -1; i < 3; i++) {
            // Önce nasıl oynandığı, sonra son oynanan tür, sonra diğerleri
            int k = i <= 0 ? mine : i <= mine ? i - 1 : i;
            String s = t(i < 0 ? "howText" : "rule" + k);
            float h = paragraph(s, 0, 0, w, 16 * dp, 0, false) + 58 * dp;
            box(l, y, rr, y + h, 16 * dp, tile);
            text(i < 0 ? t("howPlay") : k == 0 ? "Klondike" : k == 1 ? "Spider" : "FreeCell", l + 16 * dp, y + 26 * dp, 18 * dp, ink, LEFT, bold, w);
            paragraph(s, l + 16 * dp, y + 44 * dp, w, 16 * dp, ink, true);
            y += h + 10 * dp;
        }
        endPage(y, t("how"));
    }
}
