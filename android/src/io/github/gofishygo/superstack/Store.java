package io.github.gofishygo.superstack;

import android.content.Context;

import org.json.JSONArray;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The posts kept on the tablet for reading offline: one list of them, and one file of text each. */
final class Store {
    static final int KEEP = 10;   // newest posts kept per publication
    private final File dir, index, pics;
    private final List<Post> posts = new ArrayList<>();

    Store(Context c) {
        dir = new File(c.getFilesDir(), "posts");
        pics = new File(c.getFilesDir(), "pics");
        dir.mkdirs();
        pics.mkdirs();
        index = new File(c.getFilesDir(), "index.json");
        try {
            JSONArray a = new JSONArray(new String(Files.readAllBytes(index.toPath()), StandardCharsets.UTF_8));
            for (int i = 0; i < a.length(); i++) posts.add(Post.of(a.getJSONObject(i)));
        } catch (Exception ignored) {
        }
    }

    /** Every kept post, newest first. */
    synchronized List<Post> all() {
        List<Post> out = new ArrayList<>(posts);
        Collections.sort(out, (a, b) -> Long.compare(b.date, a.date));
        return out;
    }

    /**
     * Replaces what is kept for one publication with the newest of what its feed now holds.
     * Posts on the reading list stay, however old they are.
     */
    synchronized void merge(String host, List<Post> fresh, Set<String> saved) throws Exception {
        List<Post> sorted = new ArrayList<>(fresh);
        Collections.sort(sorted, (a, b) -> Long.compare(b.date, a.date));
        if (sorted.size() > KEEP) sorted = sorted.subList(0, KEEP);
        Set<String> now = new HashSet<>();
        for (Post p : sorted) now.add(p.id);
        for (Post p : sorted) {   // the files first: if one can't be written, what is kept stays as it was
            byte[] b = p.html.getBytes(StandardCharsets.UTF_8);
            File f = new File(dir, p.id + ".html"), tmp = new File(dir, p.id + ".html.tmp");
            if (f.length() != b.length) {   // an unchanged post isn't written again
                Files.write(tmp.toPath(), b);
                if (!tmp.renameTo(f)) throw new java.io.IOException("couldn't keep " + p.title);
            }
            p.html = null;
        }
        for (int i = posts.size() - 1; i >= 0; i--) {
            Post old = posts.get(i);
            if (old.host.equals(host) && !(saved.contains(old.id) && !now.contains(old.id))) posts.remove(i);
        }
        posts.addAll(sorted);
    }

    /** Writes the list, and removes posts and pictures of publications no longer followed (the reading list stays). */
    synchronized Set<String> saveAndPrune(Set<String> hosts, Set<String> saved) {
        for (int i = posts.size() - 1; i >= 0; i--)
            if (!hosts.contains(posts.get(i).host) && !saved.contains(posts.get(i).id)) posts.remove(i);
        Set<String> ids = new HashSet<>();
        JSONArray a = new JSONArray();
        try {
            for (Post p : posts) {
                ids.add(p.id);
                a.put(p.json());
            }
            File tmp = new File(index.getPath() + ".tmp");
            Files.write(tmp.toPath(), a.toString().getBytes(StandardCharsets.UTF_8));
            if (tmp.renameTo(index)) {   // files go only once the list that no longer names them is safely written
                clear(dir, ids);
                clear(pics, ids);
            }
        } catch (Exception ignored) {
        }
        return ids;
    }

    private static void clear(File d, Set<String> ids) {
        File[] fs = d.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            String n = f.getName();
            int cut = n.indexOf('.');
            int us = n.indexOf('_');
            if (us >= 0 && (cut < 0 || us < cut)) cut = us;
            if (!ids.contains(cut < 0 ? n : n.substring(0, cut))) f.delete();
        }
    }

    String html(Post p) throws Exception {
        return new String(Files.readAllBytes(new File(dir, p.id + ".html").toPath()), StandardCharsets.UTF_8);
    }

    /** Where a picture of a post is kept once it has been fetched. */
    File picture(Post p, String src) throws Exception {
        return new File(pics, p.id + "_" + Rss.md5(src));
    }
}
