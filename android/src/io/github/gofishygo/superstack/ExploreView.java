package io.github.gofishygo.superstack;

import android.content.Context;
import android.graphics.Canvas;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * Explore: Substack's own categories, and under each its ranking of top publications.
 * Tap a publication to read what it's about and follow it (or stop following it).
 */
final class ExploreView extends View {
    interface Listener {
        void load(Runnable inBackground);
        boolean following(String host);
        void follow(Substack.Found f, boolean on);
        void back();
        void close();
    }

    private static final int M = 120, TOP = 250, COLS = 3, PER = 8, PANEL = 560;
    private static List<Substack.Cat> cats;   // fetched once and kept while the app is open
    private final Ink k = new Ink();
    private final Bar bar = new Bar(), panelBar = new Bar();
    private final Listener on;
    private Substack.Cat cat;                  // the category being looked at, or null for the list of them
    private final List<Substack.Found> found = new ArrayList<>();
    private boolean more, busy;
    private int apiPage, page, asked;          // asked counts requests, so a late answer to an old one is dropped
    private Substack.Found picked;
    private String note = "";
    private float downX, downY;

    ExploreView(Context c, Listener l) {
        super(c);
        on = l;
        setBackgroundColor(0xFFFFFFFF);
        if (cats == null) loadCats();
    }

    boolean busy() {
        return busy;
    }

    private void loadCats() {
        busy = true;
        note = "Fetching Substack's categories…";
        final int mine = ++asked;
        on.load(() -> {
            List<Substack.Cat> got = null;
            String err = "";
            try {
                got = Substack.categories();
            } catch (Exception e) {
                err = String.valueOf(e.getMessage());
            }
            final List<Substack.Cat> out = got;
            final String why = err;
            post(() -> {
                if (mine != asked) return;
                busy = false;
                cats = out;
                note = out == null ? "Couldn't reach Substack (" + why + "). Tap here to try again." : "";
                invalidate();
            });
        });
        invalidate();
    }

    private void loadTop(final boolean next) {
        if (busy) return;
        busy = true;
        note = "Fetching the top publications in " + cat.name + "…";
        final int mine = ++asked, want = next ? apiPage + 1 : 0;
        final String id = cat.id;
        on.load(() -> {
            final List<Substack.Found> got = new ArrayList<>();
            boolean m = false;
            String err = null;
            try {
                m = Substack.top(id, want, got);
            } catch (Exception e) {
                err = String.valueOf(e.getMessage());
            }
            final boolean hasMore = m;
            final String why = err;
            post(() -> {
                if (mine != asked) return;
                busy = false;
                if (why != null) {
                    note = "Couldn't reach Substack (" + why + "). Tap here to try again.";
                } else {
                    note = "";
                    apiPage = want;
                    more = hasMore;
                    found.addAll(got);
                    if (next && !got.isEmpty()) page++;
                }
                invalidate();
            });
        });
        invalidate();
    }

    private int pages() {
        return Math.max(1, (found.size() + PER - 1) / PER);
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w == 0) return;
        k.text(c, "Explore", M, 150, 92, 700, true, Ink.INK, -1, 0);
        k.text(c, cat == null ? "Substack's categories" : "Top in " + cat.name, w - M, 150, 36, 500, false, Ink.INK, 1, w / 2f);
        String line = !note.isEmpty() ? note : cat == null ? "Tap a category to see the publications Substack ranks highest in it"
                : "Ranked by Substack  ·  " + found.size() + " shown  ·  tap one to read about it and follow it";
        k.text(c, line, M, 208, 30, 500, false, Ink.MID, -1, w - 2 * M);
        k.rule(c, M, w - M, 232, 5);
        int bodyH = h - TOP - Bar.H;

