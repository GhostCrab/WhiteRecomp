// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.Log;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import io.whiterecomp.android.core.ButtonPress;
import io.whiterecomp.android.core.DeviceMetrics;
import io.whiterecomp.android.core.Dock;
import java.util.List;

/**
 * The Dock on the screen: a drawer that slides in at the right over the running game, with the device's numbers and three
 * actions. What each button and touch does is the core's Dock; what the game does about it is the Build's own hook
 * (game-hooks/dock.c), which opens the Dock too, through GameActivity.
 *
 * It is a window of its own. The game's draws nothing but the game and gives its keys and touches to native code (NativeActivity
 * takes both), so no View there would be seen or pressed. While this window is there, Android sends it every key and touch,
 * those beside it too. Closed, there is no window, no thread and nothing read: the Dock costs the game nothing then.
 */
final class DockDrawer {
    private static final int WIDTH = 270; // (dp)
    private static final int SLIDE_MS = 150;
    private static final int REFRESH_MS = 500;

    private final Activity activity;
    private final Dock dock;
    private final Handler main = new Handler(Looper.getMainLooper());

    private Window window; // (null: closed)
    private LinearLayout metrics;
    private LinearLayout actions;
    private Dock.Item shownFocus; // (what the actions show now)
    private List<Dock.Item> shownItems;
    private String shownPause;
    private HandlerThread reader; // (null: nothing is read)
    private boolean logged; // (the first numbers of this opening are in the App's log: the device checks read them there)

    DockDrawer(Activity activity, Dock.Game game) {
        this.activity = activity;
        dock = new Dock(game);
    }

    /** @return false when it can't open now: the game's screen is closing */
    boolean open(boolean byTouch, boolean axesHeld) {
        if (window != null) return true;
        if (activity.isFinishing() || activity.getWindow().getDecorView().getWindowToken() == null) return false;
        window = new Window();
        dock.open(byTouch, axesHeld);
        fill();
        activity.getWindowManager().addView(window, placing());
        hideSystemBars();
        window.drawer.setTranslationX(Ui.dp(activity, WIDTH));
        window.drawer.animate().translationX(0).setDuration(SLIDE_MS);
        logged = false;
        read();
        Log.i(LauncherActivity.TAG, "the Dock is open");
        return true;
    }

    /** The game's screen came to the front, or left it: nothing is read for nobody. */
    void shown(boolean on) {
        if (on && window != null) read();
        if (!on) stopReading();
    }

    /** The game's screen is gone, and with it this window. */
    void destroy() {
        stopReading();
        if (window != null) activity.getWindowManager().removeViewImmediate(window);
        window = null;
    }

    // ---- the window

