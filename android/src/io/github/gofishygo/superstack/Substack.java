package io.github.gofishygo.superstack;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** What Substack tells anyone about a reader's public profile: the publications they subscribe to. */
final class Substack {
    /** "@name", "name" or "https://substack.com/@name" all give "name". */
    static String handle(String raw) {
        String s = raw.trim();
        int at = s.lastIndexOf('@');
        if (at >= 0) s = s.substring(at + 1);
        int cut = s.indexOf('/');
        if (cut >= 0) s = s.substring(0, cut);
        cut = s.indexOf('?');
        if (cut >= 0) s = s.substring(0, cut);
        return s.toLowerCase();
    }

    /** True when what was typed is a publication's address rather than a reader's name. */
    static boolean isPublication(String raw) {
        return raw.contains(".") && !raw.contains("@");
    }

    /** "https://name.substack.com/p/xyz" gives "name.substack.com". */
    static String host(String raw) {
        String s = raw.trim().toLowerCase().replaceFirst("^https?://", "");
        int cut = s.indexOf('/');
        return cut >= 0 ? s.substring(0, cut) : s;
    }

    /** One of Substack's categories. */
    static final class Cat {
        String id, name;
    }

    /** A publication as Substack's rankings describe it. */
    static final class Found {
        String name, host, author, about, detail;
        boolean paid;
    }

    /** Substack's top-level categories, in its own order. */
    static List<Cat> categories() throws Exception {
        JSONArray a = new JSONArray(Net.get("https://substack.com/api/v1/categories"));
        List<Cat> out = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            if (!(o.opt("id") instanceof Number)) continue;   // "Podcasts" is a filter of another kind
            Cat c = new Cat();
            c.id = String.valueOf(o.getLong("id"));
            c.name = o.optString("name");
            out.add(c);
        }
        return out;
    }

    /** Adds one page (25) of a category's ranking to {@code into}; true if there are more pages. */
    static boolean top(String categoryId, int page, List<Found> into) throws Exception {
        JSONObject d = new JSONObject(Net.get("https://substack.com/api/v1/category/public/" + categoryId + "/all?page=" + page));
        JSONArray a = d.optJSONArray("publications");
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject p = a.getJSONObject(i);
            String sub = p.optString("subdomain");
            if (sub.isEmpty()) continue;
            Found f = new Found();
            f.name = str(p, "name");
            f.host = sub + ".substack.com";
            f.author = str(p, "author_name");
            f.about = str(p, "hero_text");
            f.detail = str(p, "rankingDetailFreeIncluded");
            if (f.detail.isEmpty()) f.detail = str(p, "rankingDetail");
            f.paid = "enabled".equals(p.optString("payments_state"));
            into.add(f);
        }
        return d.optBoolean("more");
    }

    private static String str(JSONObject o, String key) {
        return o.isNull(key) ? "" : o.optString(key).trim();
    }

    static List<Pub> subscriptions(String handle) throws Exception {
        return parseProfile(Net.get("https://substack.com/api/v1/user/" + handle + "/public_profile"));
    }

    static List<Pub> parseProfile(String json) throws Exception {
        JSONArray subs = new JSONObject(json).optJSONArray("subscriptions");
        List<Pub> out = new ArrayList<>();
        if (subs == null) return out;
        for (int i = 0; i < subs.length(); i++) {
            JSONObject p = subs.getJSONObject(i).optJSONObject("publication");
            if (p == null) continue;
            String sub = p.optString("subdomain");
            if (sub.isEmpty()) continue;
            out.add(new Pub(p.optString("name", sub), sub + ".substack.com", false));
        }
        return out;
    }
}
