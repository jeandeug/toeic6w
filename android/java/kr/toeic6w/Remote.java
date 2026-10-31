package kr.toeic6w;

import android.content.Context;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Over-the-air updates: the page and the plan live in the public GitHub repo and are
 * fetched on app open and every few hours. Check records stay on the phone.
 */
final class Remote {
    private Remote() {}

    static final String BASE = "https://raw.githubusercontent.com/jeandeug/toeic6w/main/";
    static final String MARK = "<!--toeic6w-page-->";
    private static final long PLAN_EVERY_MS = 3L * 60L * 60L * 1000L;

    static String cachedPage(Context c) {
        File f = new File(c.getFilesDir(), "page.html");
        if (!f.exists()) return null;
        try {
            FileInputStream in = new FileInputStream(f);
            String s = new String(readAll(in), StandardCharsets.UTF_8);
            in.close();
            return s.contains(MARK) ? s : null;
        } catch (Exception e) {
            return null;
        }
    }

    interface PageChanged {
        void onPage(String html);
    }

    /** Fetches plan.json (and index.html when `page` is true) off the main thread. */
    static void sync(final Context c, final boolean page, final PageChanged cb, final Runnable done) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    long now = System.currentTimeMillis();
                    String plan = get(BASE + "plan.json?t=" + now);
                    if (plan != null) {
                        JSONObject p = new JSONObject(plan);
                        if (p.has("days") && p.has("exam")) {
                            Store.savePlan(c, plan);
                            Notifier.refresh(c);
                        }
                    }
                    if (page) {
                        String html = get(BASE + "index.html?t=" + now);
                        if (html != null && html.contains(MARK) && !html.equals(cachedPage(c))) {
                            FileOutputStream out = new FileOutputStream(new File(c.getFilesDir(), "page.html"));
                            out.write(html.getBytes(StandardCharsets.UTF_8));
                            out.close();
                            if (cb != null) cb.onPage(html);
                        }
                    }
                    Store.putString(c, "lastSync", String.valueOf(now));
                } catch (Exception ignored) {
                } finally {
                    if (done != null) done.run();
                }
            }
        }).start();
    }

    /** True when the plan has not been fetched for a few hours. */
    static boolean due(Context c) {
        String s = Store.getString(c, "lastSync");
        if (s == null) return true;
        try {
            return System.currentTimeMillis() - Long.parseLong(s) > PLAN_EVERY_MS;
        } catch (Exception e) {
            return true;
        }
    }

    private static String get(String url) {
        HttpURLConnection h = null;
        try {
            h = (HttpURLConnection) new URL(url).openConnection();
            h.setConnectTimeout(8000);
            h.setReadTimeout(10000);
            h.setUseCaches(false);
            h.setRequestProperty("Cache-Control", "no-cache");
            if (h.getResponseCode() != 200) return null;
            InputStream in = h.getInputStream();
            String s = new String(readAll(in), StandardCharsets.UTF_8);
            in.close();
            return s;
        } catch (Exception e) {
            return null;
        } finally {
            if (h != null) h.disconnect();
        }
    }

    private static byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
        return b.toByteArray();
    }
}
