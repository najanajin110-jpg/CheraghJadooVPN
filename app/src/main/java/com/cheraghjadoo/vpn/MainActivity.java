package com.cheraghjadoo.vpn;

import android.app.Activity;
import android.content.Intent;
import android.net.VpnService;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import com.wireguard.android.backend.GoBackend;
import com.wireguard.android.backend.Tunnel;
import com.wireguard.config.Config;

import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int PICK_CONFIG = 1001;
    private static final int VPN_PERMISSION = 1002;
    private static GoBackend backend;
    private static Config importedConfig;
    private static final ExecutorService executor = Executors.newSingleThreadExecutor();
    private static MainActivity activeActivity;
    private WebView webView;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private static final Tunnel tunnel = new Tunnel() {
        @Override public String getName() { return "NovaShieldWireGuard"; }
        @Override public void onStateChange(State state) {
            MainActivity a = activeActivity;
            if (a != null) a.runOnUiThread(() ->
                a.showStatus(state == State.UP ? "VPN تونل روشن است" : "VPN قطع است"));
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        activeActivity = this;
        getWindow().setStatusBarColor(android.graphics.Color.rgb(3, 5, 17));
        getWindow().setNavigationBarColor(android.graphics.Color.rgb(3, 5, 17));
        if (backend == null) {
            try { backend = new GoBackend(getApplicationContext()); }
            catch (Exception e) { Toast.makeText(this, "راه‌اندازی WireGuard ناموفق بود.", Toast.LENGTH_LONG).show(); }
        }

        webView = new WebView(this);
        webView.setBackgroundColor(android.graphics.Color.rgb(3, 5, 17));
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                return !("file".equals(uri.getScheme()) && uri.getPath() != null
                    && uri.getPath().startsWith("/android_asset/"));
            }
        });
        webView.getSettings().setJavaScriptEnabled(true);
        webView.getSettings().setDomStorageEnabled(true);
        webView.getSettings().setAllowFileAccess(true);
        webView.getSettings().setAllowContentAccess(false);
        webView.getSettings().setAllowFileAccessFromFileURLs(false);
        webView.getSettings().setAllowUniversalAccessFromFileURLs(false);
        webView.addJavascriptInterface(new AndroidBridge(), "AndroidBridge");
        setContentView(webView);
        if (savedInstanceState != null) {
            if (!webView.restoreState(savedInstanceState).equals(null)) { /* restored */ }
        }
        if (savedInstanceState == null || webView.getUrl() == null)
            webView.loadUrl("file:///android_asset/index.html");
    }

    private final class AndroidBridge {
        @JavascriptInterface public void importConfig() {
            runOnUiThread(() -> {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                startActivityForResult(i, PICK_CONFIG);
            });
        }
        @JavascriptInterface public void connectVpn() { runOnUiThread(() -> requestVpnPermission()); }
        @JavascriptInterface public void disconnectVpn() { runOnUiThread(() -> stopVpn()); }
    }

    private void requestVpnPermission() {
        if (backend == null) { showStatus("موتور WireGuard در دسترس نیست."); return; }
        if (importedConfig == null) { showStatus("ابتدا فایل کانفیگ معتبر WireGuard را وارد کنید."); return; }
        Intent permission = VpnService.prepare(this);
        if (permission != null) startActivityForResult(permission, VPN_PERMISSION);
        else connectVpn();
    }

    private void connectVpn() {
        showStatus("در حال برقراری تونل WireGuard...");
        executor.execute(() -> {
            try {
                Tunnel.State state = backend.setState(tunnel, Tunnel.State.UP, importedConfig);
                runOnUiThread(() -> showStatus(state == Tunnel.State.UP
                    ? "تونل WireGuard روشن شد؛ منتظر handshake سرور..." : "اتصال برقرار نشد: " + state));
            } catch (Exception e) {
                String message = e.getMessage() == null ? "خطای نامشخص" : e.getMessage();
                runOnUiThread(() -> showStatus("خطای اتصال VPN: " + message));
            }
        });
    }

    private void stopVpn() {
        if (backend == null) return;
        showStatus("در حال قطع تونل...");
        executor.execute(() -> {
            try {
                backend.setState(tunnel, Tunnel.State.DOWN, null);
                runOnUiThread(() -> showStatus("VPN قطع شد."));
            } catch (Exception e) {
                runOnUiThread(() -> showStatus("قطع VPN ناموفق بود."));
            }
        });
    }

    private void showStatus(String message) {
        if (webView != null) {
            String safe = message.replace("\\", "\\\\").replace("'", "\\'").replace("\n", " ");
            webView.post(() -> webView.evaluateJavascript("onNativeStatus('" + safe + "')", null));
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == VPN_PERMISSION) {
            if (resultCode == RESULT_OK) connectVpn();
            else showStatus("مجوز VPN داده نشد.");
            return;
        }
        if (requestCode == PICK_CONFIG && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri == null) return;
            showStatus("در حال بررسی فایل کانفیگ...");
            executor.execute(() -> {
                try (InputStream in = getContentResolver().openInputStream(uri)) {
                    if (in == null) throw new IllegalStateException("empty file");
                    Config parsed = Config.parse(in);
                    importedConfig = parsed;
                    runOnUiThread(() -> showStatus("کانفیگ WireGuard با موفقیت وارد شد. اکنون اتصال VPN را بزنید."));
                } catch (Exception e) {
                    runOnUiThread(() -> showStatus("فایل انتخابی کانفیگ معتبر WireGuard نیست."));
                }
            });
        }
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        if (webView != null) webView.saveState(outState);
        super.onSaveInstanceState(outState);
    }

    @Override public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }

    @Override protected void onDestroy() {
        if (activeActivity == this) activeActivity = null;
        if (webView != null) { webView.removeJavascriptInterface("AndroidBridge"); webView.destroy(); webView = null; }
        super.onDestroy();
    }
}