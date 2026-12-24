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
import io.whiterecomp.android.core.PlayingOptions;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * The Dock on the screen: a drawer that slides in at the right over the running game, with the game's frame rate, the device's numbers and four
 * actions, five with a second screen. Two of them show options in the drawer (OptionsPane), a little wider: the Metrics display's, and all the others. What each button and touch does is the core's Dock; what the game does about it is the Build's own hook
 * (game-hooks/dock.c), which opens the Dock too, through GameActivity.
 *
 * It is a window of its own. The game's draws nothing but the game and gives its keys and touches to native code (NativeActivity
 * takes both), so no View there would be seen or pressed. While this window is there, Android sends it every key and touch,
 * those beside it too. Closed, there is no window, no thread and nothing read: the Dock costs the game nothing then.
 */
final class DockDrawer {
    private static final int WIDTH = 270; // (dp)
    private static final int OPTIONS_WIDTH = 300; // (more than half of the Nova's screen stays the game's)
    private static final int SLIDE_MS = 150;
    private static final int REFRESH_MS = 500;
    /** With more actions than this (a second screen brings the fifth) everything stands closer: all of it fits a screen of 468 dp, the Thor Max's. */
    private static final int ROOMY_UP_TO = 4;

    private final Activity activity;
    private final Dock dock;
    private final Supplier<DeviceMetrics.Frames> frames;
    private final Consumer<Boolean> openChanged;
    private final OptionsPane options;
    private final OptionsPane metricsOptions;
    private final Handler main = new Handler(Looper.getMainLooper());

    private Window window; // (null: closed)
    private LinearLayout metrics;
    private boolean tight; // (little room between the lines and the actions, for as long as it is open)
    private LinearLayout actions;
    private Dock.Item shownFocus; // (what the actions show now)
    private List<Dock.Item> shownItems;
    private List<String> shownLabels;
    private HandlerThread reader; // (null: nothing is read)
    private boolean logged; // (the first numbers of this opening are in the App's log: the device checks read them there)

    /**
     * @param frames gives the game's, or null when it has none to tell; asked on the thread that reads the device
     * @param openChanged told that the Dock is open, and that it is closed again
     */
    DockDrawer(Activity activity, Dock.Game game, Supplier<DeviceMetrics.Frames> frames, PlayingOptions playing, Consumer<Boolean> openChanged) {
        this.activity = activity;
        this.frames = frames;
        this.openChanged = openChanged;
        dock = new Dock(game);
        options = new OptionsPane(activity, playing, this::close, false);
        metricsOptions = new OptionsPane(activity, playing, this::close, true);
    }

