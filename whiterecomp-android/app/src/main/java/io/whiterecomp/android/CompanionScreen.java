// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.app.Presentation;
import android.content.Context;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Display;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import io.whiterecomp.android.core.Companion;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;

/**
 * The Companion's window on the device's second screen: there while the core's Companion says so, and gone with it. It is
 * a Presentation of the game's own Activity, not an Activity: on the Thor Max that would get the second screen's own volume, 0
 * when new, and mute the game. It takes touches and never the focus, without which a tap would take the controller from the
 * game (docs/android-constraints.md, "A second screen").
 *
 * <p>It listens for displays that go and come, and refreshes what is on the window ten times a second while the game is in
 * front. Nothing here ends the game: a window that Android refuses leaves the second screen as it was. All its methods are for
 * the main thread.
 */
final class CompanionScreen implements DisplayManager.DisplayListener {
    private static final int TICK_MS = 100;

    private final Activity activity;
    private final Companion companion;
    private final BooleanSupplier drawn;
    private final List<CompanionPageView> pages;
    private final Runnable changed;
    private final boolean anyDisplay;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final DisplayManager displays;

    private Presentation window; // (null: nothing on the second screen)
    private CompanionView view;
    private boolean isDrawn;
    private boolean inFront;

    /**
     * @param drawn whether the game has drawn; asked until it has
     * @param changed told when a tap on the window changed what the rest of the App shows of the Companion
     * @param anyDisplay take a second display that isn't the device's own too: the preview's, for Android's simulated one
     */
    CompanionScreen(Activity activity, Companion companion, BooleanSupplier drawn, List<CompanionPageView> pages, Runnable changed, boolean anyDisplay) {
        this.activity = activity;
        this.companion = companion;
        this.drawn = drawn;
        this.pages = pages;
        this.changed = changed;
        this.anyDisplay = anyDisplay;
        companion.pages(pages.stream().map(CompanionPageView::page).collect(Collectors.toList()));
        displays = activity.getSystemService(DisplayManager.class);
        displays.registerDisplayListener(this, main);
        look();
    }

    /** The second screen of this device's own, for a game on the first; null when there is none. */
    static Display find(Context context) {
        return find(context, Display.DEFAULT_DISPLAY, false);
    }

    private static Display find(Context context, int gameDisplay, boolean anyDisplay) {
        DisplayManager displays = context.getSystemService(DisplayManager.class);
        List<Companion.Screen> screens = new ArrayList<>();
        for (Display d : displays.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)) {
            screens.add(new Companion.Screen(d.getDisplayId(), true, anyDisplay ? Companion.INTERNAL : type(d)));
        }
        return Companion.secondScreen(gameDisplay, screens).map(displays::getDisplay).orElse(null);
    }

    /** Android's own kind of the display, which it has no public way to ask; 0 where it can't be read, and no Companion then. */
    private static int type(Display display) {
        try {
            return (int) Display.class.getMethod("getType").invoke(display);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Log.w(LauncherActivity.TAG, "the kind of display " + display.getDisplayId() + " can't be read", e);
            return 0;
        }
    }

    @SuppressWarnings("deprecation") // (the newer way is Android 11's)
    private Display find() {
        return find(activity, activity.getWindowManager().getDefaultDisplay().getDisplayId(), anyDisplay);
    }

    /** The game came to the front, or left it. */
    void shown(boolean on) {
        inFront = on;
        main.removeCallbacks(tick);
        if (on) look();
        companion.front(on);
        sync();
        if (on) main.post(tick);
    }

    /** Something was done elsewhere: the Dock, the options. */
    void sync() {
        Display on = companion.up() ? find() : null;
        if (window != null && (on == null || window.getDisplay().getDisplayId() != on.getDisplayId() || !window.isShowing())) remove();
        if (window == null && on != null) add(on);
        show();
    }

    private void show() {
        if (view == null) return;
        view.update(companion.bar(), companion.page(), companion.pinned());
        view.dim(companion.dimmed());
    }

    void destroy() {
        main.removeCallbacks(tick);
        displays.unregisterDisplayListener(this);
        remove();
    }

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!inFront) return;
            if (!isDrawn && drawn.getAsBoolean()) {
                isDrawn = true;
                companion.drawn();
                sync();
            } else if (window != null && !window.isShowing()) { // (Android takes it away when its display changes)
                sync();
            } else if (view != null) {
                show();
                view.tick();
            }
            main.postDelayed(this, TICK_MS);
        }
    };

    private void add(Display display) {
        Presentation made = null;
        try {
            made = new Presentation(activity, display, android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen);
            made.setCancelable(false);
            Window w = made.getWindow();
            w.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            view = new CompanionView(made.getContext(), taps, pages);
            made.setContentView(view);
            made.show();
            hideBars(w);
            window = made;
            view.shown(true);
            Log.i(LauncherActivity.TAG, "the Companion is up on display " + display.getDisplayId());
        } catch (RuntimeException e) { // (the game goes on without it)
            Log.w(LauncherActivity.TAG, "the Companion can't be shown", e);
            if (made != null) dismiss(made); // (it may be on the screen already)
            window = null;
            view = null;
            companion.screen(false); // (no switch to be seen: turbo goes off, until the next look at the displays)
        }
    }

    private void remove() {
        if (window == null) return;
        view.shown(false);
        dismiss(window);
        window = null;
        view = null;
        Log.i(LauncherActivity.TAG, "the Companion is off");
    }

    private static void dismiss(Presentation gone) {
        try {
            gone.dismiss();
        } catch (RuntimeException e) { // (its display is gone already)
            Log.w(LauncherActivity.TAG, "the Companion's window can't be taken away", e);
        }
    }

    @SuppressWarnings("deprecation")
    private static void hideBars(Window w) {
        w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    private final CompanionView.Taps taps = new CompanionView.Taps() {
        @Override
        public void pin() {
            companion.tapPin();
            sync();
        }

        @Override
        public boolean touched() {
            return companion.touched();
        }

        @Override
        public void pick(Companion.Page page) {
            companion.pick(page);
            sync();
            changed.run();
        }

        @Override
        public void turbo() {
            companion.tapTurbo();
            said();
        }

        @Override
        public void speed() {
            companion.tapSpeed();
            said();
        }

        @Override
        public void resume() {
            companion.tapResume();
            sync();
            changed.run(); // (the Dock says "Pause" again)
        }

        @Override
        public void hide() {
            companion.hide();
            sync();
            changed.run();
        }

        private void said() {
            Companion.Bar bar = companion.bar();
            Log.i(LauncherActivity.TAG, "the Companion: turbo " + (bar.turbo() ? "on" : "off") + ", speed " + bar.speed());
            sync();
        }
    };

    // ---- the displays

    private void look() {
        companion.screen(find() != null);
    }

    @Override
    public void onDisplayAdded(int displayId) {
        look();
        sync();
    }

    @Override
    public void onDisplayRemoved(int displayId) {
        look();
        sync();
    }

    @Override
    public void onDisplayChanged(int displayId) {
        look();
        sync();
    }
}
