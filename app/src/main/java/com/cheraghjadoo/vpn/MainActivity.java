package com.cheraghjadoo.vpn;

import android.app.Activity;
import android.content.Intent;
import android.net.VpnService;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.ViewGroup;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.webkit.WebViewAssetLoader;
import androidx.webkit.WebViewClientCompat;

import com.wireguard.android.backend.GoBackend;
import com.wireguard.android.backend.Tunnel;
import com.wireguard.android.backend.Statistics;
import com.wireguard.config.Config;

import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.text.DateFormat;
import java.util.Date;

public class MainActivity extends Activity {
    private static final String APP_URL = "https://appassets.androidplatform.net/assets/index.html";
    private static final int PICK_CONFIG = 1001;
    private static final int VPN_PERMISSION = 1002;

    private static GoBackend backend;
    private static Config importedConfig;
    private static final ExecutorService executor = Executors.newSingleThreadExecutor();
    private static MainActivity activeActivity;

    private TextView statusView;
    private WebView webView;
    private WebViewAssetLoader assetLoader;
    private final Handler diagnosticHandler = new Handler(Looper.getMainLooper());
    private final Runnable diagnosticRunnable = new Runnable() {
        @Override public void run() {
            if (backend == null || importedConfig == null || activeActivity != MainActivity.this) return;
            executor.execute(() -> refreshDiagnostics());
            diagnosticHandler.postDelayed(this, 5000);
        }
    };

