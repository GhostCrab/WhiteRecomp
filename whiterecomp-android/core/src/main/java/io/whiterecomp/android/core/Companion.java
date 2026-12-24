// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.LongSupplier;

/**
 * The Companion on a device's second screen: whether it is up, what the bar under its pages shows, and what a tap on that
 * does (app/.../CompanionScreen.java makes its window, CompanionView.java draws it). One lives as long as the game's process,
 * so hiding it lasts until it is shown again or the next game starts.
 *
 * <p>It is up while the option is on, there is a second screen ({@link #secondScreen}), the game is in front and draws, and
 * the Player hasn't hidden it. Whatever ends that switches turbo off: it never presses while its switch can't be seen. The
 * game speed stays, as it is the game's own.
 *
 * <p>Which of its pages is up is chosen here too. A pinned page is up whatever happens, and the pin is kept for the next game; a
 * tab tapped while pinned moves the pin there. Else the page picked by its tab is up until a battle begins or ends, else the
 * battle page during a battle, else the party's page, else the first there is.
 *
 * <p>Pause is the Dock's own hold, so it lasts until it is taken back here, or until the Dock was opened and closed (Dock.java).
 * It is also taken back with whatever takes the Companion away for good (Hide, its screen, the option), so that no picture
 * stands still with nothing to say why. Home leaves it.
 *
 * <p>A game held, by this Pause or the Dock's, is told on every page: the bar then offers to go on in place of its two
 * switches, but on "Actions", whose own button says it. Turbo stays as it is underneath.
 *
 * <p>While a film cutscene plays, the whole second screen is dimmed. A tap then wakes it for a few seconds and does nothing else.
 *
 * <p>Turbo presses while the Dock isn't open and the game isn't held. The Build's own hook presses (game-hooks/buttons.c), as if turbo's button were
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

        /** Whether the game is held, here or by the Dock's Pause. */
        boolean held();

        /** The picture and the sound stop where they are, or go on from there: the Dock's own hold. */
        void holdGame(boolean on);

        /** The Dock's page of options, on the main screen. */
        void openOptions();

        /** Whether a film cutscene is playing. */
        boolean film();

        /** Whether a battle's display is up: asked often, and reads nothing else of the game. */
        default boolean battle() {
            return false;
        }

        /** The pinned page as {@link #keepPin} was last given it, also in a game before this one; empty: none. */
        default String keptPin() {
            return "";
        }

        /** To be kept with the App's options. */
        default void keepPin(String page) {}

        /** Whether the metrics page is on the second screen and lit: the Metrics display is hidden then (MetricsPage). */
        default void metricsPage(boolean upAndLit) {}
    }

    /** How long a tap keeps the screen lit while a film goes on. */
    static final long AWAKE_MS = 4000;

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
     * @param held the game stands still, and the bar says so and offers to go on, in place of the two switches
     */
    public record Bar(boolean switches, boolean turbo, String speed, boolean fast, boolean held) {}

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
    private Page picked; // (by its tab, since the last battle began or ended; null: none)
    private Page pinned; // (null: no pin)
    private boolean inBattle; // (as last looked)
    private final LongSupplier clock; // (milliseconds, never back)
    private long awakeUntil = Long.MIN_VALUE; // (a tap's few seconds)
    private boolean metricsUp; // (what the game was last told)

    public Companion(Game game, boolean optionOn) {
        this(game, optionOn, () -> System.nanoTime() / 1_000_000);
    }

    Companion(Game game, boolean optionOn, LongSupplier clock) {
        this.clock = clock;
        this.game = game;
        this.optionOn = optionOn;
        String kept = game.keptPin();
        for (Page page : Page.values()) if (page.name().equals(kept)) pinned = page;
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
        if (!on) release();
        settle();
    }

    /** A second screen is there, or not any more. */
    public void screen(boolean there) {
        screenThere = there;
        if (!there) release();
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
        release();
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
        lookForBattle(); // (a battle that just began is not to undo this tap)
        picked = page;
        if (pinned != null) pin(page);
        settle();
    }

    /** The pin: holds the page that is up, or lets it go, which leaves it up until a battle begins or ends. */
    public void tapPin() {
        Page now = page();
        if (!up() || now == null) return;
        if (pinned()) {
            picked = now;
            pin(null);
        } else pin(now);
        settle();
    }

    private void pin(Page page) {
        pinned = page;
        game.keepPin(page == null ? "" : page.name());
    }

    public void tapTurbo() {
        if (!up() || game.speed() == null) return;
        turbo = !turbo;
        settle();
    }

    public void tapSpeed() {
        if (takesTaps()) game.switchSpeed();
    }

    public void tapPause() {
        if (!takesTaps()) return;
        game.holdGame(!game.held());
        settle();
    }

    /** The bar's "Game paused": the game goes on. Never a pause, should it have gone on already. */
    public void tapResume() {
        if (!takesTaps() || !game.held()) return;
        game.holdGame(false);
        settle();
    }

    public void tapOptions() {
        if (takesTaps()) game.openOptions();
    }

    /** A finger came down on the second screen, anywhere. @return true when it woke a dimmed screen: it does nothing else then */
    public boolean touched() {
        boolean woke = dim();
        awakeUntil = clock.getAsLong() + AWAKE_MS;
        settle();
        return woke;
    }

    // ---- what is to be shown

    /** Whether its window is to be on the second screen. */
    public boolean up() {
        return optionOn && screenThere && inFront && drawn && !hidden;
    }

    /** Whether what is tapped on it does something: it is up, over a game Built with its hook. */
    boolean takesTaps() {
        return up() && game.speed() != null;
    }

    public boolean paused() {
        return game.speed() != null && game.held();
    }

    /** Also looks: a film's start and end come with no event of their own. */
    public boolean dimmed() {
        settle();
        return dim();
    }

    private boolean dim() {
        return takesTaps() && game.film() && clock.getAsLong() >= awakeUntil;
    }

    /** The page that is up, or will be once the Companion is; null when there is none. */
    public Page page() {
        lookForBattle();
        if (pinned()) return pinned;
        if (picked != null && pages.contains(picked)) return picked;
        if (inBattle && pages.contains(Page.BATTLE)) return Page.BATTLE;
        if (pages.contains(Page.PARTY)) return Page.PARTY;
        return pages.stream().findFirst().orElse(null);
    }

    public boolean pinned() {
        return pinned != null && pages.contains(pinned);
    }

    /** A battle's beginning and its end undo a pick by hand. */
    private void lookForBattle() {
        boolean now = game.battle();
        if (now == inBattle) return;
        inBattle = now;
        picked = null;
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
        if (speed == null) return new Bar(false, false, "", false, false);
        return new Bar(true, turbo, OptionLines.speed(Math.round(speed / 25f)) + "x", speed > 100, game.held() && page() != Page.ACTIONS);
    }

    /** Takes a hold back that has nothing on the screen to say so any more; while the Dock is open it is the Dock's. */
    private void release() {
        if (!dockOpen && game.held()) game.holdGame(false); // (only a Build with the hooks is ever held from here)
    }

    /**
     * After every change: the game told when the metrics page comes or goes; turbo off with whatever takes its switch out of
     * sight, and the game told when it presses differently.
     */
    private void settle() {
        boolean metrics = shows(Page.METRICS) && !dim(); // (a dimmed one counts as not there)
        if (metrics != metricsUp) {
            metricsUp = metrics;
            game.metricsPage(metrics);
        }
        if (!up()) turbo = false;
        boolean press = turbo && !dockOpen && !game.held();
        if (press == pressing) return;
        pressing = press;
        game.turbo(press);
    }
}
