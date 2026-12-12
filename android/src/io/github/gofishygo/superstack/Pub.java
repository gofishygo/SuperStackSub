package io.github.gofishygo.superstack;

import org.json.JSONObject;

/** One publication the reader follows. */
final class Pub {
    String name;
    String host;      // e.g. "on.substack.com"
    boolean manual;   // added by address rather than imported from the profile

    Pub(String name, String host, boolean manual) {
        this.name = name;
        this.host = host;
        this.manual = manual;
    }

    String feedUrl() {
        return "https://" + host + "/feed";
    }

    JSONObject json() throws Exception {
        return new JSONObject().put("name", name).put("host", host).put("manual", manual);
    }

    static Pub of(JSONObject o) {
        return new Pub(o.optString("name"), o.optString("host"), o.optBoolean("manual"));
    }
}
