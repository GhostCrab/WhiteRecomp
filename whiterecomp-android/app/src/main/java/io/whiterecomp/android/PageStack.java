// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.view.View;
import android.widget.LinearLayout;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Consumer;

/**
 * The pages of a Mod that has several, each opened from a row of the one before: B goes back to that row, with the page as far down as
 * it was. A page is drawn by a function that is told the name of the row to focus, empty for its first one, and tags its rows with
 * their names.
 *
 * <p>The pane has the shown Mod's section as its tag (ModsPane), which tells what comes back from other threads whether it is still there.
 */
final class PageStack {
    private record Behind(Consumer<String> page, String row, int scroll) {}

    private final LinearLayout pane;
    private final Object owner;
    private final PaneScroll scroll;
    private final Deque<Behind> behind = new ArrayDeque<>();
    private Consumer<String> here;

    PageStack(LinearLayout pane, Consumer<String> first) {
        this.pane = pane;
        owner = pane.getTag();
        scroll = new PaneScroll(pane);
        here = first;
        first.accept("");
        scroll.to(0);
    }

    PaneScroll scroll() {
        return scroll;
    }

    /** @param row the name of the row it is opened from */
    void open(String row, Consumer<String> page) {
        behind.push(new Behind(here, row, scroll.now()));
        here = page;
        page.accept("");
        scroll.to(0);
    }

    /** False on the first page. */
    boolean back() {
        if (behind.isEmpty()) return false;
        Behind to = behind.pop();
        here = to.page();
        here.accept(to.row());
        scroll.to(to.scroll());
        return true;
    }

    /** The page that is shown anew, where it is. The row with the focus keeps it. */
    void drawAnew() {
        if (!pane.isAttachedToWindow() || pane.getTag() != owner) return; // (another page took its place)
        int at = scroll.now();
        View focused = pane.findFocus();
        here.accept(focused == null || focused.getTag() == null ? "" : focused.getTag().toString());
        scroll.to(at);
    }
}
