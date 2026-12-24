// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Point;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.ViewGroup;
import io.whiterecomp.android.core.MetricsDisplay;

/**
 * The sample of the Metrics display on the options page (OptionsPane), in two parts, since the whole screen drawn small can't be
 * read in the Dock:
 * the display itself, drawn by MetricsView with the core's made-up numbers (MetricsDisplay.sample), as large as over the game
 * where there is room for that and smaller where there isn't, so that it can be read; and the screen in small, with a block where
 * the display will stand, as much of the screen as it will take. A table has the small screen beside it, a pill below it.
 *
 * <p>Its height goes by the style alone, so that the rows under it keep their place while the Player tries the other choices. It is
 * only to be looked at: nothing in it takes the focus, and a touch on it doesn't reach the rows that scroll away under it.
 */
final class MetricsSample extends ViewGroup {
    // (in dp)
    private static final int AIR = 10;
    private static final int TABLE_HIGH = 142; // (Normal's, as it is; Full is drawn smaller. The Nova's Dock has 408 for all of it)
    private static final int PILL_HIGH = 40;
    private static final int SCREEN_WIDE = 72;

    private final Activity activity;
    private final MetricsDisplay.Choice choice;
    private final MetricsView display;
    private final Point screen;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int air, smallWide, smallHigh;

    /** @param page the color of the page it lies on, which its corners show */
    MetricsSample(Activity activity, MetricsDisplay.Choice choice, int page) {
        super(activity);
        this.activity = activity;
        this.choice = choice;
        screen = MetricsOverlay.screen(activity);
        air = Ui.dp(activity, AIR);
        smallWide = Ui.dp(activity, SCREEN_WIDE);
        smallHigh = Math.round((float) smallWide * screen.y / screen.x);
        display = new MetricsView(activity);
        MetricsOverlay.fit(activity, display, choice);
        display.show(choice.style(), MetricsDisplay.sample(choice));
        addView(display);
        // (something of a picture, so that the display's ground can be seen through here too)
        GradientDrawable picture = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[] {activity.getColor(R.color.ice_deep), activity.getColor(R.color.card_edge)});
        picture.setCornerRadius(Ui.dp(activity, 14));
        setBackground(new LayerDrawable(new Drawable[] {new ColorDrawable(page), picture}));
        setClickable(true);
        setFocusable(false);
        setContentDescription("A sample of the Metrics display");
    }

    private boolean table() {
        return choice.style() == MetricsDisplay.Style.TABLE;
    }

    private int displayRoom() {
        return Ui.dp(activity, table() ? TABLE_HIGH : PILL_HIGH);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        display.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED);
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), displayRoom() + 2 * air + (table() ? 0 : smallHigh + air));
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int wide = display.getMeasuredWidth(), high = display.getMeasuredHeight();
        display.layout(0, 0, wide, high);
        if (wide == 0) return;
        int from = table() ? smallWide + 2 * air : air, room = getWidth() - air - from;
        float scale = Math.min(1, Math.min((float) room / wide, (float) displayRoom() / high));
        display.setPivotX(0);
        display.setPivotY(0);
        display.setScaleX(scale);
        display.setScaleY(scale);
        display.setTranslationX(Math.round(from + (room - wide * scale) / 2));
        display.setTranslationY(Math.round(air + (displayRoom() - high * scale) / 2));
    }

    /** The screen in small. */
    @Override
    protected void onDraw(Canvas canvas) {
        float left = table() ? air : (getWidth() - smallWide) / 2f, top = table() ? (getHeight() - smallHigh) / 2f : getHeight() - air - smallHigh;
        float round = Ui.dp(activity, 4);
        paint.setColor(activity.getColor(R.color.background));
        canvas.drawRoundRect(left, top, left + smallWide, top + smallHigh, round, round, paint);
        int wide = display.getMeasuredWidth(), high = display.getMeasuredHeight();
        if (wide == 0) return;
        MetricsDisplay.Place place = choice.place();
        MetricsDisplay.Offset clear = MetricsOverlay.clear(activity, place);
        float scale = (float) smallWide / screen.x;
        float x = left + scale * (place.side() < 0 ? clear.x() : place.side() > 0 ? screen.x - wide - clear.x() : (screen.x - wide) / 2f);
        float y = top + scale * (place.top() ? clear.y() : screen.y - high - clear.y());
        paint.setColor(activity.getColor(R.color.ice));
        canvas.drawRoundRect(x, y, x + scale * wide, y + scale * high, round / 4, round / 4, paint);
    }
}
