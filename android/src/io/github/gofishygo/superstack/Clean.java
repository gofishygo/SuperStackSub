package io.github.gofishygo.superstack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Turns Substack's web HTML into the plain reading HTML the page layout understands. */
final class Clean {
    private static final Pattern IMG = Pattern.compile("(?is)<img\\b[^>]*?\\bsrc=\"([^\"]+)\"[^>]*>");
    private static final Pattern EMBED = Pattern.compile("(?is)<(?:span|div) class=\"(mention-wrap|twitter-embed|image-gallery-embed|native-video-embed)[^\"]*\"[^>]*?data-attrs=\"([^\"]*)\"[^>]*>");
    private static final Pattern ENTITY = Pattern.compile("&(#x?[0-9a-fA-F]+|[a-zA-Z]+);");
    private static final Pattern NOTE = Pattern.compile("(?is)<a\\b[^>]*\\bhref=\"#footnote-anchor-(\\d+)\"[^>]*>.*?</a>\\s*<div class=\"footnote-content\">(.*?)</div>\\s*</div>");
    private static final Pattern LIST = Pattern.compile("(?i)<(/?)(ol|ul|li)\\b[^>]*>");

    static String html(String h) {
        h = embeds(h);
        h = h.replaceAll("(?is)<(script|style|svg|button|form|iframe|video|audio)\\b[^>]*>.*?</\\1>", "");
        h = h.replaceAll("(?is)<(source|input|iframe)\\b[^>]*>", "");
        h = h.replaceAll("(?is)<p class=\"button-wrapper\".*?</p>", "");
        h = h.replaceAll("(?is)<p class=\"cta-caption\".*?</p>", "");
        h = h.replaceAll("(?is)<a class=\"image-link[^>]*>", "");
        h = h.replaceAll("(?is)<figcaption[^>]*>(.*?)</figcaption>", "<p><small><i>$1</i></small></p>");
        h = h.replaceAll("(?is)<div class=\"pullquote\">(.*?)</div>", "<blockquote>$1</blockquote>");
        h = h.replaceAll("(?i)<hr[^>]*>", "<p>* * *</p>");
        // The notes at the end: a rule above the first, and each number on the same line as its text.
        h = h.replaceFirst("(?i)<div class=\"footnote\"", "<p>* * *</p><div class=\"footnote\"");
        h = h.replaceAll("(?is)<a\\b[^>]*\\bhref=\"#footnote-anchor-(\\d+)\"[^>]*>.*?</a>\\s*<div class=\"footnote-content\">\\s*<p\\b[^>]*>",
                "<p><a href=\"#footnote-anchor-$1\">$1</a>&nbsp;&nbsp;");
        h = h.replaceAll("(?is)<li\\b[^>]*>\\s*<p\\b[^>]*>", "<li>");
        h = h.replaceAll("(?is)</p>\\s*</li>", "</li>");
        // Numbered lists are written out as "1. 2. 3."; a list inside another keeps its own count (or its bullets).
        Matcher m = LIST.matcher(h);
        StringBuffer sb = new StringBuffer();
        java.util.ArrayDeque<int[]> open = new java.util.ArrayDeque<>();   // per open list: items so far, or -1 for bullets
        while (m.find()) {
            boolean end = !m.group(1).isEmpty(), ol = m.group(2).equalsIgnoreCase("ol");
            String put = m.group();
            if (!m.group(2).equalsIgnoreCase("li")) {
                if (!end) open.push(new int[]{ol ? 0 : -1});
                else if (!open.isEmpty()) open.pop();
                if (ol) put = "";
            } else if (!open.isEmpty() && open.peek()[0] >= 0) {
                put = end ? "</p>" : "<p>" + ++open.peek()[0] + ".&nbsp;";
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(put));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /** The text of each footnote, as reading HTML, by its number. */
    static Map<String, String> notes(String raw) {
        Map<String, String> out = new HashMap<>();
        Matcher m = NOTE.matcher(raw);
        while (m.find()) out.put(m.group(1), html(m.group(2)));
        return out;
    }

    /** Substack leaves names, tweets, galleries and videos as data for its own scripts; write them out as text. */
    private static String embeds(String h) {
        Matcher m = EMBED.matcher(h);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String add = "";
            try {
                org.json.JSONObject o = new org.json.JSONObject(text(m.group(2)));
                String kind = m.group(1);
                if (kind.equals("mention-wrap")) {
                    add = esc(o.optString("name"));
                } else if (kind.equals("twitter-embed")) {
                    add = "<blockquote><p>" + esc(o.optString("full_text")).replace("\n", "<br>") + "</p><p><small>"
                            + esc(o.optString("name")) + " on X</small></p></blockquote>";
                } else if (kind.equals("image-gallery-embed")) {
                    org.json.JSONObject g = o.optJSONObject("gallery");
                    org.json.JSONArray a = g == null ? null : g.optJSONArray("images");
                    StringBuilder im = new StringBuilder();
                    for (int i = 0; a != null && i < a.length(); i++)
                        im.append("<p><img src=\"").append(esc(a.getJSONObject(i).optString("src"))).append("\"></p>");
                    if (g != null && !g.optString("caption").isEmpty()) im.append("<p><small><i>").append(esc(g.optString("caption"))).append("</i></small></p>");
                    add = im.toString();
                } else {
                    add = "<p><small><i>(A video. It can be watched in the post on the web.)</i></small></p>";
                }
            } catch (Exception ignored) {
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(m.group() + add));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    /** Plain words from a feed field: tags dropped, entities such as &amp;#8217; turned into their characters. */
    static String text(String s) {
        Matcher m = ENTITY.matcher(s.replaceAll("<[^>]+>", ""));
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String e = m.group(1), r = m.group();
            try {
                if (e.startsWith("#x") || e.startsWith("#X")) r = new String(Character.toChars(Integer.parseInt(e.substring(2), 16)));
                else if (e.startsWith("#")) r = new String(Character.toChars(Integer.parseInt(e.substring(1))));
                else if (e.equals("amp")) r = "&";
                else if (e.equals("quot")) r = "\"";
                else if (e.equals("apos")) r = "'";
                else if (e.equals("lt")) r = "<";
                else if (e.equals("gt")) r = ">";
                else if (e.equals("nbsp")) r = " ";
            } catch (Exception ignored) {
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(r));
        }
        m.appendTail(sb);
        return sb.toString().trim();
    }

    /** Addresses of the pictures in the text, in order, as they are written in the page. */
    static List<String> images(String h, int max) {
        List<String> out = new ArrayList<>();
        Matcher m = IMG.matcher(h);
        while (m.find() && out.size() < max) {
            String src = unescape(m.group(1));
            if (src.startsWith("http") && !out.contains(src)) out.add(src);
        }
        return out;
    }

    /** Drops every picture that isn't in {@code keep}, so nothing is drawn as a broken-image box. */
    static String keepImages(String h, Set<String> keep) {
        Matcher m = IMG.matcher(h);
        StringBuffer sb = new StringBuffer();
        while (m.find())
            m.appendReplacement(sb, keep.contains(unescape(m.group(1))) ? Matcher.quoteReplacement(m.group()) : "");
        m.appendTail(sb);
        return sb.toString();
    }

    static String unescape(String s) {
        return s.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'");
    }

    static int words(String h) {
        String t = h.replaceAll("(?is)<(script|style|svg|button|form)\\b[^>]*>.*?</\\1>", " ").replaceAll("<[^>]+>", " ").trim();
        return t.isEmpty() ? 0 : t.split("\\s+").length;
    }
}
