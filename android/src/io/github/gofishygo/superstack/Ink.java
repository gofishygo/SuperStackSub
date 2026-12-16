package io.github.gofishygo.superstack;

import android.content.res.AssetManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.fonts.Font;
import android.graphics.fonts.FontFamily;
import android.graphics.fonts.FontStyle;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;

import java.util.HashMap;
import java.util.Map;

/** Fonts and a few drawing helpers. Everything is black on white; MID is only for secondary words. */
final class Ink {
    static final int INK = Color.BLACK, MID = 0xFF444444;
    private static final Map<String, Typeface> FACES = new HashMap<>();
    private static AssetManager assets;

    static void init(AssetManager a) {
        assets = a;
    }

    static boolean everywhere;   // the reading font for every word in the app, not only articles

    /** True when the app's own words are in OpenDyslexic, which needs more room than the others. */
    static boolean wide() {
        return everywhere && font == 2;
    }

    /** Newsreader (serif) or Figtree (sans) at a weight. Body sizes use Newsreader's sturdier small-size cut. */
    static Typeface face(int weight, boolean serif) {
        if (everywhere && font > 0) return Typeface.create(reading(font), weight >= 600 ? Typeface.BOLD : Typeface.NORMAL);
        serif |= everywhere;
        String key = (serif ? "s" : "f") + weight;
        Typeface t = FACES.get(key);
        if (t == null) {
            try {
                t = new Typeface.Builder(assets, serif ? "fonts/Newsreader.ttf" : "fonts/Figtree.ttf")
                        .setFontVariationSettings(serif ? "'wght' " + weight + ", 'opsz' 14" : "'wght' " + weight)
                        .setFallback(serif ? "serif" : "sans-serif").build();
            } catch (Exception e) {
                t = null;
            }
            if (t == null) t = Typeface.create(serif ? Typeface.SERIF : Typeface.SANS_SERIF, weight >= 600 ? Typeface.BOLD : Typeface.NORMAL);
            FACES.put(key, t);
        }
        return t;
    }

    /** The typefaces an article can be set in. Each has its own bold and italic. */
    static final String[] FONTS = {"Newsreader", "Atkinson Hyperlegible", "OpenDyslexic", "Playfair Display"};
    static int font;   // the one chosen in Setup

    static Typeface reading(int which) {
        if (which <= 0 || which >= FONTS.length) return plain();
        Typeface t = FACES.get("r" + which);
        if (t == null) {
            String base = which == 1 ? "fonts/AtkinsonHyperlegible-" : "fonts/OpenDyslexic-", ext = which == 1 ? ".ttf" : ".otf";
            try {
                FontFamily.Builder f = null;
                for (int i = 0; i < 4; i++) {   // weight and slant are stated, not read from the files
                    Font.Builder b = which == 3   // Playfair is two files that hold every weight
                            ? new Font.Builder(assets, i >= 2 ? "fonts/PlayfairDisplay-Italic.ttf" : "fonts/PlayfairDisplay.ttf")
                                    .setFontVariationSettings("'wght' " + (i % 2 == 1 ? 700 : 400))
                            : new Font.Builder(assets, base + new String[]{"Regular", "Bold", "Italic", "BoldItalic"}[i] + ext);
                    Font one = b.setWeight(i % 2 == 1 ? 700 : 400)
                            .setSlant(i >= 2 ? FontStyle.FONT_SLANT_ITALIC : FontStyle.FONT_SLANT_UPRIGHT).build();
                    if (f == null) f = new FontFamily.Builder(one);
                    else f.addFont(one);
                }
                t = new Typeface.CustomFallbackBuilder(f.build()).build();
            } catch (Exception e) {
                t = plain();
            }
            FACES.put("r" + which, t);
        }
        return t;
    }

    private static Typeface plain() {   // Newsreader for articles, whatever the rest of the app is set in
        boolean all = everywhere;
        everywhere = false;
        Typeface t = face(440, true);
        everywhere = all;
        return t;
    }

    /** How wide a word is at a size. */
    float width(String s, float size, int weight) {
        set(size, weight, false, INK);
        return tp.measureText(s);
    }

    final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);

    private void set(float size, int weight, boolean serif, int color) {
        tp.setTypeface(face(weight, serif));
        tp.setTextSize(wide() ? size * 0.84f : size);
        tp.setColor(color);
        tp.setLetterSpacing(0);
    }

    private String cut(String s, float max) {
        if (max <= 0 || tp.measureText(s) <= max) return s;
        int n = tp.breakText(s, true, max - tp.measureText("…"), null);
        return s.substring(0, Math.max(0, n)).trim() + "…";
    }

    /** One line, cut with an ellipsis if it is wider than {@code max}. align: -1 left, 0 centre, 1 right. */
    float text(Canvas c, String s, float x, float base, float size, int weight, boolean serif, int color, int align, float max) {
        set(size, weight, serif, color);
        String cut = cut(s, max);
        float w = tp.measureText(cut, 0, cut.length());
        c.drawText(cut, 0, cut.length(), align < 0 ? x : align == 0 ? x - w / 2 : x - w, base, tp);
        return w;
    }

    /** Small capitals-style label: upper case, letter-spaced. */
    float label(Canvas c, String s, float x, float base, float size, int color, int align, float max) {
        set(size, 700, false, color);
        tp.setLetterSpacing(0.08f);
        String cut = cut(s.toUpperCase(), max);
        float w = tp.measureText(cut, 0, cut.length());
        c.drawText(cut, 0, cut.length(), align < 0 ? x : align == 0 ? x - w / 2 : x - w, base, tp);
        tp.setLetterSpacing(0);
        return w;
    }

    /** A paragraph of up to {@code lines} lines; returns its height. */
    int para(Canvas c, String s, float x, float top, int width, float size, int weight, boolean serif, int color, int lines) {
        set(size, weight, serif, color);
        StaticLayout l = StaticLayout.Builder.obtain(s, 0, s.length(), tp, width).setMaxLines(lines)
                .setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).setLineSpacing(0, 1.08f)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).build();
        c.save();
        c.translate(x, top);
        l.draw(c);
        c.restore();
        return l.getHeight();
    }

    void rule(Canvas c, float x0, float x1, float y, float thick) {
        fill.setColor(INK);
        c.drawRect(x0, y, x1, y + thick, fill);
    }
}
