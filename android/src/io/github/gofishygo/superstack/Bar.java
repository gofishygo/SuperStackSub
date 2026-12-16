package io.github.gofishygo.superstack;

import android.graphics.Canvas;

/** The row of words along the bottom of a screen that you tap: equal cells, one word each. */
final class Bar {
    static final int H = 150;
    String[] words = {};

    void draw(Canvas c, Ink k, int w, int h) {
        k.fill.setColor(0xFFFFFFFF);
        c.drawRect(0, h - H, w, h, k.fill);
        k.rule(c, 0, w, h - H, 4);
        float cell = (float) w / words.length;
        float size = 38;   // the words shrink together until the longest fits its cell
        for (String s : words) while (size > 24 && k.width(s, size, 600) > cell - 20) size -= 2;
        for (int i = 0; i < words.length; i++) {
            k.text(c, words[i], cell * i + cell / 2, h - H / 2f + 14, size, 600, false, Ink.INK, 0, cell - 20);
            if (i > 0) k.rule(c, cell * i, cell * i + 2, h - H + 30, H - 60);
        }
    }

    /** Which cell a touch landed in, or -1 if it missed the bar. */
    int hit(float x, float y, int w, int h) {
        if (y < h - H || words.length == 0) return -1;
        return Math.max(0, Math.min(words.length - 1, (int) (x / ((float) w / words.length))));
    }
}
