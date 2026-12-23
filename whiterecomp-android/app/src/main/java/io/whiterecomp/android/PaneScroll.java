// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.graphics.Rect;
import android.view.View;
import android.view.ViewParent;
import android.widget.LinearLayout;
import android.widget.ScrollView;

/** How far down the page is that a tab's pane is part of: the page scrolls as a whole, the pane with it. */
final class PaneScroll {
    private final LinearLayout pane;

    PaneScroll(LinearLayout pane) {
        this.pane = pane;
    }

    int now() {
        return view().getScrollY();
    }

    /** Once the new rows have their places. The focus, when it moved, has had its own scrolling by then. */
    void to(int y) {
        ScrollView scroll = view();
        scroll.post(() -> {
            scroll.scrollTo(0, y);
            View focused = pane.findFocus();
            if (focused != null) focused.requestRectangleOnScreen(new Rect(0, 0, focused.getWidth(), focused.getHeight()), true);
        });
    }

    private ScrollView view() {
        ViewParent at = pane.getParent();
        while (!(at instanceof ScrollView)) at = at.getParent();
        return (ScrollView) at;
    }
}
