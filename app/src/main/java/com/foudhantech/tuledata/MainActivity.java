package com.foudhantech.tuledata;

import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.Executor;

public class MainActivity extends AppCompatActivity {
    private WebView webView;
    private SwipeRefreshLayout swipeRefreshLayout;
    private ProgressBar progressBar;
    private String initialUrl = "file:///android_asset/spinner.html";
    public static final int PICK_CONTACT = 1;
    // Declare BiometricPrompt at class level
    private BiometricPrompt biometricPrompt;
    private BiometricPrompt.PromptInfo promptInfo;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        getWindow().setStatusBarColor(getResources().getColor(R.color.status_bar));


//        swipeRefreshLayout = findViewById(R.id.swipeRefreshLayout);
        webView = findViewById(R.id.webView);
        progressBar = findViewById(R.id.progressBar);

        // Configure WebView
        WebSettings webSettings = webView.getSettings();
        webSettings.setJavaScriptEnabled(true);
        webSettings.setDomStorageEnabled(true);
        webSettings.setAllowFileAccess(true);
        webSettings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        android.webkit.CookieManager.getInstance().setAcceptCookie(true);
        android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);

        // Set WebView client to handle page load events
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                progressBar.setVisibility(View.VISIBLE);
//                swipeRefreshLayout.setRefreshing(true);

                view.evaluateJavascript("window.androidInterfaceReady = true;", null);
            }
            @Override
            public void onPageFinished(WebView view, String url) {
                progressBar.setVisibility(View.GONE);
//                swipeRefreshLayout.setRefreshing(false);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                if (url.startsWith("whatsapp://")) {
                    // Handle WhatsApp URL
                    Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                    startActivity(intent);
                    return true; // Indicate that the URL has been handled
                }
                // Load other URLs in the WebView
                view.loadUrl(url);
                return false;
            }
        });
        webView.setWebChromeClient(new WebChromeClient());

        // IMPORTANT: Add the JavaScript interface with the name "AndroidInterface"
        webView.addJavascriptInterface(new FingerprintAuthInterface(this), "AndroidInterface");

        // Load your ReactJS app URL
        webView.loadUrl(initialUrl);

        // Disable pull-to-refresh when the WebView can scroll up
//        swipeRefreshLayout.setOnChildScrollUpCallback((parent, child) -> webView.canScrollVertically(-1));
//        swipeRefreshLayout.setOnRefreshListener(() -> webView.reload());

        Executor executor = ContextCompat.getMainExecutor(this);
        biometricPrompt = new BiometricPrompt(MainActivity.this, executor,
                new BiometricPrompt.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                        runOnUiThread(() -> webView.evaluateJavascript("window.postMessage('successful', '*');", null));
                    }

                    @Override
                    public void onAuthenticationFailed() {
                        runOnUiThread(() -> webView.evaluateJavascript("window.postMessage('Something went wrong, please try again', '*');", null));
                    }

                    @Override
                    public void onAuthenticationError(int errorCode, CharSequence errString) {
                        runOnUiThread(() -> webView.evaluateJavascript("window.postMessage('"+errString+"', '*');", null));
                    }
                });

        promptInfo = new BiometricPrompt.PromptInfo.Builder()
                .setTitle("Fingerprint Authentication")
                .setSubtitle("Authenticate with your fingerprint")
                .setNegativeButtonText("Cancel")
                .build();
    }

    public void pickContact() {
        Intent intent = new Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI);
        startActivityForResult(intent, PICK_CONTACT);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_CONTACT && resultCode == RESULT_OK && data != null) {
            Uri contactUri = data.getData();
            String[] projection = {ContactsContract.CommonDataKinds.Phone.NUMBER};

            try (Cursor cursor = getContentResolver().query(contactUri, projection, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int numberIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER);
                    String rawNumber = cursor.getString(numberIndex);
                    String normalizedNumber = normalizePhoneNumber(rawNumber);

                    // Send the normalized number to the React app
                    sendPhoneNumberToWebView(normalizedNumber);
                }
            }
        }
    }

    private void sendPhoneNumberToWebView(String phoneNumber) {
        webView.post(() -> webView.evaluateJavascript("window.postMessage('"+phoneNumber+"', '*');", null
        ));
    }

    /**
     * Normalizes a Nigerian phone number.
     * For example:
     * "+234 8066967388"   -> "08066967388"
     * "2340706 6967 388"  -> "07066967388"
     */
    private String normalizePhoneNumber(String phoneNumber) {
        if (phoneNumber == null || phoneNumber.isEmpty()) {
            return "";
        }

        // Remove spaces and non-digit characters (except a possible leading '+')
        String cleaned = phoneNumber.trim();

        if (cleaned.startsWith("+")) {
            cleaned = "+" + cleaned.substring(1).replaceAll("[^0-9]", "");
        } else {
            cleaned = cleaned.replaceAll("[^0-9]", "");
        }

        if (cleaned.startsWith("+")) {
            cleaned = cleaned.substring(1);
        }

        // If the number starts with Nigeria’s country code "234", replace it with "0"
        if (cleaned.startsWith("234")) {
            String remainder = cleaned.substring(3);

            // If the local part doesn’t already start with 0, prepend it
            if (!remainder.startsWith("0")) {
                cleaned = "0" + remainder;
            } else {
                cleaned = remainder;
            }
        }

        return cleaned;
    }

    @Override
    public void onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    // JavaScript Interface for Fingerprint Authentication
    private class FingerprintAuthInterface {

        private Context context;

        public FingerprintAuthInterface(Context context) {
            this.context = context;
        }

        @JavascriptInterface
        public void triggerContactPicker() {
           pickContact();
        }

        @JavascriptInterface
        public void shareReceipt(String base64Image) {
            new Thread(() -> {
                try {
                    byte[] imageBytes = Base64.decode(base64Image, Base64.DEFAULT);
                    File file = new File(context.getCacheDir(), "receipt.png");
                    try (FileOutputStream fos = new FileOutputStream(file)) {
                        fos.write(imageBytes);
                    }

                    Uri uri = FileProvider.getUriForFile(
                            context, context.getPackageName() + ".fileprovider", file
                    );

                    Intent shareIntent = new Intent(Intent.ACTION_SEND);
                    shareIntent.setType("image/png");
                    shareIntent.putExtra(Intent.EXTRA_STREAM, uri);
                    shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

                    context.startActivity(Intent.createChooser(shareIntent, "Share Receipt"));
                } catch (Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            Toast.makeText(context, "Failed to share receipt: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                        }
                    });
                }
            }).start();
        }

        @JavascriptInterface
        public void authWithFingerPrint() {
            runOnUiThread(() -> biometricPrompt.authenticate(promptInfo));
        }
    }
}
