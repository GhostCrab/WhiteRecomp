// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The Companion on a device's second screen: whether it is up, what the bar under its pages shows, and what a tap on that
 * does (app/.../CompanionScreen.java makes its window, CompanionView.java draws it). One lives as long as the game's process,
 * so hiding it lasts until it is shown again or the next game starts.
 *
 * <p>It is up while the option is on, there is a second screen ({@link #secondScreen}), the game is in front and draws, and
 * the Player hasn't hidden it. Whatever ends that switches turbo off: it never presses while its switch can't be seen. The
 * game speed stays, as it is the game's own.
 *
 * <p>Which of its pages is up is chosen here too: the one picked by its tab, which stays picked for as long as the game runs,
 * else the party's page, else the first there is.
 *
 * <p>Turbo presses while the Dock isn't open. The Build's own hook presses (game-hooks/buttons.c), as if turbo's button were
 * held; that button works by itself as before.
 *
 * <p>All its methods are for one thread, the App's main one.
 */
public final class Companion {
    /** The running game: the Build's own hook answers (game-hooks/companion.c). */
    public interface Game {
        /** The speed the game runs at, in hundredths; null when this Build can't say, which has neither switch then. */
        Integer speed();

        /** Accept pressed 10 times a second, or no longer. */
        void turbo(boolean on);

        /** Between normal and the speed picked, 2x if none was, as the button for it does. */
        void switchSpeed();

        /** Whether the metrics page is on the second screen and lit: the Metrics display is hidden then (MetricsPage). */
        default void metricsPage(boolean upAndLit) {}
    }

    /** A display as Android names it: {@code type} is its own hidden kind (Display.getType), 0 where that can't be read. */
    public record Screen(int id, boolean forPresentations, int type) {}

    /** A display that is part of the device: Android's Display.TYPE_INTERNAL. TVs, cast and simulated displays have others. */
    public static final int INTERNAL = 1;

    /** The pages, in the tabs' order. */
    public enum Page { BATTLE, PARTY, ACTIONS, METRICS }

    /** What the Dock's first page offers: nothing on a device with one screen or with the option off. */
    public enum DockEntry { NONE, SHOW, HIDE }

    /**
     * The switches under the pages.
     *
     * @param switches false for a Build from before this, whose switches say that a new one is needed
     * @param turbo lit: Accept is being pressed, or will be once the Dock is closed
     * @param speed what the game runs at, as "1x" or "2.5x"; empty without switches
     * @param fast lit: faster than normal
     */
    public record Bar(boolean switches, boolean turbo, String speed, boolean fast) {}

    private final Game game;
    private boolean optionOn;
    private boolean screenThere;
    private boolean inFront;
    private boolean drawn;
    private boolean hidden;
    private boolean dockOpen;
    private boolean turbo; // (switched on)
    private boolean pressing; // (what the game was last told)
    private final Set<Page> pages = EnumSet.noneOf(Page.class);
    private Page picked; // (by its tab; null: none yet)
    private boolean metricsUp; // (what the game was last told)

    public Companion(Game game, boolean optionOn) {
        this.game = game;
        this.optionOn = optionOn;
    }

    /**
     * Which display the Companion goes on, for a game on {@code gameDisplay}: a second screen of the device's own, and only
     * while the game is on the first, which alone Android allows such a window beside.
     */
    public static Optional<Integer> secondScreen(int gameDisplay, List<Screen> screens) {
        if (gameDisplay != 0) return Optional.empty(); // (Android's Display.DEFAULT_DISPLAY)
        return screens.stream().filter(s -> s.id() != gameDisplay && s.forPresentations() && s.type() == INTERNAL).map(Screen::id).findFirst();
    }

    // ---- what happens

    /** The option "Second screen" was changed. Switched on again, the Companion is shown, also after Hide. */
    public void option(boolean on) {
        if (on && !optionOn) hidden = false;
        optionOn = on;
        settle();
    }

    /** A second screen is there, or not any more. */
    public void screen(boolean there) {
        screenThere = there;
        settle();
    }

    /** The game came to the front, or left it: Home, or a locked screen. */
    public void front(boolean on) {
        inFront = on;
        settle();
    }

    /** The game has drawn its first frames. */
    public void drawn() {
        drawn = true;
        settle();
    }

    public void dock(boolean open) {
        dockOpen = open;
        settle();
    }

    /** The bar's "Hide", or the Dock's. */
    public void hide() {
        hidden = true;
        settle();
    }

    public void show() {
        hidden = false;
        settle();
    }

    /** The pages there are, which have a tab each. */
    public void pages(Collection<Page> there) {
        pages.clear();
        pages.addAll(there);
        settle();
    }

    /** A tab. */
    public void pick(Page page) {
        if (!pages.contains(page)) return;
        picked = page;
        settle();
    }

    public void tapTurbo() {
        if (!up() || game.speed() == null) return;
        turbo = !turbo;
        settle();
    }

    public void tapSpeed() {
        if (up() && game.speed() != null) game.switchSpeed();
    }

    // ---- what is to be shown

    /** Whether its window is to be on the second screen. */
    public boolean up() {
        return optionOn && screenThere && inFront && drawn && !hidden;
    }

    /** The page that is up, or will be once the Companion is; null when there is none. */
    public Page page() {
        if (picked != null && pages.contains(picked)) return picked;
        if (pages.contains(Page.PARTY)) return Page.PARTY;
        return pages.stream().findFirst().orElse(null);
    }

    /** Whether that page is on the second screen now: nothing is read for one that isn't. */
    public boolean shows(Page page) {
        return up() && page() == page;
    }

    public DockEntry dockEntry() {
        if (!optionOn || !screenThere) return DockEntry.NONE;
        return hidden ? DockEntry.SHOW : DockEntry.HIDE;
    }

    /** Read from the game each time, so that the speed switch never lies. */
    public Bar bar() {
        Integer speed = game.speed();
        if (speed == null) return new Bar(false, false, "", false);
        return new Bar(true, turbo, OptionLines.speed(Math.round(speed / 25f)) + "x", speed > 100);
    }

    /**
     * After every change: the game told when the metrics page comes or goes; turbo off with whatever takes its switch out of
     * sight, and the game told when it presses differently.
     */
    private void settle() {
        boolean metrics = shows(Page.METRICS); // (a dimmed one counts as not there, once the Companion dims)
        if (metrics != metricsUp) {
            metricsUp = metrics;
            game.metricsPage(metrics);
        }
        if (!up()) turbo = false;
        boolean press = turbo && !dockOpen;
        if (press == pressing) return;
        pressing = press;
        game.turbo(press);
    }
}
