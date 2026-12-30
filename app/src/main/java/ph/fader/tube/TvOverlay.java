package ph.fader.tube;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Native controls remain available even if the website or Wi-Fi fails. */
@SuppressLint("ViewConstructor") // This overlay takes a listener and is never inflated from XML.
final class TvOverlay extends FrameLayout {
    enum Action { RESUME, VOICE, HOME, FILTER, EXIT }
    interface Listener { void select(Action action); }
    private static final int INK = 0xff111115, PAPER = 0xfffff9f3, MUTED = 0xffc3c2c8;
    private final Listener listener;
    private final List<TextView> choices = new ArrayList<>();
    private int selection;
    private boolean menu;
    private LinearLayout panel;

    TvOverlay(Context context, Listener listener) {
        super(context);
        this.listener = listener;
        setClickable(true);
        setVisibility(GONE);
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private GradientDrawable box(int color, int radius) {
        GradientDrawable result = new GradientDrawable();
        result.setColor(color);
        result.setCornerRadius(dp(radius));
        return result;
    }

    private TextView label(String text, int size, int color, boolean bold) {
        TextView v = new TextView(getContext());
        v.setText(text);
        v.setTextColor(color);
        v.setTextSize(size);
        v.setGravity(Gravity.CENTER);
        v.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        return v;
    }

    private void begin(boolean sheet) {
        removeAllViews();
        choices.clear();
        selection = 0;
        setVisibility(VISIBLE);
        setBackgroundColor(sheet ? 0x99000000 : INK);
        menu = sheet;
        panel = new LinearLayout(getContext());
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER_HORIZONTAL);
        if (sheet) {
            GradientDrawable bg = box(INK, 24);
            bg.setStroke(dp(1), 0x44ffffff);
            panel.setBackground(bg);
            panel.setPadding(dp(22), dp(14), dp(22), dp(22));
        }
        // On short landscape screens let the sheet scroll, keeping every button reachable.
        ScrollView scroll = new ScrollView(getContext());
        scroll.setOverScrollMode(OVER_SCROLL_IF_CONTENT_SCROLLS);
        scroll.addView(panel, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        addView(scroll, new LayoutParams(dp(sheet ? 340 : 490), LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        LinearLayout brand = new LinearLayout(getContext());
        brand.setGravity(Gravity.CENTER);
        ImageView mark = new ImageView(getContext());
        mark.setImageResource(R.drawable.icon);
        int side = dp(sheet ? 54 : 86);
        brand.addView(mark, side, side);
        brand.addView(label(getResources().getString(R.string.app_name), sheet ? 26 : 42, PAPER, true));
        panel.addView(brand);
    }

    void loading() {
        begin(false);
        TextView text = label("Opening YouTube\u2026", 18, MUTED, false);
        text.setPadding(0, dp(6), 0, dp(24));
        panel.addView(text);
        View dot = new View(getContext());
        dot.setBackground(box(0xffff544d, 2));
        panel.addView(dot, dp(56), dp(4));
        TextView hint = label("Hold OK to speak   ·   Hold Back for options", 15, MUTED, false);
        hint.setPadding(0, dp(32), 0, 0);
        panel.addView(hint);
    }

    boolean isMenu() { return menu && getVisibility() == VISIBLE; }

    // Keep the D-pad in the panel, even during a burst of key events before
    // the first layout pass. Never let the WebView activate a tile behind it.
    boolean handle(KeyEvent event) {
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (down && !choices.isEmpty()) {
                    int delta = event.getKeyCode() == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : -1;
                    selection = Math.max(0, Math.min(choices.size() - 1, selection + delta));
                    choices.get(selection).requestFocus();
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                return true;
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
            case KeyEvent.KEYCODE_DPAD_CENTER:
                if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled() && !choices.isEmpty()) {
                    choices.get(selection).performClick();
                }
                return true;
            default: return false;
        }
    }

    void menu(boolean filtering) {
        begin(true);
        button("Back to YouTube", Action.RESUME, true);
        button(getResources().getString(R.string.voice_label), Action.VOICE, false);
        button("YouTube home", Action.HOME, false);
        button(filtering ? "Ad filter: On" : "Ad filter: Off", Action.FILTER, false);
        button("Exit Fader Tube", Action.EXIT, false);
    }

    void error(String message, boolean filtering) {
        begin(false);
        TextView text = label(message, 19, MUTED, false);
        text.setPadding(0, dp(4), 0, dp(16));
        panel.addView(text);
        button("Try again", Action.HOME, true);
        button(filtering ? "Retry without ad filter" : "Retry with ad filter", Action.FILTER, false);
        button("Exit Fader Tube", Action.EXIT, false);
    }

    private void button(String title, Action action, boolean first) {
        TextView b = label(title, 18, PAPER, true);
        choices.add(b);
        b.setFocusable(true);
        if (Build.VERSION.SDK_INT >= 26) b.setDefaultFocusHighlightEnabled(false);
        b.setOnClickListener(v -> listener.select(action));
        b.setBackground(box(0xff29292f, 14));
        b.setOnFocusChangeListener((v, active) -> {
            if (active) selection = choices.indexOf(b);
            b.setBackground(box(active ? PAPER : 0xff29292f, 14));
            b.setTextColor(active ? INK : PAPER);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(288), dp(51));
        lp.topMargin = dp(9);
        panel.addView(b, lp);
        if (first) b.requestFocus();
    }
}
