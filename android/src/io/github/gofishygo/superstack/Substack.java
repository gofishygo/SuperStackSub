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
