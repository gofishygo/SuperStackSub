package io.github.gofishygo.superstack;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.text.LineBreaker;
import android.text.Layout;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.style.RelativeSizeSpan;
import android.text.style.URLSpan;
import android.text.TextPaint;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * One article, a page at a time. Tap the right or left third (or swipe) to turn; tap the middle for the menu.
 * Tap a footnote mark to read the note in a panel; tap a link to choose whether to open it.
 */
final class ReaderView extends View {
    interface Listener {
        void back();
        void close();
        void open(Post p);
        Post find(String url);
        boolean browse(String url);
    }

    static final int SIDE = 170, TOP = 170, BOTTOM = 190;
    private final Ink k = new Ink();
    private final Bar bar = new Bar();
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Prefs prefs;
    private final Listener on;
    private Post post;
    private CharSequence text;
    private StaticLayout layout;
    private final List<int[]> pages = new ArrayList<>();   // each: first line, line after the last
    private int page;
    private boolean menu;
    private Map<String, CharSequence> notes;
    // The panel that rises from the foot of the page for a footnote or a link.
    private String sheetTitle;
    private StaticLayout sheetBody;
    private Runnable[] sheetActions;
    private final Bar sheetBar = new Bar();
    private float downX, downY;

    ReaderView(Context c, Prefs p, Listener l) {
        super(c);
        prefs = p;
        on = l;
        setBackgroundColor(0xFFFFFFFF);
        tp.setColor(Ink.INK);
        tp.linkColor = Ink.INK;
    }

    static int textWidth(int viewWidth) {
        return viewWidth - 2 * SIDE;
    }

    static int textHeight(int viewHeight) {
        return viewHeight - TOP - BOTTOM;
    }

    void show(Post p, Article a) {
        post = p;
        text = a.text;
        notes = a.notes;
        menu = false;
        sheetTitle = null;
        paginate(prefs.position(p.id));
        if (!pages.isEmpty() && layout != null && pages.size() == 1) remember();   // a one-page post is finished on sight
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        if (text != null) paginate(prefs.position(post.id));
    }

