package io.github.gofishygo.superstack;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Plain HTTP GETs over the tablet's own Wi-Fi. */
final class Net {
    private static final int MAX = 12 * 1024 * 1024;

    static byte[] getBytes(String url) throws Exception {
        return getBytes(url, 0);
    }

    private static byte[] getBytes(String url, int hops) throws Exception {
        if (hops > 5) throw new Exception("too many redirects");
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setConnectTimeout(15000);
            c.setReadTimeout(25000);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 10) SuperStack");
            c.setRequestProperty("Accept", "*/*");
            int code = c.getResponseCode();
            if (code >= 300 && code < 400) {   // a hop between http and https is not followed automatically
                String to = c.getHeaderField("Location");
                if (to != null) return getBytes(new URL(new URL(url), to).toString(), hops + 1);
            }
            if (code != 200) throw new Exception("HTTP " + code);
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] b = new byte[16384];
                int n;
                while ((n = in.read(b)) > 0) {
                    out.write(b, 0, n);
                    if (out.size() > MAX) throw new Exception("too large");
                }
                return out.toByteArray();
            }
        } finally {
            c.disconnect();
        }
    }

    static String get(String url) throws Exception {
        return new String(getBytes(url), StandardCharsets.UTF_8);
    }
}
