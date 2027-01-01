package com.renstek.solitaire;

import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import java.util.HashMap;

/** Kartların çizimi: 12 ön yüz, 12 arka desen. Her kart bir kez çizilip resim olarak saklanır. */
final class Cards {
    static final int KARO = 0, CLASSIC = 1, CONTRAST = 2, LARGE = 3, FOUR = 4, OUTLINE = 5, PASTEL = 6, PIXEL = 7, ELEGANT = 8, TWIN = 9, NIGHT = 10, BAND = 11;
    static final int BACK = 99;
    private static final String[] RANK = {"A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K"};
    private static final int RED = 0xFFCF1F2E, BLACK = 0xFF1B1B1D, WHITE = 0xFFFFFFFF;
    /** Maça, kupa, karo, sinek; 24 birimlik kutuda. */
    static final Path[] SUIT = {App.path("M 12 1.5 C 16 6 22 9.5 22 14 C 21.96 16.06 20.64 17.87 18.7 18.54 C 16.75 19.21 14.6 18.6 13.3 17 L 15.5 22.5 L 8.5 22.5 L 10.7 17 C 9.4 18.6 7.25 19.21 5.3 18.54 C 3.36 17.87 2.04 16.06 2 14 C 2 9.5 8 6 12 1.5 Z"),
            App.path("M 12 21.5 C 5 16 1.5 12.5 1.5 8 C 1.4 5.37 3.16 3.04 5.72 2.43 C 8.28 1.82 10.91 3.11 12 5.5 C 13.09 3.11 15.72 1.82 18.28 2.43 C 20.84 3.04 22.6 5.37 22.5 8 C 22.5 12.5 19 16 12 21.5 Z"),
            App.path("M 12 1.5 L 20.5 12 L 12 22.5 L 3.5 12 Z"),
            App.path("M 12 1.5 C 13.78 1.51 15.42 2.47 16.31 4.01 C 17.19 5.56 17.19 7.46 16.3 9 C 18.71 8.54 21.1 9.9 21.93 12.21 C 22.77 14.52 21.8 17.09 19.66 18.28 C 17.51 19.48 14.82 18.93 13.3 17 L 15.5 22.5 L 8.5 22.5 L 10.7 17 C 9.18 18.93 6.49 19.48 4.34 18.28 C 2.2 17.09 1.23 14.52 2.07 12.21 C 2.9 9.9 5.29 8.54 7.7 9 C 6.81 7.46 6.81 5.56 7.69 4.01 C 8.58 2.47 10.22 1.51 12 1.5 Z")};
    private static final String[][] PIXELS = {{"...X...", "..XXX..", ".XXXXX.", "XXXXXXX", "XX.X.XX", "...X...", "..XXX.."}, {".XX.XX.", "XXXXXXX", "XXXXXXX", "XXXXXXX", ".XXXXX.", "..XXX..", "...X..."},
            {"...X...", "..XXX..", ".XXXXX.", "XXXXXXX", ".XXXXX.", "..XXX..", "...X..."}, {"..XXX..", "..XXX..", "XX.X.XX", "XXXXXXX", "XX.X.XX", "...X...", "..XXX.."}};
    // Klasik kartta işaretlerin yüksekliği: iki yandakiler ve ortadakiler
    private static final float[][] SIDES = {{}, {}, {}, {}, {.24f, .76f}, {.24f, .76f}, {.24f, .5f, .76f}, {.24f, .5f, .76f}, {.24f, .5f, .76f}, {.2f, .4f, .6f, .8f}, {.2f, .4f, .6f, .8f}};
    private static final float[][] MIDDLE = {{}, {}, {.24f, .76f}, {.24f, .5f, .76f}, {}, {.5f}, {}, {.37f}, {.37f, .63f}, {.5f}, {.3f, .7f}};
    private static final int[] PASTEL_BACK = {0xFFDFE3F3, 0xFFFBDCE0, 0xFFFFE6CC, 0xFFD9EEDF}, PASTEL_INK = {0xFF2E3A66, 0xFFB3203A, 0xFFB2480F, 0xFF1F5B37}, FOUR_INK = {BLACK, RED, 0xFF1F6FD0, 0xFF22803F};

