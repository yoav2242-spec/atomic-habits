package com.yoav.atomic;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;

/**
 * Reading copies of articles, kept in the app's own private storage (one web archive per link).
 * Nothing about any article is built into the app: the list comes from the habits at run time and the
 * copies are made on the phone itself, over the network, the first time.
 */
final class Articles {
    /** Fewer characters than this is a menu, a block page or a paywall, not an article. */
    static final int MIN_TEXT = 1500;
    /** A web archive smaller than this cannot hold a real page. */
    static final long MIN_FILE = 8000;

    private Articles() {}

    private static File dir(Context c) {
        File d = new File(c.getFilesDir(), "articles");
        //noinspection ResultOfMethodCallIgnored
        d.mkdirs();
        return d;
    }

    private static String key(String url) {
        return UUID.nameUUIDFromBytes(url.getBytes(StandardCharsets.UTF_8)).toString();
    }

    static File file(Context c, String url) {
        return new File(dir(c), key(url) + ".mht");
    }

    private static File meta(Context c, String url) {
        return new File(dir(c), key(url) + ".len");
    }

    /** Records how much real text the saved copy has. Written only after the copy passed the checks. */
    static void writeMeta(Context c, String url, int length) {
        try (FileOutputStream o = new FileOutputStream(meta(c, url))) {
            o.write(String.valueOf(length).getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {
        }
    }

    /** Characters of real article text in the saved copy, or 0 when there is no trustworthy copy. */
    static int savedLength(Context c, String url) {
        File f = file(c, url), m = meta(c, url);
        if (!f.exists() || f.length() < MIN_FILE || !m.exists()) return 0;
        try (FileInputStream in = new FileInputStream(m)) {
            byte[] b = new byte[16];
            int n = in.read(b);
            int len = Integer.parseInt(new String(b, 0, Math.max(0, n), StandardCharsets.UTF_8).trim());
            return len >= MIN_TEXT ? len : 0;
        } catch (IOException | NumberFormatException e) {
            return 0;
        }
    }

    static boolean saved(Context c, String url) {
        return savedLength(c, url) > 0;
    }

    /** Only ordinary web pages; Polarsteps has its own app. */
    static boolean readable(String url) {
        if (url == null) return false;
        Uri u = Uri.parse(url);
        String s = u.getScheme(), h = u.getHost();
        return ("http".equals(s) || "https".equals(s)) && h != null && !h.toLowerCase(Locale.ROOT).endsWith("polarsteps.com");
    }

    private static final String[] BLOCK_WORDS = {
        "verify you are human", "captcha", "access denied", "unusual traffic", "enable javascript", "just a moment",
        "are you a robot", "checking your browser", "403 forbidden", "request blocked", "attention required",
        "pardon our interruption", "subscribe to continue", "subscribe to read", "sign in to read", "please enable cookies",
        "not a robot", "temporarily blocked", "error 403", "error 404", "page not found",
    };

    /**
     * Null when the page text looks like a real article; otherwise why it was refused. `head` is the title plus the
     * start of the text that is left on the page after everything except the article was hidden.
     */
    static String problem(int length, String head) {
        if (length < MIN_TEXT) return "קצר מדי (" + length + " תווים)";
        String h = head == null ? "" : head.toLowerCase(Locale.ROOT);
        for (String w : BLOCK_WORDS) if (h.contains(w)) return "דף חסימה (" + w + ")";
        return null;
    }

    /** Opens one article in the reader: the saved copy, or from the site the first time. */
    static Intent open(Context c, String url, String name) {
        return new Intent(c, ArticleActivity.class).setAction("read").putExtra("url", url).putExtra("name", name);
    }

    /** Saves every one of these that is not saved yet. */
    static Intent saveAll(Context c, String[] urls, String[] names) {
        return new Intent(c, ArticleActivity.class).setAction("all").putExtra("urls", urls).putExtra("names", names);
    }
}
