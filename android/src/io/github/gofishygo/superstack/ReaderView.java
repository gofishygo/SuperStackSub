package io.github.gofishygo.superstack;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Canvas;
import android.graphics.Path;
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
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * One article, a page at a time. Tap the right or left third (or swipe) to turn; tap the middle for the menu.
 * Swiping back on the first page returns to the posts.
 * Tap a footnote mark to read the note in a panel; tap a link to choose whether to open it.
 * Hold a finger on a sentence to pick it out as a passage and send it somewhere.
 */
final class ReaderView extends View {
    interface Listener {
        void back();
        void close();
        void open(Post p);
        Post find(String url);
        boolean browse(String url);
        /** Adds a passage to the passages file; returns what to tell the reader. */
        String keep(String entry);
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
    // A passage being picked out to send somewhere: its first character and the one after its last, or -1.
    private int selStart = -1, selEnd = -1;
    private final Path selPath = new Path();
    private final Bar selBar = new Bar();
    private Runnable[] selActions = {};
    private boolean held;
    private final Runnable hold = this::startPassage;
    private final Touch touch = new Touch();
    static boolean keepBar;   // Setup: the navigation bar stays at the foot of every page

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
        return viewHeight - TOP - BOTTOM - (keepBar ? 90 : 0);
    }

    void show(Post p, Article a) {
        post = p;
        text = a.text;
        notes = a.notes;
        menu = false;
        sheetTitle = null;
        selStart = selEnd = -1;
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
        tp.setTypeface(Ink.reading(Ink.font));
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
        if (selStart >= 0) {   // the passage, on pale grey
            layout.getSelectionPath(selStart, selEnd, selPath);
            k.fill.setColor(0xFFCFCFCF);
            c.drawPath(selPath, k.fill);
        }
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
        } else if (selStart >= 0) {
            k.fill.setColor(0xFFFFFFFF);
            c.drawRect(0, h - Bar.H - 70, w, h, k.fill);
            k.rule(c, 0, w, h - Bar.H - 70, 6);
            k.text(c, words(passage()) + " words  ·  tap a word to stretch the passage to it  ·  swipe to turn the page",
                    SIDE, h - Bar.H - 22, 30, 600, false, Ink.INK, -1, w - 2 * SIDE);
            selBar.draw(c, k, w, h);
        } else {
            float foot = keepBar ? h - Bar.H - 40 : h - 80;
            k.label(c, post.pub, SIDE, foot, 26, Ink.MID, -1, w / 2f);
            k.text(c, (page + 1) + " / " + pages.size(), w - SIDE, foot, 30, 500, false, Ink.MID, 1, 0);
            if (menu || keepBar) {
                bar.words = new String[]{"‹ Posts", prefs.isSaved(post.id) ? "On reading list ✓" : "Save for later", "A −", "A +", "Close"};
                bar.draw(c, k, w, h);
            }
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

    // ------------------------------------------------------------ passages
    /** The character under a touch on this page, or -1 if the touch isn't on a word. */
    private int charAt(float x, float y) {
        if (pages.isEmpty()) return -1;
        int[] pg = pages.get(page);
        float lx = x - SIDE, ly = y - TOP + layout.getLineTop(pg[0]);
        int line = layout.getLineForVertical((int) ly);
        if (line < pg[0] || line >= pg[1] || ly < layout.getLineTop(line) || ly > layout.getLineBottom(line)) return -1;
        if (lx < layout.getLineLeft(line) - 20 || lx > layout.getLineRight(line) + 20) return -1;
        int at = Math.min(layout.getOffsetForHorizontal(line, lx), text.length() - 1);
        if (at > 0 && Character.isWhitespace(text.charAt(at))) at--;
        char ch = text.charAt(at);
        return Character.isWhitespace(ch) || ch == '\uFFFC' ? -1 : at;
    }

    private boolean ends(int i) {   // does a sentence end at this character?
        char ch = text.charAt(i);
        if (ch == '.' || ch == '!' || ch == '?' || ch == '…') return true;
        return i > 0 && "”\"’')".indexOf(ch) >= 0 && ".!?…".indexOf(text.charAt(i - 1)) >= 0;
    }

    /** A held finger picks out the sentence under it. */
    private void startPassage() {
        if (layout == null || sheetTitle != null || menu) return;
        int at = charAt(touch.x, touch.y);
        if (at < 0) return;
        int a = at, b = at;
        while (a > 0 && text.charAt(a - 1) != '\n'
                && !(Character.isWhitespace(text.charAt(a - 1)) && a >= 2 && ends(a - 2))) a--;
        while (b < text.length() && text.charAt(b) != '\n') {
            b++;
            if (ends(b - 1) && (b == text.length() || Character.isWhitespace(text.charAt(b)))) break;
        }
        held = true;
        selStart = a;
        selEnd = b;
        targets();
        invalidate();
    }

    /** A tapped word becomes the passage's new first word if it comes before it, otherwise its new last word. */
    private void stretch(int at) {
        int a = at, b = at + 1;
        while (a > 0 && !Character.isWhitespace(text.charAt(a - 1))) a--;
        while (b < text.length() && !Character.isWhitespace(text.charAt(b))) b++;
        if (a < selStart) selStart = a;
        else selEnd = Math.max(b, selStart + 1);
        invalidate();
    }

    private String passage() {
        return text.subSequence(selStart, selEnd).toString().replace("\uFFFC", "").replaceAll("\\s*\n\\s*", "\n").trim();
    }

    private static int words(String s) {
        return s.isEmpty() ? 0 : s.split("\\s+").length;
    }

    private String source() {
        return "— " + post.title + (post.author.isEmpty() ? "" : ", " + post.author) + " (" + post.pub + ")";
    }

    private void endPassage(String say) {
        selStart = selEnd = -1;
        if (say == null) invalidate();
        else sheet("Passage", say, new String[]{"OK"}, new Runnable[]{this::closeSheet});
    }

    /**
     * Where a passage can go. Any app on the tablet that takes selected text (as Android's text-selection
     * menu would offer it) gets a button, one that looks like a digest first; then the tablet's share
     * list, if it has one; and always the passages file.
     */
    private void targets() {
        final PackageManager pm = getContext().getPackageManager();
        List<String> names = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        List<ResolveInfo> takers = pm.queryIntentActivities(new Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain"), 0);
        Collections.sort(takers, (x, y) -> Boolean.compare(digest(y, pm), digest(x, pm)));
        for (final ResolveInfo r : takers) {
            if (names.size() == 2 || r.activityInfo.packageName.equals(getContext().getPackageName())) continue;
            names.add(r.loadLabel(pm).toString());
            acts.add(() -> {
                Intent i = new Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain")
                        .setClassName(r.activityInfo.packageName, r.activityInfo.name)
                        .putExtra(Intent.EXTRA_PROCESS_TEXT, passage() + "\n" + source())
                        .putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true);
                endPassage(start(i) ? null : "That app couldn't take the passage.");
            });
        }
        Intent probe = new Intent(Intent.ACTION_SEND).setType("text/plain");
        if (!pm.queryIntentActivities(probe, 0).isEmpty()) {
            names.add("Share…");
            acts.add(() -> {
                Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, passage() + "\n" + source() + "\n" + post.link)
                        .putExtra(Intent.EXTRA_SUBJECT, post.title);
                endPassage(start(Intent.createChooser(i, null)) ? null : "Nothing on this tablet could take the passage.");
            });
        }
        names.add("Save to file");
        acts.add(() -> endPassage(on.keep("“" + passage() + "”\n" + source() + "\n" + post.link + "\n\n")));
        names.add("Cancel");
        acts.add(() -> endPassage(null));
        selBar.words = names.toArray(new String[0]);
        selActions = acts.toArray(new Runnable[0]);
    }