        if (cat == null) {
            int n = cats == null ? 0 : cats.size(), rows = Math.max(1, (n + COLS - 1) / COLS);
            float cw = (w - 2f * M) / COLS, rh = Math.min(190, (float) bodyH / rows);
            for (int i = 0; i < n; i++) {
                float x = M + cw * (i % COLS), y = TOP + rh * (i / COLS);
                k.text(c, cats.get(i).name, x, y + rh / 2 + 16, 46, 500, true, Ink.INK, -1, cw - 40);
                if (i >= COLS) k.rule(c, x, x + cw - 40, y, 2);
            }
            bar.words = new String[]{"‹ Posts", "Close"};
        } else {
            float rowH = (float) bodyH / PER;
            for (int i = 0; i < PER; i++) {
                int at = page * PER + i;
                if (at >= found.size()) break;
                Substack.Found f = found.get(at);
                float y = TOP + rowH * i;
                boolean mine = on.following(f.host);
                if (mine) {
                    k.fill.setColor(Ink.INK);
                    c.drawCircle(M - 50, y + 46, 11, k.fill);
                }
                String right = (mine ? "Following  ·  " : "") + (f.paid ? "some posts are paid" : "free");
                float rw = k.text(c, right, w - M, y + 56, 30, mine ? 700 : 500, false, mine ? Ink.INK : Ink.MID, 1, 0);
                k.label(c, (at + 1) + "   " + f.author, M, y + 56, 28, Ink.INK, -1, w - 2 * M - rw - 40);
                int th = k.para(c, f.name, M, y + 78, w - 2 * M, 52, 700, true, Ink.INK, 1);
                k.para(c, f.about.isEmpty() ? f.detail : f.about, M, y + 78 + th + 12, w - 2 * M, 34, 400, true, Ink.MID, 2);
                if (i > 0) k.rule(c, M, w - M, y, 2);
            }
            bar.words = new String[]{"‹ Categories", "‹ Higher", (page + 1) + " of " + pages() + (more ? "+" : ""), "Lower ›", "Posts", "Close"};
        }
        if (picked != null) {
            boolean mine = on.following(picked.host);
            float y = h - Bar.H - PANEL;
            k.fill.setColor(0xFFFFFFFF);
            c.drawRect(0, y, w, h, k.fill);
            k.rule(c, 0, w, y, 8);
            k.label(c, picked.author + (picked.detail.isEmpty() ? "" : "   ·   " + picked.detail), M, y + 82, 28, Ink.INK, -1, w - 2 * M);
            int th = k.para(c, picked.name, M, y + 110, w - 2 * M, 60, 700, true, Ink.INK, 2);
            k.para(c, picked.about, M, y + 110 + th + 24, w - 2 * M, 40, 400, true, Ink.INK, 5);
            panelBar.words = new String[]{mine ? "Stop following" : "Follow", "Cancel"};
            panelBar.draw(c, k, w, h);
        } else {
            bar.draw(c, k, w, h);
        }
    }

    private void turn(int by) {
        if (cat == null || picked != null) return;
        if (by > 0 && page == pages() - 1) {
            if (more) loadTop(true);
            return;
        }
        int to = Math.max(0, Math.min(pages() - 1, page + by));
        if (to != page) {
            page = to;
            invalidate();
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN) {
            downX = e.getX();
            downY = e.getY();
            return true;
        }
        if (e.getAction() != MotionEvent.ACTION_UP) return true;
        float dx = e.getX() - downX, dy = e.getY() - downY, x = e.getX(), y = e.getY();
        int w = getWidth(), h = getHeight();
        if (Math.abs(dx) > 150 && Math.abs(dx) > 2 * Math.abs(dy)) {
            turn(dx < 0 ? 1 : -1);
            return true;
        }
        if (Math.abs(dx) > 40 || Math.abs(dy) > 40) return true;
        if (picked != null) {
            int b = panelBar.hit(x, y, w, h);
            if (b == 0) on.follow(picked, !on.following(picked.host));
            picked = null;
            invalidate();
            return true;
        }
        int b = bar.hit(x, y, w, h);
        if (cat == null) {
            if (b == 0) on.back();
            else if (b == 1) on.close();
            else if (y < TOP) {
                if (cats == null && !busy) loadCats();
            } else if (cats != null) {
                int rows = Math.max(1, (cats.size() + COLS - 1) / COLS);
                float cw = (w - 2f * M) / COLS, rh = Math.min(190, (float) (h - TOP - Bar.H) / rows);
                int at = (int) ((y - TOP) / rh) * COLS + Math.max(0, Math.min(COLS - 1, (int) ((x - M) / cw)));
                if (at < cats.size()) {
                    cat = cats.get(at);
                    found.clear();
                    page = 0;
                    more = false;
                    busy = false;
                    loadTop(false);
                }
            }
            return true;
        }
        if (b == 0) {
            cat = null;
            asked++;
            busy = false;
            note = "";
            invalidate();
        } else if (b == 1) turn(-1);
        else if (b == 3) turn(1);
        else if (b == 4) on.back();
        else if (b == 5) on.close();
        else if (b < 0 && y < TOP) {
            if (found.isEmpty() && !busy) loadTop(false);
        } else if (b < 0) {
            int at = page * PER + (int) ((y - TOP) / ((float) (h - TOP - Bar.H) / PER));
            if (at < found.size()) {
                picked = found.get(at);
                invalidate();
            }
        }
        return true;
    }
}
