package ph.fader.tube;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.webkit.WebView;

/** The TV site moves focus between shelves and tiles instead of scrolling a document. */
@SuppressLint("ViewConstructor")
final class TvBrowser extends WebView {
    private final Runnable onTouchStart;
    private final int slop;
    private float startX, startY, anchor;
    private boolean intercepted, horizontal, canceled, stepped;

    TvBrowser(Context context, Runnable onTouchStart) {
        super(context);
        this.onTouchStart = onTouchStart;
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        float x = event.getX(), y = event.getY();
        if (action == MotionEvent.ACTION_DOWN) {
            onTouchStart.run();
            startX = x;
            startY = y;
            intercepted = canceled = stepped = false;
        } else if (action == MotionEvent.ACTION_POINTER_DOWN) {
            canceled = true;
        }
        boolean moving = action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_UP;
        if (!intercepted) {
            float dx = Math.abs(x - startX), dy = Math.abs(y - startY);
            if (!canceled && (!moving || Math.max(dx, dy) <= slop)) {
                return super.dispatchTouchEvent(event);
            }
            // A drag must never also click the tile where the finger landed.
            MotionEvent cancel = MotionEvent.obtain(event);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            super.dispatchTouchEvent(cancel);
            cancel.recycle();
            intercepted = true;
            horizontal = dx > dy;
            anchor = horizontal ? startX : startY;
        }
        if (!canceled && moving) {
            float position = horizontal ? x : y;
            float distance = anchor - position;
            // A short swipe advances once. Longer drags repeat on the same axis.
            float step = stepped ? Math.max(3 * slop, horizontal ? getWidth() / 5f : getHeight() / 4f)
                    : Math.max(2 * slop, Math.min(getWidth(), getHeight()) / 16f);
            if (Math.abs(distance) >= step) {
                anchor = position;
                stepped = true;
                int key = horizontal
                        ? (distance > 0 ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT)
                        : (distance > 0 ? KeyEvent.KEYCODE_DPAD_DOWN : KeyEvent.KEYCODE_DPAD_UP);
                requestFocus();
                dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key));
                dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
            }
        }
        return true;
    }
}
