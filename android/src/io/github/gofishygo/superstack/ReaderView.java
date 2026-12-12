package io.github.gofishygo.superstack;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.text.LineBreaker;
import android.text.Layout;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.style.RelativeSizeSpan;
import android.text.TextPaint;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** One article, a page at a time. Tap the right or left third (or swipe) to turn; tap the middle for the menu. */
final class ReaderView extends View {
    interface Listener {
        void back();
        void close();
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
    private float downX, downY;

    ReaderView(Context c, Prefs p, Listener l) {
        super(c);
        prefs = p;
        on = l;
        setBackgroundColor(0xFFFFFFFF);
        bar.words = new String[]{"‹ Inbox", "A −", "A +", "Close"};
        tp.setColor(Ink.INK);
        tp.linkColor = Ink.INK;
    }

    static int textWidth(int viewWidth) {
        return viewWidth - 2 * SIDE;
    }

    static int textHeight(int viewHeight) {
        return viewHeight - TOP - BOTTOM;
    }

    void show(Post p, CharSequence t) {
        post = p;
        text = t;
        menu = false;
        paginate(prefs.position(p.id));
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
        if (menu) {
            bar.draw(c, k, w, h);
        } else {
            k.label(c, post.pub, SIDE, h - 80, 26, Ink.MID, -1, w / 2f);
            k.text(c, (page + 1) + " / " + pages.size(), w - SIDE, h - 80, 30, 500, false, Ink.MID, 1, 0);
        }
    }

    private void turn(int by) {
        int to = Math.max(0, Math.min(pages.size() - 1, page + by));
        if (to == page && !menu) return;
        page = to;
        menu = false;
        prefs.position(post.id, layout.getLineStart(pages.get(page)[0]));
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
        if (menu) {
            int b = bar.hit(e.getX(), e.getY(), getWidth(), getHeight());
            if (b == 0) on.back();
            else if (b == 1) resize(-1);
            else if (b == 2) resize(1);
            else if (b == 3) on.close();
            else {
                menu = false;
                invalidate();
            }
            return true;
        }
        if (e.getX() < getWidth() / 3f) turn(-1);
        else if (e.getX() > getWidth() * 2 / 3f) turn(1);
        else {
            menu = true;
            invalidate();
        }
        return true;
    }
}
