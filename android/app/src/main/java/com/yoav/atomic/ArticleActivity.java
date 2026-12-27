package com.yoav.atomic;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Reads an article from the phone. If there is no copy yet, it loads the article from its own site (in this
 * WebView, like a normal visit), checks that real article text is there, and keeps a web archive.
 * A page that looks like a block, a captcha or a paywall is never saved, and nothing tries to get around one.
 * Actions: "read" (one article) and "all" (save every article that is still missing).
 */
public class ArticleActivity extends Activity {
    /** Bring lazy pictures in and walk down the page once. */
    private static final String WALK = "(function(){document.querySelectorAll('img').forEach(function(i){i.loading='eager';"
            + "if(i.dataset.src&&!i.getAttribute('src'))i.src=i.dataset.src;if(i.dataset.srcset&&!i.srcset)i.srcset=i.dataset.srcset});"
            + "window.__w=0;var y=0,t=setInterval(function(){y+=innerHeight*.8;scrollTo(0,y);if(y>document.documentElement.scrollHeight||y>90000){clearInterval(t);scrollTo(0,0);window.__w=1}},120)})()";
    /** Leave only the article itself on the page. Gives back: length, then title, then the start of the text. */
    private static final String ONLY = "(function(){var best=null,n=0;document.querySelectorAll('article,main,[role=main]').forEach(function(e){var l=e.innerText.length;"
            + "if(l>n*1.15){best=e;n=l}});best=best||document.body;for(var e=best;e&&e!==document.body;e=e.parentElement)Array.prototype.forEach.call(e.parentElement.children,"
            + "function(x){if(x!==e&&x.tagName!=='STYLE'&&x.tagName!=='LINK')x.style.setProperty('display','none','important')});"
            + "document.documentElement.style.overflow='auto';document.body.style.overflow='auto';"
            + "var c=document.createElement('style');c.textContent='*{animation:none!important;transition:none!important;scroll-behavior:auto!important}';document.head.appendChild(c);"
            + "best.querySelectorAll('*').forEach(function(x){if(x.innerText&&x.innerText.length>40&&getComputedStyle(x).opacity<.5)x.style.setProperty('opacity','1','important')});"
            + "best.querySelectorAll('*').forEach(function(x){var p=getComputedStyle(x).position;if(p==='fixed')x.style.setProperty('display','none','important');"
            + "else if(p==='sticky')x.style.setProperty('position','static','important')});"
            + "if(!document.querySelector('meta[name=viewport]')){var m=document.createElement('meta');m.name='viewport';m.content='width=device-width,initial-scale=1';document.head.appendChild(m);"
            + "document.body.style.cssText+=';margin:16px;font-size:18px;line-height:1.55;overflow-wrap:anywhere'}scrollTo(0,0);"
            + "var t=best.innerText;return t.length+'\\u0001'+document.title+' '+t.slice(0,1000)})()";

    private static final class Item {
        final String url, name;
        Item(String url, String name) { this.url = url; this.name = name; }
    }

    private final Handler h = new Handler(Looper.getMainLooper());
    private final Deque<Item> queue = new ArrayDeque<>();
    private final List<String> failed = new ArrayList<>();
    private WebView web;
    private TextView title, note;
    private TextView again;
    private String url, name;
    private boolean all, live, broke, walking;
    private int total, turn;

