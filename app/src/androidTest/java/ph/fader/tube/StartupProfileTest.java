package ph.fader.tube;

import static org.junit.Assert.*;

import android.os.SystemClock;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.IOException;
import java.io.InputStream;
import java.util.Scanner;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** A local, synthetic TV chooser; no real profiles or sign-in are needed. */
@RunWith(AndroidJUnit4.class)
public class StartupProfileTest {
    private ActivityScenario<MainActivity> app;
    private WebView browser;

    private String evaluate(String script) throws InterruptedException {
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<String> result = new AtomicReference<>();
        app.onActivity(a -> browser.evaluateJavascript(script, value -> {
            result.set(value);
            done.countDown();
        }));
        assertTrue(done.await(10, TimeUnit.SECONDS));
        return result.get();
    }

    private static String read(InputStream in) throws IOException {
        try (Scanner scanner = new Scanner(in, "UTF-8")) {
            return scanner.useDelimiter("\\A").next();
        }
    }

    private void expect(String ids) throws InterruptedException {
        long limit = SystemClock.uptimeMillis() + 5000;
        String actual;
        do {
            SystemClock.sleep(150);
            actual = evaluate("JSON.stringify(presses) === '" + ids + "'");
        } while (!"true".equals(actual) && SystemClock.uptimeMillis() < limit);
        assertEquals("true", actual);
    }

    @Test public void choosesFirstSavedTileOnlyAtStartup() throws Exception {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        String html = read(instrumentation.getContext().getAssets().open("picker.html"));
        String script = read(instrumentation.getTargetContext().getAssets().open("startup-profile.js"));
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            app = scenario;
            CountDownLatch loaded = new CountDownLatch(1);
            app.onActivity(a -> {
                ViewGroup content = a.findViewById(android.R.id.content);
                browser = (WebView)((ViewGroup)content.getChildAt(0)).getChildAt(0);
                browser.stopLoading();
                browser.getSettings().setBlockNetworkLoads(true);
                browser.setWebViewClient(new WebViewClient() {
                    @Override public void onPageFinished(WebView view, String url) {
                        view.evaluateJavascript("typeof populate === 'function'", result -> {
                            if ("true".equals(result)) loaded.countDown();
                        });
                    }
                });
                browser.loadDataWithBaseURL(TvPolicy.HOME, html, "text/html", "UTF-8", null);
            });
            assertTrue(loaded.await(20, TimeUnit.SECONDS));
            evaluate(script);
            expect("[\"alpha\"]");
            assertEquals("true", evaluate("!window.__faderCancelProfile"));
            evaluate("populate()");
            SystemClock.sleep(600);
            expect("[\"alpha\"]"); // manual profile switch stays open
            evaluate("presses=[];document.querySelector('#alpha').setAttribute('aria-disabled','true')");
            evaluate(script);
            expect("[\"beta\"]");

            evaluate("presses=[];populate()");
            evaluate(script + "\nwindow.dispatchEvent(new Event('pointerdown'))");
            SystemClock.sleep(600);
            expect("[]");
            assertEquals("true", evaluate("!window.__faderCancelProfile"));
            evaluate("document.querySelector('#alpha').remove();document.querySelector('#beta').remove()");
            evaluate(script);
            SystemClock.sleep(600);
            expect("[]"); // no saved accounts: leave the picker alone
            evaluate("window.__faderCancelProfile?.();populate();"
                    + "document.querySelector('#alpha').setAttribute('data-signed-in','false');"
                    + "document.querySelector('#beta').append(document.createElement('ytlr-thumbnail-overlay-icon-renderer'))");
            evaluate(script);
            SystemClock.sleep(600);
            expect("[]"); // signed out and locked
            evaluate("window.__faderCancelProfile?.();populate();"
                    + "document.body.insertAdjacentHTML('beforeend','<input type=password>')");
            evaluate(script);
            assertEquals("true", evaluate("!window.__faderCancelProfile"));
            expect("[]"); // a PIN prompt must never be answered
        }
    }
}
