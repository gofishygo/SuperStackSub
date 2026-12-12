package io.github.gofishygo.superstack;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.io.ByteArrayInputStream;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import javax.xml.parsers.DocumentBuilderFactory;

/** Reads a publication's RSS feed: the title of the publication and its latest posts, text included. */
final class Rss {
    String title = "";
    final List<Post> posts = new ArrayList<>();

    static Rss parse(byte[] xml, String host) throws Exception {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(false);
        f.setCoalescing(true);
        Document d = f.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
        Rss r = new Rss();
        NodeList ch = d.getElementsByTagName("channel");
        if (ch.getLength() > 0) r.title = Clean.text(child((Element) ch.item(0), "title"));
        NodeList items = d.getElementsByTagName("item");
        SimpleDateFormat fmt = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US);
        for (int i = 0; i < items.getLength(); i++) {
            Element it = (Element) items.item(i);
            Post p = new Post();
            p.host = host;
            p.pub = r.title;
            p.title = Clean.text(child(it, "title"));
            p.subtitle = Clean.text(child(it, "description"));
            p.link = child(it, "link");
            p.author = Clean.text(child(it, "dc:creator"));
            p.html = child(it, "content:encoded");
            if (p.html.isEmpty() || p.link.isEmpty()) continue;   // a podcast-only or empty entry
            try {
                Date when = fmt.parse(child(it, "pubDate"));
                p.date = when == null ? 0 : when.getTime();
            } catch (Exception e) {
                p.date = 0;
            }
            p.words = Clean.words(p.html);
            p.id = md5(p.link);
            r.posts.add(p);
        }
        return r;
    }

    private static String child(Element e, String tag) {
        for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling())
            if (n instanceof Element && tag.equals(n.getNodeName())) {
                String s = n.getTextContent();
                return s == null ? "" : s.trim();
            }
        return "";
    }

    static String md5(String s) throws Exception {
        byte[] b = MessageDigest.getInstance("MD5").digest(s.getBytes("UTF-8"));
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format("%02x", x));
        return sb.toString();
    }
}
