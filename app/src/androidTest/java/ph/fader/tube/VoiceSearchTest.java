package ph.fader.tube;

import static org.junit.Assert.*;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.SystemClock;
import android.speech.RecognizerIntent;
import android.view.KeyEvent;
import android.view.ViewGroup;
import android.webkit.WebView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicReference;

@RunWith(AndroidJUnit4.class)
public class VoiceSearchTest {
    // The monitor returns a synthetic result; this test never captures speech.
    @Test public void speechResultStaysOnTheTvPageAndCancellationLeavesItAlone() {
        Instrumentation device = InstrumentationRegistry.getInstrumentation();
        try (ActivityScenario<MainActivity> app = ActivityScenario.launch(MainActivity.class)) {
            String query = "GMA 24 Oras";
            Intent words = new Intent().putStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS,
                    new ArrayList<>(Collections.singletonList(query)));
            sendSearchKey(device, app, Activity.RESULT_OK, words);
            String expected = TvPolicy.searchPage(query);
            AtomicReference<String> url = new AtomicReference<>();
            long deadline = SystemClock.elapsedRealtime() + 12000;
            do {
                app.onActivity(a -> url.set(browser(a).getUrl()));
                if (expected.equals(url.get())) break;
                SystemClock.sleep(120);
            } while (SystemClock.elapsedRealtime() < deadline);
            assertEquals(expected, url.get());
            sendSearchKey(device, app, Activity.RESULT_CANCELED, null);
            app.onActivity(a -> assertEquals(expected, browser(a).getUrl()));
        }
    }

    private static void sendSearchKey(Instrumentation device, ActivityScenario<MainActivity> app,
                                      int resultCode, Intent data) {
        Instrumentation.ActivityMonitor dialog = device.addMonitor(
                new IntentFilter(RecognizerIntent.ACTION_RECOGNIZE_SPEECH),
                new Instrumentation.ActivityResult(resultCode, data), true);
        try {
            app.onActivity(a -> {
                a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SEARCH));
                a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_SEARCH));
            });
            device.waitForIdleSync();
            assertEquals("Only one voice prompt per press", 1, dialog.getHits());
        } finally {
            device.removeMonitor(dialog);
        }
    }

    private static WebView browser(Activity activity) {
        ViewGroup content = activity.findViewById(android.R.id.content);
        return (WebView)((ViewGroup)content.getChildAt(0)).getChildAt(0);
    }
}
