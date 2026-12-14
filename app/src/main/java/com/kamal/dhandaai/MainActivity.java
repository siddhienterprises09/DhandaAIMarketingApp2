
package com.kamal.dhandaai;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.util.Log;
import android.view.View;
import android.webkit.ConsoleMessage;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends AppCompatActivity implements TextToSpeech.OnInitListener {

    private static final String TAG = "MainActivity";

    // Correct GitHub Pages website address
    private static final String APP_WEB_URL = "https://siddhienterprises09.github.io/dhanda-ai/";

    private static final String PREFS_NAME = "DhandaCustomerProfilePrefs";
    private static final int PERMISSION_REQUEST_CODE = 100;

    private WebView webView;
    private ProgressBar progressBar;
    private LinearLayout offlineLayout;
    private Button btnRetry;
    private TextToSpeech textToSpeech;
    private SharedPreferences preferences;
    private boolean hasLoadError = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        preferences = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);

        // Request microphone permission for voice interaction
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(
                    this,
                    new String[]{Manifest.permission.RECORD_AUDIO},
                    PERMISSION_REQUEST_CODE
            );
        }

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(
                    systemBars.left,
                    systemBars.top,
                    systemBars.right,
                    systemBars.bottom
            );
            return insets;
        });

        // Initialize UI Views
        webView = findViewById(R.id.myWebView);
        progressBar = findViewById(R.id.progressBar);
        offlineLayout = findViewById(R.id.offlineLayout);
        btnRetry = findViewById(R.id.btnRetry);

        // Initialize TextToSpeech engine
        textToSpeech = new TextToSpeech(this, this);

        // Enable remote debugging
        WebView.setWebContentsDebuggingEnabled(true);

        WebSettings webSettings = webView.getSettings();
        webSettings.setJavaScriptEnabled(true);
        webSettings.setDomStorageEnabled(true);
        webSettings.setLoadWithOverviewMode(true);
        webSettings.setUseWideViewPort(true);
        webSettings.setAllowFileAccess(true);
        webSettings.setAllowContentAccess(true);
        webSettings.setJavaScriptCanOpenWindowsAutomatically(true);
        webSettings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        webSettings.setLoadsImagesAutomatically(true);
        webSettings.setSupportMultipleWindows(true);
        webSettings.setCacheMode(WebSettings.LOAD_DEFAULT);
        webSettings.setMediaPlaybackRequiresUserGesture(false);

        // Add JavaScript Interface for Talking AI, Profile & Sharing
        webView.addJavascriptInterface(new WebAppInterface(), "AndroidVoice");

        CookieManager cookieManager = CookieManager.getInstance();
        cookieManager.setAcceptCookie(true);
        cookieManager.setAcceptThirdPartyCookies(webView, true);

        // Retry button
        btnRetry.setOnClickListener(v -> {
            offlineLayout.setVisibility(View.GONE);
            webView.setVisibility(View.VISIBLE);
            hasLoadError = false;
            webView.loadUrl(APP_WEB_URL);
        });

        webView.setWebViewClient(new WebViewClient() {

            @Override
            public boolean shouldOverrideUrlLoading(
                    WebView view,
                    WebResourceRequest request
            ) {
                String url = request.getUrl().toString();

                // Intercept WhatsApp and external apps
                if (url.startsWith("whatsapp://")
                        || url.startsWith("https://api.whatsapp.com/")
                        || url.startsWith("https://wa.me/")) {

                    try {
                        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                        startActivity(intent);
                        return true;
                    } catch (Exception e) {
                        Toast.makeText(
                                MainActivity.this,
                                "WhatsApp is not installed on this device.",
                                Toast.LENGTH_SHORT
                        ).show();
                        return true;
                    }

                } else if (url.startsWith("tel:")
                        || url.startsWith("mailto:")
                        || url.startsWith("intent:")) {

                    try {
                        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                        startActivity(intent);
                        return true;
                    } catch (Exception e) {
                        Log.e(TAG, "Error handling external URL: " + url, e);
                        return true;
                    }
                }

                view.loadUrl(url);
                return true;
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                super.onPageStarted(view, url, favicon);
                hasLoadError = false;
                progressBar.setVisibility(View.VISIBLE);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);

                progressBar.setVisibility(View.GONE);

                if (!hasLoadError) {
                    webView.setVisibility(View.VISIBLE);
                    offlineLayout.setVisibility(View.GONE);
                }

                // Automatically inject customer profile
                String profileJson = getCustomerProfileJson();

                String name = preferences.getString("businessName", "");
                if (name.isEmpty()) {
                    name = preferences.getString("customerName", "");
                }

                String category = preferences.getString("category", "");
                String city = preferences.getString("city", "");
                String phone = preferences.getString("phone", "");

                String injectScript = "try {" +
                        "  var p = " + profileJson + ";" +
                        "  window.customerProfile = p;" +
                        "  window.businessName = " + JSONObject.quote(name) + ";" +
                        "  window.customerName = " + JSONObject.quote(name) + ";" +
                        "  window.userName = " + JSONObject.quote(name) + ";" +
                        "  window.name = " + JSONObject.quote(name) + ";" +
                        "  localStorage.setItem('customerProfile', JSON.stringify(p));" +
                        "  localStorage.setItem('businessName', " + JSONObject.quote(name) + ");" +
                        "  localStorage.setItem('customerName', " + JSONObject.quote(name) + ");" +
                        "  localStorage.setItem('customer_name', " + JSONObject.quote(name) + ");" +
                        "  localStorage.setItem('userName', " + JSONObject.quote(name) + ");" +
                        "  localStorage.setItem('user_name', " + JSONObject.quote(name) + ");" +
                        "  localStorage.setItem('name', " + JSONObject.quote(name) + ");" +
                        "  localStorage.setItem('businessCategory', " + JSONObject.quote(category) + ");" +
                        "  localStorage.setItem('businessCity', " + JSONObject.quote(city) + ");" +
                        "  localStorage.setItem('businessPhone', " + JSONObject.quote(phone) + ");" +
                        "  var inputs = document.querySelectorAll('input[type=\"text\"], input[id*=\"name\"], input[id*=\"business\"], input[placeholder*=\"name\"], input[placeholder*=\"Name\"], input[placeholder*=\"Business\"]');" +
                        "  inputs.forEach(function(inp) {" +
                        "    if (" + JSONObject.quote(name) + " && (!inp.value || inp.value === '')) {" +
                        "      inp.value = " + JSONObject.quote(name) + ";" +
                        "      inp.dispatchEvent(new Event('input', { bubbles: true }));" +
                        "      inp.dispatchEvent(new Event('change', { bubbles: true }));" +
                        "    }" +
                        "  });" +
                        "  if (typeof onCustomerProfileLoaded === 'function') { onCustomerProfileLoaded(p); }" +
                        "} catch(e) { console.error('Error injecting customer profile:', e); };" +
                        "window.onerror = function(msg, url, line) {" +
                        "  console.error('WebView JS Error: ' + msg + ' at ' + url + ':' + line);" +
                        "};" +
                        "window.addEventListener('unhandledrejection', function(event) {" +
                        "  console.error('WebView Unhandled Promise Rejection: ' + event.reason);" +
                        "});";

                view.evaluateJavascript(injectScript, null);
            }

            @Override
            public void onReceivedError(
                    WebView view,
                    WebResourceRequest request,
                    WebResourceError error
            ) {
                super.onReceivedError(view, request, error);

                if (request.isForMainFrame()) {
                    hasLoadError = true;
                    progressBar.setVisibility(View.GONE);
                    webView.setVisibility(View.GONE);
                    offlineLayout.setVisibility(View.VISIBLE);
                }
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {

            @Override
            public boolean onConsoleMessage(ConsoleMessage consoleMessage) {
                Log.d(
                        TAG,
                        "WebView Console [" + consoleMessage.messageLevel() + "]: "
                                + consoleMessage.message()
                                + " -- Line: " + consoleMessage.lineNumber()
                                + " -- Source: " + consoleMessage.sourceId()
                );
                return true;
            }

            @Override
            public void onGeolocationPermissionsShowPrompt(
                    String origin,
                    GeolocationPermissions.Callback callback
            ) {
                callback.invoke(origin, true, false);
            }

            @Override
            public void onPermissionRequest(PermissionRequest request) {
                request.grant(request.getResources());
            }
        });

        // Load the correct website
        webView.loadUrl(APP_WEB_URL);

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {

            @Override
            public void handleOnBackPressed() {
                if (webView.canGoBack()) {
                    webView.goBack();
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
    }

    private String getCustomerProfileJson() {
        try {
            JSONObject json = new JSONObject();

            String name = preferences.getString("businessName", "");
            if (name.isEmpty()) {
                name = preferences.getString("customerName", "");
            }

            String category = preferences.getString("category", "");
            String city = preferences.getString("city", "");
            String phone = preferences.getString("phone", "");

            json.put("businessName", name);
            json.put("customerName", name);
            json.put("userName", name);
            json.put("name", name);
            json.put("category", category);
            json.put("city", city);
            json.put("phone", phone);

            return json.toString();

        } catch (Exception e) {
            return "{}";
        }
    }

    @Override
    public void onInit(int status) {
        if (status == TextToSpeech.SUCCESS) {
            int result = textToSpeech.setLanguage(Locale.getDefault());

            if (result == TextToSpeech.LANG_MISSING_DATA
                    || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.e(TAG, "TTS Language not supported");
            }

        } else {
            Log.e(TAG, "TTS Initialization failed");
        }
    }

    public class WebAppInterface {

        @JavascriptInterface
        public void saveCustomerProfile(
                String businessName,
                String category,
                String city,
                String phone
        ) {
            String cleanName = businessName != null ? businessName.trim() : "";
            String cleanCat = category != null ? category.trim() : "";
            String cleanCity = city != null ? city.trim() : "";
            String cleanPhone = phone != null ? phone.trim() : "";

            preferences.edit()
                    .putString("businessName", cleanName)
                    .putString("customerName", cleanName)
                    .putString("category", cleanCat)
                    .putString("city", cleanCity)
                    .putString("phone", cleanPhone)
                    .apply();

            // Notify webview and inject into localStorage
            runOnUiThread(() -> {
                String profileJson = getCustomerProfileJson();

                String updateJs = "try {" +
                        "  var p = " + profileJson + ";" +
                        "  window.customerProfile = p;" +
                        "  window.businessName = " + JSONObject.quote(cleanName) + ";" +
                        "  window.customerName = " + JSONObject.quote(cleanName) + ";" +
                        "  window.userName = " + JSONObject.quote(cleanName) + ";" +
                        "  window.name = " + JSONObject.quote(cleanName) + ";" +
                        "  localStorage.setItem('customerProfile', JSON.stringify(p));" +
                        "  localStorage.setItem('businessName', " + JSONObject.quote(cleanName) + ");" +
                        "  localStorage.setItem('customerName', " + JSONObject.quote(cleanName) + ");" +
                        "  localStorage.setItem('customer_name', " + JSONObject.quote(cleanName) + ");" +
                        "  localStorage.setItem('userName', " + JSONObject.quote(cleanName) + ");" +
                        "  localStorage.setItem('user_name', " + JSONObject.quote(cleanName) + ");" +
                        "  localStorage.setItem('name', " + JSONObject.quote(cleanName) + ");" +
                        "  localStorage.setItem('businessCategory', " + JSONObject.quote(cleanCat) + ");" +
                        "  localStorage.setItem('businessCity', " + JSONObject.quote(cleanCity) + ");" +
                        "  localStorage.setItem('businessPhone', " + JSONObject.quote(cleanPhone) + ");" +
                        "  if (typeof onCustomerProfileUpdated === 'function') { onCustomerProfileUpdated(p); }" +
                        "} catch(e) {};";

                webView.evaluateJavascript(updateJs, null);

                Toast.makeText(
                        MainActivity.this,
                        "Customer Profile Saved!",
                        Toast.LENGTH_SHORT
                ).show();
            });
        }

        @JavascriptInterface
        public String getCustomerProfile() {
            return getCustomerProfileJson();
        }

        @JavascriptInterface
        public boolean hasCustomerProfile() {
            String name = preferences.getString("businessName", "");
            return !name.trim().isEmpty();
        }

        @JavascriptInterface
        public void addPaymentEntry(
                String customerName,
                double amount,
                String type,
                String note
        ) {
            try {
                String existing = preferences.getString("paymentEntries", "[]");
                JSONArray array = new JSONArray(existing);

                JSONObject entry = new JSONObject();

                entry.put(
                        "customerName",
                        customerName != null ? customerName.trim() : "Walk-in Customer"
                );
                entry.put("amount", amount);
                entry.put("type", type != null ? type.toUpperCase() : "RECEIVED");
                entry.put("note", note != null ? note.trim() : "");
                entry.put(
                        "date",
                        new SimpleDateFormat(
                                "yyyy-MM-dd HH:mm",
                                Locale.getDefault()
                        ).format(new Date())
                );

                array.put(entry);

                preferences.edit()
                        .putString("paymentEntries", array.toString())
                        .apply();

                runOnUiThread(() -> {
                    Toast.makeText(
                            MainActivity.this,
                            "Payment Entry Saved: ₹" + amount,
                            Toast.LENGTH_SHORT
                    ).show();

                    String updateJs = "try { localStorage.setItem('paymentEntries', "
                            + JSONObject.quote(array.toString())
                            + "); } catch(e){};";

                    webView.evaluateJavascript(updateJs, null);
                });

            } catch (Exception e) {
                Log.e(TAG, "Error adding payment entry", e);
            }
        }

        @JavascriptInterface
        public String getPaymentHistory() {
            return preferences.getString("paymentEntries", "[]");
        }

        @JavascriptInterface
        public boolean isValidInput(String text) {
            if (text == null) return false;

            String cleaned = text.trim();

            if (cleaned.isEmpty()) return false;

            return !cleaned.matches(".*(.)\\1{4,}.*");
        }

        @JavascriptInterface
        public void speak(String text) {
            if (textToSpeech != null && text != null) {
                String cleaned = text.replaceAll("<[^>]*>", "").trim();

                if (!cleaned.isEmpty() && !cleaned.matches(".*(.)\\1{4,}.*")) {
                    textToSpeech.speak(
                            cleaned,
                            TextToSpeech.QUEUE_FLUSH,
                            null,
                            null
                    );
                } else {
                    Log.w(
                            TAG,
                            "TTS blocked: Input is invalid, empty, or contains gibberish/repeated characters."
                    );
                }
            }
        }

        @JavascriptInterface
        public void stopSpeaking() {
            if (textToSpeech != null) {
                textToSpeech.stop();
            }
        }

        @JavascriptInterface
        public void shareOnWhatsApp(String text) {
            if (text == null || text.trim().isEmpty()) return;

            try {
                Intent whatsappIntent = new Intent(Intent.ACTION_SEND);
                whatsappIntent.setType("text/plain");
                whatsappIntent.setPackage("com.whatsapp");
                whatsappIntent.putExtra(Intent.EXTRA_TEXT, text);

                startActivity(whatsappIntent);

            } catch (Exception e) {
                shareText("Share Marketing Post", text);
            }
        }

        @JavascriptInterface
        public void shareText(String title, String text) {
            if (text == null || text.trim().isEmpty()) return;

            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType("text/plain");
            shareIntent.putExtra(Intent.EXTRA_TEXT, text);

            startActivity(
                    Intent.createChooser(
                            shareIntent,
                            title != null ? title : "Share via"
                    )
            );
        }

        @JavascriptInterface
        public void shareApp() {
            String appShareText = "Try Dhanda AI Marketing app to grow your business with AI! Download here: https://play.google.com/store/apps/details?id="
                    + getPackageName();

            shareText("Share Dhanda AI Marketing", appShareText);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();

        if (textToSpeech != null) {
            textToSpeech.stop();
        }

        CookieManager.getInstance().flush();
    }

    @Override
    protected void onDestroy() {
        if (textToSpeech != null) {
            textToSpeech.stop();
            textToSpeech.shutdown();
        }

        super.onDestroy();
    }
}
