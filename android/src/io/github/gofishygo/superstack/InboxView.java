package io.github.gofishygo.superstack;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Path;
import android.view.MotionEvent;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * The front page: your newest posts, one screenful at a time. Tap one to read it; hold a finger on one
 * to put it on (or take it off) the reading list, which keeps it when newer posts arrive.
 */
final class InboxView extends View {
    interface Listener {
        void open(Post p);
        void explore();
        void refresh();
        void setup();
        void close();
    }

    private static final int M = 120, TOP = 250, ROW = 270;
    private final Ink k = new Ink();
    private final Bar bar = new Bar();
    private final Prefs prefs;
    private final Listener on;
    private List<Post> all = new ArrayList<>();
    List<Post> posts = new ArrayList<>();   // the ones shown
    private boolean listOnly;   // showing the reading list rather than everything
    private final Path ribbon = new Path();
    private String status = "";
    private int page;
    private final Touch touch = new Touch();

    InboxView(Context c, Prefs p, Listener l) {
        super(c);
        prefs = p;
        on = l;
        setBackgroundColor(0xFFFFFFFF);
    }

    void posts(List<Post> ps) {
        all = ps;
        pick();
    }

    /** Everything, newest first; or the reading list, most recently added first. */
    private void pick() {
        if (listOnly) {
            posts = new ArrayList<>();
            for (Post p : all) if (prefs.isSaved(p.id)) posts.add(p);
            Collections.sort(posts, (a, b) -> Long.compare(prefs.savedAt(b.id), prefs.savedAt(a.id)));
        } else if (prefs.on("skipbrief")) {   // Setup: leave out posts under a minute, unless they're on the reading list
            posts = new ArrayList<>();
            for (Post p : all) if (!p.brief() || prefs.isSaved(p.id)) posts.add(p);
        } else {
            posts = all;
        }
        page = Math.min(page, Math.max(0, pages() - 1));
        invalidate();
    }

    void status(String s) {
        status = s;
        invalidate();
    }

    private int rows() {
        return Math.max(1, (getHeight() - TOP - Bar.H) / (Ink.wide() ? 330 : Ink.everywhere && Ink.font > 0 ? 300 : ROW));   // taller faces get taller rows
    }

    private int pages() {
        return Math.max(1, (posts.size() + rows() - 1) / rows());
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w == 0) return;
        k.text(c, "SuperStack", M, 150, 92, 700, true, Ink.INK, -1, 0);
        k.text(c, new SimpleDateFormat("EEEE d MMMM", Locale.getDefault()).format(new Date()), w - M, 150, 36, 500, false, Ink.INK, 1, 0);
        int saved = 0;
        for (Post p : all) if (prefs.isSaved(p.id)) saved++;
        k.text(c, listOnly ? "Reading list  ·  " + saved + (saved == 1 ? " post" : " posts") + " kept until you take them off" : status,
                M, 208, 30, 500, false, Ink.MID, -1, w - 2 * M);
        k.rule(c, M, w - M, 232, 5);

        int n = rows();
        float rowH = (float) (h - TOP - Bar.H) / n;
        if (posts.isEmpty())
            k.para(c, listOnly ? "Your reading list is empty. To add a post, hold your finger on it in the list of all posts, "
                    + "or open it, tap the middle of the page and choose Save. Posts on the list are kept when newer ones arrive."
                    : "Nothing here yet. Tap Refresh to fetch your posts, or Setup to choose what you follow.", M, TOP + 60, w - 2 * M, 46, 400, true, Ink.INK, 6);
        SimpleDateFormat day = new SimpleDateFormat("d MMM", Locale.getDefault());
        for (int i = 0; i < n; i++) {
            int at = page * n + i;
            if (at >= posts.size()) break;
            Post p = posts.get(at);
            float y = TOP + rowH * i;
            boolean unread = !prefs.isRead(p.id);
            if (unread) {
                k.fill.setColor(Ink.INK);
                c.drawCircle(M - 50, y + 46, 11, k.fill);
            }
            if (prefs.isSaved(p.id)) {   // a bookmark ribbon in the margin
                float bx = M - 62, by = y + (unread ? 78 : 30);
                ribbon.rewind();
                ribbon.moveTo(bx, by);
                ribbon.lineTo(bx + 24, by);
                ribbon.lineTo(bx + 24, by + 36);
                ribbon.lineTo(bx + 12, by + 26);
                ribbon.lineTo(bx, by + 36);
                ribbon.close();
                k.fill.setColor(Ink.INK);
                c.drawPath(ribbon, k.fill);
            }
            int pct = prefs.progress(p.id);
            String when = (p.date > 0 ? day.format(new Date(p.date)) + "  ·  " : "") + p.minutes() + " min"
                    + (pct >= 100 ? "  ·  finished" : pct > 0 ? "  ·  " + pct + "% read" : "");
            float ww = k.text(c, when, w - M, y + 56, 30, 500, false, Ink.MID, 1, 0);
            k.label(c, p.pub, M, y + 56, 28, Ink.INK, -1, w - 2 * M - ww - 40);
            int th = k.para(c, p.title, M, y + 78, w - 2 * M, 52, unread ? 700 : 400, true, Ink.INK, 2);
            if (!p.subtitle.isEmpty())
                k.text(c, p.subtitle, M, y + 78 + th + 46, 34, 400, true, Ink.MID, -1, w - 2 * M);
            if (i > 0) k.rule(c, M, w - M, y, 2);
        }
        bar.words = new String[]{"‹ Newer", (page + 1) + " of " + pages(), "Older ›",
                listOnly ? "All posts" : "Saved" + (saved > 0 ? " " + saved : ""), "Explore", "Refresh", "Setup", "Close"};
        bar.draw(c, k, w, h);
    }

    private void turn(int by) {
        int to = Math.max(0, Math.min(pages() - 1, page + by));
        if (to != page) {
            page = to;
            invalidate();
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int t = touch.read(e);
        if (t == Touch.FORWARD || t == Touch.BACK) turn(t == Touch.FORWARD ? 1 : -1);   // a swipe turns the page
        if (t != Touch.TAP) return true;
        float x = touch.x, y = touch.y;
        int b = bar.hit(x, y, getWidth(), getHeight());
        if (b == 0) turn(-1);
        else if (b == 2) turn(1);
        else if (b == 3) {
            listOnly = !listOnly;
            page = 0;
            pick();
        } else if (b == 4) on.explore();
        else if (b == 5) on.refresh();
        else if (b == 6) on.setup();
        else if (b == 7) on.close();
        else if (b < 0 && y > TOP) {
            int n = rows();
            int at = page * n + (int) ((y - TOP) / ((float) (getHeight() - TOP - Bar.H) / n));
            if (at >= posts.size()) return true;
            if (touch.held >= 600) {   // a held finger puts the post on the reading list, or takes it off
                prefs.toggleSaved(posts.get(at).id);
                pick();
            } else on.open(posts.get(at));
        }
        return true;
    }
}