    private final AssetManager assets;
    private final Typeface bold, name;
    private Typeface pixel, elegant;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Rect bounds = new Rect();
    private final Matrix matrix = new Matrix();
    private final Path scaled = new Path();
    private final HashMap made = new HashMap();
    private String look = "";
    private int size;
    private Canvas g;

    // Görünüm
    int front, back, accent, tile, ink, red, table;
    boolean dark, darkTable;

    Cards(AssetManager a, Typeface bold, Typeface name) {
        assets = a;
        this.bold = bold;
        this.name = name;
    }

    /** Görünüm ya da boy değiştiyse saklananları bırakır. */
    void fresh() {
        String s = accent + "," + tile + "," + ink + "," + red + "," + table;
        if (s.equals(look) && size < 9000000) return;
        look = s;
        size = 0;
        made.clear();
        hand[52] = null;
    }

    /** Ekran boyu değişince eskiler yer tutmasın. */
    void forget() {
        look = "";
    }

    // Oyundaki kartlar; her karede metinle aranmasın
    private final Bitmap[] hand = new Bitmap[53];
    private int handWidth, handFront, handBack;

    /** Her karenin başında. */
    void begin(int w) {
        fresh();
        if (w == handWidth && handFront == front && handBack == back && hand[52] != null) return;
        handWidth = w;
        handFront = front;
        handBack = back;
        for (int i = 0; i < 53; i++) hand[i] = null;
        hand[52] = get(BACK, back, w, height(w));
    }

    static int height(int w) {
        return Math.round(w * 1.435f);
    }

    /** Oyundaki kart: takım * 13 + değer, 52 arka yüz. */
    Bitmap held(int kind) {
        if (hand[kind] == null) hand[kind] = get(kind, front, handWidth, height(handWidth));
        return hand[kind];
    }

    /** kind: takım * 13 + değer ya da BACK. */
    Bitmap get(int kind, int style, int w, int h) {
        String key = kind + " " + style + " " + w;
        Bitmap b = (Bitmap) made.get(key);
        if (b != null) return b;
        b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        size += w * h;
        g = new Canvas(b);
        if (kind == BACK) back(style, w, h);
        else front(style, kind / 13, kind % 13, w, h);
        made.put(key, b);
        return b;
    }

