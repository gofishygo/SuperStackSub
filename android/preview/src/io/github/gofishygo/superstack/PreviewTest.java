package io.github.gofishygo.superstack;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertTrue;

/** Runs the real screens on a computer and saves pictures of them. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29, qualifiers = "w960dp-h1280dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PreviewTest {
    private static int W = 1920, H = 2560;   // the Manta
    private static final File OUT = new File(System.getProperty("preview.out", "out"));

    private static void shot(View v, String name) throws Exception {
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        v.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, W, H);
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawColor(0xFFFFFFFF);
        v.draw(c);
        OUT.mkdirs();
        try (FileOutputStream o = new FileOutputStream(new File(OUT, name + ".png"))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
    }

    private static void tap(View v, float x, float y) {
        long t = android.os.SystemClock.uptimeMillis();
        v.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0));
        v.dispatchTouchEvent(MotionEvent.obtain(t, t + 50, MotionEvent.ACTION_UP, x, y, 0));
    }

    private static void settle(View root, Class<?> want) throws Exception {
        for (int i = 0; i < 600; i++) {
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            if (want.isInstance(((ViewGroup) root).getChildAt(0))) return;
            Thread.sleep(100);
        }
        throw new AssertionError("screen never became " + want.getSimpleName());
    }

    /** The Nomad's smaller screen: the same screens, fitted to it. */
    @Test
    @Config(sdk = 29, qualifiers = "w702dp-h936dp-port-xhdpi")
    public void nomad() throws Exception {
        W = 1404;
        H = 1872;
        android.content.Context ctx = RuntimeEnvironment.getApplication();
        Rss feed = Rss.parse(Files.readAllBytes(new File(System.getProperty("preview.feed")).toPath()), "on.substack.com");
        Prefs prefs = new Prefs(ctx);
        List<Pub> pubs = new ArrayList<>();
        pubs.add(new Pub(feed.title, "on.substack.com", false));
        prefs.pubs(pubs);
        prefs.lastRefresh(System.currentTimeMillis());
        Store store = new Store(ctx);
        store.merge("on.substack.com", feed.posts, new HashSet<String>());
        Set<String> hosts = new HashSet<>();
        hosts.add("on.substack.com");
        store.saveAndPrune(hosts, new HashSet<String>());
        Ink.font = 0;
        Ink.everywhere = false;
        ReaderView.keepBar = false;

        Main main = Robolectric.buildActivity(Main.class).setup().get();
        View root = ((ViewGroup) main.findViewById(android.R.id.content)).getChildAt(0);
        shot(root, "nomad-1-inbox");
        View inboxView = ((ViewGroup) root).getChildAt(0);
        assertTrue("the inbox's canvas is narrower than the Manta's and wider than the Nomad's screen",
                inboxView.getWidth() > 1404 && inboxView.getWidth() < 1920);
        main.open(store.all().get(0));
        settle(root, ReaderView.class);
        View reader = ((ViewGroup) root).getChildAt(0);
        shot(root, "nomad-2-reader-p1");
        // A tap on the right of the real screen (not of the canvas) turns the page.
        long t = android.os.SystemClock.uptimeMillis();
        root.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, 1300, 900, 0));
        root.dispatchTouchEvent(MotionEvent.obtain(t, t + 50, MotionEvent.ACTION_UP, 1300, 900, 0));
        shot(root, "nomad-2-reader-p2");
        tap(reader, reader.getWidth() / 2f, 900);
        shot(root, "nomad-3-reader-menu");
        main.explore();
        ExploreView ex = (ExploreView) ((ViewGroup) root).getChildAt(0);
        for (int i = 0; i < 300 && ex.busy(); i++) {
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            Thread.sleep(100);
        }
        shot(root, "nomad-4-explore");
        tap(ex, 300, 400);
        for (int i = 0; i < 300 && ex.busy(); i++) {
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            Thread.sleep(100);
        }
        shot(root, "nomad-5-explore-top");
        main.setup();
        shot(root, "nomad-6-setup");
        Ink.font = 2;
        Ink.everywhere = true;
        main.back();
        shot(root, "nomad-7-inbox-opendyslexic");
        Ink.font = 0;
        Ink.everywhere = false;
    }

    @Test
    public void screens() throws Exception {
        W = 1920;
        H = 2560;
        android.content.Context ctx = RuntimeEnvironment.getApplication();
        byte[] xml = Files.readAllBytes(new File(System.getProperty("preview.feed")).toPath());
        Rss feed = Rss.parse(xml, "on.substack.com");
        assertTrue("feed has posts", feed.posts.size() > 5);
        System.out.println("feed: " + feed.title + ", " + feed.posts.size() + " posts");

        Prefs prefs = new Prefs(ctx);
        List<Pub> pubs = new ArrayList<>();
        pubs.add(new Pub(feed.title, "on.substack.com", false));
        prefs.pubs(pubs);
        prefs.handle("yourname");
        prefs.lastRefresh(System.currentTimeMillis());
        Store store = new Store(ctx);
        store.merge("on.substack.com", feed.posts, new HashSet<String>());
        Set<String> hosts = new HashSet<>();
        hosts.add("on.substack.com");
        store.saveAndPrune(hosts, new HashSet<String>());
        List<Post> all = store.all();
        prefs.markRead(all.get(1).id);
        prefs.markRead(all.get(3).id);

        // The reading list: a saved post outlives a refresh in which its publication has moved on.
        Post old = all.get(all.size() - 1);
        prefs.toggleSaved(old.id);
        prefs.toggleSaved(all.get(2).id);
        prefs.progress(all.get(2).id, 37);
        List<Post> newer = Rss.parse(xml, "on.substack.com").posts.subList(0, 4);
        store.merge("on.substack.com", newer, prefs.savedIds());
        store.saveAndPrune(hosts, prefs.savedIds());
        all = store.all();
        boolean survived = false;
        for (Post p : all) survived |= p.id.equals(old.id);
        assertTrue("a saved post survives a refresh", survived);
        assertTrue("unsaved old posts go", all.size() == 5);
        assertTrue("its text is still there", store.html(old).length() > 100);
        store.merge("on.substack.com", Rss.parse(xml, "on.substack.com").posts, prefs.savedIds());
        store.saveAndPrune(hosts, prefs.savedIds());
        all = store.all();
        assertTrue("no duplicates after the next refresh", all.size() == 10);
        assertTrue("no half-written files are left", new File(ctx.getFilesDir(), "posts").list().length == 10);
        org.junit.Assert.assertEquals("bullets inside a numbered list keep their bullets",
                "<p>1.&nbsp;one</p><ul><li>dot</li></ul></p><p>2.&nbsp;two</p>", Clean.html("<ol><li><p>one</p><ul><li><p>dot</p></li></ul></li><li><p>two</p></li></ol>"));
        org.junit.Assert.assertEquals("a numbered list inside another counts for itself",
                "<p>1.&nbsp;one<p>1.&nbsp;inner</p></p><p>2.&nbsp;two</p>", Clean.html("<ol><li>one<ol start=\"1\"><li>inner</li></ol></li><li>two</li></ol>"));

        Main main = Robolectric.buildActivity(Main.class).setup().get();
        View root = ((ViewGroup) main.findViewById(android.R.id.content)).getChildAt(0);
        shot(root, "1-inbox");
        View inboxView = ((ViewGroup) root).getChildAt(0);
        tap(inboxView, 747, 2500);   // Saved
        shot(root, "1b-reading-list");
        tap(inboxView, 747, 2500);   // All posts

        // Explore: categories, a category's ranking, and following a publication from it.
        tap(inboxView, 1173, 2500);
        ExploreView ex = (ExploreView) ((ViewGroup) root).getChildAt(0);
        for (int i = 0; i < 300 && ex.busy(); i++) {
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            Thread.sleep(100);
        }
        shot(root, "16-explore-categories");
        tap(ex, 800, 300);           // the second category
        for (int i = 0; i < 300 && ex.busy(); i++) {
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            Thread.sleep(100);
        }
        shot(root, "17-explore-top");
        tap(ex, 900, 700);           // the second publication
        shot(root, "18-explore-publication");
        tap(ex, 400, 2500);          // Follow
        assertTrue("following adds a publication", new Prefs(ctx).pubs().size() == 2);
        shot(root, "19-explore-following");
        tap(ex, 900, 700);
        tap(ex, 400, 2500);          // Stop following
        assertTrue("and stopping takes it away", new Prefs(ctx).pubs().size() == 1);
        tap(ex, 1120, 2500);         // Posts
        Shadows.shadowOf(Looper.getMainLooper()).idle();

        int pick = Integer.getInteger("preview.post", 0);
        main.open(all.get(pick));
        settle(root, ReaderView.class);
        shot(root, "2-reader-p1");
        View reader = ((ViewGroup) root).getChildAt(0);
        for (int p = 2; p <= 6; p++) {
            tap(reader, 1700, 1200);
            shot(root, "2-reader-p" + p);
        }
        tap(reader, 960, 1200);
        shot(root, "3-reader-menu");
        tap(reader, 1340, 2500);   // A +
        shot(root, "4-reader-larger");

        // A post with footnotes and links: tap the first note mark, then the first ordinary link.
        ReaderView rv = (ReaderView) reader;
        main.open(all.get(Integer.getInteger("preview.notes", 2)));
        for (int i = 0; i < 600 && rv.pointOf("#footnote-1") == null; i++) {
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            Thread.sleep(100);
        }
        float[] at = rv.pointOf("#footnote-1");
        assertTrue("post has a footnote", at != null);
        shot(root, "6-footnote-page");
        tap(reader, at[0], at[1]);
        shot(root, "7-footnote-open");
        tap(reader, 500, 2500);    // Go to the notes
        shot(root, "8-notes-at-end");
        float[] back = rv.pointOf("#footnote-anchor-1");
        tap(reader, back[0], back[1]);
        shot(root, "9-back-at-mark");
        String first = rv.firstLink();
        float[] link = rv.pointOf(first);
        tap(reader, link[0], link[1]);
        shot(root, "10-link-open");
        System.out.println("first link: " + first + " at " + link[0] + "," + link[1]);

        // A link to a post that is kept on the tablet opens here rather than in a browser.
        tap(reader, 1400, 2500);   // Cancel
        String kept = null;
        for (Post p : all) if (!p.id.equals(all.get(2).id) && rv.pointOf(p.link) != null) kept = p.link;
        if (kept != null) {
            float[] k = rv.pointOf(kept);
            tap(reader, k[0], k[1]);
            shot(root, "11-link-to-kept-post");
            tap(reader, 300, 2500);   // Read here
            for (int i = 0; i < 300; i++) {
                Shadows.shadowOf(Looper.getMainLooper()).idle();
                Thread.sleep(100);
                if (rv.pointOf(kept) == null) break;   // the other post is showing now
            }
            shot(root, "12-read-here");
        }

        // Passages: hold on a sentence, stretch it to a later word, then send it.
        android.content.pm.ResolveInfo digest = new android.content.pm.ResolveInfo();
        digest.activityInfo = new android.content.pm.ActivityInfo();
        digest.activityInfo.packageName = "com.example.digest";
        digest.activityInfo.name = "com.example.digest.Take";
        digest.nonLocalizedLabel = "Digest";
        Shadows.shadowOf(ctx.getPackageManager()).addResolveInfoForIntent(
                new android.content.Intent(android.content.Intent.ACTION_PROCESS_TEXT).setType("text/plain"), digest);
        Shadows.shadowOf((android.app.Application) ctx).grantPermissions(android.Manifest.permission.WRITE_EXTERNAL_STORAGE);
        tap(reader, 1700, 1200);   // a page of plain text
        long t0 = android.os.SystemClock.uptimeMillis();
        reader.dispatchTouchEvent(MotionEvent.obtain(t0, t0, MotionEvent.ACTION_DOWN, 700, 700, 0));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(700));
        reader.dispatchTouchEvent(MotionEvent.obtain(t0, t0 + 700, MotionEvent.ACTION_UP, 700, 700, 0));
        shot(root, "13-passage-sentence");
        tap(reader, 1100, 1100);
        shot(root, "14-passage-stretched");
        tap(reader, 200, 2500);    // the first button: the app that takes text
        android.content.Intent sent = Shadows.shadowOf(main).getNextStartedActivity();
        assertTrue("the passage was sent", sent != null && android.content.Intent.ACTION_PROCESS_TEXT.equals(sent.getAction()));
        System.out.println("sent to " + sent.getComponent().getClassName() + ":\n" + sent.getCharSequenceExtra(android.content.Intent.EXTRA_PROCESS_TEXT));
        reader.dispatchTouchEvent(MotionEvent.obtain(t0, t0, MotionEvent.ACTION_DOWN, 700, 700, 0));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(700));
        reader.dispatchTouchEvent(MotionEvent.obtain(t0, t0 + 700, MotionEvent.ACTION_UP, 700, 700, 0));
        tap(reader, 1000, 2500);   // Save to file (the middle of three or four buttons)
        shot(root, "15-passage-saved");
        java.io.File kept2 = new java.io.File(android.os.Environment.getExternalStorageDirectory(), "Document/SuperStack/Passages.txt");
        System.out.println("file: " + (kept2.exists() ? new String(Files.readAllBytes(kept2.toPath()), "UTF-8") : "MISSING"));

        // The other reading fonts: the same post in each.
        for (int f = 1; f < Ink.FONTS.length; f++) {
            Ink.font = f;
            main.back();
            main.open(all.get(0));
            settle(root, ReaderView.class);
            shot(root, "20-font-" + f + "-p1");
            tap(reader, 1700, 1200);
            shot(root, "20-font-" + f + "-p2");
        }
        Ink.font = 0;
        main.setup();
        shot(root, "5-setup");

        // The pen: a slip a finger wouldn't get away with, and a touch cut short by the palm, are both taps.
        Touch tt = new Touch();
        long p0 = android.os.SystemClock.uptimeMillis() + 5000;
        tt.read(pen(p0, p0, MotionEvent.ACTION_DOWN, 500, 500));
        org.junit.Assert.assertEquals("a pen that slips still taps", Touch.TAP, tt.read(pen(p0, p0 + 80, MotionEvent.ACTION_UP, 570, 540)));
        tt.read(pen(p0 + 1000, p0 + 1000, MotionEvent.ACTION_DOWN, 500, 500));
        org.junit.Assert.assertEquals("a pen's touch cut short still taps", Touch.TAP, tt.read(pen(p0 + 1000, p0 + 1100, MotionEvent.ACTION_CANCEL, 505, 505)));
        org.junit.Assert.assertEquals("the palm beside the pen is ignored", Touch.NONE,
                tt.read(MotionEvent.obtain(p0 + 1150, p0 + 1150, MotionEvent.ACTION_DOWN, 900, 2000, 0)));
        tt.read(MotionEvent.obtain(p0 + 3000, p0 + 3000, MotionEvent.ACTION_DOWN, 500, 500, 0));
        org.junit.Assert.assertEquals("a finger that slips doesn't tap", Touch.END,
                tt.read(MotionEvent.obtain(p0 + 3000, p0 + 3080, MotionEvent.ACTION_UP, 570, 540, 0)));

        // Every word in OpenDyslexic, the bar kept on, and a swipe back from the first page.
        Ink.font = 2;
        Ink.everywhere = true;
        ReaderView.keepBar = true;
        main.setup();
        shot(root, "21-everywhere-setup");
        main.back();
        shot(root, "21-everywhere-inbox");
        new Prefs(ctx).position(all.get(0).id, 0);
        main.open(all.get(0));
        settle(root, ReaderView.class);
        shot(root, "21-everywhere-reader");
        long s0 = android.os.SystemClock.uptimeMillis() + 20000;
        reader.dispatchTouchEvent(MotionEvent.obtain(s0, s0, MotionEvent.ACTION_DOWN, 500, 1200, 0));
        reader.dispatchTouchEvent(MotionEvent.obtain(s0, s0 + 100, MotionEvent.ACTION_UP, 1100, 1220, 0));
        settle(root, InboxView.class);   // fails if the swipe didn't lead back to the posts
        main.explore();
        shot(root, "21-everywhere-explore");
        Ink.font = 3;
        main.setup();
        shot(root, "22-playfair-setup");
        main.back();
        shot(root, "22-playfair-inbox");
        Ink.font = 1;
        inboxView.invalidate();
        shot(root, "22-atkinson-inbox");

        // Setup's filter: a post under a minute is left out of the inbox, unless it is on the reading list.
        InboxView iv = (InboxView) inboxView;
        Post brief = null;
        for (Post p : iv.posts) if (!new Prefs(ctx).isSaved(p.id)) brief = p;
        brief.words = 40;
        new Prefs(ctx).on("skipbrief", true);
        main.back();
        assertTrue("a post under a minute is left out", !iv.posts.contains(brief) && iv.posts.size() == 9);
        new Prefs(ctx).toggleSaved(brief.id);
        main.back();
        assertTrue("unless it is on the reading list", iv.posts.contains(brief));
        new Prefs(ctx).on("skipbrief", false);
        main.back();
        assertTrue("and everything shows with the filter off", iv.posts.size() == 10);
        main.setup();
        shot(root, "23-setup-filter");

        // The filter page: three choices that narrow the inbox together.
        main.back();
        tap(iv, 960, 2500);    // Filter
        shot(root, "24-filter");
        tap(iv, 700, 390);     // Unread
        Prefs seen = new Prefs(ctx);
        assertTrue("some posts are unread", !iv.posts.isEmpty() && iv.posts.size() < 10);
        for (Post p : iv.posts) assertTrue("only unread posts show", !seen.isRead(p.id));
        tap(iv, 250, 390);     // All
        tap(iv, 1500, 600);    // Over 15 min
        assertTrue("some posts are long", !iv.posts.isEmpty() && iv.posts.size() < 10);
        for (Post p : iv.posts) assertTrue("only long posts show", p.minutes() > 15);
        tap(iv, 1200, 800);    // the first publication
        shot(root, "24-filter-chosen");
        tap(iv, 1728, 2500);   // Done
        shot(root, "24-filtered-inbox");
        tap(iv, 960, 2500);    // Filtered
        shot(root, "24-filter-chosen");   // drawn, so the bar is the filter page's
        tap(iv, 1344, 2500);   // Show everything
        tap(iv, 1728, 2500);   // Done
        assertTrue("clearing the filter shows everything again", iv.posts.size() == 10);
    }

    private static MotionEvent pen(long down, long at, int action, float x, float y) {
        MotionEvent.PointerProperties p = new MotionEvent.PointerProperties();
        p.id = 0;
        p.toolType = MotionEvent.TOOL_TYPE_STYLUS;
        MotionEvent.PointerCoords c = new MotionEvent.PointerCoords();
        c.x = x;
        c.y = y;
        c.pressure = 1;
        c.size = 1;
        return MotionEvent.obtain(down, at, action, 1, new MotionEvent.PointerProperties[]{p}, new MotionEvent.PointerCoords[]{c},
                0, 0, 1, 1, 0, 0, android.view.InputDevice.SOURCE_STYLUS, 0);
    }
}
