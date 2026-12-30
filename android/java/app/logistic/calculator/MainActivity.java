package app.logistic.calculator;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.ByteArrayInputStream;
import java.io.IOException;

/** Показывает index.html из самого приложения. В сеть пускает только к общей базе. */
public class MainActivity extends Activity {
    private static final String HOST = "app.local";
    private WebView web;
    private long opened;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        open(state);
    }

    private void open(Bundle state) {
        opened = SystemClock.elapsedRealtime();
        web = new WebView(this);
        web.setBackgroundColor(getColor(R.color.cream));
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        // Страница уже крупная: системное увеличение шрифта учитываем, но в пределах вёрстки.
        s.setTextZoom(Math.min(115, Math.round(getResources().getConfiguration().fontScale * 100)));

        web.addJavascriptInterface(new Bridge(), "AndroidApp");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                return serve(r.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                return !HOST.equals(r.getUrl().getHost());
            }

            /** Android закрыл страницу (обычно не хватило памяти): открываем её заново, данные уже на диске. */
            @Override
            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                boolean again = SystemClock.elapsedRealtime() - opened > 3000;
                setContentView(new View(MainActivity.this));
                v.destroy();
                web = null;
                if (again) open(null);
                else finish();
                return true;
            }
        });
        if (state == null || web.restoreState(state) == null) web.loadUrl("https://" + HOST + "/index.html");
    }

    private WebResourceResponse serve(Uri url) {
        String sync = getString(R.string.sync_host), host = url.getHost();
        // Firebase может перевести на соседний сервер того же домена.
        if (!sync.isEmpty() && host != null && "https".equals(url.getScheme())
                && (host.equals(sync) || host.endsWith(".firebaseio.com") || host.endsWith(".firebasedatabase.app"))) return null;
        String path = url.getPath();
        if (HOST.equals(url.getHost()) && path != null && path.length() > 1) {
            String type = path.endsWith(".html") ? "text/html" : path.endsWith(".css") ? "text/css" : "font/woff2";
            try {
                return new WebResourceResponse(type, "utf-8", getAssets().open(path.substring(1)));
            } catch (IOException ignored) {
                // нет такого файла: ниже ответим 404
            }
        }
        return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", null, new ByteArrayInputStream(new byte[0]));
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (web != null) web.saveState(out);
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (web != null) web.destroy();
        super.onDestroy();
    }

    /** Методы, доступные странице. commit() пишет на диск сразу, чтобы товар не пропал при закрытии. */
    private final class Bridge {
        private final SharedPreferences prefs = getSharedPreferences("items", MODE_PRIVATE);

        @JavascriptInterface
        public String load(String key) {
            return prefs.getString(key, null);
        }

        @JavascriptInterface
        public boolean save(String key, String value) {
            return prefs.edit().putString(key, value).commit();
        }

        @JavascriptInterface
        public void copy(String text) {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("Таблица товаров", text));
        }
    }
}