    private static boolean digest(ResolveInfo r, PackageManager pm) {
        return (r.loadLabel(pm) + " " + r.activityInfo.packageName + " " + r.activityInfo.name).toLowerCase().contains("digest");
    }

    private boolean start(Intent i) {
        try {
            getContext().startActivity(i);
            return true;
        } catch (Exception e) {
            return false;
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
        int t = touch.read(e);
        if (t == Touch.DOWN) {
            held = false;
            removeCallbacks(hold);
            postDelayed(hold, 600);   // a finger kept still that long picks out a passage
        }
        if (t == Touch.DOWN || t == Touch.NONE) return true;
        removeCallbacks(hold);
        if (t == Touch.FAR || t == Touch.END || layout == null || held) return true;
        if (t == Touch.BACK && page == 0 && sheetTitle == null && selStart < 0) on.back();   // back past the first page: the posts
        else if (t != Touch.TAP) turn(t == Touch.FORWARD ? 1 : -1);
        if (t != Touch.TAP) return true;
        float x = touch.x, y = touch.y;
        if (sheetTitle != null) {
            int b = sheetActions.length == 0 ? -1 : sheetBar.hit(x, y, getWidth(), getHeight());
            if (b >= 0) sheetActions[b].run();
            else closeSheet();   // a touch anywhere else puts it away
            return true;
        }
        if (selStart >= 0) {
            int b = selBar.hit(x, y, getWidth(), getHeight());
            int at = b >= 0 ? -1 : charAt(x, y);
            if (b >= 0) selActions[b].run();
            else if (at >= 0) stretch(at);
            return true;
        }
        if (menu || keepBar) {
            boolean was = menu;
            int b = bar.hit(x, y, getWidth(), getHeight());
            if (b == 0) on.back();
            else if (b == 1) {
                prefs.toggleSaved(post.id);
                invalidate();
            } else if (b == 2) resize(-1);
            else if (b == 3) resize(1);
            else if (b == 4) on.close();
            else if (menu) {
                menu = false;
                invalidate();
            }
            if (b >= 0 || was) return true;
        }
        URLSpan link = linkAt(x, y);
        if (link != null) follow(link);
        else if (x < getWidth() / 3f) turn(-1);
        else if (x > getWidth() * 2 / 3f) turn(1);
        else if (!keepBar) {
            menu = true;
            invalidate();
        }
        return true;
    }
}
