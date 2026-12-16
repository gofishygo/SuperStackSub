package io.github.gofishygo.superstack;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.text.Html;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.AlignmentSpan;
import android.text.style.BulletSpan;
import android.text.style.ImageSpan;
import android.text.style.LeadingMarginSpan;
import android.text.style.QuoteSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.text.style.SuperscriptSpan;
import android.text.style.TypefaceSpan;
import android.text.style.URLSpan;

import java.io.File;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Builds the styled text of one article, pictures included, ready to be cut into pages. */
final class Article {
    static final int MAX_PICTURES = 24;
    CharSequence text;
    final Map<String, CharSequence> notes = new HashMap<>();   // footnote number -> its text

    /** Call off the main thread: it reads the post's file and fetches any pictures not yet kept. */
    static Article build(Store store, Post p, int width, int pageHeight) throws Exception {
        String raw = store.html(p);
        String html = Clean.html(raw);
        List<String> srcs = Clean.images(html, MAX_PICTURES);
        final Map<String, Drawable> pics = new HashMap<>();
        ColorMatrix grey = new ColorMatrix();
        grey.setSaturation(0);
        boolean offline = false;   // after one picture can't be reached, the rest aren't waited for
        for (String src : srcs) {
            try {
                File f = store.picture(p, src);
                if (!f.exists() && offline) continue;
                if (!f.exists()) Files.write(f.toPath(), Net.getBytes(src));
                Bitmap b = decode(f, width);
                if (b == null || b.getWidth() < 48) continue;   // tracking pixels and tiny icons
                float s = Math.min(Math.min((float) width / b.getWidth(), pageHeight * 0.55f / b.getHeight()), 2f);
                BitmapDrawable d = new BitmapDrawable(null, b);
                d.setColorFilter(new ColorMatrixColorFilter(grey));
                d.setFilterBitmap(true);
                d.setBounds(0, 0, Math.round(b.getWidth() * s), Math.round(b.getHeight() * s));
                pics.put(src, d);
            } catch (java.io.IOException e) {
                offline = true;
            } catch (Exception ignored) {   // the picture has gone: the article reads fine without it
            }
        }
        html = Clean.keepImages(html, pics.keySet());
        Spanned body = Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY, pics::get, null);

        SpannableStringBuilder t = new SpannableStringBuilder();
        add(t, p.pub.toUpperCase() + "\n", new TypefaceSpan(Ink.face(700, false)), new RelativeSizeSpan(0.62f));
        add(t, p.title + "\n", Ink.font == 0 ? new TypefaceSpan(Ink.face(700, true)) : new StyleSpan(android.graphics.Typeface.BOLD),
                new RelativeSizeSpan(Ink.font == 2 ? 1.5f : 1.85f));   // OpenDyslexic runs wide
        if (!p.subtitle.isEmpty()) add(t, p.subtitle + "\n", new StyleSpan(android.graphics.Typeface.ITALIC), new RelativeSizeSpan(1.12f));
        String by = p.author;
        if (p.date > 0) by += (by.isEmpty() ? "" : "  ·  ") + new SimpleDateFormat("d MMMM yyyy", Locale.getDefault()).format(new Date(p.date));
        by += "  ·  " + p.minutes() + " min";
        add(t, by + "\n\n", new TypefaceSpan(Ink.face(500, false)), new RelativeSizeSpan(0.7f));
        t.append(body);
        tidy(t);
        Article a = new Article();
        a.text = t;
        for (Map.Entry<String, String> n : Clean.notes(raw).entrySet()) {
            SpannableStringBuilder nt = new SpannableStringBuilder(
                    Html.fromHtml(Clean.keepImages(n.getValue(), pics.keySet()), Html.FROM_HTML_MODE_LEGACY, pics::get, null));
            tidy(nt);
            a.notes.put(n.getKey(), nt);
        }
        return a;
    }

    private static void add(SpannableStringBuilder t, String s, Object... spans) {
        int at = t.length();
        t.append(s);
        for (Object o : spans) t.setSpan(o, at, t.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private static Bitmap decode(File f, int width) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), o);
        if (o.outWidth <= 0) return null;
        int sample = 1;
        while (o.outWidth / (sample * 2) >= width) sample *= 2;
        o = new BitmapFactory.Options();
        o.inSampleSize = sample;
        return BitmapFactory.decodeFile(f.getPath(), o);
    }

    /** Evens out the gaps and restyles what Html produced for a black-and-white page. */
    private static void tidy(SpannableStringBuilder t) {
        for (int i = t.length() - 1; i >= 0 && Character.isWhitespace(t.charAt(i)); i--) t.delete(i, i + 1);
        for (int i = t.length() - 3; i >= 0; i--)   // never more than one blank line
            if (t.charAt(i) == '\n' && t.charAt(i + 1) == '\n' && t.charAt(i + 2) == '\n') t.delete(i + 2, i + 3);
        for (int i = 0; i + 1 < t.length(); i++)    // and that blank line is half a line tall
            if (t.charAt(i) == '\n' && t.charAt(i + 1) == '\n')
                t.setSpan(new RelativeSizeSpan(0.45f), i + 1, i + 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        for (QuoteSpan q : t.getSpans(0, t.length(), QuoteSpan.class)) {
            int a = t.getSpanStart(q), b = t.getSpanEnd(q);
            t.removeSpan(q);
            t.setSpan(new QuoteSpan(Ink.INK, 6, 36), a, b, Spanned.SPAN_PARAGRAPH);
        }
        for (BulletSpan q : t.getSpans(0, t.length(), BulletSpan.class)) {
            int a = t.getSpanStart(q), b = t.getSpanEnd(q);
            t.removeSpan(q);
            t.setSpan(new LeadingMarginSpan.Standard(30, 30), a, b, Spanned.SPAN_PARAGRAPH);
            t.setSpan(new BulletSpan(34, Ink.INK, 8), a, b, Spanned.SPAN_PARAGRAPH);
        }
        for (URLSpan u : t.getSpans(0, t.length(), URLSpan.class)) {   // footnote marks sit raised and small
            String url = u.getURL();
            if (url == null || !url.startsWith("#footnote-") || url.startsWith("#footnote-anchor-")) continue;
            int a = t.getSpanStart(u), b = t.getSpanEnd(u);
            t.setSpan(new SuperscriptSpan(), a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            t.setSpan(new RelativeSizeSpan(0.72f), a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        for (ImageSpan im : t.getSpans(0, t.length(), ImageSpan.class)) centre(t, t.getSpanStart(im));
        for (int i = 0; (i = t.toString().indexOf("* * *", i)) >= 0; i += 5) centre(t, i);
    }

    private static void centre(SpannableStringBuilder t, int at) {
        int a = at, b = at;
        while (a > 0 && t.charAt(a - 1) != '\n') a--;
        while (b < t.length() && t.charAt(b) != '\n') b++;
        if (b < t.length()) b++;
        try {
            t.setSpan(new AlignmentSpan.Standard(Layout.Alignment.ALIGN_CENTER), a, b, Spanned.SPAN_PARAGRAPH);
        } catch (Exception ignored) {
        }
    }
}
