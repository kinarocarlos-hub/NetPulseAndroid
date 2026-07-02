package com.onesmus.netpulse.ui;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.onesmus.netpulse.R;
import com.onesmus.netpulse.notification.AppContext;
import com.onesmus.netpulse.notification.NotificationHelper;
import com.onesmus.netpulse.server.ApiServerService;
import com.onesmus.netpulse.vpn.NetPulseVpnService;

public class MainActivity extends AppCompatActivity {

    private WebView webView;

    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (!isGranted) {
                    Toast.makeText(this, "Notification permission denied — status bar updates disabled", Toast.LENGTH_SHORT).show();
                }
            });

    private final ActivityResultLauncher<Intent> vpnPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK) {
                    startVpn();
                } else {
                    Toast.makeText(this, "VPN permission denied — capture disabled", Toast.LENGTH_LONG).show();
                }
            });

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        
        AppContext.init(this);
        NotificationHelper.createChannel(this);

        webView = findViewById(R.id.webView);
        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setAllowFileAccess(true);
        ws.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        ws.setCacheMode(WebSettings.LOAD_DEFAULT);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return false;
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, android.webkit.WebResourceError error) {
                android.util.Log.e("NetPulse", "WebView error: " + error.getDescription());
                view.loadUrl("file:///android_asset/offline.html");
            }
        });
        webView.setWebChromeClient(new android.webkit.WebChromeClient());

        // Start local API server
        startForegroundService(new Intent(this, ApiServerService.class));

        // Request notification permission on Android 13+
        requestNotificationPermission();

        // Request VPN permission then start capture
        requestVpnPermission();

        // Load the dashboard — wait a moment for Spark to bind
        webView.postDelayed(() -> webView.loadUrl("http://localhost:8080"), 1500);
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS);
            }
        }
    }

    private void requestVpnPermission() {
        Intent intent = VpnService.prepare(this);
        if (intent != null) {
            vpnPermissionLauncher.launch(intent);
        } else {
            startVpn();
        }
    }

    private void startVpn() {
        Intent vpnIntent = new Intent(this, NetPulseVpnService.class);
        vpnIntent.setAction(NetPulseVpnService.ACTION_START);
        startForegroundService(vpnIntent);
    }

    @Override
    public void onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        stopService(new Intent(this, NetPulseVpnService.class));
        stopService(new Intent(this, ApiServerService.class));
        super.onDestroy();
    }
}