    /** @return false when it can't open now: the game's screen is closing */
    boolean open(boolean byTouch, boolean axesHeld) {
        if (window != null) return true;
        if (activity.isFinishing() || activity.getWindow().getDecorView().getWindowToken() == null) return false;
        dock.open(byTouch, axesHeld);
        tight = dock.items().size() > ROOMY_UP_TO;
        window = new Window();
        openChanged.accept(true);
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

    /** Whether its window is on the screen, sliding out too. */
    boolean isUp() {
        return window != null;
    }

    /** The options at once: the Companion's "Options", over an open Dock. */
    void showOptions() {
        if (window == null || window.leaving) return;
        if (dock.page() == Dock.Item.METRICS) { // (the other page's rows are built anew by way of the actions)
            dock.leaveOptions(false);
            changed();
        }
        dock.toOptions();
        changed();
    }

    /** Something that its actions say was changed from outside: the Companion's button on the second screen. */
    void refresh() {
        changed();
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

    private int width() {
        return Ui.dp(activity, window.optionsShown ? OPTIONS_WIDTH : WIDTH);
    }

    private WindowManager.LayoutParams placing() {
        WindowManager.LayoutParams at = new WindowManager.LayoutParams(width(), ViewGroup.LayoutParams.MATCH_PARENT,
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
        final FrameLayout drawer;
        boolean optionsShown;
        private final ScrollView main;
        private final LinearLayout optionsPage; // (its Back, for touch, stays in sight over what scrolls)
        private final LinearLayout optionsColumn;
        boolean leaving; // (sliding out: nothing pressed now counts)
        private final GestureDetector gestures;

        Window() {
            super(activity);
            drawer = new FrameLayout(activity);
            int color = activity.getColor(R.color.background);
            GradientDrawable shape = new GradientDrawable();
            shape.setColor(0xF2000000 | color & 0x00FFFFFF);
            float round = Ui.dp(activity, 20);
            shape.setCornerRadii(new float[] {round, round, 0, 0, 0, 0, round, round});
            drawer.setBackground(shape);
            LinearLayout column = Ui.column(activity);
            int edge = Ui.dp(activity, tight ? 12 : 16);
            column.setPadding(Ui.dp(activity, 18), edge, Ui.dp(activity, 18), edge);
            metrics = Ui.column(activity);
            actions = Ui.column(activity);
            Ui.below(column, metrics, 0);
            Ui.below(column, actions, tight ? 12 : 16);
            main = scrolling(column); // (a low screen: the actions come into view with the focus)
            drawer.addView(main, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

            optionsPage = Ui.column(activity);
            optionsPage.setPadding(Ui.dp(activity, 12), Ui.dp(activity, 12), Ui.dp(activity, 12), 0);
            LinearLayout back = Ui.control(activity, R.drawable.ic_back, "Back", Ui.Kind.TONAL, () -> back(false));
            back.setFocusable(false); // (a controller has B)
            Ui.below(optionsPage, back, 0);
            optionsColumn = Ui.column(activity);
            optionsColumn.setPadding(0, 0, 0, Ui.dp(activity, 16));
            LinearLayout.LayoutParams rest = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1);
            rest.topMargin = Ui.dp(activity, 12);
            optionsPage.addView(scrolling(optionsColumn), rest);
            optionsPage.setVisibility(GONE);
            drawer.addView(optionsPage, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
            addView(drawer, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
            setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS); // (the core has the focus, so that it is there after a touch too)
            gestures = new GestureDetector(activity, new GestureDetector.SimpleOnGestureListener() {
                @Override
                public boolean onFling(MotionEvent from, MotionEvent to, float speedX, float speedY) {
                    if (speedX > Math.abs(speedY)) close();
                    return false;
                }
            });
        }

        private ScrollView scrolling(View column) {
            ScrollView scroll = new ScrollView(activity);
            scroll.setFillViewport(true);
            scroll.setFocusable(false);
            scroll.setVerticalScrollBarEnabled(false);
            scroll.addView(column);
            return scroll;
        }

        /** The options in place of the rest, or the rest again. */
        void showOptions(boolean on, boolean byController) {
            optionsShown = on;
            main.setVisibility(on ? GONE : VISIBLE);
            optionsPage.setVisibility(on ? VISIBLE : GONE);
            // (in the options the focus is Android's own)
            setDescendantFocusability(on ? FOCUS_AFTER_DESCENDANTS : FOCUS_BLOCK_DESCENDANTS);
            activity.getWindowManager().updateViewLayout(this, placing());
            if (!on) {
                optionsColumn.removeAllViews();
                return;
            }
            page().show(optionsColumn);
            if (byController) optionsColumn.requestFocusFromTouch();
        }

        private boolean optionsKey(KeyEvent e, ButtonPress.Key key) {
            if (page().takesKey(e)) return true;
            switch (dock.optionsKey(key)) {
                case ANDROIDS: case MOVE: // (what no View takes moves the focus)
                    return super.dispatchKeyEvent(e);
                case PRESS:
                    View focused = findFocus();
                    if (focused != null) focused.performClick();
                    else optionsColumn.requestFocusFromTouch(); // (shown first: nobody presses what they can't see chosen)
                    return true;
                case BACK:
                    back(true);
                    return true;
                case CLOSE:
                    close();
                    return true;
                default:
                    return true;
            }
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
            ButtonPress.Key key = new ButtonPress.Key(e.getKeyCode(), e.getScanCode(),
                    e.isFromSource(InputDevice.SOURCE_GAMEPAD) || e.isFromSource(InputDevice.SOURCE_JOYSTICK),
                    e.getAction() == KeyEvent.ACTION_DOWN, e.getRepeatCount() > 0, e.isCanceled());
            if (dock.showsOptions()) return optionsKey(e, key);
            boolean taken = dock.key(key);
            if (taken) changed();
            return taken || super.dispatchKeyEvent(e);
        }

        @Override
        public boolean dispatchGenericMotionEvent(MotionEvent e) {
            if (!e.isFromSource(InputDevice.SOURCE_JOYSTICK)) return super.dispatchGenericMotionEvent(e);
            // (the triggers as the Runtime reads them: some controllers have them as BRAKE and GAS)
            float hatX = e.getAxisValue(MotionEvent.AXIS_HAT_X), hatY = e.getAxisValue(MotionEvent.AXIS_HAT_Y), stickY = e.getAxisValue(MotionEvent.AXIS_Y);
            float left = Math.max(e.getAxisValue(MotionEvent.AXIS_LTRIGGER), e.getAxisValue(MotionEvent.AXIS_BRAKE));
            float right = Math.max(e.getAxisValue(MotionEvent.AXIS_RTRIGGER), e.getAxisValue(MotionEvent.AXIS_GAS));
            if (dock.showsOptions()) return dock.optionsAxes(hatX, hatY, stickY, left, right) | page().takesMotion(e);
            dock.axes(hatX, hatY, stickY, left, right);
            changed();
            return true;
        }
    }

    // ---- what is in it

    /** After anything the Player did. */
    private void changed() {
        if (window == null || window.leaving) return;
        if (!dock.isOpen()) slideOut();
        else if (dock.showsOptions() != window.optionsShown) switchPage();
        else if (dock.focus() != shownFocus || !dock.items().equals(shownItems) || !labels().equals(shownLabels)) fill();
    }

    private void close() {
        dock.close();
        changed();
    }

    /** B, or the options' own Back: a page back in them, and then out. */
    private void back(boolean byController) {
        if (page().back()) return;
        dock.leaveOptions(byController);
        changed();
    }

    /** The options that are shown, or were last. */
    private OptionsPane page() {
        return dock.page() == Dock.Item.METRICS ? metricsOptions : options;
    }

    private void switchPage() {
        boolean byController = dock.focus() != null;
        window.showOptions(dock.showsOptions(), byController);
        if (dock.showsOptions()) {
            stopReading(); // (the numbers aren't in sight)
            Log.i(LauncherActivity.TAG, dock.page() == Dock.Item.METRICS ? "the Dock shows the Metrics display's options" : "the Dock shows the options");
        } else {
            read();
        }
        fill();
    }

    private List<String> labels() {
        return dock.items().stream().map(dock::label).collect(Collectors.toList());
    }

    private void fill() {
        shownFocus = dock.focus();
        shownItems = dock.items();
        shownLabels = labels();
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
            Ui.below(actions, control, tight ? 6 : 8);
        }
    }

    private void show(List<DeviceMetrics.Line> lines) {
        if (metrics.getChildCount() != lines.size()) {
            metrics.removeAllViews();
            for (DeviceMetrics.Line line : lines) {
                LinearLayout row = new LinearLayout(activity);
                row.addView(Ui.text(activity, line.label(), 14, R.color.text_quiet, 400), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                row.addView(Ui.text(activity, "", 14, R.color.text, 600));
                Ui.below(metrics, row, tight ? 4 : 6);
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
        window.drawer.animate().translationX(width()).setDuration(SLIDE_MS).withEndAction(() -> {
            if (window == null) return;
            activity.getWindowManager().removeViewImmediate(window);
            window = null;
            dock.gone();
            openChanged.accept(false);
            Log.i(LauncherActivity.TAG, "the Dock is closed");
        });
    }

    // ---- the numbers, read every half second while they are seen

    private void read() {
        if (reader != null || window == null || window.leaving || window.optionsShown) return;
        reader = new HandlerThread("dock");
        reader.start();
        HandlerThread thread = reader;
        Handler handler = new Handler(thread.getLooper());
        handler.post(new Runnable() {
            private DeviceReadings readings;

            @Override
            public void run() {
                if (readings == null) readings = new DeviceReadings(activity);
                List<DeviceMetrics.Line> lines = DeviceMetrics.lines(readings.now(frames.get(), DeviceMetrics.DOCK));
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
