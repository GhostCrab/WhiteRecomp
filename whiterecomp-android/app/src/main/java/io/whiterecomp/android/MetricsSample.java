// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.graphics.Point;
import android.view.View;
import android.view.ViewGroup;
import io.whiterecomp.android.core.MetricsDisplay;

/**
 * The sample of the Metrics display on the options page (OptionsPane): the screen in small, with the display where it will stand
 * and as large as it will be on it, drawn by MetricsView itself with the core's made-up numbers (MetricsDisplay.sample). The
 * view is laid out as over the game and scaled down as a whole, so what a large table leaves out there is left out here. It is
 * only to be looked at: nothing in it takes the focus.
 */
final class MetricsSample extends ViewGroup {
    private static final int HIGHEST_DP = 200; // (so that it leaves room for the choices on the Nova's 480)

    private final Activity activity;
    private final MetricsDisplay.Place place;
    private final MetricsView display;
    private final Point screen;

    MetricsSample(Activity activity, MetricsDisplay.Choice choice) {
        super(activity);
        this.activity = activity;
        place = choice.place();
        screen = MetricsOverlay.screen(activity);
        display = new MetricsView(activity);
        MetricsOverlay.fit(activity, display, choice);
        display.show(choice.style(), MetricsDisplay.sample(choice));
        addView(display);
        setBackground(Ui.round(activity.getColor(R.color.card_edge), Ui.dp(activity, 8)));
        setContentDescription("A sample of the Metrics display");
    }

    /** The screen's shape, as wide as there is room for and no higher than {@link #HIGHEST_DP}. */
    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        float scale = (float) Ui.dp(activity, HIGHEST_DP) / screen.y;
        if (MeasureSpec.getMode(widthSpec) != MeasureSpec.UNSPECIFIED) scale = Math.min(scale, (float) MeasureSpec.getSize(widthSpec) / screen.x);
        display.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED);
        setMeasuredDimension(Math.round(screen.x * scale), Math.round(screen.y * scale));
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        float scale = (float) getWidth() / screen.x;
        int wide = display.getMeasuredWidth(), high = display.getMeasuredHeight();
        MetricsDisplay.Offset clear = MetricsOverlay.clear(activity, place);
        int x = place.side() < 0 ? clear.x() : place.side() > 0 ? screen.x - wide - clear.x() : (screen.x - wide) / 2;
        int y = place.top() ? clear.y() : screen.y - high - clear.y();
        display.layout(0, 0, wide, high);
        display.setPivotX(0);
        display.setPivotY(0);
        display.setScaleX(scale);
        display.setScaleY(scale);
        display.setTranslationX(x * scale);
        display.setTranslationY(y * scale);
    }
}
