package com.abeesai.app;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebResourceRequest;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.content.Intent;
import android.content.ClipboardManager;
import android.content.ClipData;
import android.content.Context;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private WebView webView;
    private final ExecutorService executor =
        Executors.newSingleThreadExecutor();

    private static final String API =
        "https://abees-ai.onrender.com/chat";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        webView = new WebView(this);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(false);

        webView.addJavascriptInterface(new AppBridge(), "ABEES");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(
                    WebView view, WebResourceRequest request) {
                String url = request.getUrl().toString();
                return !url.startsWith(
                    "file:///android_asset/");
            }
        });

        setContentView(webView);
        webView.loadUrl("file:///android_asset/index.html");
    }

    public class AppBridge {
        @JavascriptInterface
        public void sendMessage(String message, String callbackId) {
            executor.execute(() -> {
                String answer;
                HttpURLConnection connection = null;

                try {
                    URL url = new URL(API);
                    connection =
                        (HttpURLConnection) url.openConnection();

                    connection.setRequestMethod("POST");
                    connection.setConnectTimeout(20000);
                    connection.setReadTimeout(60000);
                    connection.setDoOutput(true);
                    connection.setRequestProperty(
                        "Content-Type",
                        "application/json; charset=UTF-8");
                    connection.setRequestProperty(
                        "Accept", "application/json");

                    JSONObject body = new JSONObject();
                    body.put("message", message);

                    try (OutputStream out =
                            connection.getOutputStream()) {
                        out.write(body.toString().getBytes(
                            StandardCharsets.UTF_8));
                    }

                    int status = connection.getResponseCode();
                    InputStream stream =
                        status >= 200 && status < 300
                        ? connection.getInputStream()
                        : connection.getErrorStream();

                    StringBuilder result = new StringBuilder();

                    if (stream != null) {
                        try (BufferedReader reader =
                            new BufferedReader(new InputStreamReader(
                                stream, StandardCharsets.UTF_8))) {
                            String line;
                            while ((line = reader.readLine()) != null) {
                                result.append(line);
                            }
                        }
                    }

                    JSONObject response =
                        new JSONObject(result.toString());

                    answer = response.optString(
                        "reply", "ABEES AI jawaab ma helin.");

                    if (status < 200 || status >= 300) {
                        answer = "Server error: " + answer;
                    }

                } catch (Exception e) {
                    answer = "Xiriirka ABEES AI wuu fashilmay. "
                        + "Hubi internet-ka oo mar kale isku day.";
                } finally {
                    if (connection != null) {
                        connection.disconnect();
                    }
                }

                final String finalAnswer = answer;

                webView.post(() -> {
                    String js = "window.onNativeReply("
                        + JSONObject.quote(callbackId) + ","
                        + JSONObject.quote(finalAnswer) + ")";
                    webView.evaluateJavascript(js, null);
                });
            });
        }

        @JavascriptInterface
        public void copyText(String value) {
            runOnUiThread(() -> {
                ClipboardManager clipboard =
                    (ClipboardManager) getSystemService(
                        Context.CLIPBOARD_SERVICE);
                clipboard.setPrimaryClip(
                    ClipData.newPlainText("ABEES AI", value));
            });
        }

        @JavascriptInterface
        public void shareText(String value) {
            runOnUiThread(() -> {
                Intent intent = new Intent(Intent.ACTION_SEND);
                intent.setType("text/plain");
                intent.putExtra(Intent.EXTRA_TEXT, value);
                startActivity(Intent.createChooser(
                    intent, "Share"));
            });
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.removeJavascriptInterface("ABEES");
            webView.destroy();
        }
        executor.shutdownNow();
        super.onDestroy();
    }
}