    private WindowManager.LayoutParams placing() {
        WindowManager.LayoutParams at = new WindowManager.LayoutParams(Ui.dp(activity, WIDTH), ViewGroup.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | WindowManager.LayoutParams.FLAG_FULLSCREEN, PixelFormat.TRANSLUCENT);
        at.gravity = Gravity.END;
        at.setTitle("Dock");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            at.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            at.setFitInsetsTypes(0);
        }
        return at;
    }

    /** The game hides Android's bars for its own window; the one in front decides. */
    @SuppressWarnings("deprecation") // (the flags are Android 10's way, the controller that of 11 and newer)
    private void hideSystemBars() {
        window.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return;
        WindowInsetsController bars = window.getWindowInsetsController();
        if (bars == null) return;
        bars.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        bars.hide(WindowInsets.Type.systemBars());
    }

    /** What Android sends this window, before any View in it sees it. */
    private final class Window extends FrameLayout {
        final LinearLayout drawer;
        boolean leaving; // (sliding out: nothing pressed now counts)
        private final GestureDetector gestures;

        Window() {
            super(activity);
            drawer = Ui.column(activity);
            int color = activity.getColor(R.color.background);
            GradientDrawable shape = new GradientDrawable();
            shape.setColor(0xF2000000 | color & 0x00FFFFFF);
            float round = Ui.dp(activity, 20);
            shape.setCornerRadii(new float[] {round, round, 0, 0, 0, 0, round, round});
            drawer.setBackground(shape);
            drawer.setPadding(Ui.dp(activity, 18), Ui.dp(activity, 16), Ui.dp(activity, 18), Ui.dp(activity, 16));
            metrics = Ui.column(activity);
            actions = Ui.column(activity);
            Ui.below(drawer, metrics, 0);
            Ui.below(drawer, actions, 16);
            ScrollView scroll = new ScrollView(activity); // (a low screen: the actions come into view with the focus)
            scroll.setFillViewport(true);
            scroll.setVerticalScrollBarEnabled(false);
            scroll.addView(drawer);
            addView(scroll, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
            setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS); // (the core has the focus, so that it is there after a touch too)
            gestures = new GestureDetector(activity, new GestureDetector.SimpleOnGestureListener() {
                @Override
                public boolean onFling(MotionEvent from, MotionEvent to, float speedX, float speedY) {
                    if (speedX > Math.abs(speedY)) close();
                    return false;
                }
            });
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN && e.getX() < 0) {
                close();
                return true;
            }
            gestures.onTouchEvent(e);
            return !dock.isOpen() || super.dispatchTouchEvent(e);
        }

        @Override
        public boolean dispatchKeyEvent(KeyEvent e) {
            boolean taken = dock.key(new ButtonPress.Key(e.getKeyCode(), e.getScanCode(),
                    e.isFromSource(InputDevice.SOURCE_GAMEPAD) || e.isFromSource(InputDevice.SOURCE_JOYSTICK),
                    e.getAction() == KeyEvent.ACTION_DOWN, e.getRepeatCount() > 0, e.isCanceled()));
            if (taken) changed();
            return taken || super.dispatchKeyEvent(e);
        }

        @Override
        public boolean dispatchGenericMotionEvent(MotionEvent e) {
            if (!e.isFromSource(InputDevice.SOURCE_JOYSTICK)) return super.dispatchGenericMotionEvent(e);
            // (the triggers as the Runtime reads them: some controllers have them as BRAKE and GAS)
            dock.axes(e.getAxisValue(MotionEvent.AXIS_HAT_X), e.getAxisValue(MotionEvent.AXIS_HAT_Y), e.getAxisValue(MotionEvent.AXIS_Y),
                    Math.max(e.getAxisValue(MotionEvent.AXIS_LTRIGGER), e.getAxisValue(MotionEvent.AXIS_BRAKE)),
                    Math.max(e.getAxisValue(MotionEvent.AXIS_RTRIGGER), e.getAxisValue(MotionEvent.AXIS_GAS)));
            changed();
            return true;
        }
    }

    // ---- what is in it

    /** After anything the Player did. */
    private void changed() {
        if (window == null || window.leaving) return;
        if (!dock.isOpen()) slideOut();
        else if (dock.focus() != shownFocus || !dock.items().equals(shownItems) || !dock.label(Dock.Item.PAUSE).equals(shownPause)) fill();
    }

    private void close() {
        dock.close();
        changed();
    }

    private void fill() {
        shownFocus = dock.focus();
        shownItems = dock.items();
        shownPause = dock.label(Dock.Item.PAUSE);
        actions.removeAllViews();
        if (dock.isQuitting()) {
            Ui.below(actions, Ui.heading(activity, "The game is closing…"), 0);
        } else if (dock.asksToQuit()) {
            Ui.below(actions, Ui.heading(activity, "Quit the game?"), 0);
            Ui.below(actions, Ui.body(activity, "What you haven't saved in the game is lost."), 4);
        }
        for (Dock.Item item : shownItems) {
            LinearLayout control = Ui.control(activity, 0, dock.label(item), Ui.Kind.TONAL, () -> {
                dock.press(item);
                changed();
            });
            if (item == shownFocus) {
                Ui.ring(control);
                control.post(() -> control.requestRectangleOnScreen(new Rect(0, 0, control.getWidth(), control.getHeight())));
            }
            Ui.below(actions, control, 8);
        }
    }

    private void show(List<DeviceMetrics.Line> lines) {
        if (metrics.getChildCount() != lines.size()) {
            metrics.removeAllViews();
            for (DeviceMetrics.Line line : lines) {
                LinearLayout row = new LinearLayout(activity);
                row.addView(Ui.text(activity, line.label(), 14, R.color.text_quiet, 400), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                row.addView(Ui.text(activity, "", 14, R.color.text, 600));
                Ui.below(metrics, row, 6);
            }
        }
        for (int i = 0; i < lines.size(); i++) {
            LinearLayout row = (LinearLayout) metrics.getChildAt(i);
            ((TextView) row.getChildAt(0)).setText(lines.get(i).label());
            ((TextView) row.getChildAt(1)).setText(lines.get(i).value());
        }
    }

    private void slideOut() {
        window.leaving = true;
        stopReading();
        window.drawer.animate().translationX(Ui.dp(activity, WIDTH)).setDuration(SLIDE_MS).withEndAction(() -> {
            if (window == null) return;
            activity.getWindowManager().removeViewImmediate(window);
            window = null;
            dock.gone();
            Log.i(LauncherActivity.TAG, "the Dock is closed");
        });
    }

    // ---- the numbers, read every half second while they are seen

    private void read() {
        if (reader != null || window == null || window.leaving) return;
        reader = new HandlerThread("dock");
        reader.start();
        HandlerThread thread = reader;
        Handler handler = new Handler(thread.getLooper());
        handler.post(new Runnable() {
            private DeviceReadings readings;

            @Override
            public void run() {
                if (readings == null) readings = new DeviceReadings(activity);
                List<DeviceMetrics.Line> lines = DeviceMetrics.lines(readings.now());
                main.post(() -> {
                    if (reader != thread) return; // (closed meanwhile)
                    show(lines);
                    if (!logged) Log.i(LauncherActivity.TAG, "the Dock shows " + lines);
                    logged = true;
                });
                handler.postDelayed(this, REFRESH_MS);
            }
        });
    }

    private void stopReading() {
        if (reader != null) reader.quit();
        reader = null;
    }
}
