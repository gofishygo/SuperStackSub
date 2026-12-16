package io.github.gofishygo.superstack;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** The one screen of the app: it shows the inbox, an article or the setup page, and fetches in the background. */
public final class Main extends Activity implements InboxView.Listener, ReaderView.Listener, SetupView.Listener, ExploreView.Listener {
    private static final long STALE = 60 * 60 * 1000L;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService work = Executors.newFixedThreadPool(4);
    private Prefs prefs;
    private Store store;
    private FrameLayout root;
    private InboxView inbox;
    private ReaderView reader;
    private SetupView setup;
    private ExploreView explore;
    private boolean refreshing, again;
    private int opening;   // counts taps, so a slow article doesn't open over a later choice

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        Ink.init(getAssets());
        prefs = new Prefs(this);
        Ink.font = prefs.font();
        Ink.everywhere = prefs.on("everywhere");
        ReaderView.keepBar = prefs.on("keepbar");
        store = new Store(this);
        // Every screen is laid out in the Manta's pixels (1920 across). On a narrower tablet, such as the
        // Nomad, a screen is given a canvas part-way between the two widths and drawn smaller to fit:
        // half of the difference comes out of the size of things, half out of the room they have.
        root = new FrameLayout(this) {
            @Override
            protected void onMeasure(int ws, int hs) {
                int w = MeasureSpec.getSize(ws), h = MeasureSpec.getSize(hs);
                float s = (float) Math.min(1, Math.sqrt(w / 1920.0));
                for (int i = 0; i < getChildCount(); i++) {
                    View v = getChildAt(i);
                    v.setPivotX(0);
                    v.setPivotY(0);
                    v.setScaleX(s);
                    v.setScaleY(s);
                }
                super.onMeasure(MeasureSpec.makeMeasureSpec(Math.round(w / s), MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(Math.round(h / s), MeasureSpec.EXACTLY));
                setMeasuredDimension(w, h);
            }
        };
        setContentView(root);
        inbox = new InboxView(this, prefs, this);
        reader = new ReaderView(this, prefs, this);
        inbox.posts(store.all());
        inbox.status(summary());
        if (prefs.pubs().isEmpty()) setup();
        else {
            show(inbox);
            if (System.currentTimeMillis() - prefs.lastRefresh() > STALE) refresh();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (has) getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    private void show(View v) {
        View focus = getCurrentFocus();
        if (focus != null) ((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(focus.getWindowToken(), 0);
        root.removeAllViews();
        root.addView(v);
    }

    private String summary() {
        int pubs = prefs.pubs().size(), posts = store.all().size();
        if (pubs == 0) return "";
        String s = pubs + (pubs == 1 ? " publication" : " publications") + "  ·  " + posts + (posts == 1 ? " post" : " posts");
        if (prefs.lastRefresh() > 0) s += "  ·  updated " + new SimpleDateFormat("EEE HH:mm", Locale.getDefault()).format(new Date(prefs.lastRefresh()));
        return s;
    }

    // ------------------------------------------------------------ inbox
    @Override
    public void open(final Post p) {
        final int mine = ++opening;
        final View now = root.getChildAt(0);   // its size, not the screen's: a smaller tablet's canvas is not its pixels
        final int w = ReaderView.textWidth(now.getWidth()), h = ReaderView.textHeight(now.getHeight());
        inbox.status("Opening “" + p.title + "”…");
        work.execute(() -> {
            try {
                final Article text = Article.build(store, p, w, h);
                ui.post(() -> {
                    if (mine != opening) return;
                    prefs.markRead(p.id);
                    reader.show(p, text);
                    show(reader);
                    inbox.status(summary());
                });
            } catch (final Exception e) {
                ui.post(() -> inbox.status("Couldn't open that post (" + e.getMessage() + ")"));
            }
        });
    }

    @Override
    public void refresh() {
        fetch(prefs.pubs(), true);
    }

    /** Fetches the feeds of these publications; whatever else is kept stays as it is. */
    private void fetch(final List<Pub> pubs, final boolean all) {
        if (pubs.isEmpty()) return;
        if (refreshing) {   // one at a time: a full refresh follows the one under way
            again = true;
            return;
        }
        refreshing = true;
        inbox.status("Fetching posts from " + pubs.size() + (pubs.size() == 1 ? " publication…" : " publications…"));
        final AtomicInteger left = new AtomicInteger(pubs.size()), failed = new AtomicInteger();
        for (final Pub pub : pubs)
            work.execute(() -> {
                try {
                    store.merge(pub.host, Rss.parse(Net.getBytes(pub.feedUrl()), pub.host).posts, prefs.savedIds());
                } catch (Exception e) {
                    failed.incrementAndGet();
                }
                final int n = left.decrementAndGet();
                if (n == 0) {
                    final Set<String> ids = store.saveAndPrune(hosts(), prefs.savedIds());
                    ui.post(() -> {
                        refreshing = false;
                        prefs.keepOnly(ids);
                        if (all && failed.get() < pubs.size()) prefs.lastRefresh(System.currentTimeMillis());
                        inbox.posts(store.all());
                        inbox.status(summary() + (failed.get() > 0 ? "  ·  " + failed.get() + " couldn't be reached" : ""));
                        if (again) {
                            again = false;
                            refresh();
                        }
                    });
                } else if (n % 8 == 0) {   // a few repaints, not one per publication
                    ui.post(() -> inbox.status("Fetching posts… " + n + " publications to go"));
                }
            });
    }

    private Set<String> hosts() {
        Set<String> out = new HashSet<>();
        for (Pub q : prefs.pubs()) out.add(q.host);
        return out;
    }

    // ------------------------------------------------------------ explore
    @Override
    public void explore() {
        explore = new ExploreView(this, this);
        show(explore);
    }

    @Override
    public void load(Runnable inBackground) {
        work.execute(inBackground);
    }

    @Override
    public boolean following(String host) {
        return hosts().contains(host);
    }

    @Override
    public void follow(Substack.Found f, boolean on) {
        List<Pub> pubs = prefs.pubs();
        for (int i = pubs.size() - 1; i >= 0; i--) if (pubs.get(i).host.equals(f.host)) pubs.remove(i);
        final Pub added = new Pub(f.name, f.host, true);
        if (on) pubs.add(added);
        prefs.pubs(pubs);
        if (on) {
            List<Pub> one = new ArrayList<>();
            one.add(added);
            fetch(one, false);
        } else {   // its posts go now, except any on the reading list
            work.execute(() -> {
                final Set<String> ids = store.saveAndPrune(hosts(), prefs.savedIds());
                ui.post(() -> {
                    prefs.keepOnly(ids);
                    inbox.posts(store.all());
                    inbox.status(summary());
                });
            });
        }
    }

    @Override
    public void setup() {
        setup = new SetupView(this, prefs, this);
        show(setup);
    }

    @Override
    public void close() {
        finish();
    }

    // ------------------------------------------------------------ reader
    @Override
    public void back() {
        opening++;
        inbox.posts(store.all());
        show(inbox);
    }

    /** The kept post a link points at, if there is one, so it can be read here instead of in a browser. */
    @Override
    public Post find(String url) {
        String want = bare(url);
        for (Post p : store.all()) if (bare(p.link).equals(want)) return p;
        return null;
    }

    private static String bare(String url) {
        String s = url.replaceFirst("^https?://(www\\.)?", "");
        int cut = s.indexOf('?');
        if (cut >= 0) s = s.substring(0, cut);
        cut = s.indexOf('#');
        if (cut >= 0) s = s.substring(0, cut);
        return s.endsWith("/") ? s.substring(0, s.length() - 1) : s;
    }

    @Override
    public boolean browse(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Passages are added to one plain text file in the tablet's Document folder, where it syncs and can be opened. */
    @Override
    public String keep(String entry) {
        if (checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1);
            return "SuperStack needs your permission to save files. Allow it, then pick the passage out again and choose Save to file.";
        }
        try {
            File dir = new File(Environment.getExternalStorageDirectory(), "Document/SuperStack");
            dir.mkdirs();
            File f = new File(dir, "Passages.txt");
            try (FileOutputStream out = new FileOutputStream(f, true)) {
                out.write(entry.getBytes(StandardCharsets.UTF_8));
            }
            MediaScannerConnection.scanFile(this, new String[]{f.getPath()}, null, null);
            return "Added to Document › SuperStack › Passages.txt";
        } catch (Exception e) {
            return "Couldn't save the passage (" + e.getMessage() + ").";
        }
    }

    // ------------------------------------------------------------ setup
    @Override
    public void add(final String typed) {
        if (typed.trim().isEmpty()) return;
        setup.status("Looking…");
        final SetupView view = setup;
        work.execute(() -> {
            String say;
            final List<Pub> pubs = prefs.pubs();
            boolean changed = false;
            try {
                if (Substack.isPublication(typed)) {
                    String host = Substack.host(typed);
                    Rss feed = Rss.parse(Net.getBytes("https://" + host + "/feed"), host);
                    boolean had = false;
                    for (Pub p : pubs) had |= p.host.equals(host);
                    if (!had) pubs.add(new Pub(feed.title.isEmpty() ? host : feed.title, host, true));
                    changed = !had;
                    say = had ? "You already follow " + host + "." : "Added " + (feed.title.isEmpty() ? host : feed.title) + ".";
                } else {
                    String handle = Substack.handle(typed);
                    List<Pub> found = Substack.subscriptions(handle);
                    if (found.isEmpty()) {
                        say = "No publications are shown on @" + handle + "'s public profile.";
                    } else {
                        List<Pub> next = new ArrayList<>(found);
                        for (Pub p : pubs) {   // publications added by address stay
                            boolean in = false;
                            for (Pub q : found) in |= q.host.equals(p.host);
                            if (p.manual && !in) next.add(p);
                        }
                        pubs.clear();
                        pubs.addAll(next);
                        prefs.handle(handle);
                        changed = true;
                        say = "Found " + found.size() + " publications on @" + handle + "'s profile.";
                    }
                }
            } catch (Exception e) {
                say = "That didn't work (" + e.getMessage() + "). Check the spelling and the Wi-Fi.";
            }
            final String out = say;
            final boolean fetch = changed;
            ui.post(() -> {
                if (fetch) prefs.pubs(pubs);
                view.status(out);
                view.pubs(prefs.pubs());
                if (fetch) {
                    inbox.status(summary());
                    refresh();
                }
            });
        });
    }

    @Override
    public void done() {
        back();
    }

    @Override
    public void onBackPressed() {
        if (reader.getParent() != null || (explore != null && explore.getParent() != null)
                || (setup != null && setup.getParent() != null && !prefs.pubs().isEmpty())) back();
        else finish();
    }

    @Override
    protected void onDestroy() {
        work.shutdownNow();
        super.onDestroy();
    }
}
