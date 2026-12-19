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
    // The filter: three choices that narrow what is shown, each on its own and all together.
    private boolean panel;      // the page where they are chosen is open
    private int show, length;   // 0 = no narrowing
    private String fromPub, fromAuthor;
    private int fromPage, fromPages = 1;
    private static final String[] SHOW = {"All", "Unread", "Started"}, LENGTH = {"Any length", "Under 5 min", "5 to 15 min", "Over 15 min"};
    private final List<android.graphics.RectF> spots = new ArrayList<>();   // the panel's boxes as last drawn, and what each does
    private final List<Runnable> acts = new ArrayList<>();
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

    /** What is shown: newest first, or the reading list with the most recently added first; then narrowed by the filter. */
    private void pick() {
        java.util.Set<String> saved = prefs.savedIds();
        boolean skip = prefs.on("skipbrief");   // Setup: leave out posts under a minute, unless they're on the reading list
        posts = new ArrayList<>();
        for (Post p : all) {
            boolean kept = saved.contains(p.id);
            int m = p.minutes(), pct = prefs.progress(p.id);
            if (listOnly ? !kept : skip && p.brief() && !kept) continue;
            if (show == 1 && prefs.isRead(p.id) || show == 2 && (pct <= 0 || pct >= 100)) continue;
            if (length == 1 && m >= 5 || length == 2 && (m < 5 || m > 15) || length == 3 && m <= 15) continue;
            if (fromPub != null && !fromPub.equals(p.pub) || fromAuthor != null && !fromAuthor.equals(p.author)) continue;
            posts.add(p);
        }
        if (listOnly) Collections.sort(posts, (a, b) -> Long.compare(prefs.savedAt(b.id), prefs.savedAt(a.id)));
        page = Math.min(page, Math.max(0, pages() - 1));
        invalidate();
    }

    /** The filter in words, or "" when nothing is narrowed. */
    private String narrowed() {
        String s = show > 0 ? SHOW[show].toLowerCase() : "";
        if (length > 0) s += (s.isEmpty() ? "" : "  ·  ") + LENGTH[length].toLowerCase();
        if (fromPub != null) s += (s.isEmpty() ? "" : "  ·  ") + (fromAuthor != null ? fromAuthor : fromPub);
        return s;
    }

    /** Who the posts are from: each publication, and under one with several writers, each of them. Label, publication, writer. */
    private List<String[]> sources() {
        java.util.Map<String, java.util.Map<String, Integer>> by = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Post p : all) {
            java.util.Map<String, Integer> writers = by.get(p.pub);
            if (writers == null) by.put(p.pub, writers = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER));
            Integer n = writers.get(p.author);
            writers.put(p.author, n == null ? 1 : n + 1);
        }
        List<String[]> out = new ArrayList<>();
        out.add(new String[]{"Everyone", null, null});
        for (java.util.Map.Entry<String, java.util.Map<String, Integer>> e : by.entrySet()) {
            int total = 0;
            for (int n : e.getValue().values()) total += n;
            out.add(new String[]{e.getKey() + "  (" + total + ")", e.getKey(), null});
            if (e.getValue().size() > 1)
                for (java.util.Map.Entry<String, Integer> a : e.getValue().entrySet())
                    if (!a.getKey().isEmpty()) out.add(new String[]{"–  " + a.getKey() + "  (" + a.getValue() + ")", e.getKey(), a.getKey()});
        }
        return out;
    }

    private void chip(Canvas c, String s, float x, float y, float cw, boolean on, Runnable act) {
        android.graphics.RectF r = new android.graphics.RectF(x, y, x + cw - 24, y + 104);
        k.fill.setColor(Ink.INK);
        c.drawRoundRect(r, 16, 16, k.fill);
        k.fill.setColor(0xFFFFFFFF);
        if (!on) c.drawRoundRect(x + 4, y + 4, r.right - 4, r.bottom - 4, 12, 12, k.fill);
        k.text(c, s, x + 30, y + 66, 36, 600, false, on ? 0xFFFFFFFF : Ink.INK, -1, cw - 84);
        spots.add(r);
        acts.add(act);
    }

    private void drawPanel(Canvas c, int w, int h) {
        spots.clear();
        acts.clear();
        float cw = (w - 2f * M + 24) / 4, y = TOP + 60;
        k.label(c, "Which posts", M, y, 28, Ink.INK, -1, 0);
        for (int i = 0; i < SHOW.length; i++) {
            final int n = i;
            chip(c, SHOW[i], M + cw * i, y + 30, cw, show == i, () -> show = n);
        }
        y += 204;
        k.label(c, "How long a read", M, y, 28, Ink.INK, -1, 0);
        for (int i = 0; i < LENGTH.length; i++) {
            final int n = i;
            chip(c, LENGTH[i], M + cw * i, y + 30, cw, length == i, () -> length = n);
        }
        y += 204;
        k.label(c, "Who from", M, y, 28, Ink.INK, -1, 0);
        y += 30;
        List<String[]> src = sources();
        int per = 2 * Math.max(1, (int) ((h - Bar.H - y) / 124));
        fromPages = Math.max(1, (src.size() + per - 1) / per);
        fromPage = Math.min(fromPage, fromPages - 1);
        for (int i = 0; i < per && fromPage * per + i < src.size(); i++) {
            final String[] e = src.get(fromPage * per + i);
            boolean on = java.util.Objects.equals(e[1], fromPub) && java.util.Objects.equals(e[2], fromAuthor);
            chip(c, e[0], M + cw * 2 * (i % 2), y + 124 * (i / 2), cw * 2, on, () -> {
                fromPub = e[1];
                fromAuthor = e[2];
            });
        }
        bar.words = new String[]{"‹ Back", (fromPage + 1) + " of " + fromPages, "More ›", "Show everything", "Done"};
        bar.draw(c, k, w, h);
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
        String line = panel ? "Filter  ·  " + posts.size() + (posts.size() == 1 ? " post matches" : " posts match")
                : !narrowed().isEmpty() ? "Showing " + (listOnly ? "reading list  ·  " : "") + narrowed() + "  ·  " + posts.size() + (posts.size() == 1 ? " post" : " posts")
                : listOnly ? "Reading list  ·  " + saved + (saved == 1 ? " post" : " posts") + " kept until you take them off" : status;
        k.text(c, line, M, 208, 30, 500, false, Ink.MID, -1, w - 2 * M);
        k.rule(c, M, w - M, 232, 5);
        if (panel) {
            drawPanel(c, w, h);
            return;
        }

        int n = rows();
        float rowH = (float) (h - TOP - Bar.H) / n;
        if (posts.isEmpty())
            k.para(c, !narrowed().isEmpty() ? "No posts match the filter. Tap Filtered to change it." : listOnly ? "Your reading list is empty. To add a post, hold your finger on it in the list of all posts, "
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
                listOnly ? "All posts" : "Saved" + (saved > 0 ? " " + saved : ""), narrowed().isEmpty() ? "Filter" : "Filtered", "Explore", "Refresh", "Setup", "Close"};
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
        if (panel && (t == Touch.FORWARD || t == Touch.BACK)) {
            fromPage = Math.max(0, Math.min(fromPages - 1, fromPage + (t == Touch.FORWARD ? 1 : -1)));
            invalidate();
        } else if (t == Touch.FORWARD || t == Touch.BACK) turn(t == Touch.FORWARD ? 1 : -1);   // a swipe turns the page
        if (t != Touch.TAP) return true;
        float x = touch.x, y = touch.y;
        int b = bar.hit(x, y, getWidth(), getHeight());
        if (panel) {
            if (b == 0) fromPage = Math.max(0, fromPage - 1);
            else if (b == 2) fromPage = Math.min(fromPages - 1, fromPage + 1);
            else if (b == 3) {
                show = length = 0;
                fromPub = fromAuthor = null;
            } else if (b == 4) {
                panel = false;
                page = 0;
            }
            for (int i = 0; b < 0 && i < spots.size(); i++) if (spots.get(i).contains(x, y)) acts.get(i).run();
            pick();
            return true;
        }
        if (b == 0) turn(-1);
        else if (b == 2) turn(1);
        else if (b == 3) {
            listOnly = !listOnly;
            page = 0;
            pick();
        } else if (b == 4) {
            panel = true;
            invalidate();
        } else if (b == 5) on.explore();
        else if (b == 6) on.refresh();
        else if (b == 7) on.setup();
        else if (b == 8) on.close();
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
