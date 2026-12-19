package io.github.gofishygo.superstack;

import org.json.JSONObject;

/** One article's details. Its text lives in its own file (see Store). */
final class Post {
    String id, host, pub, title, subtitle, author, link;
    long date;
    int words;
    String html;   // only while it is being fetched; never kept in memory afterwards

    JSONObject json() throws Exception {
        return new JSONObject().put("id", id).put("host", host).put("pub", pub).put("title", title)
                .put("subtitle", subtitle).put("author", author).put("link", link).put("date", date).put("words", words);
    }

    static Post of(JSONObject o) {
        Post p = new Post();
        p.id = o.optString("id");
        p.host = o.optString("host");
        p.pub = o.optString("pub");
        p.title = o.optString("title");
        p.subtitle = o.optString("subtitle");
        p.author = o.optString("author");
        p.link = o.optString("link");
        p.date = o.optLong("date");
        p.words = o.optInt("words");
        return p;
    }

    /** Under a minute's reading: a note, a link, or the stub of a paid post. */
    boolean brief() {
        return words < 230;
    }

    int minutes() {
        return Math.max(1, Math.round(words / 230f));
    }
}
