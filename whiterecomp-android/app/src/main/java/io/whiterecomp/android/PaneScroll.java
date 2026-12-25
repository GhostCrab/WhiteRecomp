// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.graphics.Rect;
import android.view.View;
import android.view.ViewParent;
import android.widget.LinearLayout;
import android.widget.ScrollView;

/**
 * How far down the page is that a tab's pane is part of: the page scrolls as a whole, the pane with it. One of the pane's views can
 * stay in sight while the rows below it scroll ({@link #pin}).
 */
final class PaneScroll {
    private final LinearLayout pane;
    private View pinned; // (null, or no longer in the pane: nothing is)
    private View last;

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
            if (focused == null) return;
            focused.requestRectangleOnScreen(new Rect(0, 0, focused.getWidth(), focused.getHeight()), true);
            if (hidden(focused)) scroll.scrollTo(0, clearOf(focused));
        });
    }

    /**
     * Keeps a view of the pane at the top of the page once the page is scrolled past it, over the rows from it to {@code last},
     * with which it goes away. A row among them that gets the focus comes to stand below it.
     *
     * @param view opaque: the rows go away under it. What it has of padding above goes over the page's own air at the top, where the rows
     *             would show otherwise
     */
    void pin(View view, View last) {
        pinned = view;
        this.last = last;
        view.setOutlineProvider(null); // (no shadow)
        view.setZ(1);
        for (int i = pane.indexOfChild(view) + 1; i <= pane.indexOfChild(last); i++) {
            pane.getChildAt(i).setOnFocusChangeListener((row, focused) -> {
                // (after Android's own scrolling to it, which knows nothing of what is pinned)
                if (focused) row.post(() -> {
                    if (row.isFocused() && hidden(row)) view().smoothScrollTo(0, clearOf(row));
                });
            });
        }
        ScrollView scroll = view();
        scroll.setOnScrollChangeListener((v, x, y, oldX, oldY) -> keepPinned());
        scroll.post(this::keepPinned);
    }

    private boolean pins() {
        return pinned != null && pinned.getParent() == pane;
    }

    private void keepPinned() {
        if (!pins()) return;
        int lowest = last.getBottom() - pinned.getHeight() - pinned.getTop();
        pinned.setTranslationY(Math.max(0, Math.min(lowest, now() - top(pinned) - pinned.getPaddingTop())));
    }

    private boolean hidden(View row) {
        return pins() && pane.indexOfChild(row) > pane.indexOfChild(pinned) && pane.indexOfChild(row) <= pane.indexOfChild(last) && now() > clearOf(row);
    }

    /** How far the page may be scrolled for that row to stand below what is pinned. */
    private int clearOf(View row) {
        return Math.max(0, top(row) - pinned.getHeight() + pinned.getPaddingTop() - Ui.dp(pane.getContext(), 8));
    }

    /** How far down the page a view of the pane has its place. */
    private int top(View view) {
        int top = view.getTop();
        for (View at = pane; at.getParent() instanceof View && !(at.getParent() instanceof ScrollView); at = (View) at.getParent()) top += at.getTop();
        return top;
    }

    private ScrollView view() {
        ViewParent at = pane.getParent();
        while (!(at instanceof ScrollView)) at = at.getParent();
        return (ScrollView) at;
    }
}