    /** Lays the whole text out once, then cuts it into pages of whole lines. */
    private void paginate(int offset) {
        pages.clear();
        int w = textWidth(getWidth()), h = textHeight(getHeight());
        if (w <= 0 || h <= 0 || text == null) return;
        float size = Prefs.SIZES[prefs.sizeStep()];
        tp.setTypeface(Ink.face(440, true));
        tp.setTextSize(size);
        layout = StaticLayout.Builder.obtain(text, 0, text.length(), tp, w)
                .setLineSpacing(size * 0.34f, 1f).setIncludePad(false)
                .setBreakStrategy(LineBreaker.BREAK_STRATEGY_HIGH_QUALITY)
                .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NORMAL).build();
        int n = layout.getLineCount(), s = 0;
        while (s < n) {
            while (s < n && blank(s)) s++;   // a page never opens on an empty line
            if (s >= n) break;
            int e = s + 1;
            while (e < n && layout.getLineBottom(e) - layout.getLineTop(s) <= h) e++;
            if (e < n) {   // a heading is never left alone at the foot of a page
                int keep = e;
                while (keep - 1 > s && (heading(keep - 1) || blank(keep - 1))) keep--;
                if (keep > s + 1) e = keep;
            }
            pages.add(new int[]{s, e});
            s = e;
        }
        if (pages.isEmpty()) pages.add(new int[]{0, n});
        page = 0;
        for (int i = 0; i < pages.size(); i++) if (layout.getLineStart(pages.get(i)[0]) <= offset) page = i;
    }

    private boolean heading(int line) {
        if (!(text instanceof Spanned)) return false;
        int a = layout.getLineStart(line);
        for (RelativeSizeSpan r : ((Spanned) text).getSpans(a, a + 1, RelativeSizeSpan.class))
            if (r.getSizeChange() > 1.05f) return true;
        return false;
    }

    private boolean blank(int line) {
        return layout.getLineEnd(line) - layout.getLineStart(line) <= 1 && text.charAt(layout.getLineStart(line)) == '\n';
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (layout == null || pages.isEmpty()) return;
        int[] pg = pages.get(page);
        int top = layout.getLineTop(pg[0]), bottom = layout.getLineBottom(pg[1] - 1);
        c.save();
        c.clipRect(0, TOP, w, TOP + bottom - top);
        c.translate(SIDE, TOP - top);
        layout.draw(c);
        c.restore();
        if (sheetTitle != null) {
            int bodyH = sheetBody.getHeight(), buttons = sheetActions.length > 0 ? Bar.H : 40;
            float y = h - buttons - bodyH - 150;
            k.fill.setColor(0xFFFFFFFF);
            c.drawRect(0, y, w, h, k.fill);
            k.rule(c, 0, w, y, 8);
            k.label(c, sheetTitle, SIDE, y + 82, 28, Ink.INK, -1, w - 2 * SIDE);
            c.save();
            c.translate(SIDE, y + 115);
            sheetBody.draw(c);
            c.restore();
            if (sheetActions.length > 0) sheetBar.draw(c, k, w, h);
        } else if (menu) {
            bar.words = new String[]{"‹ Posts", prefs.isSaved(post.id) ? "On reading list ✓" : "Save for later", "A −", "A +", "Close"};
            bar.draw(c, k, w, h);
        } else {
            k.label(c, post.pub, SIDE, h - 80, 26, Ink.MID, -1, w / 2f);
            k.text(c, (page + 1) + " / " + pages.size(), w - SIDE, h - 80, 30, 500, false, Ink.MID, 1, 0);
        }
    }

    /** Notes the page you are on, and how far through the post that is. */
    private void remember() {
        int at = layout.getLineStart(pages.get(page)[0]);
        prefs.position(post.id, at);
        prefs.progress(post.id, page == pages.size() - 1 ? 100 : Math.round(100f * at / Math.max(1, text.length())));
    }

    // ------------------------------------------------------------ links and footnotes
    /** The link under a touch, if any. Small targets get a little slack around them. */
    private URLSpan linkAt(float x, float y) {
        if (!(text instanceof Spanned) || pages.isEmpty()) return null;
        int[] pg = pages.get(page);
        float lx = x - SIDE, ly = y - TOP + layout.getLineTop(pg[0]);
        for (float dy : new float[]{0, -22, 22})
            for (float dx : new float[]{0, -28, 28}) {
                int line = layout.getLineForVertical((int) (ly + dy));
                if (line < pg[0] || line >= pg[1] || ly + dy < layout.getLineTop(line) || ly + dy > layout.getLineBottom(line)) continue;
                if (lx + dx < layout.getLineLeft(line) || lx + dx > layout.getLineRight(line)) continue;
                int at = layout.getOffsetForHorizontal(line, lx + dx);
                URLSpan[] found = ((Spanned) text).getSpans(at, at, URLSpan.class);
                if (found.length > 0 && found[0].getURL() != null) return found[0];
            }
        return null;
    }

    /** Where in the text the first link to {@code url} is, or -1. */
    private int offsetOf(String url) {
        if (!(text instanceof Spanned)) return -1;
        Spanned sp = (Spanned) text;
        int best = -1;
        for (URLSpan u : sp.getSpans(0, sp.length(), URLSpan.class))
            if (url.equals(u.getURL()) && (best < 0 || sp.getSpanStart(u) < best)) best = sp.getSpanStart(u);
        return best;
    }

    private void jump(int offset) {
        if (offset < 0) return;
        for (int i = 0; i < pages.size(); i++) if (layout.getLineStart(pages.get(i)[0]) <= offset) page = i;
        remember();
    }

    /** For the preview harness: turns to the page holding the first link to {@code url} and says where on screen it is. */
    float[] pointOf(String url) {
        int at = offsetOf(url);
        if (at < 0) return null;
        jump(at);
        invalidate();
        int line = layout.getLineForOffset(at);
        return new float[]{SIDE + layout.getPrimaryHorizontal(at) + 6,
                TOP + (layout.getLineTop(line) + layout.getLineBottom(line)) / 2f - layout.getLineTop(pages.get(page)[0])};
    }

    /** For the preview harness: the first ordinary link in the text. */
    String firstLink() {
        Spanned sp = (Spanned) text;
        String best = null;
        int at = Integer.MAX_VALUE;
        for (URLSpan u : sp.getSpans(0, sp.length(), URLSpan.class))
            if (u.getURL() != null && u.getURL().startsWith("http") && sp.getSpanStart(u) < at) {
                at = sp.getSpanStart(u);
                best = u.getURL();
            }
        return best;
    }

    private void sheet(String title, CharSequence body, String[] words, Runnable[] actions) {
        int w = textWidth(getWidth()), room = (int) (getHeight() * 0.55f);
        TextPaint p = new TextPaint(tp);
        p.setTextSize(tp.getTextSize() * 0.9f);
        float add = p.getTextSize() * 0.3f;
        StaticLayout full = StaticLayout.Builder.obtain(body, 0, body.length(), p, w).setLineSpacing(add, 1f).setIncludePad(false).build();
        if (full.getHeight() > room) {   // a long note is cut here and offered in full at the end of the post
            int lines = Math.max(1, full.getLineForVertical(room));
            full = StaticLayout.Builder.obtain(body, 0, body.length(), p, w).setLineSpacing(add, 1f).setIncludePad(false)
                    .setMaxLines(lines).setEllipsize(android.text.TextUtils.TruncateAt.END).build();
        }
        sheetTitle = title;
        sheetBody = full;
        sheetBar.words = words;
        sheetActions = actions;
        menu = false;
        invalidate();
    }

    private void closeSheet() {
        sheetTitle = null;
        invalidate();
    }

    private void follow(URLSpan span) {
        final String url = span.getURL();
        if (url.startsWith("#footnote-anchor-")) {          // a note's number at the end: back to where it was cited
            jump(offsetOf("#footnote-" + url.substring(17)));
            invalidate();
        } else if (url.startsWith("#footnote-")) {          // a mark in the text: show the note without leaving the page
            final String n = url.substring(10);
            CharSequence note = notes == null ? null : notes.get(n);
            final int end = offsetOf("#footnote-anchor-" + n);
            if (note == null) {
                jump(end);
                invalidate();
                return;
            }
            Runnable full = () -> {
                jump(end);
                closeSheet();
            };
            sheet("Note " + n, note, end >= 0 ? new String[]{"Go to the notes", "Close"} : new String[]{"Close"},
                    end >= 0 ? new Runnable[]{full, this::closeSheet} : new Runnable[]{this::closeSheet});
        } else if (!url.startsWith("#")) {
            String whole = url;
            try {
                whole = new java.net.URL(new java.net.URL(post.link), url).toString();   // "/p/other-post" and the like
            } catch (Exception ignored) {
            }
            final String to = whole;
            final Post here = on.find(to);
            Runnable browse = () -> {
                if (on.browse(to)) closeSheet();
                else sheet("Link", "Nothing on this tablet could open that link.", new String[]{"Close"}, new Runnable[]{this::closeSheet});
            };
            Runnable read = () -> {
                sheet(here.pub, "Opening “" + here.title + "”…", new String[]{}, new Runnable[]{});
                on.open(here);
            };
            String shown = to.replaceFirst("^https?://(www\\.)?", "").replaceFirst("^mailto:", "");
            if (here != null)
                sheet(here.pub, here.title, new String[]{"Read here", "Open in browser", "Cancel"}, new Runnable[]{read, browse, this::closeSheet});
            else
                sheet("Link", shown, new String[]{"Open in browser", "Cancel"}, new Runnable[]{browse, this::closeSheet});
        }
    }

    private void turn(int by) {
        int to = Math.max(0, Math.min(pages.size() - 1, page + by));
        if (to == page && !menu) return;
        page = to;
        menu = false;
        remember();
        invalidate();
    }

    private void resize(int by) {
        int offset = layout.getLineStart(pages.get(page)[0]);
        prefs.sizeStep(prefs.sizeStep() + by);
        paginate(offset);
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN) {
            downX = e.getX();
            downY = e.getY();
            return true;
        }
        if (e.getAction() != MotionEvent.ACTION_UP || layout == null) return true;
        float dx = e.getX() - downX, dy = e.getY() - downY;
        if (Math.abs(dx) > 150 && Math.abs(dx) > 2 * Math.abs(dy)) {
            turn(dx < 0 ? 1 : -1);
            return true;
        }
        if (Math.abs(dx) > 40 || Math.abs(dy) > 40) return true;
        if (sheetTitle != null) {
            int b = sheetActions.length == 0 ? -1 : sheetBar.hit(e.getX(), e.getY(), getWidth(), getHeight());
            if (b >= 0) sheetActions[b].run();
            else if (sheetActions.length > 0) closeSheet();   // a touch anywhere else puts it away
            return true;
        }
        if (menu) {
            int b = bar.hit(e.getX(), e.getY(), getWidth(), getHeight());
            if (b == 0) on.back();
            else if (b == 1) {
                prefs.toggleSaved(post.id);
                invalidate();
            } else if (b == 2) resize(-1);
            else if (b == 3) resize(1);
            else if (b == 4) on.close();
            else {
                menu = false;
                invalidate();
            }
            return true;
        }
        URLSpan link = linkAt(e.getX(), e.getY());
        if (link != null) follow(link);
        else if (e.getX() < getWidth() / 3f) turn(-1);
        else if (e.getX() > getWidth() * 2 / 3f) turn(1);
        else {
            menu = true;
            invalidate();
        }
        return true;
    }
}
