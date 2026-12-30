package ph.fader.tube;

import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static android.view.MotionEvent.*;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class TvBrowserTest {
    @Test public void tapsReachThePageAndDragsOnlySendArrows() {
        var device = InstrumentationRegistry.getInstrumentation();
        device.runOnMainSync(() -> {
            TvBrowser browser = new TvBrowser(device.getTargetContext(), () -> {});
            List<Integer> touches = new ArrayList<>(), keys = new ArrayList<>();
            try {
                browser.layout(0, 0, 1280, 720);
                browser.setOnTouchListener((v, event) -> touches.add(event.getActionMasked()));
                browser.setOnKeyListener((v, key, event) -> {
                    if (event.getAction() == KeyEvent.ACTION_DOWN) keys.add(key);
                    return true;
                });
                touch(browser, ACTION_DOWN, 400, 300);
                touch(browser, ACTION_UP, 401, 300);
                assertEquals(Arrays.asList(ACTION_DOWN, ACTION_UP), touches);
                assertTrue(keys.isEmpty());

                touches.clear();
                touch(browser, ACTION_DOWN, 400, 550);
                touch(browser, ACTION_MOVE, 409, 390);
                touch(browser, ACTION_MOVE, 790, 130); // locked to the vertical axis
                touch(browser, ACTION_UP, 790, 130);
                assertEquals(Arrays.asList(ACTION_DOWN, ACTION_CANCEL), touches);
                assertEquals(Arrays.asList(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN), keys);

                keys.clear();
                touch(browser, ACTION_DOWN, 600, 340);
                touch(browser, ACTION_UP, 450, 340);
                touch(browser, ACTION_DOWN, 600, 340);
                touch(browser, ACTION_UP, 750, 340);
                touch(browser, ACTION_DOWN, 600, 340);
                touch(browser, ACTION_UP, 600, 490);
                touch(browser, ACTION_DOWN, 600, 340);
                touch(browser, ACTION_CANCEL, 600, 100);
                assertEquals(Arrays.asList(KeyEvent.KEYCODE_DPAD_RIGHT,
                        KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_UP), keys);
            } finally {
                browser.destroy();
            }
        });
    }

    private static void touch(TvBrowser browser, int action, float x, float y) {
        long now = SystemClock.uptimeMillis();
        MotionEvent event = MotionEvent.obtain(now, now, action, x, y, 0);
        try {
            browser.dispatchTouchEvent(event);
        } finally {
            event.recycle();
        }
    }
}
