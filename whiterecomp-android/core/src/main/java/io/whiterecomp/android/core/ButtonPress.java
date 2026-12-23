// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.util.HashSet;
import java.util.Set;

/**
 * Which button the Player presses while the Buttons page asks for one (app/.../ButtonsPane.java), out of what Android
 * reports. A button is chosen as it is let go. Whatever else is held then, or as the asking is left, is kept from the page
 * until it is let go too: no release may press something on the page that comes next.
 */
public final class ButtonPress {
    /**
     * A key event, as Android's KeyEvent has it.
     *
     * @param controller from a controller, not a keyboard or Android itself
     * @param repeat one more event of a key held down
     * @param canceled let go because Android says so, not the Player
     */
    public record Key(int code, int scanCode, boolean controller, boolean down, boolean repeat, boolean canceled) {}

    /**
     * @param taken whether the event goes no further
     * @param chosen the button that was chosen with it, which ends the asking; null for none
     */
    public record Result(boolean taken, ButtonMap.Button chosen) {}

    private static final Result LEFT = new Result(false, null);
    private static final Result TAKEN = new Result(true, null);

    private boolean asks;
    private ButtonMap.Button pressed; // (the first one pressed, not let go yet)
    private boolean pressedAsAxis; // (a trigger or the D-pad, on a controller that has them as axes)
    private final Set<Integer> keysDown = new HashSet<>(); // (pressed while it asked, not let go yet)
    private boolean axisDown; // (the same for the axes)

    public void start() {
        asks = true;
        pressed = null;
    }

    /** Left without a choice. */
    public void stop() {
        asks = false;
        pressed = null;
    }

    public Result key(Key key) {
        int id = key.scanCode() != 0 ? key.scanCode() : -key.code(); // (a key that adb injects has no scan code)
        if (!asks) {
            if (!keysDown.contains(id)) return LEFT;
            if (!key.down()) keysDown.remove(id);
            return TAKEN;
        }
        if (isAndroids(key)) return LEFT;
        if (key.down()) keysDown.add(id);
        else keysDown.remove(id);
        ButtonMap.Button button = ButtonMap.Button.ofKey(key.code(), key.scanCode());
        if (button == null) return TAKEN;
        if (key.down() && !key.repeat() && pressed == null) {
            pressed = button;
            pressedAsAxis = false;
        } else if (!key.down() && button.equals(pressed)) {
            if (!key.canceled()) return chosen();
            pressed = null;
        }
        return TAKEN;
    }

    /** The D-pad and the triggers of a controller that has them as axes (ButtonMap.Button.ofAxes). */
    public Result axes(float hatX, float hatY, float leftTrigger, float rightTrigger) {
        if (!asks && !axisDown) return LEFT;
        ButtonMap.Button button = ButtonMap.Button.ofAxes(hatX, hatY, leftTrigger, rightTrigger);
        axisDown = button != null;
        if (!asks) return TAKEN;
        if (pressed == null && button != null) {
            pressed = button;
            pressedAsAxis = true;
        } else if (pressed != null && pressedAsAxis && button == null) { // (all let go: a thumb can roll from up to left)
            return chosen();
        }
        return TAKEN;
    }

    private Result chosen() {
        ButtonMap.Button button = pressed;
        stop();
        return new Result(true, button);
    }

    /** The keys that stay Android's own: the volume, the power, and the ways out of the App. */
    private static boolean isAndroids(Key key) {
        switch (key.code()) { // (KeyEvent.KEYCODE_...)
            case 24: case 25: case 164: // (VOLUME_UP, _DOWN, _MUTE)
            case 26: case 223: case 224: // (POWER, SLEEP, WAKEUP)
            case 3: case 187: // (HOME, APP_SWITCH)
                return true;
            case 4: case 82: // (BACK, MENU: some controllers' Select and Start, as ButtonMap knows)
                return !key.controller();
            default:
                return false;
        }
    }
}