    private void fill(int c) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(c);
    }

    private void box(float l, float t, float r, float b, float rad, int c) {
        fill(c);
        rect.set(l, t, r, b);
        g.drawRoundRect(rect, rad, rad, p);
    }

    private void line(float w, int c) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(w);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(c);
    }

    private void frame(float l, float t, float r, float b, float rad, float w, int c) {
        line(w, c);
        rect.set(l, t, r, b);
        g.drawRoundRect(rect, rad, rad, p);
        p.setStyle(Paint.Style.FILL);
    }

    private static int alpha(int c, float a) {
        return c & 0xFFFFFF | (int) (a * 255) << 24;
    }

    /** İnce kenarlı boş kart. */
    private void blank(float w, float h, float r, int c, int edge) {
        float e = Math.max(1, w * .022f);
        box(0, 0, w, h, r, edge);
        box(e, e, w - e, h - e, r - e * .6f, c);
    }

    private void pip(int s, float x, float y, float z, int c, float stroke) {
        matrix.setScale(z / 24, z / 24);
        matrix.postTranslate(x - z / 2, y - z / 2);
        SUIT[s].transform(matrix, scaled);
        if (stroke > 0) line(stroke, c);
        else fill(c);
        g.drawPath(scaled, p);
        p.setStyle(Paint.Style.FILL);
    }

    private void pixels(int s, float x, float y, float z, int c) {
        // Kareler arasında çizgi kalmasın
        float u = Math.max(1, Math.round(z / 7));
        x = Math.round(x - u * 3.5f);
        y = Math.round(y - u * 3.5f);
        fill(c);
        for (int i = 0; i < 7; i++) for (int j = 0; j < 7; j++)
            if (PIXELS[s][i].charAt(j) == 'X') g.drawRect(x + j * u, y + i * u, x + j * u + u, y + i * u + u, p);
    }

    /** Yazıyı y'ye dikey ortalar; z büyük harf yüksekliğine göre değil yazı boyudur. align: 0 sol, 1 orta. */
    private void text(String s, float x, float y, float z, int c, Typeface f, int align) {
        fill(c);
        p.setTypeface(f);
        p.setTextSize(z);
        p.getTextBounds("0", 0, 1, bounds);
        if (align == 1) x -= p.measureText(s) / 2;
        g.drawText(s, x, y - (bounds.top + bounds.bottom) / 2f, p);
    }

    private void corner(int s, int r, float w, int c, float z, float z10, float mark) {
        text(RANK[r], w * .1f, w * .28f, w * (r == 9 ? z10 : z), c, bold, 0);
        if (mark > 0) pip(s, w * .77f, w * .27f, w * mark, c, 0);
    }

    private Typeface face(boolean px) {
        if (px) return pixel != null ? pixel : (pixel = Typeface.createFromAsset(assets, "piksel.ttf"));
        return elegant != null ? elegant : (elegant = Typeface.createFromAsset(assets, "zarif.ttf"));
    }

    private void front(int k, int s, int r, float w, float h) {
        boolean rd = Board.red(s);
        float R = w * .15f, m = w / 2;
        int edge = App.mix(table, darkTable ? 0xFF000000 : 0xFF50505A, darkTable ? .35f : .14f), c = rd ? red : BLACK;
        if (k == KARO) {
            c = rd ? !dark ? red : red == RED ? 0xFFFF6B73 : App.mix(red, WHITE, .36f) : ink;
            blank(w, h, R, tile, edge);
            corner(s, r, w, c, .48f, .39f, .3f);
            pip(s, m, h * .68f, w * .56f, c, 0);
        } else if (k == CLASSIC) {
            blank(w, h, R * .8f, 0xFFFFFDF8, edge);
            for (int i = 0; i < 2; i++) {
                text(RANK[r], w * .18f, w * .2f, w * (r == 9 ? .28f : .33f), c, bold, 1);
                pip(s, w * .18f, w * .47f, w * .22f, c, 0);
                g.rotate(180, m, h / 2);
            }
            if (r == 0) pip(s, m, h / 2, w * .44f, c, 0);
            else if (r < 10) {
                float[] a = SIDES[r + 1], b = MIDDLE[r + 1];
                for (int i = 0; i < a.length; i++) {
                    pip(s, w * .39f, h * a[i], w * .19f, c, 0);
                    pip(s, w * .63f, h * a[i], w * .19f, c, 0);
                }
                for (int i = 0; i < b.length; i++) pip(s, w * .51f, h * b[i], w * .19f, c, 0);
            } else {
                box(w * .33f, h * .16f, w * .67f, h * .84f, w * .05f, rd ? 0xFFF9DFDC : 0xFFE4E4E8);
                text(RANK[r], m, h * .38f, w * .36f, c, name, 1);
                pip(s, m, h * .66f, w * .25f, c, 0);
            }
        } else if (k == CONTRAST) {
            c = rd ? red : WHITE;
            blank(w, h, R, rd ? WHITE : darkTable ? 0xFF4A4C58 : 0xFF26272C, edge);
            corner(s, r, w, c, .48f, .39f, .3f);
            pip(s, w * .54f, h * .7f, w * .74f, c, 0);
        } else if (k == LARGE) {
            blank(w, h, R, WHITE, edge);
            corner(s, r, w, c, .54f, .44f, .27f);
            text(RANK[r], m, h * .69f, w * (r == 9 ? .74f : .98f), c, bold, 1);
        } else if (k == FOUR) {
            c = s == Board.HEART ? red : FOUR_INK[s];
            blank(w, h, R, WHITE, edge);
            corner(s, r, w, c, .48f, .39f, .3f);
            pip(s, m, h * .68f, w * .56f, c, 0);
        } else if (k == OUTLINE) {
            blank(w, h, R, WHITE, edge);
            corner(s, r, w, c, .48f, .39f, 0);
            pip(s, w * .77f, w * .27f, w * .27f, c, w * .035f);
            pip(s, m, h * .68f, w * .54f, c, w * .045f);
        } else if (k == PASTEL) {
            c = PASTEL_INK[s];
            blank(w, h, R, PASTEL_BACK[s], edge);
            corner(s, r, w, c, .48f, .39f, .3f);
            fill(0xB3FFFFFF);
            g.drawCircle(m, h * .68f, w * .34f, p);
            pip(s, m, h * .68f, w * .42f, c, 0);
        } else if (k == PIXEL) {
            blank(w, h, 0, 0xFFF7F4E8, edge);
            text(RANK[r], w * .1f, w * .28f, w * (r == 9 ? .25f : .36f), c, face(true), 0);
            pixels(s, w * .78f, w * .27f, w * .27f, c);
            pixels(s, m, h * .68f, w * .56f, c);
        } else if (k == ELEGANT) {
            blank(w, h, R * .6f, 0xFFFFFCF3, edge);
            line(Math.max(1, w * .02f), 0xFFC9A24B);
            scaled.reset();
            scaled.moveTo(w * .09f, w * .56f);
            scaled.lineTo(w * .09f, h - w * .09f);
            scaled.lineTo(w * .91f, h - w * .09f);
            scaled.lineTo(w * .91f, w * .56f);
            g.drawPath(scaled, p);
            text(RANK[r], w * .1f, w * .28f, w * (r == 9 ? .46f : .54f), c, face(false), 0);
            pip(s, w * .77f, w * .27f, w * .26f, c, 0);
            pip(s, m, h * .68f, w * .44f, c, 0);
        } else if (k == TWIN) {
            blank(w, h, R, WHITE, edge);
            for (int i = 0; i < 2; i++) {
                corner(s, r, w, c, .44f, .36f, .28f);
                g.rotate(180, m, h / 2);
            }
            line(Math.max(1, w * .025f), alpha(c, .35f));
            g.drawLine(w * .14f, h / 2, w * .86f, h / 2, p);
        } else if (k == NIGHT) {
            c = rd ? App.mix(red, 0xFFFF7A86, .75f) : 0xFF7FD4FF;
            blank(w, h, R, 0xFF14151F, App.mix(0xFF14151F, WHITE, .25f));
            corner(s, r, w, c, .48f, .39f, .3f);
            pip(s, m, h * .68f, w * .54f, c, w * .04f);
            pip(s, m, h * .68f, w * .26f, c, 0);
        } else {
            int band = rd ? red : 0xFF26272C;
            blank(w, h, R, WHITE, edge);
            box(0, 0, w, w * .54f, R, band);
            fill(band);
            g.drawRect(0, w * .3f, w, w * .54f, p);
            corner(s, r, w, WHITE, .48f, .39f, .3f);
            pip(s, m, h * .7f, w * .5f, c, 0);
        }
    }

    private void star(float x, float y, float r, int n, float in, int c) {
        scaled.reset();
        for (int i = 0; i < n * 2; i++) {
            double u = Math.PI * i / n - Math.PI / 2;
            float v = i % 2 == 1 ? r * in : r, a = x + v * (float) Math.cos(u), b = y + v * (float) Math.sin(u);
            if (i == 0) scaled.moveTo(a, b);
            else scaled.lineTo(a, b);
        }
        scaled.close();
        fill(c);
        g.drawPath(scaled, p);
    }

    private void back(int k, float w, float h) {
        float R = w * .15f, m = w / 2, q = h / 2, sw = Math.max(1, w * .035f);
        int c = accent, F = App.lum(c) > 165 ? BLACK : WHITE;
        blank(w, h, k == 1 ? R * .8f : R, c, App.mix(App.mix(c, 0xFF000000, .28f), table, .25f));
        g.save();
        if (k == 4 || k == 5) g.clipRect(w * .12f, w * .12f, w * .88f, h - w * .12f);
        if (k == 1) {
            frame(w * .12f, w * .12f, w * .88f, h - w * .12f, R * .5f, sw, F);
            for (int i = 0; i < 2; i++) {
                float a = w * (i == 0 ? .3f : .17f);
                scaled.reset();
                scaled.moveTo(m, q - a * 1.35f);
                scaled.lineTo(m + a, q);
                scaled.lineTo(m, q + a * 1.35f);
                scaled.lineTo(m - a, q);
                scaled.close();
                line(sw, F);
                g.drawPath(scaled, p);
            }
        } else if (k == 2) for (int i = 0; i < 5; i++) box(w * .14f, h * (.12f + i * .16f), w * .86f, h * (.22f + i * .16f), w * .05f, alpha(F, .95f - i * .18f));
        else if (k == 4) for (int i = 0; i < 9; i++) {
            float y = h * .1f + i * w * .17f;
            scaled.reset();
            scaled.moveTo(0, y);
            for (int j = 0; j < 8; j++) scaled.quadTo(w * (j + .5f) / 8, y + (j % 2 == 0 ? -1 : 1) * w * .1f, w * (j + 1) / 8, y);
            line(sw * 1.2f, F);
            g.drawPath(scaled, p);
        }
        else if (k == 5) for (int i = -10; i < 7; i++) {
            line(sw * 1.4f, alpha(F, i % 2 == 0 ? .95f : .4f));
            g.drawLine(i * w * .17f, 0, i * w * .17f + h, h, p);
        }
        else if (k == 6) for (int i = 0; i < 3; i++) {
            line(sw * 1.3f, F);
            g.drawCircle(m, q, w * (.12f + i * .11f), p);
        }
        else if (k == 8) {
            star(m, q, w * .3f, 5, .45f, F);
            for (int i = 0; i < 4; i++) star(w * (i % 2 == 0 ? .22f : .78f), h * (i < 2 ? .15f : .85f), w * .08f, 5, .45f, F);
        } else if (k == 9) for (int i = 0; i < 4; i++) pip(i, m + (i % 2 == 0 ? -1 : 1) * w * .19f, q + (i < 2 ? -1 : 1) * w * .22f, w * .3f, F, 0);
        else if (k == 11) {
            star(m, q, w * .38f, 12, .62f, F);
            fill(c);
            g.drawCircle(m, q, w * .17f, p);
            fill(F);
            g.drawCircle(m, q, w * .1f, p);
        } else {
            int n = k == 3 ? 4 : 3;
            float z = w * .76f / n;
            int rows = (int) ((h - w * .24f) / z);
            for (int i = 0; i < rows; i++) for (int j = 0; j < n; j++) {
                float a = w * .12f + (j + .5f) * z, b = q + (i + .5f - rows / 2f) * z;
                boolean odd = (i + j) % 2 == 1;
                if (k == 0) box(a - z * .41f, b - z * .41f, a + z * .41f, b + z * .41f, z * .17f, alpha(F, odd ? .35f : .9f));
                else if (k == 3) {
                    fill(F);
                    g.drawCircle(a, b, z * (odd ? .14f : .3f), p);
                } else if (k == 7) {
                    float d = odd ? -1 : 1;
                    scaled.reset();
                    scaled.moveTo(a - z * .42f, b + d * z * .4f);
                    scaled.lineTo(a + z * .42f, b + d * z * .4f);
                    scaled.lineTo(a, b - d * z * .4f);
                    scaled.close();
                    fill(alpha(F, odd ? .4f : .95f));
                    g.drawPath(scaled, p);
                } else for (int e = -1; e < 2; e++) {
                    line(sw, F);
                    if (odd) g.drawLine(a + e * z * .25f, b - z * .34f, a + e * z * .25f, b + z * .34f, p);
                    else g.drawLine(a - z * .34f, b + e * z * .25f, a + z * .34f, b + e * z * .25f, p);
                }
            }
        }
        g.restore();
        p.setStyle(Paint.Style.FILL);
    }
}
