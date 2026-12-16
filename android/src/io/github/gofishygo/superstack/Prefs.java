package io.github.gofishygo.superstack;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/** The few things the reader remembers: who you are, what you follow, what you've read and where you stopped. */
final class Prefs {
    static final int[] SIZES = {34, 38, 42, 46, 52, 58, 66};   // body text, in Manta pixels
    private final SharedPreferences sp;
    private Set<String> read;

    Prefs(Context c) {
        sp = c.getSharedPreferences("superstack", Context.MODE_PRIVATE);
        read = new HashSet<>(sp.getStringSet("read", new HashSet<String>()));
    }

    String handle() {
        return sp.getString("handle", "");
    }

    void handle(String h) {
        sp.edit().putString("handle", h).apply();
    }

    List<Pub> pubs() {
        List<Pub> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(sp.getString("pubs", "[]"));
            for (int i = 0; i < a.length(); i++) out.add(Pub.of(a.getJSONObject(i)));
        } catch (Exception ignored) {
        }
        return out;
    }

    void pubs(List<Pub> pubs) {
        JSONArray a = new JSONArray();
        try {
            for (Pub p : pubs) a.put(p.json());
        } catch (Exception ignored) {
        }
        sp.edit().putString("pubs", a.toString()).apply();
    }

    /** Which of Ink.FONTS articles are set in. */
    int font() {
        return sp.getInt("font", 0);
    }

    void font(int f) {
        sp.edit().putInt("font", f).apply();
    }

    /** A yes-or-no choice from Setup. */
    boolean on(String key) {
        return sp.getBoolean(key, false);
    }

    void on(String key, boolean yes) {
        sp.edit().putBoolean(key, yes).apply();
    }

    int sizeStep() {
        return Math.max(0, Math.min(SIZES.length - 1, sp.getInt("size", 3)));
    }

    void sizeStep(int s) {
        sp.edit().putInt("size", Math.max(0, Math.min(SIZES.length - 1, s))).apply();
    }

    long lastRefresh() {
        return sp.getLong("refreshed", 0);
    }

    void lastRefresh(long t) {
        sp.edit().putLong("refreshed", t).apply();
    }

    boolean isRead(String id) {
        return read.contains(id);
    }

    void markRead(String id) {
        if (read.add(id)) sp.edit().putStringSet("read", new HashSet<>(read)).apply();
    }

    // ------------------------------------------------------------ the reading list
    /** Every post on the reading list, with when it was put there. */
    private synchronized JSONObject savedMap() {
        try {
            return new JSONObject(sp.getString("saved", "{}"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    synchronized Set<String> savedIds() {
        Set<String> out = new HashSet<>();
        for (Iterator<String> i = savedMap().keys(); i.hasNext(); ) out.add(i.next());
        return out;
    }

    boolean isSaved(String id) {
        return savedMap().has(id);
    }

    long savedAt(String id) {
        return savedMap().optLong(id);
    }

    /** Puts a post on the reading list, or takes it off. */
    synchronized boolean toggleSaved(String id) {
        JSONObject m = savedMap();
        boolean now = !m.has(id);
        try {
            if (now) m.put(id, System.currentTimeMillis());
            else m.remove(id);
        } catch (Exception ignored) {
        }
        sp.edit().putString("saved", m.toString()).commit();
        return now;
    }

    /** How far through a post you are, 0 to 100. */
    int progress(String id) {
        return sp.getInt("pct_" + id, 0);
    }

    void progress(String id, int pct) {
        sp.edit().putInt("pct_" + id, pct).apply();
    }

    /** Where in the article's text the page you stopped on begins. */
    int position(String id) {
        return sp.getInt("pos_" + id, 0);
    }

    void position(String id, int offset) {
        sp.edit().putInt("pos_" + id, offset).apply();
    }

    /** Forgets what is known about posts that are no longer kept. */
    void keepOnly(Set<String> ids) {
        SharedPreferences.Editor e = sp.edit();
        for (String k : sp.getAll().keySet())
            if ((k.startsWith("pos_") || k.startsWith("pct_")) && !ids.contains(k.substring(4))) e.remove(k);
        read.retainAll(ids);
        e.putStringSet("read", new HashSet<>(read)).apply();
    }
}
