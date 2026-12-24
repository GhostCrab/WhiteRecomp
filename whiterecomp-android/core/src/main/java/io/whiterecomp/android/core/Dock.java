// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The Dock's four actions, a fifth on a device with a second screen, and what a controller and a finger do in it (app/.../DockDrawer.java draws it over the running
 * game). It is open or closed. Once closed, the drawer slides off the screen, and only then does the game get its input back
 * ({@link #gone}).
 *
 * <p>Metrics shows the options of the Metrics display in the drawer, in place of the rest, and Options all the others
 * ({@link #page}). The rows and the focus there are the page's (app/.../OptionsPane.java); this class says what each button means
 * to it. A game Built without the hook for that has no Metrics here, and gets the Runtime's own menu for Options, once the drawer
 * is gone.
 *
 * <p>With a second screen and the option "Second screen" on, an action between Metrics and Options hides the Companion there, or
 * shows it again (Companion.java). The Dock stays open.
 *
 * <p>Pause holds the game while the Dock is open: closing it by any way lets the game go on, so nobody is left with a
 * picture that stands still for no reason to be seen. The Companion's Pause is the same hold: the Dock says "Resume" over it, and
 * takes it back as it closes.
 *
 * <p>Buttons may be held as it opens and closes. A press counts as it is let go, and only one that began here. What the game
 * must not get afterwards is the hook's part (game-hooks/dock.c); it is told whether the D-pad or a trigger, on a controller
 * that has them as axes, is held.
 */
public final class Dock {
    /** The running game, as the Dock needs it. */
    public interface Game {
        /** The picture and the sound stop where they are, or go on from there. */
        void holdGame(boolean on);

        /** Whether it is held, by this Dock or by the Companion's Pause. */
        boolean held();

        /** Whether it takes a change of its options as it runs: the Build's own hook does (game-hooks/options.c). */
        boolean takesOptions();

        /** The Runtime's own options menu, with a controller's hints or a finger's, for a game that doesn't. */
        void showMenu(boolean byController);

        void quit();

        /** The game gets the buttons and touches again. */
        void takeInput(boolean axesHeld);

        /** Whether the Companion on a second screen can be shown or hidden from here (Companion.java). */
        Companion.DockEntry companionEntry();

        void showCompanion(boolean show);
    }

    /** Something to press. STAY and QUIT_NOW are the answers to the question whether to quit. */
    public enum Item { PAUSE, METRICS, SECOND_SCREEN, OPTIONS, QUIT, STAY, QUIT_NOW }

    private static final List<Item> ACTIONS = Collections.unmodifiableList(Arrays.asList(Item.PAUSE, Item.METRICS, Item.OPTIONS, Item.QUIT));
    private static final List<Item> WITHOUT_OPTIONS = Collections.unmodifiableList(Arrays.asList(Item.PAUSE, Item.OPTIONS, Item.QUIT));
    private static final List<Item> ANSWERS = Collections.unmodifiableList(Arrays.asList(Item.STAY, Item.QUIT_NOW));

    private final Game game;
    private boolean open;
    private Item focus; // (null: nobody has used a controller here yet)
    private boolean asksToQuit;
    private boolean quitting;
    private List<Item> actions = ACTIONS; // (what this game has of them)
    private Item page; // (whose options are shown, METRICS or OPTIONS; null: none)
    private boolean optionsWait; // (the D-pad or the stick was held as they opened, and isn't back in the middle yet)
    private boolean menuNext; // (the Runtime's menu opens once the drawer is off the screen)
    private boolean menuByController;

    private final Set<Integer> pressedHere = new HashSet<>();
    private boolean axesHeld; // (the D-pad or a trigger)
    private boolean pushed; // (the D-pad or the stick, up or down, and not back in the middle yet)
    private boolean stickKnown; // (an event of it came: before that it may have been held since before the Dock opened)

    public Dock(Game game) {
        this.game = game;
    }

    /**
     * @param byTouch opened with a finger: no button has the focus until a controller is used
     * @param axesHeld whether the D-pad or a trigger is held, on a controller that has them as axes
     */
    public void open(boolean byTouch, boolean axesHeld) {
        if (open) return;
        open = true;
        focus = byTouch ? null : Item.PAUSE;
        asksToQuit = false;
        actions = game.takesOptions() ? ACTIONS : WITHOUT_OPTIONS;
        page = null;
        menuNext = false;
        pressedHere.clear();
        this.axesHeld = axesHeld;
        pushed = axesHeld;
        stickKnown = false;
    }

    public boolean isOpen() {
        return open;
    }

    /** From top to bottom; none once the game ends, or while the options are shown. */
    public List<Item> items() {
        if (quitting || page != null) return Collections.emptyList();
        if (asksToQuit) return ANSWERS;
        if (game.companionEntry() == Companion.DockEntry.NONE) return actions;
        List<Item> with = new ArrayList<>(actions);
        with.add(with.indexOf(Item.OPTIONS), Item.SECOND_SCREEN);
        return Collections.unmodifiableList(with);
    }

    /** The one a controller's A presses; null for none yet. */
    public Item focus() {
        return focus;
    }

    public boolean asksToQuit() {
        return asksToQuit;
    }

    public boolean isQuitting() {
        return quitting;
    }

    /** Whose options are shown in place of the actions, METRICS or OPTIONS; null for none. */
    public Item page() {
        return page;
    }

    public boolean showsOptions() {
        return page != null;
    }

    public String label(Item item) {
        switch (item) {
            case PAUSE: return game.held() ? "Resume" : "Pause";
            case METRICS: return "Metrics";
            case SECOND_SCREEN: return game.companionEntry() == Companion.DockEntry.SHOW ? "Show second screen" : "Hide second screen";
            case OPTIONS: return "Options";
            case QUIT: return "Quit game";
            case STAY: return "Cancel";
            default: return "Quit";
        }
    }

    // ---- what the Player does

    /** A finger on one of the items. */
    public void press(Item item) {
        if (!items().contains(item)) return;
        focus = null;
        act(item, false);
    }

    /** A touch beside the drawer, or a swipe that pushes it off. */
    public void close() {
        if (!open || quitting) return;
        open = false;
        page = null;
        hold(false);
    }

    /** What a key does on the options page. */
    public enum Step {
        /** Nothing, and it goes no further. */
        NONE,
        /** To the next row, as Android moves the focus by itself with the D-pad. */
        MOVE,
        PRESS,
        BACK,
        /** The Dock closes, from however deep in the options. */
        CLOSE,
        /** One of Android's own, the volume for one. */
        ANDROIDS
    }

    /** A key while the options are shown. A press counts as it is let go here too, but the D-pad's, which goes on while it is held. */
    public Step optionsKey(ButtonPress.Key key) {
        boolean moves = key.code() >= 19 && key.code() <= 22; // (DPAD_UP, _DOWN, _LEFT, _RIGHT)
        int does = meaning(key.code());
        if (does == NOTHING && !moves && !key.controller()) return Step.ANDROIDS;
        int id = id(key);
        if (key.down()) {
            if (!key.repeat()) pressedHere.add(id);
            return moves && pressedHere.contains(id) ? Step.MOVE : Step.NONE;
        }
        if (!pressedHere.remove(id) || key.canceled() || moves) return Step.NONE;
        switch (key.code()) {
            case 82: case 108: case 109: return Step.CLOSE; // (MENU, BUTTON_START, BUTTON_SELECT)
            default: return does == PRESS ? Step.PRESS : does == BACK ? Step.BACK : Step.NONE;
        }
    }

    /**
     * A controller's axes while the options are shown, as {@link #axes}.
     *
     * @return whether they go no further; else Android makes the D-pad's keys of them, repeated while they are held
     */
    public boolean optionsAxes(float hatX, float hatY, float stickY, float leftTrigger, float rightTrigger) {
        readAxes(hatX, hatY, stickY, leftTrigger, rightTrigger);
        if (pushed) return optionsWait;
        optionsWait = false;
        return false;
    }

    /** The options' page, from wherever the open Dock is: the Companion's "Options". */
    public void toOptions() {
        if (!open || quitting || !game.takesOptions()) return;
        asksToQuit = false;
        focus = null;
        show(Item.OPTIONS);
    }

    /** B on the options' first page, or its Back: the Dock as it was. */
    public void leaveOptions(boolean byController) {
        if (page == null) return;
        focus = byController ? page : null;
        page = null;
    }

    /** @return whether the key goes no further: all of a controller's do, Android's own (the volume) don't */
    public boolean key(ButtonPress.Key key) {
        int does = meaning(key.code());
        if (does == NOTHING && !key.controller()) return false;
        int id = id(key);
        if (key.down()) {
            if (!key.repeat()) pressedHere.add(id);
            if (pressedHere.contains(id) && (does == UP || does == DOWN)) move(does);
        } else if (pressedHere.remove(id) && !key.canceled()) {
            if (does == PRESS) pressFocused();
            else if (does == BACK) back();
        }
        return true;
    }

    /** A controller's axes: the D-pad and the triggers of one that has them so, and the left stick up and down. */
    public void axes(float hatX, float hatY, float stickY, float leftTrigger, float rightTrigger) {
        int way = readAxes(hatX, hatY, stickY, leftTrigger, rightTrigger);
        if (way != NOTHING) move(way);
    }

    /** @return UP or DOWN as one of them is pushed that way */
    private int readAxes(float hatX, float hatY, float stickY, float leftTrigger, float rightTrigger) {
        boolean hat = Math.abs(hatX) > 0.5f || Math.abs(hatY) > 0.5f;
        axesHeld = hat || leftTrigger > 0.3f || rightTrigger > 0.3f;
        if (!stickKnown && Math.abs(stickY) > 0.3f) pushed = true;
        stickKnown = true;
        float y = Math.abs(hatY) > 0.5f ? hatY : stickY;
        if (Math.abs(y) < 0.3f) {
            pushed = false;
        } else if (Math.abs(y) > 0.6f && !pushed) {
            pushed = true;
            return y < 0 ? UP : DOWN;
        }
        return NOTHING;
    }

    /** The drawer is off the screen. */
    public void gone() {
        game.takeInput(axesHeld);
        if (menuNext) game.showMenu(menuByController);
        menuNext = false;
    }

    // ---- what comes of it

    private static final int NOTHING = 0, UP = 1, DOWN = 2, PRESS = 3, BACK = 4;

    private static int id(ButtonPress.Key key) {
        return key.scanCode() != 0 ? key.scanCode() : -key.code(); // (a key that adb injects has no scan code)
    }

    private static int meaning(int code) {
        switch (code) { // (KeyEvent.KEYCODE_...)
            case 19: return UP; // (DPAD_UP)
            case 20: return DOWN; // (DPAD_DOWN)
            case 96: case 23: case 66: // (BUTTON_A; DPAD_CENTER, ENTER)
                return PRESS;
            case 97: case 4: case 111: // (BUTTON_B; BACK, some controllers' Select too; ESCAPE)
            case 108: case 109: case 82: // (BUTTON_START, BUTTON_SELECT, with which it opens; MENU, some controllers' Start)
                return BACK;
            default:
                return NOTHING;
        }
    }

    private void move(int way) {
        List<Item> items = items();
        if (!open || items.isEmpty()) return;
        int at = items.indexOf(focus) + (way == UP ? -1 : 1);
        focus = items.get(focus == null ? 0 : Math.max(0, Math.min(items.size() - 1, at)));
    }

    private void pressFocused() {
        if (!open || items().isEmpty()) return;
        if (focus == null) focus = items().get(0); // (shown first: nobody presses what they can't see chosen)
        else act(focus, true);
    }

    private void back() {
        if (asksToQuit && !quitting) act(Item.STAY, true);
        else close();
    }

    private void act(Item item, boolean byController) {
        if (!open) return;
        switch (item) {
            case PAUSE:
                hold(!game.held());
                break;
            case METRICS:
                show(item);
                break;
            case SECOND_SCREEN:
                Companion.DockEntry entry = game.companionEntry();
                // (its screen may have gone while the Dock was open: the press does nothing then)
                if (entry != Companion.DockEntry.NONE) game.showCompanion(entry == Companion.DockEntry.SHOW);
                break;
            case OPTIONS:
                if (game.takesOptions()) {
                    show(item);
                    break;
                }
                menuNext = true;
                menuByController = byController;
                close();
                break;
            case QUIT:
                asksToQuit = true;
                if (byController) focus = Item.STAY; // (pressed twice by mistake, A doesn't quit)
                break;
            case STAY:
                asksToQuit = false;
                if (byController) focus = Item.QUIT;
                break;
            case QUIT_NOW:
                quitting = true;
                game.quit();
                break;
        }
    }

    private void show(Item its) {
        page = its;
        optionsWait = pushed;
    }

    private void hold(boolean on) {
        if (game.held() != on) game.holdGame(on);
    }
}