    private static final Tunnel tunnel = new Tunnel() {
        @Override
        public String getName() {
            return "CheraghJadoo";
        }

        @Override
        public void onStateChange(State state) {
            MainActivity activity = activeActivity;
            if (activity != null) {
                activity.runOnUiThread(() -> activity.showStatus(
                    state == State.UP ? "VPN متصل است" : "VPN قطع است"));
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        activeActivity = this;

        if (backend == null) {
            try {
                backend = new GoBackend(getApplicationContext());
            } catch (Exception e) {
                Toast.makeText(this, "راه‌اندازی موتور WireGuard ناموفق بود.", Toast.LENGTH_LONG).show();
            }
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.VERTICAL);
        controls.setPadding(16, 12, 16, 12);

        statusView = new TextView(this);
        statusView.setText("ابتدا فایل تنظیمات WireGuard را وارد کنید.");
        statusView.setTextSize(16);
        controls.addView(statusView);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);

        Button importButton = new Button(this);
        importButton.setText("وارد کردن فایل");
        importButton.setOnClickListener(v -> chooseConfig());
        buttons.addView(importButton, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        Button connectButton = new Button(this);
        connectButton.setText("اتصال");
        connectButton.setOnClickListener(v -> requestVpnPermission());
        buttons.addView(connectButton, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        Button disconnectButton = new Button(this);
        disconnectButton.setText("قطع");
        disconnectButton.setOnClickListener(v -> disconnectVpn());
        buttons.addView(disconnectButton, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        controls.addView(buttons);
        root.addView(controls);

        assetLoader = new WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
            .build();

        webView = new WebView(this);
        webView.setWebViewClient(new WebViewClientCompat() {
            @Override
            public android.webkit.WebResourceResponse shouldInterceptRequest(
                    WebView view, WebResourceRequest request) {
                return assetLoader.shouldInterceptRequest(request.getUrl());
            }
        });
        webView.setWebChromeClient(new WebChromeClient());
        webView.getSettings().setJavaScriptEnabled(true);
        webView.getSettings().setDomStorageEnabled(true);
        webView.getSettings().setAllowFileAccess(false);
        webView.getSettings().setAllowContentAccess(false);
        root.addView(webView, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        setContentView(root);

        if (savedInstanceState == null) {
            webView.loadUrl(APP_URL);
        } else {
            webView.restoreState(savedInstanceState);
        }

        if (importedConfig != null) showStatus("فایل تنظیمات آماده است؛ برای اتصال بزنید.");
    }

    private void chooseConfig() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(intent, PICK_CONFIG);
    }

    private void requestVpnPermission() {
        if (backend == null) {
            showStatus("موتور VPN راه‌اندازی نشده است.");
            return;
        }
        if (importedConfig == null) {
            showStatus("ابتدا فایل تنظیمات WireGuard را وارد کنید.");
            return;
        }
        Intent permissionIntent = VpnService.prepare(this);
        if (permissionIntent != null) {
            startActivityForResult(permissionIntent, VPN_PERMISSION);
        } else {
            connectVpn();
        }
    }

    private void connectVpn() {
        showStatus("در حال اتصال...");
        executor.execute(() -> {
            try {
                Tunnel.State actualState = backend.setState(tunnel, Tunnel.State.UP, importedConfig);
                runOnUiThread(() -> showStatus(actualState == Tunnel.State.UP ? "تونل روشن شد؛ در حال بررسی ارتباط با سرور..." : "تونل روشن نشد: " + actualState));
                diagnosticHandler.removeCallbacks(diagnosticRunnable);
                diagnosticHandler.postDelayed(diagnosticRunnable, 2500);
            } catch (Exception e) {
                runOnUiThread(() -> showStatus("اتصال انجام نشد: " +
                    (e.getMessage() == null ? "خطای نامشخص" : e.getMessage())));
            }
        });
    }

    private void refreshDiagnostics() {
        try {
            Tunnel.State state = backend.getState(tunnel);
            if (state != Tunnel.State.UP) {
                runOnUiThread(() -> showStatus("وضعیت تونل: " + state));
                return;
            }
            Statistics stats = backend.getStatistics(tunnel);
            long rx = stats.totalRx();
            long tx = stats.totalTx();
            long handshake = 0L;
            for (com.wireguard.crypto.Key peerKey : stats.peers()) {
                Statistics.PeerStats peerStats = stats.peer(peerKey);
                if (peerStats != null) {
                    handshake = Math.max(handshake, peerStats.latestHandshakeEpochMillis());
                }
            }
            final long lastHandshake = handshake;
            final String details = "تونل روشن است\nدریافت: " + formatBytes(rx) + " | ارسال: " + formatBytes(tx)
                + (lastHandshake > 0
                    ? "\nآخرین ارتباط با سرور: " + DateFormat.getDateTimeInstance().format(new Date(lastHandshake))
                    : "\nهنوز ارتباط (Handshake) با سرور ثبت نشده است.");
            runOnUiThread(() -> showStatus(details));
        } catch (Exception e) {
            String error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            runOnUiThread(() -> showStatus("خطا در بررسی VPN: " + error));
        }
    }

    private String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " بایت";
        if (bytes < 1024 * 1024) return String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0);
        return String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
    }

    private void disconnectVpn() {
        diagnosticHandler.removeCallbacks(diagnosticRunnable);
        if (backend == null) return;
        showStatus("در حال قطع اتصال...");
        executor.execute(() -> {
            try {
                backend.setState(tunnel, Tunnel.State.DOWN, null);
                runOnUiThread(() -> showStatus("VPN قطع است."));
            } catch (Exception e) {
                runOnUiThread(() -> showStatus("قطع اتصال ناموفق بود."));
            }
        });
    }

    private void showStatus(String message) {
        if (statusView != null) statusView.setText(message);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == VPN_PERMISSION) {
            if (resultCode == RESULT_OK) connectVpn();
            else showStatus("اجازه اتصال VPN داده نشد.");
            return;
        }

        if (requestCode == PICK_CONFIG && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri == null) return;
            showStatus("در حال بررسی فایل تنظیمات...");
            executor.execute(() -> {
                try (InputStream input = getContentResolver().openInputStream(uri)) {
                    if (input == null) throw new IllegalStateException("فایل خوانده نشد");
                    Config parsed = Config.parse(input);
                    importedConfig = parsed;
                    runOnUiThread(() -> showStatus("فایل تنظیمات با موفقیت وارد شد."));
                } catch (Exception e) {
                    runOnUiThread(() -> showStatus("فایل معتبر WireGuard نیست یا قابل خواندن نیست."));
                }
            });
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        if (webView != null) webView.saveState(outState);
        super.onSaveInstanceState(outState);
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        diagnosticHandler.removeCallbacks(diagnosticRunnable);
        if (activeActivity == this) activeActivity = null;
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}