    @SuppressLint("SetJavaScriptEnabled")
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        int p = (int) (12 * getResources().getDisplayMetrics().density);
        LinearLayout root = new LinearLayout(this), bar = new LinearLayout(this), words = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.w_card));
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(p, p / 2, p, p / 2);
        words.setOrientation(LinearLayout.VERTICAL);
        title = new TextView(this);
        title.setTextSize(18);
        title.setTextColor(getColor(R.color.w_ink));
        title.setMaxLines(1);
        note = new TextView(this);
        note.setTextSize(14);
        note.setTextColor(getColor(R.color.w_muted));
        again = Ui.pill(this, "לשמור שוב");
        again.setOnClickListener(v -> load());
        TextView out = Ui.pill(this, "סגירה");
        out.setOnClickListener(v -> finish());
        words.addView(title);
        words.addView(note);
        bar.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(again);
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(-2, -2);
        gap.setMarginStart(p / 2);
        bar.addView(out, gap);
        getWindow().setStatusBarColor(getColor(R.color.w_card));
        // Dark status-bar icons on the light theme, light icons on the dark one.
        if (getResources().getBoolean(R.bool.bars_light)) getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setDomStorageEnabled(true);
        s.setAllowContentAccess(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String scheme = r.getUrl().getScheme();
                if (!"http".equals(scheme) && !"https".equals(scheme)) return true;
                if (live && !r.hasGesture()) return false; // the site's own redirect
                try { startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl())); } catch (ActivityNotFoundException ignored) { }
                return true;
            }
            @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) { if (r.isForMainFrame()) broke = true; }
            @Override public void onReceivedHttpError(WebView v, WebResourceRequest r, WebResourceResponse e) { if (r.isForMainFrame()) broke = true; }
            @Override public void onPageFinished(WebView v, String u) { if (live) { int t = turn; h.postDelayed(() -> walk(t), 1500); } }
        });
        root.addView(bar);
        root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        start(getIntent());
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); start(i); }

    private void start(Intent i) {
        all = "all".equals(i.getAction());
        queue.clear();
        failed.clear();
        if (!all) {
            url = i.getStringExtra("url");
            name = i.getStringExtra("name");
            if (url == null || !Articles.readable(url)) { finish(); return; }
            title.setText(name);
            if (Articles.saved(this, url)) show(); else load();
            return;
        }
        String[] urls = i.getStringArrayExtra("urls"), names = i.getStringArrayExtra("names");
        List<Item> missing = new ArrayList<>();
        if (urls != null) {
            for (int k = 0; k < urls.length; k++) {
                if (!Articles.readable(urls[k]) || Articles.saved(this, urls[k]) || contains(missing, urls[k])) continue;
                missing.add(new Item(urls[k], names != null && k < names.length ? names[k] : urls[k]));
            }
        }
        queue.addAll(missing);
        total = queue.size();
        again.setVisibility(View.GONE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        next();
    }

    private static boolean contains(List<Item> l, String url) {
        for (Item it : l) if (it.url.equals(url)) return true;
        return false;
    }

    private void next() {
        Item g = queue.poll();
        if (g == null) {
            turn++;
            live = false;
            web.stopLoading();
            if (total == 0) { title.setText("כל הכתבות כבר שמורות"); note.setText("אפשר לקרוא אותן בלי אינטרנט"); return; }
            title.setText(failed.isEmpty() ? "כל הכתבות נשמרו" : "נשמרו " + (total - failed.size()) + " מתוך " + total);
            note.setText(failed.isEmpty() ? "אפשר לקרוא אותן בלי אינטרנט" : "לא נשמרו: " + String.join(" | ", failed));
            note.setMaxLines(12);
            return;
        }
        url = g.url;
        name = g.name;
        title.setText("שומר " + (total - queue.size()) + " מתוך " + total);
        load();
    }

    /** The copy on the phone. No scripts, and nothing is fetched. */
    private void show() {
        turn++;
        live = false;
        again.setVisibility(View.VISIBLE);
        note.setText("שמור בטלפון · " + Articles.savedLength(this, url) + " תווים");
        web.getSettings().setJavaScriptEnabled(false);
        web.getSettings().setBlockNetworkLoads(true);
        web.getSettings().setAllowFileAccess(true);
        web.loadUrl(Uri.fromFile(Articles.file(this, url)).toString());
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void load() {
        int t = ++turn;
        live = true;
        broke = false;
        walking = false;
        reason = null;
        again.setVisibility(View.GONE);
        note.setText("טוען ושומר: " + name);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setBlockNetworkLoads(false);
        web.getSettings().setJavaScriptEnabled(true);
        web.loadUrl(url);
        h.postDelayed(() -> { if (t == turn && live && !walking) walk(t); }, 25_000); // a page that never says it finished
        h.postDelayed(() -> { if (t == turn && live) end(false, "הדף לא נטען בזמן"); }, 75_000);
    }

    private String reason;

    private void walk(int t) {
        if (t != turn || walking) return;
        if (broke) { end(false, "שגיאת רשת או שהאתר סירב"); return; }
        walking = true;
        web.evaluateJavascript(WALK, null);
        h.postDelayed(() -> poll(t, 0), 1000);
    }

    private void poll(int t, int n) {
        if (t != turn) { walking = false; return; }
        web.evaluateJavascript("window.__w||0", r -> {
            if (!"1".equals(r) && n < 50) { h.postDelayed(() -> poll(t, n + 1), 500); return; }
            h.postDelayed(() -> web.evaluateJavascript(ONLY, res -> {
                if (t != turn) { walking = false; return; }
                int size = 0;
                String head = "";
                try {
                    String joined = new JSONArray("[" + res + "]").getString(0);
                    int cut = joined.indexOf('\u0001');
                    size = Integer.parseInt(joined.substring(0, cut));
                    head = joined.substring(cut + 1);
                } catch (JSONException | RuntimeException e) {
                    // leaves size 0: not saved
                }
                String bad = Articles.problem(size, head);
                if (bad != null) { walking = false; end(false, bad); return; }
                final int len = size;
                h.postDelayed(() -> keep(t, len), 800);
            }), 2000);
        });
    }

    private void keep(int t, int len) {
        walking = false;
        if (t != turn) return;
        File f = Articles.file(this, url), tmp = new File(f.getPath() + ".new.mht");
        web.saveWebArchive(tmp.getPath(), false, path -> {
            boolean ok = path != null && tmp.length() >= Articles.MIN_FILE && tmp.renameTo(f);
            if (ok) Articles.writeMeta(this, url, len);
            else if (tmp.exists()) tmp.delete();
            end(ok, ok ? null : "השמירה נכשלה");
        });
    }

    private void end(boolean ok, String why) {
        walking = false;
        if (all) {
            if (!ok) failed.add(name + " (" + why + ")");
            next();
            return;
        }
        if (ok || Articles.saved(this, url)) {
            show();
            if (!ok) note.setText("העדכון לא הצליח (" + why + "). זה העותק השמור");
            return;
        }
        turn++;
        live = false;
        again.setVisibility(View.VISIBLE);
        note.setText("לא נשמר: " + why + ". צריך אינטרנט, או שהאתר חסם");
    }

    @Override public void onBackPressed() { finish(); }

    @Override protected void onDestroy() {
        turn++;
        h.removeCallbacksAndMessages(null);
        web.destroy();
        super.onDestroy();
    }
}
