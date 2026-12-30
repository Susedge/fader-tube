package ph.fader.tube;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.SearchManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognizerIntent;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Scanner;

/** Dedicated TV browser. There is no address bar, external launcher or URL intent. */
public final class MainActivity extends Activity {
    private static final int FILL = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int VOICE_REQUEST = 101;
    private static final int HOLD_OK_MS = 700;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private FrameLayout root;
    private TvOverlay overlay;
    private WebView web;
    private View customView;
    private WebChromeClient.CustomViewCallback fullScreenCallback;
    private volatile boolean filtering;
    private boolean backDown, longBack, loading;
    private boolean foreground, recognizing;
    private KeyEvent centerDown;
    private String filterSource, guideSource, profileSource;
    private boolean profilePending, profileArmed;
    private final Runnable timeout = () -> {
        if (loading) error("YouTube is taking too long to respond.");
    };
    private final Runnable holdBack = () -> {
        if (!backDown) return;
        longBack = true;
        menu();
    };
    private final Runnable holdCenter = () -> {
        if (centerDown == null) return;
        centerDown = null;
        voiceSearch();
    };

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        immersive();
        filtering = getPreferences(MODE_PRIVATE).getBoolean("filter", true);
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(17, 17, 21));
        setContentView(root);
        overlay = new TvOverlay(this, this::action);
        root.addView(overlay, new FrameLayout.LayoutParams(FILL, FILL));
        filterSource = readScript("clean-tv.js");
        guideSource = readScript("guide-fit.js");
        profileSource = readScript("startup-profile.js");
        String firstPage = saved == null ? searchFrom(getIntent()) : null;
        openDocument(firstPage != null ? firstPage : TvPolicy.HOME);
    }

    private static String searchFrom(Intent intent) {
        String action = intent.getAction();
        if (!Intent.ACTION_SEARCH.equals(action) && !TvPolicy.GOOGLE_SEARCH.equals(action)) return null;
        return TvPolicy.searchPage(intent.getStringExtra(SearchManager.QUERY));
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        String page = searchFrom(intent);
        if (page != null) showSearch(page);
    }

    private String readScript(String name) {
        try (InputStream in = getAssets().open(name);
             Scanner scanner = new Scanner(in, "UTF-8")) {
            return scanner.useDelimiter("\\A").next();
        } catch (IOException e) {
            throw new IllegalStateException("Missing local script: " + name, e);
        }
    }

    @SuppressWarnings("deprecation")
    private void immersive() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) immersive();
        else cancelPresses();
    }

    @SuppressLint("SetJavaScriptEnabled")
    @SuppressWarnings("deprecation")
    private void createBrowser() {
        WebView view = new TvBrowser(this, this::cancelStartupProfile);
        if (BuildConfig.DEBUG) WebView.setWebContentsDebuggingEnabled(true);
        web = view;
        view.setBackgroundColor(Color.rgb(17, 17, 21));
        view.setHorizontalScrollBarEnabled(false);
        view.setVerticalScrollBarEnabled(false);
        view.setOverScrollMode(View.OVER_SCROLL_NEVER);
        view.setFocusableInTouchMode(true);
        WebSettings s = view.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setUserAgentString(TvPolicy.televisionAgent(s.getUserAgentString()));
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowContentAccess(false);
        s.setAllowFileAccess(false);
        s.setAllowFileAccessFromFileURLs(false);
        s.setAllowUniversalAccessFromFileURLs(false);
        s.setSupportMultipleWindows(true); // Pop-ups require onCreateWindow; none are accepted.
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setGeolocationEnabled(false);
        s.setSupportZoom(false);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(view, false);
        view.setDownloadListener((url, agent, disposition, type, size) -> {});
        boolean early = false;
        if (filtering && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(view, filterSource, Collections.singleton(TvPolicy.ORIGIN));
            early = true;
        }
        view.setWebViewClient(new BrowserClient(early));
        view.setWebChromeClient(new WebChromeClient() {
            @Override public void onShowCustomView(View v, CustomViewCallback callback) {
                if (customView != null || view != web) {
                    callback.onCustomViewHidden();
                    return;
                }
                fullScreenCallback = callback;
                customView = v;
                root.addView(v, 1, new FrameLayout.LayoutParams(FILL, FILL));
                v.requestFocus();
                immersive();
            }
            @Override public void onHideCustomView() { if (view == web) leaveFullScreen(); }
            @Override public void onCloseWindow(WebView window) { if (window == web) finish(); }
        });
        root.addView(view, 0, new FrameLayout.LayoutParams(FILL, FILL));
    }

    private final class BrowserClient extends WebViewClient {
        private final boolean early;
        BrowserClient(boolean early) { this.early = early; }

        @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            return request.isForMainFrame() && !TvPolicy.allowedPage(request.getUrl().toString());
        }

        @SuppressWarnings("deprecation")
        @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
            return !TvPolicy.allowedPage(url);
        }

        @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            Uri url = request.getUrl();
            if ((request.isForMainFrame() && !TvPolicy.allowedPage(url.toString()))
                    || "http".equals(url.getScheme())
                    || (filtering && TvPolicy.isAd(url.getHost(), url.getPath()))) {
                return new WebResourceResponse("text/plain", "UTF-8", 204, "No Content",
                        Collections.emptyMap(), new ByteArrayInputStream(new byte[0]));
            }
            return null;
        }

        @Override public void onPageStarted(WebView view, String url, Bitmap favicon) {
            if (view != web) return;
            if (!TvPolicy.allowedPage(url)) {
                view.stopLoading();
                error("That page is outside YouTube on TV.");
            }
        }

        @Override public void onPageFinished(WebView view, String url) {
            if (view != web || !TvPolicy.allowedPage(url)) return;
            // The sidebar fit is independent of the optional ad filter.
            view.evaluateJavascript(guideSource, null);
            if (!early && filtering) view.evaluateJavascript(filterSource, null);
            if (loading) checkReady(view);
        }

        @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError problem) {
            if (view == web && request.isForMainFrame()) error("Check your Wi-Fi connection and try again.");
        }

        @Override public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse response) {
            if (view == web && request.isForMainFrame()) error("YouTube is not available right now.");
        }

        @Override public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
            if (view == web) {
                destroyBrowser();
                error("The TV browser stopped. Try opening it again.");
            }
            return true;
        }
    }

    // A successful HTTP request can still be an empty or unsupported-browser page.
    private void checkReady(WebView view) {
        if (!loading || web != view) return;
        view.evaluateJavascript("!!document.querySelector('ytlr-app, ytlr-app-shell, ytlr-button, yt-button-container')", result -> {
            if (!loading || web != view) return;
            if ("true".equals(result)) {
                loading = false;
                ui.removeCallbacks(timeout);
                if (!overlay.isMenu()) dismiss();
                selectStartupProfile();
            } else {
                ui.postDelayed(() -> checkReady(view), 350);
            }
        });
    }

    private void home() { openDocument(TvPolicy.HOME); }

    private void openDocument(String page) {
        // Start a fresh document, even when the TV page changed only its URL fragment.
        if (web != null) destroyBrowser();
        loading = true;
        overlay.loading();
        try {
            createBrowser();
        } catch (RuntimeException unavailable) {
            destroyBrowser();
            error("Check Android System WebView on this TV.");
            return;
        }
        ui.removeCallbacks(timeout);
        ui.postDelayed(timeout, 30_000);
        web.loadUrl(page);
    }

    private void showSearch(String page) {
        cancelStartupProfile();
        cancelPresses();
        leaveFullScreen();
        if (loading || web == null || !TvPolicy.allowedPage(web.getUrl())
                || (overlay.getVisibility() == View.VISIBLE && !overlay.isMenu())) {
            openDocument(page);
            return;
        }
        dismiss();
        // A fragment change uses the existing YouTube TV session and its normal Back stack.
        if (page.equals(web.getUrl())) web.reload();
        else web.loadUrl(page);
    }

    @Override public boolean onSearchRequested() {
        return voiceSearch();
    }

    private boolean voiceSearch() {
        if (!foreground || isFinishing() || isDestroyed()) return false;
        if (recognizing) return true;
        cancelStartupProfile();
        cancelPresses();
        if (overlay.isMenu()) dismiss();
        Intent request = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PROMPT, getString(R.string.voice_prompt))
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        // Use the TV's one-shot speech dialog, not an Assistant web search.
        // It owns the microphone; this app receives only the returned words.
        Intent tvDialog = new Intent(request).setPackage("com.google.android.katniss");
        if (tvDialog.resolveActivity(getPackageManager()) != null && startRecognizer(tvDialog)) return true;
        if (!startRecognizer(request)) {
            Toast.makeText(this, R.string.voice_unavailable, Toast.LENGTH_LONG).show();
            showSearch(TvPolicy.SEARCH);
        }
        return true;
    }

    @SuppressWarnings("deprecation")
    private boolean startRecognizer(Intent request) {
        try {
            startActivityForResult(request, VOICE_REQUEST);
            recognizing = true;
            return true;
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            return false;
        }
    }

    @SuppressWarnings("deprecation")
    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != VOICE_REQUEST) return;
        recognizing = false;
        if (resultCode != RESULT_OK || data == null) return;
        ArrayList<String> words = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if (words == null || words.isEmpty()) return;
        String page = TvPolicy.searchPage(words.get(0));
        if (page != null) showSearch(page);
    }

    private void leaveFullScreen() {
        if (customView == null) return;
        root.removeView(customView);
        customView = null;
        WebChromeClient.CustomViewCallback callback = fullScreenCallback;
        fullScreenCallback = null;
        callback.onCustomViewHidden();
        if (web != null) web.requestFocus();
        immersive();
    }

    private void error(String message) {
        loading = false;
        ui.removeCallbacks(timeout);
        overlay.error(message, filtering);
    }

    private void menu() {
        if (overlay.isMenu()) dismiss();
        else if (overlay.getVisibility() != View.VISIBLE || loading) overlay.menu(filtering);
    }

    private void dismiss() {
        if (loading) { overlay.loading(); return; }
        if (web == null) { home(); return; }
        overlay.setVisibility(View.GONE);
        (customView != null ? customView : web).requestFocus();
        immersive();
    }

    private void action(TvOverlay.Action action) {
        switch (action) {
            case RESUME: dismiss(); break;
            case VOICE: voiceSearch(); break;
            case HOME: home(); break;
            case FILTER:
                filtering = !filtering;
                getPreferences(MODE_PRIVATE).edit().putBoolean("filter", filtering).apply();
                home();
                break;
            case EXIT: finish(); break;
        }
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int key = event.getKeyCode();
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        if (down) cancelStartupProfile();
        // Some TV firmwares deliver Search locally. A global Assistant key
        // consumed by system policy never enters this activity.
        if (key == KeyEvent.KEYCODE_SEARCH || key == KeyEvent.KEYCODE_VOICE_ASSIST
                || key == KeyEvent.KEYCODE_ASSIST) {
            if (down && event.getRepeatCount() == 0) voiceSearch();
            return true;
        }
        if (centerDown != null && key != centerDown.getKeyCode()) cancelPresses();
        if (key == KeyEvent.KEYCODE_MENU) {
            if (down && event.getRepeatCount() == 0) menu();
            return true;
        }
        if (key == KeyEvent.KEYCODE_BACK) {
            if (down && event.getRepeatCount() == 0) {
                backDown = true;
                longBack = false;
                ui.postDelayed(holdBack, 650);
            } else if (event.getAction() == KeyEvent.ACTION_UP && backDown) {
                ui.removeCallbacks(holdBack);
                backDown = false;
                if (!longBack && !event.isCanceled()) back();
            }
            return true;
        }
        if (overlay.getVisibility() == View.VISIBLE) {
            return overlay.handle(event) || super.dispatchKeyEvent(event);
        }
        if (key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER
                || key == KeyEvent.KEYCODE_NUMPAD_ENTER) {
            if (down && event.getRepeatCount() == 0) {
                centerDown = new KeyEvent(event);
                ui.postDelayed(holdCenter, HOLD_OK_MS);
            } else if (event.getAction() == KeyEvent.ACTION_UP && centerDown != null) {
                KeyEvent press = centerDown;
                cancelPresses();
                if (!event.isCanceled()) {
                    // Wait for release so a voice search cannot also open the highlighted video.
                    sendEnter(press);
                    sendEnter(event);
                }
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    private void sendEnter(KeyEvent event) {
        super.dispatchKeyEvent(new KeyEvent(event.getDownTime(), event.getEventTime(),
                event.getAction(), KeyEvent.KEYCODE_ENTER, 0, event.getMetaState(),
                event.getDeviceId(), event.getScanCode(), event.getFlags(), event.getSource()));
    }

    private void cancelPresses() {
        centerDown = null;
        backDown = false;
        ui.removeCallbacks(holdCenter);
        ui.removeCallbacks(holdBack);
    }

    private void back() {
        cancelStartupProfile();
        if (overlay.isMenu()) dismiss();
        else if (overlay.getVisibility() == View.VISIBLE) finish();
        else if (customView != null) leaveFullScreen();
        else if (web != null) {
            // Leanback is a single-page application; browser history would leave it.
            web.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ESCAPE));
            web.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ESCAPE));
        }
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() { back(); }

    // Open once per foreground visit, not on every hash change, filter reload
    // or return from the speech dialog. A manual profile change always wins.
    @Override protected void onStart() {
        super.onStart();
        profilePending = !recognizing;
    }

    private void selectStartupProfile() {
        if (!profilePending || !foreground || loading || web == null
                || overlay.getVisibility() == View.VISIBLE || !TvPolicy.allowedPage(web.getUrl())) return;
        profilePending = false;
        profileArmed = true;
        web.evaluateJavascript(profileSource, null);
    }

    private void cancelStartupProfile() {
        profilePending = false;
        if (profileArmed && web != null) {
            web.evaluateJavascript("window.__faderCancelProfile?.()", null);
        }
        profileArmed = false;
    }

    @Override protected void onPause() {
        foreground = false;
        cancelStartupProfile();
        cancelPresses();
        if (web != null) {
            web.evaluateJavascript("document.querySelectorAll('video,audio').forEach(v=>v.pause())", null);
            web.onPause();
        }
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        foreground = true;
        if (web != null) web.onResume();
        selectStartupProfile();
    }

    private void destroyBrowser() {
        leaveFullScreen();
        if (web != null) {
            WebView old = web;
            web = null;
            root.removeView(old);
            old.destroy();
        }
    }

    @Override protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        destroyBrowser();
        super.onDestroy();
    }
}
