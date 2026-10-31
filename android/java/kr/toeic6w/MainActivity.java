package kr.toeic6w;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/** One screen: the study page in a WebView, with a small bridge to native storage. */
public class MainActivity extends Activity {
    private WebView web;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Notifier.ensureChannels(this);
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            try {
                requestPermissions(new String[] {"android.permission.POST_NOTIFICATIONS"}, 1);
            } catch (Exception ignored) {
            }
        }

        getWindow().setStatusBarColor(Color.parseColor("#F6F5F8"));
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);

        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#F6F5F8"));
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setTextZoom(100);
        ws.setAllowFileAccess(true);
        web.addJavascriptInterface(new Bridge(getApplicationContext()), "Android");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl();
                if ("file".equals(u.getScheme())) return false;
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, u));
                } catch (Exception ignored) {
                }
                return true;
            }
        });
        setContentView(web);
        String cached = Remote.cachedPage(this);
        if (cached != null) show(cached);
        else web.loadUrl("file:///android_asset/index.html");
    }

    private void show(String html) {
        web.loadDataWithBaseURL("file:///android_asset/", html, "text/html", "utf-8", null);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Notifier.refresh(getApplicationContext());
        if (web != null) web.evaluateJavascript("window.__reload&&window.__reload()", null);
        Remote.sync(getApplicationContext(), true, new Remote.PageChanged() {
            @Override
            public void onPage(final String html) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (web != null) show(html);
                    }
                });
            }
        }, null);
    }

    @Override
    public void onBackPressed() {
        moveTaskToBack(true);
    }

    final class Bridge {
        private final Context c;

        Bridge(Context c) {
            this.c = c;
        }

        @JavascriptInterface
        public String load() {
            return Store.stateRaw(c);
        }

        @JavascriptInterface
        public void save(String json) {
            Store.saveState(c, json);
            Notifier.refresh(c);
        }

        @JavascriptInterface
        public void setPlan(String json) {
            Store.savePlan(c, json);
            Notifier.refresh(c);
        }

        @JavascriptInterface
        public int screenMinutes() {
            return ScreenTime.minutesToday(c);
        }

        @JavascriptInterface
        public void openUsageSettings() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:" + getPackageName())));
                    } catch (Exception e) {
                        try {
                            startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
                        } catch (Exception ignored) {
                        }
                    }
                }
            });
        }
    }
}
