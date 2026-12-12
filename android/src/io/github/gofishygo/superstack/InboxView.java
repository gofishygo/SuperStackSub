package io.github.gofishygo.superstack;

import android.content.Context;
import android.graphics.Canvas;
import android.view.MotionEvent;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** The front page: your newest posts, one screenful at a time. Tap one to read it. */
final class InboxView extends View {
    interface Listener {
        void open(Post p);
        void refresh();
        void setup();
        void close();
    }

    private static final int M = 120, TOP = 250, ROW = 270;
    private final Ink k = new Ink();
    private final Bar bar = new Bar();
    private final Prefs prefs;
    private final Listener on;
    private List<Post> posts = new ArrayList<>();
    private String status = "";
    private int page;
    private float downX, downY;

    InboxView(Context c, Prefs p, Listener l) {
        super(c);
        prefs = p;
        on = l;
        setBackgroundColor(0xFFFFFFFF);
    }

    void posts(List<Post> ps) {
        posts = ps;
        page = Math.min(page, Math.max(0, pages() - 1));
        invalidate();
    }

    void status(String s) {
        status = s;
        invalidate();
    }

    private int rows() {
        return Math.max(1, (getHeight() - TOP - Bar.H) / ROW);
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
        k.text(c, status, M, 208, 30, 500, false, Ink.MID, -1, w - 2 * M);
        k.rule(c, M, w - M, 232, 5);

        int n = rows();
        float rowH = (float) (h - TOP - Bar.H) / n;
        if (posts.isEmpty())
            k.para(c, "Nothing here yet. Tap Refresh to fetch your posts, or Setup to choose what you follow.", M, TOP + 60, w - 2 * M, 46, 400, true, Ink.INK, 4);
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
            String when = (p.date > 0 ? day.format(new Date(p.date)) + "  ·  " : "") + p.minutes() + " min";
            float ww = k.text(c, when, w - M, y + 56, 30, 500, false, Ink.MID, 1, 0);
            k.label(c, p.pub, M, y + 56, 28, Ink.INK, -1, w - 2 * M - ww - 40);
            int th = k.para(c, p.title, M, y + 78, w - 2 * M, 52, unread ? 700 : 400, true, Ink.INK, 2);
            if (!p.subtitle.isEmpty())
                k.text(c, p.subtitle, M, y + 78 + th + 46, 34, 400, true, Ink.MID, -1, w - 2 * M);
            if (i > 0) k.rule(c, M, w - M, y, 2);
        }
        bar.words = new String[]{"‹ Newer", (page + 1) + " of " + pages(), "Older ›", "Refresh", "Setup", "Close"};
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
        if (e.getAction() == MotionEvent.ACTION_DOWN) {
            downX = e.getX();
            downY = e.getY();
            return true;
        }
        if (e.getAction() != MotionEvent.ACTION_UP) return true;
        float dx = e.getX() - downX, dy = e.getY() - downY;
        if (Math.abs(dx) > 150 && Math.abs(dx) > 2 * Math.abs(dy)) {   // a swipe turns the page
            turn(dx < 0 ? 1 : -1);
            return true;
        }
        if (Math.abs(dx) > 40 || Math.abs(dy) > 40) return true;
        int b = bar.hit(e.getX(), e.getY(), getWidth(), getHeight());
        if (b == 0) turn(-1);
        else if (b == 2) turn(1);
        else if (b == 3) on.refresh();
        else if (b == 4) on.setup();
        else if (b == 5) on.close();
        else if (b < 0 && e.getY() > TOP) {
            int n = rows();
            int at = page * n + (int) ((e.getY() - TOP) / ((float) (getHeight() - TOP - Bar.H) / n));
            if (at < posts.size()) on.open(posts.get(at));
        }
        return true;
    }
}
